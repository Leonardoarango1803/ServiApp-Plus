-- Cambio completar-filtros-por-sede: columna sede_id (oculta) en las vistas de reportes del módulo inventario.
-- Cada vista copia su definición vigente (V1_28) y agrega sede_id, la sede del almacén, como última columna, para que
-- el motor de reportes filtre por las sedes del usuario. No es un campo del catálogo de la fuente.

-- Sede del almacén.
CREATE OR REPLACE VIEW rpt_stock AS
SELECT pr.codigo                                AS producto_codigo,
       pr.nombre                                AS producto,
       ca.nombre                                AS categoria,
       pr.unidad                                AS unidad,
       se.nombre                                AS sede,
       a.nombre                                 AS almacen,
       a.tipo                                   AS tipo_almacen,
       u.codigo_completo                        AS ubicacion,
       s.cantidad                               AS cantidad,
       pr.stock_minimo                          AS stock_minimo,
       pr.costo                                 AS costo_promedio,
       round(s.cantidad * pr.costo, 2)          AS valor_costo,
       pr.precio                                AS precio,
       round(s.cantidad * pr.precio, 2)         AS valor_precio,
       a.sede_id                                AS sede_id
  FROM stock s
  JOIN producto pr ON pr.id = s.producto_id
  JOIN almacen a ON a.id = s.almacen_id
  LEFT JOIN sede se ON se.id = a.sede_id
  LEFT JOIN ubicacion u ON u.id = s.ubicacion_id
  LEFT JOIN categoria ca ON ca.id = pr.categoria_id
 WHERE s.cantidad <> 0;

-- Sede del almacén del registro del kárdex (sin campo sede visible).
CREATE OR REPLACE VIEW rpt_kardex AS
SELECT k.fecha                                                   AS fecha,
       m.tipo                                                    AS tipo,
       m.motivo                                                  AS motivo,
       m.documento_ref                                           AS documento,
       pr.codigo                                                 AS producto_codigo,
       pr.nombre                                                 AS producto,
       ca.nombre                                                 AS categoria,
       a.nombre                                                  AS almacen,
       u.codigo_completo                                         AS ubicacion,
       greatest(k.cantidad, 0)                                   AS entrada,
       greatest(-k.cantidad, 0)                                  AS salida,
       k.costo_unitario                                          AS costo_unitario,
       round(abs(k.cantidad) * coalesce(k.costo_unitario, 0), 2) AS importe,
       k.saldo                                                   AS saldo,
       k.costo_promedio                                          AS costo_promedio,
       a.sede_id                                                 AS sede_id
  FROM kardex k
  JOIN movimiento m ON m.id = k.movimiento_id
  JOIN producto pr ON pr.id = k.producto_id
  JOIN almacen a ON a.id = k.almacen_id
  LEFT JOIN ubicacion u ON u.id = k.ubicacion_id
  LEFT JOIN categoria ca ON ca.id = pr.categoria_id;
