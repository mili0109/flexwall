# FLEXWALL --- Documentación del proyecto

**Versión del documento:** 1.0\
**Fecha:** 27 de diciembre de 2026\
**Plataforma objetivo:** Android, con prioridad para Samsung Galaxy Z
Fold 6 y Z Fold 7.

## 1. Visión general

FLEXWALL será una aplicación Android de fondos de pantalla que permitirá
descubrir fondos desde un catálogo online, importar archivos personales,
organizarlos en una biblioteca y aplicarlos como fondos del sistema
cuando Android y el fabricante lo permitan.

La experiencia visual tomará como referencia la organización de
Wallpaper Engine, simplificada con una interfaz minimalista, moderna y
adaptable.

## 2. Objetivos principales

-   Ofrecer modo claro, oscuro y seguimiento del tema del sistema.
-   Permitir importar imágenes, GIF y videos compatibles.
-   Proporcionar un catálogo online administrado mediante un backend
    propio.
-   Mantener una biblioteca local utilizable sin conexión.
-   Diseñar perfiles de configuración separados para la pantalla
    exterior (Cover) y la interior (Main) de dispositivos plegables.
-   Aplicar fondos mediante mecanismos oficiales de Android.
-   Entregar código fuente, documentación y APK compilable desde
    Bitbucket Pipelines.

## 3. Principios no negociables

1.  No presentar una maqueta como funcionalidad terminada.
2.  No prometer capacidades de Samsung/Android que no hayan sido
    probadas en un dispositivo real.
3.  No utilizar APIs privadas de Samsung como requisito obligatorio.
4.  Respetar licencias, derechos de autor y condiciones de las fuentes
    de contenido.
5.  Evitar permisos amplios cuando Android Storage Access Framework sea
    suficiente.
6.  Liberar reproductores, superficies y memoria correctamente.
7.  Mantener la aplicación útil sin conexión para la biblioteca local.

## 4. Documentos de esta carpeta

-   `01_PRODUCTO_Y_UX.md`: funcionalidades, navegación y diseño.
-   `02_ARQUITECTURA_TECNICA.md`: arquitectura Android, backend, datos y
    motor multimedia.
-   `03_FOLD_Y_FONDOS.md`: estrategia de pantallas plegables y límites
    técnicos.
-   `04_PLAN_DE_DESARROLLO_Y_ACEPTACION.md`: fases, pruebas, Bitbucket y
    criterios de entrega.
-   `PROMPT_MAESTRO.md`: instrucciones listas para entregar a un agente
    de programación.

## 5. Alcance de la primera versión

La primera versión debe incluir la aplicación Android, importación y
reproducción local de medios, motor de fondos, perfiles Cover/Main,
catálogo online funcional y una forma documentada de administrar el
catálogo.

La autenticación de usuarios y la sincronización entre dispositivos no
son requisitos de la primera versión. La arquitectura puede permitir
incorporarlas más adelante.

## 6. Advertencia técnica importante

Android ofrece mecanismos para servicios de fondos animados y para
administrar motores asociados a pantallas. Sin embargo, la asignación
independiente de un fondo a la pantalla exterior y otro a la interior de
un Galaxy Z Fold no debe darse por garantizada de forma universal. La
implementación debe verificar el comportamiento real de Android y One UI
en cada modelo objetivo y ofrecer un flujo alternativo mediante el
selector del sistema cuando sea necesario.

Tampoco debe prometerse que ambas pantallas físicas permanecerán
encendidas y reproduciendo animaciones simultáneamente cuando el
dispositivo está abierto. El objetivo principal es conservar dos
configuraciones y aplicar la que corresponda a la pantalla activa,
dentro de las capacidades del dispositivo.
