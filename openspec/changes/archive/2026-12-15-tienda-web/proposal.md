# Proposal

## Why

Muchas tiendas ya reciben pedidos por WhatsApp, pero a mano. Escriben el catálogo y los precios en el chat sin saber qué hay en stock, y después pasan cada pedido a la venta. Otras quieren vender directamente en una página, sin conversación.

Una tienda web por empresa, configurable, cubre las dos formas de vender con el catálogo, los precios, las promociones y el stock reales del sistema. Es la base de la visión de e-commerce de la plataforma (ver "Visión de la tienda web").

## What Changes

- **Nuevo módulo contratable `TIENDA_WEB`.** Depende de VENTAS e INVENTARIO y entra en los planes PRUEBA y PRO.
- **Tienda web pública por empresa.**
  - Dirección única (`slug`), nombre, horario, WhatsApp y medios de pago contra entrega.
  - Recojo en sede y delivery por zonas con costo y pedido mínimo.
  - Apariencia: logo, color principal y banners con vigencia para fechas especiales.
- **Canales configurables.** La tienda habilita uno o ambos:
  - **`WHATSAPP`:** el pedido se envía al WhatsApp de la tienda con un enlace `wa.me` ya escrito.
  - **`WEB`:** la compra se completa en la misma página.

  Cada pedido guarda su canal. Así otro cambio puede dar precios y promociones distintos por canal.
- **Catálogo público sin cuenta.**
  - Categorías, búsqueda y destacados.
  - Modelos con selector de talla y color (requiere `variantes-de-producto`).
  - Precios vigentes con promociones.
  - Fotos.
  - Disponibilidad que la tienda decide cómo mostrar: solo disponible o agotado, "últimas unidades" o la cantidad hasta un tope.
- **Reserva de stock configurable por tienda**, para no bloquear productos a otros clientes:
  - `SIN_RESERVA`;
  - `AL_CONFIRMAR` (por defecto);
  - `AL_PEDIR`, pensado para el pago en línea.

  Toda reserva vence, un carrito abierto nunca reserva, y hay una cantidad máxima por producto en cada pedido.
- **Pedido con número único por empresa** (`WEB-000123`) y código de seguimiento. El cliente lo consulta y lo cancela sin cuenta.
- **Gestión de pedidos en la tienda.**
  - Bandeja, ajuste, confirmación, listo, entrega y cancelación.
  - La entrega registra la venta detallada con el costo de envío, descuenta el stock y suma a la caja.
  - Aviso al WhatsApp de la tienda si la plataforma tiene el canal configurado.
- **Protección antiabuso.**
  - Límites por IP y por teléfono.
  - Captcha Cloudflare Turnstile.
  - Campo trampa e idempotencia.
  - Tope de pedidos pendientes por tienda.
  - Teléfonos bloqueados.
- **Fotos de productos** para el catálogo y la tienda.
- **Venta con costo de envío y origen `WEB`**, con los precios congelados del pedido.

## Visión de la tienda web

Este cambio es el segundo de una hoja de ruta de cuatro, en este orden:

1. **`variantes-de-producto`:** modelos con talla y color. Cada variante tiene su stock, su precio y su código.
2. **`tienda-web`** (este cambio): la tienda, los dos canales, las reservas configurables, los pedidos y el antiabuso.
3. **`pagos-en-linea`:**
   - interfaz de pasarelas de pago;
   - la cuenta propia de cada negocio en la pasarela que elija, que le cobra su comisión;
   - intentos y estados de pago, notificaciones firmadas de la pasarela, reembolsos y conciliación;
   - un proveedor simulado.

   Agrega al canal `WEB` el pago en línea con reserva `AL_PEDIR`. La interfaz deja lugar para una pasarela propia de la plataforma en el futuro, con liquidación y comisión de plataforma.
4. **`promociones-por-canal`:**
   - precios y promociones que solo valen por un canal;
   - ofertas relámpago con horario y cupo de unidades;
   - campañas de fechas especiales con su banner y sus productos;
   - simulación y reporte de resultados por canal, sobre los simuladores existentes.

Más adelante:
- dominio propio por empresa;
- cuentas de clientes;
- carritos abandonados;
- reseñas;
- catálogo sincronizado con Meta y Google;
- analítica de conversión.

## Capabilities

### New Capabilities
- `tienda/tienda-web`: módulo, configuración, canales, apariencia, dirección, entregas, publicación de productos y modelos, catálogo público y disponibilidad.
- `tienda/pedidos-web`: carrito, registro del pedido por canal, número y seguimiento, WhatsApp, modos y plazos de reserva, bandeja y ciclo del pedido hasta la venta.
- `tienda/proteccion-tienda-web`: límites, captcha, campo trampa, idempotencia, cola, cantidad máxima por producto, teléfonos bloqueados y datos de abuso con privacidad.

### Modified Capabilities
- `tienda/catalogo-productos`: se agregan las fotos de los productos.
- `tienda/ventas`: se agregan la venta de un pedido web y el cargo de envío.

## Impact

- **Código nuevo:**
  - módulo Maven `tienda/tiendaweb` (`pe.gestion.tiendaweb`);
  - almacenamiento de archivos en `compartido`;
  - contratos nuevos en `compartido.api`: `DirectorioTiendas` y `AvisoPedidos`.
- **Código que cambia:**
  - `FiltroContextoEmpresa`, para las rutas públicas;
  - la seguridad de auth;
  - catálogo (fotos);
  - inventario (reservas con vencimiento);
  - precios (uso del cupón reservado por un pedido);
  - ventas (venta de pedido con envío);
  - notificaciones (plantilla de WhatsApp para pedidos).
- **Base de datos:**
  - control: módulo `TIENDA_WEB` y `tienda_direccion`;
  - empresa: tablas de la tienda, banners, pedidos, reservas, fotos y rechazos, y columnas nuevas en `venta` y `uso_cupon`.
- **Configuración** (variables de entorno, sin dependencias Maven nuevas): directorio de archivos, claves de Turnstile, sal de IP, plantilla de WhatsApp y URL pública de la tienda.
- **Depende de:** `variantes-de-producto`, que debe implementarse antes.
- **Fuera de alcance:** pagos en línea (`pagos-en-linea`), promociones por canal (`promociones-por-canal`), cuentas de clientes, frontend y dominios propios.
