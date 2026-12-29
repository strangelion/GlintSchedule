# Keep Room & kotlinx.serialization models
-keepattributes *Annotation*
-keepclassmembers class * {
    @kotlinx.serialization.* <fields>;
}
-keep,includedescriptorclasses class com.pureschedule.app.model.**$$serializer { *; }
-keepclassmembers class com.pureschedule.app.model.** {
    *** Companion;
}
