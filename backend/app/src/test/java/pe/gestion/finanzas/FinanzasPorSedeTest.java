package pe.gestion.finanzas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Cambio limitar-finanzas-por-sede (issue #13): un usuario limitado a NORTE no ve ni cambia cuentas, préstamos, gastos
 * fijos ni alquileres de CENTRO, no mueve dinero de sus cuentas ni configura lo que es de toda la empresa.
 */
class FinanzasPorSedeTest extends PruebaGastosAlquileres {

    private String norte;
    private String delNorte;
    private String bancoCentro;
    private String bancoNorte;
    private String bancoEmpresa;

    private JsonNode bien(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isBetween(200, 299);
        return r.cuerpo();
    }

    private String crear(String url, Map<String, ?> cuerpo) {
        return bien(post_(url, e.token(), cuerpo)).path("id").asText();
    }

    private static void exigirTodas(Map<String, Supplier<Respuesta>> casos, int estado, String codigo) {
        List<String> fallas = new ArrayList<>();
        casos.forEach((nombre, caso) -> {
            Respuesta r = caso.get();
            if (r.estado() != estado || codigo != null && !codigo.equals(r.codigo())) {
                fallas.add(nombre + ": " + r.estado() + " " + r.cuerpo());
            }
        });
        assertThat(fallas).isEmpty();
    }

    private static void prohibidas(Map<String, Supplier<Respuesta>> casos) {
        exigirTodas(casos, 403, "SEDE_NO_PERMITIDA");
    }

    private static void noExisten(Map<String, Supplier<Respuesta>> casos) {
        exigirTodas(casos, 404, null);
    }

    private String usuarioDe(String nombre, String... sedes) {
        Set<String> permisos = new HashSet<>();
        get_("/api/v1/auth/sesiones/actual", e.token()).cuerpo().path("permisos").forEach(p -> permisos.add(p.asText()));
        permisos.remove("CONFIGURACION:TODAS_LAS_SEDES");
        String rol = crear("/api/v1/roles", Map.of("nombre", "Rol " + nombre, "permisos", permisos));
        String correo = nombre + e.ruc() + "@empresa.test";
        String id = bien(invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", nombre, "claveTemporal", CLAVE,
                "roles", Set.of(rol)))).path("id").asText();
        bien(put_("/api/v1/usuarios/" + id + "/sedes", e.token(), Map.of("sedeIds", List.of(sedes),
                "sedePorDefectoId", sedes[0])));
        return tokenEmpresa(correo, CLAVE, e.id());
    }

    private Respuesta conClave(String ruta, String token, String clave, Map<String, Object> datos) {
        return ejecutar(post(ruta).header("Idempotency-Key", clave), token, datos);
    }

    private static Map<String, Object> datosCuenta(String nombre, String sedeId) {
        return mapa("nombre", nombre, "tipo", "BANCO", "entidad", "BCP", "sedeId", sedeId, "saldoInicial", 1000,
                "fechaSaldo", mes(-3) + "-01");
    }

    private static Map<String, Object> datosPrestamo(String sedeId, Object capital) {
        return mapa("direccion", "RECIBIDO", "contraparte", "Banco", "capital", capital, "modalidad", "MONTO_FIJO",
                "totalDevolver", capital, "numeroCuotas", 2, "frecuencia", "MENSUAL", "primerVencimiento",
                hoy().toString(), "fechaDesembolso", hoy().toString(), "destino", "EXTERNO", "sedeId", sedeId);
    }

    private static Map<String, Object> datosGasto(String nombre, String sedeId) {
        return mapa("nombre", nombre, "categoria", "SERVICIOS", "frecuencia", "MENSUAL", "dia", 1, "mesInicio",
                mes(0), "forma", "FIJO", "monto", 100, "sedeId", sedeId);
    }

    private static Map<String, Object> datosContrato(String direccion, String sedeId, Object... extra) {
        Map<String, Object> d = mapa("direccion", direccion, "contraparte", "Rosa Huamán", "espacio", "Stand",
                "inicio", mes(0) + "-01", "diaPago", 1, "renta", 300, "sedeId", sedeId);
        d.putAll(mapa(extra));
        return d;
    }

    private static Map<String, Object> externo(Object monto) {
        return mapa("monto", monto, "origen", "EXTERNO", "medio", "Yape");
    }

    private static Map<String, Object> desde(String cuenta, Object monto) {
        return mapa("monto", monto, "origen", "CUENTA", "cuentaId", cuenta);
    }

    @BeforeEach
    void prepararSedes() {
        bien(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "PRO")));
        norte = crear("/api/v1/sedes", Map.of("codigo", "NORTE", "nombre", "Norte"));
        delNorte = usuarioDe("nora", norte);
        bancoCentro = crear(CUENTAS, datosCuenta("Banco Centro", sede));
        bancoNorte = crear(CUENTAS, datosCuenta("Banco Norte", norte));
        bancoEmpresa = crear(CUENTAS, datosCuenta("Banco Empresa", null));
    }

    // ---------- Cuentas de dinero ----------

    @Test
    void cuentasDeOtraSede() {
        String url = CUENTAS + "/" + bancoCentro;
        String movimiento = crear(url + "/movimientos", manual());
        noExisten(Map.of("detalle", () -> get_(url, delNorte), "movimientos", () -> get_(url + "/movimientos", delNorte)));
        JsonNode antes = cuenta(bancoCentro);
        JsonNode suya = cuenta(bancoNorte);
        Map<String, Supplier<Respuesta>> casos = new LinkedHashMap<>();
        casos.put("editar", () -> put_(url, delNorte, datosCuenta("Otra", norte)));
        casos.put("estado", () -> patch_(url + "/estado", delNorte, Map.of("activo", false)));
        casos.put("movimiento", () -> post_(url + "/movimientos", delNorte, manual()));
        casos.put("anular", () -> post_(CUENTAS + "/movimientos/" + movimiento + "/anulacion", delNorte,
                Map.of("motivo", "x")));
        casos.put("ajuste", () -> post_(url + "/ajustes", delNorte, Map.of("saldo", 1, "nota", "x")));
        casos.put("traslado desde", () -> post_(CUENTAS + "/traslados", delNorte,
                mapa("desdeId", bancoCentro, "haciaId", bancoNorte, "monto", 100)));
        casos.put("traslado hacia", () -> post_(CUENTAS + "/traslados", delNorte,
                mapa("desdeId", bancoNorte, "haciaId", bancoCentro, "monto", 100)));
        casos.put("retiro", () -> post_(CUENTAS + "/retiros", delNorte,
                mapa("cuentaId", bancoCentro, "monto", 100, "sedeId", norte)));
        casos.put("tarjeta", () -> post_(CUENTAS, delNorte, tarjeta("POS Norte", norte, bancoCentro)));
        casos.put("medio", () -> put_(CUENTAS + "/medios", delNorte,
                mapa("medioPago", "YAPE", "sedeId", norte, "cuentaId", bancoCentro)));
        prohibidas(casos);
        assertThat(cuenta(bancoCentro)).isEqualTo(antes);
        assertThat(cuenta(bancoNorte)).isEqualTo(suya);
        // La propia y la de toda la empresa siguen funcionando
        bien(post_(CUENTAS + "/" + bancoEmpresa + "/movimientos", delNorte, manual()));
        bien(post_(CUENTAS + "/traslados", delNorte, mapa("desdeId", bancoNorte, "haciaId", bancoEmpresa, "monto", 5)));
        bien(put_(CUENTAS + "/" + bancoNorte, delNorte, datosCuenta("Banco Norte 2", norte)));
    }

    private static Map<String, Object> manual() {
        return mapa("tipo", "INGRESO", "categoria", "APORTE_DUENO", "monto", 10, "motivo", "Aporte");
    }

    private static Map<String, Object> tarjeta(String nombre, String sedeId, String abono) {
        return mapa("nombre", nombre, "tipo", "TARJETA", "entidad", "NIUBIZ", "comision", 3, "diasAbono", 1,
                "cuentaAbonoId", abono, "sedeId", sedeId);
    }

    @Test
    void liquidacionesYMediosDeOtraSede() {
        String pos = crear(CUENTAS, tarjeta("POS Centro", sede, bancoCentro));
        asociar("TARJETA", sede, pos);
        asociar("YAPE", norte, bancoNorte);
        String polo = producto("POLO", 1, 100);
        String caja = crear("/api/v1/cajas", Map.of("sedeId", sede, "codigo", "CC", "nombre", "Caja Centro"));
        abrirOk(e.token(), caja, 500);
        bien(vender(e.token(), polo, 20, List.of(pago("TARJETA", 20)), caja));
        String grupo = liquidaciones(pos).get(0).path("id").asText();
        assertThat(bien(get_(CUENTAS + "/liquidaciones", delNorte))).isEmpty();
        assertThat(bien(get_(CUENTAS + "/medios", delNorte))).extracting(m -> m.path("medioPago").asText())
                .containsExactly("YAPE");
        prohibidas(Map.of("confirmar", () -> post_(CUENTAS + "/liquidaciones/" + grupo + "/confirmacion", delNorte,
                Map.of("montoRecibido", 19))));
        assertThat(liquidaciones(pos).get(0).path("estado").asText()).isEqualTo("PENDIENTE");
    }

    @Test
    void desactivarUnaCuentaConMediosDeOtros() {
        String deTodos = crear(CUENTAS, vacia("Yape Norte"));
        String deCentro = crear(CUENTAS, vacia("Plin Norte"));
        String suya = crear(CUENTAS, vacia("Propia Norte"));
        medio("PLIN", "Plin");
        asociar("YAPE", null, deTodos);
        asociar("PLIN", sede, deCentro);
        asociar("PLIN", norte, suya);
        JsonNode medios = bien(get_(CUENTAS + "/medios", e.token()));
        Map<String, Object> no = Map.of("activo", false);
        prohibidas(Map.of("de todos", () -> patch_(CUENTAS + "/" + deTodos + "/estado", delNorte, no),
                "de CENTRO", () -> patch_(CUENTAS + "/" + deCentro + "/estado", delNorte, no)));
        assertThat(bien(get_(CUENTAS + "/medios", e.token()))).isEqualTo(medios);
        assertThat(cuenta(deTodos).path("activo").asBoolean()).isTrue();
        bien(patch_(CUENTAS + "/" + suya + "/estado", delNorte, no));
        bien(patch_(CUENTAS + "/" + deTodos + "/estado", e.token(), no));
        // Un medio de la empresa que va a una cuenta de CENTRO se ve sin su nombre
        asociar("YAPE", null, bancoCentro);
        JsonNode visto = bien(get_(CUENTAS + "/medios", delNorte));
        assertThat(visto).hasSize(1);
        assertThat(visto.toString()).doesNotContain("Banco Centro");
        assertThat(bien(get_(CUENTAS + "/medios", e.token())).toString()).contains("Banco Centro");
    }

    private Map<String, Object> vacia(String nombre) {
        return mapa("nombre", nombre, "tipo", "BANCO", "entidad", "BCP", "sedeId", norte);
    }

    @Test
    void cambiarLaCuentaDeAbonoDeUnaTarjeta() {
        String pos = crear(CUENTAS, tarjeta("POS Norte", norte, bancoNorte));
        prohibidas(Map.of("otra sede", () -> put_(CUENTAS + "/" + pos, delNorte, tarjeta("POS Norte", norte,
                bancoCentro))));
        assertThat(cuenta(pos).path("cuentaAbonoId").asText()).isEqualTo(bancoNorte);
        bien(put_(CUENTAS + "/" + pos, e.token(), tarjeta("POS Norte", norte, bancoCentro)));
        // Lo que ya configuró quien tiene las dos se conserva
        bien(put_(CUENTAS + "/" + pos, delNorte, tarjeta("POS Norte 2", norte, bancoCentro)));
    }

    @Test
    void configurarLoDeTodaLaEmpresa() {
        String internet = crear(GASTOS, datosGasto("Internet", null));
        String luz = crear(GASTOS, datosGasto("Luz Norte", norte));
        asociar("YAPE", null, bancoEmpresa);
        JsonNode medios = bien(get_(CUENTAS + "/medios", e.token()));
        JsonNode empresa = cuenta(bancoEmpresa);
        Map<String, Supplier<Respuesta>> casos = new LinkedHashMap<>();
        casos.put("crear cuenta", () -> post_(CUENTAS, delNorte, datosCuenta("Nueva", null)));
        casos.put("editar cuenta", () -> put_(CUENTAS + "/" + bancoEmpresa, delNorte, datosCuenta("Mía", null)));
        casos.put("quedarse la cuenta", () -> put_(CUENTAS + "/" + bancoEmpresa, delNorte, datosCuenta("Mía", norte)));
        casos.put("quitar la sede", () -> put_(CUENTAS + "/" + bancoNorte, delNorte, datosCuenta("Mía", null)));
        casos.put("desactivar cuenta", () -> patch_(CUENTAS + "/" + bancoEmpresa + "/estado", delNorte,
                Map.of("activo", false)));
        casos.put("medio", () -> put_(CUENTAS + "/medios", delNorte,
                mapa("medioPago", "YAPE", "cuentaId", bancoNorte)));
        casos.put("quitar medio", () -> put_(CUENTAS + "/medios", delNorte, mapa("medioPago", "YAPE")));
        casos.put("crear gasto", () -> post_(GASTOS, delNorte, datosGasto("Nuevo", null)));
        casos.put("editar gasto", () -> put_(GASTOS + "/" + internet, delNorte, datosGasto("Internet", null)));
        casos.put("quedarse el gasto", () -> put_(GASTOS + "/" + internet, delNorte, datosGasto("Internet", norte)));
        casos.put("quitar la sede al gasto", () -> put_(GASTOS + "/" + luz, delNorte, datosGasto("Luz", null)));
        casos.put("desactivar gasto", () -> patch_(GASTOS + "/" + internet + "/estado", delNorte,
                Map.of("activo", false)));
        prohibidas(casos);
        assertThat(bien(get_(CUENTAS + "/medios", e.token()))).isEqualTo(medios);
        assertThat(cuenta(bancoEmpresa)).isEqualTo(empresa);
        // Usarlo no cambia: se paga con una cuenta propia y se anula
        String pago = bien(post_(GASTOS + "/obligaciones/" + obligacionId(internet, mes(0)) + "/pagos", delNorte,
                desde(bancoNorte, 100))).path("pago").path("id").asText();
        bien(post_(GASTOS + "/pagos/" + pago + "/anulacion", delNorte, Map.of("motivo", "x")));
        // Con todas las sedes nada cambia
        bien(put_(GASTOS + "/" + internet, e.token(), datosGasto("Internet", norte)));
    }

    // ---------- Préstamos ----------

    @Test
    void prestamosDeOtraSede() {
        String ajeno = crear(PRESTAMOS, datosPrestamo(sede, 1000));
        String propio = crear(PRESTAMOS, datosPrestamo(norte, 200));
        String pago = bien(post_(PRESTAMOS + "/" + ajeno + "/pagos", e.token(), externo(10))).path("pago").path("id")
                .asText();
        String url = PRESTAMOS + "/" + ajeno;
        noExisten(Map.of("detalle", () -> get_(url, delNorte)));
        JsonNode antes = prestamo(ajeno);
        Map<String, Supplier<Respuesta>> casos = new LinkedHashMap<>();
        casos.put("pagar", () -> post_(url + "/pagos", delNorte, externo(10)));
        casos.put("anular pago", () -> post_(PRESTAMOS + "/pagos/" + pago + "/anulacion", delNorte,
                Map.of("motivo", "x")));
        casos.put("condonar", () -> post_(url + "/condonaciones", delNorte, Map.of("nota", "x")));
        casos.put("reprogramar", () -> post_(url + "/reprogramacion", delNorte, Map.of("cuotas", List.of())));
        casos.put("interés", () -> put_(url + "/interes", delNorte, Map.of("tipo", "MONTO", "valor", 1)));
        casos.put("anular", () -> post_(url + "/anulacion", delNorte, Map.of("motivo", "x")));
        casos.put("vincular", () -> post_(url + "/compras", delNorte, Map.of("compraId", norte, "monto", 1)));
        casos.put("desvincular", () -> delete_(url + "/compras/" + norte, delNorte));
        casos.put("pagar con otra cuenta", () -> post_(PRESTAMOS + "/" + propio + "/pagos", delNorte,
                desde(bancoCentro, 10)));
        Map<String, Object> desembolso = datosPrestamo(norte, 50);
        desembolso.putAll(mapa("destino", "CUENTA", "cuentaId", bancoCentro));
        casos.put("desembolso en otra cuenta", () -> post_(PRESTAMOS, delNorte, desembolso));
        prohibidas(casos);
        assertThat(prestamo(ajeno)).isEqualTo(antes);
        assertThat(saldo(bancoCentro)).isEqualByComparingTo("1000");
        // Sumas solo de NORTE
        JsonNode lista = bien(get_(PRESTAMOS, delNorte));
        assertThat(lista.findValuesAsText("id")).containsExactly(propio);
        assertThat(d(lista.path("totalPendiente"))).isEqualByComparingTo("200");
        assertThat(d(lista.path("capitalPendiente"))).isEqualByComparingTo("200");
        JsonNode vencen = bien(get_(PRESTAMOS + "/vencimientos?dias=60", delNorte));
        assertThat(vencen).hasSize(2).allMatch(v -> v.path("prestamoId").asText().equals(propio));
        assertThat(bien(get_(PRESTAMOS + "/vencimientos?dias=60", e.token()))).hasSizeGreaterThan(2);
        assertThat(bien(get_(PRESTAMOS + "/intereses", delNorte)).toString()).doesNotContain(ajeno);
        assertThat(bien(get_(PRESTAMOS + "/intereses", e.token())).toString()).contains(ajeno);
        bien(post_(PRESTAMOS + "/" + propio + "/pagos", delNorte, desde(bancoNorte, 10)));
        bien(post_(PRESTAMOS + "/" + propio + "/pagos", delNorte, desde(bancoEmpresa, 10)));
    }

    @Test
    void prestamosYComprasCruzados() {
        String rosita = proveedor("Confecciones Rosita");
        String compraCentro = comprarOk(mapa("sedeId", sede, "proveedorId", rosita, "lineas",
                List.of(lineaCompra("Polo", 10, 77)))).path("id").asText();
        String compraNorte = comprarOk(mapa("sedeId", norte, "proveedorId", rosita, "lineas",
                List.of(lineaCompra("Polo", 10, 5)))).path("id").asText();
        String delCentro = crear(PRESTAMOS, datosPrestamo(sede, 1000));
        String deNorte = crear(PRESTAMOS, datosPrestamo(norte, 200));
        // Vincular una compra ajena responde igual que una que no existe
        String nadie = java.util.UUID.randomUUID().toString();
        String url = PRESTAMOS + "/" + deNorte + "/compras";
        Respuesta ajena = post_(url, delNorte, Map.of("compraId", compraCentro, "monto", 50));
        assertThat(ajena.estado()).isEqualTo(400);
        assertThat(ajena.texto("detail"))
                .isEqualTo(post_(url, delNorte, Map.of("compraId", nadie, "monto", 50)).texto("detail"));
        // Vinculadas por quien tiene todas las sedes
        bien(post_(url, e.token(), Map.of("compraId", compraCentro, "monto", 50)));
        bien(post_(PRESTAMOS + "/" + delCentro + "/compras", e.token(), Map.of("compraId", compraNorte, "monto", 40)));
        JsonNode visto = bien(get_(PRESTAMOS + "/" + deNorte, delNorte));
        JsonNode vinculo = visto.path("compras").get(0);
        assertThat(vinculo.path("compraId").asText()).isEqualTo(compraCentro);
        assertThat(d(vinculo.path("monto"))).isEqualByComparingTo("50");
        assertThat(List.of("fecha", "total", "proveedor")).allMatch(c -> !vinculo.hasNonNull(c));
        JsonNode completo = prestamo(deNorte).path("compras").get(0);
        assertThat(d(completo.path("total"))).isEqualByComparingTo("770");
        assertThat(completo.path("proveedor").asText()).isEqualTo("Confecciones Rosita");
        assertThat(bien(get_("/api/v1/compras/" + compraNorte, delNorte)).toString()).doesNotContain(delCentro);
        assertThat(bien(get_("/api/v1/compras/" + compraNorte, e.token())).toString()).contains(delCentro);
    }

    // ---------- Gastos fijos ----------

    @Test
    void gastosDeOtraSede() {
        String luz = crear(GASTOS, datosGasto("Luz Centro", sede));
        String propio = crear(GASTOS, datosGasto("Luz Norte", norte));
        String url = GASTOS + "/" + luz;
        String o = GASTOS + "/obligaciones/" + obligacionId(luz, mes(0));
        String pago = bien(post_(o + "/pagos", e.token(), externo(10))).path("pago").path("id").asText();
        noExisten(Map.of("detalle", () -> get_(url, delNorte), "obligaciones", () -> get_(url + "/obligaciones", delNorte)));
        List<JsonNode> antes = obligaciones(luz);
        Map<String, Object> conSede = externo(10);
        conSede.put("sedeId", norte);
        Map<String, Supplier<Respuesta>> casos = new LinkedHashMap<>();
        casos.put("editar", () -> put_(url, delNorte, datosGasto("Mía", norte)));
        casos.put("estado", () -> patch_(url + "/estado", delNorte, Map.of("activo", false)));
        casos.put("recibo", () -> put_(o + "/recibo", delNorte, Map.of("monto", 1)));
        casos.put("omitir", () -> post_(o + "/omision", delNorte, Map.of("motivo", "x")));
        casos.put("reabrir", () -> post_(o + "/reapertura", delNorte, Map.of()));
        casos.put("pagar", () -> post_(o + "/pagos", delNorte, conSede));
        casos.put("anular pago", () -> post_(GASTOS + "/pagos/" + pago + "/anulacion", delNorte, Map.of("motivo", "x")));
        String suya = GASTOS + "/obligaciones/" + obligacionId(propio, mes(0)) + "/pagos";
        casos.put("pagar con otra cuenta", () -> post_(suya, delNorte, desde(bancoCentro, 10)));
        prohibidas(casos);
        assertThat(obligaciones(luz)).isEqualTo(antes);
        assertThat(saldo(bancoCentro)).isEqualByComparingTo("1000");
        bien(post_(suya, delNorte, desde(bancoNorte, 10)));
        // Un pago propio hecho con dinero de CENTRO lo anula quien tiene las dos
        String mixto = bien(post_(suya, e.token(), mapa("monto", 10, "origen", "EXTERNO", "sedeId", sede))).path("pago")
                .path("id").asText();
        prohibidas(Map.of("anular mixto", () -> post_(GASTOS + "/pagos/" + mixto + "/anulacion", delNorte,
                Map.of("motivo", "x"))));
    }

    // ---------- Alquileres ----------

    @Test
    void alquileresDeOtraSede() {
        String ajeno = crear(ALQUILERES, datosContrato("COBRADO", sede));
        String propio = crear(ALQUILERES, datosContrato("COBRADO", norte));
        String url = ALQUILERES + "/" + ajeno;
        String cuota = cuota(ajeno, mes(0)).path("id").asText();
        String cargo = bien(post_(ALQUILERES + "/cuotas/" + cuota + "/cargos", e.token(), mapa("concepto", "Luz",
                "monto", 20))).path("cuotas").get(0).path("detalleCargos").get(0).path("id").asText();
        String pago = cobrarOk(ajeno, "monto", 1, "origen", "EXTERNO").path("pago").path("id").asText();
        noExisten(Map.of("detalle", () -> get_(url, delNorte), "neto",
                () -> get_(url + "/neto?desde=" + mes(0) + "&hasta=" + mes(0), delNorte)));
        JsonNode antes = contrato(ajeno);
        Map<String, Object> conSede = externo(10);
        conSede.put("sedeId", norte);
        Map<String, Supplier<Respuesta>> casos = new LinkedHashMap<>();
        casos.put("servicios", () -> put_(url + "/servicios", delNorte, Map.of("servicios", List.of())));
        casos.put("renta", () -> put_(url + "/renta", delNorte, Map.of("desde", mes(0), "renta", 1)));
        casos.put("garantía", () -> post_(url + "/garantia", delNorte, conSede));
        casos.put("agregar cargo", () -> post_(ALQUILERES + "/cuotas/" + cuota + "/cargos", delNorte,
                mapa("concepto", "x", "monto", 1)));
        casos.put("quitar cargo", () -> delete_(ALQUILERES + "/cargos/" + cargo, delNorte));
        casos.put("cobrar", () -> post_(url + "/pagos", delNorte, conSede));
        casos.put("anular cobro", () -> post_(ALQUILERES + "/pagos/" + pago + "/anulacion", delNorte,
                Map.of("motivo", "x")));
        casos.put("condonar", () -> post_(url + "/condonaciones", delNorte, Map.of("cuotaId", cuota, "nota", "x")));
        casos.put("finalizar", () -> post_(url + "/finalizacion", delNorte, Map.of("fin", hoy().toString())));
        casos.put("anular", () -> post_(url + "/anulacion", delNorte, Map.of("motivo", "x")));
        casos.put("cobrar en otra cuenta", () -> post_(ALQUILERES + "/" + propio + "/pagos", delNorte,
                desde(bancoCentro, 10)));
        casos.put("garantía en otra cuenta", () -> post_(ALQUILERES + "/" + propio + "/garantia", delNorte,
                desde(bancoCentro, 10)));
        prohibidas(casos);
        assertThat(contrato(ajeno)).isEqualTo(antes);
        assertThat(saldo(bancoCentro)).isEqualByComparingTo("1000");
        bien(post_(ALQUILERES + "/" + propio + "/pagos", delNorte, desde(bancoNorte, 10)));
        String mixto = cobrarOk(propio, "monto", 1, "origen", "EXTERNO", "sedeId", sede).path("pago").path("id").asText();
        prohibidas(Map.of("anular mixto", () -> post_(ALQUILERES + "/pagos/" + mixto + "/anulacion", delNorte,
                Map.of("motivo", "x"))));
        // La garantía propia no se devuelve desde la cuenta ni la caja de CENTRO
        bien(post_(ALQUILERES + "/" + propio + "/garantia", delNorte, desde(bancoNorte, 500)));
        JsonNode conGarantia = contrato(propio);
        prohibidas(Map.of("finalizar con otra cuenta", () -> post_(ALQUILERES + "/" + propio + "/finalizacion", delNorte,
                mapa("fin", hoy().toString(), "origen", "CUENTA", "cuentaId", bancoCentro))));
        String cajaCentro = crear("/api/v1/cajas", Map.of("sedeId", sede, "codigo", "CC", "nombre", "Caja Centro"));
        abrirOk(e.token(), cajaCentro, 900);
        Respuesta otraCaja = post_(ALQUILERES + "/" + propio + "/finalizacion", delNorte,
                mapa("fin", hoy().toString(), "origen", "CAJA", "cajaId", cajaCentro));
        assertThat(otraCaja.estado()).as(otraCaja.cuerpo().toString()).isBetween(400, 499);
        assertThat(contrato(propio)).isEqualTo(conGarantia);
    }

    @Test
    void localGastosYNetoDeOtraSede() {
        String localCentro = crear(ALQUILERES, datosContrato("PAGADO", sede));
        String localNorte = crear(ALQUILERES, datosContrato("PAGADO", norte));
        String luzCentro = crear(GASTOS, datosGasto("Luz Centro", sede));
        String luzNorte = crear(GASTOS, datosGasto("Luz Norte", norte));
        String nadie = java.util.UUID.randomUUID().toString();
        Respuesta local = post_(ALQUILERES, delNorte, datosContrato("COBRADO", norte, "contratoLocalId", localCentro));
        assertThat(local.estado()).isEqualTo(400);
        assertThat(local.texto("detail")).isEqualTo(post_(ALQUILERES, delNorte,
                datosContrato("COBRADO", norte, "contratoLocalId", nadie)).texto("detail"));
        String stand = bien(post_(ALQUILERES, delNorte, datosContrato("COBRADO", norte, "contratoLocalId", localNorte)))
                .path("id").asText();
        crear(ALQUILERES, datosContrato("COBRADO", sede, "contratoLocalId", localNorte, "renta", 70));
        String url = ALQUILERES + "/" + stand + "/servicios";
        Map<String, Object> centro = mapa("gastoId", luzCentro, "tipo", "PORCENTAJE", "valor", 10);
        Map<String, Object> propio = mapa("gastoId", luzNorte, "tipo", "PORCENTAJE", "valor", 20);
        Respuesta gasto = put_(url, delNorte, Map.of("servicios", List.of(centro)));
        assertThat(gasto.estado()).isEqualTo(400);
        assertThat(gasto.texto("detail")).isEqualTo(put_(url, delNorte, Map.of("servicios",
                List.of(mapa("gastoId", nadie, "tipo", "PORCENTAJE", "valor", 10)))).texto("detail"));
        assertThat(cuota(stand, mes(0)).path("detalleCargos")).isEmpty();
        // El que ya repartía quien tiene las dos sedes se conserva al guardar la lista
        bien(put_(url, e.token(), Map.of("servicios", List.of(centro))));
        assertThat(bien(put_(url, delNorte, Map.of("servicios", List.of(centro, propio)))).path("servicios")).hasSize(2);
        // …pero no se cambia su reparto: revelaría el monto de los recibos de CENTRO
        JsonNode antes = contrato(stand);
        Map<String, Object> cambiado = mapa("gastoId", luzCentro, "tipo", "PORCENTAJE", "valor", 100);
        assertThat(put_(url, delNorte, Map.of("servicios", List.of(cambiado, propio))).estado()).isEqualTo(400);
        assertThat(contrato(stand)).isEqualTo(antes);
        // El neto suma solo los subarriendos de NORTE
        String neto = ALQUILERES + "/" + localNorte + "/neto?desde=" + mes(0) + "&hasta=" + mes(0);
        assertThat(bien(get_(neto, delNorte)).path("subarriendos")).hasSize(1);
        assertThat(bien(get_(neto, e.token())).path("subarriendos")).hasSize(2);
    }

    // ---------- Clave repetida ----------

    @Test
    void clavesRepetidasDeOtraSede() {
        String prestamo = bien(conClave(PRESTAMOS, e.token(), "k1", datosPrestamo(sede, 1000))).path("id").asText();
        String suPrestamo = crear(PRESTAMOS, datosPrestamo(norte, 200));
        bien(conClave(PRESTAMOS + "/" + prestamo + "/pagos", e.token(), "k2", externo(10)));
        String luz = crear(GASTOS, datosGasto("Luz Centro", sede));
        String suGasto = crear(GASTOS, datosGasto("Luz Norte", norte));
        bien(conClave(GASTOS + "/obligaciones/" + obligacionId(luz, mes(0)) + "/pagos", e.token(), "k3", externo(10)));
        String contrato = bien(conClave(ALQUILERES, e.token(), "k4", datosContrato("COBRADO", sede))).path("id").asText();
        String suContrato = crear(ALQUILERES, datosContrato("COBRADO", norte));
        bien(conClave(ALQUILERES + "/" + contrato + "/pagos", e.token(), "k5", externo(10)));
        String obligacion = obligacionId(suGasto, mes(0));
        prohibidas(Map.of(
                "préstamo", () -> conClave(PRESTAMOS, delNorte, "k1", datosPrestamo(norte, 200)),
                "pago de préstamo", () -> conClave(PRESTAMOS + "/" + suPrestamo + "/pagos", delNorte, "k2", externo(10)),
                "pago de gasto", () -> conClave(GASTOS + "/obligaciones/" + obligacion + "/pagos", delNorte, "k3",
                        externo(10)),
                "contrato", () -> conClave(ALQUILERES, delNorte, "k4", datosContrato("COBRADO", norte)),
                "cobro", () -> conClave(ALQUILERES + "/" + suContrato + "/pagos", delNorte, "k5", externo(10))));
        bien(conClave(PRESTAMOS + "/" + suPrestamo + "/pagos", delNorte, "k6", externo(10)));
        bien(conClave(PRESTAMOS + "/" + suPrestamo + "/pagos", delNorte, "k6", externo(10)));
        assertThat(prestamo(suPrestamo).path("pagos")).hasSize(1);
    }
}
