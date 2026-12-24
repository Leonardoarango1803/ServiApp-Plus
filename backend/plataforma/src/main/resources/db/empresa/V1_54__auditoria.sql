-- Registro de auditoría de la empresa: quién hizo qué, cuándo, desde dónde y en qué sede.
CREATE TABLE auditoria (
    id                UUID PRIMARY KEY,
    fecha             TIMESTAMPTZ  NOT NULL DEFAULT now(),
    actor             VARCHAR(10)  NOT NULL CHECK (actor IN ('USUARIO', 'SOPORTE', 'SISTEMA')),
    usuario_id        UUID,
    operador_id       UUID,
    acceso_soporte_id UUID,
    tipo              VARCHAR(10)  NOT NULL CHECK (tipo IN ('SOLICITUD', 'ACCION')),
    modulo            VARCHAR(40),
    accion            VARCHAR(80),
    recurso_tipo      VARCHAR(60),
    recurso_id        VARCHAR(80),
    sede_id           UUID,
    metodo            VARCHAR(10),
    ruta              VARCHAR(300),
    estado_http       INTEGER,
    ip                VARCHAR(45),
    id_solicitud      VARCHAR(64),
    cambios           JSONB,
    detalle           JSONB
);
CREATE INDEX ix_auditoria_fecha ON auditoria (fecha DESC);
CREATE INDEX ix_auditoria_usuario ON auditoria (usuario_id, fecha DESC);
CREATE INDEX ix_auditoria_modulo ON auditoria (modulo, fecha DESC);
CREATE INDEX ix_auditoria_sede ON auditoria (sede_id, fecha DESC);
CREATE INDEX ix_auditoria_recurso ON auditoria (recurso_tipo, recurso_id);

-- Solo lectura: no se modifica. Solo la depuración por antigüedad borra filas (con SET LOCAL
-- app.depurando_auditoria = 'on' en su transacción) y solo la restauración de un respaldo vacía la tabla (con
-- app.restaurando_empresa = 'on' en su sesión, antes de cargar las filas del respaldo).
CREATE FUNCTION auditoria_inmutable() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' AND current_setting('app.depurando_auditoria', true) = 'on' THEN
        RETURN OLD;
    END IF;
    IF TG_OP = 'TRUNCATE' AND current_setting('app.restaurando_empresa', true) = 'on' THEN
        RETURN NULL;
    END IF;
    RAISE EXCEPTION 'La auditoría es de solo lectura (%)', TG_OP;
END;
$$;

CREATE TRIGGER tr_auditoria_inmutable
    BEFORE UPDATE OR DELETE ON auditoria
    FOR EACH ROW EXECUTE FUNCTION auditoria_inmutable();

CREATE TRIGGER tr_auditoria_sin_truncate
    BEFORE TRUNCATE ON auditoria
    FOR EACH STATEMENT EXECUTE FUNCTION auditoria_inmutable();
