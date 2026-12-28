# Estado del proyecto (0.8.0)

Última revisión: 28 de diciembre de 2026.

## Comprobado

Entorno: emulador Android 17 (API 37), sin aceleración gráfica, con la pantalla a 1768 × 2208 y a 884 × 2208. **Ninguna prueba se ha hecho en un teléfono físico.**

| Función | Resultado |
| --- | --- |
| Interfaz compacta y expandida, temas claro y oscuro | Correcto |
| Vista previa de video, GIF e imagen | Correcto |
| Fondo real del sistema con video, GIF e imagen | Correcto |
| Cambio automático Cover/Main al cambiar el tamaño de pantalla | Correcto; simulado cambiando la resolución |
| Importar MP4 y WebP con el selector del sistema | Correcto |
| Fondo y permiso del archivo importado tras apagar y encender | Correcto; el emulador saturado mostró un aviso de «no responde» al arrancar y el fondo tardó en aparecer. Después se aligeró el arranque, sin repetir esta prueba |
| Archivo original borrado | La vista previa lo explica y bloquea «Aplicar» |
| Catálogo: listado, detalle, descarga y vista previa (Debug con backend local) | Correcto |
| Sin conexión | Explorar muestra el error y la biblioteca sigue disponible |
| Panel: entrar y subir un video con miniatura automática | Correcto |
| Pruebas automáticas | 10 unitarias en la app y 7 en el backend |

## Pendiente

- **Galaxy Z Fold 6 y Fold 7.** No se sabe aún cómo trata One UI este fondo en cada pantalla. Hay que recorrer los casos de `03_FOLD_Y_FONDOS.md` §8.
- **Catálogo en Internet.** El backend está listo, pero no está desplegado: hacen falta alojamiento y dominio.
- **Firma propia**, para poder actualizar la app sin desinstalarla.
- Almacenamiento S3: implementado, sin probar contra un servicio real. Docker Compose: escrito, sin ejecutar.
- Medir batería y memoria en un dispositivo, y probar archivos muy grandes y ahorro de batería.
- Revisión con TalkBack y con texto ampliado.

## Límites conocidos

- Android obliga a confirmar el fondo en su propio selector la primera vez.
- «Forzar detención» de la app hace que Android restaure el fondo predeterminado.
- El límite de FPS solo afecta al video.
- El sonido del fondo depende del ajuste de cada perfil y viene apagado.
