-- Canal de la venta en las vistas de ventas de los reportes, y campaña de la línea: la de su promoción o, si no
-- tiene, la del cupón de la venta (código de la campaña).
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
       round(coalesce(k.costo, 0) * p.cantidad / p.cantidad_producto, 4)       AS costo,
       p.neto - p.cupon - round(coalesce(k.costo, 0) * p.cantidad / p.cantidad_producto, 4) AS margen,
       v.canal                                                                 AS canal,
       coalesce(cp.codigo, cc.codigo)                                          AS campana
  FROM prorrateo p
  JOIN venta v ON v.id = p.venta_id
  JOIN sede s ON s.id = v.sede_id
  LEFT JOIN cliente cl ON cl.id = v.cliente_id
  LEFT JOIN producto pr ON pr.id = p.producto_id
  LEFT JOIN categoria ca ON ca.id = pr.categoria_id
  LEFT JOIN salidas k ON k.movimiento_id = v.movimiento_id AND k.producto_id = p.producto_id
  LEFT JOIN promocion po ON po.id = p.promocion_id
  LEFT JOIN campana cp ON cp.id = po.campana_id
  LEFT JOIN cupon cu ON cu.id = v.cupon_id
  LEFT JOIN campana cc ON cc.id = cu.campana_id;

CREATE OR REPLACE VIEW rpt_ventas AS
SELECT (v.fecha_hora AT TIME ZONE 'America/Lima')::date              AS fecha,
       to_char(v.fecha_hora AT TIME ZONE 'America/Lima', 'HH24:MI')  AS hora,
       s.nombre                                                       AS sede,
       v.numero                                                       AS numero,
       cl.nombre                                                      AS cliente,
       cl.numero_documento                                            AS cliente_documento,
       v.estado                                                       AS estado,
       v.subtotal                                                     AS subtotal,
       v.descuento                                                    AS descuento,
       v.cupon_codigo                                                 AS cupon,
       v.descuento_cupon                                              AS descuento_cupon,
       v.total                                                        AS total,
       v.motivo_anulacion                                             AS motivo_anulacion,
       v.cargo_envio                                                  AS cargo_envio,
       v.origen                                                       AS origen,
       v.canal                                                        AS canal
  FROM venta v
  JOIN sede s ON s.id = v.sede_id
  LEFT JOIN cliente cl ON cl.id = v.cliente_id;
