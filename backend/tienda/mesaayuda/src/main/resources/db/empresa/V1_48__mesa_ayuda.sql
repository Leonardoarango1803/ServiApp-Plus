-- Mesa de ayuda: canales de atención, contactos, conversaciones con mensajes y adjuntos, etiquetas, respuestas
-- rápidas, plantillas de WhatsApp, horario, configuración, tickets con plazos y sus historiales.

CREATE TABLE canal_atencion (
    id                  UUID PRIMARY KEY,
    tipo                VARCHAR(20)  NOT NULL CHECK (tipo IN ('WHATSAPP', 'CHAT_WEB')),
    nombre              VARCHAR(80)  NOT NULL,
    -- JSON de las credenciales cifrado con AES-GCM; nulo en el chat web.
    credenciales        TEXT,
    mascara             JSONB        NOT NULL DEFAULT '{}',
    token               VARCHAR(64)  UNIQUE,
    token_verificacion  TEXT,
    activo              BOOLEAN      NOT NULL DEFAULT FALSE,
    verificado_en       TIMESTAMPTZ,
    verificacion_error  VARCHAR(300),
    eliminado           BOOLEAN      NOT NULL DEFAULT FALSE,
    creado_por          UUID,
    creado_en           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    modificado_en       TIMESTAMPTZ,
    version             BIGINT       NOT NULL DEFAULT 0
);

-- A lo sumo un canal activo de cada tipo.
CREATE UNIQUE INDEX ux_canal_atencion_activo ON canal_atencion (tipo) WHERE activo;

CREATE TABLE contacto_atencion (
    id              UUID PRIMARY KEY,
    nombre          VARCHAR(120) NOT NULL,
    -- E.164 (+51987111222); nulo en un visitante del chat sin teléfono o en un contacto anonimizado.
    telefono        VARCHAR(20),
    cliente_id      UUID,
    anonimizado     BOOLEAN      NOT NULL DEFAULT FALSE,
    creado_en       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    actualizado_en  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    version         BIGINT       NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX ux_contacto_telefono ON contacto_atencion (telefono) WHERE telefono IS NOT NULL;

CREATE TABLE conversacion (
    id                        UUID PRIMARY KEY,
    contacto_id               UUID         NOT NULL REFERENCES contacto_atencion (id),
    canal_id                  UUID         NOT NULL REFERENCES canal_atencion (id),
    estado                    VARCHAR(10)  NOT NULL CHECK (estado IN ('ABIERTA', 'PENDIENTE', 'RESUELTA')),
    asignado_a                UUID,
    ventana_hasta             TIMESTAMPTZ,
    primer_mensaje_en         TIMESTAMPTZ  NOT NULL,
    ultimo_entrante_en        TIMESTAMPTZ,
    primera_respuesta_en      TIMESTAMPTZ,
    primera_respuesta_por     UUID,
    pendiente_desde           TIMESTAMPTZ,
    resuelta_en               TIMESTAMPTZ,
    resuelta_por              UUID,
    cierre_automatico         BOOLEAN      NOT NULL DEFAULT FALSE,
    fuera_de_horario          BOOLEAN      NOT NULL DEFAULT FALSE,
    fuera_horario_enviado_en  TIMESTAMPTZ,
    pedido_ref                VARCHAR(20),
    -- Chat web: hash del token del visitante, clave de idempotencia del inicio y huella de la IP.
    token_chat_hash           VARCHAR(64)  UNIQUE,
    idempotencia              VARCHAR(100) UNIQUE,
    ip_hash                   VARCHAR(64),
    ultima_actividad          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    creado_en                 TIMESTAMPTZ  NOT NULL DEFAULT now(),
    actualizado_en            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    version                   BIGINT       NOT NULL DEFAULT 0
);

-- Una sola conversación viva por contacto y canal.
CREATE UNIQUE INDEX ux_conversacion_viva ON conversacion (contacto_id, canal_id) WHERE estado <> 'RESUELTA';
CREATE INDEX ix_conversacion_actualizado ON conversacion (actualizado_en);
CREATE INDEX ix_conversacion_estado ON conversacion (estado, asignado_a);
CREATE INDEX ix_conversacion_primer_mensaje ON conversacion (primer_mensaje_en);

CREATE TABLE mensaje_atencion (
    id               UUID PRIMARY KEY,
    secuencia        BIGSERIAL    NOT NULL UNIQUE,
    conversacion_id  UUID         NOT NULL REFERENCES conversacion (id),
    canal_id         UUID         NOT NULL REFERENCES canal_atencion (id),
    direccion        VARCHAR(10)  NOT NULL CHECK (direccion IN ('ENTRANTE', 'SALIENTE', 'NOTA')),
    tipo             VARCHAR(12)  NOT NULL,
    texto            TEXT,
    plantilla        VARCHAR(120),
    parametros       JSONB,
    id_externo       VARCHAR(160),
    -- Salientes: PENDIENTE, ENVIADO, ENTREGADO, LEIDO o FALLIDO.
    estado           VARCHAR(10),
    error            VARCHAR(300),
    usuario_id       UUID,
    automatico       BOOLEAN      NOT NULL DEFAULT FALSE,
    intentos         INTEGER      NOT NULL DEFAULT 0,
    creado_en        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    actualizado_en   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Un mensaje de WhatsApp repetido no se registra dos veces.
CREATE UNIQUE INDEX ux_mensaje_externo ON mensaje_atencion (canal_id, id_externo) WHERE id_externo IS NOT NULL;
CREATE INDEX ix_mensaje_conversacion ON mensaje_atencion (conversacion_id, secuencia);
CREATE INDEX ix_mensaje_creado ON mensaje_atencion (creado_en);

CREATE TABLE adjunto_atencion (
    id          UUID PRIMARY KEY,
    mensaje_id  UUID          NOT NULL REFERENCES mensaje_atencion (id),
    media_id    VARCHAR(160),
    ruta        VARCHAR(300),
    tipo        VARCHAR(100),
    nombre      VARCHAR(200),
    tamano      BIGINT,
    sha256      VARCHAR(64),
    -- PENDIENTE (por descargar), DESCARGADO, FALLIDO o BORRADO (anonimización).
    estado      VARCHAR(12)   NOT NULL,
    intentos    INTEGER       NOT NULL DEFAULT 0,
    error       VARCHAR(300),
    creado_en   TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE INDEX ix_adjunto_mensaje ON adjunto_atencion (mensaje_id);

CREATE TABLE etiqueta_atencion (
    id         UUID PRIMARY KEY,
    nombre     VARCHAR(40)  NOT NULL UNIQUE,
    color      VARCHAR(7),
    activa     BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_en  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE conversacion_etiqueta (
    conversacion_id  UUID NOT NULL REFERENCES conversacion (id),
    etiqueta_id      UUID NOT NULL REFERENCES etiqueta_atencion (id),
    PRIMARY KEY (conversacion_id, etiqueta_id)
);

CREATE TABLE respuesta_rapida (
    id         UUID PRIMARY KEY,
    atajo      VARCHAR(30)   NOT NULL UNIQUE,
    texto      VARCHAR(4096) NOT NULL,
    activa     BOOLEAN       NOT NULL DEFAULT TRUE,
    creado_en  TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE TABLE plantilla_whatsapp (
    id          UUID PRIMARY KEY,
    nombre      VARCHAR(120) NOT NULL,
    idioma      VARCHAR(10)  NOT NULL,
    parametros  INTEGER      NOT NULL CHECK (parametros BETWEEN 0 AND 20),
    descripcion VARCHAR(300),
    activa      BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_en   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (nombre, idioma)
);

-- Día ISO (1 = lunes ... 7 = domingo) y tramo 1 o 2, en hora de Lima.
CREATE TABLE horario_atencion (
    dia    SMALLINT NOT NULL CHECK (dia BETWEEN 1 AND 7),
    tramo  SMALLINT NOT NULL CHECK (tramo IN (1, 2)),
    desde  TIME     NOT NULL,
    hasta  TIME     NOT NULL CHECK (hasta > desde),
    PRIMARY KEY (dia, tramo)
);

CREATE TABLE config_atencion (
    id                 SMALLINT PRIMARY KEY CHECK (id = 1),
    mensaje_bienvenida VARCHAR(1000),
    mensaje_fuera      VARCHAR(1000),
    dias_cierre        INTEGER      NOT NULL DEFAULT 3 CHECK (dias_cierre BETWEEN 1 AND 30),
    chat_habilitado    BOOLEAN      NOT NULL DEFAULT FALSE,
    chat_saludo        VARCHAR(300),
    -- Horas de primera respuesta y de resolución por prioridad.
    sla                JSONB        NOT NULL,
    actualizado_en     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

INSERT INTO config_atencion (id, sla) VALUES (1,
    '{"URGENTE": {"primeraRespuesta": 1, "resolucion": 8}, "ALTA": {"primeraRespuesta": 4, "resolucion": 24},
      "MEDIA": {"primeraRespuesta": 8, "resolucion": 72}, "BAJA": {"primeraRespuesta": 24, "resolucion": 168}}');

-- El canal del chat web existe siempre; se habilita en la configuración.
INSERT INTO canal_atencion (id, tipo, nombre, activo) VALUES (gen_random_uuid(), 'CHAT_WEB', 'Chat web', TRUE);

CREATE TABLE conversacion_evento (
    id               UUID PRIMARY KEY,
    conversacion_id  UUID         NOT NULL REFERENCES conversacion (id),
    tipo             VARCHAR(30)  NOT NULL,
    detalle          VARCHAR(300),
    usuario_id       UUID,
    creado_en        TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX ix_conversacion_evento ON conversacion_evento (conversacion_id, creado_en);

CREATE TABLE secuencia_ticket (
    id      SMALLINT PRIMARY KEY CHECK (id = 1),
    ultimo  BIGINT   NOT NULL
);

INSERT INTO secuencia_ticket (id, ultimo) VALUES (1, 0);

CREATE TABLE ticket_atencion (
    id                        UUID PRIMARY KEY,
    numero                    BIGINT       NOT NULL UNIQUE,
    asunto                    VARCHAR(150) NOT NULL,
    descripcion               VARCHAR(4000),
    contacto_id               UUID         NOT NULL REFERENCES contacto_atencion (id),
    conversacion_id           UUID         REFERENCES conversacion (id),
    categoria                 VARCHAR(60)  NOT NULL,
    prioridad                 VARCHAR(8)   NOT NULL CHECK (prioridad IN ('BAJA', 'MEDIA', 'ALTA', 'URGENTE')),
    estado                    VARCHAR(10)  NOT NULL
                              CHECK (estado IN ('NUEVO', 'EN_PROCESO', 'EN_ESPERA', 'RESUELTO', 'CERRADO')),
    responsable_id            UUID,
    pedido_ref                VARCHAR(20),
    venta_id                  UUID,
    solucion                  VARCHAR(4000),
    creado_por                UUID,
    creado_en                 TIMESTAMPTZ  NOT NULL,
    vence_primera_respuesta   TIMESTAMPTZ  NOT NULL,
    vence_resolucion          TIMESTAMPTZ  NOT NULL,
    pausa_acumulada_seg       BIGINT       NOT NULL DEFAULT 0,
    pausado_desde             TIMESTAMPTZ,
    primera_respuesta_en      TIMESTAMPTZ,
    cumple_primera_respuesta  BOOLEAN,
    cumple_resolucion         BOOLEAN,
    resuelto_en               TIMESTAMPTZ,
    cerrado_en                TIMESTAMPTZ,
    actualizado_en            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    version                   BIGINT       NOT NULL DEFAULT 0
);

CREATE INDEX ix_ticket_estado ON ticket_atencion (estado, responsable_id);
CREATE INDEX ix_ticket_conversacion ON ticket_atencion (conversacion_id);
CREATE INDEX ix_ticket_creado ON ticket_atencion (creado_en);

CREATE TABLE ticket_evento (
    id          UUID PRIMARY KEY,
    ticket_id   UUID          NOT NULL REFERENCES ticket_atencion (id),
    tipo        VARCHAR(30)   NOT NULL,
    anterior    VARCHAR(60),
    nuevo       VARCHAR(60),
    detalle     VARCHAR(4000),
    usuario_id  UUID,
    creado_en   TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE INDEX ix_ticket_evento ON ticket_evento (ticket_id, creado_en);

-- Empresas existentes: categorías de tickets (las nuevas las copian del catálogo global).
INSERT INTO lista_valor_item (id, lista, codigo, nombre, orden, activo, atributos, origen, creado_en)
SELECT gen_random_uuid(), v.lista, v.codigo, v.nombre, v.orden, TRUE, NULL, 'GLOBAL', now()
  FROM (VALUES
        ('CATEGORIA_TICKET', 'RECLAMO', 'Reclamo', 1),
        ('CATEGORIA_TICKET', 'CAMBIO', 'Cambio', 2),
        ('CATEGORIA_TICKET', 'GARANTIA', 'Garantía', 3),
        ('CATEGORIA_TICKET', 'CONSULTA', 'Consulta', 4)
       ) AS v (lista, codigo, nombre, orden)
 WHERE EXISTS (SELECT 1 FROM lista_valor_item WHERE lista = 'MEDIO_PAGO')
ON CONFLICT (lista, codigo) DO NOTHING;
