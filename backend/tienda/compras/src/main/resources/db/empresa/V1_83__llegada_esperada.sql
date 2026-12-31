-- Fecha en que se espera que una recepción en camino llegue a la tienda: opcional, para la agenda y las tareas del
-- inicio. Sin valor inicial: las recepciones anteriores no tienen fecha esperada.
ALTER TABLE recepcion ADD COLUMN llegada_esperada DATE;
