-- Backoffice de la plataforma: suscripciones y pagos, historial, notas, implementación y acceso de soporte.

-- ---------- Planes ----------

ALTER TABLE plataforma.plan ADD COLUMN precio_anual NUMERIC(12, 2) CHECK (precio_anual IS NULL OR precio_anual >= 0);

UPDATE plataforma.plan SET precio_anual = 499.00 WHERE codigo = 'BASICO';
UPDATE plataforma.plan SET precio_anual = 999.00 WHERE codigo = 'PRO';

INSERT INTO plataforma.plan_limite (plan_id, recurso, maximo)
SELECT p.id, 'SEDES', CASE p.codigo WHEN 'PRUEBA' THEN 3 WHEN 'BASICO' THEN 2 ELSE 5 END
  FROM plataforma.plan p
 WHERE p.codigo IN ('PRUEBA', 'BASICO', 'PRO')
   AND NOT EXISTS (SELECT 1 FROM plataforma.plan_limite l WHERE l.plan_id = p.id AND l.recurso = 'SEDES');

-- ---------- Parámetros ----------

INSERT INTO plataforma.parametro_global (codigo, tipo_dato, valor, protegido, descripcion) VALUES
    ('DIAS_GRACIA', 'ENTERO', '7', FALSE,
     'Días que una empresa con plan pagado sigue operando después del fin de su período (0 a 30)'),
    ('SOPORTE_ESCRITURA', 'BOOLEANO', 'false', FALSE,
     'Si la empresa permite que el soporte de la plataforma entre con permiso de escritura');

-- ---------- Suscripciones ----------

CREATE TABLE plataforma.periodo_suscripcion (
    id              UUID PRIMARY KEY,
    empresa_id      UUID          NOT NULL REFERENCES plataforma.empresa (id),
    plan_id         UUID          NOT NULL REFERENCES plataforma.plan (id),
    ciclo           VARCHAR(10)   NOT NULL CHECK (ciclo IN ('MENSUAL', 'ANUAL')),
    precio          NUMERIC(12, 2) NOT NULL CHECK (precio >= 0),
    condiciones     JSONB         NOT NULL,
    desde           DATE          NOT NULL,
    hasta           DATE          NOT NULL,
    origen          VARCHAR(20)   NOT NULL
        CHECK (origen IN ('PRUEBA', 'EXTENSION', 'PAGO', 'ASIGNACION', 'MIGRACION')),
    dias            INTEGER,
    pago_id         UUID,
    anulado         BOOLEAN       NOT NULL DEFAULT FALSE,
    creado_en       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CHECK (hasta >= desde)
);
CREATE INDEX ix_periodo_suscripcion_empresa ON plataforma.periodo_suscripcion (empresa_id, desde);

CREATE TABLE plataforma.suscripcion (
    empresa_id      UUID PRIMARY KEY REFERENCES plataforma.empresa (id),
    periodo_id      UUID          NOT NULL REFERENCES plataforma.periodo_suscripcion (id),
    plan_id         UUID          NOT NULL REFERENCES plataforma.plan (id),
    ciclo           VARCHAR(10)   NOT NULL,
    precio          NUMERIC(12, 2) NOT NULL,
    condiciones     JSONB         NOT NULL,
    inicio          DATE          NOT NULL,
    fin             DATE          NOT NULL,
    modificado_en   TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE TABLE plataforma.pago_suscripcion (
    id              UUID PRIMARY KEY,
    empresa_id      UUID          NOT NULL REFERENCES plataforma.empresa (id),
    fecha           DATE          NOT NULL,
    monto           NUMERIC(12, 2) NOT NULL CHECK (monto > 0),
    esperado        NUMERIC(12, 2) NOT NULL,
    medio           VARCHAR(20)   NOT NULL
        CHECK (medio IN ('TRANSFERENCIA', 'YAPE', 'PLIN', 'EFECTIVO', 'TARJETA', 'OTRO')),
    referencia      VARCHAR(120),
    observacion     VARCHAR(500),
    plan_id         UUID          NOT NULL REFERENCES plataforma.plan (id),
    ciclo           VARCHAR(10)   NOT NULL CHECK (ciclo IN ('MENSUAL', 'ANUAL')),
    periodos        INTEGER       NOT NULL CHECK (periodos BETWEEN 1 AND 12),
    desde           DATE          NOT NULL,
    hasta           DATE          NOT NULL,
    operador_id     UUID,
    anulado         BOOLEAN       NOT NULL DEFAULT FALSE,
    motivo_anulacion VARCHAR(300),
    anulado_por     UUID,
    anulado_en      TIMESTAMPTZ,
    creado_en       TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX ix_pago_suscripcion_empresa ON plataforma.pago_suscripcion (empresa_id, creado_en);
CREATE INDEX ix_pago_suscripcion_fecha ON plataforma.pago_suscripcion (fecha);

-- ---------- Historial y notas ----------

CREATE TABLE plataforma.empresa_evento (
    id              UUID PRIMARY KEY,
    empresa_id      UUID          NOT NULL REFERENCES plataforma.empresa (id),
    tipo            VARCHAR(30)   NOT NULL,
    detalle         JSONB         NOT NULL DEFAULT '{}'::jsonb,
    operador_id     UUID,
    fecha           TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX ix_empresa_evento ON plataforma.empresa_evento (empresa_id, fecha DESC);

CREATE TABLE plataforma.empresa_nota (
    id              UUID PRIMARY KEY,
    empresa_id      UUID          NOT NULL REFERENCES plataforma.empresa (id),
    texto           VARCHAR(2000) NOT NULL,
    autor_id        UUID          NOT NULL,
    creado_en       TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX ix_empresa_nota ON plataforma.empresa_nota (empresa_id, creado_en DESC);

-- ---------- Implementación ----------

CREATE TABLE plataforma.implementacion (
    empresa_id      UUID PRIMARY KEY REFERENCES plataforma.empresa (id),
    responsable_id  UUID,
    estado          VARCHAR(10)   NOT NULL DEFAULT 'EN_CURSO' CHECK (estado IN ('EN_CURSO', 'COMPLETA')),
    resueltos       INTEGER       NOT NULL DEFAULT 0,
    aplicables      INTEGER       NOT NULL DEFAULT 0,
    completada_en   TIMESTAMPTZ
);

CREATE TABLE plataforma.implementacion_paso (
    empresa_id      UUID          NOT NULL REFERENCES plataforma.empresa (id),
    paso            VARCHAR(20)   NOT NULL,
    estado          VARCHAR(10)   NOT NULL CHECK (estado IN ('COMPLETO', 'OMITIDO')),
    nota            VARCHAR(500),
    operador_id     UUID,
    fecha           TIMESTAMPTZ   NOT NULL DEFAULT now(),
    PRIMARY KEY (empresa_id, paso)
);

-- ---------- Acceso de soporte ----------

CREATE TABLE plataforma.acceso_soporte (
    id              UUID PRIMARY KEY,
    empresa_id      UUID          NOT NULL REFERENCES plataforma.empresa (id),
    operador_id     UUID          NOT NULL,
    motivo          VARCHAR(300)  NOT NULL,
    modo            VARCHAR(10)   NOT NULL CHECK (modo IN ('LECTURA', 'COMPLETO')),
    inicio          TIMESTAMPTZ   NOT NULL,
    fin             TIMESTAMPTZ   NOT NULL,
    cerrado_en      TIMESTAMPTZ,
    cerrado_por_operador BOOLEAN  NOT NULL DEFAULT FALSE,
    revocado_por_usuario UUID
);
CREATE INDEX ix_acceso_soporte_empresa ON plataforma.acceso_soporte (empresa_id, inicio DESC);

CREATE TABLE plataforma.acceso_soporte_registro (
    id              UUID PRIMARY KEY,
    acceso_id       UUID          NOT NULL REFERENCES plataforma.acceso_soporte (id),
    metodo          VARCHAR(10)   NOT NULL,
    ruta            VARCHAR(300)  NOT NULL,
    estado_http     INTEGER       NOT NULL,
    fecha           TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX ix_acceso_soporte_registro ON plataforma.acceso_soporte_registro (acceso_id, fecha);

-- ---------- Empresas existentes ----------

-- Condiciones actuales de cada plan: sus módulos y sus límites.
CREATE TEMPORARY TABLE condiciones_plan AS
SELECT p.id AS plan_id,
       jsonb_build_object(
           'modulos', COALESCE((SELECT jsonb_agg(m.modulo ORDER BY m.modulo)
                                  FROM plataforma.plan_modulo m WHERE m.plan_id = p.id), '[]'::jsonb),
           'limites', COALESCE((SELECT jsonb_object_agg(l.recurso, l.maximo)
                                  FROM plataforma.plan_limite l WHERE l.plan_id = p.id), '{}'::jsonb)) AS condiciones
  FROM plataforma.plan p;

-- Primer período: la prueba en curso o, para un plan pagado sin vencimiento, 30 días desde hoy.
INSERT INTO plataforma.periodo_suscripcion (id, empresa_id, plan_id, ciclo, precio, condiciones, desde, hasta, origen)
SELECT gen_random_uuid(), e.id, e.plan_id, 'MENSUAL',
       CASE WHEN p.es_prueba THEN 0 ELSE p.precio END,
       c.condiciones,
       x.desde,
       GREATEST(x.desde, x.hasta),
       CASE WHEN p.es_prueba THEN 'PRUEBA' ELSE 'MIGRACION' END
  FROM plataforma.empresa e
  JOIN plataforma.plan p ON p.id = e.plan_id
  JOIN condiciones_plan c ON c.plan_id = p.id
  CROSS JOIN LATERAL (
      SELECT CASE WHEN p.es_prueba
                  THEN COALESCE((e.activada_en AT TIME ZONE 'America/Lima')::date,
                                (e.creado_en AT TIME ZONE 'America/Lima')::date)
                  ELSE COALESCE(LEAST(e.vence_en, (now() AT TIME ZONE 'America/Lima')::date),
                                (now() AT TIME ZONE 'America/Lima')::date)
             END AS desde,
             CASE WHEN e.vence_en IS NOT NULL THEN e.vence_en
                  WHEN p.es_prueba THEN COALESCE((e.activada_en AT TIME ZONE 'America/Lima')::date,
                                                 (e.creado_en AT TIME ZONE 'America/Lima')::date)
                                        + COALESCE(p.duracion_dias, 30)
                  ELSE (now() AT TIME ZONE 'America/Lima')::date + 30
             END AS hasta
  ) x
 WHERE e.estado IN ('ACTIVA', 'VENCIDA', 'SUSPENDIDA');

INSERT INTO plataforma.suscripcion (empresa_id, periodo_id, plan_id, ciclo, precio, condiciones, inicio, fin)
SELECT s.empresa_id, s.id, s.plan_id, s.ciclo, s.precio, s.condiciones, s.desde, s.hasta
  FROM plataforma.periodo_suscripcion s;

UPDATE plataforma.empresa e
   SET vence_en = s.fin
  FROM plataforma.suscripcion s
 WHERE s.empresa_id = e.id AND e.vence_en IS DISTINCT FROM s.fin;

INSERT INTO plataforma.implementacion (empresa_id)
SELECT e.id FROM plataforma.empresa e WHERE e.estado IN ('ACTIVA', 'VENCIDA', 'SUSPENDIDA');

DROP TABLE condiciones_plan;
