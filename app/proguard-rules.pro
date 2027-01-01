# Keep the yt-dlp Android bridge and its JNI/reflection entry points.
-keep class com.yausername.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
