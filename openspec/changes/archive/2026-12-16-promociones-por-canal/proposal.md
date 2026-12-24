# Proposal

## Why

Los negocios viven de sus fechas: Día de la Madre, Fiestas Patrias, Navidad, aniversarios propios. Con la tienda web también quieren premiar un canal, por ejemplo con un precio de oferta solo por WhatsApp, o una oferta relámpago de dos horas y 50 unidades.

Hoy las promociones no distinguen canal, no tienen horario ni cupo, y no hay forma de armar una campaña con su página, sus productos y sus promociones. Tampoco se puede medir el resultado de una campaña ni simularla por canal antes de lanzarla.

## What Changes

- **Canal de la venta.** Toda venta guarda su canal: `MOSTRADOR`, `WHATSAPP` o `WEB`. Las de la tienda web toman el canal de su pedido.
- **Promociones y cupones por canal.** Una promoción o un cupón puede limitarse a uno o más canales; sin canales, rige en todos.
- **Precio de oferta.** Un tipo de promoción nuevo, `PRECIO_OFERTA`: un precio fijo por unidad, por ejemplo 29.90 por WhatsApp.
- **Ofertas relámpago.**
  - Horario dentro de la vigencia.
  - Cupo total de unidades, que se consume al registrar el pedido o la venta y se libera si se cancela, vence o se anula.
  - Unidades máximas por pedido.
- **Tienda web con precios por canal.** Muestra el precio de cada canal cuando difieren, y en una oferta relámpago, la hora de fin y las unidades restantes si la tienda lo permite.
- **Campañas de fechas especiales.**
  - Nombre, vigencia y canales.
  - Banner y página propia en la tienda web.
  - Productos destacados y promociones y cupones vinculados.
  - Estados derivados de las fechas.
- **Calendario de fechas especiales.** Fechas de Perú sugeridas y fechas propias, con aviso en la bandeja de pendientes antes de una fecha sin campaña.
- **Resultados de una campaña, por canal:** unidades, venta neta, descuento y margen, contra un período base y contra su escenario simulado.
- **Simulación por canal y de campañas completas**, con el cupo de las ofertas relámpago. Se guardan como escenarios y se comparan con lo real.
- **Fuentes de reporte con canal y campaña.**

## Capabilities

### New Capabilities
- `tienda/campanas`: campañas de fechas especiales, calendario, página de campaña y resultados por canal.

### Modified Capabilities
- `tienda/promociones`: canales en promociones y cupones, tipo `PRECIO_OFERTA`, horario, cupo y máximo por pedido.
- `tienda/ventas`: canal de la venta.
- `tienda/tienda-web`: precios por canal, ofertas relámpago y campañas en la tienda pública.
- `tienda/simuladores`: simulación por canal y con cupo, y simulación de campañas.
- `tienda/escenarios-simulacion`: escenarios de campaña y su comparación con lo real.
- `tienda/fuentes-reporte`: canal y campaña en las fuentes de ventas.

## Impact

- **Precios:**
  - migración de empresa: `promocion_canal`, `cupon_canal`, columnas de horario, cupo y máximo por pedido, `promocion_cupo_uso`, y las tablas `campana`, `campana_*` y `fecha_especial`;
  - `PromocionesVenta.calcular` recibe el canal;
  - contrato nuevo para consumir y liberar el cupo.
- **Ventas:** columna `canal` en `venta` y en las vistas de reportes.
- **Tiendaweb:** precios por canal, consumo del cupo al registrar pedidos, liberación del cupo al cancelar o vencer, y página de campaña.
- **Simuladores:** canal, cupo y campañas, con el escenario de tipo `CAMPANA`.
- **Notificaciones:** fuente `FECHA_ESPECIAL` en la bandeja.
- **Depende de:** `tienda-web`; el canal `WEB` con pago en línea, de `pagos-en-linea`.
- **Fuera de alcance:**
  - precios por canal fuera de las promociones, como listas de precios;
  - programas de puntos;
  - envío de campañas por WhatsApp o correo a clientes.
