# Keep Vosk / JNA native bindings
-keep class org.vosk.** { *; }
-keep class com.sun.jna.** { *; }
-dontwarn java.awt.**
-dontwarn javax.naming.**

# Keep ML Kit translation & language id models
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**

# Keep Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.cinemasub.livetranslate.**$$serializer { *; }
-keepclassmembers class com.cinemasub.livetranslate.** { *** Companion; }
-keepclasseswithmembers class com.cinemasub.livetranslate.** { kotlinx.serialization.KSerializer serializer(...); }

# Keep OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
