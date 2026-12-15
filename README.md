# Sound Pad 9

Botonera de sonidos Android con diseño de 3 x 3, importación de audio local, fundido de salida y sets.

## Compilar
GitHub Actions ejecuta `gradle assembleDebug` al hacer push a `main` o manualmente desde Actions. El APK queda publicado como artefacto **Sound-Pad-9-debug**.

## Uso
- Toca **Añadir** bajo un pad para asignar nombre y fuente.
- Importa audio con el selector de archivos de Android.
- También puedes guardar una URL directa a un archivo de audio.
- Los enlaces de YouTube abren la aplicación o web oficial de YouTube; no se extrae audio.
- El control inferior ajusta el fundido de salida.

## Limitaciones iniciales
Esta es una primera versión funcional en desarrollo. Los sets y la persistencia de los nueve pads están implementados como base, pero la gestión de múltiples sets con contenido independiente y la edición avanzada se ampliarán en próximas versiones. El APK debe superar la compilación de GitHub Actions antes de considerarse verificado.
