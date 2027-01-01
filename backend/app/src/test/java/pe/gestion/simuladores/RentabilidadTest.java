package pe.gestion.simuladores;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;

/** Cambio simuladores, tareas 2.2 y 2.3: rentabilidad por producto y categoría, costo, acceso y exportación. */
class RentabilidadTest extends PruebaSimuladores {

    private static final String RENTABILIDAD = SIMULADORES + "/rentabilidad";

    private JsonNode rentabilidad(String filtros) {
        String hoy = Fechas.hoy().toString();
        return exigir(get_(RENTABILIDAD + "?desde=" + hoy + "&hasta=" + hoy + filtros, e.token()), 200);
    }

    private JsonNode fila(JsonNode r, String nombre) {
        return elementos(r.path("filas")).stream().filter(f -> f.path("nombre").asText().equals(nombre))
                .findFirst().orElseThrow();
    }

    @Test
    void rentabilidadPorProductoYCategoria() {
        String ropa = categoria("Ropa", null);
        String polos = categoria("Polos", ropa);
        String gorras = categoria("Gorras", null);
        String polo = producto("POLO", 22, 40, polos, 20);
        String gorra = producto("GORRA", 10, 35, gorras, 20);
        String medias = producto("MEDIAS", 2, 2, null, 20);
        crearCupon("VEINTE", "MONTO", 20, Map.of());

        exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 10, "descuento", 60)), "VEINTE", 320)), 201);
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(gorra, 2), linea(medias, 1)), null, 72)), 201);
        String anulada = exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 1)), null, 40)), 201)
                .path("id").asText();
        exigir(post_(VENTAS + "/" + anulada + "/anulacion", e.token(), Map.of("motivo", "Prueba")), 200);
        // Una compra posterior más cara no cambia el costo de lo ya vendido.
        ingreso(polo, "COMPRA", 10, 30);

        JsonNode r = rentabilidad("");
        assertThat(r.path("agrupar").asText()).isEqualTo("PRODUCTO");
        JsonNode p = fila(r, "Producto POLO");
        assertThat(p.path("posicion").asInt()).isEqualTo(1);
        assertThat(p.path("unidades").decimalValue()).isEqualByComparingTo("10");
        assertThat(p.path("ventaBruta").decimalValue()).isEqualByComparingTo("400.00");
        assertThat(p.path("descuentos").decimalValue()).isEqualByComparingTo("60.00");
        assertThat(p.path("cupon").decimalValue()).isEqualByComparingTo("20.00");
        assertThat(p.path("ventaNeta").decimalValue()).isEqualByComparingTo("320.00");
        assertThat(p.path("costo").decimalValue()).isEqualByComparingTo("220.00");
        assertThat(p.path("margen").decimalValue()).isEqualByComparingTo("100.00");
        assertThat(p.path("margenVenta").decimalValue()).isEqualByComparingTo("31.25");
        assertThat(p.path("margenCosto").decimalValue()).isEqualByComparingTo("45.45");
        assertThat(r.path("totales").path("margen").decimalValue()).isEqualByComparingTo("150.00");

        JsonNode porCategoria = rentabilidad("&agrupar=CATEGORIA");
        assertThat(elementos(porCategoria.path("filas"))).extracting(f -> f.path("nombre").asText())
                .containsExactly("Polos", "Gorras", "Sin categoría");
        assertThat(fila(porCategoria, "Polos").path("participacion").decimalValue()).isEqualByComparingTo("66.67");
        assertThat(fila(porCategoria, "Gorras").path("participacion").decimalValue()).isEqualByComparingTo("33.33");

        // La categoría incluye sus subcategorías.
        assertThat(elementos(rentabilidad("&categoriaId=" + ropa).path("filas")))
                .extracting(f -> f.path("codigo").asText()).containsExactly("POLO");
        assertThat(elementos(rentabilidad("&orden=UNIDADES").path("filas")).get(0).path("codigo").asText())
                .isEqualTo("POLO");

        String ayer = Fechas.hoy().minusDays(1).toString();
        JsonNode vacio = exigir(get_(RENTABILIDAD + "?desde=" + ayer + "&hasta=" + ayer, e.token()), 200);
        assertThat(vacio.path("filas")).isEmpty();
        assertThat(vacio.path("totales").path("margen").decimalValue()).isEqualByComparingTo("0");
        assertThat(get_(RENTABILIDAD + "?agrupar=SEDE", e.token()).estado()).isEqualTo(400);
        assertThat(get_(RENTABILIDAD + "?desde=" + Fechas.hoy() + "&hasta=" + ayer, e.token()).estado())
                .isEqualTo(400);
        assertThat(get_(RENTABILIDAD + "?desde=" + Fechas.hoy().minusDays(400) + "&hasta=" + Fechas.hoy(), e.token())
                .estado()).isEqualTo(400);
        JsonNode porDefecto = exigir(get_(RENTABILIDAD, e.token()), 200);
        assertThat(porDefecto.path("desde").asText()).isEqualTo(Fechas.hoy().minusDays(29).toString());
    }

    @Test
    void exportacionEnCsvYExcel() {
        String polo = producto("POLO", 22, 40, null, 20);
        String gorra = producto("GORRA", 10, 35, null, 20);
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 1), linea(gorra, 1)), null, 75)), 201);
        String hoy = Fechas.hoy().toString();

        Descarga csv = descargar(RENTABILIDAD + "?desde=" + hoy + "&hasta=" + hoy + "&formato=csv");
        assertThat(csv.estado()).isEqualTo(200);
        assertThat(csv.tipo()).startsWith("text/csv");
        assertThat(csv.disposicion()).contains("attachment", ".csv");
        String[] filas = csv.texto().substring(1).split("\r\n");
        assertThat(filas).hasSize(4);
        assertThat(filas[0]).startsWith("Posición,Código,Producto,Unidades");
        assertThat(filas[1]).startsWith("1,GORRA,Producto GORRA,1,35.00,0.00,0.00,35.00,10.00,25.00,71.43,250.00,58.14");
        assertThat(filas[2]).startsWith("2,POLO,Producto POLO,1,40.00");
        assertThat(filas[3]).startsWith(",,Total,2,75.00");

        Descarga xlsx = descargar(RENTABILIDAD + "?desde=" + hoy + "&hasta=" + hoy + "&formato=XLSX");
        assertThat(xlsx.estado()).isEqualTo(200);
        assertThat(xlsx.tipo()).isEqualTo("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        assertThat(xlsx.bytes()[0]).isEqualTo((byte) 'P');
        assertThat(xlsx.bytes()[1]).isEqualTo((byte) 'K');

        Respuesta pdf = get_(RENTABILIDAD + "?formato=pdf", e.token());
        assertThat(pdf.estado()).isEqualTo(400);
        assertThat(pdf.cuerpo().toString()).contains("formato");
    }

    // ---------- Cambio margen-ventas-sin-costo ----------

    @Test
    void rentabilidadYDescargaConVentasSinCosto() {
        String polo = producto("POLO", 22, 40, null, 20);
        String bolsa = producto("BOLSA", 0, 5, null, 20);
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 10), linea(bolsa, 10)), null, 450)), 201);

        JsonNode r = rentabilidad("");
        JsonNode t = r.path("totales");
        assertThat(t.path("ventaNeta").decimalValue()).isEqualByComparingTo("450.00");
        assertThat(t.path("costo").decimalValue()).isEqualByComparingTo("220.00");
        assertThat(t.path("margen").decimalValue()).isEqualByComparingTo("180.00");
        assertThat(t.path("margenVenta").decimalValue()).isEqualByComparingTo("45.00");
        assertThat(t.path("unidadesSinCosto").decimalValue()).isEqualByComparingTo("10");
        assertThat(t.path("ventaNetaSinCosto").decimalValue()).isEqualByComparingTo("50.00");
        JsonNode b = fila(r, "Producto BOLSA");
        assertThat(b.path("posicion").asInt()).isEqualTo(2);
        assertThat(b.path("margen").isNumber()).isFalse();
        assertThat(b.path("ventaNetaSinCosto").decimalValue()).isEqualByComparingTo("50.00");
        assertThat(fila(r, "Producto POLO").path("ventaNetaSinCosto").decimalValue()).isEqualByComparingTo("0");

        String hoy = Fechas.hoy().toString();
        Descarga csv = descargar(RENTABILIDAD + "?desde=" + hoy + "&hasta=" + hoy + "&formato=csv");
        assertThat(csv.estado()).isEqualTo(200);
        String[] filas = csv.texto().substring(1).split("\r\n");
        assertThat(filas).hasSize(4);
        assertThat(filas[0]).endsWith(",Participación %,Venta sin costo");
        assertThat(filas[1]).isEqualTo("1,POLO,Producto POLO,10,400.00,0.00,0.00,400.00,220.00,180.00,45.00,81.82,100.00,0.00");
        assertThat(filas[2]).isEqualTo("2,BOLSA,Producto BOLSA,10,50.00,0.00,0.00,50.00,,,,,,50.00");
        assertThat(filas[3]).isEqualTo(",,Total,20,450.00,0.00,0.00,450.00,220.00,180.00,45.00,81.82,100.00,50.00");
        Descarga xlsx = descargar(RENTABILIDAD + "?desde=" + hoy + "&hasta=" + hoy + "&formato=xlsx");
        assertThat(xlsx.estado()).isEqualTo(200);
    }

    @Test
    void accesoALaRentabilidad() {
        String vendedor = usuario("Vendedor", Set.of("VENTAS:CREAR"));
        assertThat(get_(RENTABILIDAD, vendedor).estado()).isEqualTo(403);
        String analista = usuario("Analista", Set.of("SIMULADORES:VER"));
        assertThat(get_(RENTABILIDAD, analista).estado()).isEqualTo(200);
        desactivarSimuladores();
        assertThat(get_(RENTABILIDAD, e.token()).estado()).isEqualTo(403);
    }

    // ---------- Cambio permiso-costos-y-ganancia ----------

    @Test
    void contadoraSinSimuladores() {
        String polo = producto("POLO", 22, 40, null, 20);
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 1)), null, 40)), 201);
        String contadora = usuario("Contadora", Set.of("VENTAS:REPORTE", "INVENTARIO:COSTOS"));
        JsonNode r = exigir(get_(RENTABILIDAD, contadora), 200);
        assertThat(fila(r, "Producto POLO").path("margen").decimalValue()).isEqualByComparingTo("18.00");
        for (String formato : List.of("csv", "xlsx")) {
            assertThat(estado(RENTABILIDAD + "?formato=" + formato, contadora)).isEqualTo(200);
        }
        for (String ruta : List.of("/escenarios", "/configuracion")) {
            assertThat(get_(SIMULADORES + ruta, contadora).estado()).as(ruta).isEqualTo(403);
        }
        String encargada = usuario("Encargada", Set.of("VENTAS:VER", "VENTAS:REPORTE", "INVENTARIO:VER"));
        assertThat(get_(RENTABILIDAD, encargada).estado()).isEqualTo(403);
        assertThat(get_(RENTABILIDAD + "?formato=csv", encargada).estado()).isEqualTo(403);
        desactivarSimuladores();
        assertThat(get_(RENTABILIDAD, contadora).estado()).isEqualTo(403);
    }

    private int estado(String url, String token) {
        try {
            return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(url)
                    .header("Authorization", "Bearer " + token)).andReturn().getResponse().getStatus();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
