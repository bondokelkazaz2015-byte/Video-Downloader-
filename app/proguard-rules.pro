# Keep the yt-dlp Android bridge and its JNI/reflection entry points.
-keep class com.yausername.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# The engine unpacks Python with commons-compress and reads JSON with Jackson.
# Both create classes by reflection, so R8 must not remove or rename them.
-keep class org.apache.commons.compress.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-dontwarn org.apache.commons.compress.**
-dontwarn com.fasterxml.jackson.**
