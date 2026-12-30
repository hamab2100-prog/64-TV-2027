# 64 TV Release R8 / ProGuard Configuration
# Note: mapping.txt is generated in app/build/outputs/mapping/release/mapping.txt
# and is NEVER packaged inside the APK.

-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations, AnnotationDefault

# Strip verbose/debug/info logs from release builds to prevent metadata leakage
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# ExoPlayer / Media3 rules
-keep class androidx.media3.common.** { *; }
-keep class androidx.media3.exoplayer.** { *; }
-keep class androidx.media3.ui.** { *; }
-dontwarn androidx.media3.**

# OkHttp & Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }

# Moshi (used by MediaModel @JsonClass)
-keep class com.squareup.moshi.** { *; }
-dontwarn com.squareup.moshi.**
-keepclassmembers class * {
    @com.squareup.moshi.JsonClass *;
}
-keep class com.example.data.MediaModel { *; }
-keep class com.example.data.MediaModelJsonAdapter { *; }

# Room Entities & Database
-keep class * extends androidx.room.RoomDatabase
-keep class com.example.data.PlaylistItem { *; }
-keep class com.example.data.FootballMatch { *; }
-dontwarn androidx.room.**

# Serializable data models & CloudStream bridge
-keepclassmembers class * implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}
-keep class com.example.plugins.PluginHostController { *; }
-keep class com.example.plugins.PluginHostController$DecodedPluginRef { *; }

# CS3 plugins resolve these AndroidX/UI classes from the parent classloader at runtime.
# Keep them in minified release builds because plugin DEX references are not visible to R8.
-keep class androidx.preference.** { *; }
-keep class androidx.fragment.** { *; }
-keep class androidx.appcompat.** { *; }
-keep class com.google.android.material.** { *; }
-dontwarn androidx.preference.**
-dontwarn androidx.fragment.**
-dontwarn androidx.appcompat.**
-dontwarn com.google.android.material.**

# Coroutines & reflection metadata
-dontwarn kotlinx.coroutines.**
-dontwarn java.lang.invoke.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
