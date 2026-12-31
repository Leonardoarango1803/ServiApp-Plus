package pe.gestion.precios;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.precios.servicio.ProgramadosServicio;

/** Cambio precios-y-promociones, tareas 2.1 a 2.4: historial, márgenes, programados, lotes y acceso. */
class PreciosTest extends PruebaPrecios {

    @Autowired
    ProgramadosServicio programados;

    private Map<String, Object> datosProducto(String codigo, Object costo, Object precio) {
        return new HashMap<>(Map.of("codigo", codigo, "nombre", "Producto " + codigo, "unidad", "UND", "costo", costo,
                "precio", precio));
    }

    private List<JsonNode> historial(String producto) {
        return elementos(exigir(get_(PRECIOS + "/productos/" + producto + "/historial", e.token()), 200));
    }

    private Respuesta cambiar(String producto, Object precio, String motivo, LocalDate desde) {
        Map<String, Object> d = new HashMap<>(Map.of("precio", precio));
        if (motivo != null) d.put("motivo", motivo);
        if (desde != null) d.put("desde", desde.toString());
        return put_(PRECIOS + "/productos/" + producto, e.token(), d);
    }

    private int aplicarProgramados(LocalDate fecha) {
        return ContextoEmpresa.ejecutarComo(e.id(), () -> programados.aplicarVencidos(fecha));
    }

    @Test
    void historialDesdeElCatalogoYConMotivo() {
        String martillo = producto("MART-01", 18, 25, null, null);
        exigir(put_("/api/v1/productos/" + martillo, e.token(), datosProducto("MART-01", 18, 27)), 200);
        List<JsonNode> h = historial(martillo);
        assertThat(h).hasSize(1);
        assertThat(h.get(0).path("anterior").decimalValue()).isEqualByComparingTo("25");
        assertThat(h.get(0).path("nuevo").decimalValue()).isEqualByComparingTo("27");
        assertThat(h.get(0).path("origen").asText()).isEqualTo("CATALOGO");
        assertThat(h.get(0).path("usuarioId").asText()).isNotBlank();
        assertThat(h.get(0).path("registradoEn").asText()).isNotBlank();

        JsonNode p = exigir(cambiar(martillo, 28, "Subió el proveedor", null), 200);
        assertThat(p.path("precio").decimalValue()).isEqualByComparingTo("28");
        h = historial(martillo);
        assertThat(h).hasSize(2);
        assertThat(h.get(0).path("origen").asText()).isEqualTo("CAMBIO");
        assertThat(h.get(0).path("motivo").asText()).isEqualTo("Subió el proveedor");
        // Editar el producto sin cambiar el precio no deja historial.
        exigir(put_("/api/v1/productos/" + martillo, e.token(), datosProducto("MART-01", 18, 28)), 200);
        assertThat(historial(martillo)).hasSize(2);
    }

    @Test
    void margenBajoDespuesDeUnIngresoQueSubeElCosto() {
        String ferreteria = categoria("Ferretería", null);
        String martillos = categoria("Martillos", ferreteria);
        exigir(put_(PRECIOS + "/margenes/categorias/" + ferreteria, e.token(), Map.of("porcentaje", 40)), 200);
        String martillo = producto("MART-01", 18, 28, martillos, 10);
        String serrucho = producto("SERR-01", 10, 20, ferreteria, 5);
        producto("JABON", 2, 2.5, null, 5);
        assertThat(elementos(exigir(get_(PRECIOS + "/margen-bajo?categoriaId=" + ferreteria, e.token()), 200)))
                .isEmpty();

        ingreso(martillo, "COMPRA", 10, 26);
        JsonNode p = precio(martillo);
        assertThat(p.path("costoPromedio").decimalValue()).isEqualByComparingTo("22");
        assertThat(p.path("ultimoCosto").decimalValue()).isEqualByComparingTo("26");
        assertThat(p.path("margenObjetivo").decimalValue()).isEqualByComparingTo("40");
        assertThat(p.path("origenMargen").asText()).isEqualTo("CATEGORIA");

        List<JsonNode> bajos = elementos(exigir(get_(PRECIOS + "/margen-bajo?categoriaId=" + ferreteria, e.token()), 200));
        assertThat(bajos).hasSize(1);
        JsonNode m = bajos.get(0);
        assertThat(m.path("productoId").asText()).isEqualTo(martillo);
        assertThat(m.path("margenReal").decimalValue()).isEqualByComparingTo("27.27");
        assertThat(m.path("margenObjetivo").decimalValue()).isEqualByComparingTo("40");
        assertThat(m.path("precioSugerido").decimalValue()).isEqualByComparingTo("30.80");
        assertThat(m.path("diferencia").decimalValue()).isEqualByComparingTo("2.80");
        // Sin filtro aparece también el jabón (25 % contra el 30 % de la empresa), después del martillo.
        List<JsonNode> todos = elementos(exigir(get_(PRECIOS + "/margen-bajo", e.token()), 200));
        assertThat(todos).extracting(x -> x.path("codigo").asText()).containsExactly("MART-01", "JABON");
        assertThat(serrucho).isNotBlank();

        exigir(put_(PRECIOS + "/margenes", e.token(), Map.of("baseCosto", "ULTIMA_COMPRA", "redondeo", "0.50")), 200);
        p = precio(martillo);
        assertThat(p.path("costoBase").decimalValue()).isEqualByComparingTo("26");
        assertThat(p.path("precioSugerido").decimalValue()).isEqualByComparingTo("36.50");
        assertThat(put_(PRECIOS + "/margenes", e.token(), Map.of("redondeo", "0.25")).estado()).isEqualTo(400);
        assertThat(put_(PRECIOS + "/margenes/productos/" + martillo, e.token(), Map.of("porcentaje", -1)).estado())
                .isEqualTo(400);
    }

    @Test
    void cambiosProgramados() {
        String martillo = producto("MART-01", 18, 28, null, null);
        LocalDate hoy = Fechas.hoy();
        LocalDate manana = hoy.plusDays(1);
        JsonNode p = exigir(cambiar(martillo, 30, "Lista nueva", manana), 200);
        assertThat(p.path("precio").decimalValue()).isEqualByComparingTo("28");
        assertThat(p.path("programados")).hasSize(1);
        assertThat(p.path("programados").get(0).path("desde").asText()).isEqualTo(manana.toString());

        Respuesta duplicado = cambiar(martillo, 31, null, manana);
        assertThat(duplicado.estado()).isEqualTo(409);
        assertThat(duplicado.codigo()).isEqualTo("PRECIO_PROGRAMADO_DUPLICADO");
        assertThat(cambiar(martillo, 31, null, hoy.minusDays(1)).estado()).isEqualTo(400);

        assertThat(aplicarProgramados(hoy)).isZero();
        assertThat(precio(martillo).path("precio").decimalValue()).isEqualByComparingTo("28");
        assertThat(aplicarProgramados(manana)).isEqualTo(1);
        p = precio(martillo);
        assertThat(p.path("precio").decimalValue()).isEqualByComparingTo("30");
        assertThat(p.path("programados")).isEmpty();
        JsonNode ultimo = historial(martillo).get(0);
        assertThat(ultimo.path("origen").asText()).isEqualTo("PROGRAMADO");
        assertThat(ultimo.path("motivo").asText()).isEqualTo("Lista nueva");

        String programado = exigir(cambiar(martillo, 35, null, hoy.plusDays(7)), 200).path("programados").get(0)
                .path("id").asText();
        assertThat(delete_(PRECIOS + "/programados/" + programado, e.token()).estado()).isEqualTo(204);
        assertThat(delete_(PRECIOS + "/programados/" + programado, e.token()).estado()).isEqualTo(409);
        assertThat(precio(martillo).path("programados")).isEmpty();
    }

    @Test
    void cambioEnLotePorCategoriaYConPrecioSugerido() {
        String ferreteria = categoria("Ferretería", null);
        String martillos = categoria("Martillos", ferreteria);
        String martillo = producto("MART-01", 18, 28, martillos, null);
        String serrucho = producto("SERR-01", 10, 20, ferreteria, null);
        String jabon = producto("JABON", 2, 4.5, null, null);

        Map<String, Object> lote = Map.of("categoriaId", ferreteria, "modo", "PORCENTAJE", "porcentaje", 8);
        JsonNode sim = exigir(post_(PRECIOS + "/lotes/simulacion", e.token(), lote), 200);
        assertThat(sim.path("cambian").asInt()).isEqualTo(2);
        JsonNode lineaMartillo = elementos(sim.path("productos")).stream()
                .filter(l -> l.path("productoId").asText().equals(martillo)).findFirst().orElseThrow();
        assertThat(lineaMartillo.path("precioActual").decimalValue()).isEqualByComparingTo("28");
        assertThat(lineaMartillo.path("precioNuevo").decimalValue()).isEqualByComparingTo("30.30");
        assertThat(lineaMartillo.path("margenNuevo").decimalValue()).isEqualByComparingTo("68.33");
        assertThat(precio(martillo).path("precio").decimalValue()).isEqualByComparingTo("28");

        JsonNode aplicado = exigir(post_(PRECIOS + "/lotes", e.token(), lote), 201);
        assertThat(aplicado.path("loteId").asText()).isNotBlank();
        assertThat(precio(martillo).path("precio").decimalValue()).isEqualByComparingTo("30.30");
        assertThat(precio(serrucho).path("precio").decimalValue()).isEqualByComparingTo("21.60");
        assertThat(precio(jabon).path("precio").decimalValue()).isEqualByComparingTo("4.50");
        assertThat(historial(martillo).get(0).path("origen").asText()).isEqualTo("LOTE");

        // Precio sugerido para una lista: el producto sin costo se omite.
        String sinCosto = producto("BOLSA", 0, 0.5, null, null);
        JsonNode sugerido = exigir(post_(PRECIOS + "/lotes", e.token(), Map.of("productoIds",
                List.of(jabon, serrucho, sinCosto), "modo", "SUGERIDO")), 201);
        assertThat(sugerido.path("cambian").asInt()).isEqualTo(2);
        assertThat(sugerido.path("omitidos").asInt()).isEqualTo(1);
        assertThat(precio(jabon).path("precio").decimalValue()).isEqualByComparingTo("2.60");
        assertThat(precio(serrucho).path("precio").decimalValue()).isEqualByComparingTo("13.00");
        assertThat(precio(sinCosto).path("precio").decimalValue()).isEqualByComparingTo("0.50");

        // Lote programado: se aplica el día indicado con origen LOTE.
        LocalDate manana = Fechas.hoy().plusDays(1);
        JsonNode programado = exigir(post_(PRECIOS + "/lotes", e.token(), Map.of("productoIds", List.of(jabon),
                "modo", "PORCENTAJE", "porcentaje", 10, "desde", manana.toString())), 201);
        assertThat(programado.path("programado").asBoolean()).isTrue();
        assertThat(precio(jabon).path("programados").get(0).path("loteId").asText())
                .isEqualTo(programado.path("loteId").asText());
        assertThat(aplicarProgramados(manana)).isEqualTo(1);
        assertThat(precio(jabon).path("precio").decimalValue()).isEqualByComparingTo("2.90");
        assertThat(historial(jabon).get(0).path("origen").asText()).isEqualTo("LOTE");

        assertThat(post_(PRECIOS + "/lotes", e.token(), Map.of("categoriaId", ferreteria, "productoIds", List.of(jabon),
                "modo", "SUGERIDO")).estado()).isEqualTo(400);
    }

    @Test
    void accesoAPrecios() {
        String martillo = producto("MART-01", 18, 28, null, null);
        String vendedor = usuario("Vendedor", Set.of("PRECIOS:VER", "VENTAS:CREAR"));
        assertThat(get_(PRECIOS + "/productos/" + martillo, vendedor).estado()).isEqualTo(200);
        assertThat(post_(PRECIOS + "/lotes", vendedor, Map.of("productoIds", List.of(martillo), "modo", "SUGERIDO"))
                .estado()).isEqualTo(403);
        assertThat(put_(PRECIOS + "/productos/" + martillo, vendedor, Map.of("precio", 30)).estado()).isEqualTo(403);

        desactivarPrecios();
        assertThat(get_(PRECIOS + "/productos/" + martillo, e.token()).estado()).isEqualTo(403);
        // El catálogo sigue guardando el historial con el módulo inactivo.
        exigir(put_("/api/v1/productos/" + martillo, e.token(), datosProducto("MART-01", 18, 29)), 200);
        long cambios = ContextoEmpresa.ejecutarComo(e.id(), () -> catalogo.historialPrecio(
                java.util.UUID.fromString(martillo)).size());
        assertThat(cambios).isEqualTo(1);
    }

    /** Cambio maximo-numeros-en-solicitudes: porcentaje de un lote hasta 1000. */
    @Test
    void porcentajeMaximoDelLote() {
        String polo = producto("POLO-L", 5, 10, null, null);
        Respuesta exagerado = post_(PRECIOS + "/lotes/simulacion", e.token(), Map.of("productoIds", List.of(polo),
                "modo", "PORCENTAJE", "porcentaje", 5000));
        assertThat(exagerado.estado()).as(exagerado.cuerpo().toString()).isEqualTo(400);
        assertThat(exagerado.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("porcentaje");
        JsonNode borde = exigir(post_(PRECIOS + "/lotes/simulacion", e.token(), Map.of("productoIds", List.of(polo),
                "modo", "PORCENTAJE", "porcentaje", 1000)), 200);
        assertThat(borde.path("productos").get(0).path("precioNuevo").decimalValue())
                .isBetween(new java.math.BigDecimal("109"), new java.math.BigDecimal("111"));
    }

    @Autowired
    pe.gestion.catalogo.CatalogoApi catalogo;

    private String sinPrecio(String codigo, Object costo, String categoria) {
        Map<String, Object> p = new HashMap<>(Map.of("codigo", codigo, "nombre", codigo, "unidad", "UND",
                "categoriaId", categoria));
        if (costo != null) p.put("costo", costo);
        return exigir(post_("/api/v1/productos", e.token(), p), 201).path("id").asText();
    }

    /** Cambio crear-productos-sin-precio: lotes, margen bajo y cambios programados. */
    @Test
    void productosSinPrecioEnPrecios() {
        String gorras = categoria("Gorras", null);
        exigir(put_(PRECIOS + "/margenes/categorias/" + gorras, e.token(), Map.of("porcentaje", 40)), 200);
        String gorra = sinPrecio("GORRA", 20, gorras);
        String sinCosto = sinPrecio("SIN-COSTO", null, gorras);
        String visera = producto("VISERA", 10, 20, gorras, null);

        JsonNode p = precio(gorra);
        assertThat(p.path("sinPrecio").asBoolean()).isTrue();
        for (String campo : List.of("precio", "margenReal", "diferencia")) assertThat(p.has(campo)).as(campo).isFalse();
        assertThat(p.path("precioSugerido").decimalValue()).isEqualByComparingTo("28");
        assertThat(elementos(exigir(get_(PRECIOS + "/margen-bajo", e.token()), 200))).isEmpty();

        Map<String, Object> lote = Map.of("categoriaId", gorras, "modo", "PORCENTAJE", "porcentaje", 8);
        for (JsonNode r : List.of(exigir(post_(PRECIOS + "/lotes/simulacion", e.token(), lote), 200),
                exigir(post_(PRECIOS + "/lotes", e.token(), lote), 201))) {
            assertThat(r.path("cambian").asInt()).isEqualTo(1);
            for (JsonNode l : r.path("productos")) {
                if (l.path("productoId").asText().equals(visera)) continue;
                assertThat(l.path("motivo").asText()).isEqualTo("SIN_PRECIO");
                assertThat(l.path("cambia").asBoolean()).isFalse();
                assertThat(l.has("precioActual")).isFalse();
                assertThat(l.has("precioNuevo")).isFalse();
            }
        }
        assertThat(precio(gorra).path("sinPrecio").asBoolean()).isTrue();

        LocalDate manana = Fechas.hoy().plusDays(1);
        exigir(cambiar(sinCosto, 0, "Regalo", manana), 200);
        JsonNode sugerido = exigir(post_(PRECIOS + "/lotes", e.token(), Map.of("productoIds", List.of(gorra, sinCosto),
                "modo", "SUGERIDO")), 201);
        assertThat(sugerido.path("cambian").asInt()).isEqualTo(1);
        p = precio(gorra);
        assertThat(p.path("sinPrecio").asBoolean()).isFalse();
        assertThat(p.path("precio").decimalValue()).isEqualByComparingTo("28");
        assertThat(historial(gorra).get(0).has("anterior")).isFalse();

        // El programado lo completa en su fecha, aunque sea 0
        assertThat(precio(sinCosto).path("sinPrecio").asBoolean()).isTrue();
        assertThat(aplicarProgramados(manana)).isEqualTo(1);
        assertThat(precio(sinCosto).path("sinPrecio").asBoolean()).isFalse();
    }

    /** Un lote de una sede ajusta el precio propio de la sede y omite los que no tienen ninguno. */
    @Test
    void loteDeSedeConProductosSinPrecio() {
        String norte = sedeNorte();
        String gorras = categoria("Gorras", null);
        String conSede = sinPrecio("CON-SEDE", 20, gorras);
        String sinNada = sinPrecio("SIN-NADA", 20, gorras);
        exigir(put_("/api/v1/productos/" + conSede + "/precios-sede/" + norte, e.token(), Map.of("precio", 22)), 200);
        JsonNode bajos = exigir(get_(PRECIOS + "/margen-bajo?sedeId=" + norte, e.token()), 200);
        assertThat(elementos(bajos)).extracting(x -> x.path("codigo").asText()).containsExactly("CON-SEDE");

        JsonNode r = exigir(post_(PRECIOS + "/lotes", e.token(), Map.of("productoIds", List.of(conSede, sinNada),
                "modo", "PORCENTAJE", "porcentaje", 50, "sedeId", norte)), 201);
        assertThat(r.path("cambian").asInt()).isEqualTo(1);
        for (JsonNode l : r.path("productos")) {
            boolean propio = l.path("productoId").asText().equals(conSede);
            assertThat(l.path("cambia").asBoolean()).isEqualTo(propio);
            if (propio) assertThat(l.path("precioNuevo").decimalValue()).isEqualByComparingTo("33");
            else assertThat(l.path("motivo").asText()).isEqualTo("SIN_PRECIO");
        }
        assertThat(precio(conSede).path("sinPrecio").asBoolean()).isTrue();
    }
}
