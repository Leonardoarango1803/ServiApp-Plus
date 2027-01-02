# ServiApp Plus: aplicación web

React con TypeScript y Vite. Hoy permite entrar, crear o recuperar la contraseña, aceptar una invitación, elegir empresa, cambiarla, salir y ver el menú según los permisos. El equipo de ServiApp Plus entra a Gestión de empresas (`/gestion`). Tienen pantalla Ventas (`/ventas`, `/ventas/lista`, `/ventas/por-cobrar`) y Caja (`/caja`, `/caja/cierre`). Productos y almacén está en `/inventario`: lista, ficha, ingresar, pasar a la tienda y contar. Los demás módulos y las secciones de Gestión todavía no.

## Desarrollo

Requiere Node 22 y el backend en `http://localhost:8080` (ver [backend/README.md](../backend/README.md)).

```bash
npm install
npm run dev        # http://localhost:5173
```

La web y la API salen por la misma dirección: Vite reenvía `/api` al backend. Para usar otro, `API=http://localhost:18080 npm run dev`.

La cookie de sesión solo viaja por HTTPS. Los navegadores aceptan `localhost` como excepción; para entrar por HTTP desde otro equipo, arranque el backend con `SESION_COOKIE_SEGURA=false`, solo en desarrollo.

## Órdenes

| Orden | Qué hace |
|---|---|
| `npm run tipos` | Revisa los tipos |
| `npm test` | Pruebas de la sesión, la contraseña, el menú, el tema, el dinero, la venta a medias, las deudas, las combinaciones y la mercadería |
| `npm run build` | Revisa los tipos y genera `dist/` |
| `npm run contrato` | Regenera `src/api/esquema.d.ts` desde el backend en marcha (`API=…` para otra dirección) |
| `npm run e2e -- --trace off` | Pruebas en un navegador contra el backend real |

Las pruebas de navegador levantan su propio PostgreSQL y el backend de `backend/app/target/gestion.jar`, y borran los datos al terminar. Hace falta compilarlo antes (`mvn -o -DskipTests package` en `backend/`) y tener PostgreSQL instalado (`PG_BIN` si no está en `/usr/lib/postgresql`) y Chromium para Playwright. Una de ellas falla si el contrato guardado ya no coincide con el backend.

## Carpetas

```
src/
├── api/        sesión, cliente y errores
├── base/       colores, paisaje y piezas compartidas
├── marco/      cabecera, menú y cuenta
└── modulos/    una carpeta por módulo
```

## Reglas al agregar una pantalla

- **Llamar al backend con `datos(api.GET(...))`**, nunca con `fetch`. Así lleva la sesión, la renueva y convierte los fallos en un texto que la persona entiende (`mensajeDe`).
- **Lo que se pide sin haber entrado va con `datos(publico.POST(...))`**, que nunca lleva la sesión de quien esté dentro.
- **Los tokens no se guardan.** El de acceso vive en la memoria de la página y el de renovación en una cookie que la página no puede leer. En `localStorage` solo queda quién entró y en qué empresa.
- **Hay una empresa abierta por navegador.** Si otra pestaña cambia de empresa, de persona o sale, las demás se recargan antes de enviar nada. Las de Gestión de empresas se recargan sin salir de donde estaban.
- **Tras un corte solo se repiten solas las consultas.** Lo que registra algo espera a que la persona lo pida, y debe llevar `Idempotency-Key`.
- **Lo que no tiene clave, se comprueba.** Los movimientos de caja todavía no la aceptan (#72): tras un corte se vuelve a leer la caja y solo se envía otra vez si la persona lo decide.
- **Lo que mueve stock usa `base/envio.ts`**, igual que una venta: una clave por operación, guardada en la pestaña hasta saber si se registró.
- **Cobrar una deuda o devolver usa `useUnico`** (`base/useUnico.tsx`), que hace lo mismo con dinero. Mientras una operación esté sin respuesta, no se empieza otra del mismo tipo.
- **Lo que la empresa contrató se pregunta al módulo.** El menú trae solo lo que la persona puede abrir: que un cajero no tenga Facturación en el menú no dice si la empresa emite boletas. Eso sale de `GET /ventas/configuracion`.
- **Guardar una ficha reemplaza todos sus datos.** Antes se vuelve a leer y, si otra persona la cambió, se muestra qué cambió. El costo y el precio solo se envían si se tocaron.
- **Toda foto se vuelve a generar antes de subirla** (`productos/imagen.ts`), para quitar la ubicación que guarda la cámara.
- **El dinero se suma en céntimos enteros** (`base/dinero.ts`). Los totales y promociones los calcula el backend.
- **Nada que deba saberse recién al contar se calcula en la pantalla.** El efectivo esperado se muestra solo si el backend lo envía.
- **La sede de trabajo sale de `useTrabajo()`** y va en cada llamada. Al cambiarla, la pantalla empieza de nuevo.
- **Si un formulario reemplaza a otro en el mismo lugar, cada uno lleva su `key`.** Sin ella, el botón que se acaba de tocar puede enviar el formulario nuevo.
- **El menú no es la seguridad.** Ocultar un módulo solo ordena la pantalla; quien decide es el backend. Lo mismo vale para el rol del equipo, que la página lee del token.
- Probar a 360 px de ancho, con teclado y con los cuatro momentos del día.

## Publicación

`dist/` son archivos fijos. El servidor web debe servir la web y `/api` bajo el mismo dominio y por HTTPS, y responder `index.html` a las direcciones que no sean un archivo.

- Enviar con las páginas una `Content-Security-Policy` que solo admita lo propio, por ejemplo `default-src 'self'; img-src 'self' data: blob:; style-src 'self' 'unsafe-inline'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'`. Es la defensa principal del token de acceso, que vive en la memoria de la página.
- Indicar al backend sus proxies en `PROXIES_CONFIABLES`. Sin eso todas las personas comparten el límite de 30 solicitudes de sesión por minuto, que también cuenta las renovaciones.
- Configurar en el backend `CONTRASENA_URL_ENLACE=https://<dominio>/contrasena#` e `INVITACIONES_URL_ACEPTACION=https://<dominio>/invitacion#`, después de publicar la web. Con el `#` al final, el token del enlace no pasa por los registros del servidor web. La página lo quita de la dirección al abrirse.
- Publicar las tiendas de los clientes en otro dominio, no en un subdominio de la aplicación.
