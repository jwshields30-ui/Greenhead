# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class app.greenhead.core.** { *** Companion; }
-keepclasseswithmembers class app.greenhead.core.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class app.greenhead.core.**$$serializer { *; }
-dontwarn org.osmdroid.**
# Anthropic SDK (Jackson reflection) and the bird ID result types
-keep class com.anthropic.** { *; }
-keep class app.greenhead.android.birdid.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-dontwarn com.anthropic.**
-dontwarn com.fasterxml.jackson.**
-dontwarn okhttp3.**
-dontwarn org.slf4j.**
-dontwarn java.beans.**
