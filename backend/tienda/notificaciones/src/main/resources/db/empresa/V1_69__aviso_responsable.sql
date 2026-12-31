-- Cambio limitar-casos-por-responsable (#28): un aviso puede llevar un responsable. Con responsable, lo ven solo esa
-- persona y quien tiene el permiso de supervisar su fuente. Los avisos existentes lo toman en la siguiente
-- sincronización, que corre antes de mostrar la bandeja y antes del resumen diario.
ALTER TABLE aviso ADD COLUMN responsable_id UUID;
