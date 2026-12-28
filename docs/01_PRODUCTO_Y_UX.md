# FLEXWALL --- Especificación de producto y experiencia de usuario

## 1. Identidad del producto

**Nombre:** FLEXWALL\
**Descripción:** gestor minimalista de fondos de pantalla estáticos y
animados, con catálogo online y experiencia adaptada a dispositivos
plegables.

### Personalidad visual

-   Minimalista, moderna y discreta.
-   Inspiración funcional en Wallpaper Engine, sin copiar su interfaz.
-   Priorizar el contenido visual y las previsualizaciones.
-   Evitar paneles recargados, botones redundantes y animaciones
    decorativas excesivas.
-   Tipografía legible y jerarquía visual consistente.

## 2. Temas

Implementar tres opciones:

-   Claro.
-   Oscuro.
-   Automático, siguiendo el tema del sistema.

El tema oscuro debe contemplar superficies muy oscuras adecuadas para
pantallas AMOLED, manteniendo contraste suficiente en texto, iconos,
estados y controles.

Guardar la preferencia en DataStore.

## 3. Navegación principal

La navegación principal tendrá cinco secciones:

### Inicio

-   Fondos destacados.
-   Añadidos recientemente.
-   Selecciones editoriales.
-   Acceso a categorías.
-   Acceso rápido a biblioteca y perfiles de pantalla.

### Explorar

-   Catálogo remoto.
-   Búsqueda por título y etiquetas.
-   Filtros por categoría, formato y orientación.
-   Orden por recientes y populares.
-   Detalle de cada fondo.
-   Previsualización y descarga.

### Mi biblioteca

-   Fondos descargados.
-   Archivos importados.
-   Favoritos.
-   Historial.
-   Filtros por formato.
-   Acciones para renombrar, eliminar o volver a previsualizar.

### Mis pantallas

-   Perfil Cover.
-   Perfil Main.
-   Fondo asignado a cada perfil.
-   Previsualización adaptada.
-   Ajuste de escala y posición.
-   Estado de compatibilidad y método de aplicación.
-   Acción para abrir el selector de fondos del sistema.

### Ajustes

-   Tema.
-   Calidad de reproducción.
-   Preferencia de FPS, si es compatible.
-   Uso de datos móviles para descargas.
-   Gestión de caché.
-   Almacenamiento.
-   Información y licencias.

## 4. Importación de medios

Utilizar Android Storage Access Framework para que el usuario elija
archivos sin solicitar acceso general al almacenamiento.

Formatos objetivo:

  Tipo        Formatos
  ----------- --------------------------------------------------
  Video       MP4 y WebM cuando el dispositivo los decodifique
  Animación   GIF
  Imagen      JPEG, PNG y WebP

La compatibilidad efectiva depende de los códecs y capacidades del
dispositivo. La aplicación debe validar el archivo y mostrar un mensaje
claro cuando no pueda reproducirlo.

Al importar:

1.  Abrir selector de archivos.
2.  Validar tipo y legibilidad.
3.  Conservar permiso URI persistente cuando esté disponible.
4.  Extraer metadatos y miniatura.
5.  Permitir previsualización.
6.  Guardar el registro en la biblioteca.
7.  No duplicar archivos innecesariamente.

## 5. Previsualización

La vista previa debe permitir:

-   Reproducción de video o GIF.
-   Pausa y reanudación dentro de la aplicación.
-   Silenciar audio; el audio debe estar desactivado por defecto.
-   Simular proporción de pantalla exterior e interior.
-   Ajustar modo de escala.
-   Cambiar posición y encuadre.
-   Confirmar antes de abrir el selector del sistema.

La previsualización dentro de FLEXWALL no equivale a que el fondo ya
esté aplicado al sistema.

## 6. Modos de escala

Ofrecer como mínimo:

-   Ajustar: mostrar todo el contenido, pudiendo dejar bandas.
-   Rellenar: ocupar toda la superficie, recortando lo necesario.
-   Estirar: adaptar a toda la superficie; advertir que puede deformar
    la imagen.
-   Personalizado: permitir ajuste de escala y posición si la
    implementación lo soporta.

Guardar los ajustes por perfil de pantalla.

## 7. Catálogo online

Categorías iniciales sugeridas:

-   Abstractos.
-   Espacio.
-   Naturaleza.
-   Minimalistas.
-   Tecnología.
-   Cyberpunk.
-   Anime y arte ilustrado con derechos o licencias verificadas.

Cada elemento debe tener título, descripción opcional, categoría,
etiquetas, tipo de medio, dimensiones, duración cuando aplique,
miniatura, URL de contenido, autor y datos de licencia/atribución.

No incorporar scraping no autorizado ni contenido cuya licencia no
permita su distribución.

## 8. Accesibilidad y usabilidad

-   Áreas táctiles adecuadas.
-   Descripciones accesibles para iconos.
-   Contraste suficiente.
-   Escalado de texto del sistema.
-   Estados vacíos explicativos.
-   Mensajes de error accionables.
-   Confirmación antes de eliminar contenido.
-   Compatibilidad con orientación y tamaños de ventana variables.

## 9. Diseño adaptable

La interfaz debe responder a:

-   Teléfonos convencionales.
-   Galaxy Z Fold plegado.
-   Galaxy Z Fold desplegado.
-   Cambios de tamaño de ventana.
-   Orientación vertical y horizontal.

Usar las APIs de Jetpack WindowManager para conocer características de
ventana plegable cuando corresponda. No basar el diseño únicamente en un
ancho fijo ni en detectar el modelo por nombre.
