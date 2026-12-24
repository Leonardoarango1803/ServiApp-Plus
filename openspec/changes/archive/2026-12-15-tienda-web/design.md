# Design

## Context

Lo que existe hoy y condiciona el diseño:

- **Contexto de empresa.** Toda ruta `/api/**` obtiene la empresa del JWT. `FiltroContextoEmpresa` la valida (estado, esquema, soporte) y la fija en `ContextoEmpresa`, que elige la base de la empresa. La tienda pública no tiene JWT, así que la empresa tiene que salir de la dirección (`slug`).
- **Ventas.** `VentasServicio.registrar(Solicitud, clave)` calcula los precios con `PromocionesVenta.calcular`, descuenta el stock con `InventarioApi.registrarSalidaVenta`, registra los usos del cupón (`registrarUso`, que bloquea el cupón y vuelve a contar) y suma el cobro a la caja. Acepta `Idempotency-Key`.
- **Inventario.** Expone `stock`, `stockTotal` y `lugaresConStock`. No tiene reservas.
- **Límites de solicitudes.** `LimitadorSolicitudesIp` (auth) limita por IP con Bucket4j y Caffeine, solo en `/api/v1/auth/`.
- **WhatsApp.** Notificaciones tiene `ClienteWhatsApp.enviarPlantilla(telefono, parametros)` (Cloud API) con una sola plantilla configurada.
- **Migraciones.** La base de control va por V1_14 y la de empresa por V1_31.
- **Procesos programados.** Usan `@Scheduled` con `EmpresasActivas`, cada 15 minutos o a las 00:10.
- **Precios y promociones.** Precios, promociones y cupones ya están archivados en las specs principales.
- **Variantes.** El cambio `variantes-de-producto`, que va antes, hace de cada variante un `producto` con `modelo_id`, y `ProductoInfo` trae el modelo y los atributos.

## Goals / Non-Goals

**Goals:**
- Que una solicitud pública nunca tenga más alcance que su empresa y su tienda. La empresa sale de la dirección y no se acepta ningún identificador de empresa que mande el cliente.
- Un mismo cálculo de precios para la tienda web y para el mostrador.
- Que la reserva de stock no altere el kárdex: el stock real solo se mueve con la venta.
- Defensa en capas que no dependa de un solo mecanismo.

**Non-Goals:**
- Pagos en línea: los agrega `pagos-en-linea` sobre el canal `WEB` y el modo `AL_PEDIR`.
- Precios por canal: los agrega `promociones-por-canal`, que recibe el canal del pedido.
- Cuentas de cliente.
- Frontend.
- Dominios propios.
- Conversación por la API de WhatsApp.
- Reescalado o recodificación de imágenes, porque no se agregan dependencias.
- Notificar por WhatsApp al cliente los cambios de estado.

## Decisions

### D1. Módulo Maven `tienda/tiendaweb` (`pe.gestion.tiendaweb`)
Depende de catalogo, almacenes, inventario y ventas, igual que ventas depende de los primeros. Los demás contratos los usa por `compartido.api`, como `PromocionesVenta`, `SedeConsulta` y `ListasValores`. Ventas no conoce a tiendaweb.

*Alternativa descartada:* meterlo dentro de ventas, que lo agranda y mezcla lo público con lo interno.

### D2. Directorio de tiendas en la base de control
La migración de control `V1_15__tienda_web.sql` (plataforma) crea la tabla `tienda_direccion (slug PK, empresa_id UNIQUE, publicada, actualizado_en)` y siembra:
- el módulo `TIENDA_WEB` con sus dependencias VENTAS e INVENTARIO;
- sus permisos `TIENDA_WEB:CONFIGURAR` y `TIENDA_WEB:PEDIDOS`;
- su inclusión en los planes PRUEBA y PRO.

El contrato `compartido.api.DirectorioTiendas`, implementado en plataforma, ofrece:
- `reservar(empresaId, slug)`, que lanza 409 `DIRECCION_EN_USO`;
- `publicar(empresaId, boolean)`;
- `resolver(slug) → Optional<UUID>`, con caché Caffeine de 30 s que se invalida al cambiar.

Las palabras reservadas están en una constante. La configuración completa vive en la base de la empresa; la base de control guarda solo lo necesario para enrutar.

*Alternativa descartada:* buscar el slug en cada base de empresa, que no escala y no garantiza unicidad.

### D3. Rutas públicas `/api/v1/publico/tiendas/{slug}/**`
- `ConfiguracionSeguridad` las declara con `permitAll`.
- `FiltroContextoEmpresa` gana una rama para ellas: resuelve el slug con `DirectorioTiendas`. Exige empresa operable y en estado ACTIVA, esquema sano, tienda publicada y módulo `TIENDA_WEB` activo (control y empresa). Si algo falla, responde 404 `TIENDA_NO_DISPONIBLE` sin distinguir el motivo, y si no, fija `ContextoEmpresa`.
- Una empresa VENCIDA o SUSPENDIDA deja de vender por la web.
- Excepción: el seguimiento y la cancelación por el cliente (`/publico/tiendas/{slug}/pedidos/{numero}`) funcionan aunque la tienda no esté publicada, siempre que la empresa sea operable. Así el cliente conserva el acceso a su pedido.
- En estas rutas el filtro ignora cualquier `Authorization`.

Hay un controlador público aparte (`TiendaPublicaController`) que solo devuelve DTOs públicos, construidos sin pasar por las vistas internas. Así no se filtran costos ni cantidades por accidente.

### D4. Datos en la base de empresa
La migración de empresa `V1_34__tienda_web.sql` (tiendaweb) crea estas tablas:
- `tienda_web` (fila única):
  - datos: nombre, descripción, whatsapp, horario, bienvenida, medios de pago (jsonb), publicada;
  - canales (jsonb: WHATSAPP, WEB);
  - apariencia: logo, color principal;
  - reservas: modo de reserva (SIN_RESERVA, AL_CONFIRMAR, AL_PEDIR), horas para confirmar (24), horas de reserva (48);
  - disponibilidad: modo (SOLO_ESTADO, POCAS_UNIDADES, CANTIDAD) y umbral (3);
  - topes: cantidad máxima por producto (10), pendientes (50), por teléfono (5 por día y 2 pendientes).
- `tienda_web_banner`: imagen, título, enlace a categoría o modelo, orden, desde y hasta.
- `tienda_web_modelo`: modelo_id y destacado, y `tienda_web_producto` gana `excluido` y `destacado`. La lista de productos publicados se resuelve como: productos sueltos publicados, más variantes de los modelos publicados, menos las excluidas.
- `tienda_web_recojo`: sede_id y almacen_id.
- `tienda_web_zona`: nombre único, costo de envío, mínimo, sede_id, almacen_id y activo.
- `tienda_web_producto`: producto_id PK, descripción web, orden.
- `pedido_web`: numero, canal, codigo_hash, estado, reserva_vence_en, reserva_vencida, cliente (nombre y teléfono), entrega (tipo, sede, almacén, zona, dirección, referencia), medio de pago, nota, subtotal, descuento, cupón y su descuento, envío, total, clave de idempotencia (UNIQUE) con el hash del contenido, ip_hash, aviso (PENDIENTE, ENVIADO, FALLIDO, NO_CONFIGURADO) con su error, venta_id, y fechas de cada estado.
- `pedido_web_linea`: producto, cantidad, precio base, precio unitario, descuento, promoción, subtotal y origen del descuento, tal como los devuelve el cálculo.
- `pedido_web_evento`: el historial de estados y ajustes, con usuario y motivo.
- `pedido_web_correlativo` (fila única): el último número. Se incrementa con `UPDATE … RETURNING` en la misma transacción del pedido, así que un rollback no deja huecos y dos pedidos concurrentes se serializan.
- `telefono_bloqueado` y `tienda_web_rechazo`.
- `reserva_stock` (referencia, producto_id, almacen_id, cantidad, vence_en), en inventario.
- `producto_foto` (id, producto_id, orden, tipo, tamaño, ancho, alto, ruta, sha256), en catálogo.

El código de seguimiento tiene 8 caracteres de un alfabeto sin caracteres ambiguos. Se deriva con HMAC (`TIENDA_WEB_SAL`) del id del pedido, así que una repetición idempotente devuelve el mismo código sin guardarlo. Se guarda solo su SHA-256 y se compara en tiempo constante.

### D5. Reservas en inventario, con vencimiento
`InventarioApi` se amplía con:
- `reservar(referencia, almacenId, lineas, venceEn)`: toma el bloqueo consultivo por producto que ya usan las salidas de inventario (un producto sin stock no tiene fila que bloquear con `FOR UPDATE`), calcula disponible = stock − reservas vigentes (`vence_en > now()`) y lanza 422 `SIN_STOCK` con las líneas afectadas;
- `extenderReserva(referencia, venceEn)`;
- `liberarReserva(referencia)`;
- `disponibles(almacenId, productoIds)`.

Una reserva vencida deja de contar en el disponible apenas pasa su hora, sin esperar al proceso. El proceso periódico de pedidos (D11) borra las reservas vencidas y marca los pedidos.

El modo de reserva lo decide tiendaweb: al registrar (`AL_PEDIR`), al confirmar (`AL_CONFIRMAR`) o nunca (`SIN_RESERVA`). Inventario solo ofrece el mecanismo, que `pagos-en-linea` reutiliza para el tiempo de pago.

La salida por venta de un pedido libera su reserva en la misma transacción, mediante `VentasApi`, que recibe la referencia del pedido. Las reservas no aparecen en el kárdex ni cambian el costo promedio. En el mostrador, la regla de stock negativo sigue mirando solo el stock real; las reservas protegen únicamente a la tienda web, y el mostrador lo puede consultar.

*Alternativa descartada:* un movimiento a un "almacén de reservas", que ensucia el kárdex y obliga a revertirlo al cancelar.

### D6. Mismo cálculo y precios congelados
El cálculo del carrito y del pedido arma las líneas con los precios del catálogo y llama a `PromocionesVenta.calcular(sedeId, ahora, lineas, cupon)` con la sede de la forma de entrega. Sin forma de entrega usa la primera sede de recojo o de zona. Sin el módulo PRECIOS usa el precio base y rechaza los cupones.

`VentasApi` se amplía con `registrarDePedido(PedidoVenta, clave)`. Recibe las líneas con precio unitario, descuento, promoción y origen ya calculados, el cupón con su descuento, el cargo de envío, los pagos, la caja y la referencia del pedido. Registra la venta sin recalcular. Comparte con `registrar` la numeración, la salida de stock, la caja y los usos del cupón.

### D7. Uso del cupón entre la confirmación y la entrega
`uso_cupon` gana la columna `pedido_ref` (nullable), y `PromocionesVenta` se amplía con:
- `reservarUso(pedidoRef, …)` al confirmar: bloquea el cupón, vuelve a contar y lanza `CUPON_NO_VALIDO` si se agotó;
- `pasarUsoAVenta(pedidoRef, ventaId, lineaIds)` al entregar;
- `liberarPedido(pedidoRef)` al cancelar.

El conteo de usos sigue siendo el de `anulado = false`, así que los pedidos confirmados ya cuentan.

### D8. Antiabuso en capas
El orden de los controles en el registro va de lo más barato a lo más caro:

| Orden | Control | Cómo se implementa |
|---|---|---|
| 1 | Límite de consultas por IP | Bucket4j y Caffeine con el patrón de `LimitadorSolicitudesIp`, en el componente `LimitadorPublico` de tiendaweb que llaman el controlador y el registro |
| 2 | Límite de pedidos por IP y por tienda | Mismo mecanismo |
| 3 | Campo trampa | — |
| 4 | Validación de formato | — |
| 5 | Teléfono bloqueado | Consulta en la base de la empresa |
| 6 | Límites por teléfono | Conteos en la base de la empresa |
| 7 | Tope de pendientes de la tienda | Conteo en la base de la empresa |
| 8 | Captcha | Turnstile, verificado en el servidor |
| 9 | Idempotencia | — |
| 10 | Cálculo y guardado | — |

- **IP del cliente.** Se toma de `request.getRemoteAddr()`. Detrás de un proxy, se usa `server.forward-headers-strategy=framework` solo si se configura `PROXY_CONFIABLE`.
- **Captcha.** `VerificadorCaptcha` es una interfaz. Su implementación `TurnstileCaptcha` llama a `https://challenges.cloudflare.com/turnstile/v0/siteverify` con `RestClient`, con timeout de 3 s y fail-closed. Las claves salen de `TURNSTILE_SITE_KEY` y `TURNSTILE_SECRET`. En las pruebas, un bean falso acepta el token `"ok"`.
- **Cola por tienda.** Un `Semaphore` por empresa en Caffeine, con 4 permisos y `tryAcquire(2 s)`. Alcanza para una sola instancia; con varias, el tope de pendientes en la base sigue valiendo.
- **Huella de IP.** `ip_hash` = HMAC-SHA256(IP, `TIENDA_WEB_SAL`).
- **Rechazos.** Se guardan en `tienda_web_rechazo` y una tarea nocturna borra los de más de 30 días.

*Alternativa descartada:* una cola asíncrona con mensajería, que exige infraestructura nueva y le quita al cliente la respuesta inmediata con su número.

### D9. Aviso por WhatsApp
El contrato `compartido.api.AvisoPedidos`, implementado en notificaciones, tiene `avisarPedido(telefono, numero, cliente, total)` y `configurado()`. `ClienteWhatsApp` se amplía con `enviarPlantilla(plantilla, telefono, parametros)`, y la plantilla de pedidos sale de `WHATSAPP_PLANTILLA_PEDIDO`.

El aviso se envía después del commit (`@TransactionalEventListener(AFTER_COMMIT)`) en un hilo virtual, porque la aplicación no habilita `@Async`; las pruebas lo envían en el mismo hilo con `app.tienda-web.aviso-sincrono`. El resultado se guarda en el pedido. El enlace `wa.me` se arma en el servidor: el número sin "+" y el texto con `URLEncoder` (UTF-8, `%20`), recortado a 20 líneas.

### D10. Fotos en un almacenamiento de archivos
El contrato `compartido.archivos.AlmacenArchivos` tiene `guardar`, `abrir` y `eliminar`. La implementación en disco escribe bajo `ARCHIVOS_DIR/<empresaId>/productos/<uuid>.<ext>`. La ruta se arma en el servidor y nunca con el nombre que manda el cliente.

El tipo se detecta por los primeros bytes (JPEG `FFD8FF`, PNG `89504E47`, WebP `RIFF....WEBP`). Las dimensiones se leen del encabezado: con `ImageIO` para JPEG y PNG, y con un lector propio de los encabezados VP8, VP8L y VP8X para WebP.

Las fotos se sirven con:
- `Content-Type` fijo según el tipo detectado;
- `X-Content-Type-Options: nosniff`;
- `Cache-Control: public, max-age=86400`;
- `ETag` = sha256.

Las rutas son `GET /api/v1/productos/{productoId}/fotos/{fotoId}` para los usuarios y `/publico/tiendas/{slug}/fotos/{fotoId}` para la tienda, que verifica que el producto esté publicado.

*Alternativa descartada:* S3 u otro almacenamiento de objetos, que exige una dependencia nueva. La interfaz permite agregarlo después.

### D10b. Canales y apariencia
El canal viaja en la solicitud de registro y se valida contra los canales de la tienda. El registro arma el enlace `wa.me` solo para `WHATSAPP`. El cálculo pasa el canal a `PromocionesVenta.calcular` a través de un parámetro opcional que hoy se ignora. Así `promociones-por-canal` lo activa sin cambiar la tienda.

El logo y los banners usan `AlmacenArchivos` con las mismas validaciones que las fotos, bajo `<empresa>/tienda/`. Los banners vigentes se filtran por fecha de Lima.

### D11. Bandeja y procesos programados
- **`FuentePedidosWeb`** (fuente `PEDIDO_WEB` en `FuenteVencimientos`) lista los pendientes y los confirmados de más de 2 días.
- **`PedidosWebProgramados`**, cada 5 minutos para cada empresa activa con el módulo, en lotes y con un evento en el historial:
  - vence los `PENDIENTE` cuyo plazo pasó y libera sus reservas;
  - marca `reserva_vencida` en los confirmados cuya reserva venció y la libera.

Las transiciones de estado se validan con una tabla de estados en una enum. Los cambios toman el pedido con `SELECT … FOR UPDATE`, para que dos operadores no lo confirmen o entreguen a la vez.

### D12. Cargo de envío en la venta
- La migración de empresa (ventas) agrega a `venta` las columnas `cargo_envio NUMERIC(14,2) NOT NULL DEFAULT 0`, `origen VARCHAR(10) NOT NULL DEFAULT 'MOSTRADOR'` (MOSTRADOR o WEB) y `pedido_web_numero`.
- El total incluye el envío.
- `VentasApi.lineasVendidas` sigue devolviendo solo líneas de productos, así que reportes, rentabilidad y prorrateo del cupón no lo cuentan.
- La vista de ventas de reportes (`V1_27`) se reemplaza para exponer `cargo_envio` y `origen`.

### D13. Nombres de las rutas
Las rutas siguen la convención de `backend/README.md`: recursos en plural con guiones, cada parámetro con el nombre de su recurso (`{productoId}`, `{pedidoId}`, `{zonaId}`), sin verbos y con los filtros en la consulta. Los cambios de estado del pedido que llevan datos propios (confirmar, cancelar o entregar) son sustantivos bajo el pedido: `POST /api/v1/pedidos-web/{pedidoId}/confirmacion`, `/cancelacion` y `/entrega`. Publicar o despublicar la tienda es `PATCH /api/v1/tienda-web/estado`.

### D14. Ajustes de la implementación
- `uso_cupon` pasa a tener un identificador propio: `venta_id` queda opcional y único cuando existe, y un uso tiene venta o `pedido_ref`. El reporte de uso de cupones cuenta solo los usos con venta.
- Catálogo expone las fotos con su propia API de módulo, `FotosApi`, y `SedeConsulta` gana `activa(sedeId)` para el recojo. `VentasApi` gana `estadoVenta(ventaId)` para que el detalle del pedido muestre una venta anulada.
- El registro revisa la idempotencia justo después del formato, antes del teléfono bloqueado y de los topes, para que un doble clic repita la respuesta en lugar de chocar con un tope.
- Un cupón que no aplica se informa con 422 `CUPON_NO_VALIDO` antes que 409 `PRECIOS_CAMBIARON`, porque es la causa del total distinto.
- Al ajustar y al confirmar, el cupón se vuelve a evaluar con el mismo cálculo del carrito (precio base y promociones del día).
- Una variante no se publica sola (422 `VARIANTE_DE_MODELO`): se publica su modelo.
- El cálculo del carrito no expone la cantidad disponible, solo la disponibilidad según el modo de la tienda.
- El servicio de pedidos públicos se llama `PedidosPublicosServicio`, porque compras ya tiene un bean `pedidosServicio`.

## Risks / Trade-offs

- **[Slug que se consulta en cada solicitud pública]** → Caché de 30 s con invalidación local al cambiar. Con varias instancias, un cambio de dirección tarda hasta 30 s en verse.
- **[Límites en memoria]** → Con varias instancias, cada una cuenta aparte. Los topes de la base (teléfono y pendientes) siguen siendo globales. Un límite distribuido queda para cuando haya más de una instancia.
- **[El captcha depende de Cloudflare]** → Si no responde, se cierra el registro (503) en vez de aceptar sin control. La tienda sigue recibiendo pedidos por el WhatsApp de siempre.
- **[Fotos con metadatos EXIF]** → No se recodifican, así que pueden llevar datos de la cámara. Se documenta que conviene subir fotos de producto. Limpiarlas queda para cuando se pueda agregar una dependencia de imágenes.
- **[Disco local para las fotos]** → Hay que respaldar `ARCHIVOS_DIR` junto con la base. La interfaz permite migrar a otro almacenamiento.
- **[Reservas que bloquean stock si nadie entrega]** → Todas las reservas vencen y se pueden renovar. La tienda elige el modo. Hay una cantidad máxima por producto en cada pedido y topes por teléfono.
- **[`AL_PEDIR` usado para acaparar stock]** → Captcha, límites por IP y por teléfono, cantidad máxima por producto y un plazo corto para confirmar.
- **[Stock negativo en el mostrador mientras hay reservas]** → El mostrador puede vender lo reservado. La entrega del pedido puede fallar entonces con `SIN_STOCK`, y la tienda decide. Se documenta.
- **[Enlace `wa.me` demasiado largo]** → Se recortan las líneas a 20 y la nota a 300 caracteres.

## Migration Plan

1. Desplegar las migraciones, aditivas y sin cambios de datos: control V1_15, y empresa V1_34 (tiendaweb), V1_35 (reservas de inventario), V1_36 (fotos de catálogo), V1_37 (uso de cupón por pedido) y V1_38 (venta de pedido y vista de reportes). V1_32 y V1_33 ya eran de variantes de producto.
2. Configurar las variables de entorno:
   - `TURNSTILE_SITE_KEY` y `TURNSTILE_SECRET`;
   - `TIENDA_WEB_SAL`;
   - `ARCHIVOS_DIR`;
   - `WHATSAPP_PLANTILLA_PEDIDO`;
   - `TIENDA_WEB_URL_PUBLICA`, para armar la dirección de seguimiento.
3. Las empresas no publican nada hasta configurar su tienda.
4. Rollback: despublicar todas las tiendas (`tienda_direccion.publicada = false`) o quitar el módulo de los planes. Las tablas nuevas pueden quedar.

## Open Questions

- El texto exacto de la plantilla de WhatsApp para pedidos, que debe aprobar Meta. Se configura por variable de entorno y no cambia el diseño.
