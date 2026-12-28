<p align="center"><img src="app/src/main/res/drawable-nodpi/logo.webp" alt="FLEXWALL" width="220"></p>

# FLEXWALL

Fondos de pantalla animados (video y GIF) y estáticos para Android, con un perfil para la pantalla exterior (**Cover**) y otro para la interior (**Main**) de los plegables.

## Descargar el APK

1. Abre la pestaña **Actions** de este repositorio y entra en la última ejecución correcta de **Compilar APK**.
2. En **Artifacts**, descarga **FLEXWALL** y descomprímelo. (`FLEXWALL-debug` es para desarrollo: pesa más, va más lento y permite servidores HTTP locales.)
3. Pasa el `.apk` al móvil, ábrelo y permite instalar apps de ese origen.

Requiere Android 10 o superior. Mientras no configures una firma propia, cada compilación de GitHub usa una clave de prueba distinta: para pasar de una a otra hay que desinstalar antes la anterior, y con ella se pierde la biblioteca. Con la [firma Release](docs/COMPILACION_Y_ENTREGA.md#firma-release) configurada, las actualizaciones se instalan encima.

## Qué incluye

| Parte | Carpeta | Tecnología |
| --- | --- | --- |
| App Android | `app/` | Kotlin, Compose, Material 3, Room, DataStore, Media3, Hilt |
| API del catálogo | `backend/` | Node.js, Express, PostgreSQL, almacenamiento local o S3 |
| Panel administrativo | `backend/public/admin/` | HTML y JavaScript, servido por la API en `/admin/` |
| Fondos de demostración | `demo-content/` | Obra original del proyecto, CC0 1.0 |

La app funciona sin servidor con los fondos incluidos y los archivos que importes. El catálogo online necesita que despliegues `backend/` y pongas su dirección en **Ajustes → Servidor FLEXWALL**.

## Desarrollo

App (JDK 17 o superior y Android SDK):

```bash
./gradlew testDebugUnitTest assembleDebug
```

Backend (Node.js 22 o superior; en desarrollo no hace falta instalar PostgreSQL):

```bash
cd backend
npm ci
cp .env.example .env   # define ADMIN_PASSWORD
npm run seed           # carga los fondos de demostración
npm run dev            # http://localhost:3000/admin/
```

Desde el emulador, el servidor local es `http://10.0.2.2:3000`. HTTP solo se permite en la compilación Debug.

## Documentación

- [Estado y pruebas](docs/ESTADO.md): qué está comprobado y qué falta.
- [Decisiones técnicas](docs/DECISIONES.md)
- [Compilación, firma y despliegue](docs/COMPILACION_Y_ENTREGA.md)
- Especificación original: [visión](docs/00_VISION_GENERAL.md), [producto](docs/01_PRODUCTO_Y_UX.md), [arquitectura](docs/02_ARQUITECTURA_TECNICA.md), [Fold](docs/03_FOLD_Y_FONDOS.md), [plan](docs/04_PLAN_DE_DESARROLLO_Y_ACEPTACION.md)
