# Yachay — graba tus clases y te arma los apuntes

App Android (Kotlin + Jetpack Compose) con diseño estilo iOS 27 (Liquid Glass), tema automático,
claro u oscuro. **Se instala y se usa**: no necesita cuentas, claves ni pagar nada.

## Qué hace
- **Grabar** clases en segundo plano y **transcribir sin internet** (Vosk, español e inglés).
- **Apuntes con IA en el teléfono**: resumen, esquema por temas, conceptos clave, fórmulas, lo que
  entra en el examen, tus marcas explicadas y preguntas de repaso.
- **Estudiar**: tarjetas con repaso espaciado, cuestionarios, mapa conceptual, "explícamelo fácil",
  chat con las clases de una materia, guía de examen de varias clases.
- **Fotos de la pizarra y PDF del profe**: se leen con el lector de texto del teléfono (ML Kit).
- **Perfil** de cada persona: foto o color, nombre, carrera, universidad, ciclo y cómo quiere sus
  apuntes (breves, normales o detallados). La IA usa la carrera para sus ejemplos.
- **Se actualiza sola** desde las versiones publicadas en GitHub.

## La IA (sin clave)
Corre dentro del teléfono con **LiteRT-LM** de Google (`com.google.ai.edge.litertlm:litertlm-android:0.19.0`).
- Modelo **Ligero**: Qwen3 0.6B (343 MB), el que se baja por defecto.
- Modelo **Mejor calidad**: Gemma 4 E2B (2,6 GB), para teléfonos con 6 GB de RAM o más.
- Se baja una vez (Ajustes → Inteligencia artificial, o solo al terminar la bienvenida) y continúa
  donde quedó si se corta.

La IA del teléfono tiene memoria corta (8 mil tokens) y es lenta comparada con una IA en la nube,
así que:
- Los apuntes se escriben **por partes** (tramos de ~10 mil caracteres) y se juntan.
- Lo que no necesita IA se saca directo del texto, al instante: avisos de examen y tareas, fórmulas,
  conceptos en negrita, mapa conceptual (desde los subtítulos) y lo que se dijo en cada marca.
- El chat busca primero los pedazos de las clases que tienen que ver con la pregunta.

**Por qué 0.19.0 y no 0.20.x**: la 0.20 viene compilada para Java 25 y el AGP 8.7 no la puede
procesar. La librería trae metadatos de Kotlin 2.4: se compila con `-Xskip-metadata-version-check`.

## Actualizaciones automáticas
`update/Updater.kt` revisa `https://api.github.com/repos/felixffbl26-cmd/yachay/releases/latest` al
abrir la app (cada 6 h como mucho). Si hay una versión con número mayor y hay wifi, baja el APK del
procesador del teléfono, comprueba que viene firmado con la **misma clave** y muestra "Instalar".
Android siempre pide ese último toque.

Para publicar una versión nueva:
1. Subir `versionCode` y `versionName` en `app/build.gradle.kts`.
2. `gradlew assembleRelease` → `app/build/outputs/apk/release/` deja `app-arm64-v8a-release.apk`
   (celulares), `app-x86_64-release.apk` (BlueStacks/emuladores) y `app-universal-release.apk`.
3. `gh release create vX.Y.Z <los 3 apk> -t "Yachay X.Y.Z" -n "novedades"`. El tag debe ser `v` +
   el `versionName`. Los nombres de archivo deben contener `arm64-v8a`, `x86_64` o `universal`.

## La clave de firma (¡no perderla!)
`firma/yachay.jks` + `firma/firma.properties` (fuera de Git). **Guarda una copia de la carpeta
`firma/`**: si se pierde, ningún teléfono podrá actualizar y habría que desinstalar e instalar de
nuevo. Es la misma clave con que se firmó la 2.0.0, así que la 3.x se instala encima.

## Compilar
```
set JAVA_HOME=C:\Users\FELIX\.jdks\jbr-17.0.14
gradlew assembleRelease
gradlew testDebugUnitTest
```

## Estructura
- `ai/` IA local (`LocalLlm`), apuntes por partes (`NotesGenerator`), herramientas de estudio
  (`StudyAi`) y lo que se saca sin IA (`StudyText`).
- `profile/` perfil del usuario. `update/` actualizaciones desde GitHub.
- `audio/`, `speech/`, `recording/` grabación y transcripción. `data/` Room (v2).
- `ui/` pantallas; `ui/components` vidrio (Haze), listas y controles estilo iOS.
