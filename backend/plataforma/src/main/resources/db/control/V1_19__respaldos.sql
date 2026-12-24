-- Respaldos, restauraciones, exportación de datos y baja de empresas.

-- ---------- Empresa ----------

-- Mantenimiento durante una restauración: no es un estado, la situación comercial no cambia.
ALTER TABLE plataforma.empresa ADD COLUMN en_mantenimiento BOOLEAN NOT NULL DEFAULT FALSE;

-- Al eliminar una empresa se borran sus datos de contacto.
ALTER TABLE plataforma.empresa ALTER COLUMN correo_contacto DROP NOT NULL;

-- El RUC de una empresa ELIMINADA puede registrarse de nuevo.
ALTER TABLE plataforma.empresa DROP CONSTRAINT empresa_ruc_key;
CREATE UNIQUE INDEX ux_empresa_ruc_vigente ON plataforma.empresa (ruc) WHERE estado <> 'ELIMINADA';

-- ---------- Respaldos ----------

CREATE TABLE plataforma.respaldo (
    id              UUID PRIMARY KEY,
    empresa_id      UUID          NOT NULL REFERENCES plataforma.empresa (id),
    tipo            VARCHAR(20)   NOT NULL CHECK (tipo IN ('AUTOMATICO', 'MANUAL', 'PREVIO_RESTAURACION')),
    estado          VARCHAR(20)   NOT NULL CHECK (estado IN ('EN_CURSO', 'COMPLETADO', 'FALLIDO', 'INVALIDO')),
    dia             DATE          NOT NULL,
    motivo          VARCHAR(300),
    operador_id     UUID,
    archivo         VARCHAR(200),
    version_esquema VARCHAR(50),
    tamano          BIGINT,
    filas           JSONB,
    archivos        INTEGER,
    tamano_archivos BIGINT,
    clave_id        VARCHAR(20),
    huella          VARCHAR(64),
    error           TEXT,
    intentos        INTEGER       NOT NULL DEFAULT 0,
    iniciado_en     TIMESTAMPTZ,
    creado_en       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    terminado_en    TIMESTAMPTZ
);
CREATE INDEX ix_respaldo_empresa ON plataforma.respaldo (empresa_id, creado_en DESC);
CREATE INDEX ix_respaldo_cola ON plataforma.respaldo (estado, creado_en) WHERE estado = 'EN_CURSO';
-- Un solo respaldo en curso por empresa, y un solo automático completado o en curso por día.
CREATE UNIQUE INDEX ux_respaldo_en_curso ON plataforma.respaldo (empresa_id) WHERE estado = 'EN_CURSO';
CREATE UNIQUE INDEX ux_respaldo_automatico_dia ON plataforma.respaldo (empresa_id, dia)
    WHERE tipo = 'AUTOMATICO' AND estado IN ('EN_CURSO', 'COMPLETADO');

-- ---------- Restauraciones ----------

CREATE TABLE plataforma.restauracion (
    id                   UUID PRIMARY KEY,
    empresa_id           UUID          NOT NULL REFERENCES plataforma.empresa (id),
    respaldo_id          UUID          NOT NULL REFERENCES plataforma.respaldo (id),
    respaldo_previo_id   UUID          REFERENCES plataforma.respaldo (id),
    estado               VARCHAR(20)   NOT NULL CHECK (estado IN ('EN_CURSO', 'COMPLETADA', 'FALLIDA')),
    motivo               VARCHAR(300)  NOT NULL,
    operador_id          UUID,
    base_anterior        VARCHAR(63),
    base_nueva           VARCHAR(63),
    anterior_eliminada_en TIMESTAMPTZ,
    error                TEXT,
    iniciado_en          TIMESTAMPTZ,
    creado_en            TIMESTAMPTZ   NOT NULL DEFAULT now(),
    terminado_en         TIMESTAMPTZ
);
CREATE INDEX ix_restauracion_empresa ON plataforma.restauracion (empresa_id, creado_en DESC);
CREATE UNIQUE INDEX ux_restauracion_en_curso ON plataforma.restauracion (empresa_id) WHERE estado = 'EN_CURSO';

-- ---------- Exportación de datos ----------

CREATE TABLE plataforma.exportacion_datos (
    id              UUID PRIMARY KEY,
    empresa_id      UUID          NOT NULL REFERENCES plataforma.empresa (id),
    usuario_id      UUID          NOT NULL,
    estado          VARCHAR(20)   NOT NULL
        CHECK (estado IN ('PENDIENTE', 'EN_CURSO', 'LISTA', 'FALLIDA', 'VENCIDA')),
    archivo         VARCHAR(200),
    tamano          BIGINT,
    error           VARCHAR(500),
    intentos        INTEGER       NOT NULL DEFAULT 0,
    creado_en       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    terminado_en    TIMESTAMPTZ,
    vence_en        TIMESTAMPTZ
);
CREATE INDEX ix_exportacion_empresa ON plataforma.exportacion_datos (empresa_id, creado_en DESC);
CREATE UNIQUE INDEX ux_exportacion_en_curso ON plataforma.exportacion_datos (empresa_id)
    WHERE estado IN ('PENDIENTE', 'EN_CURSO');

CREATE TABLE plataforma.exportacion_descarga (
    id              UUID PRIMARY KEY,
    exportacion_id  UUID          NOT NULL REFERENCES plataforma.exportacion_datos (id),
    usuario_id      UUID          NOT NULL,
    fecha           TIMESTAMPTZ   NOT NULL DEFAULT now()
);

-- ---------- Baja ----------

CREATE TABLE plataforma.baja_empresa (
    id                 UUID PRIMARY KEY,
    empresa_id         UUID          NOT NULL REFERENCES plataforma.empresa (id),
    origen             VARCHAR(20)   NOT NULL CHECK (origen IN ('EMPRESA', 'OPERADOR', 'AUTOMATICA')),
    motivo             VARCHAR(300)  NOT NULL,
    autor_id           UUID,
    estado_anterior    VARCHAR(30)   NOT NULL,
    fecha              TIMESTAMPTZ   NOT NULL DEFAULT now(),
    eliminar_desde     DATE          NOT NULL,
    estado             VARCHAR(20)   NOT NULL CHECK (estado IN ('VIGENTE', 'REVERTIDA', 'ELIMINADA')),
    pasos              JSONB         NOT NULL DEFAULT '[]'::jsonb,
    error              TEXT,
    revertida_en       TIMESTAMPTZ,
    eliminada_en       TIMESTAMPTZ
);
CREATE UNIQUE INDEX ux_baja_vigente ON plataforma.baja_empresa (empresa_id) WHERE estado = 'VIGENTE';

-- ---------- Parámetros ----------

INSERT INTO plataforma.parametro_global (codigo, tipo_dato, valor, protegido, descripcion) VALUES
    ('RESPALDOS_RETENCION_DIAS', 'ENTERO', '14', FALSE,
     'Días que se conservan los respaldos automáticos de cada empresa (3 a 365)'),
    ('RESTAURACION_RETENCION_DIAS', 'ENTERO', '7', FALSE,
     'Días que se conserva la base anterior de una empresa después de una restauración (1 a 30)'),
    ('DIAS_RETIRO_DATOS', 'ENTERO', '30', FALSE,
     'Días que una empresa dada de baja puede consultar y exportar sus datos antes de eliminarse (7 a 90)'),
    ('DIAS_VENCIDA_PARA_BAJA', 'ENTERO', '180', FALSE,
     'Días que una empresa puede seguir VENCIDA antes de darse de baja sola (0 a 730; 0 la desactiva)');

-- ---------- Permisos ----------

INSERT INTO plataforma.modulo_permiso (modulo, permiso) VALUES
    ('CONFIGURACION', 'CONFIGURACION:EXPORTAR_DATOS');
