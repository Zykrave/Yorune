# Add project specific ProGuard rules here.
# See http://developer.android.com/guide/developing/tools/proguard.html

# Preserve metadata/annotations needed by Moshi, Retrofit, and Kotlin reflection
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# LibVLC JNI callbacks & native bindings
-keep class org.videolan.libvlc.** { *; }

# Moshi @JsonClass models and KSP-generated adapters (GitHubUpdateChecker & BackupRestoreManager)
-keep @com.squareup.moshi.JsonClass class * { *; }
-keepclassmembers @com.squareup.moshi.JsonClass class * {
    @com.squareup.moshi.Json <fields>;
    <init>(...);
}
-keep class com.zykrave.yorune.**JsonAdapter {
    public <init>(com.squareup.moshi.Moshi);
}

# Retrofit GitHub API interface annotations
-keepclassmembers,allowshrinking,allowobfuscation interface com.zykrave.yorune.data.media.** {
    @retrofit2.http.* <methods>;
}

# Keep enum names/lookups for DataStore parseEnum(...) and backup serialization
-keepclassmembers enum com.zykrave.yorune.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep SourceFile/LineNumberTable for readable release crash stack traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
