# Keep stack traces readable and symbolicated in Play Console / Firebase Crashlytics after R8.
-keepattributes Exceptions,InnerClasses,Signature,Deprecated,SourceFile,LineNumberTable,*Annotation*,EnclosingMethod
-renamesourcefileattribute SourceFile

# Standard Android @Keep contract for any reflected / serialized classes or members.
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# Preserve enum values()/valueOf() used by Firestore serialization and Schema/enum name lookups.
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Preserve Kotlin metadata so reflection/serialization libraries and Kotlin reflection stay intact.
-keep class kotlin.Metadata { *; }

# Firestore model classes and data structures (com.example.security.* & com.example.model.*)
# Field names, constructors, and getters/setters must survive R8 if mapped or serialized by Firestore.
-keep class com.example.security.** { *; }
-keep class com.example.model.** { *; }
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.DocumentId <methods>;
    @com.google.firebase.firestore.ServerTimestamp <fields>;
    @com.google.firebase.firestore.ServerTimestamp <methods>;
    @com.google.firebase.firestore.Exclude <fields>;
    @com.google.firebase.firestore.Exclude <methods>;
}
-keep @com.google.firebase.firestore.IgnoreExtraProperties class * { *; }

# Firebase AI Logic (uses kotlinx.serialization & reflection internally for Gemini JSON payloads/schemas)
-keep class com.google.firebase.ai.** { *; }
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault

# Kotlin Coroutines (preserve MainDispatcherLoader / CoroutineExceptionHandler service loaders)
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.debug.**

# Credential Manager / Google ID Sign-In (ServiceLoader & reflection-based credential providers)
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# AndroidX BiometricPrompt CryptoObject & key callbacks
-keep class androidx.biometric.** { *; }

# Keep crash-reporting metadata/annotations used by Firebase Crashlytics
-keepattributes *Annotation*,SourceFile,LineNumberTable

# Strip verbose/debug/info logging from release builds (matches BuildConfig.DEBUG gating).
# Warnings/errors go through AppLog, which sanitizes them (no e-mails, tokens or URIs).
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
-assumenosideeffects class com.example.security.AppLog {
    public *** v(...);
    public *** d(...);
    public *** i(...);
}

# WorkManager / Room (prevent R8 full mode from stripping WorkDatabase / RoomDatabase_Impl constructors invoked via reflection at startup)
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep class androidx.work.impl.WorkDatabase_Impl {
    <init>();
}
-keep class androidx.work.impl.WorkDatabase {
    *;
}
-keep class * extends androidx.work.Worker
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# OkHttp & Jsoup (AI Browser HTTP client and HTML parser)
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn org.jsoup.**
-keep class com.example.browser.models.** { *; }

# Analytics wrapper: event/param names are string constants, nothing reflective; keep nothing extra.
