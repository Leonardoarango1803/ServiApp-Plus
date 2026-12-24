-- Fuentes de reportes de inventario: vistas de solo lectura publicadas por el módulo INVENTARIO.

-- Una fila por producto, almacén y ubicación con stock distinto de cero, valorizada al costo promedio y al precio.
CREATE VIEW rpt_stock AS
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
       round(s.cantidad * pr.precio, 2)         AS valor_precio
  FROM stock s
  JOIN producto pr ON pr.id = s.producto_id
  JOIN almacen a ON a.id = s.almacen_id
  LEFT JOIN sede se ON se.id = a.sede_id
  LEFT JOIN ubicacion u ON u.id = s.ubicacion_id
  LEFT JOIN categoria ca ON ca.id = pr.categoria_id
 WHERE s.cantidad <> 0;

-- Una fila por registro del kárdex.
CREATE VIEW rpt_kardex AS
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
       k.costo_promedio                                          AS costo_promedio
  FROM kardex k
  JOIN movimiento m ON m.id = k.movimiento_id
  JOIN producto pr ON pr.id = k.producto_id
  JOIN almacen a ON a.id = k.almacen_id
  LEFT JOIN ubicacion u ON u.id = k.ubicacion_id
  LEFT JOIN categoria ca ON ca.id = pr.categoria_id;
