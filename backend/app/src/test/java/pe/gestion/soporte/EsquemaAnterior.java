package pe.gestion.soporte;

/** Sentencias que devuelven la base de una empresa al esquema anterior a un cambio, para probar su migración. */
public final class EsquemaAnterior {

    private EsquemaAnterior() {}

    /** Deshace V1_22 a V1_24 (precios y promociones). Va antes de SIN_NOTIFICACIONES. */
    /** Deshace V1_25 (simuladores). Va antes de SIN_PRECIOS. */
    /** Última versión de las migraciones de empresa. */
    public static final String ULTIMA = "1.85";

    /**
     * Deshace V1_85 (líneas vendidas sin costo): repone la vista rpt_ventas_lineas de V1_59, sin la columna
     * venta_sin_costo, y deja la base en la versión 1.84.
     */
    public static final String HASTA_1_84 = "DROP VIEW rpt_ventas_lineas;\n"
            + vista("db/empresa/V1_59__rpt_ventas_sede.sql", "rpt_ventas_lineas") + """

            DELETE FROM flyway_schema_history WHERE version = '1.85';
            """;

    /** Deshace además V1_84 (fecha esperada de llegada): base en la versión 1.83. */
    public static final String HASTA_1_83 = HASTA_1_84 + """
            ALTER TABLE recepcion DROP COLUMN llegada_esperada;
            DELETE FROM flyway_schema_history WHERE version = '1.84';
            """;

    /** Deshace además V1_82 y V1_83 (orden de los roles e inicio por rol y persona): base en la versión 1.81. */
    public static final String HASTA_1_81 = HASTA_1_83 + """
            DROP TABLE inicio_usuario, inicio_rol;
            DELETE FROM flyway_schema_history WHERE version = '1.83';
            ALTER TABLE usuario_rol DROP COLUMN orden;
            DELETE FROM flyway_schema_history WHERE version = '1.82';
            """;

    /**
     * Deshace además V1_81 (último mes del alquiler por días), V1_80 (minutos de espera de la mesa de ayuda), V1_79
     * (responsable del aviso), V1_78 (una reversión por movimiento), V1_77 (teléfono sin verificar del chat) y V1_76
     * (huella del inicio del chat): base en la versión 1.75.
     */
    public static final String HASTA_1_75 = HASTA_1_81 + """
            ALTER TABLE alquiler_cuota DROP COLUMN renta_completa, DROP COLUMN renta_devuelta;
            DELETE FROM lista_valor_item WHERE codigo IN ('DEVOLUCION_ALQUILER', 'ALQUILER_DEVUELTO');
            DELETE FROM flyway_schema_history WHERE version = '1.81';
            ALTER TABLE config_atencion DROP COLUMN minutos_espera;
            DELETE FROM flyway_schema_history WHERE version = '1.80';
            ALTER TABLE aviso DROP COLUMN responsable_id;
            DELETE FROM flyway_schema_history WHERE version = '1.79';
            DROP INDEX ux_movimiento_revierte_a;
            DELETE FROM flyway_schema_history WHERE version = '1.78';
            ALTER TABLE contacto_atencion DROP COLUMN telefono_declarado;
            DELETE FROM flyway_schema_history WHERE version = '1.77';
            ALTER TABLE conversacion DROP COLUMN huella_inicio;
            DELETE FROM flyway_schema_history WHERE version = '1.76';
            """;

    /** Deshace además V1_75 (productos sin precio): base en la versión 1.74. */
    public static final String HASTA_1_74 = HASTA_1_75 + """
            ALTER TABLE producto DROP COLUMN sin_precio;
            ALTER TABLE modelo DROP COLUMN sin_precio;
            DELETE FROM flyway_schema_history WHERE version = '1.75';
            """;

    /** Deshace además V1_74 (conteos de caja): base en la versión 1.73. Va al comienzo de SIN_MULTI_SEDE. */
    public static final String HASTA_1_73 = HASTA_1_74 + """
            DROP TABLE caja_conteo;
            DELETE FROM flyway_schema_history WHERE version = '1.74';
            """;

    /**
     * Deshace V1_74 a V1_85 (ver HASTA_1_73), V1_67 a V1_73 (índices de las consultas diarias), V1_66 (reembolsos pendientes), V1_65 (sedes de un escenario), V1_64 (marca de la empresa), V1_59 a V1_63 (columna sede_id en las vistas de reportes: solo se borra su historial; las vistas que no
     * caen con las tablas de abajo conservan la columna, y al migrar de nuevo se reemplazan con las mismas columnas),
     * V1_58 (plano de almacenes), V1_55 a V1_57 (facturación electrónica: afectación al IGV, devoluciones y comprobantes), V1_54
     * (auditoría) y V1_49 a V1_53 (gestión multi-sede: acceso, traslados, precio y avisos; y la limpieza de permisos
     * reservados, que solo borra datos). Va antes de SIN_MESA_AYUDA.
     */
    public static final String SIN_MULTI_SEDE = HASTA_1_73 + """
            DROP INDEX ix_venta_linea_venta, ix_venta_pago_venta, ix_venta_devolucion_linea_devolucion, ix_venta_cliente,
                       ix_kardex_movimiento, ix_producto_codigo_barras_producto, ix_compra_recepcion;
            DELETE FROM flyway_schema_history WHERE version IN ('1.67', '1.68', '1.69', '1.70', '1.71', '1.72', '1.73');
            DROP INDEX ux_reembolso_en_linea_pendiente;
            ALTER TABLE reembolso_en_linea DROP COLUMN resuelto_en, DROP COLUMN resuelto_por;
            DELETE FROM flyway_schema_history WHERE version = '1.66';
            ALTER TABLE escenario_simulacion DROP COLUMN sedes;
            DELETE FROM flyway_schema_history WHERE version = '1.65';
            DROP TABLE marca_empresa;
            DELETE FROM flyway_schema_history WHERE version = '1.64';
            DELETE FROM flyway_schema_history WHERE version IN ('1.59', '1.60', '1.61', '1.62', '1.63');
            ALTER TABLE ubicacion DROP COLUMN giro;
            ALTER TABLE almacen DROP COLUMN ancho, DROP COLUMN alto, DROP COLUMN profundidad;
            DELETE FROM flyway_schema_history WHERE version = '1.58';
            DROP TABLE comunicacion_baja, resumen_item, resumen_diario, venta_por_emitir, comprobante_evento,
                       comprobante_cuota, comprobante_linea, comprobante, serie_comprobante, sede_facturacion,
                       cuenta_facturacion;
            DELETE FROM flyway_schema_history WHERE version = '1.57';
            DROP TABLE venta_devolucion_linea, venta_devolucion CASCADE;
            DELETE FROM flyway_schema_history WHERE version = '1.56';
            ALTER TABLE producto DROP COLUMN afectacion_igv;
            ALTER TABLE modelo DROP COLUMN afectacion_igv;
            UPDATE lista_valor_item SET atributos = atributos - 'codigoSunat' WHERE lista = 'UNIDAD_MEDIDA';
            DELETE FROM flyway_schema_history WHERE version = '1.55';
            DELETE FROM flyway_schema_history WHERE version = '1.54';
            DROP TABLE auditoria;
            DROP FUNCTION auditoria_inmutable();
            DELETE FROM flyway_schema_history WHERE version = '1.53';
            ALTER TABLE aviso DROP COLUMN sede_id;
            DELETE FROM flyway_schema_history WHERE version = '1.52';
            DROP TABLE precio_sede;
            ALTER TABLE producto_precio_historial DROP CONSTRAINT ck_precio_historial_nuevo;
            DROP INDEX ix_precio_historial_sede;
            ALTER TABLE producto_precio_historial DROP COLUMN sede_id;
            ALTER TABLE producto_precio_historial ALTER COLUMN nuevo SET NOT NULL;
            ALTER TABLE precio_lote DROP COLUMN sede_id;
            DROP INDEX ux_precio_programado_pendiente;
            ALTER TABLE precio_programado DROP COLUMN sede_id;
            CREATE UNIQUE INDEX ux_precio_programado_pendiente ON precio_programado (producto_id, desde)
                WHERE estado = 'PENDIENTE';
            DELETE FROM flyway_schema_history WHERE version = '1.51';
            DROP TABLE traslado_linea;
            DROP TABLE traslado;
            DROP TABLE solicitud_traslado_linea;
            DROP TABLE solicitud_traslado;
            DROP TABLE secuencia_traslado;
            DELETE FROM flyway_schema_history WHERE version = '1.50';
            DROP TABLE usuario_sede;
            ALTER TABLE sede DROP COLUMN telefono;
            DELETE FROM flyway_schema_history WHERE version = '1.49';
            """;

    /** Deshace V1_48 (mesa de ayuda). Va antes de SIN_PAGOS_EN_LINEA. */
    public static final String SIN_MESA_AYUDA = """
            DROP TABLE ticket_evento, ticket_atencion, secuencia_ticket, conversacion_evento, config_atencion,
                       horario_atencion, plantilla_whatsapp, respuesta_rapida, conversacion_etiqueta, etiqueta_atencion,
                       adjunto_atencion, mensaje_atencion, conversacion, contacto_atencion, canal_atencion CASCADE;
            DELETE FROM lista_valor_item WHERE lista = 'CATEGORIA_TICKET';
            DELETE FROM flyway_schema_history WHERE version = '1.48';
            """;

    /**
     * Deshace V1_45 a V1_47 (pagos en línea: cuentas de pasarela, cobros y reembolsos; pago en línea de la tienda web;
     * referencia del pago de la venta). Va antes de SIN_PROMOCIONES_POR_CANAL.
     */
    public static final String SIN_PAGOS_EN_LINEA = """
            ALTER TABLE venta_pago DROP COLUMN referencia;
            ALTER TABLE pedido_web DROP COLUMN pago_en_linea, DROP COLUMN cobro_id, DROP COLUMN pagado_en;
            ALTER TABLE pedido_web ALTER COLUMN estado TYPE VARCHAR(12);
            ALTER TABLE tienda_web DROP COLUMN pago_en_linea, DROP COLUMN minutos_pago;
            DROP TABLE reembolso_en_linea, cobro_en_linea_evento, cobro_en_linea, cuenta_pasarela;
            DELETE FROM lista_valor_item WHERE lista = 'MEDIO_PAGO' AND codigo = 'PAGO_EN_LINEA';
            DELETE FROM flyway_schema_history WHERE version IN ('1.45', '1.46', '1.47');
            """;

    /**
     * Deshace V1_39 a V1_44 (canal de la venta, promociones por canal con oferta, horario y cupo, campañas y fechas
     * especiales, cupo visible en la tienda, escenario de campaña y vistas de ventas con canal). Va antes de
     * SIN_TIENDA_WEB.
     */
    public static final String SIN_PROMOCIONES_POR_CANAL = """
            DROP VIEW IF EXISTS rpt_ventas_lineas, rpt_ventas CASCADE;
            DROP INDEX ix_escenario_campana;
            ALTER TABLE escenario_simulacion DROP COLUMN campana_id;
            DELETE FROM escenario_simulacion WHERE tipo = 'CAMPANA';
            ALTER TABLE escenario_simulacion DROP CONSTRAINT escenario_simulacion_tipo_check;
            ALTER TABLE escenario_simulacion ADD CONSTRAINT escenario_simulacion_tipo_check
                CHECK (tipo IN ('PROMOCION', 'PRECIO'));
            ALTER TABLE tienda_web DROP COLUMN mostrar_cupo;
            DROP TABLE fecha_especial, campana_destacado, campana_canal CASCADE;
            ALTER TABLE promocion DROP COLUMN campana_id;
            ALTER TABLE cupon DROP COLUMN campana_id;
            DROP TABLE campana, promocion_cupo_uso, cupon_canal, promocion_canal CASCADE;
            DELETE FROM uso_promocion WHERE promocion_id IN (SELECT id FROM promocion WHERE tipo = 'PRECIO_OFERTA');
            UPDATE venta_linea SET promocion_id = NULL
             WHERE promocion_id IN (SELECT id FROM promocion WHERE tipo = 'PRECIO_OFERTA');
            DELETE FROM promocion WHERE tipo = 'PRECIO_OFERTA';
            ALTER TABLE promocion DROP CONSTRAINT ck_promocion_precio_oferta, DROP CONSTRAINT ck_promocion_horario,
                                  DROP COLUMN precio_oferta, DROP COLUMN hora_desde, DROP COLUMN hora_hasta,
                                  DROP COLUMN cupo, DROP COLUMN max_por_pedido;
            ALTER TABLE promocion DROP CONSTRAINT promocion_tipo_check;
            ALTER TABLE promocion ADD CONSTRAINT promocion_tipo_check
                CHECK (tipo IN ('DESCUENTO', 'NXM', 'PRECIO_CANTIDAD'));
            ALTER TABLE venta DROP COLUMN canal;
            DELETE FROM flyway_schema_history WHERE version IN ('1.39', '1.40', '1.41', '1.42', '1.43', '1.44');
            """;

    /** Deshace V1_34 a V1_38 (tienda web, reservas de stock, fotos, uso de cupón por pedido y venta de pedido). Va antes de SIN_VARIANTES. */
    public static final String SIN_TIENDA_WEB = """
            DROP VIEW IF EXISTS rpt_ventas CASCADE;
            ALTER TABLE venta DROP COLUMN cargo_envio, DROP COLUMN origen, DROP COLUMN pedido_web_numero;
            DELETE FROM uso_cupon WHERE venta_id IS NULL;
            DROP INDEX ux_uso_cupon_venta, ix_uso_cupon_pedido;
            ALTER TABLE uso_cupon DROP CONSTRAINT ck_uso_cupon_origen, DROP CONSTRAINT uso_cupon_pkey;
            ALTER TABLE uso_cupon DROP COLUMN pedido_ref, DROP COLUMN id;
            ALTER TABLE uso_cupon ALTER COLUMN venta_id SET NOT NULL;
            ALTER TABLE uso_cupon ADD PRIMARY KEY (venta_id);
            DROP TABLE producto_foto, reserva_stock CASCADE;
            DROP TABLE tienda_web_rechazo, telefono_bloqueado, pedido_web_evento, pedido_web_linea, pedido_web,
                       pedido_web_correlativo, tienda_web_modelo, tienda_web_producto, tienda_web_zona,
                       tienda_web_recojo, tienda_web_banner, tienda_web CASCADE;
            DELETE FROM flyway_schema_history WHERE version IN ('1.34', '1.35', '1.36', '1.37', '1.38');
            """;

    public static final String SIN_VARIANTES = """
            DROP TABLE promocion_modelo, producto_atributo CASCADE;
            ALTER TABLE producto DROP COLUMN busqueda, DROP COLUMN combinacion, DROP COLUMN precio_propio,
                                 DROP COLUMN modelo_id;
            DROP TABLE modelo_atributo, modelo, atributo_valor, atributo CASCADE;
            ALTER TABLE producto_precio_historial DROP CONSTRAINT producto_precio_historial_origen_check;
            ALTER TABLE producto_precio_historial ADD CONSTRAINT producto_precio_historial_origen_check
                CHECK (origen IN ('CATALOGO', 'CAMBIO', 'PROGRAMADO', 'LOTE'));
            DELETE FROM flyway_schema_history WHERE version IN ('1.32', '1.33');
            """;

    public static final String SIN_REPORTES = """
            DROP VIEW IF EXISTS rpt_ventas_lineas, rpt_ventas, rpt_ventas_pagos, rpt_cuentas_cobrar, rpt_cobros,
                                rpt_stock, rpt_kardex, rpt_compras_lineas, rpt_cuentas_pagar, rpt_caja_movimientos,
                                rpt_cierres_caja, rpt_gastos CASCADE;
            DROP TABLE reporte CASCADE;
            DELETE FROM flyway_schema_history WHERE version IN ('1.26', '1.27', '1.28', '1.29', '1.30', '1.31');
            """;

    public static final String SIN_SIMULADORES = """
            DROP TABLE escenario_simulacion CASCADE;
            DELETE FROM flyway_schema_history WHERE version = '1.25';
            """;

    public static final String SIN_PRECIOS = """
            DROP TABLE uso_cupon, uso_promocion, cupon, promocion_escala, promocion_sede, promocion_categoria,
                       promocion_producto, promocion, precio_programado, precio_lote, margen_objetivo,
                       producto_precio_historial CASCADE;
            ALTER TABLE venta_linea DROP COLUMN promocion_id, DROP COLUMN promocion_nombre, DROP COLUMN origen_descuento;
            ALTER TABLE venta DROP COLUMN cupon_id, DROP COLUMN cupon_codigo, DROP COLUMN descuento_cupon;
            ALTER TABLE reporte_diario DROP COLUMN descuentos;
            DELETE FROM flyway_schema_history WHERE version IN ('1.22', '1.23', '1.24');
            """;

    /** Deshace V1_21 (notificaciones y tributos). Va antes de SIN_GASTOS_ALQUILERES. */
    public static final String SIN_NOTIFICACIONES = """
            DROP TABLE envio_notificacion, preferencia_notificacion, aviso_usuario, aviso, declaracion,
                       perfil_tributario, regimen_tributario CASCADE;
            DELETE FROM flyway_schema_history WHERE version = '1.21';
            """;

    /** Deshace V1_20 (gastos fijos y alquileres). Va antes de SIN_FINANZAS. */
    public static final String SIN_GASTOS_ALQUILERES = """
            DROP TABLE alquiler_evento, alquiler_garantia, alquiler_pago_movimiento, alquiler_aplicacion,
                       alquiler_pago, alquiler_cargo, alquiler_servicio, alquiler_cuota, alquiler_renta,
                       alquiler_contrato, gasto_pago, gasto_obligacion, gasto_fijo CASCADE;
            DELETE FROM lista_valor_item
             WHERE (lista = 'CATEGORIA_EGRESO_CAJA' AND codigo IN ('ALQUILER', 'GARANTIA_ENTREGADA', 'DEVOLUCION_GARANTIA'))
                OR (lista = 'CATEGORIA_INGRESO_CAJA' AND codigo IN ('ALQUILER_COBRADO', 'REEMBOLSO_SERVICIOS',
                    'MORA_COBRADA', 'DANOS_COBRADOS', 'GARANTIA_RECIBIDA', 'GARANTIA_RECUPERADA'));
            DELETE FROM flyway_schema_history WHERE version = '1.20';
            """;

    /** Deshace V1_17 a V1_19 (finanzas): la empresa queda como antes de las cuentas y préstamos. Va antes de SIN_COMPRAS. */
    public static final String SIN_FINANZAS = """
            DROP TABLE prestamo_compra, prestamo_evento, prestamo_pago_aplicacion, prestamo_pago, prestamo_cuota,
                       prestamo_interes, prestamo, aporte_reporte, cuenta_movimiento, liquidacion_tarjeta,
                       medio_cuenta, cuenta_dinero CASCADE;
            ALTER TABLE caja_movimiento DROP COLUMN cuenta_id;
            ALTER TABLE fondo_movimiento DROP COLUMN cuenta_id;
            ALTER TABLE compra_pago DROP COLUMN cuenta_id;
            ALTER TABLE abono_proveedor DROP COLUMN cuenta_id;
            DELETE FROM lista_valor_item
             WHERE lista = 'ENTIDAD_FINANCIERA'
                OR (lista = 'CATEGORIA_EGRESO_CAJA' AND codigo IN ('PRESTAMO_OTORGADO', 'COMISION_TARJETA'))
                OR (lista = 'CATEGORIA_INGRESO_CAJA' AND codigo IN ('COBRO_PRESTAMO', 'INTERES_COBRADO', 'RETIRO_BANCO'));
            DELETE FROM flyway_schema_history WHERE version IN ('1.17', '1.18', '1.19');
            """;

    /** Deshace V1_15 y V1_16 (compras): la empresa queda como antes de las compras. Va antes de SIN_PLANILLA. */
    public static final String SIN_COMPRAS = """
            DROP TABLE adjunto_contenido, adjunto, abono_aplicacion, abono_proveedor, documento_pagar,
                       recepcion_evento, recepcion_gasto, recepcion_linea, compra_pago, compra_linea, compra,
                       recepcion, pedido_linea, pedido_compra, correlativo_compras, proveedor CASCADE;
            ALTER TABLE caja_movimiento DROP COLUMN proveedor, DROP COLUMN proveedor_id;
            ALTER TABLE fondo_movimiento DROP COLUMN proveedor_id;
            DELETE FROM lista_valor_item
             WHERE lista IN ('TIPO_COMPROBANTE_COMPRA', 'AGENCIA_ENCOMIENDA', 'MOTIVO_NO_COMPRA', 'TALLA', 'COLOR')
                OR (lista = 'CATEGORIA_EGRESO_CAJA' AND codigo IN ('ENCOMIENDA', 'PASAJES_MERCADERIA', 'PAGO_PROVEEDOR'));
            DELETE FROM flyway_schema_history WHERE version IN ('1.15', '1.16');
            """;

    /** Deshace V1_12 a V1_14 (planilla): la empresa queda como antes de la planilla, con su tabla de adelantos. */
    public static final String SIN_PLANILLA = """
            DROP TABLE pago_planilla, periodo_descuento_cargo, periodo_pago_cuenta, periodo_concepto, periodo_dia,
                       periodo_pago, alerta_atendida, asistencia, condicion_pago;
            ALTER TABLE cargo_personal DROP CONSTRAINT ck_cargo_personal_estado,
                DROP COLUMN tipo, DROP COLUMN descripcion, DROP COLUMN origen, DROP COLUMN motivo_condonacion;
            ALTER TABLE cargo_personal RENAME COLUMN referencia_id TO movimiento_caja_id;
            ALTER INDEX ix_cargo_personal_empleado RENAME TO ix_adelanto_empleado;
            ALTER TABLE cargo_personal RENAME TO adelanto;
            ALTER TABLE turno DROP COLUMN jornada;
            ALTER TABLE empleado DROP COLUMN regimen_laboral, DROP COLUMN sistema_pension, DROP COLUMN afp,
                DROP COLUMN cuspp, DROP COLUMN tipo_empleado, DROP COLUMN fin_previsto, DROP COLUMN frecuencia_pago,
                DROP COLUMN dia_pago, DROP COLUMN inicio_pagos;
            DROP TABLE consumo_personal;
            ALTER TABLE venta DROP COLUMN empleado_id, DROP COLUMN descuento_personal, DROP COLUMN cargo_id;
            ALTER TABLE caja_movimiento DROP COLUMN reversion;
            ALTER TABLE fondo_movimiento DROP COLUMN reversion, DROP COLUMN referencia_id;
            ALTER TABLE fondo_movimiento ALTER COLUMN origen TYPE VARCHAR(20);
            DELETE FROM lista_valor_item WHERE (lista = 'MEDIO_PAGO' AND codigo = 'PLANILLA')
                OR (lista = 'CATEGORIA_EGRESO_CAJA' AND codigo = 'PAGO_PLANILLA');
            DELETE FROM flyway_schema_history WHERE version IN ('1.12', '1.13', '1.14');
            """;

    /** La sentencia {@code CREATE OR REPLACE VIEW} de una vista en una migración, hasta su primer punto y coma. */
    private static String vista(String recurso, String nombre) {
        try (java.io.InputStream in = EsquemaAnterior.class.getClassLoader().getResourceAsStream(recurso)) {
            if (in == null) throw new IllegalStateException("No está la migración " + recurso);
            String sql = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            int inicio = sql.indexOf("CREATE OR REPLACE VIEW " + nombre + " AS");
            if (inicio < 0) throw new IllegalStateException("No está la vista " + nombre + " en " + recurso);
            return sql.substring(inicio, sql.indexOf(';', inicio) + 1);
        } catch (java.io.IOException ex) {
            throw new java.io.UncheckedIOException(ex);
        }
    }
}
