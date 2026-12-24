# Proposal

## Why

Las pymes cambian precios seguido: sube el costo del proveedor, llega una campaña de Fiestas Patrias o un cliente compra por mayor. Hoy el producto tiene un solo precio base sin historial. El catálogo solo avisa cuando el precio queda debajo del costo, y la venta detallada solo admite descuentos manuales o el de personal. El dueño calcula a mano el precio de cada producto nuevo y lleva las promociones de memoria, así que cada cajero aplica algo distinto y nadie sabe cuánto costó una promoción.

## What Changes

- **Precios variables.**
  - Cada cambio del precio base queda en un historial, venga del catálogo o del módulo nuevo: precio anterior, nuevo, motivo, usuario y fecha.
  - Se pueden programar cambios de precio para una fecha futura.
  - Se puede cambiar el precio de muchos productos a la vez, por categoría, con un porcentaje o con el precio sugerido. Primero se ve el resultado y luego se confirma.
- **Recomendación de precio.**
  - Margen objetivo sobre el costo por empresa, por categoría (se hereda de la categoría padre) o por producto.
  - El costo base es el costo promedio o el último costo de compra, a elección de la empresa.
  - El precio sugerido se redondea hacia arriba a 0.10, 0.50 o 1.00.
  - Una consulta lista los productos cuyo margen real quedó por debajo del objetivo.
- **Promociones con vigencia**, por producto o categoría, en todas las sedes o en algunas, con días de la semana opcionales:
  - descuento porcentual o en monto por unidad;
  - NxM (2x1, 3x2), de cada producto;
  - precio por cantidad, con escalas por mayor.

  En la venta detallada se aplican solas: cada línea recibe la promoción vigente de mayor descuento, sin acumular. No se aplican a líneas con precio o descuento manual. Con el descuento de personal, la línea toma el mayor de los dos.
- **Cupones con código.**
  - Descuento porcentual (con tope opcional) o en monto, con vigencia y monto mínimo de compra.
  - Límite de usos total y uno por venta.
  - Pueden acumularse con las promociones o aplicarse solo a líneas sin promoción.
  - Anular la venta libera el uso del cupón.
- **Cálculo previo de una venta.** Muestra las promociones y el cupón aplicados antes de confirmar.
- **Reporte de promociones.** Usos y descuento otorgado por promoción y por cupón en un rango de fechas.
- **Reporte diario.** Registra el total de descuentos del día, declarado, porque en ese modo no hay productos.
- **Módulo nuevo `PRECIOS`** en los planes PRUEBA y PRO. Depende de VENTAS y tiene los permisos `PRECIOS:VER`, `PRECIOS:CAMBIAR` y `PRECIOS:PROMOCIONES`.

Supuestos registrados:
- No hay calendario de feriados. Una promoción de feriado es una promoción con fechas de vigencia.
- El precio de lista no cambia por la promoción. La línea guarda el precio base y la promoción se registra como descuento de línea, así se ve en reportes cuánto se descontó.

## Capabilities

### New Capabilities
- `tienda/precios`: historial y cambios programados del precio base, cambios en lote, margen objetivo, precio sugerido y productos con margen bajo.
- `tienda/promociones`: promociones con vigencia (descuento, NxM y precio por cantidad), reglas de aplicación en la venta detallada, cupones con código y sus usos, y reporte de promociones.

### Modified Capabilities
- `tienda/ventas`:
  - requisitos nuevos para promociones y cupón en la venta detallada, el cálculo previo, la liberación del cupón al anular, los descuentos del día en el reporte diario y los descuentos en el resumen;
  - el precio preferencial para el personal compite con las promociones: la línea recibe el mayor de los dos descuentos.

## Impact

- **Código.**
  - Nuevo módulo Maven `tienda/precios`.
  - Cambios en `tienda/ventas`: cálculo de la venta, líneas, anulación y reporte diario.
  - Cambio en `tienda/catalogo`: el cambio del precio base avisa al historial.
  - `tienda/inventario` expone el último costo de compra.
  - Contratos nuevos en `compartido.api`.
- **Datos.**
  - Migración de control `V1_10__precios.sql`: módulo, dependencia, permisos, planes y parámetros `MARGEN_OBJETIVO`, `BASE_COSTO_PRECIO` y `REDONDEO_PRECIO`.
  - Migración de empresa nueva: precios, promociones, cupones y sus usos, columnas de promoción en `venta_detalle` y de cupón en `venta`, y descuentos en `reporte_diario`.
- **API.** `/api/v1/precios/**`, `/api/v1/promociones/**`, `/api/v1/cupones/**` y `POST /api/v1/ventas/calculo`. `POST /api/v1/ventas` acepta `cupon`.
- **Compatibilidad.** Sin el módulo PRECIOS activo, la venta detallada funciona igual que hoy. Las ventas existentes quedan sin promoción.
