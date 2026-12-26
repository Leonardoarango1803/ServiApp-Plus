package pe.gestion.ventas;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.mesaayuda.PruebaMesaAyuda;

/**
 * Cambio filtrar-ventas-precios-por-sede (issue #16), tareas 1.1 y 1.2: un cobro de otra sede responde 404 por id; el
 * estado de cuenta del cliente, la ficha del contacto, los resultados de una campaña y los simuladores cuentan solo
 * las sedes del usuario; anular consumos y cobros, corregir reportes diarios, cancelar precios programados y cambiar
 * promociones de otra sede responden 403 {@code SEDE_NO_PERMITIDA}; el modo de ventas y las promociones de toda la
 * empresa exigen acceso a todas las sedes; la clave de una venta o un cobro de otra sede responde 409. Una empresa PRO
 * en modo AMBOS con las sedes "Centro" (principal) y "Norte", y un usuario con todos los permisos asignado solo a
 * "Norte".
 */
class VentasPreciosPorSedeTest extends PruebaMesaAyuda {

    private static final String CXC = "/api/v1/cuentas-por-cobrar";

    private String centro;
    private String norte;
    private String tiendaNorte;
    private String polo;
    private String delNorte;
    private String cliente;

    // ---------- Preparación ----------

    private String crear(String url, Map<String, ?> cuerpo) {
        return exigir(post_(url, e.token(), cuerpo), 201).path("id").asText();
    }

    /** Usuario con los permisos del administrador salvo CONFIGURACION:TODAS_LAS_SEDES, asignado solo a la sede. */
    private String usuarioDeSede(String sedeId) {
        Set<String> permisos = new HashSet<>();
        get_("/api/v1/auth/sesiones/actual", e.token()).cuerpo().path("permisos").forEach(p -> permisos.add(p.asText()));
        permisos.remove("CONFIGURACION:TODAS_LAS_SEDES");
        String rol = crear("/api/v1/roles", Map.of("nombre", "Encargado", "permisos", permisos));
        String correo = "norte" + e.ruc() + "@empresa.test";
        Respuesta inv = invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", "Encargado Norte",
                "claveTemporal", CLAVE, "roles", Set.of(rol)));
        assertThat(inv.estado()).as(inv.cuerpo().toString()).isEqualTo(201);
        assertThat(put_("/api/v1/usuarios/" + inv.texto("id") + "/sedes", e.token(),
                Map.of("sedeIds", List.of(sedeId), "sedePorDefectoId", sedeId)).estado()).isEqualTo(200);
        return tokenEmpresa(correo, CLAVE, e.id());
    }

    @BeforeEach
    void prepararSedes() {
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "PRO"))
                .estado()).isLessThan(300);
        for (JsonNode s : get_("/api/v1/sedes?todas=true", e.token()).cuerpo()) {
            if (s.path("principal").asBoolean()) centro = s.path("id").asText();
        }
        norte = crear("/api/v1/sedes", Map.of("codigo", "NORTE", "nombre", "Norte"));
        tiendaNorte = crear("/api/v1/almacenes", Map.of("codigo", "T-NOR", "nombre", "Tienda Norte",
                "tipo", "TIENDA", "sedeId", norte));
        modoVentas("AMBOS");
        polo = producto("POLO", 20, 40, null, 100);
        crear("/api/v1/inventario/ingresos", Map.of("almacenId", tiendaNorte, "motivo", "COMPRA",
                "lineas", List.of(Map.of("productoId", polo, "cantidad", 100, "costoUnitario", 20))));
        cliente = crear("/api/v1/clientes", Map.of("tipoDocumento", "DNI", "numeroDocumento", "4" + e.ruc().substring(4),
                "nombre", "Ana Torres", "telefono", "987 111 222", "limiteCredito", 1000));
        delNorte = usuarioDeSede(norte);
    }

    private static void sinPermisoDeSede(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(403);
        assertThat(r.codigo()).isEqualTo("SEDE_NO_PERMITIDA");
    }

    /** Venta del administrador en la sede: {@code cantidad} polos a 40 en efectivo o a cuenta del cliente. */
    private String vendida(String sedeId, int cantidad, boolean aCuenta, LocalDate fecha) {
        Map<String, Object> v = venta(List.of(linea(polo, cantidad)), null, null);
        v.put("sedeId", sedeId);
        v.put("pagos", List.of(pago(aCuenta ? "A_CUENTA" : "EFECTIVO", 40 * cantidad)));
        if (aCuenta) v.put("clienteId", cliente);
        String id = exigir(post_(VENTAS, e.token(), v), 201).path("id").asText();
        if (fecha != null) fechaVenta(id, fecha);
        return id;
    }

    private Respuesta cobro(String token, String sedeId, Object monto, String clave) {
        var peticion = MockMvcRequestBuilders.post(CXC + "/cobros");
        if (clave != null) peticion.header("Idempotency-Key", clave);
        return ejecutar(peticion, token, Map.of("clienteId", cliente, "medioPago", "EFECTIVO", "monto", monto,
                "sedeId", sedeId));
    }

    private String cobroOk(String sedeId, Object monto) {
        return exigir(cobro(e.token(), sedeId, monto, null), 201).path("id").asText();
    }

    private BigDecimal saldoCliente() {
        return get_("/api/v1/clientes/" + cliente, e.token()).cuerpo().path("saldo").decimalValue();
    }

    private static List<String> textos(JsonNode arreglo, String campo) {
        List<String> r = new ArrayList<>();
        arreglo.forEach(x -> r.add(x.path(campo).asText()));
        return r;
    }

    // ---------- Lectura ----------

    @Test
    void cobroYEstadoDeCuentaSoloDeMisSedes() {
        String ventaCentro = vendida(centro, 5, true, null);
        String ventaNorte = vendida(norte, 2, true, null);
        String cobroCentro = cobroOk(centro, 50);
        String cobroNorte = cobroOk(norte, 30);

        Respuesta ajeno = get_(CXC + "/cobros/" + cobroCentro, delNorte);
        assertThat(ajeno.estado()).isEqualTo(404);
        assertThat(get_(CXC + "/cobros/" + cobroNorte, delNorte).estado()).isEqualTo(200);

        JsonNode estado = exigir(get_(CXC + "/clientes/" + cliente + "/estado-cuenta", delNorte), 200);
        List<String> ids = textos(estado.path("movimientos"), "id");
        List<String> ventas = textos(estado.path("movimientos"), "ventaId");
        assertThat(ventas).contains(ventaNorte).doesNotContain(ventaCentro);
        assertThat(ids).contains(cobroNorte).doesNotContain(cobroCentro);
        assertThat(estado.path("cargos").decimalValue()).isEqualByComparingTo("80");
        assertThat(estado.path("abonos").decimalValue()).isEqualByComparingTo("30");
        assertThat(textos(estado.path("pendientes"), "ventaId")).doesNotContain(ventaCentro);

        // El administrador ve las dos sedes, como hoy.
        JsonNode todo = exigir(get_(CXC + "/clientes/" + cliente + "/estado-cuenta", e.token()), 200);
        assertThat(todo.path("cargos").decimalValue()).isEqualByComparingTo("280");
    }

    @Test
    void fichaDelContactoSoloConVentasDeMisSedes() {
        whatsappActivo();
        String ventaCentro = vendida(centro, 1, false, null);
        String ventaNorte = vendida(norte, 1, false, null);
        for (String v : List.of(ventaCentro, ventaNorte)) {
            sql(baseDe(e.id()), "UPDATE venta SET cliente_id = '" + cliente + "' WHERE id = '" + v + "'");
        }
        String conv = escribe("51987111222", "Anita", "Hola");
        String contacto = conversacion(conv).path("conversacion").path("contacto").path("id").asText();

        JsonNode ficha = exigir(get_(MA + "/contactos/" + contacto, delNorte), 200);
        List<String> ultimas = textos(ficha.path("cliente").path("ultimasVentas"), "id");
        assertThat(ultimas).contains(ventaNorte).doesNotContain(ventaCentro);
        assertThat(textos(exigir(get_(MA + "/contactos/" + contacto, e.token()), 200).path("cliente")
                .path("ultimasVentas"), "id")).contains(ventaNorte, ventaCentro);
    }

    @Test
    void campanaYSimuladorSoloConVentasDeMisSedes() {
        LocalDate hoy = Fechas.hoy();
        vendida(centro, 8, false, hoy.minusDays(3));
        vendida(norte, 2, false, hoy.minusDays(3));
        vendida(centro, 6, false, hoy.minusDays(1));
        vendida(norte, 1, false, hoy.minusDays(1));

        // Simular una promoción de toda la empresa: el encargado de Norte parte solo de lo vendido en Norte.
        Map<String, Object> promo = promocion("Polo 10", "DESCUENTO", Map.of("porcentaje", 10,
                "productos", List.of(polo)));
        promo.put("desde", hoy.plusDays(1).toString());
        promo.put("hasta", hoy.plusDays(5).toString());
        BigDecimal suyas = exigir(post_(SIMULADORES + "/simulacion-promocion", delNorte, Map.of("promocion", promo)),
                200).path("productos").get(0).path("sinPromocion").path("unidades").decimalValue();
        BigDecimal todas = exigir(post_(SIMULADORES + "/simulacion-promocion", e.token(), Map.of("promocion", promo)),
                200).path("productos").get(0).path("sinPromocion").path("unidades").decimalValue();
        assertThat(suyas).isPositive().isLessThan(todas);

        String campana = crear("/api/v1/campanas", Map.of("codigo", "MADRE", "nombre", "Campaña",
                "desde", hoy.minusDays(1).toString(), "hasta", hoy.plusDays(2).toString(),
                "destacados", List.of(Map.of("productoId", polo))));
        JsonNode r = exigir(get_("/api/v1/campanas/" + campana + "/resultados", delNorte), 200);
        assertThat(r.path("total").path("unidades").decimalValue()).isEqualByComparingTo("1");
        assertThat(exigir(get_("/api/v1/campanas/" + campana + "/resultados", e.token()), 200).path("total")
                .path("unidades").decimalValue()).isEqualByComparingTo("7");
    }

    // ---------- Cambios por id ----------

    @Test
    void anularCobroOConsumoYCorregirReporteDeOtraSedeResponden403() {
        vendida(centro, 5, true, null);
        String cobroCentro = cobroOk(centro, 50);
        BigDecimal saldo = saldoCliente();
        String empleado = empleado("Melany", "40000001");
        String consumo = crear(VENTAS + "/consumos-personal", Map.of("empleadoId", empleado, "monto", 25,
                "descripcion", "Blusa", "sedeId", centro));
        String reporte = crear(VENTAS + "/reportes-diarios", Map.of("sedeId", centro, "total", 100,
                "pagos", List.of(pago("EFECTIVO", 100))));

        sinPermisoDeSede(post_(CXC + "/cobros/" + cobroCentro + "/anulacion", delNorte, Map.of("motivo", "Error")));
        sinPermisoDeSede(post_(VENTAS + "/consumos-personal/" + consumo + "/anulacion", delNorte,
                Map.of("motivo", "Error")));
        sinPermisoDeSede(put_(VENTAS + "/reportes-diarios/" + reporte, delNorte, Map.of("total", 1,
                "pagos", List.of(pago("EFECTIVO", 1)))));

        assertThat(get_(CXC + "/cobros/" + cobroCentro, e.token()).cuerpo().path("estado").asText())
                .isNotEqualTo("ANULADO");
        assertThat(saldoCliente()).isEqualByComparingTo(saldo);
        JsonNode reporteCentro = exigir(get_(VENTAS + "/reportes-diarios/" + reporte, e.token()), 200);
        assertThat(reporteCentro.path("total").decimalValue()).isGreaterThanOrEqualTo(new BigDecimal("100"));
        String url = VENTAS + "/consumos-personal?sedeId=" + centro;
        assertThat(get_(url, e.token()).cuerpo().toString()).doesNotContain("ANULADO");

        // Los de su sede, como hoy.
        vendida(norte, 2, true, null);
        String cobroNorte = cobroOk(norte, 20);
        assertThat(post_(CXC + "/cobros/" + cobroNorte + "/anulacion", delNorte, Map.of("motivo", "Error")).estado())
                .isEqualTo(200);
    }

    @Test
    void precioProgramadoYPromocionesDeOtraSedeResponden403() {
        String manana = Fechas.hoy().plusDays(1).toString();
        String url = "/api/v1/productos/" + polo + "/precios-sede/";
        String programado = exigir(put_(url + centro, e.token(), Map.of("precio", 45, "desde", manana)), 200)
                .get(0).path("programados").get(0).path("id").asText();
        sinPermisoDeSede(delete_(PRECIOS + "/programados/" + programado, delNorte));
        assertThat(get_(url.substring(0, url.length() - 1), e.token()).cuerpo().toString()).contains(programado);

        String soloCentro = crearPromocion("Centro 10", "DESCUENTO", Map.of("porcentaje", 10,
                "productos", List.of(polo), "sedes", List.of(centro)));
        String ambas = crearPromocion("Ambas 5", "DESCUENTO", Map.of("porcentaje", 5,
                "productos", List.of(polo), "sedes", List.of(centro, norte)));
        sinPermisoDeSede(patch_(PROMOCIONES + "/" + soloCentro + "/estado", delNorte, Map.of("estado", "PAUSADA")));
        sinPermisoDeSede(put_(PROMOCIONES + "/" + ambas, delNorte, promocion("Ambas 50", "DESCUENTO",
                Map.of("porcentaje", 50, "productos", List.of(polo), "sedes", List.of(norte)))));
        assertThat(get_(PROMOCIONES + "/" + soloCentro, e.token()).cuerpo().path("estado").asText())
                .isNotEqualTo("PAUSADA");
        assertThat(get_(PROMOCIONES + "/" + ambas, e.token()).cuerpo().path("porcentaje").decimalValue())
                .isEqualByComparingTo("5");

        // La de su sede, como hoy.
        String soloNorte = exigir(post_(PROMOCIONES, delNorte, promocion("Norte 10", "DESCUENTO",
                Map.of("porcentaje", 10, "productos", List.of(polo), "sedes", List.of(norte)))), 201)
                .path("id").asText();
        assertThat(patch_(PROMOCIONES + "/" + soloNorte + "/estado", delNorte, Map.of("estado", "PAUSADA"))
                .estado()).isEqualTo(200);
    }

    // ---------- Configuración de toda la empresa ----------

    @Test
    void modoDeVentasYPromocionesDeTodaLaEmpresaExigenTodasLasSedes() {
        sinPermisoDeSede(put_(VENTAS + "/configuracion", delNorte, Map.of("modo", "REPORTE_DIARIO")));
        assertThat(get_(VENTAS + "/configuracion?sedeId=" + centro, e.token()).cuerpo().path("modo").asText())
                .isEqualTo("AMBOS");

        sinPermisoDeSede(post_(PROMOCIONES, delNorte, promocion("Todas 20", "DESCUENTO",
                Map.of("porcentaje", 20, "productos", List.of(polo)))));
        String soloNorte = exigir(post_(PROMOCIONES, delNorte, promocion("Norte 10", "DESCUENTO",
                Map.of("porcentaje", 10, "productos", List.of(polo), "sedes", List.of(norte)))), 201)
                .path("id").asText();
        Map<String, Object> sinSedes = new HashMap<>(promocion("Norte 10", "DESCUENTO",
                Map.of("porcentaje", 10, "productos", List.of(polo))));
        sinPermisoDeSede(put_(PROMOCIONES + "/" + soloNorte, delNorte, sinSedes));
        String global = crearPromocion("Todas 5", "DESCUENTO", Map.of("porcentaje", 5, "productos", List.of(polo)));
        sinPermisoDeSede(patch_(PROMOCIONES + "/" + global + "/estado", delNorte, Map.of("estado", "PAUSADA")));

        // Su sede, como hoy.
        assertThat(put_(VENTAS + "/configuracion", delNorte, Map.of("modo", "DETALLADO", "sedeId", norte)).estado())
                .isEqualTo(200);
    }

    // ---------- Idempotencia ----------

    @Test
    void claveDeUnaVentaOUnCobroDeOtraSedeResponde409() {
        Map<String, Object> v = venta(List.of(linea(polo, 1)), null, 40);
        v.put("sedeId", centro);
        Respuesta original = ejecutar(MockMvcRequestBuilders.post(VENTAS).header("Idempotency-Key", "venta-1"),
                e.token(), v);
        assertThat(original.estado()).as(original.cuerpo().toString()).isEqualTo(201);
        Map<String, Object> propia = new HashMap<>(v);
        propia.put("sedeId", norte);
        Respuesta r = ejecutar(MockMvcRequestBuilders.post(VENTAS).header("Idempotency-Key", "venta-1"),
                delNorte, propia);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(409);
        assertThat(r.codigo()).isEqualTo("CONFLICTO");
        assertThat(r.cuerpo().toString()).doesNotContain(original.id().toString());

        vendida(centro, 5, true, null);
        Respuesta cobro = cobro(e.token(), centro, 50, "cobro-1");
        assertThat(cobro.estado()).isEqualTo(201);
        Respuesta otro = cobro(delNorte, norte, 10, "cobro-1");
        assertThat(otro.estado()).as(otro.cuerpo().toString()).isEqualTo(409);
        assertThat(otro.cuerpo().toString()).doesNotContain(cobro.id().toString());
    }
}
