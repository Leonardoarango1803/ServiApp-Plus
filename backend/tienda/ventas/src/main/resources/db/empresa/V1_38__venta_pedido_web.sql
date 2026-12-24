-- Ventas que entregan un pedido de la tienda web: cargo de envío (incluido en el total, fuera de las líneas),
-- origen MOSTRADOR o WEB y número del pedido. La vista de ventas de reportes expone el cargo y el origen.
ALTER TABLE venta ADD COLUMN cargo_envio NUMERIC(14,2) NOT NULL DEFAULT 0;
ALTER TABLE venta ADD COLUMN origen VARCHAR(10) NOT NULL DEFAULT 'MOSTRADOR';
ALTER TABLE venta ADD COLUMN pedido_web_numero BIGINT;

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
       v.origen                                                       AS origen
  FROM venta v
  JOIN sede s ON s.id = v.sede_id
  LEFT JOIN cliente cl ON cl.id = v.cliente_id;
