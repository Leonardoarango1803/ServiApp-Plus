-- Saldo por producto, almacén y ubicación (ubicacion_id NULL = sin ubicación específica)
CREATE TABLE stock (
    id           UUID PRIMARY KEY,
    producto_id  UUID          NOT NULL,
    almacen_id   UUID          NOT NULL,
    ubicacion_id UUID,
    cantidad     NUMERIC(14,3) NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX ux_stock ON stock (producto_id, almacen_id, coalesce(ubicacion_id, '00000000-0000-0000-0000-000000000000'));
CREATE INDEX ix_stock_almacen ON stock (almacen_id);

CREATE TABLE movimiento (
    id               UUID PRIMARY KEY,
    tipo             VARCHAR(30)  NOT NULL,
    motivo           VARCHAR(40)  NOT NULL,
    fecha            DATE         NOT NULL,
    documento_ref    VARCHAR(100),
    observacion      VARCHAR(500),
    revierte_a       UUID REFERENCES movimiento (id),
    revertido        BOOLEAN      NOT NULL DEFAULT FALSE,
    idempotencia     VARCHAR(100) UNIQUE,
    creado_por       UUID,
    creado_en        TIMESTAMPTZ,
    modificado_por   UUID,
    modificado_en    TIMESTAMPTZ
);

-- Kárdex: registro inmutable de cada variación de stock
CREATE TABLE kardex (
    id                BIGSERIAL PRIMARY KEY,
    movimiento_id     UUID          NOT NULL REFERENCES movimiento (id),
    producto_id       UUID          NOT NULL,
    almacen_id        UUID          NOT NULL,
    ubicacion_id      UUID,
    cantidad          NUMERIC(14,3) NOT NULL,
    costo_unitario    NUMERIC(14,4),
    saldo             NUMERIC(14,3) NOT NULL,
    costo_promedio    NUMERIC(14,4),
    cantidad_contada  NUMERIC(14,3),
    cantidad_sistema  NUMERIC(14,3),
    fecha             DATE          NOT NULL,
    registrado_en     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    usuario_id        UUID
);
CREATE INDEX ix_kardex_producto ON kardex (producto_id, almacen_id, fecha);

CREATE OR REPLACE FUNCTION kardex_inmutable() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'El kárdex no se puede modificar ni eliminar';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER tr_kardex_inmutable BEFORE UPDATE OR DELETE ON kardex
    FOR EACH ROW EXECUTE FUNCTION kardex_inmutable();
