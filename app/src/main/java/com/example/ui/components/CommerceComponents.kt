package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.SellerListingData
import com.example.model.ShoppingOffer
import com.example.model.ShoppingResultsData
import com.example.ui.theme.DuneTheme
import java.util.Locale

@Composable
fun ShoppingResultsInlineCard(
    data: ShoppingResultsData,
    wishlistIds: Set<String>,
    onToggleWishlist: (ShoppingOffer, String) -> Unit,
    onBuyNow: (ShoppingOffer) -> Unit,
    onOpenRetailerUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val soft = rememberSoftPremiumTokens()
    val fonts = DuneTheme.fonts
    val uiFont = if (data.isArabic) fonts.arabic else fonts.latin

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("shopping_results_card"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Whisper-clean monochrome search summary pill
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            SoftPremiumSmallCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 16.dp,
                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = soft.inkMuted,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = data.cliSearchFlag.ifBlank { data.query }.take(34),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = fonts.latin,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.5.sp,
                        textDirection = TextDirection.Content
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = soft.inkPrimary,
                    modifier = Modifier.weight(1f)
                )
                SoftPremiumPill(
                    text = "${data.offers.size} offers",
                    fontFamily = fonts.mono,
                    fontSize = 10.5.sp,
                    horizontalPadding = 9.dp,
                    verticalPadding = 3.dp,
                    textDirection = TextDirection.Ltr
                )
            }
        }

        Text(
            text = data.summary,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = uiFont,
                lineHeight = 23.sp,
                textDirection = TextDirection.Content
            ),
            color = soft.inkSecondary
        )

        // Horizontal carousel of elevated Minimal Soft Premium product cards
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            data.offers.forEach { offer ->
                ShoppingOfferCard(
                    offer = offer,
                    isArabic = data.isArabic,
                    isWishlisted = offer.id in wishlistIds,
                    onToggleWishlist = { size -> onToggleWishlist(offer, size) },
                    onBuyNow = { onBuyNow(offer) },
                    onOpenRetailerUrl = { onOpenRetailerUrl(offer.externalUrl) }
                )
            }
        }

        Text(
            text = if (data.isArabic) {
                "ملاحظة: الأسعار تقديرية؛ لإتمام الشراء الفعلي يتطلب فتح المتجر وتسجيل الدخول في حسابك لدى المتجر (مثل Amazon أو ASOS أو Noon)."
            } else {
                "Estimated listing summary. Tapping Buy now opens the retailer where signing into your store account is required."
            },
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = uiFont,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                textDirection = TextDirection.Content
            ),
            color = soft.inkMuted
        )
    }
}

@Composable
private fun ShoppingOfferCard(
    offer: ShoppingOffer,
    isArabic: Boolean,
    isWishlisted: Boolean,
    onToggleWishlist: (String) -> Unit,
    onBuyNow: () -> Unit,
    onOpenRetailerUrl: () -> Unit
) {
    val soft = rememberSoftPremiumTokens()
    val fonts = DuneTheme.fonts
    val uiFont = if (isArabic) fonts.arabic else fonts.latin
    var selectedSize by remember(offer.id) { mutableStateOf(offer.sizes.getOrNull(2) ?: "M") }

    Column(
        modifier = Modifier
            .width(276.dp)
            .softPremiumSurface(
                tokens = soft,
                cornerRadius = 26.dp,
                backgroundColor = soft.cardShell,
                elevation = soft.cardShadow
            )
            .padding(6.dp)
            .testTag("shopping_offer_${offer.id}")
    ) {
        // Crisp elevated inner panel containing retailer header + editorial details
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .softPremiumSurface(
                    tokens = soft,
                    cornerRadius = 21.dp,
                    backgroundColor = soft.cardSurface,
                    elevation = if (soft.isDark) 0.dp else 2.dp,
                    borderColor = soft.hairline.copy(alpha = if (soft.isDark) 0.08f else 0.05f)
                )
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(soft.subtleFill)
                    .padding(10.dp)
            ) {
                SoftPremiumIconWell(
                    size = 44.dp,
                    cornerRadius = 14.dp,
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ShoppingBag,
                        contentDescription = offer.title,
                        tint = soft.inkPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                // Clean monochrome retailer pill
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .clip(CircleShape)
                        .background(Color(0xEBFFFFFF))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = offer.retailer,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = fonts.latin,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            textDirection = TextDirection.Ltr
                        ),
                        maxLines = 1,
                        softWrap = false,
                        color = Color(0xFF0E0E10)
                    )
                }
                // Wishlist circular toggle
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .align(Alignment.TopEnd)
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(if (isWishlisted) Color(0xFF0E0E10) else Color(0xEBFFFFFF))
                        .clickable(role = Role.Button) { onToggleWishlist(selectedSize) }
                        .testTag("wishlist_toggle_${offer.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isWishlisted) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = if (isArabic) "إضافة للمفضلة" else "Save to wishlist",
                        tint = if (isWishlisted) Color.White else Color(0xFF0E0E10),
                        modifier = Modifier.size(17.dp)
                    )
                }

                if (offer.badge != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .clip(CircleShape)
                            .background(Color(0xE60E0E10))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = offer.badge,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = uiFont,
                                fontSize = 10.sp,
                                letterSpacing = 0.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            maxLines = 1,
                            softWrap = false,
                            color = Color.White
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = offer.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.5.sp,
                        lineHeight = 20.sp,
                        letterSpacing = 0.sp,
                        textDirection = TextDirection.Content
                    ),
                    color = soft.inkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = offer.shippingLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = uiFont,
                        fontSize = 11.5.sp,
                        letterSpacing = 0.sp
                    ),
                    color = soft.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                // Soft monochrome size pills strictly LTR
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        offer.sizes.forEach { sz ->
                            val picked = sz == selectedSize
                            SoftPremiumPill(
                                text = sz,
                                fontFamily = fonts.mono,
                                selected = picked,
                                fontSize = 10.5.sp,
                                horizontalPadding = 10.dp,
                                verticalPadding = 5.dp,
                                textDirection = TextDirection.Ltr,
                                onClick = { selectedSize = sz }
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
        }

        // Bottom dual-tone footer: Price + Rating pill + Confident Buy Now CTA
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "$${String.format(Locale.US, "%.2f", offer.priceUsd)}",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = fonts.latin,
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp,
                            letterSpacing = (-0.4).sp,
                            textDirection = TextDirection.Ltr
                        ),
                        maxLines = 1,
                        softWrap = false,
                        color = soft.inkPrimary
                    )
                    if (offer.originalPriceUsd != null) {
                        Text(
                            text = "$${String.format(Locale.US, "%.0f", offer.originalPriceUsd)}",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = fonts.latin,
                                textDecoration = TextDecoration.LineThrough,
                                fontSize = 12.sp,
                                textDirection = TextDirection.Ltr
                            ),
                            maxLines = 1,
                            softWrap = false,
                            color = soft.inkMuted
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(soft.cardSurface)
                            .border(0.5.dp, soft.hairline, CircleShape)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = soft.inkPrimary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "${offer.rating} (${offer.reviewCount})",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = fonts.mono,
                                fontSize = 10.2.sp,
                                textDirection = TextDirection.Ltr
                            ),
                            maxLines = 1,
                            softWrap = false,
                            color = soft.inkSecondary
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SoftPremiumPrimaryButton(
                    onClick = onBuyNow,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("buy_now_${offer.id}"),
                    height = 48.dp,
                    cornerRadius = 999.dp
                ) {
                    Text(
                        text = if (isArabic) "شراء الآن" else "Buy now",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            letterSpacing = 0.sp
                        ),
                        maxLines = 1,
                        softWrap = false,
                        color = soft.primaryInk
                    )
                }
                SoftPremiumSecondaryButton(
                    onClick = onOpenRetailerUrl,
                    modifier = Modifier.testTag("open_store_${offer.id}"),
                    height = 48.dp,
                    cornerRadius = 999.dp,
                    surfaceBg = soft.cardSurface
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = if (isArabic) "فتح في المتجر" else "Open on store",
                        tint = soft.inkPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun SellerDropshippingCard(
    listing: SellerListingData,
    onUpdateListing: (SellerListingData) -> Unit,
    onConnectStore: (name: String, platform: String, url: String) -> Unit,
    onOpenSupplierUrl: (String) -> Unit,
    onExportListingJson: (SellerListingData) -> Unit,
    modifier: Modifier = Modifier
) {
    val soft = rememberSoftPremiumTokens()
    val fonts = DuneTheme.fonts
    val uiFont = if (listing.isArabic) fonts.arabic else fonts.latin
    var showConnectDialog by remember { mutableStateOf(false) }
    var editingName by remember(listing.id, listing.productName) { mutableStateOf(listing.productName) }
    var editingDesc by remember(listing.id, listing.description) { mutableStateOf(listing.description) }
    var editingCost by remember(listing.id, listing.supplierCostUsd) {
        mutableStateOf(String.format(Locale.US, "%.2f", listing.supplierCostUsd))
    }
    var editingPrice by remember(listing.id, listing.retailPriceUsd) {
        mutableStateOf(String.format(Locale.US, "%.2f", listing.retailPriceUsd))
    }

    val fieldShape = RoundedCornerShape(14.dp)
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = soft.subtleFill.copy(alpha = 0.5f),
        unfocusedContainerColor = soft.subtleFill.copy(alpha = 0.45f),
        focusedBorderColor = soft.inkPrimary.copy(alpha = 0.45f),
        unfocusedBorderColor = soft.hairline,
        focusedTextColor = soft.inkPrimary,
        unfocusedTextColor = soft.inkPrimary,
        focusedLabelColor = soft.inkSecondary,
        unfocusedLabelColor = soft.inkMuted,
        cursorColor = soft.inkPrimary
    )

    SoftPremiumDualCard(
        modifier = modifier.testTag("seller_dropshipping_card"),
        outerCorner = 26.dp,
        innerCorner = 21.dp,
        topPadding = PaddingValues(18.dp),
        bottomPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        topContent = {
            // Store header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    SoftPremiumIconWell(size = 40.dp, cornerRadius = 13.dp) {
                        Icon(
                            imageVector = Icons.Outlined.Storefront,
                            contentDescription = null,
                            tint = soft.inkPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = listing.storeName.ifBlank {
                                if (listing.isArabic) "ربط متجرك الإلكتروني" else "Connect your store"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = uiFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp
                            ),
                            color = soft.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${listing.platform} · ${listing.storeUrl.ifBlank { "not set" }}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = fonts.mono,
                                fontSize = 10.5.sp
                            ),
                            color = soft.inkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                SoftPremiumPill(
                    text = if (listing.isArabic) "تعديل" else "Connect",
                    fontFamily = uiFont,
                    fontSize = 11.5.sp,
                    horizontalPadding = 12.dp,
                    verticalPadding = 6.dp,
                    onClick = { showConnectDialog = true }
                )
            }

            // Product summary & neutral profit / supplier row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(94.dp)
                        .height(104.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(soft.subtleFill),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ShoppingBag,
                        contentDescription = listing.productName,
                        tint = soft.inkPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(15.dp))
                            .background(soft.subtleFill)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (listing.isArabic) "صافي الربح التقديري" else "Est. Profit",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = uiFont,
                                fontSize = 11.sp
                            ),
                            color = soft.inkMuted
                        )
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "+$${String.format(Locale.US, "%.2f", listing.profitUsd)}",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = fonts.latin,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 17.sp,
                                        textDirection = TextDirection.Ltr
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    color = soft.inkPrimary
                                )
                                Text(
                                    text = "${listing.marginPercent}%",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = fonts.mono,
                                        fontSize = 11.sp,
                                        textDirection = TextDirection.Ltr
                                    ),
                                    color = soft.inkSecondary
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(soft.subtleFill)
                            .clickable(role = Role.Button) { onOpenSupplierUrl(listing.supplierUrl) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (listing.isArabic) "المورّد · ${listing.supplierName}" else "Supplier · ${listing.supplierName}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = uiFont,
                                fontWeight = FontWeight.Medium
                            ),
                            color = soft.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = soft.inkMuted,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            SoftPremiumDashedDivider()

            // Editable soft neutral fields
            OutlinedTextField(
                value = editingName,
                onValueChange = {
                    editingName = it
                    onUpdateListing(listing.copy(productName = it))
                },
                label = { Text(if (listing.isArabic) "اسم المنتج" else "Product title") },
                singleLine = true,
                shape = fieldShape,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = editingDesc,
                onValueChange = {
                    editingDesc = it
                    onUpdateListing(listing.copy(description = it))
                },
                label = { Text(if (listing.isArabic) "وصف المنتج" else "Description") },
                maxLines = 3,
                shape = fieldShape,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = editingCost,
                    onValueChange = { raw ->
                        editingCost = raw
                        raw.toDoubleOrNull()?.let { v ->
                            onUpdateListing(listing.copy(supplierCostUsd = v.coerceAtLeast(0.0)))
                        }
                    },
                    label = { Text(if (listing.isArabic) "التكلفة ($)" else "Cost ($)") },
                    singleLine = true,
                    shape = fieldShape,
                    colors = fieldColors,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = editingPrice,
                    onValueChange = { raw ->
                        editingPrice = raw
                        raw.toDoubleOrNull()?.let { v ->
                            onUpdateListing(listing.copy(retailPriceUsd = v.coerceAtLeast(0.0)))
                        }
                    },
                    label = { Text(if (listing.isArabic) "سعر البيع ($)" else "Price ($)") },
                    singleLine = true,
                    shape = fieldShape,
                    colors = fieldColors,
                    modifier = Modifier.weight(1f)
                )
            }
        },
        bottomContent = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Switch(
                        checked = listing.isPublished,
                        onCheckedChange = { pub -> onUpdateListing(listing.copy(isPublished = pub)) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = soft.primaryInk,
                            checkedTrackColor = soft.primaryBg,
                            uncheckedThumbColor = if (soft.isDark) soft.inkSecondary else Color.White,
                            uncheckedTrackColor = soft.subtleFillStrong,
                            uncheckedBorderColor = Color.Transparent
                        )
                    )
                    Text(
                        text = if (listing.isPublished) {
                            if (listing.isArabic) "جاهز للنشر" else "Ready to publish"
                        } else {
                            if (listing.isArabic) "مسودة محلية" else "Local draft"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = uiFont,
                            fontWeight = FontWeight.Medium
                        ),
                        color = if (listing.isPublished) soft.inkPrimary else soft.inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                SoftPremiumPrimaryButton(
                    onClick = { onExportListingJson(listing) },
                    modifier = Modifier.testTag("seller_export_json_button"),
                    height = 44.dp,
                    cornerRadius = 999.dp
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = soft.primaryInk,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        "JSON",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = fonts.mono,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = soft.primaryInk,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    )

    if (showConnectDialog) {
        var name by remember { mutableStateOf(listing.storeName) }
        var platform by remember { mutableStateOf(listing.platform.ifBlank { "Shopify" }) }
        var url by remember { mutableStateOf(listing.storeUrl) }
        val platforms = listOf("Shopify", "WooCommerce", "Salla", "Zid", "Custom")

        AlertDialog(
            onDismissRequest = { showConnectDialog = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = soft.cardSurface,
            titleContentColor = soft.inkPrimary,
            title = {
                Text(
                    text = if (listing.isArabic) "ربط متجرك الإلكتروني" else "Connect store",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = uiFont,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        platforms.forEach { p ->
                            SoftPremiumPill(
                                text = p,
                                fontFamily = fonts.latin,
                                selected = p == platform,
                                onClick = { platform = p }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(if (listing.isArabic) "اسم المتجر" else "Store name") },
                        singleLine = true,
                        shape = fieldShape,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text(if (listing.isArabic) "رابط المتجر" else "Store URL") },
                        placeholder = { Text("https://myshop.com") },
                        singleLine = true,
                        shape = fieldShape,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                SoftPremiumPrimaryButton(
                    onClick = {
                        onConnectStore(name.ifBlank { "My Store" }, platform, url)
                        onUpdateListing(
                            listing.copy(
                                storeName = name.ifBlank { "My Store" },
                                platform = platform,
                                storeUrl = url
                            )
                        )
                        showConnectDialog = false
                    },
                    height = 44.dp
                ) {
                    Text(
                        if (listing.isArabic) "حفظ" else "Save",
                        color = soft.primaryInk,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showConnectDialog = false }) {
                    Text(
                        if (listing.isArabic) "إلغاء" else "Cancel",
                        color = soft.inkSecondary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        )
    }
}
