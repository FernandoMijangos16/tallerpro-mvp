# kotlinx.serialization: conserva los serializadores de los DTOs
-keepattributes *Annotation*, InnerClasses
-keep,includedescriptorclasses class com.tallerpro.app.data.remote.dto.**$$serializer { *; }
-keepclassmembers class com.tallerpro.app.data.remote.dto.** { *** Companion; }
