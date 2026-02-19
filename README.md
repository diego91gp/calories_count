# CalorieLens (Android)

App Android profesional para estimar calorías de un plato usando IA a partir de una foto.
Incluye contador persistente diario, semanal, mensual y anual.

## Stack
- Kotlin + Jetpack Compose
- CameraX (captura de imagen)
- API de Gemini (`generateContent`) para análisis visual

## Requisitos
- Android Studio Iguana o superior
- JDK 17
- Android SDK (API 34)

## Configuración
1. Copia `local.properties.example` a `local.properties`.
2. Define:
   - `sdk.dir=/ruta/a/Android/Sdk`
   - `GEMINI_API_KEY=AIza...`
3. Abre la carpeta `CalorieLens` en Android Studio y espera el sync.

## Compilar APK debug
Desde Android Studio:
- `Build > Build Bundle(s) / APK(s) > Build APK(s)`

Por terminal (si tienes wrapper configurado):
```bash
./gradlew assembleDebug
```

APK generado en:
`app/build/outputs/apk/debug/app-debug.apk`

## Notas
- El modelo usado por defecto es `gemini-2.5-flash`.
- La respuesta del modelo se obliga a JSON con:
  - `totalCalories`
  - `confidence`
  - `summary`
- El resumen (`summary`) se solicita en espanol.
- Al analizar, la app muestra la foto capturada congelada mientras procesa la IA.
- La estimación es aproximada y depende de la calidad de la foto.
