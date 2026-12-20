# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class app.greenhead.core.** { *** Companion; }
-keepclasseswithmembers class app.greenhead.core.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class app.greenhead.core.**$$serializer { *; }
-dontwarn org.osmdroid.**
