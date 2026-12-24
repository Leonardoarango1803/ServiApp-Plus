-- Promociones y cupones por canal, precio de oferta, horario, cupo de unidades y máximo por pedido.
-- Sin filas en promocion_canal o cupon_canal, la promoción o el cupón rige en todos los canales.
ALTER TABLE promocion DROP CONSTRAINT promocion_tipo_check;
ALTER TABLE promocion ADD CONSTRAINT promocion_tipo_check
    CHECK (tipo IN ('DESCUENTO', 'NXM', 'PRECIO_CANTIDAD', 'PRECIO_OFERTA'));
ALTER TABLE promocion ADD COLUMN precio_oferta NUMERIC(14,2) CHECK (precio_oferta > 0);
ALTER TABLE promocion ADD COLUMN hora_desde TIME;
ALTER TABLE promocion ADD COLUMN hora_hasta TIME;
ALTER TABLE promocion ADD COLUMN cupo NUMERIC(14,3) CHECK (cupo > 0);
ALTER TABLE promocion ADD COLUMN max_por_pedido NUMERIC(14,3) CHECK (max_por_pedido > 0);
ALTER TABLE promocion ADD CONSTRAINT ck_promocion_horario
    CHECK ((hora_desde IS NULL) = (hora_hasta IS NULL) AND (hora_hasta IS NULL OR hora_hasta > hora_desde));
ALTER TABLE promocion ADD CONSTRAINT ck_promocion_precio_oferta
    CHECK ((tipo = 'PRECIO_OFERTA') = (precio_oferta IS NOT NULL));

CREATE TABLE promocion_canal (
    promocion_id  UUID        NOT NULL REFERENCES promocion (id) ON DELETE CASCADE,
    canal         VARCHAR(10) NOT NULL CHECK (canal IN ('MOSTRADOR', 'WHATSAPP', 'WEB')),
    PRIMARY KEY (promocion_id, canal)
);

CREATE TABLE cupon_canal (
    cupon_id  UUID        NOT NULL REFERENCES cupon (id) ON DELETE CASCADE,
    canal     VARCHAR(10) NOT NULL CHECK (canal IN ('MOSTRADOR', 'WHATSAPP', 'WEB')),
    PRIMARY KEY (cupon_id, canal)
);

-- Unidades del cupo consumidas por una venta (referencia = id de la venta) o por un pedido web (referencia del
-- pedido). Se liberan cuando la venta se anula o el pedido se cancela o vence; al entregar el pedido pasan a la venta.
CREATE TABLE promocion_cupo_uso (
    id            UUID PRIMARY KEY,
    promocion_id  UUID          NOT NULL REFERENCES promocion (id),
    referencia    VARCHAR(60)   NOT NULL,
    tipo          VARCHAR(10)   NOT NULL CHECK (tipo IN ('VENTA', 'PEDIDO')),
    unidades      NUMERIC(14,3) NOT NULL CHECK (unidades > 0),
    liberado      BOOLEAN       NOT NULL DEFAULT FALSE,
    creado_en     TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX ix_cupo_uso_promocion ON promocion_cupo_uso (promocion_id) WHERE NOT liberado;
CREATE INDEX ix_cupo_uso_referencia ON promocion_cupo_uso (referencia);
