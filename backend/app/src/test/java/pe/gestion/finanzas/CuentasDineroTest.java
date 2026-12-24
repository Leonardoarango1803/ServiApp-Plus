package pe.gestion.finanzas;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.plataforma.empresas.MigradorEmpresas;
import pe.gestion.soporte.EsquemaAnterior;

/** Cambio cuentas-y-prestamos, tareas 1.2, 1.3, 2.1 y 3.1 a 4.2: cuentas de dinero y sus movimientos. */
class CuentasDineroTest extends PruebaFinanzas {

    @Autowired
    MigradorEmpresas migrador;

    private JsonNode item(String lista, String codigo) {
        for (JsonNode i : get_("/api/v1/listas/" + lista + "?incluirInactivos=true", e.token()).cuerpo()) {
            if (i.path("codigo").asText().equals(codigo)) return i;
        }
        return null;
    }

    private List<String> permisos() {
        return mapper.convertValue(get_("/api/v1/auth/sesiones/actual", e.token()).cuerpo().path("permisos"),
                mapper.getTypeFactory().constructCollectionType(List.class, String.class));
    }

    private static String hoy() {
        return Fechas.hoy().toString();
    }

    private List<String> sinCuenta(String sedeId) {
        List<String> r = new ArrayList<>();
        exigir(get_(CUENTAS + "/medios/sin-cuenta?sedeId=" + sedeId, e.token()), 200)
                .forEach(m -> r.add(m.path("medioPago").asText()));
        return r;
    }

    // ---------- 1.2, 1.3 y 2.1 ----------

    @Test
    void empresaNuevaTieneFinanzasConPermisosEntidadesYCategorias() {
        assertThat(get_("/api/v1/modulos/disponibles", e.token()).cuerpo().findValuesAsText("codigo"))
                .contains("FINANZAS");
        assertThat(permisos()).contains("FINANZAS:VER", "FINANZAS:OPERAR", "FINANZAS:GESTIONAR");
        assertThat(item("ENTIDAD_FINANCIERA", "BCP")).isNotNull();
        assertThat(item("ENTIDAD_FINANCIERA", "NIUBIZ")).isNotNull();
        assertThat(item("CATEGORIA_EGRESO_CAJA", "COMISION_TARJETA").path("atributos").path("naturaleza").asText())
                .isEqualTo("GASTO_FINANCIERO");
        assertThat(item("CATEGORIA_EGRESO_CAJA", "PRESTAMO_OTORGADO").path("atributos").path("naturaleza").asText())
                .isEqualTo("FINANCIAMIENTO");
        assertThat(item("CATEGORIA_INGRESO_CAJA", "INTERES_COBRADO").path("atributos").path("naturaleza").asText())
                .isEqualTo("INGRESO_FINANCIERO");
        assertThat(item("CATEGORIA_INGRESO_CAJA", "RETIRO_BANCO").path("atributos").path("naturaleza").asText())
                .isEqualTo("TRASLADO");
        assertThat(item("CATEGORIA_EGRESO_CAJA", "DEPOSITO_BANCO").path("atributos").path("deposito").asBoolean())
                .isTrue();
        // Cambio gastos-fijos-y-alquileres, tarea 1.2: categorías de alquileres y garantías
        assertThat(item("CATEGORIA_EGRESO_CAJA", "ALQUILER").path("atributos").path("naturaleza").asText())
                .isEqualTo("GASTO");
        assertThat(item("CATEGORIA_EGRESO_CAJA", "ALQUILER").path("atributos").path("sistema").asBoolean()).isFalse();
        assertThat(item("CATEGORIA_EGRESO_CAJA", "DEVOLUCION_GARANTIA").path("atributos").path("sistema").asBoolean())
                .isTrue();
        assertThat(item("CATEGORIA_INGRESO_CAJA", "ALQUILER_COBRADO").path("atributos").path("naturaleza").asText())
                .isEqualTo("OTRO_INGRESO");
        assertThat(item("CATEGORIA_INGRESO_CAJA", "MORA_COBRADA").path("atributos").path("sistema").asBoolean())
                .isTrue();
        assertThat(item("CATEGORIA_INGRESO_CAJA", "GARANTIA_RECIBIDA").path("atributos").path("naturaleza").asText())
                .isEqualTo("FINANCIAMIENTO");

        // Naturaleza solo de ingreso: se acepta en ingresos y se rechaza en egresos
        assertThat(post_("/api/v1/listas/CATEGORIA_INGRESO_CAJA", e.token(), Map.of("codigo", "INTERES_SOCIO",
                "nombre", "Interés de un socio", "atributos", Map.of("naturaleza", "INGRESO_FINANCIERO"))).estado())
                .isEqualTo(201);
        assertThat(post_("/api/v1/listas/CATEGORIA_EGRESO_CAJA", e.token(), Map.of("codigo", "RARO",
                "nombre", "Raro", "atributos", Map.of("naturaleza", "INGRESO_FINANCIERO"))).estado())
                .isEqualTo(400);

        // Interés cobrado en la caja: es ingreso no venta con naturaleza INGRESO_FINANCIERO
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 100);
        Respuesta interes = movimiento(e.token(), sesion, "INGRESO", "INTERES_COBRADO", 50, "Interés de Pedro", null);
        assertThat(interes.estado()).as(interes.cuerpo().toString()).isEqualTo(201);
        JsonNode resumen = sesion(e.token(), sesion).path("resumen");
        assertThat(d(resumen.path("ingresosPorNaturaleza").path("INGRESO_FINANCIERO"))).isEqualByComparingTo("50");
        assertThat(d(resumen.path("gastoNegocio"))).isEqualByComparingTo("0");
    }

    @Test
    void empresaExistenteRecibeFinanzasAlMigrar() {
        String base = baseDe(e.id());
        sql(base, EsquemaAnterior.SIN_MULTI_SEDE);
        sql(base, EsquemaAnterior.SIN_MESA_AYUDA);
        sql(base, EsquemaAnterior.SIN_PAGOS_EN_LINEA);
        sql(base, EsquemaAnterior.SIN_PROMOCIONES_POR_CANAL);
        sql(base, EsquemaAnterior.SIN_TIENDA_WEB);
        sql(base, EsquemaAnterior.SIN_VARIANTES);
        sql(base, EsquemaAnterior.SIN_REPORTES);
        sql(base, EsquemaAnterior.SIN_SIMULADORES);
        sql(base, EsquemaAnterior.SIN_PRECIOS);
        sql(base, EsquemaAnterior.SIN_NOTIFICACIONES);
        sql(base, EsquemaAnterior.SIN_GASTOS_ALQUILERES);
        sql(base, EsquemaAnterior.SIN_FINANZAS);
        assertThat(item("ENTIDAD_FINANCIERA", "BCP")).isNull();
        assertThat(migrador.migrar(e.id(), base)).isEqualTo(EsquemaAnterior.ULTIMA);
        assertThat(item("CATEGORIA_INGRESO_CAJA", "REEMBOLSO_SERVICIOS").path("atributos").path("naturaleza").asText())
                .isEqualTo("OTRO_INGRESO");
        assertThat(item("ENTIDAD_FINANCIERA", "BCP")).isNotNull();
        assertThat(item("CATEGORIA_EGRESO_CAJA", "COMISION_TARJETA")).isNotNull();
        assertThat(item("CATEGORIA_INGRESO_CAJA", "RETIRO_BANCO")).isNotNull();
        String bcp = banco("BCP Tienda", 100, "2026-12-01");
        assertThat(saldo(bcp)).isEqualByComparingTo("100");
    }

    // ---------- 3.1 Registro y desactivación ----------

    @Test
    void registroValidacionesYDesactivacion() {
        String bcp = banco("BCP Tienda", 1200, "2026-12-01");
        JsonNode c = cuenta(bcp);
        assertThat(c.path("activo").asBoolean()).isTrue();
        assertThat(c.path("entidadNombre").asText()).isNotBlank();
        assertThat(d(c.path("saldo"))).isEqualByComparingTo("1200");
        JsonNode diciembre = movimientos(bcp, "2026-12-01", "2026-12-31");
        assertThat(d(diciembre.path("saldoInicial"))).isEqualByComparingTo("1200");
        assertThat(d(movimientos(bcp, "2026-11-01", "2026-11-30").path("saldoFinal"))).isEqualByComparingTo("0");

        // POS sin cuenta de abono
        assertThat(registrarCuenta("nombre", "POS Niubiz", "tipo", "TARJETA", "entidad", "NIUBIZ", "comision", 3.5,
                "diasAbono", 2).estado()).isEqualTo(400);
        // POS que abona en otro POS
        String pos = pos("POS Niubiz", 3.5, 2, bcp);
        assertThat(registrarCuenta("nombre", "POS 2", "tipo", "TARJETA", "entidad", "IZIPAY", "comision", 3,
                "diasAbono", 1, "cuentaAbonoId", pos).estado()).isEqualTo(400);
        // Nombre repetido (sin distinguir mayúsculas)
        assertThat(registrarCuenta("nombre", "bcp tienda", "tipo", "BANCO", "entidad", "BCP").estado())
                .isEqualTo(409);
        // Entidad desconocida y tipo inválido
        assertThat(registrarCuenta("nombre", "Otra", "tipo", "BANCO", "entidad", "XYZ").estado()).isEqualTo(400);
        assertThat(registrarCuenta("nombre", "Otra", "tipo", "CAJA", "entidad", "BCP").estado()).isEqualTo(400);

        // Cuenta con saldo
        Respuesta conSaldo = patch_(CUENTAS + "/" + bcp + "/estado", e.token(), Map.of("activo", false));
        assertThat(conSaldo.estado()).isEqualTo(422);
        assertThat(conSaldo.codigo()).isEqualTo("CUENTA_CON_SALDO");

        // Cuenta en cero asociada a Plin: se desactiva y Plin queda sin cuenta
        medio("PLIN", "Plin");
        String interbank = exigir(registrarCuenta("nombre", "Interbank", "tipo", "BILLETERA", "entidad", "PLIN"), 201)
                .path("id").asText();
        asociar("PLIN", null, interbank);
        assertThat(sinCuenta(sede)).doesNotContain("PLIN");
        JsonNode inactiva = exigir(patch_(CUENTAS + "/" + interbank + "/estado", e.token(),
                Map.of("activo", false)), 200);
        assertThat(inactiva.path("activo").asBoolean()).isFalse();
        assertThat(sinCuenta(sede)).contains("PLIN");
        // Una cuenta inactiva no se asocia ni recibe movimientos
        assertThat(put_(CUENTAS + "/medios", e.token(), Map.of("medioPago", "PLIN", "cuentaId", interbank)).estado())
                .isEqualTo(400);
        assertThat(post_(CUENTAS + "/" + interbank + "/movimientos", e.token(), Map.of("tipo", "INGRESO",
                "categoria", "APORTE_DUENO", "monto", 10, "motivo", "Aporte")).estado()).isEqualTo(400);
        // El nombre de una cuenta inactiva se puede reutilizar
        assertThat(registrarCuenta("nombre", "Interbank", "tipo", "BANCO", "entidad", "INTERBANK").estado())
                .isEqualTo(201);

        // Permisos: un usuario solo con FINANZAS:VER no registra cuentas
        String lector = usuario("Lector", java.util.Set.of("FINANZAS:VER"));
        assertThat(get_(CUENTAS, lector).estado()).isEqualTo(200);
        assertThat(post_(CUENTAS, lector, Map.of("nombre", "X", "tipo", "BANCO", "entidad", "BCP")).estado())
                .isEqualTo(403);
    }

    // ---------- 3.2 Medios de pago ----------

    @Test
    void mediosPorEmpresaYPorSede() {
        modoVentas("AMBOS");
        String bcp = banco("BCP Tienda", 0, null);
        String norte = exigir(post_("/api/v1/sedes", e.token(), Map.of("codigo", "NORTE", "nombre", "Tienda Norte")),
                201).path("id").asText();
        String interbankNorte = exigir(registrarCuenta("nombre", "Interbank Norte", "tipo", "BANCO",
                "entidad", "INTERBANK", "sedeId", norte), 201).path("id").asText();
        asociar("YAPE", null, bcp);
        asociar("YAPE", norte, interbankNorte);

        // Efectivo, a cuenta y planilla no se asocian
        for (String m : List.of("EFECTIVO", "A_CUENTA", "PLANILLA")) {
            assertThat(put_(CUENTAS + "/medios", e.token(), Map.of("medioPago", m, "cuentaId", bcp)).estado())
                    .as(m).isEqualTo(400);
        }
        assertThat(exigir(get_(CUENTAS + "/medios", e.token()), 200)).hasSize(2);

        // Los reportes de cada sede alimentan su cuenta
        exigir(post_("/api/v1/ventas/reportes-diarios", e.token(), Map.of("sedeId", norte, "fecha", "2026-12-03",
                "total", 100, "pagos", List.of(pago("YAPE", 100)))), 201);
        exigir(post_("/api/v1/ventas/reportes-diarios", e.token(), Map.of("sedeId", sede, "fecha", "2026-12-03",
                "total", 60, "pagos", List.of(pago("YAPE", 60)))), 201);
        assertThat(saldo(interbankNorte)).isEqualByComparingTo("100");
        assertThat(saldo(bcp)).isEqualByComparingTo("60");

        // Medios sin cuenta por sede
        medio("PLIN", "Plin");
        assertThat(sinCuenta(sede)).contains("PLIN", "TARJETA").doesNotContain("YAPE", "EFECTIVO", "A_CUENTA");

        // Quitar la asociación de la sede: Norte vuelve a usar la de la empresa
        asociar("YAPE", norte, null);
        exigir(post_("/api/v1/ventas/reportes-diarios", e.token(), Map.of("sedeId", norte, "fecha", "2026-12-04",
                "total", 10, "pagos", List.of(pago("YAPE", 10)))), 201);
        assertThat(saldo(bcp)).isEqualByComparingTo("70");
    }

    // ---------- 3.3 Ventas y cobros ----------

    @Test
    void ventasCobrosYAnulacionesMuevenLaCuenta() {
        String bcp = banco("BCP Tienda", 0, null);
        String bbva = banco("BBVA", 0, null);
        asociar("YAPE", null, bcp);
        medio("TRANSFERENCIA", "Transferencia");
        asociar("TRANSFERENCIA", null, bcp);
        medio("PLIN", "Plin");
        String p = producto("POLO", 1, 10000);
        String caja = caja("CAJA-1");
        String sesion = abrirOk(e.token(), caja, 100);

        // Venta pagada en parte con Yape: la caja solo recibe el efectivo
        Respuesta venta = vender(e.token(), p, 120, List.of(pago("EFECTIVO", 70), pago("YAPE", 50)), caja);
        assertThat(venta.estado()).as(venta.cuerpo().toString()).isEqualTo(201);
        assertThat(saldo(bcp)).isEqualByComparingTo("50");
        JsonNode ingreso = movimientosHoy(bcp).get(0);
        assertThat(ingreso.path("origen").asText()).isEqualTo("VENTA");
        assertThat(ingreso.path("referenciaId").asText()).isEqualTo(venta.texto("id"));
        assertThat(ingreso.path("naturaleza").asText()).isEqualTo("VENTA");
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("170");

        // Medio sin cuenta: ninguna cuenta cambia
        assertThat(vender(e.token(), p, 30, List.of(pago("PLIN", 30)), caja).estado()).isEqualTo(201);
        assertThat(saldo(bcp)).isEqualByComparingTo("50");
        assertThat(saldo(bbva)).isEqualByComparingTo("0");

        // La anulación revierte en la cuenta original aunque Yape ahora vaya al BBVA
        asociar("YAPE", null, bbva);
        exigir(post_("/api/v1/ventas/" + venta.texto("id") + "/anulacion", e.token(), Map.of("motivo", "Error")), 200);
        assertThat(saldo(bcp)).isEqualByComparingTo("0");
        assertThat(saldo(bbva)).isEqualByComparingTo("0");
        JsonNode movs = movimientosHoy(bcp);
        assertThat(movs).hasSize(2);
        assertThat(movs.findValuesAsText("origen")).contains("ANULACION_VENTA");

        // Cobro por transferencia
        String cliente = exigir(post_("/api/v1/clientes", e.token(), Map.of("tipoDocumento", "DNI",
                "numeroDocumento", "40112233", "nombre", "Rosa", "limiteCredito", 1000)), 201).path("id").asText();
        exigir(post_("/api/v1/ventas", e.token(), Map.of("clienteId", cliente, "cajaId", caja, "lineas",
                List.of(Map.of("productoId", p, "cantidad", 500)), "pagos", List.of(pago("A_CUENTA", 500)))), 201);
        JsonNode cobro = exigir(post_("/api/v1/cuentas-por-cobrar/cobros", e.token(), Map.of("clienteId", cliente,
                "medioPago", "TRANSFERENCIA", "monto", 300)), 201);
        assertThat(saldo(bcp)).isEqualByComparingTo("300");
        JsonNode delCobro = null;
        for (JsonNode m : movimientosHoy(bcp)) {
            if (m.path("origen").asText().equals("COBRO")) delCobro = m;
        }
        assertThat(delCobro).isNotNull();
        assertThat(delCobro.path("referenciaId").asText()).isEqualTo(cobro.path("id").asText());
        assertThat(delCobro.path("naturaleza").asText()).isEqualTo("COBRO");
        exigir(post_("/api/v1/cuentas-por-cobrar/cobros/" + cobro.path("id").asText() + "/anulacion", e.token(),
                Map.of("motivo", "Transferencia rechazada")), 200);
        assertThat(saldo(bcp)).isEqualByComparingTo("0");
    }

    // ---------- 3.4 Reporte diario ----------

    @Test
    void reporteDiarioAportaSoloLaDiferencia() {
        modoVentas("REPORTE_DIARIO");
        String bcp = banco("BCP Tienda", 0, "2026-12-01");
        asociar("YAPE", null, bcp);
        JsonNode r = exigir(post_("/api/v1/ventas/reportes-diarios", e.token(), Map.of("fecha", "2026-12-03",
                "total", 900, "pagos", List.of(pago("EFECTIVO", 306), pago("YAPE", 594)))), 201);
        String id = r.path("id").asText();
        assertThat(saldo(bcp)).isEqualByComparingTo("594");
        JsonNode m = movimientos(bcp, "2026-12-03", "2026-12-03").path("movimientos").get(0);
        assertThat(m.path("fecha").asText()).isEqualTo("2026-12-03");
        assertThat(m.path("referenciaId").asText()).isEqualTo(id);

        exigir(put_("/api/v1/ventas/reportes-diarios/" + id, e.token(), Map.of("total", 916,
                "pagos", List.of(pago("EFECTIVO", 306), pago("YAPE", 610)))), 200);
        assertThat(saldo(bcp)).isEqualByComparingTo("610");
        JsonNode movs = movimientos(bcp, "2026-12-03", "2026-12-03").path("movimientos");
        assertThat(movs).hasSize(2);
        assertThat(d(movs.get(1).path("monto"))).isEqualByComparingTo("16");

        exigir(put_("/api/v1/ventas/reportes-diarios/" + id, e.token(), Map.of("total", 886,
                "pagos", List.of(pago("EFECTIVO", 306), pago("YAPE", 580)))), 200);
        assertThat(saldo(bcp)).isEqualByComparingTo("580");
        movs = movimientos(bcp, "2026-12-03", "2026-12-03").path("movimientos");
        assertThat(movs).hasSize(3);
        assertThat(movs.get(2).path("tipo").asText()).isEqualTo("EGRESO");
        assertThat(d(movs.get(2).path("monto"))).isEqualByComparingTo("30");

        // El cierre de caja en REPORTE_DIARIO suma su Yape a la cuenta
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 100);
        exigir(cerrar(e.token(), sesion, Map.of("contado", 150, "declarados", Map.of("YAPE", 40))), 200);
        assertThat(saldo(bcp)).isEqualByComparingTo("620");
    }

    // ---------- 3.5 Liquidación de tarjeta ----------

    @Test
    void liquidacionDeTarjetaConAnulacionYConfirmacion() {
        String bcp = banco("BCP Tienda", 0, null);
        String pos = pos("POS Niubiz", 3.5, 2, bcp);
        asociar("TARJETA", null, pos);
        String p = producto("POLO", 1, 10000);
        String caja = caja("CAJA-1");
        abrirOk(e.token(), caja, 100);
        assertThat(vender(e.token(), p, 160, List.of(pago("TARJETA", 160)), caja).estado()).isEqualTo(201);
        Respuesta conTarjeta = vender(e.token(), p, 40, List.of(pago("TARJETA", 40)), caja);
        assertThat(conTarjeta.estado()).isEqualTo(201);

        JsonNode c = cuenta(pos);
        assertThat(d(c.path("saldo"))).isEqualByComparingTo("0");
        assertThat(d(c.path("porLiquidar"))).isEqualByComparingTo("200");
        JsonNode grupo = liquidaciones(pos).get(0);
        assertThat(grupo.path("fechaVenta").asText()).isEqualTo(hoy());
        assertThat(d(grupo.path("bruto"))).isEqualByComparingTo("200");
        assertThat(d(grupo.path("netoPropuesto"))).isEqualByComparingTo("193.00");
        assertThat(grupo.path("fechaEsperada").asText()).isEqualTo(Fechas.hoy().plusDays(2).toString());
        assertThat(grupo.path("vencida").asBoolean()).isFalse();

        // Grupo con anulación
        exigir(post_("/api/v1/ventas/" + conTarjeta.texto("id") + "/anulacion", e.token(),
                Map.of("motivo", "Devolución")), 200);
        grupo = liquidaciones(pos).get(0);
        assertThat(d(grupo.path("bruto"))).isEqualByComparingTo("160");
        assertThat(d(grupo.path("netoPropuesto"))).isEqualByComparingTo("154.40");

        // El POS no recibe movimientos manuales ni traslados
        Respuesta manual = post_(CUENTAS + "/" + pos + "/movimientos", e.token(), Map.of("tipo", "EGRESO",
                "categoria", "GASTO_MENOR", "monto", 10, "motivo", "x"));
        assertThat(manual.estado()).isEqualTo(422);
        assertThat(manual.codigo()).isEqualTo("MOVIMIENTO_NO_PERMITIDO");

        // Abono mayor que lo vendido
        String url = CUENTAS + "/liquidaciones/" + grupo.path("id").asText() + "/confirmacion";
        assertThat(post_(url, e.token(), Map.of("montoRecibido", 165, "fecha", hoy())).estado()).isEqualTo(400);
        // Abono con otra comisión
        JsonNode confirmada = exigir(post_(url, e.token(), Map.of("montoRecibido", 153.90, "fecha", hoy())), 200);
        assertThat(confirmada.path("estado").asText()).isEqualTo("CONFIRMADA");
        assertThat(d(confirmada.path("comision"))).isEqualByComparingTo("6.10");
        assertThat(d(cuenta(pos).path("porLiquidar"))).isEqualByComparingTo("0");
        assertThat(saldo(bcp)).isEqualByComparingTo("153.90");
        JsonNode movsPos = movimientos(pos, hoy(), hoy());
        assertThat(d(movsPos.path("egresosPorNaturaleza").path("GASTO_FINANCIERO"))).isEqualByComparingTo("6.10");
        assertThat(post_(url, e.token(), Map.of("montoRecibido", 153.90, "fecha", hoy())).estado()).isEqualTo(409);

        // Una venta posterior del mismo día abre un grupo nuevo
        assertThat(vender(e.token(), p, 20, List.of(pago("TARJETA", 20)), caja).estado()).isEqualTo(201);
        assertThat(d(cuenta(pos).path("porLiquidar"))).isEqualByComparingTo("20");

        // Abono atrasado: un grupo de hace 6 días aparece vencido
        sql(baseDe(e.id()), "UPDATE liquidacion_tarjeta SET fecha_venta = DATE '" + Fechas.hoy().minusDays(6)
                + "' WHERE estado = 'PENDIENTE'");
        JsonNode atrasado = exigir(get_(CUENTAS + "/liquidaciones?estado=PENDIENTE", e.token()), 200).get(0);
        assertThat(atrasado.path("vencida").asBoolean()).isTrue();
        assertThat(atrasado.path("fechaEsperada").asText()).isEqualTo(Fechas.hoy().minusDays(4).toString());
    }

    // ---------- 3.6 Traslados y retiros ----------

    @Test
    void trasladosYRetiroALaCaja() {
        String bcp = banco("BCP Tienda", 850, "2026-12-01");
        String interbank = exigir(registrarCuenta("nombre", "Interbank Norte", "tipo", "BANCO",
                "entidad", "INTERBANK"), 201).path("id").asText();
        JsonNode t = exigir(post_(CUENTAS + "/traslados", e.token(), Map.of("desdeId", bcp, "haciaId", interbank,
                "monto", 500, "motivo", "Pago de alquiler desde Interbank")), 201);
        assertThat(t.path("salida").path("naturaleza").asText()).isEqualTo("TRASLADO");
        assertThat(saldo(bcp)).isEqualByComparingTo("350");
        assertThat(saldo(interbank)).isEqualByComparingTo("500");

        Respuesta sinSaldo = post_(CUENTAS + "/traslados", e.token(), Map.of("desdeId", bcp, "haciaId", interbank,
                "monto", 900, "motivo", "x"));
        assertThat(sinSaldo.estado()).isEqualTo(422);
        assertThat(sinSaldo.codigo()).isEqualTo("SALDO_CUENTA_INSUFICIENTE");
        assertThat(sinSaldo.decimal("disponible")).isEqualByComparingTo("350");
        assertThat(post_(CUENTAS + "/traslados", e.token(), Map.of("desdeId", bcp, "haciaId", bcp,
                "monto", 10, "motivo", "x")).estado()).isEqualTo(400);

        // Retiro sin caja abierta
        assertThat(post_(CUENTAS + "/retiros", e.token(), Map.of("cuentaId", bcp, "monto", 200,
                "motivo", "Vuelto")).codigo()).isEqualTo("CAJA_NO_ABIERTA");
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 100);
        JsonNode retiro = exigir(post_(CUENTAS + "/retiros", e.token(), Map.of("cuentaId", bcp, "monto", 200,
                "motivo", "Vuelto")), 201);
        assertThat(retiro.path("sesionId").asText()).isEqualTo(sesion);
        assertThat(saldo(bcp)).isEqualByComparingTo("150");
        JsonNode s = sesion(e.token(), sesion);
        assertThat(d(s.path("esperado"))).isEqualByComparingTo("300");
        assertThat(s.path("movimientos").findValuesAsText("categoria")).contains("RETIRO_BANCO");
        assertThat(d(s.path("resumen").path("ingresosPorNaturaleza").path("TRASLADO"))).isEqualByComparingTo("200");
        assertThat(d(s.path("resumen").path("gastoNegocio"))).isEqualByComparingTo("0");
    }

    // ---------- 3.7 Movimientos manuales y ajuste ----------

    @Test
    void movimientosManualesAnulacionYAjuste() {
        String bcp = banco("BCP Tienda", 350, "2026-12-01");
        JsonNode luz = exigir(post_(CUENTAS + "/" + bcp + "/movimientos", e.token(), Map.of("tipo", "EGRESO",
                "categoria", "SERVICIOS", "monto", 85, "fecha", "2026-12-05", "motivo", "Luz de noviembre",
                "referencia", "Recibo 123")), 201);
        assertThat(luz.path("naturaleza").asText()).isEqualTo("GASTO");
        assertThat(saldo(bcp)).isEqualByComparingTo("265");

        Respuesta mayor = post_(CUENTAS + "/" + bcp + "/movimientos", e.token(), Map.of("tipo", "EGRESO",
                "categoria", "SERVICIOS", "monto", 400, "motivo", "Agua"));
        assertThat(mayor.codigo()).isEqualTo("SALDO_CUENTA_INSUFICIENTE");
        // Categorías de sistema no se usan a mano
        assertThat(post_(CUENTAS + "/" + bcp + "/movimientos", e.token(), Map.of("tipo", "EGRESO",
                "categoria", "COMISION_TARJETA", "monto", 4, "motivo", "x")).estado()).isEqualTo(400);
        // Fecha futura
        assertThat(post_(CUENTAS + "/" + bcp + "/movimientos", e.token(), Map.of("tipo", "INGRESO",
                "categoria", "APORTE_DUENO", "monto", 4, "motivo", "x", "fecha", Fechas.hoy().plusDays(1).toString()))
                .estado()).isEqualTo(400);

        // Anulación del movimiento manual
        String anular = CUENTAS + "/movimientos/" + luz.path("id").asText() + "/anulacion";
        assertThat(post_(anular, e.token(), Map.of()).estado()).isEqualTo(400);
        exigir(post_(anular, e.token(), Map.of("motivo", "Se pagó en efectivo")), 200);
        assertThat(saldo(bcp)).isEqualByComparingTo("350");
        assertThat(post_(anular, e.token(), Map.of("motivo", "Otra vez")).estado()).isEqualTo(409);

        // Ajuste al extracto
        exigir(post_(CUENTAS + "/" + bcp + "/movimientos", e.token(), Map.of("tipo", "INGRESO",
                "categoria", "APORTE_DUENO", "monto", 1500, "fecha", "2026-12-08", "motivo", "Aporte")), 201);
        assertThat(post_(CUENTAS + "/" + bcp + "/ajustes", e.token(), Map.of("saldo", 1842.50,
                "fecha", hoy())).estado()).isEqualTo(400);
        JsonNode ajuste = exigir(post_(CUENTAS + "/" + bcp + "/ajustes", e.token(), Map.of("saldo", 1842.50,
                "fecha", hoy(), "nota", "Cobro de mantenimiento")), 200);
        assertThat(d(ajuste.path("saldoCalculado"))).isEqualByComparingTo("1850");
        assertThat(d(ajuste.path("diferencia"))).isEqualByComparingTo("-7.50");
        assertThat(ajuste.path("movimiento").path("naturaleza").asText()).isEqualTo("AJUSTE");
        assertThat(saldo(bcp)).isEqualByComparingTo("1842.50");
        // Sin diferencia no registra nada
        JsonNode igual = exigir(post_(CUENTAS + "/" + bcp + "/ajustes", e.token(), Map.of("saldo", 1842.50,
                "fecha", hoy(), "nota", "Revisado")), 200);
        assertThat(igual.path("movimiento").isMissingNode() || igual.path("movimiento").isNull()).isTrue();
    }

    // ---------- 3.8 Consulta y posición ----------

    @Test
    void movimientosDelMesYPosicionDeDinero() {
        modoVentas("AMBOS");
        String bcp = banco("BCP Tienda", 1200, "2026-12-01");
        asociar("YAPE", null, bcp);
        exigir(post_("/api/v1/ventas/reportes-diarios", e.token(), Map.of("fecha", "2026-12-03",
                "total", 594, "pagos", List.of(pago("YAPE", 594)))), 201);
        exigir(post_(CUENTAS + "/" + bcp + "/movimientos", e.token(), Map.of("tipo", "EGRESO",
                "categoria", "SERVICIOS", "monto", 85, "fecha", "2026-12-05", "motivo", "Luz")), 201);
        JsonNode dic = movimientos(bcp, "2026-12-01", "2026-12-31");
        assertThat(d(dic.path("saldoInicial"))).isEqualByComparingTo("1200");
        assertThat(dic.path("movimientos")).hasSize(2);
        assertThat(d(dic.path("movimientos").get(0).path("saldo"))).isEqualByComparingTo("1794");
        assertThat(d(dic.path("movimientos").get(1).path("saldo"))).isEqualByComparingTo("1709");
        assertThat(d(dic.path("saldoFinal"))).isEqualByComparingTo("1709");
        assertThat(d(dic.path("ingresosPorNaturaleza").path("VENTA"))).isEqualByComparingTo("594");
        assertThat(d(dic.path("egresosPorNaturaleza").path("GASTO"))).isEqualByComparingTo("85");
        assertThat(dic.path("movimientos").get(0).path("usuarioId").asText()).isNotBlank();

        // Posición: sesión con 300 esperados, fondo con 800, banco con 1709 y POS con 160 por liquidar
        String pos = pos("POS Niubiz", 3.5, 2, bcp);
        asociar("TARJETA", null, pos);
        String p = producto("POLO", 1, 1000);
        String caja = caja("CAJA-1");
        abrirOk(e.token(), caja, 300);
        assertThat(vender(e.token(), p, 160, List.of(pago("TARJETA", 160)), caja).estado()).isEqualTo(201);
        String mercaderia = apartado("Mercadería", null, null);
        exigir(entradaFondo(null, 500), 201);
        exigir(entradaFondo(mercaderia, 300), 201);
        JsonNode posicion = exigir(get_(CUENTAS + "/posicion?sedeId=" + sede, e.token()), 200);
        assertThat(posicion.path("conCaja").asBoolean()).isTrue();
        assertThat(d(posicion.path("efectivoCaja"))).isEqualByComparingTo("300");
        assertThat(d(posicion.path("fondoGeneral"))).isEqualByComparingTo("500");
        assertThat(d(posicion.path("fondoApartados"))).isEqualByComparingTo("300");
        assertThat(d(posicion.path("totalCuentas"))).isEqualByComparingTo("1709");
        assertThat(d(posicion.path("porLiquidar"))).isEqualByComparingTo("160");
        assertThat(d(posicion.path("total"))).isEqualByComparingTo("2969");

        // Sin el módulo CAJA solo las cuentas
        modulo("CAJA", false);
        JsonNode soloCuentas = exigir(get_(CUENTAS + "/posicion", e.token()), 200);
        assertThat(soloCuentas.path("conCaja").asBoolean()).isFalse();
        assertThat(d(soloCuentas.path("total"))).isEqualByComparingTo("1869");
    }

    // ---------- 3.9 Módulo inactivo ----------

    @Test
    void sinFinanzasNadaMueveCuentas() {
        modoVentas("AMBOS");
        String bcp = banco("BCP Tienda", 0, null);
        asociar("YAPE", null, bcp);
        modulo("FINANZAS", false);
        assertThat(get_(CUENTAS, e.token()).estado()).isEqualTo(403);
        String p = producto("POLO", 1, 1000);
        String caja = caja("CAJA-1");
        String sesion = abrirOk(e.token(), caja, 100);
        assertThat(vender(e.token(), p, 50, List.of(pago("YAPE", 50)), caja).estado()).isEqualTo(201);
        exigir(post_("/api/v1/ventas/reportes-diarios", e.token(), Map.of("fecha", "2026-12-03",
                "total", 40, "pagos", List.of(pago("YAPE", 40)))), 201);
        // El depósito no pide cuenta y conserva el banco escrito
        Respuesta deposito = movimiento(e.token(), sesion, "EGRESO", "DEPOSITO_BANCO", 50, "Depósito", null);
        assertThat(deposito.estado()).as(deposito.cuerpo().toString()).isEqualTo(201);

        // Al activar, lo anterior no genera movimientos
        modulo("FINANZAS", true);
        assertThat(saldo(bcp)).isEqualByComparingTo("0");
        assertThat(movimientos(bcp, "2020-01-01", hoy()).path("movimientos")).isEmpty();
        assertThat(vender(e.token(), p, 30, List.of(pago("YAPE", 30)), caja).estado()).isEqualTo(201);
        assertThat(saldo(bcp)).isEqualByComparingTo("30");
    }

    // ---------- 4.1 y 4.2 Depósitos ----------

    @Test
    void depositosDesdeLaCajaYElFondo() {
        String bcp = banco("BCP Tienda", 0, null);
        String pos = pos("POS Niubiz", 3.5, 2, bcp);
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 500);

        Respuesta sinCuenta = movimiento(e.token(), sesion, "EGRESO", "DEPOSITO_BANCO", 300, "Depósito", null);
        assertThat(sinCuenta.estado()).isEqualTo(400);
        assertThat(sinCuenta.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("cuentaId");
        Respuesta deposito = post_("/api/v1/cajas/sesiones/" + sesion + "/movimientos", e.token(), Map.of(
                "tipo", "EGRESO", "categoria", "DEPOSITO_BANCO", "monto", 300, "motivo", "Depósito del día",
                "cuentaId", bcp));
        assertThat(deposito.estado()).as(deposito.cuerpo().toString()).isEqualTo(201);
        assertThat(deposito.texto("cuentaId")).isEqualTo(bcp);
        assertThat(saldo(bcp)).isEqualByComparingTo("300");
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("200");
        JsonNode m = movimientosHoy(bcp).get(0);
        assertThat(m.path("naturaleza").asText()).isEqualTo("TRASLADO");
        assertThat(m.path("referenciaId").asText()).isEqualTo(deposito.texto("id"));

        // Fondo: depósito de lo guardado con el banco tomado de la cuenta
        exigir(entradaFondo(null, 2500), 201);
        Respuesta aPos = post_("/api/v1/fondo-guardado/salidas", e.token(), Map.of("categoria", "DEPOSITO_BANCO",
                "monto", 100, "responsable", "Melany", "numeroOperacion", "0099", "motivo", "x", "cuentaId", pos));
        assertThat(aPos.estado()).isEqualTo(400);
        assertThat(post_("/api/v1/fondo-guardado/salidas", e.token(), Map.of("categoria", "DEPOSITO_BANCO",
                "monto", 100, "responsable", "Melany", "numeroOperacion", "0099", "motivo", "x")).estado())
                .isEqualTo(400);
        Respuesta fondo = post_("/api/v1/fondo-guardado/salidas", e.token(), Map.of("categoria", "DEPOSITO_BANCO",
                "monto", 2000, "responsable", "Melany", "numeroOperacion", "00123456", "motivo", "Depósito",
                "cuentaId", bcp));
        assertThat(fondo.estado()).as(fondo.cuerpo().toString()).isEqualTo(201);
        assertThat(fondo.texto("naturaleza")).isEqualTo("TRASLADO");
        assertThat(fondo.texto("banco")).isNotBlank();
        assertThat(saldo(bcp)).isEqualByComparingTo("2300");
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("500");
    }
}
