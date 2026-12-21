# Shevery / Shizuku binder & provider APIs
-keep class com.hamondev.shevery.** { *; }
-keep class rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }
-dontwarn com.hamondev.shevery.**
-dontwarn rikka.shizuku.**
-dontwarn moe.shizuku.**

# Piene serializable config models & kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.piene.app.model.**$$serializer { *; }
-keepclassmembers class com.piene.app.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.piene.app.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.piene.app.model.** { *; }
-keep class com.piene.app.extension.** { *; }

# Strip debug/verbose logs from release builds
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
}
