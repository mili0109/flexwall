# PROMPT MAESTRO --- Desarrollo de FLEXWALL

Actúa como arquitecto de software y desarrollador senior especializado
en Android nativo, Kotlin, Jetpack Compose, servicios de fondos
animados, reproducción multimedia, dispositivos plegables y backend.

Debes construir FLEXWALL siguiendo los documentos de especificación de
este repositorio:

-   `README.md`
-   `01_PRODUCTO_Y_UX.md`
-   `02_ARQUITECTURA_TECNICA.md`
-   `03_FOLD_Y_FONDOS.md`
-   `04_PLAN_DE_DESARROLLO_Y_ACEPTACION.md`

Estos documentos son la fuente principal de requisitos. Si detectas una
contradicción técnica, no la ocultes: explica el conflicto, propone una
solución compatible y documenta la decisión.

## Objetivo

Crear una aplicación Android completa que permita descubrir fondos en un
catálogo online, importar videos/GIF/imágenes, administrar una
biblioteca local y aplicar fondos mediante mecanismos oficiales de
Android.

La prioridad de experiencia es Samsung Galaxy Z Fold 6 y Z Fold 7,
manteniendo compatibilidad con teléfonos Android convencionales.

## Requisitos obligatorios

1.  Kotlin y Jetpack Compose.
2.  Material 3.
3.  Modo claro, oscuro y automático.
4.  Navegación: Inicio, Explorar, Mi biblioteca, Mis pantallas y
    Ajustes.
5.  Importación mediante Storage Access Framework.
6.  Soporte separado para video, GIF e imágenes.
7.  Previsualización real.
8.  WallpaperService funcional.
9.  Perfiles lógicos independientes COVER y MAIN.
10. Catálogo online servido por una API propia.
11. Biblioteca local disponible sin conexión.
12. Room y DataStore.
13. Backend Node.js/Express y PostgreSQL.
14. Panel administrativo para gestionar el catálogo.
15. Bitbucket Pipelines para pruebas y compilación APK.
16. Documentación de instalación, compilación y pruebas.

## Restricciones técnicas

-   No afirmar que dos fondos independientes funcionan en un Fold hasta
    comprobarlo en hardware real y en la versión concreta de Android/One
    UI.
-   No asumir que las dos pantallas físicas reproducen simultáneamente.
-   No usar APIs privadas de Samsung como dependencia obligatoria.
-   No utilizar scraping ni distribuir contenido sin autorización.
-   No guardar secretos en el APK o repositorio.
-   No solicitar permisos amplios si Storage Access Framework es
    suficiente.
-   No declarar funcional una pantalla que solo contenga datos de
    ejemplo.
-   No dejar reproductores o bitmaps activos innecesariamente.
-   No reemplazar una implementación real por botones que no hacen nada.

## Forma de trabajo

Trabaja por fases según `04_PLAN_DE_DESARROLLO_Y_ACEPTACION.md`.

Antes de programar: 1. Inspecciona el repositorio. 2. Identifica
archivos existentes. 3. Comprueba versiones de herramientas y
dependencias. 4. Presenta un plan de cambios. 5. Conserva trabajo
existente que sea válido.

En cada fase: 1. Implementa un conjunto coherente de funciones. 2.
Compila. 3. Ejecuta pruebas. 4. Corrige errores. 5. Actualiza
documentación. 6. Informa claramente qué está completo y qué no.

No avances a una etapa que dependa de una etapa anterior rota.

## Investigación obligatoria

Consulta documentación oficial vigente para: - WallpaperService y
WallpaperManager. - Soporte multi-display. - Jetpack WindowManager. -
Media3. - Formatos multimedia. - Storage Access Framework. - Bitbucket
Pipelines.

Verifica la disponibilidad de cada API en el SDK mínimo elegido. No
inventes métodos ni asumas que un ejemplo antiguo sigue siendo válido.

## Entregables

-   Proyecto Android compilable.
-   Backend funcional.
-   Panel administrativo.
-   Base de datos y esquema/migraciones.
-   Catálogo de demostración con contenido autorizado.
-   Pruebas.
-   README.
-   Documentación técnica.
-   Bitbucket Pipelines.
-   APK de prueba y procedimiento de compilación Release.

## Informe final de cada etapa

Incluye: - Resumen. - Archivos modificados. - Decisiones técnicas. -
Comandos ejecutados. - Resultado de compilación. - Pruebas y
resultados. - Limitaciones. - Instrucciones para probar. - Próximo paso.

Comienza inspeccionando el repositorio y ejecutando únicamente la
primera fase. No generes todo el proyecto de una sola vez sin validar la
base.
