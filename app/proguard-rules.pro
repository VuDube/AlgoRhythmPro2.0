# AlgoRhythm Pro R8 configuration

-keepattributes *Annotation*, InnerClasses, Signature, Exceptions

# Moshi codegen adapters
-keep class **JsonAdapter { *; }
-keepnames @com.squareup.moshi.JsonClass class * implements java.lang.AutoCloseable
-keepnames @com.squareup.moshi.JsonClass class *
-keepclassmembers @com.squareup.moshi.JsonClass class * { <init>(...); <fields>; }

# Retrofit
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn javax.annotation.**
-dontwarn kotlin.Unit
-dontwarn retrofit2.KotlinExtensions
-dontwarn retrofit2.KotlinExtensions$*
-if interface * { @retrofit2.http.* <methods>; }
-keep,allowobfuscation interface <1>

# OkHttp
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Coroutines
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }

# TensorFlow-like reflection guards not needed; keep Room entities/DAO names for diagnostics
-keepnames class com.algorhythm.pro.model.** { *; }
