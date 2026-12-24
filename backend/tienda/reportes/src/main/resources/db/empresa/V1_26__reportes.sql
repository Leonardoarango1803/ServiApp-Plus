-- Reportes personalizados guardados por la empresa

CREATE TABLE reporte (
    id              UUID PRIMARY KEY,
    nombre          VARCHAR(120)  NOT NULL,
    descripcion     VARCHAR(500),
    fuente          VARCHAR(40)   NOT NULL,
    definicion      JSONB         NOT NULL,
    creado_por      UUID,
    creado_en       TIMESTAMPTZ,
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ
);

CREATE UNIQUE INDEX ux_reporte_nombre ON reporte (lower(nombre));
