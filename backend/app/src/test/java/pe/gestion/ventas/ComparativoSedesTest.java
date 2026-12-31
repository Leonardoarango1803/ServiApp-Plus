package pe.gestion.ventas;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.precios.PruebaPrecios;

/** Comparativo de sedes (grupo 7): ventas, ticket, margen, stock, traslados, alcance y módulos inactivos. */
class ComparativoSedesTest extends PruebaPrecios {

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

    /** Cambio permiso-costos-y-ganancia (#30), D7: el margen y los valores al costo son de INVENTARIO:COSTOS. */
    @Test
    void indicadoresAlCostoSoloConElPermiso() {
        String martillo = producto("MART-01", 20, 28, null, 50);
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(martillo, 2)), null, 56)), 201);
        String hoy = Fechas.hoy().toString();
        String consulta = URL + "?desde=" + hoy + "&hasta=" + hoy;

        String encargada = usuario("Encargada", Set.of("VENTAS:VER", "VENTAS:REPORTE"));
        JsonNode suyo = exigir(get_(consulta, encargada), 200);
        assertThat(textos(suyo.path("ocultos"))).containsExactly("MARGEN_BRUTO", "VALOR_STOCK", "VALOR_TRASLADOS");
        assertThat(textos(suyo.path("noDisponibles"))).doesNotContain("MARGEN_BRUTO", "VALOR_STOCK");
        for (JsonNode f : List.of(suyo.path("sedes").get(0), suyo.path("total"))) {
            assertThat(f.path("ventas").decimalValue()).isEqualByComparingTo("56");
            assertThat(f.path("numeroVentas").asInt()).isEqualTo(1);
            assertThat(f.has("margenBruto")).as(f.toString()).isFalse();
            assertThat(f.has("valorStock")).isFalse();
            assertThat(f.path("traslados").has("unidadesEnviadas")).isTrue();
            assertThat(f.path("traslados").has("valorEnviado")).isFalse();
            assertThat(f.path("traslados").has("valorPerdido")).isFalse();
        }

        String contadora = usuario("Contadora", Set.of("VENTAS:VER", "VENTAS:REPORTE", "INVENTARIO:COSTOS"));
        JsonNode completo = exigir(get_(consulta, contadora), 200);
        assertThat(completo.path("ocultos")).isEmpty();
        assertThat(completo.path("total").path("margenBruto").decimalValue()).isEqualByComparingTo("16");
        assertThat(completo.path("total").path("valorStock").decimalValue()).isEqualByComparingTo("960");
        assertThat(completo.path("total").path("traslados").has("valorEnviado")).isTrue();
    }

    private static List<String> textos(JsonNode arreglo) {
        List<String> r = new java.util.ArrayList<>();
        arreglo.forEach(n -> r.add(n.asText()));
        return r;
    }
}
