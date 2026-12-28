# FLEXWALL --- Arquitectura técnica

## 1. Stack recomendado

  -----------------------------------------------------------------------
  Área                                Tecnología
  ----------------------------------- -----------------------------------
  Lenguaje                            Kotlin

  UI                                  Jetpack Compose

  Componentes                         Material 3

  Arquitectura                        MVVM con separación por capas

  Base local                          Room

  Preferencias                        DataStore

  Video                               AndroidX Media3

  Imágenes                            Coil

  GIF                                 Decodificador compatible con
                                      animación, evaluado e integrado por
                                      separado

  Red                                 Retrofit y OkHttp

  Inyección                           Hilt

  Adaptación plegable                 Jetpack WindowManager

  Backend                             Node.js y Express

  Base remota                         PostgreSQL

  Archivos multimedia                 Almacenamiento compatible con S3

  CI                                  Bitbucket Pipelines
  -----------------------------------------------------------------------

Antes de fijar versiones, consultar las versiones estables compatibles
entre sí y documentarlas en el proyecto. Evitar versiones alpha/beta
salvo justificación técnica.

## 2. Arquitectura Android

Separar presentación, dominio y datos. La estructura puede organizarse
inicialmente en paquetes dentro de un único módulo Android y extraerse a
módulos Gradle cuando el proyecto lo justifique.

``` text
app/src/main/java/com/flexwall/
├── core/
│   ├── common/
│   ├── designsystem/
│   └── permissions/
├── data/
│   ├── database/
│   ├── datastore/
│   ├── remote/
│   └── repository/
├── domain/
│   ├── model/
│   ├── repository/
│   └── usecase/
├── feature/
│   ├── home/
│   ├── explore/
│   ├── library/
│   ├── preview/
│   ├── fold/
│   └── settings/
├── media/
│   ├── video/
│   ├── gif/
│   └── image/
└── wallpaper/
    ├── service/
    ├── engine/
    ├── renderer/
    └── manager/
```

## 3. Responsabilidades

### Presentación

Pantallas Compose, navegación, estados de carga, errores y eventos del
usuario.

### Dominio

Modelos y casos de uso independientes de Android UI y de proveedores
remotos.

### Datos

Repositorios que coordinan Room, DataStore, API y almacenamiento local.

### Media

Adaptadores separados para video, GIF e imágenes. No asumir que un único
reproductor soporta todos los formatos.

### Wallpaper

Servicio de fondos animados, motores, renderizadores y coordinación de
recursos.

## 4. Modelo de datos

### Wallpaper

-   id: identificador estable.
-   title: título.
-   description: descripción opcional.
-   categoryId: categoría.
-   mediaType: VIDEO, GIF o IMAGE.
-   mimeType: tipo MIME.
-   source: REMOTE o LOCAL.
-   thumbnailUri: miniatura.
-   mediaUri: URI o referencia al archivo.
-   width y height: dimensiones.
-   durationMs: duración cuando aplique.
-   author: autor.
-   license: licencia.
-   attribution: atribución requerida.
-   createdAt: fecha de registro.

### ScreenProfile

-   profileId: COVER o MAIN.
-   wallpaperId: fondo asignado.
-   scaleMode: modo de escala.
-   positionX y positionY: posición normalizada.
-   muted: audio desactivado por defecto.
-   loopEnabled: reproducción en bucle.
-   qualityMode: ahorro, equilibrado o alta calidad.

No usar un identificador efímero de pantalla como identidad permanente
del perfil.

## 5. Base de datos local

Tablas sugeridas:

-   wallpapers.
-   categories.
-   favorites.
-   downloads.
-   local_media.
-   screen_profiles.
-   playback_settings.
-   history.

Definir claves, índices, relaciones y migraciones de Room. Las
migraciones deben probarse; no borrar la base de datos del usuario para
resolver cambios de esquema.

## 6. Gestión multimedia

### Video

Usar Media3 para decodificación y reproducción. El renderizador del
fondo debe gestionar correctamente superficies y ciclo de vida.
Investigar el soporte de la versión elegida para renderizar sobre la
superficie requerida por WallpaperService.

### GIF

Implementar un adaptador específico para GIF. Evaluar decodificación por
fotogramas, memoria, rendimiento y licencias de la biblioteca. Evitar
cargar todos los fotogramas en memoria si el archivo es grande.

### Imagen

Usar Coil para miniaturas y vistas previas. Para el servicio de fondo,
elegir un mecanismo de renderizado estable y controlar tamaño de bitmap.

### Recursos

-   Liberar reproductores al detener o destruir el motor.
-   No mantener decodificadores activos cuando no se necesitan.
-   Manejar archivos corruptos o inaccesibles.
-   Evitar duplicar descargas.
-   Limitar caché y ofrecer su limpieza.
-   No almacenar videos completos en memoria.

## 7. Backend del catálogo

Backend inicial: Node.js + Express + PostgreSQL.

Separar: - API pública de lectura. - API administrativa protegida. -
Servicio de almacenamiento de objetos. - Validación de metadatos y
archivos. - Registro de licencias y atribuciones.

No exponer credenciales de almacenamiento ni claves administrativas
dentro del APK.

### Endpoints públicos

  ------------------------------------------------------------------------------
  Método                  Ruta                           Función
  ----------------------- ------------------------------ -----------------------
  GET                     /api/wallpapers                Listar y paginar fondos

  GET                     /api/wallpapers/:id            Detalle

  GET                     /api/categories                Categorías

  GET                     /api/search                    Buscar

  GET                     /api/featured                  Destacados

  GET                     /api/trending                  Populares

  GET                     /api/wallpapers/:id/download   Obtener enlace temporal
                                                         o descarga autorizada
  ------------------------------------------------------------------------------

Agregar paginación, filtros, límites de tamaño, códigos de error
consistentes y versionado de API.

### Modelo remoto

Tablas sugeridas: - wallpapers. - categories. - tags. -
wallpaper_tags. - authors. - licenses. - downloads o métricas agregadas.

No recopilar datos personales innecesarios. La primera versión no
requiere cuenta de usuario.

## 8. Seguridad

-   HTTPS obligatorio en producción.
-   Validar MIME real y tamaño de los archivos subidos.
-   Proteger rutas administrativas mediante autenticación.
-   No incluir secretos en el repositorio ni APK.
-   Aplicar límites de peticiones.
-   Validar entradas.
-   Utilizar URLs temporales para objetos privados cuando corresponda.
-   Mantener dependencias actualizadas.
-   Registrar errores sin exponer datos sensibles.

## 9. Configuración y entornos

Separar: - local. - staging. - production.

Usar variables de entorno y configuración segura para URLs. El APK de
producción no debe contener secretos de servidor.

## 10. Decisiones pendientes de validar

-   Versión mínima de Android según dispositivos objetivo.
-   Versiones estables de dependencias.
-   Biblioteca GIF elegida.
-   Compatibilidad de Media3 con el renderizado de WallpaperService.
-   Estrategia exacta de selección Cover/Main en One UI.
-   Proveedor de almacenamiento S3 y costos.
-   Dominio y alojamiento del backend.
