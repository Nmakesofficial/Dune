package com.example.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import com.example.model.MapsPlaceResult
import com.example.security.AppLog
import com.google.firebase.ai.type.Schema
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.Locale

data class DeviceCoords(val latitude: Double, val longitude: Double)

data class RouteSummary(
    val originLabel: String,
    val destinationLabel: String,
    val mode: String,
    val distanceKm: Double,
    val durationMinutes: Int,
    val steps: List<String>,
    val directionsUrl: String,
    val providerLabel: String
)

sealed interface DeviceLocationOutcome {
    data class Granted(val coords: DeviceCoords) : DeviceLocationOutcome
    data object PermissionDenied : DeviceLocationOutcome
    data object Unavailable : DeviceLocationOutcome
}

/**
 * Checks runtime location permission and retrieves the freshest device coordinate
 * (active one-shot fix on API 30+, falling back cleanly to cached last-known location).
 */
object MapsLocationHelper {
    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun getLastKnownLocation(context: Context): DeviceLocationOutcome {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) return DeviceLocationOutcome.PermissionDenied

        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return DeviceLocationOutcome.Unavailable
        val providers = buildList {
            if (fine) add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }
        var best: Location? = null
        for (provider in providers) {
            val loc = runCatching {
                if (manager.isProviderEnabled(provider)) manager.getLastKnownLocation(provider) else null
            }.getOrNull() ?: continue
            if (best == null || loc.time > best.time) {
                best = loc
            }
        }
        return if (best != null) {
            DeviceLocationOutcome.Granted(DeviceCoords(best.latitude, best.longitude))
        } else {
            DeviceLocationOutcome.Unavailable
        }
    }

    suspend fun getCurrentOrLastKnownLocation(
        context: Context,
        timeoutMs: Long = 6_000L
    ): DeviceLocationOutcome {
        if (!hasLocationPermission(context)) return DeviceLocationOutcome.PermissionDenied
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return DeviceLocationOutcome.Unavailable
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val candidateProviders = buildList {
                if (fine && runCatching { manager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)) {
                    add(LocationManager.GPS_PROVIDER)
                }
                if (runCatching { manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)) {
                    add(LocationManager.NETWORK_PROVIDER)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    runCatching { manager.isProviderEnabled(LocationManager.FUSED_PROVIDER) }.getOrDefault(false)
                ) {
                    add(LocationManager.FUSED_PROVIDER)
                }
            }
            for (provider in candidateProviders) {
                val fresh = withTimeoutOrNull(timeoutMs / candidateProviders.size.coerceAtLeast(1)) {
                    suspendCancellableCoroutine<Location?> { cont ->
                        val signal = CancellationSignal()
                        cont.invokeOnCancellation { signal.cancel() }
                        try {
                            manager.getCurrentLocation(provider, signal, ContextCompat.getMainExecutor(context)) { loc ->
                                if (cont.isActive) cont.resume(loc)
                            }
                        } catch (_: SecurityException) {
                            if (cont.isActive) cont.resume(null)
                        } catch (_: Exception) {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                }
                if (fresh != null) {
                    return DeviceLocationOutcome.Granted(DeviceCoords(fresh.latitude, fresh.longitude))
                }
            }
        }
        return getLastKnownLocation(context)
    }

    fun haversineKm(a: DeviceCoords, b: DeviceCoords): Double {
        val r = 6371.0
        val dLat = Math.toRadians(b.latitude - a.latitude)
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val h = sin(dLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dLon / 2).pow(2)
        val c = 2 * asin(sqrt(h.coerceIn(0.0, 1.0)))
        return Math.round(r * c * 100.0) / 100.0
    }
}

/**
 * Maps & routing REST client supporting:
 * - Place search (reuses [MapsConnectorService]: Google Places API v1 when key set, else Nominatim)
 * - Nearby search around coordinates (Nominatim bounded viewbox)
 * - Directions & travel time (OSRM public HTTPS router, with graceful fallback URLs)
 */
class MapsGeoClient(
    private val nominatimBaseUrl: String = DEFAULT_NOMINATIM_BASE,
    private val osrmBaseUrl: String = DEFAULT_OSRM_BASE,
    private val overpassBaseUrl: String = DEFAULT_OVERPASS_BASE,
    private val allowLocalHttpForTesting: Boolean = false
) {
    private val cleanNominatim = nominatimBaseUrl.trimEnd('/')
    private val cleanOsrm = osrmBaseUrl.trimEnd('/')
    private val cleanOverpass = overpassBaseUrl.trimEnd('/')

    suspend fun searchNearby(
        query: String,
        coords: DeviceCoords,
        radiusKm: Double = 5.0,
        limit: Int = 8
    ): ConnectorResult<List<MapsPlaceResult>> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) {
            return@withContext ConnectorResult.Error("Provide a place category or name (e.g. 'coffee', 'river', 'pharmacy').", 400)
        }
        val effectiveRadius = radiusKm.coerceIn(0.5, 50.0)
        val osmTagFilter = matchOverpassFeatureTag(clean)
        val collected = mutableListOf<MapsPlaceResult>()

        // 1) Query Overpass API first for natural, water, transport, and POI features for true proximity.
        if (osmTagFilter != null) {
            val overpassHits = queryOverpassFeatures(
                tagFilters = osmTagFilter,
                coords = coords,
                radiusMeters = (maxOf(effectiveRadius, 15.0) * 1000.0).toInt().coerceAtMost(50_000),
                limit = limit.coerceIn(1, 15)
            )
            collected.addAll(overpassHits)
        }

        // 2) Query Nominatim bounded viewbox if we still want more/general results.
        if (collected.size < limit.coerceIn(1, 15)) {
            val delta = (effectiveRadius / 111.0)
            val left = coords.longitude - delta
            val right = coords.longitude + delta
            val top = coords.latitude + delta
            val bottom = coords.latitude - delta
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val url = "$cleanNominatim/search?format=jsonv2&q=$encoded&bounded=1&viewbox=$left,$top,$right,$bottom&limit=${limit.coerceIn(1, 15)}"
            var conn: HttpURLConnection? = null
            try {
                conn = openConnection(url)
                val code = conn.responseCode
                val body = readBody(conn)
                if (code !in 200..299 && collected.isEmpty()) {
                    return@withContext ConnectorResult.Error("Nearby search failed (HTTP $code).", code)
                }
                if (code in 200..299) {
                    val arr = JSONArray(body)
                    for (i in 0 until arr.length()) {
                        val p = arr.optJSONObject(i) ?: continue
                        val lat = p.optString("lat").toDoubleOrNull() ?: continue
                        val lon = p.optString("lon").toDoubleOrNull() ?: continue
                        val display = p.optString("display_name")
                        val name = p.optString("name").ifBlank { display.substringBefore(',').trim() }
                        collected.add(
                            MapsPlaceResult(
                                name = name.ifBlank { clean },
                                address = display,
                                latitude = lat,
                                longitude = lon,
                                mapsUrl = MapsConnectorService.buildGoogleMapsSearchUrl("$lat,$lon"),
                                category = p.optString("type").replace('_', ' ')
                            )
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: SocketTimeoutException) {
                if (collected.isEmpty()) return@withContext ConnectorResult.Error("Timed out searching nearby places.", 0)
            } catch (_: UnknownHostException) {
                if (collected.isEmpty()) return@withContext ConnectorResult.Error("No internet connection for maps search.", 0)
            } catch (e: IOException) {
                AppLog.w(TAG, "searchNearby IO error: ${e.javaClass.simpleName}")
                if (collected.isEmpty()) return@withContext ConnectorResult.Error("Network error while searching nearby places.", 0)
            } catch (e: Exception) {
                AppLog.w(TAG, "searchNearby error: ${e.javaClass.simpleName}")
                if (collected.isEmpty()) return@withContext ConnectorResult.Error("Failed to search nearby places.", 0)
            } finally {
                conn?.disconnect()
            }
        }

        // Deduplicate by lowercase name keeping the closest coordinate to user coords.
        val sortedClosest = collected
            .sortedBy { MapsLocationHelper.haversineKm(coords, DeviceCoords(it.latitude, it.longitude)) }
            .distinctBy { it.name.trim().lowercase(Locale.ROOT) }
            .take(limit.coerceIn(1, 15))
        ConnectorResult.Success(sortedClosest)
    }

    private fun matchOverpassFeatureTag(rawQuery: String): List<Pair<String, String>>? {
        val q = rawQuery.trim().lowercase(Locale.ROOT)
        return when {
            q.contains("river") || q.contains("نهر") -> listOf("waterway" to "river")
            q.contains("waterfall") || q.contains("شلال") -> listOf("waterway" to "waterfall")
            q.contains("stream") || q.contains("creek") || q.contains("وادي") -> listOf("waterway" to "stream")
            q.contains("lake") || q.contains("pond") || q.contains("بحيرة") -> listOf("natural" to "water")
            q.contains("beach") || q.contains("شاطئ") -> listOf("natural" to "beach")
            q.contains("peak") || q.contains("mountain") || q.contains("جبل") || q.contains("قمة") -> listOf("natural" to "peak")
            q.contains("airport") || q.contains("مطار") -> listOf("aeroway" to "aerodrome")
            q.contains("restaurant") || q.contains("food") || q.contains("مطعم") || q.contains("مطاعم") -> listOf("amenity" to "restaurant")
            q.contains("cafe") || q.contains("coffee") || q.contains("مقهى") || q.contains("قهوة") || q.contains("كافيه") -> listOf("amenity" to "cafe")
            q.contains("hotel") || q.contains("فندق") || q.contains("فنادق") -> listOf("tourism" to "hotel")
            q.contains("attraction") || q.contains("tourist") || q.contains("landmark") || q.contains("معلم") || q.contains("سياح") -> listOf("tourism" to "attraction")
            q.contains("park") || q.contains("حديقة") || q.contains("منتزه") -> listOf("leisure" to "park")
            q.contains("hospital") || q.contains("مستشفى") -> listOf("amenity" to "hospital")
            q.contains("pharmacy") || q.contains("صيدلية") -> listOf("amenity" to "pharmacy")
            q.contains("mosque") || q.contains("مسجد") || q.contains("جامع") -> listOf("amenity" to "place_of_worship")
            q.contains("gas") || q.contains("fuel") || q.contains("وقود") || q.contains("بنزين") -> listOf("amenity" to "fuel")
            q.contains("around me") || q.contains("nearby") || q.contains("what is here") || q.contains("حولي") || q.contains("بالقرب") -> listOf(
                "tourism" to "attraction",
                "leisure" to "park",
                "amenity" to "restaurant",
                "amenity" to "cafe"
            )
            else -> null
        }
    }

    private fun queryOverpassFeatures(
        tagFilters: List<Pair<String, String>>,
        coords: DeviceCoords,
        radiusMeters: Int,
        limit: Int
    ): List<MapsPlaceResult> {
        val clauses = tagFilters.joinToString(separator = "") { (k, v) ->
            "node[\"$k\"=\"$v\"](around:$radiusMeters,${coords.latitude},${coords.longitude});" +
                "way[\"$k\"=\"$v\"](around:$radiusMeters,${coords.latitude},${coords.longitude});" +
                "relation[\"$k\"=\"$v\"](around:$radiusMeters,${coords.latitude},${coords.longitude});"
        }
        val ql = "[out:json][timeout:10];($clauses);out center tags ${limit * 4};"
        var conn: HttpURLConnection? = null
        return try {
            val encoded = URLEncoder.encode(ql, "UTF-8")
            val url = "$cleanOverpass/api/interpreter?data=$encoded"
            conn = openConnection(url)
            if (conn.responseCode !in 200..299) return emptyList()
            val body = readBody(conn)
            val elements = JSONObject(body).optJSONArray("elements") ?: return emptyList()
            val fallbackCategory = tagFilters.firstOrNull()?.second ?: "place"
            buildList {
                for (i in 0 until elements.length()) {
                    val el = elements.optJSONObject(i) ?: continue
                    val tags = el.optJSONObject("tags") ?: continue
                    val name = tags.optString("name").ifBlank { tags.optString("name:en") }.trim()
                    if (name.isBlank()) continue
                    val center = el.optJSONObject("center")
                    val lat = center?.optDouble("lat") ?: el.optDouble("lat", Double.NaN)
                    val lon = center?.optDouble("lon") ?: el.optDouble("lon", Double.NaN)
                    if (lat.isNaN() || lon.isNaN()) continue
                    val categoryLabel = tags.optString("amenity")
                        .ifBlank { tags.optString("tourism") }
                        .ifBlank { tags.optString("waterway") }
                        .ifBlank { tags.optString("natural") }
                        .ifBlank { tags.optString("aeroway") }
                        .ifBlank { tags.optString("leisure") }
                        .ifBlank { fallbackCategory }
                        .replace('_', ' ')
                    add(
                        MapsPlaceResult(
                            name = name,
                            address = tags.optString("addr:street").ifBlank {
                                "${categoryLabel.replaceFirstChar { it.uppercase() }} near ${String.format(Locale.US, "%.4f, %.4f", lat, lon)}"
                            },
                            latitude = lat,
                            longitude = lon,
                            mapsUrl = MapsConnectorService.buildGoogleMapsSearchUrl("$lat,$lon"),
                            category = categoryLabel
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun geocodeSingle(query: String): ConnectorResult<Pair<String, DeviceCoords>> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) {
            return@withContext ConnectorResult.Error("Provide a valid location or address.", 400)
        }
        // Allow direct "lat,lon" coordinates without a geocoding round trip.
        parseLatLon(clean)?.let { return@withContext ConnectorResult.Success(clean to it) }
        val encoded = URLEncoder.encode(clean, "UTF-8")
        var conn: HttpURLConnection? = null
        try {
            conn = openConnection("$cleanNominatim/search?format=jsonv2&q=$encoded&limit=1")
            val code = conn.responseCode
            val body = readBody(conn)
            if (code !in 200..299) {
                return@withContext ConnectorResult.Error("Geocoding failed (HTTP $code).", code)
            }
            val arr = JSONArray(body)
            if (arr.length() == 0) {
                return@withContext ConnectorResult.Error("Location '$clean' was not found.", 404)
            }
            val first = arr.getJSONObject(0)
            val lat = first.optString("lat").toDoubleOrNull()
                ?: return@withContext ConnectorResult.Error("Invalid coordinates for '$clean'.", 404)
            val lon = first.optString("lon").toDoubleOrNull()
                ?: return@withContext ConnectorResult.Error("Invalid coordinates for '$clean'.", 404)
            val label = first.optString("display_name").ifBlank { clean }
            ConnectorResult.Success(label to DeviceCoords(lat, lon))
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: SocketTimeoutException) {
            ConnectorResult.Error("Timed out resolving location.", 0)
        } catch (_: UnknownHostException) {
            ConnectorResult.Error("No internet connection for geocoding.", 0)
        } catch (e: IOException) {
            ConnectorResult.Error("Network error while resolving location.", 0)
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun getDirections(
        originLabel: String,
        origin: DeviceCoords,
        destinationLabel: String,
        destination: DeviceCoords,
        mode: String = "driving"
    ): ConnectorResult<RouteSummary> = withContext(Dispatchers.IO) {
        val normalizedMode = when (mode.trim().lowercase(Locale.ROOT)) {
            "walking", "walk", "foot" -> "walking"
            "cycling", "bike", "bicycle" -> "cycling"
            else -> "driving"
        }
        val osrmProfile = when (normalizedMode) {
            "walking" -> "foot"
            "cycling" -> "bike"
            else -> "driving"
        }
        val url = "$cleanOsrm/route/v1/$osrmProfile/${origin.longitude},${origin.latitude};${destination.longitude},${destination.latitude}?overview=false&steps=true"
        var conn: HttpURLConnection? = null
        try {
            conn = openConnection(url)
            val code = conn.responseCode
            val body = readBody(conn)
            if (code !in 200..299) {
                return@withContext ConnectorResult.Error("Routing service returned HTTP $code.", code)
            }
            val obj = JSONObject(body)
            val routes = obj.optJSONArray("routes")
            if (routes == null || routes.length() == 0) {
                return@withContext ConnectorResult.Error("No route found between those locations.", 404)
            }
            val route = routes.getJSONObject(0)
            val distanceKm = route.optDouble("distance", 0.0) / 1000.0
            val durationMin = kotlin.math.ceil(route.optDouble("duration", 0.0) / 60.0).toInt().coerceAtLeast(1)
            val steps = mutableListOf<String>()
            val legs = route.optJSONArray("legs")
            if (legs != null && legs.length() > 0) {
                val legSteps = legs.getJSONObject(0).optJSONArray("steps") ?: JSONArray()
                for (i in 0 until minOf(legSteps.length(), 15)) {
                    val s = legSteps.optJSONObject(i) ?: continue
                    val name = s.optString("name").trim()
                    val maneuver = s.optJSONObject("maneuver")
                    val type = maneuver?.optString("type").orEmpty().replace('_', ' ').trim()
                    val mod = maneuver?.optString("modifier").orEmpty().trim()
                    val distM = s.optDouble("distance", 0.0).toInt()
                    val desc = listOf(type, mod, if (name.isNotBlank()) "onto $name" else "")
                        .filter { it.isNotBlank() }
                        .joinToString(" ")
                        .replaceFirstChar { it.uppercase() }
                    if (desc.isNotBlank()) {
                        steps.add("$desc (${distM}m)")
                    }
                }
            }
            val mapsDirUrl = "https://www.google.com/maps/dir/?api=1&origin=${origin.latitude},${origin.longitude}&destination=${destination.latitude},${destination.longitude}&travelmode=$normalizedMode"
            ConnectorResult.Success(
                RouteSummary(
                    originLabel = originLabel,
                    destinationLabel = destinationLabel,
                    mode = normalizedMode,
                    distanceKm = Math.round(distanceKm * 10.0) / 10.0,
                    durationMinutes = durationMin,
                    steps = steps,
                    directionsUrl = mapsDirUrl,
                    providerLabel = "OpenStreetMap OSRM"
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: SocketTimeoutException) {
            ConnectorResult.Error("Timed out calculating directions.", 0)
        } catch (_: UnknownHostException) {
            ConnectorResult.Error("No internet connection for directions.", 0)
        } catch (e: IOException) {
            AppLog.w(TAG, "getDirections IO error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Network error while calculating route.", 0)
        } catch (e: Exception) {
            AppLog.w(TAG, "getDirections error: ${e.javaClass.simpleName}")
            ConnectorResult.Error("Failed to calculate route.", 0)
        } finally {
            conn?.disconnect()
        }
    }

    private fun openConnection(urlStr: String): HttpURLConnection {
        val allowedLocal = allowLocalHttpForTesting &&
            (urlStr.startsWith("http://127.0.0.1:") || urlStr.startsWith("http://localhost:"))
        require(urlStr.startsWith("https://") || allowedLocal) { "Only HTTPS maps endpoints are permitted." }
        return (URL(urlStr).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            requestMethod = "GET"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "DuneAndroidApp/1.0")
        }
    }

    private fun readBody(conn: HttpURLConnection): String {
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        if (stream == null) return ""
        return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
    }

    private fun parseLatLon(raw: String): DeviceCoords? {
        val match = LAT_LON_REGEX.matchEntire(raw.trim()) ?: return null
        val lat = match.groupValues[1].toDoubleOrNull() ?: return null
        val lon = match.groupValues[2].toDoubleOrNull() ?: return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return DeviceCoords(lat, lon)
    }

    companion object {
        private const val TAG = "MapsGeoClient"
        private const val TIMEOUT_MS = 12_000
        const val DEFAULT_NOMINATIM_BASE = "https://nominatim.openstreetmap.org"
        const val DEFAULT_OSRM_BASE = "https://router.project-osrm.org"
        const val DEFAULT_OVERPASS_BASE = "https://overpass-api.de"
        private val LAT_LON_REGEX = Regex("^\\s*(-?\\d{1,2}(?:\\.\\d+)?)\\s*,\\s*(-?\\d{1,3}(?:\\.\\d+)?)\\s*$")
    }
}

/**
 * Builds the typed Maps [TypedConnectorToolProvider] (places, nearby, directions, travel time)
 * with graceful handling when runtime location permission is denied.
 */
object MapsConnectorTools {
    fun createProvider(
        confirmationGate: ConnectorConfirmationGate,
        mapsService: MapsConnectorService = MapsConnectorService(),
        geoClient: MapsGeoClient = MapsGeoClient(),
        apiKeyProvider: () -> String? = { ExternalConnectorCredentials.googleMapsApiKey },
        locationProvider: () -> DeviceLocationOutcome = { DeviceLocationOutcome.PermissionDenied },
        locationRequester: (suspend () -> DeviceLocationOutcome)? = null
    ): TypedConnectorToolProvider {
        suspend fun resolveDeviceLocation(): DeviceLocationOutcome =
            locationRequester?.invoke() ?: locationProvider()
        fun mapError(code: Int, message: String): ConnectorToolResult = when (code) {
            404 -> ConnectorToolResult.Error(ConnectorErrorCode.NOT_FOUND, message)
            400 -> ConnectorToolResult.Error(ConnectorErrorCode.INVALID_PARAMS, message)
            429 -> ConnectorToolResult.Error(ConnectorErrorCode.RATE_LIMITED, message)
            0 -> ConnectorToolResult.Error(ConnectorErrorCode.NETWORK_ERROR, message)
            else -> ConnectorToolResult.Error(ConnectorErrorCode.API_ERROR, message)
        }

        val specs = listOf(
            ConnectorToolSpec(
                name = "maps_search_places",
                description = "Search for places, addresses, restaurants, hotels, or landmarks by name or city.",
                parameters = mapOf(
                    "query" to Schema.string("Place name, address, or search phrase.")
                ),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "maps",
                execute = { args ->
                    val query = args.optString("query").trim()
                    when (val res = mapsService.searchPlaces(query, apiKeyProvider())) {
                        is ConnectorResult.Success -> {
                            val arr = JSONArray()
                            res.data.results.forEach { p ->
                                arr.put(
                                    JSONObject()
                                        .put("name", p.name)
                                        .put("address", p.address)
                                        .put("latitude", p.latitude)
                                        .put("longitude", p.longitude)
                                        .put("category", p.category)
                                        .put("rating", p.ratingLabel)
                                        .put("maps_url", p.mapsUrl)
                                )
                            }
                            ConnectorToolResult.Ok(
                                JSONObject()
                                    .put("provider", res.data.providerLabel)
                                    .put("count", arr.length())
                                    .put("places", arr)
                            )
                        }
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            ),
            ConnectorToolSpec(
                name = "maps_nearby_places",
                description = "Find nearby places (e.g. 'coffee', 'hospital', 'pharmacy') using device location when permitted, or around an explicit 'near' address/city.",
                parameters = mapOf(
                    "query" to Schema.string("What to search for (e.g. 'coffee shop', 'ATM')."),
                    "near" to Schema.string("Optional address or city if device location is unavailable or user specifies another area."),
                    "radius_km" to Schema.double("Search radius in kilometers (0.5-50, default 5).")
                ),
                optionalParameters = listOf("near", "radius_km"),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "maps",
                execute = { args ->
                    val query = args.optString("query").trim()
                    val near = args.optString("near").trim()
                    val radius = args.optDouble("radius_km", 5.0)
                    val coords = if (near.isNotBlank()) {
                        when (val g = geoClient.geocodeSingle(near)) {
                            is ConnectorResult.Success -> g.data.second
                            is ConnectorResult.Error -> return@ConnectorToolSpec mapError(g.code, g.message)
                        }
                    } else {
                        when (val loc = resolveDeviceLocation()) {
                            is DeviceLocationOutcome.Granted -> loc.coords
                            DeviceLocationOutcome.PermissionDenied -> {
                                return@ConnectorToolSpec ConnectorToolResult.Error(
                                    ConnectorErrorCode.PERMISSION_DENIED,
                                    "The user denied device location permission. Offer to search if they share a city or address in 'near'."
                                )
                            }
                            DeviceLocationOutcome.Unavailable -> {
                                return@ConnectorToolSpec ConnectorToolResult.Error(
                                    ConnectorErrorCode.NOT_FOUND,
                                    "Current device location could not be obtained (GPS/location services may be turned off). Ask the user to enable location services or provide a city/address."
                                )
                            }
                        }
                    }
                    when (val res = geoClient.searchNearby(query, coords, radiusKm = radius)) {
                        is ConnectorResult.Success -> {
                            val arr = JSONArray()
                            res.data.forEach { p ->
                                val distKm = MapsLocationHelper.haversineKm(coords, DeviceCoords(p.latitude, p.longitude))
                                arr.put(
                                    JSONObject()
                                        .put("name", p.name)
                                        .put("address", p.address)
                                        .put("latitude", p.latitude)
                                        .put("longitude", p.longitude)
                                        .put("distance_km", distKm)
                                        .put("category", p.category)
                                        .put("maps_url", p.mapsUrl)
                                )
                            }
                            ConnectorToolResult.Ok(
                                JSONObject()
                                    .put("query", query)
                                    .put("origin_lat", coords.latitude)
                                    .put("origin_lon", coords.longitude)
                                    .put("radius_km", radius)
                                    .put("count", arr.length())
                                    .put("places", arr)
                            )
                        }
                        is ConnectorResult.Error -> mapError(res.code, res.message)
                    }
                }
            ),
            ConnectorToolSpec(
                name = "maps_get_directions",
                description = "Calculate directions, distance, and travel time between an origin (or current device location if granted) and a destination.",
                parameters = mapOf(
                    "destination" to Schema.string("Destination address, place, or 'lat,lon'."),
                    "origin" to Schema.string("Optional starting address, place, or 'lat,lon'. Omit to use current device location."),
                    "mode" to Schema.enumeration(listOf("driving", "walking", "cycling"), "Travel mode (default driving).")
                ),
                optionalParameters = listOf("origin", "mode"),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "maps",
                execute = { args ->
                    val destQuery = args.optString("destination").trim()
                    val originQuery = args.optString("origin").trim()
                    val mode = args.optString("mode", "driving")
                    val (originLabel, originCoords) = if (originQuery.isNotBlank()) {
                        when (val g = geoClient.geocodeSingle(originQuery)) {
                            is ConnectorResult.Success -> g.data
                            is ConnectorResult.Error -> return@ConnectorToolSpec mapError(g.code, g.message)
                        }
                    } else {
                        when (val loc = resolveDeviceLocation()) {
                            is DeviceLocationOutcome.Granted -> "Current location" to loc.coords
                            DeviceLocationOutcome.PermissionDenied -> {
                                return@ConnectorToolSpec ConnectorToolResult.Error(
                                    ConnectorErrorCode.PERMISSION_DENIED,
                                    "The user denied device location permission. Offer to route if they provide a starting address. Direct link: ${MapsConnectorService.buildGoogleMapsDirectionsUrl(destQuery)}"
                                )
                            }
                            DeviceLocationOutcome.Unavailable -> {
                                return@ConnectorToolSpec ConnectorToolResult.Error(
                                    ConnectorErrorCode.NOT_FOUND,
                                    "Current device location could not be obtained (GPS/location services may be off). Ask the user for a starting address. Direct link: ${MapsConnectorService.buildGoogleMapsDirectionsUrl(destQuery)}"
                                )
                            }
                        }
                    }
                    val (destLabel, destCoords) = when (val g = geoClient.geocodeSingle(destQuery)) {
                        is ConnectorResult.Success -> g.data
                        is ConnectorResult.Error -> return@ConnectorToolSpec mapError(g.code, g.message)
                    }
                    val mapsDirUrl = "https://www.google.com/maps/dir/?api=1&origin=${originCoords.latitude},${originCoords.longitude}&destination=${destCoords.latitude},${destCoords.longitude}&travelmode=$mode"
                    when (val route = geoClient.getDirections(originLabel, originCoords, destLabel, destCoords, mode)) {
                        is ConnectorResult.Success -> ConnectorToolResult.Ok(
                            JSONObject()
                                .put("origin", route.data.originLabel)
                                .put("destination", route.data.destinationLabel)
                                .put("mode", route.data.mode)
                                .put("distance_km", route.data.distanceKm)
                                .put("duration_minutes", route.data.durationMinutes)
                                .put("steps", JSONArray(route.data.steps))
                                .put("directions_url", route.data.directionsUrl)
                                .put("provider", route.data.providerLabel)
                        )
                        is ConnectorResult.Error -> {
                            val straightKm = MapsLocationHelper.haversineKm(originCoords, destCoords)
                            ConnectorToolResult.Ok(
                                JSONObject()
                                    .put("origin", originLabel)
                                    .put("destination", destLabel)
                                    .put("mode", mode)
                                    .put("straight_line_km", straightKm)
                                    .put("routing_unavailable", true)
                                    .put("note", "Road routing was temporarily unavailable (${route.message}). Reported straight-line Haversine distance; open Google Maps for live turn-by-turn directions.")
                                    .put("directions_url", mapsDirUrl)
                                    .put("provider", "Haversine fallback")
                            )
                        }
                    }
                }
            ),
            ConnectorToolSpec(
                name = "maps_travel_time",
                description = "Estimate distance and travel time between two locations (or from current device location if permitted).",
                parameters = mapOf(
                    "destination" to Schema.string("Destination address, place, or 'lat,lon'."),
                    "origin" to Schema.string("Optional starting location; omit to use current device location."),
                    "mode" to Schema.enumeration(listOf("driving", "walking", "cycling"), "Travel mode (default driving).")
                ),
                optionalParameters = listOf("origin", "mode"),
                riskLevel = ToolRiskLevel.READ,
                untrustedSource = "maps",
                execute = { args ->
                    val destQuery = args.optString("destination").trim()
                    val originQuery = args.optString("origin").trim()
                    val mode = args.optString("mode", "driving")
                    val (originLabel, originCoords) = if (originQuery.isNotBlank()) {
                        when (val g = geoClient.geocodeSingle(originQuery)) {
                            is ConnectorResult.Success -> g.data
                            is ConnectorResult.Error -> return@ConnectorToolSpec mapError(g.code, g.message)
                        }
                    } else {
                        when (val loc = resolveDeviceLocation()) {
                            is DeviceLocationOutcome.Granted -> "Current location" to loc.coords
                            DeviceLocationOutcome.PermissionDenied -> {
                                return@ConnectorToolSpec ConnectorToolResult.Error(
                                    ConnectorErrorCode.PERMISSION_DENIED,
                                    "The user denied device location permission. Offer to estimate travel time if they share a starting address."
                                )
                            }
                            DeviceLocationOutcome.Unavailable -> {
                                return@ConnectorToolSpec ConnectorToolResult.Error(
                                    ConnectorErrorCode.NOT_FOUND,
                                    "Current device location could not be obtained (GPS/location services may be off). Ask for a starting address."
                                )
                            }
                        }
                    }
                    val (destLabel, destCoords) = when (val g = geoClient.geocodeSingle(destQuery)) {
                        is ConnectorResult.Success -> g.data
                        is ConnectorResult.Error -> return@ConnectorToolSpec mapError(g.code, g.message)
                    }
                    val mapsDirUrl = "https://www.google.com/maps/dir/?api=1&origin=${originCoords.latitude},${originCoords.longitude}&destination=${destCoords.latitude},${destCoords.longitude}&travelmode=$mode"
                    when (val route = geoClient.getDirections(originLabel, originCoords, destLabel, destCoords, mode)) {
                        is ConnectorResult.Success -> ConnectorToolResult.Ok(
                            JSONObject()
                                .put("origin", route.data.originLabel)
                                .put("destination", route.data.destinationLabel)
                                .put("mode", route.data.mode)
                                .put("distance_km", route.data.distanceKm)
                                .put("duration_minutes", route.data.durationMinutes)
                                .put("directions_url", route.data.directionsUrl)
                                .put("provider", route.data.providerLabel)
                        )
                        is ConnectorResult.Error -> {
                            val straightKm = MapsLocationHelper.haversineKm(originCoords, destCoords)
                            ConnectorToolResult.Ok(
                                JSONObject()
                                    .put("origin", originLabel)
                                    .put("destination", destLabel)
                                    .put("mode", mode)
                                    .put("straight_line_km", straightKm)
                                    .put("routing_unavailable", true)
                                    .put("note", "Road routing was temporarily unavailable (${route.message}). Reported straight-line Haversine distance; open Google Maps for live ETA.")
                                    .put("directions_url", mapsDirUrl)
                                    .put("provider", "Haversine fallback")
                            )
                        }
                    }
                }
            )
        )
        return TypedConnectorToolProvider(
            connector = ConnectorId.MAPS,
            statusProvider = { ConnectorConnectionStatus.CONNECTED },
            specs = specs,
            confirmationGate = confirmationGate,
            extraPromptRules = "CRITICAL: When the user asks for something near 'me' or 'my location' (e.g. closest river, nearby coffee, directions from here), NEVER ask them to tell you their city first — call `maps_nearby_places`, `maps_get_directions`, or `maps_travel_time` directly without `near`/`origin` so Dune automatically shows the location permission bottom sheet and fetches real device coordinates. Always include distances (`distance_km`) and Google Maps links from the tool output."
        )
    }
}
