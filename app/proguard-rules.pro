# Sin ofuscar: si algo falla en el teléfono, el error se lee con los nombres reales.
-dontobfuscate

# Vosk llama a su biblioteca nativa a través de JNA, que usa reflexión sobre estas clases.
-keep class org.vosk.** { *; }
-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.** { public *; }
-dontwarn java.awt.**
-dontwarn com.sun.jna.**

# La IA del teléfono (LiteRT-LM): la parte nativa llama de vuelta a estas clases por JNI y
# convierte mensajes con Gson.
-keep class com.google.ai.edge.litertlm.** { *; }
-keep class com.google.gson.** { *; }
-dontwarn com.google.ai.edge.litertlm.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
