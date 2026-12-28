# Compilación, firma y despliegue

## GitHub Actions

`.github/workflows/android.yml` se ejecuta en cada push y pull request: prueba el backend contra PostgreSQL, ejecuta las pruebas unitarias y lint, y publica dos artefactos: `FLEXWALL` (Release optimizado, el recomendado) y `FLEXWALL-debug`.

Al subir una etiqueta `v*` también compila Release y crea una versión en **Releases** con el APK:

```bash
git tag v0.8.0
git push origin v0.8.0
```

Sin firma configurada, el APK se firma con la clave de depuración y su nombre termina en `-prueba`: se puede instalar, pero no publicar en una tienda ni actualizar desde otra compilación.

## Firma Release

1. Crea la clave en tu equipo y guarda una copia segura. Si la pierdes, no podrás actualizar la app instalada:

   ```bash
   keytool -genkeypair -v -keystore flexwall.jks -alias flexwall -keyalg RSA -keysize 4096 -validity 10000
   ```

2. En GitHub, **Settings → Secrets and variables → Actions**, crea:
   - `FLEXWALL_KEYSTORE_BASE64`: el archivo en base64 (PowerShell: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("flexwall.jks"))`)
   - `FLEXWALL_KEYSTORE_PASSWORD`
   - `FLEXWALL_KEY_ALIAS`
   - `FLEXWALL_KEY_PASSWORD`

`.gitignore` excluye `*.jks` y `*.keystore`. Nunca los subas.

## Dirección del catálogo en el APK

Define la variable de repositorio `FLEXWALL_API_URL` (**Settings → Secrets and variables → Actions → Variables**) para que el APK ya venga apuntando a tu servidor. En local: `./gradlew assembleDebug -Pflexwall.apiUrl=https://api.ejemplo.com`.

## Desplegar el backend

Con Docker, desde `backend/`, con `POSTGRES_PASSWORD`, `ADMIN_PASSWORD` (12 caracteres o más) y `SIGNING_SECRET` en `.env`:

```bash
docker compose up -d --build
docker compose exec api node src/seed.js   # opcional: fondos de demostración
```

Las migraciones se aplican al arrancar. Pon delante un proxy con HTTPS (en producción la sesión del panel solo viaja por HTTPS) y ajusta `TRUST_PROXY=1`. Con `S3_BUCKET` y sus credenciales, los archivos van a un almacenamiento compatible con S3. Todas las variables están en `backend/.env.example`.

## API

`/api/v1` (y `/api` como alias): `GET /wallpapers` (`page`, `limit`, `q`, `category`, `type`, `orientation`, `sort`), `/wallpapers/:id`, `/wallpapers/:id/thumbnail`, `/wallpapers/:id/download`, `/categories`, `/search`, `/featured`, `/trending`. Los errores tienen la forma `{ "error": { "code", "message" } }`.
