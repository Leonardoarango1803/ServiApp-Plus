-- Pagos en línea: cuentas de pasarela del negocio, cobros con su historial y reembolsos.

CREATE TABLE cuenta_pasarela (
    id                   UUID PRIMARY KEY,
    pasarela             VARCHAR(30)   NOT NULL,
    modelo               VARCHAR(20)   NOT NULL DEFAULT 'CUENTA_PROPIA',
    modo                 VARCHAR(12)   NOT NULL CHECK (modo IN ('PRUEBA', 'PRODUCCION')),
    -- JSON cifrado con AES-256-GCM (IV aleatorio por valor); nulo al eliminar la cuenta.
    credenciales         TEXT,
    -- Últimos 4 caracteres de cada credencial, para mostrarla sin descifrar.
    mascara              JSONB         NOT NULL DEFAULT '{}',
    medios               JSONB         NOT NULL DEFAULT '[]',
    activa               BOOLEAN       NOT NULL DEFAULT FALSE,
    verificada_en        TIMESTAMPTZ,
    -- Última verificación exitosa en modo PRUEBA: la exige el paso a producción.
    prueba_verificada_en TIMESTAMPTZ,
    verificacion_error   VARCHAR(300),
    token                VARCHAR(64)   UNIQUE,
    eliminada            BOOLEAN       NOT NULL DEFAULT FALSE,
    creado_por           UUID,
    creado_en            TIMESTAMPTZ   NOT NULL,
    modificado_en        TIMESTAMPTZ,
    version              BIGINT        NOT NULL DEFAULT 0
);
-- A lo sumo una cuenta activa por modo.
CREATE UNIQUE INDEX ux_cuenta_pasarela_activa ON cuenta_pasarela (modo) WHERE activa;

CREATE TABLE cobro_en_linea (
    id                 UUID PRIMARY KEY,
    pedido_ref         VARCHAR(80)   NOT NULL UNIQUE,
    descripcion        VARCHAR(120),
    cuenta_id          UUID          NOT NULL REFERENCES cuenta_pasarela (id),
    pasarela           VARCHAR(30)   NOT NULL,
    modo               VARCHAR(12)   NOT NULL,
    monto              NUMERIC(14,2) NOT NULL CHECK (monto > 0),
    moneda             VARCHAR(3)    NOT NULL DEFAULT 'PEN',
    estado             VARCHAR(20)   NOT NULL CHECK (estado IN ('CREADO', 'PENDIENTE', 'APROBADO', 'RECHAZADO',
                                         'EXPIRADO', 'EN_REVISION', 'REEMBOLSADO', 'REEMBOLSADO_PARCIAL')),
    id_externo         VARCHAR(120),
    url_pago           VARCHAR(500),
    vence_en           TIMESTAMPTZ   NOT NULL,
    comision           NUMERIC(14,2),
    neto               NUMERIC(14,2),
    medio              VARCHAR(30),
    reembolsado        NUMERIC(14,2) NOT NULL DEFAULT 0,
    -- Lo que informó la pasarela cuando no coincidía con el cobro (EN_REVISION).
    monto_informado    NUMERIC(14,2),
    moneda_informada   VARCHAR(3),
    aprobado_en        TIMESTAMPTZ,
    creado_en          TIMESTAMPTZ   NOT NULL,
    actualizado_en     TIMESTAMPTZ   NOT NULL,
    version            BIGINT        NOT NULL DEFAULT 0
);
CREATE INDEX ix_cobro_en_linea_estado ON cobro_en_linea (estado, actualizado_en);
CREATE INDEX ix_cobro_en_linea_creado ON cobro_en_linea (creado_en);
CREATE UNIQUE INDEX ux_cobro_en_linea_externo ON cobro_en_linea (pasarela, id_externo) WHERE id_externo IS NOT NULL;

CREATE TABLE cobro_en_linea_evento (
    id            UUID PRIMARY KEY,
    cobro_id      UUID          NOT NULL REFERENCES cobro_en_linea (id) ON DELETE CASCADE,
    origen        VARCHAR(12)   NOT NULL CHECK (origen IN ('CREACION', 'NOTIFICACION', 'CONSULTA', 'RETORNO',
                                    'PROCESO', 'REEMBOLSO')),
    estado        VARCHAR(20)   NOT NULL,
    anterior      VARCHAR(20),
    id_externo    VARCHAR(120),
    -- Resumen sin datos sensibles.
    detalle       VARCHAR(300),
    recibido_en   TIMESTAMPTZ   NOT NULL
);
CREATE INDEX ix_cobro_en_linea_evento ON cobro_en_linea_evento (cobro_id, recibido_en);
-- Deduplicación: un cobro llega a cada uno de estos estados una sola vez.
CREATE UNIQUE INDEX ux_cobro_en_linea_evento_estado ON cobro_en_linea_evento (cobro_id, estado)
    WHERE estado IN ('APROBADO', 'EXPIRADO', 'EN_REVISION', 'REEMBOLSADO');

CREATE TABLE reembolso_en_linea (
    id             UUID PRIMARY KEY,
    cobro_id       UUID          NOT NULL REFERENCES cobro_en_linea (id),
    monto          NUMERIC(14,2) NOT NULL CHECK (monto > 0),
    motivo         VARCHAR(200)  NOT NULL,
    tipo           VARCHAR(10)   NOT NULL CHECK (tipo IN ('PASARELA', 'MANUAL')),
    referencia     VARCHAR(120),
    resultado      VARCHAR(10)   NOT NULL CHECK (resultado IN ('EXITOSO', 'RECHAZADO')),
    error          VARCHAR(300),
    usuario_id     UUID,
    registrado_en  TIMESTAMPTZ   NOT NULL
);
CREATE INDEX ix_reembolso_en_linea_cobro ON reembolso_en_linea (cobro_id);
CREATE INDEX ix_reembolso_en_linea_fecha ON reembolso_en_linea (registrado_en);

-- Empresas aprovisionadas antes de este cambio: medio de pago global PAGO_EN_LINEA. En una empresa nueva la lista aún
-- está vacía aquí y el aprovisionamiento copia los ítems globales después.
INSERT INTO lista_valor_item (id, lista, codigo, nombre, orden, activo, atributos, origen, creado_en)
SELECT gen_random_uuid(), 'MEDIO_PAGO', 'PAGO_EN_LINEA', 'Pago en línea', 6, TRUE,
       '{"enLinea": true, "sistema": true}'::jsonb, 'GLOBAL', now()
 WHERE EXISTS (SELECT 1 FROM lista_valor_item WHERE lista = 'MEDIO_PAGO')
ON CONFLICT (lista, codigo) DO NOTHING;
