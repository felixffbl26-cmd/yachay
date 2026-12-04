# Sin ofuscar: si algo falla en el teléfono, el error se lee con los nombres reales.
-dontobfuscate

# Vosk llama a su biblioteca nativa a través de JNA, que usa reflexión sobre estas clases.
-keep class org.vosk.** { *; }
-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.** { public *; }
-dontwarn java.awt.**
-dontwarn com.sun.jna.**

# Dependencias opcionales que el SDK de Claude (OkHttp/Jackson) referencia pero no usa en Android.
-dontwarn org.slf4j.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn java.beans.**
-dontwarn org.w3c.dom.bootstrap.DOMImplementationRegistry
-dontwarn com.google.auto.value.AutoValue
