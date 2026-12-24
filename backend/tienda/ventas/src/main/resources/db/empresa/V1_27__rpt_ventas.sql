-- Fuentes de reportes de ventas: vistas de solo lectura publicadas por el módulo VENTAS.
-- Las fechas van en hora de Lima. "Hoy" es (now() AT TIME ZONE 'America/Lima')::date.

-- Una fila por línea de venta detallada no anulada. El cupón se reparte entre las líneas de la venta según su neto
-- (a céntimos, el residuo en la línea de mayor neto, la primera por id si empatan), igual que Prorrateo. El costo es
-- el de la salida del kárdex del movimiento de la venta, repartido entre las líneas del producto según la cantidad,
-- igual que la rentabilidad de simuladores.
CREATE VIEW rpt_ventas_lineas AS
WITH lineas AS (
    SELECT l.id, l.venta_id, l.producto_id, l.cantidad, l.precio_unitario, l.descuento, l.origen_descuento,
           l.promocion_nombre,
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
       p.neto - p.cupon - round(coalesce(k.costo, 0) * p.cantidad / p.cantidad_producto, 4) AS margen
  FROM prorrateo p
  JOIN venta v ON v.id = p.venta_id
  JOIN sede s ON s.id = v.sede_id
  LEFT JOIN cliente cl ON cl.id = v.cliente_id
  LEFT JOIN producto pr ON pr.id = p.producto_id
  LEFT JOIN categoria ca ON ca.id = pr.categoria_id
  LEFT JOIN salidas k ON k.movimiento_id = v.movimiento_id AND k.producto_id = p.producto_id;

-- Una fila por venta detallada, anulada o no.
CREATE VIEW rpt_ventas AS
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
       v.motivo_anulacion                                             AS motivo_anulacion
  FROM venta v
  JOIN sede s ON s.id = v.sede_id
  LEFT JOIN cliente cl ON cl.id = v.cliente_id;

-- Una fila por medio de pago de cada venta detallada no anulada y de cada reporte diario.
CREATE VIEW rpt_ventas_pagos AS
SELECT (v.fecha_hora AT TIME ZONE 'America/Lima')::date AS fecha,
       s.nombre                                          AS sede,
       'DETALLADA'                                       AS origen,
       v.numero                                          AS numero,
       p.medio_pago                                      AS medio_pago,
       p.monto                                           AS monto
  FROM venta_pago p
  JOIN venta v ON v.id = p.venta_id
  JOIN sede s ON s.id = v.sede_id
 WHERE v.estado <> 'ANULADA'
UNION ALL
SELECT r.fecha, s.nombre, 'REPORTE_DIARIO', NULL, p.medio_pago, p.monto
  FROM reporte_diario_pago p
  JOIN reporte_diario r ON r.id = p.reporte_id
  JOIN sede s ON s.id = r.sede_id;

-- Una fila por cuenta por cobrar, con los días de atraso mientras quede saldo.
CREATE VIEW rpt_cuentas_cobrar AS
SELECT cl.nombre            AS cliente,
       cl.numero_documento  AS cliente_documento,
       v.numero             AS venta_numero,
       s.nombre             AS sede,
       c.emision            AS emision,
       c.vencimiento        AS vencimiento,
       c.monto              AS monto,
       c.saldo              AS saldo,
       c.estado             AS estado,
       CASE WHEN c.estado = 'PENDIENTE' AND c.saldo > 0 AND c.vencimiento IS NOT NULL
            THEN greatest(0, (now() AT TIME ZONE 'America/Lima')::date - c.vencimiento) ELSE 0 END AS dias_atraso
  FROM cuenta_cobrar c
  JOIN cliente cl ON cl.id = c.cliente_id
  LEFT JOIN venta v ON v.id = c.venta_id
  LEFT JOIN sede s ON s.id = c.sede_id;

-- Una fila por cobro a clientes.
CREATE VIEW rpt_cobros AS
SELECT cl.nombre            AS cliente,
       cl.numero_documento  AS cliente_documento,
       c.fecha              AS fecha,
       s.nombre             AS sede,
       c.medio_pago         AS medio_pago,
       c.monto              AS monto,
       c.estado             AS estado
  FROM cobro c
  JOIN cliente cl ON cl.id = c.cliente_id
  LEFT JOIN sede s ON s.id = c.sede_id;
