-- Devolución parcial de una venta detallada: líneas y cantidades devueltas, con el stock y el dinero de vuelta.

CREATE TABLE venta_devolucion (
    id               UUID PRIMARY KEY,
    venta_id         UUID          NOT NULL REFERENCES venta (id),
    sede_id          UUID          NOT NULL,
    fecha_hora       TIMESTAMPTZ   NOT NULL,
    motivo           VARCHAR(300)  NOT NULL,
    almacen_id       UUID          NOT NULL,
    total            NUMERIC(14,2) NOT NULL CHECK (total >= 0),
    -- Parte del total que redujo el documento por cobrar; el resto salió de caja.
    a_cuenta         NUMERIC(14,2) NOT NULL DEFAULT 0,
    efectivo         NUMERIC(14,2) NOT NULL DEFAULT 0,
    movimiento_id    UUID,
    caja_sesion_id   UUID,
    usuario_id       UUID,
    creado_en        TIMESTAMPTZ   NOT NULL
);
CREATE INDEX ix_venta_devolucion_venta ON venta_devolucion (venta_id);
CREATE INDEX ix_venta_devolucion_fecha ON venta_devolucion (sede_id, fecha_hora);

CREATE TABLE venta_devolucion_linea (
    id              UUID PRIMARY KEY,
    devolucion_id   UUID          NOT NULL REFERENCES venta_devolucion (id) ON DELETE CASCADE,
    venta_linea_id  UUID          NOT NULL REFERENCES venta_linea (id),
    producto_id     UUID          NOT NULL,
    cantidad        NUMERIC(14,3) NOT NULL CHECK (cantidad > 0),
    importe         NUMERIC(14,2) NOT NULL CHECK (importe >= 0)
);
CREATE INDEX ix_venta_devolucion_linea ON venta_devolucion_linea (venta_linea_id);

-- Agente C: las devoluciones en los reportes de ventas. Restan en la fecha de la devolución; una venta DEVUELTA sigue
-- contando en su fecha y las devoluciones de una venta anulada no restan (la anulación ya la quita entera).

-- Líneas vendidas y, con tipo DEVOLUCION y montos negativos, las devueltas: cantidad, venta bruta, descuento y cupón
-- en proporción a lo devuelto, la venta neta es el importe devuelto y el costo es el del ingreso de la devolución.
-- Se reemplaza con DROP porque los montos negativos cambian la precisión de las columnas; las columnas de V1_44 se
-- mantienen en su orden y se agrega tipo al final.
DROP VIEW IF EXISTS rpt_ventas_lineas;
CREATE VIEW rpt_ventas_lineas AS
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
       round(coalesce(k.costo, 0) * p.cantidad / p.cantidad_producto, 4)       AS costo,
       p.neto - p.cupon - round(coalesce(k.costo, 0) * p.cantidad / p.cantidad_producto, 4) AS margen,
       v.canal                                                                 AS canal,
       coalesce(cp.codigo, cc.codigo)                                          AS campana,
       'VENTA'                                                                 AS tipo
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
       -round(coalesce(k.costo, 0) * x.cantidad / x.cantidad_producto, 4),
       -x.importe + round(coalesce(k.costo, 0) * x.cantidad / x.cantidad_producto, 4),
       v.canal,
       coalesce(cp.codigo, cc.codigo),
       'DEVOLUCION'
  FROM devueltas x
  JOIN venta_linea l ON l.id = x.venta_linea_id
  JOIN venta v ON v.id = x.venta_id AND v.estado <> 'ANULADA'
  JOIN sede s ON s.id = v.sede_id
  LEFT JOIN cliente cl ON cl.id = v.cliente_id
  LEFT JOIN producto pr ON pr.id = x.producto_id
  LEFT JOIN categoria ca ON ca.id = pr.categoria_id
  LEFT JOIN ingresos k ON k.movimiento_id = x.movimiento_id AND k.producto_id = x.producto_id
  LEFT JOIN promocion po ON po.id = l.promocion_id
  LEFT JOIN campana cp ON cp.id = po.campana_id
  LEFT JOIN cupon cu ON cu.id = v.cupon_id
  LEFT JOIN campana cc ON cc.id = cu.campana_id;

-- Una fila por venta, con lo devuelto al final.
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
       v.canal                                                        AS canal,
       coalesce((SELECT sum(d.total) FROM venta_devolucion d WHERE d.venta_id = v.id), 0) AS devuelto
  FROM venta v
  JOIN sede s ON s.id = v.sede_id
  LEFT JOIN cliente cl ON cl.id = v.cliente_id;

-- Una fila por línea devuelta, en la fecha de la devolución, con el reembolso de su devolución.
CREATE VIEW rpt_ventas_devoluciones AS
SELECT (d.fecha_hora AT TIME ZONE 'America/Lima')::date              AS fecha,
       to_char(d.fecha_hora AT TIME ZONE 'America/Lima', 'HH24:MI')  AS hora,
       s.nombre                                                       AS sede,
       v.numero                                                       AS numero,
       (v.fecha_hora AT TIME ZONE 'America/Lima')::date              AS fecha_venta,
       v.estado                                                       AS estado_venta,
       cl.nombre                                                      AS cliente,
       cl.numero_documento                                            AS cliente_documento,
       pr.codigo                                                      AS producto_codigo,
       pr.nombre                                                      AS producto,
       ca.nombre                                                      AS categoria,
       dl.cantidad                                                    AS cantidad,
       dl.importe                                                     AS importe,
       d.motivo                                                       AS motivo,
       v.canal                                                        AS canal
  FROM venta_devolucion_linea dl
  JOIN venta_devolucion d ON d.id = dl.devolucion_id
  JOIN venta v ON v.id = d.venta_id
  JOIN sede s ON s.id = d.sede_id
  LEFT JOIN cliente cl ON cl.id = v.cliente_id
  LEFT JOIN producto pr ON pr.id = dl.producto_id
  LEFT JOIN categoria ca ON ca.id = pr.categoria_id;
