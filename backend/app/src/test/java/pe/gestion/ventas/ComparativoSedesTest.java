package pe.gestion.ventas;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.tiendaweb.PruebaTiendaWeb;

/** Comparativo de sedes (grupo 7): ventas, ticket, margen, stock, traslados, alcance y módulos inactivos. */
class ComparativoSedesTest extends PruebaTiendaWeb {

    private static final String URL = "/api/v1/sedes/comparativo";

    private static JsonNode fila(JsonNode c, String codigo) {
        for (JsonNode f : c.path("sedes")) {
            if (f.path("codigo").asText().equals(codigo)) return f;
        }
        throw new AssertionError("Sin fila de " + codigo + ": " + c);
    }

    @Test
    void dosLocalesConTrasladoYAlcance() {
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "PRO"))
                .estado()).isLessThan(300);
        String miraflores = exigir(post_("/api/v1/sedes", e.token(), Map.of("codigo", "MIRAFLORES",
                "nombre", "Miraflores")), 201).path("id").asText();
        exigir(post_("/api/v1/almacenes", e.token(), Map.of("codigo", "T-MIR", "nombre", "Tienda Miraflores",
                "tipo", "TIENDA", "sedeId", miraflores)), 201);
        String codigoCentro = "PRINCIPAL";
        String martillo = producto("MART-01", 20, 28, null, 50);

        exigir(post_(VENTAS, e.token(), venta(List.of(linea(martillo, 2)), null, 56)), 201);
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(martillo, 1)), null, 28)), 201);
        JsonNode t = exigir(post_("/api/v1/inventario/traslados", e.token(), Map.of("almacenOrigenId", tienda,
                "sedeDestinoId", miraflores, "lineas", List.of(Map.of("productoId", martillo, "cantidad", 10)))), 201);
        exigir(post_("/api/v1/inventario/traslados/" + t.path("id").asText() + "/recepcion", e.token(),
                Map.of("lineas", List.of(Map.of("lineaId", t.path("lineas").get(0).path("id").asText(),
                        "cantidadRecibida", 8, "motivoDiferencia", "DANADO")))), 200);
        Map<String, Object> enMiraflores = new java.util.HashMap<>(venta(List.of(linea(martillo, 1)), null, 28));
        enMiraflores.put("sedeId", miraflores);
        exigir(post_(VENTAS, e.token(), enMiraflores), 201);

        String hoy = Fechas.hoy().toString();
        JsonNode c = exigir(get_(URL + "?desde=" + hoy + "&hasta=" + hoy, e.token()), 200);
        assertThat(c.path("sedes")).hasSize(2);
        assertThat(c.path("noDisponibles")).isEmpty();
        JsonNode centro = fila(c, codigoCentro);
        assertThat(centro.path("ventas").decimalValue()).isEqualByComparingTo("84");
        assertThat(centro.path("numeroVentas").asInt()).isEqualTo(2);
        assertThat(centro.path("ticketPromedio").decimalValue()).isEqualByComparingTo("42");
        assertThat(centro.path("margenBruto").decimalValue()).isEqualByComparingTo("24");
        assertThat(centro.path("valorStock").decimalValue()).isEqualByComparingTo("740");
        assertThat(centro.path("traslados").path("unidadesEnviadas").decimalValue()).isEqualByComparingTo("10");
        assertThat(centro.path("traslados").path("valorEnviado").decimalValue()).isEqualByComparingTo("200");
        JsonNode mira = fila(c, "MIRAFLORES");
        assertThat(mira.path("ventas").decimalValue()).isEqualByComparingTo("28");
        assertThat(mira.path("margenBruto").decimalValue()).isEqualByComparingTo("8");
        assertThat(mira.path("valorStock").decimalValue()).isEqualByComparingTo("140");
        assertThat(mira.path("traslados").path("unidadesRecibidas").decimalValue()).isEqualByComparingTo("8");
        assertThat(mira.path("traslados").path("unidadesPerdidas").decimalValue()).isEqualByComparingTo("2");
        assertThat(mira.path("traslados").path("valorPerdido").decimalValue()).isEqualByComparingTo("40");
        JsonNode total = c.path("total");
        assertThat(total.path("ventas").decimalValue()).isEqualByComparingTo("112");
        assertThat(total.path("numeroVentas").asInt()).isEqualTo(3);
        assertThat(total.path("ticketPromedio").decimalValue()).isEqualByComparingTo("37.33");

        // Rango demasiado largo y filtro por sede.
        assertThat(get_(URL + "?desde=" + Fechas.hoy().minusDays(400) + "&hasta=" + hoy, e.token()).estado())
                .isEqualTo(400);
        assertThat(exigir(get_(URL + "?sedeId=" + miraflores, e.token()), 200).path("sedes")).hasSize(1);

        // Supervisor de MIRAFLORES: su fila y el total igual a ella.
        Set<String> permisos = new HashSet<>();
        get_("/api/v1/auth/sesiones/actual", e.token()).cuerpo().path("permisos").forEach(p -> permisos.add(p.asText()));
        permisos.remove("CONFIGURACION:TODAS_LAS_SEDES");
        String rol = exigir(post_("/api/v1/roles", e.token(), Map.of("nombre", "Supervisor", "permisos", permisos)),
                201).path("id").asText();
        String correo = "supervisor" + e.ruc() + "@empresa.test";
        String usuario = exigir(invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", "Supervisor",
                "claveTemporal", CLAVE, "roles", Set.of(rol))), 201).path("id").asText();
        exigir(put_("/api/v1/usuarios/" + usuario + "/sedes", e.token(), Map.of("sedeIds", List.of(miraflores),
                "sedePorDefectoId", miraflores)), 200);
        String supervisor = tokenEmpresa(correo, CLAVE, e.id());
        JsonNode suyo = exigir(get_(URL + "?desde=" + hoy + "&hasta=" + hoy, supervisor), 200);
        assertThat(suyo.path("sedes")).hasSize(1);
        assertThat(suyo.path("total").path("ventas").decimalValue()).isEqualByComparingTo("28");
        Respuesta ajena = get_(URL + "?sedeId=" + sede, supervisor);
        assertThat(ajena.estado()).isEqualTo(403);
        assertThat(ajena.codigo()).isEqualTo("SEDE_NO_PERMITIDA");

        // Sin el módulo CAJA: las diferencias de caja no están disponibles y lo demás se calcula.
        exigir(patch_("/api/v1/modulos/CAJA", e.token(), Map.of("activo", false)), 200);
        JsonNode sinCaja = exigir(get_(URL + "?desde=" + hoy + "&hasta=" + hoy, e.token()), 200);
        assertThat(sinCaja.path("noDisponibles").toString()).contains("DIFERENCIAS_CAJA");
        assertThat(fila(sinCaja, "MIRAFLORES").path("diferenciasCaja").isValueNode()).isFalse();
        assertThat(fila(sinCaja, "MIRAFLORES").path("ventas").decimalValue()).isEqualByComparingTo("28");
    }

    // ---------- Cambio permiso-costos-y-ganancia ----------

    @Test
    void indicadoresAlCostoSegunElPermiso() {
        planPro();
        String norte = exigir(post_("/api/v1/sedes", e.token(), Map.of("codigo", "NORTE", "nombre", "Norte")), 201)
                .path("id").asText();
        exigir(post_("/api/v1/almacenes", e.token(), Map.of("codigo", "T-NOR", "nombre", "Tienda Norte",
                "tipo", "TIENDA", "sedeId", norte)), 201);
        String martillo = producto("MART-01", 20, 28, null, 50);
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(martillo, 2)), null, 56)), 201);
        exigir(post_("/api/v1/inventario/traslados", e.token(), Map.of("almacenOrigenId", tienda,
                "sedeDestinoId", norte, "lineas", List.of(Map.of("productoId", martillo, "cantidad", 10)))), 201);

        String encargada = usuario("Encargada", Set.of("VENTAS:REPORTE", "CONFIGURACION:TODAS_LAS_SEDES"));
        JsonNode suyo = exigir(get_(URL, encargada), 200);
        assertThat(suyo.path("ocultos")).extracting(JsonNode::asText)
                .containsExactlyInAnyOrder("MARGEN_BRUTO", "VALOR_STOCK", "VALOR_TRASLADOS");
        assertThat(suyo.path("noDisponibles")).isEmpty();
        for (JsonNode f : List.of(fila(suyo, "PRINCIPAL"), fila(suyo, "NORTE"), suyo.path("total"))) {
            for (String campo : List.of("margenBruto", "ventaSinCosto", "valorStock")) {
                assertThat(f.hasNonNull(campo)).as(campo + " en " + f).isFalse();
            }
            for (String campo : List.of("valorEnviado", "valorRecibido", "valorPerdido")) {
                assertThat(f.path("traslados").hasNonNull(campo)).as(campo + " en " + f).isFalse();
            }
            assertThat(f.hasNonNull("diferenciasCaja")).isTrue();
        }
        JsonNode total = suyo.path("total");
        assertThat(total.path("ventas").decimalValue()).isEqualByComparingTo("56");
        assertThat(total.path("ticketPromedio").decimalValue()).isEqualByComparingTo("56");
        assertThat(total.path("traslados").path("unidadesEnviadas").decimalValue()).isEqualByComparingTo("10");

        String contadora = usuario("Contadora", Set.of("VENTAS:REPORTE", "INVENTARIO:COSTOS",
                "CONFIGURACION:TODAS_LAS_SEDES"));
        JsonNode completo = exigir(get_(URL, contadora), 200);
        assertThat(completo.path("ocultos").isArray()).isTrue();
        assertThat(completo.path("ocultos")).isEmpty();
        assertThat(completo.path("total").path("margenBruto").decimalValue()).isEqualByComparingTo("16");
        assertThat(completo.path("total").path("valorStock").decimalValue()).isEqualByComparingTo("760");
        assertThat(completo.path("total").path("traslados").path("valorEnviado").decimalValue())
                .isEqualByComparingTo("200");
    }

    // ---------- Cambio margen-reportes-sin-costo ----------

    private JsonNode deHoy() {
        String hoy = Fechas.hoy().toString();
        return exigir(get_(URL + "?desde=" + hoy + "&hasta=" + hoy, e.token()), 200);
    }

    /** Un número que debe venir en la respuesta. */
    private static java.math.BigDecimal cifra(JsonNode f, String campo) {
        assertThat(f.path(campo).isNumber()).as(campo + " en " + f).isTrue();
        return f.path(campo).decimalValue();
    }

    private static void vacio(JsonNode f, String campo) {
        assertThat(f.path(campo).isNumber()).as(campo + " en " + f).isFalse();
    }

    @Test
    void margenDeUnaSedeConUnProductoSinCosto() {
        String polo = producto("POLO", 22, 40, null, 20);
        String bolsa = producto("BOLSA", 0, 5, null, 20);
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 10), linea(bolsa, 10)), null, 450)), 201);

        JsonNode centro = fila(deHoy(), "PRINCIPAL");
        assertThat(centro.path("ventas").decimalValue()).isEqualByComparingTo("450");
        assertThat(cifra(centro, "margenBruto")).isEqualByComparingTo("180");
        assertThat(cifra(centro, "ventaSinCosto")).isEqualByComparingTo("50");
    }

    @Test
    void sedeSinNingunCostoYElTotal() {
        String norte = sedeNorte();
        String polo = producto("POLO", 22, 40, null, 20);
        String bolsa = producto("BOLSA", 0, 5, null, 20);
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 10), linea(bolsa, 10)), null, 450)), 201);
        surtir(bolsa, norte, 10, 0);
        Map<String, Object> enNorte = new java.util.HashMap<>(venta(List.of(linea(bolsa, 4)), null, 20));
        enNorte.put("sedeId", norte);
        exigir(post_(VENTAS, e.token(), enNorte), 201);

        // Una sede que solo vendió sin costo: margen vacío, y el total suma el de las demás.
        JsonNode c = deHoy();
        JsonNode n = fila(c, "NORTE");
        assertThat(n.path("ventas").decimalValue()).isEqualByComparingTo("20");
        vacio(n, "margenBruto");
        assertThat(cifra(n, "ventaSinCosto")).isEqualByComparingTo("20");
        JsonNode total = c.path("total");
        assertThat(total.path("ventas").decimalValue()).isEqualByComparingTo("470");
        assertThat(cifra(total, "margenBruto")).isEqualByComparingTo("180");
        assertThat(cifra(total, "ventaSinCosto")).isEqualByComparingTo("70");

        // Sin el módulo de inventario los dos quedan vacíos.
        exigir(patch_("/api/v1/modulos/INVENTARIO", e.token(), Map.of("activo", false)), 200);
        JsonNode sinInventario = deHoy();
        assertThat(sinInventario.path("noDisponibles").toString()).contains("MARGEN_BRUTO");
        for (JsonNode f : List.of(fila(sinInventario, "PRINCIPAL"), sinInventario.path("total"))) {
            vacio(f, "margenBruto");
            vacio(f, "ventaSinCosto");
        }
    }

    @Test
    void sedeSinVentasDetalladasTieneMargenCero() {
        sedeNorte();
        String polo = producto("POLO", 22, 40, null, 20);
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 1)), null, 40)), 201);
        JsonNode c = deHoy();
        JsonNode n = fila(c, "NORTE");
        assertThat(cifra(n, "margenBruto")).isEqualByComparingTo("0");
        assertThat(cifra(n, "ventaSinCosto")).isEqualByComparingTo("0");
        assertThat(cifra(c.path("total"), "margenBruto")).isEqualByComparingTo("18");
        assertThat(cifra(c.path("total"), "ventaSinCosto")).isEqualByComparingTo("0");
    }

    @Test
    void margenDeUnPedidoWebSinElEnvio() {
        String polo = producto("POLO", 22, 40, null, 20);
        tiendaLista(polo);
        JsonNode r = registrarOk(pedido("WEB", List.of(lineaPedido(polo, 1)), delivery(), 48));
        String id = idPedido(r.path("numero").asText());
        exigir(post_(PW + "/" + id + "/confirmacion", e.token(), null), 200);
        exigir(patch_(PW + "/" + id + "/estado", e.token(), Map.of("estado", "LISTO")), 200);
        JsonNode entregado = exigir(post_(PW + "/" + id + "/entrega", e.token(), null), 200);
        assertThat(exigir(get_(VENTAS + "/" + entregado.path("ventaId").asText(), e.token()), 200)
                .path("cargoEnvio").decimalValue()).isEqualByComparingTo("8");

        JsonNode centro = fila(deHoy(), "PRINCIPAL");
        assertThat(centro.path("ventas").decimalValue()).isEqualByComparingTo("48");
        assertThat(cifra(centro, "margenBruto")).isEqualByComparingTo("18");
        assertThat(cifra(centro, "ventaSinCosto")).isEqualByComparingTo("0");
    }

    @Test
    void margenConCuponYSinLaVentaDevueltaPorCompleto() {
        String polo = producto("POLO", 22, 40, null, 20);
        crearCupon("VEINTE", "MONTO", 20, Map.of());
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 10)), "VEINTE", 380)), 201);
        JsonNode devuelta = exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 2)), null, 80)), 201);
        exigir(post_(VENTAS + "/" + devuelta.path("id").asText() + "/devoluciones", e.token(), Map.of(
                "motivo", "No le gustó", "lineas", List.of(Map.of("lineaId",
                        devuelta.path("lineas").get(0).path("id").asText(), "cantidad", 2)))), 201);

        JsonNode centro = fila(deHoy(), "PRINCIPAL");
        // 400 - 20 de cupón - 220 de costo; la venta devuelta no suma.
        assertThat(cifra(centro, "margenBruto")).isEqualByComparingTo("160");
        assertThat(cifra(centro, "ventaSinCosto")).isEqualByComparingTo("0");
    }
}
