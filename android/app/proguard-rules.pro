# AmneziaWG JNI layer must not be obfuscated
-keep class org.amnezia.awg.** { *; }
-keep class org.amnezia.awg.backend.** { *; }

# Our application classes must not be obfuscated
-keep class com.mts.syncservice.** { *; }
-keepclassmembers class com.mts.syncservice.** {
  *;
}

# Keep Flutter classes
-keep class io.flutter.** { *; }
-keep class io.flutter.embedding.** { *; }
-keep class io.flutter.plugin.** { *; }

# Keep JavaScript interface methods
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Keep native methods
-keepclasseswithmembernames class * {
    native <methods>;
}

# Keep enums
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep Parcelable implementations
-keep class * implements android.os.Parcelable {
    public static final android.os.Parcelable$Creator *;
}

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class okhttp3.** { *; }
-keep class okio.** { *; }

# Suppress warnings
-dontwarn java.lang.invoke.*
-dontwarn sun.misc.Unsafe
-dontwarn com.sun.jna.**
