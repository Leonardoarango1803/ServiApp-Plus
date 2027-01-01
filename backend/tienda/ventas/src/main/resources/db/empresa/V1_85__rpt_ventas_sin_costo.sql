-- Cambio margen-reportes-sin-costo (issue #42): una línea vendida sin costo ya no cuenta como si hubiera costado cero.
-- Copia la definición vigente de rpt_ventas_lineas (V1_59) con dos diferencias:
--   - costo y margen quedan vacíos si el producto salió del inventario con costo 0, sin movimiento, o si su parte del
--     costo, repartida a 4 decimales, da 0.0000, como en la rentabilidad (regla D1 de margen-ventas-sin-costo). Las
--     filas DEVOLUCION hacen lo mismo con el costo de su ingreso;
--   - venta_sin_costo, al final: la venta neta de esas líneas y 0 en las demás (negativa en una devolución), para ver
--     cuánto quedó fuera del margen y calcular el porcentaje con margen / (venta_neta - venta_sin_costo).
-- No cambia datos. El código anterior funciona con esta vista, porque no usa la columna nueva.

CREATE OR REPLACE VIEW rpt_ventas_lineas AS
WITH lineas AS (
    SELECT l.id, l.venta_id, l.producto_id, l.cantidad, l.precio_unitario, l.descuento, l.origen_descuento,
           l.promocion_nombre, l.promocion_id,
           round(l.cantidad * l.precio_unitario, 2)                AS bruto,
           round(l.cantidad * l.precio_unitario, 2) - l.descuento  AS neto
      FROM venta_linea l
), con_venta AS (
    SELECT x.*, v.descuento_cupon,
           sum(greatest(x.neto, 0)) OVER (PARTITION BY x.venta_id)                              AS neto_venta,
           row_number() OVER (PARTITION BY x.venta_id ORDER BY greatest(x.neto, 0) DESC, x.id)  AS posicion,
           sum(x.cantidad) OVER (PARTITION BY x.venta_id, x.producto_id)                        AS cantidad_producto
      FROM lineas x
      JOIN venta v ON v.id = x.venta_id
     WHERE v.estado <> 'ANULADA'
), base AS (
    SELECT c.*,
           CASE WHEN c.descuento_cupon = 0 OR c.neto_venta <= 0 THEN 0
                ELSE round(c.descuento_cupon * greatest(c.neto, 0) / c.neto_venta, 2) END AS cupon_base
      FROM con_venta c
), prorrateo AS (
    SELECT b.*,
           b.cupon_base + CASE WHEN b.posicion = 1 AND b.descuento_cupon <> 0 AND b.neto_venta > 0
                               THEN round(b.descuento_cupon, 2) - sum(b.cupon_base) OVER (PARTITION BY b.venta_id)
                               ELSE 0 END AS cupon
      FROM base b
), salidas AS (
    SELECT movimiento_id, producto_id, sum(-cantidad * coalesce(costo_unitario, 0)) AS costo
      FROM kardex
     WHERE cantidad < 0
     GROUP BY movimiento_id, producto_id
), devueltas AS (
    SELECT dl.venta_linea_id, dl.producto_id, dl.cantidad, dl.importe, d.venta_id, d.fecha_hora, d.movimiento_id,
           sum(dl.cantidad) OVER (PARTITION BY dl.devolucion_id, dl.producto_id) AS cantidad_producto,
           round(dl.cantidad * vl.precio_unitario, 2)                             AS bruto,
           round(vl.descuento * dl.cantidad / vl.cantidad, 2)                     AS descuento
      FROM venta_devolucion_linea dl
      JOIN venta_devolucion d ON d.id = dl.devolucion_id
      JOIN venta_linea vl ON vl.id = dl.venta_linea_id
), ingresos AS (
    SELECT movimiento_id, producto_id, sum(cantidad * coalesce(costo_unitario, 0)) AS costo
      FROM kardex
     WHERE cantidad > 0
     GROUP BY movimiento_id, producto_id
)
SELECT (v.fecha_hora AT TIME ZONE 'America/Lima')::date                       AS fecha,
       to_char(v.fecha_hora AT TIME ZONE 'America/Lima', 'HH24:MI')           AS hora,
       s.nombre                                                                AS sede,
       v.numero                                                                AS numero,
       cl.nombre                                                               AS cliente,
       cl.numero_documento                                                     AS cliente_documento,
       pr.codigo                                                               AS producto_codigo,
       pr.nombre                                                               AS producto,
       ca.nombre                                                               AS categoria,
       pr.unidad                                                               AS unidad,
       p.cantidad                                                              AS cantidad,
       p.precio_unitario                                                       AS precio_unitario,
       p.bruto                                                                 AS venta_bruta,
       p.descuento                                                             AS descuento,
       coalesce(p.origen_descuento, 'NINGUNO')                                 AS origen_descuento,
       p.promocion_nombre                                                      AS promocion,
       v.cupon_codigo                                                          AS cupon,
       p.cupon                                                                 AS cupon_prorrateado,
       p.neto - p.cupon                                                        AS venta_neta,
       c.costo                                                                 AS costo,
       p.neto - p.cupon - c.costo                                              AS margen,
       v.canal                                                                 AS canal,
       coalesce(cp.codigo, cc.codigo)                                          AS campana,
       'VENTA'                                                                 AS tipo,
       v.sede_id                                                               AS sede_id,
       CASE WHEN c.costo IS NULL THEN p.neto - p.cupon ELSE 0 END              AS venta_sin_costo
  FROM prorrateo p
  JOIN venta v ON v.id = p.venta_id
  JOIN sede s ON s.id = v.sede_id
  LEFT JOIN cliente cl ON cl.id = v.cliente_id
  LEFT JOIN producto pr ON pr.id = p.producto_id
  LEFT JOIN categoria ca ON ca.id = pr.categoria_id
  LEFT JOIN salidas k ON k.movimiento_id = v.movimiento_id AND k.producto_id = p.producto_id
 CROSS JOIN LATERAL (
       SELECT CASE WHEN round(coalesce(k.costo, 0) * p.cantidad / p.cantidad_producto, 4) = 0 THEN NULL
                   ELSE round(k.costo * p.cantidad / p.cantidad_producto, 4) END AS costo) c
  LEFT JOIN promocion po ON po.id = p.promocion_id
  LEFT JOIN campana cp ON cp.id = po.campana_id
  LEFT JOIN cupon cu ON cu.id = v.cupon_id
  LEFT JOIN campana cc ON cc.id = cu.campana_id
UNION ALL
SELECT (x.fecha_hora AT TIME ZONE 'America/Lima')::date,
       to_char(x.fecha_hora AT TIME ZONE 'America/Lima', 'HH24:MI'),
       s.nombre,
       v.numero,
       cl.nombre,
       cl.numero_documento,
       pr.codigo,
       pr.nombre,
       ca.nombre,
       pr.unidad,
       -x.cantidad,
       l.precio_unitario,
       -x.bruto,
       -x.descuento,
       coalesce(l.origen_descuento, 'NINGUNO'),
       l.promocion_nombre,
       v.cupon_codigo,
       -(x.bruto - x.descuento - x.importe),
       -x.importe,
       -c.costo,
       -x.importe + c.costo,
       v.canal,
       coalesce(cp.codigo, cc.codigo),
       'DEVOLUCION',
       v.sede_id,
       CASE WHEN c.costo IS NULL THEN -x.importe ELSE 0 END
  FROM devueltas x
  JOIN venta_linea l ON l.id = x.venta_linea_id
  JOIN venta v ON v.id = x.venta_id AND v.estado <> 'ANULADA'
  JOIN sede s ON s.id = v.sede_id
  LEFT JOIN cliente cl ON cl.id = v.cliente_id
  LEFT JOIN producto pr ON pr.id = x.producto_id
  LEFT JOIN categoria ca ON ca.id = pr.categoria_id
  LEFT JOIN ingresos k ON k.movimiento_id = x.movimiento_id AND k.producto_id = x.producto_id
 CROSS JOIN LATERAL (
       SELECT CASE WHEN round(coalesce(k.costo, 0) * x.cantidad / x.cantidad_producto, 4) = 0 THEN NULL
                   ELSE round(k.costo * x.cantidad / x.cantidad_producto, 4) END AS costo) c
  LEFT JOIN promocion po ON po.id = l.promocion_id
  LEFT JOIN campana cp ON cp.id = po.campana_id
  LEFT JOIN cupon cu ON cu.id = v.cupon_id
  LEFT JOIN campana cc ON cc.id = cu.campana_id;
