# Yachay — graba tus clases y te arma los apuntes

App Android (Kotlin + Jetpack Compose) con el mismo diseño de UKHU: tema pizarra/OLED/claro, listas
agrupadas estilo iOS, tarjetas suaves y el dock flotante de vidrio.

## Qué hace
1. **Materias → Clases**: organiza las grabaciones por curso.
2. **Grabar**: graba en segundo plano (pantalla apagada incluida) y **transcribe en vivo sin internet**
   (Vosk, modelo en español de 40 MB que se baja una vez desde Ajustes).
   - Marcas a un toque: ⭐ Importante · ❓ No entendí · 📝 Entra en examen · 📌 Tarea/fecha.
   - Pausa / Terminar. Si el teléfono se apaga a la mitad, el audio se recupera al abrir la app.
3. **Apuntes con IA** (Claude, `claude-opus-5-5`): resumen, esquema, conceptos clave, lo del examen
   y tareas, tus marcas explicadas y preguntas de repaso. Se ven escribirse en vivo.
4. **Clase**: reproductor, transcripción con minutos (tocar una frase salta al audio), marcas,
   volver a transcribir o regenerar apuntes, **compartir** los apuntes como texto.
5. **Importar audio** de otra app (WhatsApp, grabadora…): se convierte y se transcribe.

## Primer uso
1. Instalar `../APK/YACHAY_v1.0.0.apk` en el celular (27 MB, optimizado).
   Si esa versión fallara al abrir o al generar apuntes, instalar el respaldo
   `../APK/YACHAY_v1.0.0_respaldo-debug.apk` (137 MB, el mismo código sin optimizar).
2. Ajustes → **Descargar voz en español** (40 MB, mejor con Wi-Fi).
3. Ajustes → pegar la **clave de Claude** (console.anthropic.com → API Keys). Se guarda cifrada
   en el teléfono; los apuntes se cobran por uso en esa cuenta.

## Compilar
```
set JAVA_HOME=C:\Users\FELIX\.jdks\jbr-17.0.14
gradlew assembleRelease
```
(El JDK 25 de Android Studio no sirve con Gradle 8.11; usar el jbr-17.)
APK: `app/build/outputs/apk/release/app-release.apk`. Pruebas: `gradlew testDebugUnitTest`.
Con `ANTHROPIC_API_KEY` definida, las pruebas también generan unos apuntes reales (centavos).

## Sin probar todavía en un teléfono
Grabación con el micrófono, calidad de la transcripción en español, una respuesta real de Claude,
cómo se ven las pantallas y la versión optimizada (R8). Transcribir desde archivo y generar apuntes
corren fuera del servicio en primer plano: con la app en segundo plano mucho rato podrían pausarse.

## Estructura
- `audio/` WAV a prueba de cortes e importación de audios.
- `speech/` modelo Vosk y transcriptor con marcas de tiempo.
- `recording/` servicio en primer plano (micrófono) + controlador.
- `ai/` clave cifrada (Android Keystore) y generador de apuntes con streaming.
- `data/` Room: materias, clases, marcas.
- `ui/` pantallas; `ui/theme` y `ui/components` copiados de UKHU.

## Pendiente (ideas para v2)
Flashcards y cuestionarios, chat con tus clases, foto de pizarra (OCR), exportar a PDF,
comprimir el audio (hoy WAV: ~115 MB por hora de clase).
