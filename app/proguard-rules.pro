# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# Keep data models used with Gson serialization
-keep class com.floating.clock.data.** { *; }
-keepclassmembers class com.floating.clock.data.** { *; }

# Keep Gson annotations, TypeToken subclasses, and generic metadata under R8 full mode
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes *Annotation*
-dontwarn com.google.gson.**
-keep class com.google.gson.** { *; }
-keep class * extends com.google.gson.reflect.TypeToken { *; }
-keepclassmembers class * extends com.google.gson.reflect.TypeToken { *; }

# R8 Full Mode compatibility for Room (used transitively by WorkManager / GMA SDK)
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keepclassmembers class * extends androidx.room.RoomDatabase {
    *;
}
