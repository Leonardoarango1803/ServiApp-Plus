-- Alcance de promociones por modelo de producto (todas sus variantes).
CREATE TABLE promocion_modelo (
    promocion_id  UUID NOT NULL REFERENCES promocion (id) ON DELETE CASCADE,
    modelo_id     UUID NOT NULL,
    PRIMARY KEY (promocion_id, modelo_id)
);
