-- Cambio limitar-casos-por-responsable (#28): desde cuántos minutos sin respuesta se destaca una conversación.
ALTER TABLE config_atencion
    ADD COLUMN minutos_espera INTEGER NOT NULL DEFAULT 30 CHECK (minutos_espera BETWEEN 1 AND 1440);
