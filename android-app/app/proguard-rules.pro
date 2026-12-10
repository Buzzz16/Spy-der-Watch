# Keep ONNX Runtime JNI classes
-keep class ai.onnxruntime.** { *; }

# Keep Kotlinx Serialization models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.spyderwatch.bandung.data.model.**$$serializer { *; }
-keepclassmembers class com.spyderwatch.bandung.data.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.spyderwatch.bandung.data.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.spyderwatch.bandung.data.update.**$$serializer { *; }
-keepclassmembers class com.spyderwatch.bandung.data.update.** {
    *** Companion;
}
-keepclasseswithmembers class com.spyderwatch.bandung.data.update.** {
    kotlinx.serialization.KSerializer serializer(...);
}
