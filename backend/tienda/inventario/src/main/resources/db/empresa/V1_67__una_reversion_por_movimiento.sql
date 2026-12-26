-- Cambio cuadrar-stock-al-revertir-y-mudar (#39): un movimiento se revierte una sola vez. La reversión ya bloquea la
-- fila del movimiento; este índice es el respaldo si dos reversiones llegaran a la vez por otro camino.
CREATE UNIQUE INDEX ux_movimiento_revierte_a ON movimiento (revierte_a) WHERE revierte_a IS NOT NULL;
