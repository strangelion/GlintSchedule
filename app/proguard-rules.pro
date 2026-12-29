# Keep Room & kotlinx.serialization models
-keepattributes *Annotation*
-keepclassmembers class * {
    @kotlinx.serialization.* <fields>;
}
-keep,includedescriptorclasses class com.glintschedule.app.model.**$$serializer { *; }
-keepclassmembers class com.glintschedule.app.model.** {
    *** Companion;
}
