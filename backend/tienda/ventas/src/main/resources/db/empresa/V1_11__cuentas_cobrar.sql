-- Cuentas por cobrar: documentos por venta a cuenta, cobros y su aplicación; límite de crédito del cliente

ALTER TABLE cliente ADD COLUMN limite_credito NUMERIC(14,2) CHECK (limite_credito >= 0);

CREATE TABLE cuenta_cobrar (
    id              UUID PRIMARY KEY,
    cliente_id      UUID          NOT NULL REFERENCES cliente (id),
    venta_id        UUID          UNIQUE REFERENCES venta (id),
    sede_id         UUID          NOT NULL,
    emision         DATE          NOT NULL,
    vencimiento     DATE          NOT NULL,
    monto           NUMERIC(14,2) NOT NULL CHECK (monto > 0),
    saldo           NUMERIC(14,2) NOT NULL CHECK (saldo >= 0),
    estado          VARCHAR(20)   NOT NULL,
    creado_por      UUID,
    creado_en       TIMESTAMPTZ,
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ
);
CREATE INDEX ix_cuenta_cobrar_cliente ON cuenta_cobrar (cliente_id, emision);
CREATE INDEX ix_cuenta_cobrar_pendiente ON cuenta_cobrar (estado, vencimiento);

CREATE TABLE cobro (
    id                UUID PRIMARY KEY,
    cliente_id        UUID          NOT NULL REFERENCES cliente (id),
    sede_id           UUID          NOT NULL,
    fecha             DATE          NOT NULL,
    medio_pago        VARCHAR(60)   NOT NULL,
    monto             NUMERIC(14,2) NOT NULL CHECK (monto > 0),
    nota              VARCHAR(300),
    estado            VARCHAR(20)   NOT NULL,
    motivo_anulacion  VARCHAR(300),
    anulado_por       UUID,
    anulado_en        TIMESTAMPTZ,
    idempotencia      VARCHAR(100)  UNIQUE,
    creado_por        UUID,
    creado_en         TIMESTAMPTZ,
    modificado_por    UUID,
    modificado_en     TIMESTAMPTZ
);
CREATE INDEX ix_cobro_cliente ON cobro (cliente_id, fecha);

CREATE TABLE cobro_aplicacion (
    id         UUID PRIMARY KEY,
    cobro_id   UUID          NOT NULL REFERENCES cobro (id),
    cuenta_id  UUID          NOT NULL REFERENCES cuenta_cobrar (id),
    monto      NUMERIC(14,2) NOT NULL CHECK (monto > 0)
);
CREATE INDEX ix_cobro_aplicacion_cuenta ON cobro_aplicacion (cuenta_id);
CREATE INDEX ix_cobro_aplicacion_cobro ON cobro_aplicacion (cobro_id);

-- Las ventas a cuenta existentes y no anuladas pasan a ser documentos por cobrar (plazo de 30 días)
INSERT INTO cuenta_cobrar (id, cliente_id, venta_id, sede_id, emision, vencimiento, monto, saldo, estado,
                           creado_por, creado_en)
SELECT gen_random_uuid(), v.cliente_id, v.id, v.sede_id,
       (v.fecha_hora AT TIME ZONE 'America/Lima')::date,
       (v.fecha_hora AT TIME ZONE 'America/Lima')::date + 30,
       sum(p.monto), sum(p.monto), 'PENDIENTE', v.creado_por, now()
  FROM venta v
  JOIN venta_pago p ON p.venta_id = v.id
 WHERE v.estado <> 'ANULADA'
   AND v.cliente_id IS NOT NULL
   AND p.medio_pago IN (SELECT codigo FROM lista_valor_item
                         WHERE lista = 'MEDIO_PAGO' AND (atributos ->> 'aCuenta') = 'true')
 GROUP BY v.id, v.cliente_id, v.sede_id, v.fecha_hora, v.creado_por
HAVING sum(p.monto) > 0;

-- El saldo del cliente pasa a ser la suma de los saldos de sus documentos
UPDATE cliente c
   SET saldo = coalesce((SELECT sum(d.saldo) FROM cuenta_cobrar d
                          WHERE d.cliente_id = c.id AND d.estado <> 'ANULADA'), 0);
