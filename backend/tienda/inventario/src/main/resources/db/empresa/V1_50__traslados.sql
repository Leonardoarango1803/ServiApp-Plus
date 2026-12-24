-- Traslados de mercadería entre sedes: despacho, tránsito, recepción con diferencias y solicitudes.
-- El tránsito no es un almacén: es la suma de las líneas de los traslados EN_TRANSITO.

-- Correlativo de traslados por sede de origen (TR-<código de sede>-000001).
CREATE TABLE secuencia_traslado (
    sede_id  UUID PRIMARY KEY,
    ultimo   INT  NOT NULL
);

CREATE TABLE solicitud_traslado (
    id                UUID PRIMARY KEY,
    sede_solicitante_id UUID        NOT NULL,
    sede_origen_id    UUID         NOT NULL,
    estado            VARCHAR(12)  NOT NULL
        CHECK (estado IN ('PENDIENTE', 'ATENDIDA', 'RECHAZADA', 'CANCELADA')),
    observacion       VARCHAR(500),
    motivo_rechazo    VARCHAR(300),
    traslado_id       UUID,
    creado_por        UUID,
    creado_en         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    resuelto_por      UUID,
    resuelto_en       TIMESTAMPTZ,
    CHECK (sede_solicitante_id <> sede_origen_id)
);
CREATE INDEX ix_solicitud_traslado_solicitante ON solicitud_traslado (sede_solicitante_id, estado);
CREATE INDEX ix_solicitud_traslado_origen ON solicitud_traslado (sede_origen_id, estado);

CREATE TABLE solicitud_traslado_linea (
    id            UUID PRIMARY KEY,
    solicitud_id  UUID          NOT NULL REFERENCES solicitud_traslado (id) ON DELETE CASCADE,
    orden         INT           NOT NULL,
    producto_id   UUID          NOT NULL,
    cantidad      NUMERIC(14,3) NOT NULL CHECK (cantidad > 0)
);
CREATE INDEX ix_solicitud_traslado_linea ON solicitud_traslado_linea (solicitud_id);

CREATE TABLE traslado (
    id                       UUID PRIMARY KEY,
    numero                   VARCHAR(50)  NOT NULL UNIQUE,
    sede_origen_id           UUID         NOT NULL,
    almacen_origen_id        UUID         NOT NULL,
    ubicacion_origen_id      UUID,
    sede_destino_id          UUID         NOT NULL,
    almacen_destino_id       UUID,
    estado                   VARCHAR(30)  NOT NULL
        CHECK (estado IN ('EN_TRANSITO', 'RECIBIDO', 'RECIBIDO_CON_DIFERENCIAS', 'ANULADO')),
    observacion              VARCHAR(500),
    motivo_anulacion         VARCHAR(300),
    solicitud_id             UUID REFERENCES solicitud_traslado (id),
    movimiento_envio_id      UUID         NOT NULL REFERENCES movimiento (id),
    movimiento_recepcion_id  UUID REFERENCES movimiento (id),
    movimiento_anulacion_id  UUID REFERENCES movimiento (id),
    fecha_despacho           DATE         NOT NULL,
    despachado_por           UUID,
    despachado_en            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    fecha_recepcion          DATE,
    recibido_por             UUID,
    recibido_en              TIMESTAMPTZ,
    anulado_por              UUID,
    anulado_en               TIMESTAMPTZ,
    CHECK (sede_origen_id <> sede_destino_id)
);
CREATE INDEX ix_traslado_origen ON traslado (sede_origen_id, estado);
CREATE INDEX ix_traslado_destino ON traslado (sede_destino_id, estado);
CREATE INDEX ix_traslado_estado ON traslado (estado);

-- solicitud_traslado.traslado_id no lleva clave foránea: traslado.solicitud_id ya apunta a la solicitud, y el ciclo
-- impediría ordenar la carga de los respaldos. Los dos vínculos se escriben en la misma transacción al atender.
CREATE INDEX ix_solicitud_traslado_traslado ON solicitud_traslado (traslado_id);

-- costo_unitario: costo promedio del producto al despachar; valoriza la diferencia y los ingresos del traslado.
CREATE TABLE traslado_linea (
    id                 UUID PRIMARY KEY,
    traslado_id        UUID          NOT NULL REFERENCES traslado (id) ON DELETE CASCADE,
    orden              INT           NOT NULL,
    producto_id        UUID          NOT NULL,
    cantidad_enviada   NUMERIC(14,3) NOT NULL CHECK (cantidad_enviada > 0),
    cantidad_recibida  NUMERIC(14,3) CHECK (cantidad_recibida >= 0),
    costo_unitario     NUMERIC(14,4) NOT NULL,
    motivo_diferencia  VARCHAR(12)   CHECK (motivo_diferencia IN ('FALTANTE', 'DANADO', 'OTRO')),
    CHECK (cantidad_recibida IS NULL OR cantidad_recibida <= cantidad_enviada)
);
CREATE INDEX ix_traslado_linea_traslado ON traslado_linea (traslado_id);
CREATE INDEX ix_traslado_linea_producto ON traslado_linea (producto_id);
