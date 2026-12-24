-- Campañas de fechas especiales: vigencia, canales, banner, productos o modelos destacados, y las promociones y
-- cupones vinculados (a lo sumo una campaña por promoción o cupón). El estado PROGRAMADA, ACTIVA o FINALIZADA se
-- deriva de las fechas; estado_manual guarda BORRADOR o CANCELADA.
CREATE TABLE campana (
    id                  UUID PRIMARY KEY,
    codigo              VARCHAR(40)   NOT NULL,
    codigo_normalizado  VARCHAR(40)   NOT NULL UNIQUE,
    nombre              VARCHAR(120)  NOT NULL,
    descripcion         VARCHAR(1000),
    desde               DATE          NOT NULL,
    hasta               DATE          NOT NULL,
    estado_manual       VARCHAR(20)   CHECK (estado_manual IN ('BORRADOR', 'CANCELADA')),
    banner_ruta         VARCHAR(200),
    banner_tipo         VARCHAR(40),
    banner_sha256       VARCHAR(64),
    cancelada_en        TIMESTAMPTZ,
    cancelada_por       UUID,
    creado_por          UUID,
    creado_en           TIMESTAMPTZ,
    modificado_por      UUID,
    modificado_en       TIMESTAMPTZ,
    CHECK (hasta >= desde)
);
CREATE INDEX ix_campana_vigencia ON campana (desde, hasta);

CREATE TABLE campana_canal (
    campana_id  UUID        NOT NULL REFERENCES campana (id) ON DELETE CASCADE,
    canal       VARCHAR(10) NOT NULL CHECK (canal IN ('MOSTRADOR', 'WHATSAPP', 'WEB')),
    PRIMARY KEY (campana_id, canal)
);

CREATE TABLE campana_destacado (
    campana_id   UUID    NOT NULL REFERENCES campana (id) ON DELETE CASCADE,
    orden        INTEGER NOT NULL,
    producto_id  UUID,
    modelo_id    UUID,
    PRIMARY KEY (campana_id, orden),
    CHECK ((producto_id IS NULL) <> (modelo_id IS NULL))
);

ALTER TABLE promocion ADD COLUMN campana_id UUID REFERENCES campana (id);
ALTER TABLE cupon ADD COLUMN campana_id UUID REFERENCES campana (id);
CREATE INDEX ix_promocion_campana ON promocion (campana_id) WHERE campana_id IS NOT NULL;
CREATE INDEX ix_cupon_campana ON cupon (campana_id) WHERE campana_id IS NOT NULL;

-- Fechas especiales: las de la plataforma (sugeridas, se pueden ocultar) y las propias de la empresa. Una fecha fija
-- tiene mes y día; una móvil, una regla:
--   SEMANA:<n>:<día ISO 1-7>:<mes>[:<desplazamiento en días>]  n-ésimo día de la semana del mes (n = 5: el último)
--   PASCUA:<desplazamiento en días>                             relativa al domingo de Pascua
-- Con año, la fecha es única; sin año, se repite cada año.
CREATE TABLE fecha_especial (
    id              UUID PRIMARY KEY,
    codigo          VARCHAR(40) UNIQUE,
    nombre          VARCHAR(120) NOT NULL,
    mes             SMALLINT CHECK (mes BETWEEN 1 AND 12),
    dia             SMALLINT CHECK (dia BETWEEN 1 AND 31),
    regla           VARCHAR(40),
    anio            INTEGER CHECK (anio BETWEEN 2000 AND 2100),
    origen          VARCHAR(20) NOT NULL CHECK (origen IN ('PLATAFORMA', 'EMPRESA')),
    oculta          BOOLEAN     NOT NULL DEFAULT FALSE,
    creado_por      UUID,
    creado_en       TIMESTAMPTZ,
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ,
    CHECK ((regla IS NULL) = (mes IS NOT NULL AND dia IS NOT NULL)),
    CHECK (origen = 'PLATAFORMA' OR regla IS NULL)
);

INSERT INTO fecha_especial (id, codigo, nombre, mes, dia, regla, origen) VALUES
    (gen_random_uuid(), 'ANIO_NUEVO',       'Año Nuevo',                        1,  1, NULL,             'PLATAFORMA'),
    (gen_random_uuid(), 'SAN_VALENTIN',     'Día de San Valentín',              2, 14, NULL,             'PLATAFORMA'),
    (gen_random_uuid(), 'DIA_MUJER',        'Día Internacional de la Mujer',    3,  8, NULL,             'PLATAFORMA'),
    (gen_random_uuid(), 'INICIO_CLASES',    'Inicio de clases',              NULL, NULL, 'SEMANA:2:1:3',  'PLATAFORMA'),
    (gen_random_uuid(), 'SEMANA_SANTA',     'Semana Santa',                  NULL, NULL, 'PASCUA:-3',     'PLATAFORMA'),
    (gen_random_uuid(), 'DIA_NINO',         'Día del Niño Peruano',          NULL, NULL, 'SEMANA:2:7:4',  'PLATAFORMA'),
    (gen_random_uuid(), 'DIA_TRABAJO',      'Día del Trabajo',                  5,  1, NULL,             'PLATAFORMA'),
    (gen_random_uuid(), 'DIA_MADRE',        'Día de la Madre',               NULL, NULL, 'SEMANA:2:7:5',  'PLATAFORMA'),
    (gen_random_uuid(), 'DIA_PADRE',        'Día del Padre',                 NULL, NULL, 'SEMANA:3:7:6',  'PLATAFORMA'),
    (gen_random_uuid(), 'FIESTAS_PATRIAS',  'Fiestas Patrias',                  7, 28, NULL,             'PLATAFORMA'),
    (gen_random_uuid(), 'SANTA_ROSA',       'Santa Rosa de Lima',               8, 30, NULL,             'PLATAFORMA'),
    (gen_random_uuid(), 'CANCION_CRIOLLA',  'Día de la Canción Criolla',       10, 31, NULL,             'PLATAFORMA'),
    (gen_random_uuid(), 'BLACK_FRIDAY',     'Black Friday',                  NULL, NULL, 'SEMANA:4:4:11:1', 'PLATAFORMA'),
    (gen_random_uuid(), 'NAVIDAD',          'Navidad',                         12, 25, NULL,             'PLATAFORMA');
