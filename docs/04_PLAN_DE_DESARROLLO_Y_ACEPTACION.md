# FLEXWALL --- Plan de desarrollo, pruebas y entrega

## 1. Metodología

Desarrollar por etapas. Cada etapa debe terminar con compilación,
pruebas y documentación. No avanzar ocultando errores importantes de una
etapa anterior.

## 2. Fases

### Fase 1 --- Fundación Android y diseño

-   Crear proyecto Kotlin.
-   Configurar Gradle.
-   Configurar Compose y Material 3.
-   Implementar temas claro, oscuro y automático.
-   Implementar navegación principal.
-   Crear Inicio, Explorar, Biblioteca, Mis pantallas y Ajustes.
-   Adaptar layouts a ventanas compactas y expandidas.

**Salida:** APK navegable con interfaz consistente.

### Fase 2 --- Biblioteca e importación

-   Integrar Storage Access Framework.
-   Importar imagen, GIF y video.
-   Validar formato.
-   Guardar metadatos en Room.
-   Guardar preferencias en DataStore.
-   Implementar favoritos, historial y eliminación.
-   Gestionar permisos URI persistentes.

**Salida:** biblioteca local real y funcional.

### Fase 3 --- Previsualización y reproducción

-   Implementar video con Media3.
-   Implementar GIF con biblioteca compatible.
-   Implementar imágenes.
-   Previsualización a pantalla completa.
-   Bucle, silencio por defecto y controles de vista previa.
-   Liberación de recursos y tratamiento de errores.

**Salida:** vista previa funcional para los formatos soportados.

### Fase 4 --- WallpaperService

-   Declarar el servicio correctamente en Manifest.
-   Implementar Engine.
-   Implementar renderizadores.
-   Administrar superficies y ciclo de vida.
-   Integrar flujo de previsualización y aplicación del sistema.
-   Probar en dispositivos físicos.

**Salida:** al menos un fondo real del sistema funcionando en cada
formato soportado.

### Fase 5 --- Perfiles Fold

-   Crear perfiles Cover y Main.
-   Guardar ajustes independientes.
-   Investigar soporte de múltiples pantallas.
-   Integrar WindowManager.
-   Detectar capacidades.
-   Implementar ruta compatible alternativa.
-   Probar Fold 6 y Fold 7 cuando sea posible.

**Salida:** perfiles independientes comprobados; documentar límites de
aplicación real en One UI.

### Fase 6 --- Backend y catálogo

-   Crear API Express.
-   Configurar PostgreSQL.
-   Crear almacenamiento multimedia.
-   Crear categorías, etiquetas y metadatos.
-   Implementar búsqueda y paginación.
-   Implementar descargas.
-   Añadir validación y protección administrativa.
-   Cargar contenido autorizado de demostración.

**Salida:** catálogo online conectado y descargable.

### Fase 7 --- Panel administrativo

-   Acceso protegido.
-   Alta y edición de fondos.
-   Carga de miniaturas y archivos.
-   Categorías y etiquetas.
-   Licencias y atribución.
-   Publicar, despublicar y retirar fondos.

**Salida:** administración del catálogo sin recompilar el APK.

### Fase 8 --- Optimización y calidad

-   Pruebas de memoria.
-   Pruebas de batería.
-   Pruebas de rendimiento.
-   Pruebas de archivos grandes.
-   Pruebas sin Internet.
-   Pruebas de URI revocadas.
-   Pruebas de interrupciones y cambios de pantalla.
-   Corrección de accesibilidad.

**Salida:** versión candidata a publicación.

### Fase 9 --- Bitbucket y entrega

-   Crear repositorio.
-   Añadir README y documentación.
-   Añadir .gitignore.
-   Configurar Bitbucket Pipelines.
-   Ejecutar pruebas y compilación.
-   Publicar APK como artefacto.
-   Versionar con etiquetas.
-   Documentar instalación y actualización.

**Salida:** código fuente y APK reproducible.

## 3. Criterios de aceptación

### Interfaz

-   [ ] Modo claro.
-   [ ] Modo oscuro.
-   [ ] Tema automático.
-   [ ] Navegación funcional.
-   [ ] Adaptación a ventana compacta y expandida.
-   [ ] Estados vacíos, carga y error.

### Biblioteca

-   [ ] Importar MP4 compatible.
-   [ ] Importar GIF compatible.
-   [ ] Importar JPG/PNG/WebP.
-   [ ] Previsualizar.
-   [ ] Marcar favoritos.
-   [ ] Eliminar.
-   [ ] Mantener acceso a archivos tras reinicio cuando el permiso
    persistente lo permita.

### Motor

-   [ ] Fondo de video real.
-   [ ] Fondo GIF real.
-   [ ] Fondo de imagen.
-   [ ] Reproducción en bucle.
-   [ ] Audio apagado por defecto.
-   [ ] Recursos liberados correctamente.
-   [ ] Errores recuperables.

### Fold

-   [ ] Perfil Cover.
-   [ ] Perfil Main.
-   [ ] Configuración separada.
-   [ ] Previsualización con proporciones correctas.
-   [ ] Pruebas físicas documentadas.
-   [ ] Limitaciones de One UI comunicadas con claridad.

### Catálogo

-   [ ] Listado remoto.
-   [ ] Categorías.
-   [ ] Búsqueda.
-   [ ] Detalle.
-   [ ] Descarga.
-   [ ] Uso sin conexión después de descargar.
-   [ ] Licencias y atribución disponibles.

### Entrega

-   [ ] Compilación Debug.
-   [ ] Compilación Release.
-   [ ] Pruebas automatizadas.
-   [ ] Pipeline funcional.
-   [ ] APK disponible como artefacto.
-   [ ] README de instalación.
-   [ ] Sin secretos en Git.

## 4. Bitbucket Pipelines

El pipeline debe: 1. Obtener el código. 2. Configurar JDK compatible con
el Gradle Wrapper. 3. Ejecutar pruebas unitarias. 4. Compilar APK Debug.
5. Publicar el APK como artefacto. 6. Para etiquetas de versión,
ejecutar el flujo Release.

No incluir keystore, contraseñas ni tokens en el repositorio. Usar
variables seguras de Bitbucket para firma y despliegue. Si no hay claves
configuradas, generar una compilación de prueba sin firma de
publicación.

## 5. Estrategia de versiones

-   0.1.0: interfaz y navegación.
-   0.2.0: biblioteca e importación.
-   0.3.0: previsualización y reproductores.
-   0.4.0: WallpaperService.
-   0.5.0: perfiles Fold y pruebas.
-   0.8.0: catálogo online.
-   0.9.0: optimización y correcciones.
-   1.0.0: primera versión estable.

Las versiones son hitos orientativos, no promesas de fechas.

## 6. Formato del informe de cada fase

Al finalizar cada fase, el agente debe entregar:

-   Archivos creados o modificados.
-   Funcionalidades terminadas.
-   Funcionalidades pendientes.
-   Comandos ejecutados.
-   Resultado de compilación.
-   Pruebas realizadas y resultados.
-   Errores conocidos.
-   Pasos para probar manualmente.
-   Próxima fase propuesta.

## 7. Definición de terminado

Una funcionalidad solo está terminada cuando: - Tiene implementación
real. - No depende de datos simulados salvo que esté etiquetada como
demo. - Tiene manejo de errores. - Ha sido probada. - Está
documentada. - No rompe funcionalidades existentes.
