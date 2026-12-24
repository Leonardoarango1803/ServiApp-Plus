-- Compras: proveedores, lista de faltantes y pedidos, compras con pagos, recepción de mercadería,
-- cuentas por pagar y adjuntos

CREATE TABLE proveedor (
    id                  UUID PRIMARY KEY,
    nombre              VARCHAR(200) NOT NULL,
    tipo_documento      VARCHAR(10),
    numero_documento    VARCHAR(20),
    telefono            VARCHAR(30),
    whatsapp            VARCHAR(30),
    contacto            VARCHAR(120),
    lugar               VARCHAR(300),
    plazo_credito_dias  INTEGER      NOT NULL CHECK (plazo_credito_dias >= 0),
    notas               VARCHAR(500),
    activo              BOOLEAN      NOT NULL DEFAULT TRUE,
    creado_por          UUID,
    creado_en           TIMESTAMPTZ,
    modificado_por      UUID,
    modificado_en       TIMESTAMPTZ
);
CREATE UNIQUE INDEX ux_proveedor_nombre ON proveedor (lower(nombre)) WHERE activo;
CREATE UNIQUE INDEX ux_proveedor_documento ON proveedor (numero_documento) WHERE activo AND numero_documento IS NOT NULL;

CREATE TABLE correlativo_compras (
    sede_id  UUID        NOT NULL,
    tipo     VARCHAR(20) NOT NULL,
    ultimo   INTEGER     NOT NULL,
    PRIMARY KEY (sede_id, tipo)
);

-- La lista de faltantes abierta es un pedido en estado ABIERTA (una por sede)
CREATE TABLE pedido_compra (
    id                UUID PRIMARY KEY,
    sede_id           UUID         NOT NULL,
    numero            VARCHAR(20),
    estado            VARCHAR(20)  NOT NULL,
    destino           VARCHAR(20),
    proveedor_id      UUID REFERENCES proveedor (id),
    fecha             DATE,
    enviado_por       UUID,
    enviado_en        TIMESTAMPTZ,
    cerrado_por       UUID,
    cerrado_en        TIMESTAMPTZ,
    motivo_anulacion  VARCHAR(300),
    anulado_por       UUID,
    anulado_en        TIMESTAMPTZ,
    creado_por        UUID,
    creado_en         TIMESTAMPTZ,
    modificado_por    UUID,
    modificado_en     TIMESTAMPTZ
);
CREATE UNIQUE INDEX ux_pedido_abierto ON pedido_compra (sede_id) WHERE estado = 'ABIERTA';
CREATE UNIQUE INDEX ux_pedido_numero ON pedido_compra (sede_id, numero) WHERE numero IS NOT NULL;
CREATE INDEX ix_pedido_sede ON pedido_compra (sede_id, estado, fecha);

CREATE TABLE pedido_linea (
    id                     UUID PRIMARY KEY,
    pedido_id              UUID          NOT NULL REFERENCES pedido_compra (id),
    orden                  INTEGER       NOT NULL,
    descripcion            VARCHAR(300)  NOT NULL,
    cantidad               NUMERIC(14,3) CHECK (cantidad > 0),
    tallas                 JSONB,
    colores                JSONB,
    precio_referencia      NUMERIC(14,2) CHECK (precio_referencia >= 0),
    producto_id            UUID,
    proveedor_sugerido_id  UUID REFERENCES proveedor (id),
    nota                   VARCHAR(300),
    estado                 VARCHAR(20)   NOT NULL,
    comprada_manual        NUMERIC(14,3),
    cantidad_comprada      NUMERIC(14,3),
    costo_unitario         NUMERIC(14,4),
    motivo_no_compra       VARCHAR(60),
    marcado_por            UUID,
    marcado_en             TIMESTAMPTZ,
    decision               VARCHAR(20),
    motivo_decision        VARCHAR(300),
    decidido_por           UUID,
    decidido_en            TIMESTAMPTZ,
    origen_linea_id        UUID REFERENCES pedido_linea (id),
    raiz_linea_id          UUID,
    recepcion_id           UUID,
    anotado_por            UUID,
    anotado_en             TIMESTAMPTZ   NOT NULL
);
CREATE INDEX ix_pedido_linea_pedido ON pedido_linea (pedido_id, orden);
CREATE INDEX ix_pedido_linea_raiz ON pedido_linea (raiz_linea_id);

CREATE TABLE compra (
    id                UUID PRIMARY KEY,
    sede_id           UUID          NOT NULL,
    proveedor_id      UUID REFERENCES proveedor (id),
    fecha             DATE          NOT NULL,
    tipo_comprobante  VARCHAR(40),
    serie             VARCHAR(10),
    numero            VARCHAR(20),
    pedido_id         UUID REFERENCES pedido_compra (id),
    nota              VARCHAR(500),
    total             NUMERIC(14,2) NOT NULL,
    pagado            NUMERIC(14,2) NOT NULL,
    credito           NUMERIC(14,2) NOT NULL,
    estado            VARCHAR(20)   NOT NULL,
    recepcion_id      UUID,
    motivo_anulacion  VARCHAR(300),
    anulado_por       UUID,
    anulado_en        TIMESTAMPTZ,
    idempotencia      VARCHAR(100)  UNIQUE,
    creado_por        UUID,
    creado_en         TIMESTAMPTZ,
    modificado_por    UUID,
    modificado_en     TIMESTAMPTZ
);
CREATE UNIQUE INDEX ux_compra_comprobante ON compra (proveedor_id, tipo_comprobante, coalesce(serie, ''), numero)
    WHERE estado <> 'ANULADA' AND numero IS NOT NULL AND proveedor_id IS NOT NULL;
CREATE INDEX ix_compra_sede ON compra (sede_id, fecha);
CREATE INDEX ix_compra_proveedor ON compra (proveedor_id, fecha);

CREATE TABLE compra_linea (
    id               UUID PRIMARY KEY,
    compra_id        UUID          NOT NULL REFERENCES compra (id),
    orden            INTEGER       NOT NULL,
    descripcion      VARCHAR(300)  NOT NULL,
    producto_id      UUID,
    cantidad         NUMERIC(14,3) NOT NULL CHECK (cantidad > 0),
    costo_unitario   NUMERIC(14,4) NOT NULL CHECK (costo_unitario >= 0),
    tallas           JSONB,
    colores          JSONB,
    pedido_linea_id  UUID REFERENCES pedido_linea (id)
);
CREATE INDEX ix_compra_linea_compra ON compra_linea (compra_id, orden);
CREATE INDEX ix_compra_linea_pedido ON compra_linea (pedido_linea_id);
CREATE INDEX ix_compra_linea_producto ON compra_linea (producto_id);

CREATE TABLE compra_pago (
    id             UUID PRIMARY KEY,
    compra_id      UUID          NOT NULL REFERENCES compra (id),
    origen         VARCHAR(20)   NOT NULL,
    monto          NUMERIC(14,2) NOT NULL CHECK (monto > 0),
    medio          VARCHAR(60),
    referencia     VARCHAR(100),
    sesion_id      UUID,
    apartado_id    UUID,
    movimiento_id  UUID,
    revertido      BOOLEAN       NOT NULL DEFAULT FALSE
);
CREATE INDEX ix_compra_pago_compra ON compra_pago (compra_id);

CREATE TABLE recepcion (
    id                        UUID PRIMARY KEY,
    sede_id                   UUID          NOT NULL,
    numero                    VARCHAR(20)   NOT NULL,
    almacen_id                UUID          NOT NULL,
    origen                    VARCHAR(20)   NOT NULL,
    proveedor_id              UUID REFERENCES proveedor (id),
    agencia                   VARCHAR(60),
    lugar_entrega             VARCHAR(20),
    guia                      VARCHAR(60),
    bultos_enviados           INTEGER CHECK (bultos_enviados > 0),
    bultos_recibidos          INTEGER CHECK (bultos_recibidos >= 0),
    flete_por_pagar           NUMERIC(14,2) CHECK (flete_por_pagar >= 0),
    fecha                     DATE          NOT NULL,
    estado                    VARCHAR(20)   NOT NULL,
    llegada_terminal_en       TIMESTAMPTZ,
    llegada_tienda_en         TIMESTAMPTZ,
    recibido_por              VARCHAR(120),
    conteo_terminado_por      UUID,
    conteo_terminado_en       TIMESTAMPTZ,
    aprobado_por              UUID,
    aprobado_en               TIMESTAMPTZ,
    movimiento_inventario_id  UUID,
    nota                      VARCHAR(500),
    motivo_anulacion          VARCHAR(300),
    anulado_por               UUID,
    anulado_en                TIMESTAMPTZ,
    creado_por                UUID,
    creado_en                 TIMESTAMPTZ,
    modificado_por            UUID,
    modificado_en             TIMESTAMPTZ
);
CREATE UNIQUE INDEX ux_recepcion_numero ON recepcion (sede_id, numero);
CREATE INDEX ix_recepcion_sede ON recepcion (sede_id, estado, fecha);
ALTER TABLE compra ADD CONSTRAINT fk_compra_recepcion FOREIGN KEY (recepcion_id) REFERENCES recepcion (id);
ALTER TABLE pedido_linea ADD CONSTRAINT fk_pedido_linea_recepcion FOREIGN KEY (recepcion_id) REFERENCES recepcion (id);

CREATE TABLE recepcion_linea (
    id                 UUID PRIMARY KEY,
    recepcion_id       UUID          NOT NULL REFERENCES recepcion (id),
    orden              INTEGER       NOT NULL,
    esperada           BOOLEAN       NOT NULL,
    compra_linea_id    UUID REFERENCES compra_linea (id),
    pedido_linea_id    UUID REFERENCES pedido_linea (id),
    descripcion        VARCHAR(300)  NOT NULL,
    producto_id        UUID,
    cantidad_esperada  NUMERIC(14,3) CHECK (cantidad_esperada > 0),
    costo_unitario     NUMERIC(14,4) CHECK (costo_unitario >= 0),
    cantidad_contada   NUMERIC(14,3) CHECK (cantidad_contada >= 0),
    partes             VARCHAR(200),
    tallas             JSONB,
    colores            JSONB
);
CREATE INDEX ix_recepcion_linea_recepcion ON recepcion_linea (recepcion_id, orden);

CREATE TABLE recepcion_gasto (
    id                UUID PRIMARY KEY,
    recepcion_id      UUID          NOT NULL REFERENCES recepcion (id),
    categoria         VARCHAR(60)   NOT NULL,
    monto             NUMERIC(14,2) NOT NULL CHECK (monto > 0),
    origen            VARCHAR(20)   NOT NULL,
    medio             VARCHAR(60),
    referencia        VARCHAR(100),
    empleado_id       UUID,
    nota              VARCHAR(300),
    sesion_id         UUID,
    movimiento_id     UUID,
    estado            VARCHAR(20)   NOT NULL,
    motivo_anulacion  VARCHAR(300),
    anulado_por       UUID,
    anulado_en        TIMESTAMPTZ,
    creado_por        UUID,
    creado_en         TIMESTAMPTZ,
    modificado_por    UUID,
    modificado_en     TIMESTAMPTZ
);
CREATE INDEX ix_recepcion_gasto_recepcion ON recepcion_gasto (recepcion_id);

CREATE TABLE recepcion_evento (
    id             UUID PRIMARY KEY,
    recepcion_id   UUID         NOT NULL REFERENCES recepcion (id),
    tipo           VARCHAR(30)  NOT NULL,
    nota           VARCHAR(500),
    usuario_id     UUID,
    registrado_en  TIMESTAMPTZ  NOT NULL
);
CREATE INDEX ix_recepcion_evento_recepcion ON recepcion_evento (recepcion_id, registrado_en);

CREATE TABLE documento_pagar (
    id              UUID PRIMARY KEY,
    sede_id         UUID          NOT NULL,
    proveedor_id    UUID          NOT NULL REFERENCES proveedor (id),
    compra_id       UUID          UNIQUE REFERENCES compra (id),
    emision         DATE          NOT NULL,
    vencimiento     DATE          NOT NULL,
    monto           NUMERIC(14,2) NOT NULL CHECK (monto > 0),
    saldo           NUMERIC(14,2) NOT NULL CHECK (saldo >= 0),
    estado          VARCHAR(20)   NOT NULL,
    nota            VARCHAR(300),
    creado_por      UUID,
    creado_en       TIMESTAMPTZ,
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ
);
CREATE INDEX ix_documento_pagar_proveedor ON documento_pagar (proveedor_id, sede_id, vencimiento);
CREATE INDEX ix_documento_pagar_estado ON documento_pagar (estado, vencimiento);

CREATE TABLE abono_proveedor (
    id                UUID PRIMARY KEY,
    sede_id           UUID          NOT NULL,
    proveedor_id      UUID          NOT NULL REFERENCES proveedor (id),
    fecha             DATE          NOT NULL,
    monto             NUMERIC(14,2) NOT NULL CHECK (monto > 0),
    origen            VARCHAR(20)   NOT NULL,
    medio             VARCHAR(60),
    referencia        VARCHAR(100),
    apartado_id       UUID,
    sesion_id         UUID,
    movimiento_id     UUID,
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
CREATE INDEX ix_abono_proveedor ON abono_proveedor (proveedor_id, fecha);

CREATE TABLE abono_aplicacion (
    id            UUID PRIMARY KEY,
    abono_id      UUID          NOT NULL REFERENCES abono_proveedor (id),
    documento_id  UUID          NOT NULL REFERENCES documento_pagar (id),
    monto         NUMERIC(14,2) NOT NULL CHECK (monto > 0)
);
CREATE INDEX ix_abono_aplicacion_abono ON abono_aplicacion (abono_id);
CREATE INDEX ix_abono_aplicacion_documento ON abono_aplicacion (documento_id);

CREATE TABLE adjunto (
    id              UUID PRIMARY KEY,
    entidad         VARCHAR(20)  NOT NULL,
    entidad_id      UUID         NOT NULL,
    nombre          VARCHAR(200) NOT NULL,
    tipo_contenido  VARCHAR(60)  NOT NULL,
    tamano          BIGINT       NOT NULL,
    descripcion     VARCHAR(300),
    creado_por      UUID,
    creado_en       TIMESTAMPTZ,
    modificado_por  UUID,
    modificado_en   TIMESTAMPTZ
);
CREATE INDEX ix_adjunto_entidad ON adjunto (entidad, entidad_id);

CREATE TABLE adjunto_contenido (
    adjunto_id  UUID PRIMARY KEY REFERENCES adjunto (id) ON DELETE CASCADE,
    contenido   BYTEA NOT NULL
);

-- Empresas existentes: listas y categorías de compras (las nuevas las copian del catálogo global)
INSERT INTO lista_valor_item (id, lista, codigo, nombre, orden, activo, atributos, origen, creado_en)
SELECT gen_random_uuid(), v.lista, v.codigo, v.nombre, v.orden, TRUE, v.atributos::jsonb, 'GLOBAL', now()
  FROM (VALUES
        ('TIPO_COMPROBANTE_COMPRA', 'FACTURA', 'Factura', 1, NULL),
        ('TIPO_COMPROBANTE_COMPRA', 'BOLETA', 'Boleta', 2, NULL),
        ('TIPO_COMPROBANTE_COMPRA', 'NOTA_VENTA', 'Nota de venta', 3, NULL),
        ('TIPO_COMPROBANTE_COMPRA', 'RECIBO', 'Recibo', 4, NULL),
        ('TIPO_COMPROBANTE_COMPRA', 'SIN_COMPROBANTE', 'Sin comprobante', 5, NULL),
        ('AGENCIA_ENCOMIENDA', 'SHALOM', 'Shalom', 1, NULL),
        ('AGENCIA_ENCOMIENDA', 'OLVA', 'Olva Courier', 2, NULL),
        ('AGENCIA_ENCOMIENDA', 'MARVISUR', 'Marvisur', 3, NULL),
        ('AGENCIA_ENCOMIENDA', 'FLORES', 'Flores', 4, NULL),
        ('AGENCIA_ENCOMIENDA', 'OTRA', 'Otra', 5, NULL),
        ('MOTIVO_NO_COMPRA', 'NO_HABIA', 'No había', 1, NULL),
        ('MOTIVO_NO_COMPRA', 'YA_NO_FABRICAN', 'Ya no lo fabrican', 2, NULL),
        ('MOTIVO_NO_COMPRA', 'PRECIO_ALTO', 'Precio muy alto', 3, NULL),
        ('MOTIVO_NO_COMPRA', 'SIN_DINERO', 'No alcanzó el dinero', 4, NULL),
        ('MOTIVO_NO_COMPRA', 'OTRO', 'Otro', 5, NULL),
        ('CATEGORIA_EGRESO_CAJA', 'ENCOMIENDA', 'Pago de encomienda', 12, '{"naturaleza": "GASTO"}'),
        ('CATEGORIA_EGRESO_CAJA', 'PASAJES_MERCADERIA', 'Pasajes para recoger mercadería', 13, '{"naturaleza": "GASTO"}'),
        ('CATEGORIA_EGRESO_CAJA', 'PAGO_PROVEEDOR', 'Pago a proveedor', 14,
         '{"naturaleza": "COMPRA_MERCADERIA", "sistema": true}'),
        ('TALLA', 'XS', 'XS', 1, NULL), ('TALLA', 'S', 'S', 2, NULL), ('TALLA', 'M', 'M', 3, NULL),
        ('TALLA', 'L', 'L', 4, NULL), ('TALLA', 'XL', 'XL', 5, NULL), ('TALLA', 'XXL', 'XXL', 6, NULL),
        ('TALLA', '28', '28', 7, NULL), ('TALLA', '30', '30', 8, NULL), ('TALLA', '32', '32', 9, NULL),
        ('TALLA', '34', '34', 10, NULL), ('TALLA', '36', '36', 11, NULL), ('TALLA', '38', '38', 12, NULL),
        ('TALLA', 'ESTANDAR', 'Estándar', 13, NULL),
        ('COLOR', 'NEGRO', 'Negro', 1, NULL), ('COLOR', 'BLANCO', 'Blanco', 2, NULL), ('COLOR', 'ROJO', 'Rojo', 3, NULL),
        ('COLOR', 'AZUL', 'Azul', 4, NULL), ('COLOR', 'VERDE', 'Verde', 5, NULL), ('COLOR', 'AMARILLO', 'Amarillo', 6, NULL),
        ('COLOR', 'ROSADO', 'Rosado', 7, NULL), ('COLOR', 'GRIS', 'Gris', 8, NULL), ('COLOR', 'BEIGE', 'Beige', 9, NULL),
        ('COLOR', 'CELESTE', 'Celeste', 10, NULL), ('COLOR', 'MORADO', 'Morado', 11, NULL),
        ('COLOR', 'MARRON', 'Marrón', 12, NULL), ('COLOR', 'VARIOS', 'Varios colores', 13, NULL)
       ) AS v (lista, codigo, nombre, orden, atributos)
 WHERE EXISTS (SELECT 1 FROM lista_valor_item WHERE lista = 'MEDIO_PAGO')
ON CONFLICT (lista, codigo) DO NOTHING;
