# Decisiones técnicas

- **GitHub Actions en lugar de Bitbucket Pipelines.** La especificación pedía Bitbucket; el propietario pidió GitHub. El flujo cubre los mismos pasos: pruebas, APK como artefacto y Release por etiqueta.
- **Android 10 (API 29) como mínimo.** `ImageDecoder` y `AnimatedImageDrawable` decodifican GIF y WebP animado sin cargar todos los fotogramas y sin otra biblioteca. Fold 6 y Fold 7 quedan muy por encima.
- **Un único dibujante OpenGL (`GlStage`).** Android no deja que un códec, EGL y un `Canvas` se turnen sobre la misma `Surface`. Todo pasa por una textura, así que video, GIF e imagen comparten encuadre y la vista previa usa el mismo motor que el fondo.
- **Reintento de video por software.** Si el decodificador de hardware falla, `VideoRenderer` lo intenta una vez con uno de software.
- **El perfil se elige por la forma de la superficie, no por modelo ni `displayId`.** Proporción menor de 1,65 → Main; mayor → Cover. Se recalcula cada vez que cambia la superficie. Si el perfil está vacío, se usa el otro.
- **Room con cuatro tablas** (`wallpapers`, `favorites`, `history`, `screen_profiles`). `downloads` y `local_media` serían columnas repetidas de `wallpapers`; las categorías son del servidor y los ajustes de reproducción globales están en DataStore.
- **Los archivos importados no se copian.** Se conserva el permiso SAF y se lee el original. Si el usuario lo borra o lo mueve, la app lo avisa.
- **Kotlin 2.4.x.** Hilt 2.61 todavía no lee metadatos de Kotlin 2.5.
- **PGlite solo en desarrollo y pruebas.** Es PostgreSQL compilado a WebAssembly. Producción exige `DATABASE_URL`, y CI prueba además contra PostgreSQL real.
- **El panel mide el video y saca la miniatura en el navegador**, así el servidor no necesita ffmpeg. El servidor vuelve a comprobar el tipo real del archivo por su contenido.
