# Navigation Compose type-safe routes are serialized with kotlinx.serialization.
# Keep the generated serializers for route classes so R8 doesn't strip them.
-keep,includedescriptorclasses class dev.bplog.app.ui.navigation.**$$serializer { *; }
-keepclassmembers class dev.bplog.app.ui.navigation.** {
    *** Companion;
}
-keepclasseswithmembers class dev.bplog.app.ui.navigation.** {
    kotlinx.serialization.KSerializer serializer(...);
}
