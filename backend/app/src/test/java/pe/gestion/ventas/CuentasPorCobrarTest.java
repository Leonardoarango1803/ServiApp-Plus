package pe.gestion.ventas;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.soporte.EsquemaAnterior;
import pe.gestion.caja.PruebaCaja;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.plataforma.empresas.MigradorEmpresas;

/** Cambio cuentas-por-cobrar: documentos, límite de crédito, cobros, anulaciones, estado de cuenta y antigüedad. */
class CuentasPorCobrarTest extends PruebaCaja {

    @Autowired
    MigradorEmpresas migrador;

    @Autowired
    JdbcTemplate jdbcControl;

    String producto;

    @BeforeEach
    void prepararProducto() {
        // Precio 1.00: la cantidad vendida es el total de la venta
        producto = producto("UNI", 1, 100000);
    }

    // ---------- Utilidades ----------

    private String cliente(String dni, Object limite) {
        Map<String, Object> c = new HashMap<>(Map.of("tipoDocumento", "DNI", "numeroDocumento", dni,
                "nombre", "Cliente " + dni));
        if (limite != null) c.put("limiteCredito", limite);
        Respuesta r = post_("/api/v1/clientes", e.token(), c);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.texto("id");
    }

    private Respuesta venta(String token, String cliente, Object efectivo, Object aCuenta) {
        BigDecimal total = new BigDecimal(efectivo.toString()).add(new BigDecimal(aCuenta.toString()));
        List<Map<String, Object>> pagos = new ArrayList<>();
        if (new BigDecimal(efectivo.toString()).signum() > 0) pagos.add(pago("EFECTIVO", efectivo));
        if (new BigDecimal(aCuenta.toString()).signum() > 0) pagos.add(pago("A_CUENTA", aCuenta));
        Map<String, Object> s = new HashMap<>(Map.of("lineas", List.of(Map.of("productoId", producto,
                "cantidad", total)), "pagos", pagos));
        if (cliente != null) s.put("clienteId", cliente);
        return post_("/api/v1/ventas", token, s);
    }

    private String ventaOk(String cliente, Object efectivo, Object aCuenta) {
        Respuesta r = venta(e.token(), cliente, efectivo, aCuenta);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.texto("id");
    }

    private JsonNode documentos(String cliente) {
        return get_("/api/v1/cuentas-por-cobrar/documentos?clienteId=" + cliente, e.token()).cuerpo();
    }

    private JsonNode documentoDe(String cliente, String venta) {
        for (JsonNode d : documentos(cliente)) {
            if (d.path("ventaId").asText().equals(venta)) return d;
        }
        return null;
    }

    private BigDecimal saldo(String cliente) {
        return d(get_("/api/v1/clientes/" + cliente, e.token()).cuerpo().path("saldo"));
    }

    private Respuesta cobro(String token, String cliente, String medio, Object monto, List<String> documentos) {
        Map<String, Object> c = new HashMap<>(Map.of("clienteId", cliente, "medioPago", medio, "monto", monto));
        if (documentos != null) c.put("documentos", documentos);
        return post_("/api/v1/cuentas-por-cobrar/cobros", token, c);
    }

    private String cobroOk(String cliente, String medio, Object monto, List<String> documentos) {
        Respuesta r = cobro(e.token(), cliente, medio, monto, documentos);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.texto("id");
    }

    private void fijarDocumento(String venta, LocalDate emision, LocalDate vencimiento) {
        sql(baseDe(e.id()), "UPDATE cuenta_cobrar SET emision = DATE '" + emision + "', vencimiento = DATE '"
                + vencimiento + "' WHERE venta_id = '" + venta + "'");
    }

    /** El saldo del cliente es la suma de los saldos de sus documentos no anulados. */
    private void verificarInvariante(String cliente) {
        BigDecimal suma = BigDecimal.ZERO;
        for (JsonNode d : documentos(cliente)) {
            if (!d.path("estado").asText().equals("ANULADA")) suma = suma.add(d(d.path("saldo")));
        }
        assertThat(saldo(cliente)).isEqualByComparingTo(suma);
    }

    // ---------- 1. Catálogo y resincronización ----------

    @Test
    void controlConPermisosYPlazoDeCredito() {
        assertThat(jdbcControl.queryForList("SELECT permiso FROM plataforma.modulo_permiso WHERE modulo = 'VENTAS'",
                String.class)).contains("VENTAS:COBRAR", "VENTAS:CUENTAS");
        assertThat(jdbcControl.queryForObject("SELECT valor FROM plataforma.parametro_global "
                + "WHERE codigo = 'PLAZO_CREDITO_DIAS'", String.class)).isEqualTo("30");
        assertThat(get_("/api/v1/auth/sesiones/actual", e.token()).cuerpo().path("permisos").toString())
                .contains("VENTAS:COBRAR", "VENTAS:CUENTAS");
    }

    @Test
    void empresaExistenteRecibeDocumentosYPermisosAlMigrar() {
        String cliente = cliente("41000001", null);
        String venta = ventaOk(cliente, 0, 80);
        String anulada = ventaOk(cliente, 0, 25);
        assertThat(post_("/api/v1/ventas/" + anulada + "/anulacion", e.token(), Map.of("motivo", "Error"))
                .estado()).isEqualTo(200);
        String base = baseDe(e.id());
        // Simula una empresa anterior al cambio: sin cobranza, con saldo acumulado a mano y sin los permisos nuevos.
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
        sql(base, EsquemaAnterior.SIN_COMPRAS);
        sql(base, EsquemaAnterior.SIN_PLANILLA);
        sql(base, """
                DROP TABLE cobro_aplicacion, cobro, cuenta_cobrar;
                ALTER TABLE cliente DROP COLUMN limite_credito;
                DELETE FROM flyway_schema_history WHERE version = '1.11';
                UPDATE cliente SET saldo = 999;
                DELETE FROM rol_permiso WHERE permiso IN ('VENTAS:COBRAR', 'VENTAS:CUENTAS');
                """);

        assertThat(migrador.migrar(e.id(), base)).isEqualTo(EsquemaAnterior.ULTIMA);

        JsonNode doc = documentoDe(cliente, venta);
        assertThat(doc).isNotNull();
        assertThat(d(doc.path("saldo"))).isEqualByComparingTo("80");
        assertThat(doc.path("estado").asText()).isEqualTo("PENDIENTE");
        assertThat(documentoDe(cliente, anulada)).isNull();
        assertThat(saldo(cliente)).isEqualByComparingTo("80");
        // El Administrador recibe los permisos nuevos de VENTAS (el token se emite con los permisos actuales)
        String token = tokenEmpresa(e.adminCorreo(), CLAVE, e.id());
        assertThat(get_("/api/v1/auth/sesiones/actual", token).cuerpo().path("permisos").toString()).contains("VENTAS:COBRAR");
    }

    // ---------- 2. Documentos y cambios en ventas ----------

    @Test
    void ventaParcialmenteACuentaSinPagoACuentaYConCliente() {
        String cliente = cliente("41000002", null);
        String venta = ventaOk(cliente, 20, 100);
        JsonNode doc = documentoDe(cliente, venta);
        LocalDate hoy = Fechas.hoy();
        assertThat(d(doc.path("monto"))).isEqualByComparingTo("100");
        assertThat(d(doc.path("saldo"))).isEqualByComparingTo("100");
        assertThat(doc.path("emision").asText()).isEqualTo(hoy.toString());
        assertThat(doc.path("vencimiento").asText()).isEqualTo(hoy.plusDays(30).toString());
        assertThat(saldo(cliente)).isEqualByComparingTo("100");

        ventaOk(cliente, 50, 0);
        assertThat(documentos(cliente)).hasSize(1);

        String otro = cliente("41000003", null);
        String venta80 = ventaOk(otro, 0, 80);
        assertThat(d(documentoDe(otro, venta80).path("monto"))).isEqualByComparingTo("80");
        assertThat(saldo(otro)).isEqualByComparingTo("80");

        // El plazo se toma de PLAZO_CREDITO_DIAS
        assertThat(put_("/api/v1/parametros/PLAZO_CREDITO_DIAS", e.token(), Map.of("valor", "15")).estado())
                .isEqualTo(200);
        String venta15 = ventaOk(otro, 0, 10);
        assertThat(documentoDe(otro, venta15).path("vencimiento").asText()).isEqualTo(hoy.plusDays(15).toString());

        Respuesta sinCliente = venta(e.token(), null, 0, 10);
        assertThat(sinCliente.codigo()).isEqualTo("CLIENTE_OBLIGATORIO");
    }

    @Test
    void limiteDeCredito() {
        String cliente = cliente("41000004", 500);
        assertThat(get_("/api/v1/clientes/" + cliente, e.token()).decimal("limiteCredito")).isEqualByComparingTo("500");
        ventaOk(cliente, 0, 450);

        Respuesta excede = venta(e.token(), cliente, 0, 80);
        assertThat(excede.estado()).isEqualTo(422);
        assertThat(excede.codigo()).isEqualTo("LIMITE_CREDITO");
        assertThat(excede.decimal("disponible")).isEqualByComparingTo("50");
        assertThat(saldo(cliente)).isEqualByComparingTo("450");
        assertThat(documentos(cliente)).hasSize(1);

        ventaOk(cliente, 0, 50);
        assertThat(saldo(cliente)).isEqualByComparingTo("500");

        // Sin límite no se controla; el límite se edita y se quita
        Respuesta edicion = put_("/api/v1/clientes/" + cliente, e.token(), Map.of("limiteCredito", 600));
        assertThat(edicion.decimal("limiteCredito")).isEqualByComparingTo("600");
        assertThat(venta(e.token(), cliente, 0, 150).codigo()).isEqualTo("LIMITE_CREDITO");
        Respuesta sinLimite = put_("/api/v1/clientes/" + cliente, e.token(), Map.of("quitarLimiteCredito", true));
        assertThat(sinLimite.cuerpo().hasNonNull("limiteCredito")).isFalse();
        ventaOk(cliente, 0, 150);
        assertThat(saldo(cliente)).isEqualByComparingTo("650");
        assertThat(post_("/api/v1/clientes", e.token(), Map.of("tipoDocumento", "DNI", "numeroDocumento", "41000099",
                "nombre", "X", "limiteCredito", -1)).estado()).isEqualTo(400);
    }

    @Test
    void recalculoDeSaldosCorrigeUnSaldoAlteradoAMano() {
        String cliente = cliente("41000005", null);
        ventaOk(cliente, 0, 70);
        sql(baseDe(e.id()), "UPDATE cliente SET saldo = 5 WHERE id = '" + cliente + "'");
        assertThat(saldo(cliente)).isEqualByComparingTo("5");

        Respuesta r = post_("/api/v1/plataforma/empresas/" + e.id() + "/recalculo-saldos", tokenOperador(), Map.of());
        assertThat(r.estado()).isEqualTo(200);
        assertThat(r.cuerpo().path("clientesCorregidos").asInt()).isEqualTo(1);
        assertThat(saldo(cliente)).isEqualByComparingTo("70");
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/recalculo-saldos", e.token(), Map.of()).estado())
                .isEqualTo(403);
    }

    @Test
    void anulacionDeVentaACuentaConYSinCobros() {
        String cliente = cliente("41000006", null);
        String sinCobros = ventaOk(cliente, 0, 80);
        Respuesta a = post_("/api/v1/ventas/" + sinCobros + "/anulacion", e.token(), Map.of("motivo", "Devolución"));
        assertThat(a.estado()).isEqualTo(200);
        assertThat(a.texto("estado")).isEqualTo("ANULADA");
        assertThat(documentoDe(cliente, sinCobros).path("estado").asText()).isEqualTo("ANULADA");
        assertThat(saldo(cliente)).isEqualByComparingTo("0");

        String conCobros = ventaOk(cliente, 0, 100);
        String cobro = cobroOk(cliente, "YAPE", 30, null);
        Respuesta rechazada = post_("/api/v1/ventas/" + conCobros + "/anulacion", e.token(), Map.of("motivo", "X"));
        assertThat(rechazada.estado()).isEqualTo(422);
        assertThat(rechazada.codigo()).isEqualTo("VENTA_CON_COBROS");
        assertThat(rechazada.cuerpo().path("cobros").get(0).asText()).isEqualTo(cobro);
        assertThat(get_("/api/v1/ventas/" + conCobros, e.token()).texto("estado")).isEqualTo("CONFIRMADA");

        // Anulado el cobro, la venta ya se puede anular
        assertThat(post_("/api/v1/cuentas-por-cobrar/cobros/" + cobro + "/anulacion", e.token(),
                Map.of("motivo", "Se cobró por error")).estado()).isEqualTo(200);
        assertThat(post_("/api/v1/ventas/" + conCobros + "/anulacion", e.token(), Map.of("motivo", "X")).estado())
                .isEqualTo(200);
        assertThat(saldo(cliente)).isEqualByComparingTo("0");
        verificarInvariante(cliente);
    }

    // ---------- 3. Cobros y consultas ----------

    @Test
    void cobroALosMasAntiguosYAUnDocumentoElegido() {
        String cliente = cliente("41000007", null);
        String v1 = ventaOk(cliente, 0, 100);
        String v2 = ventaOk(cliente, 0, 50);
        LocalDate hoy = Fechas.hoy();
        fijarDocumento(v1, hoy.minusDays(10), hoy.plusDays(20));
        fijarDocumento(v2, hoy.minusDays(1), hoy.plusDays(29));

        Respuesta r = cobro(e.token(), cliente, "EFECTIVO", 120, null);
        assertThat(r.estado()).isEqualTo(201);
        assertThat(r.texto("estado")).isEqualTo("VIGENTE");
        assertThat(r.cuerpo().path("aplicaciones")).hasSize(2);
        assertThat(documentoDe(cliente, v1).path("estado").asText()).isEqualTo("PAGADA");
        assertThat(d(documentoDe(cliente, v2).path("saldo"))).isEqualByComparingTo("30");
        assertThat(saldo(cliente)).isEqualByComparingTo("30");

        String otro = cliente("41000008", null);
        String a1 = ventaOk(otro, 0, 100);
        String a2 = ventaOk(otro, 0, 50);
        String doc2 = documentoDe(otro, a2).path("id").asText();
        Respuesta elegido = cobro(e.token(), otro, "YAPE", 50, List.of(doc2));
        assertThat(elegido.estado()).isEqualTo(201);
        assertThat(documentoDe(otro, a2).path("estado").asText()).isEqualTo("PAGADA");
        assertThat(d(documentoDe(otro, a1).path("saldo"))).isEqualByComparingTo("100");
        verificarInvariante(cliente);
        verificarInvariante(otro);
    }

    @Test
    void cobrosRechazadosEIdempotencia() {
        String cliente = cliente("41000009", null);
        ventaOk(cliente, 0, 100);
        ventaOk(cliente, 0, 50);

        Respuesta mayor = cobro(e.token(), cliente, "EFECTIVO", 200, null);
        assertThat(mayor.estado()).isEqualTo(422);
        assertThat(mayor.codigo()).isEqualTo("COBRO_EXCEDE_DEUDA");
        assertThat(mayor.decimal("deuda")).isEqualByComparingTo("150");

        Respuesta aCuenta = cobro(e.token(), cliente, "A_CUENTA", 10, null);
        assertThat(aCuenta.estado()).isEqualTo(400);
        assertThat(aCuenta.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("medioPago");
        assertThat(cobro(e.token(), cliente, "EFECTIVO", 0, null).estado()).isEqualTo(400);

        String sinPermiso = usuario("Vendedor", java.util.Set.of("VENTAS:VER", "VENTAS:CREAR"));
        assertThat(cobro(sinPermiso, cliente, "EFECTIVO", 10, null).estado()).isEqualTo(403);
        assertThat(get_("/api/v1/cuentas-por-cobrar/antiguedad", sinPermiso).estado()).isEqualTo(403);

        Map<String, Object> datos = Map.of("clienteId", cliente, "medioPago", "YAPE", "monto", 40);
        Respuesta primero = ejecutarConClave(datos, "cobro-1");
        Respuesta repetido = ejecutarConClave(datos, "cobro-1");
        assertThat(primero.estado()).isEqualTo(201);
        assertThat(repetido.estado()).isEqualTo(200);
        assertThat(repetido.texto("id")).isEqualTo(primero.texto("id"));
        assertThat(saldo(cliente)).isEqualByComparingTo("110");
    }

    private Respuesta ejecutarConClave(Map<String, Object> datos, String clave) {
        try {
            var r = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                            .post("/api/v1/cuentas-por-cobrar/cobros")
                            .header("Authorization", "Bearer " + e.token())
                            .header("Idempotency-Key", clave)
                            .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                            .content(mapper.writeValueAsString(datos)))
                    .andReturn().getResponse();
            return new Respuesta(r.getStatus(), mapper.readTree(r.getContentAsString()));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Test
    void cobroEnEfectivoConCajaYAnulacion() {
        String cliente = cliente("41000010", null);
        String v1 = ventaOk(cliente, 0, 100);
        String v2 = ventaOk(cliente, 0, 50);
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 0);

        Respuesta r = cobro(e.token(), cliente, "EFECTIVO", 40, null);
        assertThat(r.estado()).isEqualTo(201);
        JsonNode mov = sesion(e.token(), sesion).path("movimientos").get(0);
        assertThat(mov.path("tipo").asText()).isEqualTo("INGRESO");
        assertThat(mov.path("origen").asText()).isEqualTo("COBRO");
        assertThat(d(mov.path("monto"))).isEqualByComparingTo("40");
        assertThat(mov.path("referenciaId").asText()).isEqualTo(r.texto("id"));

        String cobro = cobroOk(cliente, "EFECTIVO", 80, null);
        assertThat(documentoDe(cliente, v1).path("estado").asText()).isEqualTo("PAGADA");
        assertThat(d(documentoDe(cliente, v2).path("saldo"))).isEqualByComparingTo("30");
        assertThat(saldo(cliente)).isEqualByComparingTo("30");

        Respuesta anulado = post_("/api/v1/cuentas-por-cobrar/cobros/" + cobro + "/anulacion", e.token(),
                Map.of("motivo", "Billete falso"));
        assertThat(anulado.estado()).isEqualTo(200);
        assertThat(anulado.texto("estado")).isEqualTo("ANULADO");
        assertThat(anulado.texto("motivoAnulacion")).isEqualTo("Billete falso");
        assertThat(d(documentoDe(cliente, v1).path("saldo"))).isEqualByComparingTo("60");
        assertThat(documentoDe(cliente, v1).path("estado").asText()).isEqualTo("PENDIENTE");
        assertThat(d(documentoDe(cliente, v2).path("saldo"))).isEqualByComparingTo("50");
        assertThat(saldo(cliente)).isEqualByComparingTo("110");
        JsonNode egreso = sesion(e.token(), sesion).path("movimientos").get(2);
        assertThat(egreso.path("origen").asText()).isEqualTo("ANULACION_COBRO");
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("40");

        Respuesta otraVez = post_("/api/v1/cuentas-por-cobrar/cobros/" + cobro + "/anulacion", e.token(),
                Map.of("motivo", "Otra vez"));
        assertThat(otraVez.estado()).isEqualTo(409);
        assertThat(post_("/api/v1/cuentas-por-cobrar/cobros/" + cobro + "/anulacion", e.token(), Map.of()).estado())
                .isEqualTo(400);
        verificarInvariante(cliente);
    }

    @Test
    void enReporteDiarioElCobroNoSeSumaALasVentasDelCierre() {
        String cliente = cliente("41000011", null);
        ventaOk(cliente, 0, 100);
        modoVentas("REPORTE_DIARIO");
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 0);
        assertThat(cobro(e.token(), cliente, "EFECTIVO", 40, null).estado()).isEqualTo(201);
        Respuesta cierre = cerrar(e.token(), sesion, Map.of("contado", 140));
        assertThat(cierre.estado()).as(cierre.cuerpo().toString()).isEqualTo(200);
        assertThat(cierre.decimal("ventasEfectivoCalculadas")).isEqualByComparingTo("100");
    }

    @Test
    void estadoDeCuentaDelMesEInvariante() {
        String cliente = cliente("41000012", null);
        LocalDate hoy = Fechas.hoy();
        LocalDate inicioMes = hoy.withDayOfMonth(1);
        String anterior = ventaOk(cliente, 0, 70);
        fijarDocumento(anterior, inicioMes.minusDays(5), inicioMes.plusDays(25));
        String v1 = ventaOk(cliente, 0, 100);
        String v2 = ventaOk(cliente, 0, 50);
        String cobro = cobroOk(cliente, "EFECTIVO", 120, null);
        String anulado = cobroOk(cliente, "YAPE", 10, null);
        post_("/api/v1/cuentas-por-cobrar/cobros/" + anulado + "/anulacion", e.token(), Map.of("motivo", "Error"));

        JsonNode ec = get_("/api/v1/cuentas-por-cobrar/clientes/" + cliente + "/estado-cuenta?desde=" + inicioMes
                + "&hasta=" + hoy, e.token()).cuerpo();
        assertThat(d(ec.path("saldoInicial"))).isEqualByComparingTo("70");
        JsonNode movs = ec.path("movimientos");
        assertThat(movs).hasSize(4);
        assertThat(movs.get(0).path("id").asText()).isEqualTo(documentoDe(cliente, v1).path("id").asText());
        assertThat(movs.get(1).path("id").asText()).isEqualTo(documentoDe(cliente, v2).path("id").asText());
        assertThat(movs.get(2).path("id").asText()).isEqualTo(cobro);
        assertThat(movs.get(2).path("tipo").asText()).isEqualTo("COBRO");
        assertThat(movs.get(3).path("anulado").asBoolean()).isTrue();
        assertThat(d(ec.path("cargos"))).isEqualByComparingTo("150");
        assertThat(d(ec.path("abonos"))).isEqualByComparingTo("120");
        assertThat(d(ec.path("saldoFinal"))).isEqualByComparingTo("100");
        assertThat(d(ec.path("saldoActual"))).isEqualByComparingTo("100");
        assertThat(ec.path("pendientes")).hasSize(2);
        verificarInvariante(cliente);
    }

    @Test
    void antiguedadDeLaDeudaYLimitesDeTramo() {
        String cliente = cliente("41000013", null);
        String vencida = ventaOk(cliente, 0, 100);
        String porVencer = ventaOk(cliente, 0, 30);
        fijarDocumento(vencida, LocalDate.parse("2026-03-01"), LocalDate.parse("2026-03-31"));
        fijarDocumento(porVencer, LocalDate.parse("2026-05-21"), LocalDate.parse("2026-06-20"));
        JsonNode r = get_("/api/v1/cuentas-por-cobrar/antiguedad?corte=2026-06-15", e.token()).cuerpo();
        JsonNode t = r.path("clientes").get(0).path("tramos");
        assertThat(d(t.path("de61a90"))).isEqualByComparingTo("100");
        assertThat(d(t.path("porVencer"))).isEqualByComparingTo("30");
        assertThat(d(t.path("total"))).isEqualByComparingTo("130");
        assertThat(d(r.path("totales").path("total"))).isEqualByComparingTo("130");

        // Límites de cada tramo sobre el documento que vence el 2026-03-31
        LocalDate venc = LocalDate.parse("2026-03-31");
        Map<Integer, String> tramo = Map.of(0, "porVencer", 1, "de1a30", 30, "de1a30", 31, "de31a60",
                90, "de61a90", 91, "masDe90");
        tramo.forEach((dias, campo) -> {
            JsonNode x = get_("/api/v1/cuentas-por-cobrar/antiguedad?corte=" + venc.plusDays(dias), e.token())
                    .cuerpo().path("clientes").get(0).path("tramos");
            assertThat(d(x.path(campo))).as(dias + " días").isGreaterThanOrEqualTo(new BigDecimal("100"));
        });

        // Paginación por cliente
        String otro = cliente("41000014", null);
        ventaOk(otro, 0, 10);
        JsonNode p0 = get_("/api/v1/cuentas-por-cobrar/antiguedad?pagina=0&tamano=1", e.token()).cuerpo();
        assertThat(p0.path("totalClientes").asInt()).isEqualTo(2);
        assertThat(p0.path("clientes")).hasSize(1);
        assertThat(d(p0.path("totales").path("total"))).isEqualByComparingTo("140");
    }

    // ---------- 4. Extremo a extremo ----------

    @Test
    void ventaCobroAnulacionYCierreDeCaja() {
        String cliente = cliente("41000015", null);
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 50);
        String venta = ventaOk(cliente, 30, 90);
        String cobro = cobroOk(cliente, "EFECTIVO", 40, null);
        assertThat(post_("/api/v1/cuentas-por-cobrar/cobros/" + cobro + "/anulacion", e.token(),
                Map.of("motivo", "Devuelto al cliente")).estado()).isEqualTo(200);
        String cobro2 = cobroOk(cliente, "EFECTIVO", 25, null);

        // 50 de fondo + 30 de la venta + 40 del cobro − 40 de su anulación + 25 del segundo cobro
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("105");
        Respuesta cierre = cerrar(e.token(), sesion, Map.of("contado", 105));
        assertThat(cierre.estado()).isEqualTo(200);
        assertThat(cierre.decimal("diferencia")).isEqualByComparingTo("0");

        assertThat(saldo(cliente)).isEqualByComparingTo("65");
        JsonNode ec = get_("/api/v1/cuentas-por-cobrar/clientes/" + cliente + "/estado-cuenta", e.token()).cuerpo();
        assertThat(d(ec.path("saldoFinal"))).isEqualByComparingTo("65");
        assertThat(ec.path("movimientos")).hasSize(3);
        assertThat(documentoDe(cliente, venta).path("saldo").decimalValue()).isEqualByComparingTo("65");

        EmpresaPrueba otra = nuevaEmpresa();
        assertThat(get_("/api/v1/cuentas-por-cobrar/cobros/" + cobro2, otra.token()).estado()).isEqualTo(404);
        assertThat(get_("/api/v1/cuentas-por-cobrar/clientes/" + cliente + "/estado-cuenta", otra.token()).estado())
                .isEqualTo(404);
        assertThat(get_("/api/v1/cuentas-por-cobrar/antiguedad", otra.token()).cuerpo().path("clientes")).isEmpty();
    }
}
