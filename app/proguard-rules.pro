# kotlinx.serialization and Room ship their own rules. These cover the navigation routes and JSON models,
# whose generated serializers are looked up by name.
-keepattributes *Annotation*, InnerClasses
-keepclassmembers @kotlinx.serialization.Serializable class com.stripcheck.app.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.stripcheck.app.data.db.AppDatabase_Impl { *; }
# Referenced by security-crypto's Tink, not present at run time.
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
# ML Kit makes its parts by class name. R8 now drops a constructor that no rule names, and then the app stops at its first start.
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
