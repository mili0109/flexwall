# FLEXWALL --- Fondos animados y dispositivos plegables

## 1. Objetivo

Permitir que el usuario mantenga dos configuraciones lógicas
independientes:

-   COVER: configuración destinada a la pantalla exterior.
-   MAIN: configuración destinada a la pantalla interior.

Cada perfil debe conservar fondo, encuadre, escala y opciones de
reproducción.

## 2. Lo que se puede prometer

La aplicación puede: - Mantener dos perfiles independientes en su base
local. - Previsualizar cada perfil con proporciones diferentes. -
Utilizar WallpaperService para implementar fondos animados. - Investigar
y utilizar soporte de múltiples pantallas de Android cuando esté
disponible. - Guiar al usuario al selector de fondos del sistema.

La aplicación no debe prometer sin pruebas: - Asignación independiente
universal en todos los Fold. - Que One UI respete siempre dos
configuraciones distintas. - Que ambas pantallas físicas reproduzcan
simultáneamente mientras el dispositivo está abierto. - Que los
identificadores de pantalla permanezcan iguales tras reiniciar. - Que
una API pública permita controlar todos los comportamientos propios de
Samsung.

## 3. Estrategia técnica

Investigar las APIs públicas vigentes:

-   WallpaperService.
-   WallpaperService.Engine.
-   WallpaperManager.
-   WallpaperInfo.
-   Soporte de múltiples pantallas disponible en la versión objetivo.
-   getDisplayContext() cuando esté disponible.
-   Jetpack WindowManager para información de ventana y plegado.

Verificar las firmas y restricciones en la documentación correspondiente
a la versión de SDK seleccionada. No copiar ejemplos antiguos sin
comprobar compatibilidad.

## 4. Descubrimiento de pantallas

La aplicación debe distinguir entre: - Identidad lógica del perfil
Cover/Main. - Pantalla física o display detectado durante la sesión. -
Tamaño, densidad, orientación y características de la superficie.

No guardar el ID de display como identidad permanente del perfil. La
asociación debe recalcularse cuando cambien las pantallas, se
pliegue/despliegue el equipo o se reinicie.

## 5. Aplicación del fondo

Flujo propuesto:

1.  El usuario abre Mis pantallas.
2.  Selecciona Cover o Main.
3.  Selecciona un fondo de biblioteca o catálogo.
4.  Ajusta escala y posición.
5.  Ve una previsualización.
6.  FLEXWALL comprueba las capacidades disponibles.
7.  Si existe una ruta pública compatible, inicia el flujo de aplicación
    correspondiente.
8.  Si el sistema no permite elegir el perfil de forma independiente,
    explica la limitación y abre el selector del sistema para que el
    usuario complete la acción.
9.  La aplicación registra el resultado que pueda verificar, sin afirmar
    que se aplicó correctamente antes de recibir confirmación.

## 6. Motor de reproducción

Diseñar un motor por tipo de medio:

-   VideoRenderer.
-   GifRenderer.
-   ImageRenderer.

Cada instancia del motor debe gestionar su propia superficie y liberar
sus recursos en los eventos del ciclo de vida.

El motor debe responder a: - creación de superficie. - cambio de
tamaño. - visibilidad. - cambios de pantalla cuando proceda. -
destrucción. - interrupciones y restricciones del sistema.

Evitar reproductores duplicados para la misma superficie.

## 7. Proporciones y encuadre

No codificar dimensiones fijas del Fold 6 o Fold 7. Obtener las
dimensiones reales de la superficie y calcular el encuadre en tiempo de
ejecución.

Guardar posición en coordenadas normalizadas para permitir restaurar el
encuadre en diferentes tamaños.

## 8. Pruebas físicas obligatorias

Probar al menos: - Teléfono Android convencional. - Galaxy Z Fold 6. -
Galaxy Z Fold 7, si está disponible.

Casos: - Aplicar fondo con dispositivo plegado. - Aplicar fondo con
dispositivo desplegado. - Cambiar de estado plegado a desplegado. -
Reiniciar. - Cambiar orientación. - Cambiar resolución o escala de
pantalla. - Cambiar el fondo de un perfil. - Cambiar el fondo del otro
perfil. - Probar video, GIF e imagen. - Probar ahorro de batería. -
Probar archivo eliminado o URI revocado.

Registrar modelo, versión Android, versión One UI y resultado. No
declarar soporte independiente hasta completar estas pruebas.

## 9. Alternativa compatible

Si el sistema no permite asignar dos fondos distintos: - Mantener los
dos perfiles dentro de FLEXWALL. - Permitir previsualizar ambos. -
Ofrecer el selector del sistema para aplicar el fondo. - Explicar qué
perfil pudo aplicarse y qué acción falta. - No simular una asignación
que Android no realizó.

## 10. Referencias oficiales para consultar

-   Android WallpaperService:
    https://developer.android.com/reference/android/service/wallpaper/WallpaperService
-   Android WallpaperManager:
    https://developer.android.com/reference/android/app/WallpaperManager
-   Android multi-display:
    https://source.android.com/docs/core/display/multi_display
-   Jetpack WindowManager:
    https://developer.android.com/develop/ui/views/layout/foldables
-   Android media formats:
    https://developer.android.com/media/platform/supported-formats

Verificar la documentación vigente antes de implementar, porque las APIs
y restricciones pueden variar según versión de Android.
