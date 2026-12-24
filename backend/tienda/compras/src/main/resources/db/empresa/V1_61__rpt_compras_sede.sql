-- Cambio completar-filtros-por-sede: columna sede_id (oculta) en las vistas de reportes del módulo compras.
-- Cada vista copia su definición vigente (V1_29) y agrega sede_id como última columna, para que el motor de reportes
-- filtre por las sedes del usuario. No es un campo del catálogo de la fuente.

-- Sede de la compra.
CREATE OR REPLACE VIEW rpt_compras_lineas AS
SELECT c.fecha                                                         AS fecha,
       s.nombre                                                        AS sede,
       p.nombre                                                        AS proveedor,
       p.numero_documento                                              AS proveedor_documento,
       c.tipo_comprobante                                              AS tipo_comprobante,
       concat_ws('-', nullif(c.serie, ''), nullif(c.numero, ''))       AS comprobante,
       c.estado                                                        AS estado,
       pr.codigo                                                       AS producto_codigo,
       coalesce(pr.nombre, l.descripcion)                              AS producto,
       l.descripcion                                                   AS descripcion,
       ca.nombre                                                       AS categoria,
       l.cantidad                                                      AS cantidad,
       l.costo_unitario                                                AS costo_unitario,
       round(l.cantidad * l.costo_unitario, 2)                         AS importe,
       c.sede_id                                                       AS sede_id
  FROM compra_linea l
  JOIN compra c ON c.id = l.compra_id
  LEFT JOIN sede s ON s.id = c.sede_id
  LEFT JOIN proveedor p ON p.id = c.proveedor_id
  LEFT JOIN producto pr ON pr.id = l.producto_id
  LEFT JOIN categoria ca ON ca.id = pr.categoria_id
 WHERE c.estado <> 'ANULADA';

-- Sede del documento por pagar.
CREATE OR REPLACE VIEW rpt_cuentas_pagar AS
SELECT p.nombre                 AS proveedor,
       p.numero_documento       AS proveedor_documento,
       s.nombre                 AS sede,
       concat_ws('-', nullif(c.serie, ''), nullif(c.numero, '')) AS comprobante,
       d.emision                AS emision,
       d.vencimiento            AS vencimiento,
       d.monto                  AS monto,
       d.saldo                  AS saldo,
       d.estado                 AS estado,
       CASE WHEN d.estado = 'PENDIENTE' AND d.saldo > 0
            THEN greatest(0, (now() AT TIME ZONE 'America/Lima')::date - d.vencimiento) ELSE 0 END AS dias_atraso,
       d.sede_id                AS sede_id
  FROM documento_pagar d
  JOIN proveedor p ON p.id = d.proveedor_id
  LEFT JOIN sede s ON s.id = d.sede_id
  LEFT JOIN compra c ON c.id = d.compra_id;
