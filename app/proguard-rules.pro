# Hardened R8 Obfuscation & Anti-Reverse-Engineering Configuration
-optimizationpasses 5
-allowaccessmodification
-repackageclasses 'o'
-overloadaggressively
-mergeinterfacesaggressively

# Strip all debugging metadata, source file names, and line numbers in release builds
-renamesourcefileattribute SourceFile
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,AnnotationDefault

# Strip all android.util.Log calls in release builds to hide internal flow and diagnostics
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
}

# Strip Kotlin debug intrinsics and println
-assumenosideeffects class kotlin.jvm.internal.Intrinsics {
    public static void checkParameterIsNotNull(...);
    public static void checkNotNullParameter(...);
    public static void checkExpressionValueIsNotNull(...);
    public static void checkNotNullExpressionValue(...);
}

# Keep Moshi generated adapters & DTOs used for Erlang backend JSON serialization
-keepclassmembers class com.developersforrum.company.app.data.remote.dto.** {
    <fields>;
    <init>(...);
}
-keep @com.squareup.moshi.JsonClass class * { *; }
-keep class * extends com.squareup.moshi.JsonAdapter { *; }

# Keep JNI native bridge signatures if native C++ library is linked
-keepclasseswithmembernames,includedescriptorclasses class com.developersforrum.company.app.core.NativeCoreBridge {
    native <methods>;
}

# Credential Manager & Google Identity Services
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**
