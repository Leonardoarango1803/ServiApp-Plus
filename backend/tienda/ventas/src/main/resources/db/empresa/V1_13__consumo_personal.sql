-- Consumo del personal: venta a un empleado con precio preferencial y descuento por planilla

ALTER TABLE venta
    ADD COLUMN empleado_id UUID,
    ADD COLUMN descuento_personal BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN cargo_id UUID;

-- Consumos declarados en modo reporte diario (sin venta detallada)
CREATE TABLE consumo_personal (
    id              UUID PRIMARY KEY,
    sede_id         UUID          NOT NULL,
    fecha           DATE          NOT NULL,
    empleado_id     UUID          NOT NULL,
    monto           NUMERIC(14,2) NOT NULL CHECK (monto > 0),
    descripcion     VARCHAR(300)  NOT NULL,
    cargo_id        UUID,
    estado          VARCHAR(20)   NOT NULL CHECK (estado IN ('VIGENTE', 'ANULADO')),
    motivo_anulacion VARCHAR(300),
    creado_por      UUID,
    creado_en       TIMESTAMPTZ,
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ
);
CREATE INDEX ix_consumo_personal ON consumo_personal (sede_id, fecha);

-- Empresas existentes: medio de pago "Descuento por planilla" (las nuevas lo copian del catálogo global)
INSERT INTO lista_valor_item (id, lista, codigo, nombre, orden, activo, atributos, origen, creado_en)
SELECT gen_random_uuid(), 'MEDIO_PAGO', 'PLANILLA', 'Descuento por planilla', 5, TRUE,
       '{"planilla": true}'::jsonb, 'GLOBAL', now()
 WHERE EXISTS (SELECT 1 FROM lista_valor_item WHERE lista = 'MEDIO_PAGO')
ON CONFLICT (lista, codigo) DO NOTHING;
