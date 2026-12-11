# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# Keep data models used with Gson serialization
-keep class com.floating.clock.data.** { *; }
-keepclassmembers class com.floating.clock.data.** { *; }

# Keep Gson annotations and types
-keepattributes Signature
-keepattributes *Annotation*
-dontwarn com.google.gson.**
-keep class com.google.gson.** { *; }
