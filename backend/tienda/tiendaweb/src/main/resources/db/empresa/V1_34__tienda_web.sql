-- Tienda web: configuración, formas de entrega, productos publicados, pedidos y antiabuso.

CREATE TABLE tienda_web (
    id                       SMALLINT PRIMARY KEY DEFAULT 1 CHECK (id = 1),
    slug                     VARCHAR(40),
    nombre                   VARCHAR(80),
    descripcion              VARCHAR(300),
    whatsapp                 VARCHAR(12),
    horario                  VARCHAR(200),
    bienvenida               VARCHAR(300),
    medios_pago              JSONB        NOT NULL DEFAULT '[]',
    canales                  JSONB        NOT NULL DEFAULT '["WHATSAPP"]',
    color                    VARCHAR(7),
    logo_ruta                VARCHAR(200),
    logo_tipo                VARCHAR(40),
    logo_sha256              VARCHAR(64),
    modo_reserva             VARCHAR(20)  NOT NULL DEFAULT 'AL_CONFIRMAR',
    horas_confirmar          INTEGER      NOT NULL DEFAULT 24 CHECK (horas_confirmar BETWEEN 1 AND 72),
    horas_reserva            INTEGER      NOT NULL DEFAULT 48 CHECK (horas_reserva BETWEEN 1 AND 168),
    modo_disponibilidad      VARCHAR(20)  NOT NULL DEFAULT 'POCAS_UNIDADES',
    umbral                   INTEGER      NOT NULL DEFAULT 3 CHECK (umbral BETWEEN 1 AND 20),
    cantidad_maxima          INTEGER      NOT NULL DEFAULT 10 CHECK (cantidad_maxima BETWEEN 1 AND 999),
    max_pendientes           INTEGER      NOT NULL DEFAULT 50 CHECK (max_pendientes BETWEEN 10 AND 200),
    pedidos_telefono_dia     INTEGER      NOT NULL DEFAULT 5,
    pendientes_telefono      INTEGER      NOT NULL DEFAULT 2,
    publicada                BOOLEAN      NOT NULL DEFAULT FALSE,
    modificado_por           UUID,
    modificado_en            TIMESTAMPTZ
);

CREATE TABLE tienda_web_banner (
    id            UUID PRIMARY KEY,
    imagen_ruta   VARCHAR(200) NOT NULL,
    imagen_tipo   VARCHAR(40)  NOT NULL,
    sha256        VARCHAR(64)  NOT NULL,
    titulo        VARCHAR(80),
    categoria_id  UUID,
    modelo_id     UUID,
    orden         INTEGER      NOT NULL DEFAULT 0,
    desde         DATE,
    hasta         DATE,
    CHECK (hasta IS NULL OR desde IS NULL OR hasta >= desde)
);

CREATE TABLE tienda_web_recojo (
    sede_id     UUID PRIMARY KEY,
    almacen_id  UUID NOT NULL
);

CREATE TABLE tienda_web_zona (
    id           UUID PRIMARY KEY,
    nombre       VARCHAR(60)   NOT NULL,
    costo_envio  NUMERIC(14,2) NOT NULL CHECK (costo_envio >= 0),
    minimo       NUMERIC(14,2) CHECK (minimo >= 0),
    sede_id      UUID          NOT NULL,
    almacen_id   UUID          NOT NULL,
    activo       BOOLEAN       NOT NULL DEFAULT TRUE
);
CREATE UNIQUE INDEX ux_tienda_web_zona_nombre ON tienda_web_zona (lower(nombre));

-- Productos sueltos publicados y variantes excluidas de un modelo publicado.
CREATE TABLE tienda_web_producto (
    producto_id  UUID PRIMARY KEY,
    descripcion  VARCHAR(1000),
    orden        INTEGER NOT NULL DEFAULT 0,
    destacado    BOOLEAN NOT NULL DEFAULT FALSE,
    excluido     BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE tienda_web_modelo (
    modelo_id    UUID PRIMARY KEY,
    descripcion  VARCHAR(1000),
    orden        INTEGER NOT NULL DEFAULT 0,
    destacado    BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE pedido_web_correlativo (
    id      SMALLINT PRIMARY KEY DEFAULT 1 CHECK (id = 1),
    ultimo  BIGINT   NOT NULL DEFAULT 0
);
INSERT INTO pedido_web_correlativo (id, ultimo) VALUES (1, 0);

CREATE TABLE pedido_web (
    id                  UUID PRIMARY KEY,
    numero              BIGINT        NOT NULL UNIQUE,
    canal               VARCHAR(10)   NOT NULL,
    codigo_hash         VARCHAR(64)   NOT NULL,
    estado              VARCHAR(12)   NOT NULL,
    modo_reserva        VARCHAR(20)   NOT NULL,
    con_reserva         BOOLEAN       NOT NULL DEFAULT FALSE,
    reserva_vence_en    TIMESTAMPTZ,
    reserva_vencida     BOOLEAN       NOT NULL DEFAULT FALSE,
    cliente_nombre      VARCHAR(80)   NOT NULL,
    cliente_telefono    VARCHAR(12)   NOT NULL,
    entrega_tipo        VARCHAR(10)   NOT NULL,
    sede_id             UUID          NOT NULL,
    almacen_id          UUID          NOT NULL,
    zona_id             UUID,
    zona_nombre         VARCHAR(60),
    direccion           VARCHAR(200),
    referencia          VARCHAR(200),
    medio_pago          VARCHAR(40)   NOT NULL,
    nota                VARCHAR(300),
    subtotal            NUMERIC(14,2) NOT NULL,
    descuento           NUMERIC(14,2) NOT NULL,
    cupon_id            UUID,
    cupon               VARCHAR(40),
    descuento_cupon     NUMERIC(14,2) NOT NULL DEFAULT 0,
    cupon_reservado     BOOLEAN       NOT NULL DEFAULT FALSE,
    costo_envio         NUMERIC(14,2) NOT NULL DEFAULT 0,
    total               NUMERIC(14,2) NOT NULL,
    idempotencia        VARCHAR(100)  UNIQUE,
    contenido_hash      VARCHAR(64),
    ip_hash             VARCHAR(64),
    aviso               VARCHAR(16)   NOT NULL DEFAULT 'PENDIENTE',
    aviso_error         VARCHAR(300),
    venta_id            UUID,
    motivo_cancelacion  VARCHAR(300),
    registrado_en       TIMESTAMPTZ   NOT NULL,
    confirmado_en       TIMESTAMPTZ,
    listo_en            TIMESTAMPTZ,
    entregado_en        TIMESTAMPTZ,
    cancelado_en        TIMESTAMPTZ,
    vencido_en          TIMESTAMPTZ
);
CREATE INDEX ix_pedido_web_estado ON pedido_web (estado, registrado_en);
CREATE INDEX ix_pedido_web_telefono ON pedido_web (cliente_telefono, registrado_en);

CREATE TABLE pedido_web_linea (
    id               UUID PRIMARY KEY,
    pedido_id        UUID          NOT NULL REFERENCES pedido_web (id),
    orden            INTEGER       NOT NULL,
    producto_id      UUID          NOT NULL,
    codigo           VARCHAR(60)   NOT NULL,
    nombre           VARCHAR(200)  NOT NULL,
    cantidad         NUMERIC(14,3) NOT NULL CHECK (cantidad > 0),
    precio_base      NUMERIC(14,2) NOT NULL,
    precio_unitario  NUMERIC(14,2) NOT NULL,
    descuento        NUMERIC(14,2) NOT NULL,
    subtotal         NUMERIC(14,2) NOT NULL,
    origen           VARCHAR(20)   NOT NULL,
    promocion_id     UUID,
    promocion        VARCHAR(120)
);
CREATE INDEX ix_pedido_web_linea_pedido ON pedido_web_linea (pedido_id);

CREATE TABLE pedido_web_evento (
    id          UUID PRIMARY KEY,
    pedido_id   UUID         NOT NULL REFERENCES pedido_web (id),
    tipo        VARCHAR(20)  NOT NULL,
    detalle     VARCHAR(500),
    usuario_id  UUID,
    fecha       TIMESTAMPTZ  NOT NULL
);
CREATE INDEX ix_pedido_web_evento_pedido ON pedido_web_evento (pedido_id, fecha);

CREATE TABLE telefono_bloqueado (
    telefono     VARCHAR(12) PRIMARY KEY,
    motivo       VARCHAR(200) NOT NULL,
    creado_por   UUID,
    creado_en    TIMESTAMPTZ  NOT NULL
);

CREATE TABLE tienda_web_rechazo (
    id        UUID PRIMARY KEY,
    motivo    VARCHAR(30) NOT NULL,
    telefono  VARCHAR(20),
    fecha     TIMESTAMPTZ NOT NULL
);
CREATE INDEX ix_tienda_web_rechazo_fecha ON tienda_web_rechazo (fecha);
