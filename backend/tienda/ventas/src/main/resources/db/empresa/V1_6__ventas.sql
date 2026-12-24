CREATE TABLE cliente (
    id                UUID PRIMARY KEY,
    tipo_documento    VARCHAR(20)   NOT NULL,
    numero_documento  VARCHAR(20)   NOT NULL,
    nombre            VARCHAR(200)  NOT NULL,
    telefono          VARCHAR(30),
    saldo             NUMERIC(14,2) NOT NULL DEFAULT 0,
    activo            BOOLEAN       NOT NULL DEFAULT TRUE,
    creado_por        UUID,
    creado_en         TIMESTAMPTZ,
    modificado_por    UUID,
    modificado_en     TIMESTAMPTZ,
    UNIQUE (tipo_documento, numero_documento)
);

-- Correlativos (por ejemplo VENTA:<sede>)
CREATE TABLE secuencia (
    clave  VARCHAR(100) PRIMARY KEY,
    valor  BIGINT       NOT NULL
);

CREATE TABLE reporte_diario (
    id              UUID PRIMARY KEY,
    sede_id         UUID          NOT NULL,
    fecha           DATE          NOT NULL,
    total           NUMERIC(14,2) NOT NULL,
    observaciones   VARCHAR(500),
    creado_por      UUID,
    creado_en       TIMESTAMPTZ,
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ,
    UNIQUE (sede_id, fecha)
);

CREATE TABLE reporte_diario_pago (
    reporte_id  UUID          NOT NULL REFERENCES reporte_diario (id) ON DELETE CASCADE,
    medio_pago  VARCHAR(60)   NOT NULL,
    monto       NUMERIC(14,2) NOT NULL,
    PRIMARY KEY (reporte_id, medio_pago)
);

CREATE TABLE reporte_diario_historial (
    id                UUID PRIMARY KEY,
    reporte_id        UUID        NOT NULL REFERENCES reporte_diario (id),
    datos_anteriores  JSONB       NOT NULL,
    usuario_id        UUID,
    fecha             TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE venta (
    id                 UUID PRIMARY KEY,
    sede_id            UUID          NOT NULL,
    numero             BIGINT        NOT NULL,
    fecha_hora         TIMESTAMPTZ   NOT NULL,
    cliente_id         UUID REFERENCES cliente (id),
    almacen_id         UUID          NOT NULL,
    subtotal           NUMERIC(14,2) NOT NULL,
    descuento          NUMERIC(14,2) NOT NULL DEFAULT 0,
    total              NUMERIC(14,2) NOT NULL,
    estado             VARCHAR(20)   NOT NULL,
    motivo_anulacion   VARCHAR(300),
    anulada_por        UUID,
    anulada_en         TIMESTAMPTZ,
    movimiento_id      UUID,
    idempotencia       VARCHAR(100) UNIQUE,
    creado_por         UUID,
    creado_en          TIMESTAMPTZ,
    modificado_por     UUID,
    modificado_en      TIMESTAMPTZ,
    UNIQUE (sede_id, numero)
);
CREATE INDEX ix_venta_fecha ON venta (sede_id, fecha_hora);

CREATE TABLE venta_linea (
    id               UUID PRIMARY KEY,
    venta_id         UUID          NOT NULL REFERENCES venta (id) ON DELETE CASCADE,
    producto_id      UUID          NOT NULL,
    cantidad         NUMERIC(14,3) NOT NULL,
    precio_unitario  NUMERIC(14,2) NOT NULL,
    descuento        NUMERIC(14,2) NOT NULL DEFAULT 0,
    subtotal         NUMERIC(14,2) NOT NULL
);

CREATE TABLE venta_pago (
    id          UUID PRIMARY KEY,
    venta_id    UUID          NOT NULL REFERENCES venta (id) ON DELETE CASCADE,
    medio_pago  VARCHAR(60)   NOT NULL,
    monto       NUMERIC(14,2) NOT NULL
);
