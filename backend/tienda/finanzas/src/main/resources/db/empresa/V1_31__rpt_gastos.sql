-- Fuente de reportes de gastos fijos: vista de solo lectura publicada por el módulo FINANZAS.

-- Una fila por obligación de gasto fijo. Mientras un gasto por recibo espera su recibo, el monto es el estimado y
-- la obligación no puede quedar pagada. Estado: OMITIDA si fue omitida; PAGADA si pagado >= monto; VENCIDA si
-- venció antes de hoy (hora de Lima); si no, PENDIENTE.
CREATE VIEW rpt_gastos AS
WITH base AS (
    SELECT o.*, g.nombre, s.nombre AS sede,
           (g.forma = 'RECIBO' AND NOT o.recibo AND NOT o.omitida) AS espera_recibo
      FROM gasto_obligacion o
      JOIN gasto_fijo g ON g.id = o.gasto_id
      LEFT JOIN sede s ON s.id = g.sede_id
), montos AS (
    SELECT b.*, CASE WHEN b.espera_recibo THEN coalesce(b.estimado, b.monto) ELSE b.monto END AS monto_real
      FROM base b
)
SELECT m.nombre                                                  AS gasto,
       m.categoria                                               AS categoria,
       m.sede                                                    AS sede,
       m.periodo_inicio                                          AS periodo_inicio,
       m.periodo_fin                                             AS periodo_fin,
       m.vencimiento                                             AS vencimiento,
       m.monto_real                                              AS monto,
       m.espera_recibo                                           AS estimado,
       m.pagado                                                  AS pagado,
       CASE WHEN m.omitida THEN 0 ELSE greatest(m.monto_real - m.pagado, 0) END AS saldo,
       CASE WHEN m.omitida THEN 'OMITIDA'
            WHEN NOT m.espera_recibo AND m.pagado >= m.monto_real THEN 'PAGADA'
            WHEN m.vencimiento < (now() AT TIME ZONE 'America/Lima')::date THEN 'VENCIDA'
            ELSE 'PENDIENTE' END                                 AS estado
  FROM montos m;
