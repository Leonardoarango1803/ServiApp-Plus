-- Fuentes de reportes de caja: vistas de solo lectura publicadas por el módulo CAJA.

-- Una fila por movimiento de caja.
CREATE VIEW rpt_caja_movimientos AS
SELECT (m.fecha_hora AT TIME ZONE 'America/Lima')::date             AS fecha,
       to_char(m.fecha_hora AT TIME ZONE 'America/Lima', 'HH24:MI') AS hora,
       s.nombre                                                      AS sede,
       c.nombre                                                      AS caja,
       m.tipo                                                        AS tipo,
       m.origen                                                      AS origen,
       m.categoria                                                   AS categoria,
       m.naturaleza                                                  AS naturaleza,
       m.medio_pago                                                  AS medio_pago,
       m.efectivo                                                    AS efectivo,
       m.monto                                                       AS monto,
       m.reversion                                                   AS reversion,
       m.proveedor                                                   AS proveedor,
       m.motivo                                                      AS motivo
  FROM caja_movimiento m
  JOIN caja_sesion se ON se.id = m.sesion_id
  JOIN caja c ON c.id = se.caja_id
  LEFT JOIN sede s ON s.id = se.sede_id;

-- Una fila por sesión de caja.
CREATE VIEW rpt_cierres_caja AS
SELECT se.fecha                 AS fecha,
       s.nombre                 AS sede,
       c.nombre                 AS caja,
       se.estado                AS estado,
       se.fondo_inicial         AS fondo_inicial,
       se.esperado              AS esperado,
       se.contado               AS contado,
       se.diferencia            AS diferencia,
       se.venta_sin_registro    AS venta_sin_registro,
       se.guardado              AS guardado,
       se.queda                 AS queda,
       se.observaciones         AS observaciones
  FROM caja_sesion se
  JOIN caja c ON c.id = se.caja_id
  LEFT JOIN sede s ON s.id = se.sede_id;
