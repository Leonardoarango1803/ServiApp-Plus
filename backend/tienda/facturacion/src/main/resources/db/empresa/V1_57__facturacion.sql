-- Facturación electrónica: cuenta con el proveedor OSE/PSE, series por sede, comprobantes (boletas, facturas y notas de
-- crédito) con líneas, cuotas e historial, ventas por emitir, resúmenes diarios y comunicaciones de baja.

CREATE TABLE cuenta_facturacion (
    id                   UUID PRIMARY KEY,
    proveedor            VARCHAR(30)   NOT NULL,
    modo                 VARCHAR(12)   NOT NULL CHECK (modo IN ('PRUEBA', 'PRODUCCION')),
    -- JSON cifrado con AES-256-GCM (IV aleatorio por valor); nulo al eliminar la cuenta.
    credenciales         TEXT,
    -- Últimos 4 caracteres de cada credencial, para mostrarla sin descifrar.
    mascara              JSONB         NOT NULL DEFAULT '{}',
    activa               BOOLEAN       NOT NULL DEFAULT FALSE,
    verificada_en        TIMESTAMPTZ,
    -- Última verificación exitosa en modo PRUEBA con el mismo proveedor: la exige el paso a producción.
    prueba_verificada_en TIMESTAMPTZ,
    verificacion_error   VARCHAR(300),
    eliminada            BOOLEAN       NOT NULL DEFAULT FALSE,
    creado_por           UUID,
    creado_en            TIMESTAMPTZ   NOT NULL,
    modificado_en        TIMESTAMPTZ,
    version              BIGINT        NOT NULL DEFAULT 0
);
-- A lo sumo una cuenta activa por modo.
CREATE UNIQUE INDEX ux_cuenta_facturacion_activa ON cuenta_facturacion (modo) WHERE activa;

-- Código de establecimiento SUNAT de cada sede (0000 = domicilio fiscal).
CREATE TABLE sede_facturacion (
    sede_id                  UUID PRIMARY KEY,
    codigo_establecimiento   VARCHAR(4)    NOT NULL CHECK (codigo_establecimiento ~ '^[0-9]{4}$'),
    modificado_en            TIMESTAMPTZ   NOT NULL
);

CREATE TABLE serie_comprobante (
    id           UUID PRIMARY KEY,
    sede_id      UUID          NOT NULL,
    tipo         VARCHAR(25)   NOT NULL CHECK (tipo IN ('BOLETA', 'FACTURA', 'NOTA_CREDITO_BOLETA',
                                   'NOTA_CREDITO_FACTURA')),
    serie        VARCHAR(4)    NOT NULL UNIQUE CHECK (serie ~ '^[BF][A-Z0-9]{3}$'),
    -- Próximo número a emitir.
    siguiente    BIGINT        NOT NULL DEFAULT 1 CHECK (siguiente BETWEEN 1 AND 99999999),
    activa       BOOLEAN       NOT NULL DEFAULT TRUE,
    creado_por   UUID,
    creado_en    TIMESTAMPTZ   NOT NULL,
    version      BIGINT        NOT NULL DEFAULT 0,
    CHECK ((tipo IN ('BOLETA', 'NOTA_CREDITO_BOLETA') AND serie LIKE 'B%')
        OR (tipo IN ('FACTURA', 'NOTA_CREDITO_FACTURA') AND serie LIKE 'F%'))
);
-- Una serie activa por sede y tipo.
CREATE UNIQUE INDEX ux_serie_comprobante_activa ON serie_comprobante (sede_id, tipo) WHERE activa;

CREATE TABLE comprobante (
    id                        UUID PRIMARY KEY,
    -- BOLETA, FACTURA o NOTA_CREDITO; tipo_sunat 03, 01 o 07.
    tipo                      VARCHAR(15)   NOT NULL CHECK (tipo IN ('BOLETA', 'FACTURA', 'NOTA_CREDITO')),
    tipo_sunat                VARCHAR(2)    NOT NULL,
    serie                     VARCHAR(4)    NOT NULL,
    numero                    BIGINT        NOT NULL,
    sede_id                   UUID          NOT NULL,
    -- VENTA, MANUAL, ANULACION (nota de crédito 01) o DEVOLUCION (nota de crédito 07).
    origen                    VARCHAR(12)   NOT NULL CHECK (origen IN ('VENTA', 'MANUAL', 'ANULACION', 'DEVOLUCION')),
    venta_id                  UUID,
    devolucion_id             UUID,
    -- Comprobante al que se refiere una nota de crédito.
    referencia_id             UUID REFERENCES comprobante (id),
    motivo_nota_codigo        VARCHAR(2),
    motivo_nota               VARCHAR(250),
    fecha_emision             DATE          NOT NULL,
    emitido_en                TIMESTAMPTZ   NOT NULL,
    -- Tipo de documento SUNAT (catálogo 06): 0 sin documento, 1 DNI, 4 carné de extranjería, 6 RUC, 7 pasaporte.
    cliente_id                UUID,
    cliente_tipo_documento    VARCHAR(1)    NOT NULL,
    cliente_numero_documento  VARCHAR(15),
    cliente_nombre            VARCHAR(200)  NOT NULL,
    cliente_direccion         VARCHAR(300),
    moneda                    VARCHAR(3)    NOT NULL DEFAULT 'PEN',
    tasa_igv                  NUMERIC(6,4)  NOT NULL,
    gravadas                  NUMERIC(14,2) NOT NULL DEFAULT 0,
    exoneradas                NUMERIC(14,2) NOT NULL DEFAULT 0,
    inafectas                 NUMERIC(14,2) NOT NULL DEFAULT 0,
    igv                       NUMERIC(14,2) NOT NULL DEFAULT 0,
    total                     NUMERIC(14,2) NOT NULL CHECK (total >= 0),
    forma_pago                VARCHAR(10)   NOT NULL DEFAULT 'CONTADO' CHECK (forma_pago IN ('CONTADO', 'CREDITO')),
    monto_pendiente           NUMERIC(14,2),
    estado                    VARCHAR(30)   NOT NULL CHECK (estado IN ('PENDIENTE', 'ENVIADO', 'ACEPTADO',
                                  'ACEPTADO_CON_OBSERVACIONES', 'RECHAZADO', 'ANULADO')),
    -- Emitido con una cuenta de prueba: sin validez ante SUNAT.
    prueba                    BOOLEAN       NOT NULL DEFAULT FALSE,
    cuenta_id                 UUID REFERENCES cuenta_facturacion (id),
    proveedor                 VARCHAR(30),
    intentos                  INTEGER       NOT NULL DEFAULT 0,
    proximo_intento           TIMESTAMPTZ,
    ultimo_error              VARCHAR(500),
    codigo_respuesta          VARCHAR(10),
    mensaje_respuesta         VARCHAR(500),
    observaciones             JSONB,
    hash                      VARCHAR(100),
    xml_ruta                  VARCHAR(300),
    cdr_ruta                  VARCHAR(300),
    pdf_ruta                  VARCHAR(300),
    fuera_de_plazo            BOOLEAN       NOT NULL DEFAULT FALSE,
    aceptado_en               TIMESTAMPTZ,
    creado_por                UUID,
    creado_en                 TIMESTAMPTZ   NOT NULL,
    actualizado_en            TIMESTAMPTZ   NOT NULL,
    version                   BIGINT        NOT NULL DEFAULT 0,
    UNIQUE (serie, numero)
);
CREATE INDEX ix_comprobante_envio ON comprobante (estado, proximo_intento);
CREATE INDEX ix_comprobante_venta ON comprobante (venta_id);
CREATE INDEX ix_comprobante_fecha ON comprobante (fecha_emision, sede_id);
CREATE INDEX ix_comprobante_referencia ON comprobante (referencia_id);
-- Una venta tiene a lo sumo una boleta o factura vigente (no rechazada ni dada de baja).
CREATE UNIQUE INDEX ux_comprobante_venta_vigente ON comprobante (venta_id)
    WHERE tipo IN ('BOLETA', 'FACTURA') AND venta_id IS NOT NULL AND estado NOT IN ('RECHAZADO', 'ANULADO');

CREATE TABLE comprobante_linea (
    id                 UUID PRIMARY KEY,
    comprobante_id     UUID          NOT NULL REFERENCES comprobante (id) ON DELETE CASCADE,
    orden              INTEGER       NOT NULL,
    venta_linea_id     UUID,
    producto_id        UUID,
    codigo             VARCHAR(60),
    descripcion        VARCHAR(250)  NOT NULL,
    -- Código de unidad SUNAT (catálogo 03), ZZ para servicios.
    unidad_sunat       VARCHAR(3)    NOT NULL,
    cantidad           NUMERIC(14,3) NOT NULL CHECK (cantidad > 0),
    -- Precio unitario con IGV y valor unitario sin IGV.
    precio_unitario    NUMERIC(16,6) NOT NULL,
    valor_unitario     NUMERIC(16,6) NOT NULL,
    afectacion         VARCHAR(10)   NOT NULL CHECK (afectacion IN ('GRAVADO', 'EXONERADO', 'INAFECTO')),
    -- Catálogo 07: 10 gravado, 20 exonerado, 30 inafecto.
    codigo_afectacion  VARCHAR(2)    NOT NULL,
    valor_venta        NUMERIC(14,2) NOT NULL,
    igv                NUMERIC(14,2) NOT NULL,
    importe            NUMERIC(14,2) NOT NULL,
    UNIQUE (comprobante_id, orden)
);

CREATE TABLE comprobante_cuota (
    id               UUID PRIMARY KEY,
    comprobante_id   UUID          NOT NULL REFERENCES comprobante (id) ON DELETE CASCADE,
    numero           INTEGER       NOT NULL,
    monto            NUMERIC(14,2) NOT NULL CHECK (monto > 0),
    vencimiento      DATE          NOT NULL,
    UNIQUE (comprobante_id, numero)
);

CREATE TABLE comprobante_evento (
    id               UUID PRIMARY KEY,
    comprobante_id   UUID          NOT NULL REFERENCES comprobante (id) ON DELETE CASCADE,
    -- EMISION, ENVIO, CONSULTA, RESUMEN, BAJA, REENVIO o NOTA.
    origen           VARCHAR(12)   NOT NULL,
    estado           VARCHAR(30)   NOT NULL,
    anterior         VARCHAR(30),
    codigo           VARCHAR(10),
    -- Resumen sin datos sensibles.
    detalle          VARCHAR(500),
    usuario_id       UUID,
    registrado_en    TIMESTAMPTZ   NOT NULL
);
CREATE INDEX ix_comprobante_evento ON comprobante_evento (comprobante_id, registrado_en);

-- Ventas que debían llevar comprobante y no lo tienen vigente: sin cuenta o serie al confirmarse, o con su
-- comprobante rechazado o dado de baja. Salen de la lista al emitirse su comprobante o al anularse la venta.
CREATE TABLE venta_por_emitir (
    venta_id       UUID PRIMARY KEY,
    sede_id        UUID          NOT NULL,
    -- BOLETA o FACTURA: el comprobante pedido.
    tipo           VARCHAR(15)   NOT NULL,
    -- SIN_CUENTA, SIN_SERIE, RECHAZADO o BAJA.
    motivo         VARCHAR(12)   NOT NULL,
    fecha_venta    DATE          NOT NULL,
    total          NUMERIC(14,2) NOT NULL,
    cliente_nombre VARCHAR(200),
    creado_en      TIMESTAMPTZ   NOT NULL
);
CREATE INDEX ix_venta_por_emitir_sede ON venta_por_emitir (sede_id, fecha_venta);

CREATE TABLE resumen_diario (
    id                 UUID PRIMARY KEY,
    -- Fecha de emisión de los comprobantes que reúne.
    fecha_referencia   DATE          NOT NULL,
    -- Identificador del envío, RC-AAAAMMDD-n.
    identificador      VARCHAR(20)   NOT NULL UNIQUE,
    estado             VARCHAR(12)   NOT NULL CHECK (estado IN ('PENDIENTE', 'ENVIADO', 'ACEPTADO', 'RECHAZADO')),
    cuenta_id          UUID REFERENCES cuenta_facturacion (id),
    prueba             BOOLEAN       NOT NULL DEFAULT FALSE,
    ticket             VARCHAR(100),
    intentos           INTEGER       NOT NULL DEFAULT 0,
    proximo_intento    TIMESTAMPTZ,
    codigo_respuesta   VARCHAR(10),
    mensaje_respuesta  VARCHAR(500),
    creado_en          TIMESTAMPTZ   NOT NULL,
    actualizado_en     TIMESTAMPTZ   NOT NULL,
    version            BIGINT        NOT NULL DEFAULT 0
);
CREATE INDEX ix_resumen_diario_estado ON resumen_diario (estado, proximo_intento);

CREATE TABLE resumen_item (
    resumen_id       UUID          NOT NULL REFERENCES resumen_diario (id) ON DELETE CASCADE,
    comprobante_id   UUID          NOT NULL REFERENCES comprobante (id),
    -- ADICIONAR o ANULAR (boleta dada de baja).
    condicion        VARCHAR(10)   NOT NULL CHECK (condicion IN ('ADICIONAR', 'ANULAR')),
    PRIMARY KEY (resumen_id, comprobante_id)
);
CREATE INDEX ix_resumen_item_comprobante ON resumen_item (comprobante_id);

CREATE TABLE comunicacion_baja (
    id                 UUID PRIMARY KEY,
    comprobante_id     UUID          NOT NULL REFERENCES comprobante (id),
    motivo             VARCHAR(250)  NOT NULL,
    -- Identificador del envío, RA-AAAAMMDD-n; nulo si la baja viaja en el resumen diario.
    identificador      VARCHAR(20)   UNIQUE,
    estado             VARCHAR(12)   NOT NULL CHECK (estado IN ('PENDIENTE', 'ENVIADO', 'ACEPTADO', 'RECHAZADO')),
    cuenta_id          UUID REFERENCES cuenta_facturacion (id),
    ticket             VARCHAR(100),
    intentos           INTEGER       NOT NULL DEFAULT 0,
    proximo_intento    TIMESTAMPTZ,
    codigo_respuesta   VARCHAR(10),
    mensaje_respuesta  VARCHAR(500),
    usuario_id         UUID,
    creado_en          TIMESTAMPTZ   NOT NULL,
    actualizado_en     TIMESTAMPTZ   NOT NULL,
    version            BIGINT        NOT NULL DEFAULT 0
);
CREATE INDEX ix_comunicacion_baja_estado ON comunicacion_baja (estado, proximo_intento);
-- Una baja en curso o aceptada por comprobante.
CREATE UNIQUE INDEX ux_comunicacion_baja_vigente ON comunicacion_baja (comprobante_id) WHERE estado <> 'RECHAZADO';

-- Agente B: ticket del proveedor de un comprobante ENVIADO (recibido, con la respuesta en curso) y número de la venta
-- por emitir, para sus avisos y su lista.
ALTER TABLE comprobante ADD COLUMN ticket VARCHAR(100);
ALTER TABLE venta_por_emitir ADD COLUMN venta_numero BIGINT;
