import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
  alias(libs.plugins.firebase.crashlytics)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.nmakes.Dune"
    minSdk = 24
    targetSdk = 36
    // CI: GITHUB_RUN_NUMBER -> versionCode, APP_VERSION_NAME (from the git tag) -> versionName.
    // Local builds can override with -PVERSION_CODE / -PVERSION_NAME.
    versionCode = ((project.findProperty("VERSION_CODE") as String?) ?: System.getenv("GITHUB_RUN_NUMBER"))
      ?.trim()?.toIntOrNull()?.takeIf { it > 0 } ?: 1
    versionName = ((project.findProperty("VERSION_NAME") as String?) ?: System.getenv("APP_VERSION_NAME"))
      ?.trim()?.takeIf { it.isNotEmpty() } ?: "1.0.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    // Load optional .env overrides safely without letting secrets-gradle-plugin emit invalid empty literals.
    val dotEnvProps = Properties().apply {
      val envFile = rootProject.file(".env")
      if (envFile.isFile) {
        envFile.inputStream().use { load(it) }
      }
    }
    fun resolveEnvConfig(key: String): String {
      val raw = (project.findProperty(key) as String?)
        ?: dotEnvProps.getProperty(key)
        ?: System.getenv(key)
        ?: ""
      val unquoted = raw.trim().let { value ->
        if (value.length >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
          value.substring(1, value.length - 1)
        } else {
          value
        }
      }
      return unquoted.replace("\\", "\\\\").replace("\"", "\\\"")
    }

    // Dune Image Engine (Cloudflare Worker) base URL. Public endpoint, no secret inside.
    // Set via gradle.properties / -PIMAGE_ENGINE_URL=... or env IMAGE_ENGINE_URL (CI).
    buildConfigField("String", "IMAGE_ENGINE_URL", "\"${resolveEnvConfig("IMAGE_ENGINE_URL")}\"")
    buildConfigField("String", "ADMIN_EMAIL", "\"${resolveEnvConfig("ADMIN_EMAIL")}\"")
    // Dune Search Proxy (Cloudflare Worker) base URL. Public endpoint, no secret inside.
    buildConfigField("String", "SEARCH_PROXY_URL", "\"${resolveEnvConfig("SEARCH_PROXY_URL")}\"")
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
      configure<com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension> {
        mappingFileUploadEnabled = file("google-services.json").exists()
      }
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  lint { textReport = true; textOutput = file("build/reports/lint-results-debug.txt") }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
  ignoreList.add("IMAGE_ENGINE_URL")
  ignoreList.add("ADMIN_EMAIL")
  ignoreList.add("SEARCH_PROXY_URL")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  implementation(libs.androidx.biometric)
  // biometric 1.1.0 pulls an old fragment library that breaks Activity Result APIs
  // (lint error, and a "lower 16 bits for requestCode" crash). Force a modern one.
  implementation(libs.androidx.fragment.ktx)
  implementation(libs.androidx.work.runtime.ktx)
  implementation(libs.zxing.core)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.coil.compose)
  implementation(libs.firebase.ai)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.crashlytics)
  implementation(libs.firebase.analytics)
  implementation(libs.firebase.config)
  implementation(libs.firebase.functions)

  // Firebase Auth and Google Sign-In via Credential Manager:
  implementation(libs.firebase.auth)
  implementation(libs.billing.ktx)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation(libs.play.services.auth)
  implementation(libs.firebase.appcheck.playintegrity)
  implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  // Compose UI tests on Robolectric SDK 36 need Espresso 3.7+.
  testImplementation(libs.androidx.espresso.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.mockwebserver)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
}
