package pe.gestion.reportes;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import pe.gestion.compartido.tiempo.Fechas;

/** Cambio reportes-personalizados, tareas 2.2 a 2.4: vistas de inventario, compras, caja y gastos. */
class FuentesOperacionTest extends PruebaReportes {

    private final LocalDate hoy = Fechas.hoy();

    private String base() {
        return baseDe(e.id());
    }

    @Test
    void stockValorizadoYSalidaEnElKardex() {
        String polo = producto("POLO", 22, 40, null, 20);
        Map<String, Object> s = vista("SELECT * FROM rpt_stock WHERE producto_codigo = 'POLO'").get(0);
        assertThat((BigDecimal) s.get("cantidad")).isEqualByComparingTo("20");
        assertThat((BigDecimal) s.get("valor_costo")).isEqualByComparingTo("440.00");
        assertThat((BigDecimal) s.get("valor_precio")).isEqualByComparingTo("800.00");

        exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 5)), null, 200)), 201);
        Map<String, Object> k = vista("SELECT * FROM rpt_kardex WHERE producto_codigo = 'POLO' AND tipo = 'SALIDA'")
                .get(0);
        assertThat((BigDecimal) k.get("salida")).isEqualByComparingTo("5");
        assertThat((BigDecimal) k.get("entrada")).isEqualByComparingTo("0");
        assertThat((BigDecimal) k.get("importe")).isEqualByComparingTo("110.00");
        assertThat((BigDecimal) k.get("saldo")).isEqualByComparingTo("15");
        assertThat(k.get("fecha").toString()).isEqualTo(hoy.toString());
        assertThat((BigDecimal) vista("SELECT valor_costo FROM rpt_stock WHERE producto_codigo = 'POLO'").get(0)
                .get("valor_costo")).isEqualByComparingTo("330.00");
    }

    @Test
    void deudaConProveedorVencida() {
        sql(base(), """
                INSERT INTO proveedor (id, nombre, plazo_credito_dias) VALUES (gen_random_uuid(), 'Textil Lima', 30);
                INSERT INTO documento_pagar (id, sede_id, proveedor_id, emision, vencimiento, monto, saldo, estado)
                SELECT gen_random_uuid(), (SELECT id FROM sede LIMIT 1), p.id, DATE '%1$s' - 40, DATE '%1$s' - 10,
                       500, 200, 'PENDIENTE' FROM proveedor p;
                INSERT INTO documento_pagar (id, sede_id, proveedor_id, emision, vencimiento, monto, saldo, estado)
                SELECT gen_random_uuid(), (SELECT id FROM sede LIMIT 1), p.id, DATE '%1$s' - 40, DATE '%1$s' - 10,
                       300, 0, 'PAGADO' FROM proveedor p;
                """.formatted(hoy));
        List<Map<String, Object>> filas = vista("SELECT * FROM rpt_cuentas_pagar ORDER BY monto DESC");
        assertThat((BigDecimal) filas.get(0).get("saldo")).isEqualByComparingTo("200.00");
        assertThat(filas.get(0).get("dias_atraso")).isEqualTo(10);
        assertThat(filas.get(0).get("proveedor")).isEqualTo("Textil Lima");
        assertThat(filas.get(1).get("dias_atraso")).isEqualTo(0);
    }

    @Test
    void lineasDeComprasSinAnuladas() {
        String polo = producto("POLO", 22, 40, null, 1);
        sql(base(), """
                INSERT INTO compra (id, sede_id, fecha, tipo_comprobante, serie, numero, total, pagado, credito, estado)
                VALUES ('00000000-0000-0000-0000-00000000c001', (SELECT id FROM sede LIMIT 1), DATE '%1$s', 'FACTURA',
                        'F001', '123', 220, 220, 0, 'REGISTRADA'),
                       ('00000000-0000-0000-0000-00000000c002', (SELECT id FROM sede LIMIT 1), DATE '%1$s', 'BOLETA',
                        'B001', '9', 50, 50, 0, 'ANULADA');
                INSERT INTO compra_linea (id, compra_id, orden, descripcion, producto_id, cantidad, costo_unitario)
                VALUES (gen_random_uuid(), '00000000-0000-0000-0000-00000000c001', 1, 'Polo', '%2$s', 10, 22),
                       (gen_random_uuid(), '00000000-0000-0000-0000-00000000c002', 1, 'Gorra', NULL, 5, 10);
                """.formatted(hoy, polo));
        List<Map<String, Object>> filas = vista("SELECT * FROM rpt_compras_lineas");
        assertThat(filas).hasSize(1);
        assertThat(filas.get(0).get("comprobante")).isEqualTo("F001-123");
        assertThat(filas.get(0).get("producto")).isEqualTo("Producto POLO");
        assertThat(filas.get(0).get("producto_codigo")).isEqualTo("POLO");
        assertThat((BigDecimal) filas.get(0).get("importe")).isEqualByComparingTo("220.00");
    }

    @Test
    void egresosDeCajaPorNaturaleza() {
        sql(base(), """
                INSERT INTO caja (id, sede_id, codigo, nombre) VALUES
                    ('00000000-0000-0000-0000-0000000ca1a0', (SELECT id FROM sede LIMIT 1), 'C1', 'Caja 1');
                INSERT INTO caja_sesion (id, caja_id, sede_id, usuario_id, estado, fecha, abierta_en, fondo_inicial,
                                         esperado, contado, diferencia, guardado, queda)
                VALUES ('00000000-0000-0000-0000-000000005e51', '00000000-0000-0000-0000-0000000ca1a0',
                        (SELECT id FROM sede LIMIT 1), gen_random_uuid(), 'CERRADA', DATE '%1$s', now(), 100,
                        500, 495, -5, 300, 195);
                INSERT INTO caja_movimiento (id, sesion_id, tipo, origen, categoria, naturaleza, medio_pago, efectivo,
                                             monto, fecha_hora)
                VALUES (gen_random_uuid(), '00000000-0000-0000-0000-000000005e51', 'EGRESO', 'MANUAL', 'LIMPIEZA',
                        'GASTO', 'EFECTIVO', TRUE, 100, now()),
                       (gen_random_uuid(), '00000000-0000-0000-0000-000000005e51', 'EGRESO', 'MANUAL', 'MOVILIDAD',
                        'GASTO', 'EFECTIVO', TRUE, 50, now()),
                       (gen_random_uuid(), '00000000-0000-0000-0000-000000005e51', 'EGRESO', 'MANUAL', 'MERCADERIA',
                        'COMPRA_MERCADERIA', 'EFECTIVO', TRUE, 400, now()),
                       (gen_random_uuid(), '00000000-0000-0000-0000-000000005e51', 'INGRESO', 'MANUAL', 'PRESTAMO',
                        'FINANCIAMIENTO', 'EFECTIVO', TRUE, 1000, now());
                """.formatted(hoy));
        List<Map<String, Object>> filas = vista("SELECT naturaleza, sum(monto) AS monto FROM rpt_caja_movimientos"
                + " WHERE tipo = 'EGRESO' AND fecha = DATE '" + hoy + "' GROUP BY naturaleza ORDER BY naturaleza");
        assertThat(filas).extracting(f -> f.get("naturaleza") + "=" + ((BigDecimal) f.get("monto")).toPlainString())
                .containsExactly("COMPRA_MERCADERIA=400.00", "GASTO=150.00");
        Map<String, Object> cierre = vista("SELECT * FROM rpt_cierres_caja").get(0);
        assertThat(cierre.get("caja")).isEqualTo("Caja 1");
        assertThat((BigDecimal) cierre.get("diferencia")).isEqualByComparingTo("-5.00");
        assertThat((BigDecimal) cierre.get("queda")).isEqualByComparingTo("195.00");
    }

    @Test
    void estadosDeLosGastosFijos() {
        sql(base(), """
                INSERT INTO gasto_fijo (id, nombre, categoria, frecuencia, meses, dia, mes_inicio, forma, monto, estimado)
                VALUES ('00000000-0000-0000-0000-0000000a5701', 'Luz', 'SERVICIOS', 'MENSUAL', 1, 15,
                        DATE '%1$s' - 90, 'RECIBO', NULL, 150),
                       ('00000000-0000-0000-0000-0000000a5702', 'Alquiler', 'ALQUILER', 'MENSUAL', 1, 5,
                        DATE '%1$s' - 90, 'FIJO', 1000, NULL);
                INSERT INTO gasto_obligacion (id, gasto_id, periodo_inicio, periodo_fin, vencimiento, categoria,
                                              estimado, monto, pagado, recibo, omitida)
                VALUES (gen_random_uuid(), '00000000-0000-0000-0000-0000000a5701', DATE '%1$s' - 60, DATE '%1$s' - 31,
                        DATE '%1$s' - 5, 'SERVICIOS', 150, 180, 0, TRUE, FALSE),
                       (gen_random_uuid(), '00000000-0000-0000-0000-0000000a5701', DATE '%1$s' - 30, DATE '%1$s',
                        DATE '%1$s' + 20, 'SERVICIOS', 150, 0, 0, FALSE, FALSE),
                       (gen_random_uuid(), '00000000-0000-0000-0000-0000000a5702', DATE '%1$s' - 60, DATE '%1$s' - 31,
                        DATE '%1$s' - 25, 'ALQUILER', NULL, 1000, 1000, FALSE, FALSE),
                       (gen_random_uuid(), '00000000-0000-0000-0000-0000000a5702', DATE '%1$s' - 30, DATE '%1$s',
                        DATE '%1$s' + 5, 'ALQUILER', NULL, 1000, 0, FALSE, TRUE);
                """.formatted(hoy));
        List<Map<String, Object>> filas = vista("SELECT gasto, estado, saldo, monto, estimado FROM rpt_gastos"
                + " ORDER BY gasto, vencimiento");
        assertThat(filas).extracting(f -> f.get("gasto") + ":" + f.get("estado") + ":"
                + ((BigDecimal) f.get("saldo")).stripTrailingZeros().toPlainString() + ":" + f.get("estimado"))
                .containsExactly("Alquiler:PAGADA:0:false", "Alquiler:OMITIDA:0:false", "Luz:VENCIDA:180:false",
                        "Luz:PENDIENTE:150:true");
    }
}
