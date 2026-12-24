package pe.gestion.reportes;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Cambio reportes-personalizados, tareas 2.5 y 3.2: catálogo de fuentes y reportes guardados. */
class ReportesTest extends PruebaReportes {

    private Map<String, Object> ventasPorCategoria() {
        return diseno(List.of(col("categoria"), col("ventaNeta", "agregado", "SUMA")), "agrupar", List.of("categoria"));
    }

    @Test
    void catalogoDeFuentes() {
        List<JsonNode> fuentes = elementos(exigir(get_(REPORTES + "/fuentes", e.token()), 200));
        assertThat(fuentes).extracting(f -> f.path("codigo").asText()).contains("VENTAS_LINEAS", "VENTAS",
                "VENTAS_PAGOS", "CUENTAS_POR_COBRAR", "COBROS", "STOCK", "KARDEX", "COMPRAS_LINEAS",
                "CUENTAS_POR_PAGAR", "CAJA_MOVIMIENTOS", "CIERRES_CAJA", "GASTOS");
        JsonNode lineas = fuentes.stream().filter(f -> f.path("codigo").asText().equals("VENTAS_LINEAS"))
                .findFirst().orElseThrow();
        assertThat(lineas.path("campoFecha").asText()).isEqualTo("fecha");
        JsonNode neta = elementos(lineas.path("campos")).stream()
                .filter(c -> c.path("codigo").asText().equals("ventaNeta")).findFirst().orElseThrow();
        assertThat(neta.path("tipo").asText()).isEqualTo("DINERO");
        JsonNode origen = elementos(lineas.path("campos")).stream()
                .filter(c -> c.path("codigo").asText().equals("origenDescuento")).findFirst().orElseThrow();
        assertThat(textos(origen.path("valores"))).containsExactly("PROMOCION", "PERSONAL", "MANUAL", "NINGUNO");
        // La columna SQL de los campos no se expone.
        for (JsonNode f : fuentes) {
            assertThat(f.has("vista")).isFalse();
            for (JsonNode c : elementos(f.path("campos"))) assertThat(c.has("columna")).isFalse();
        }
    }

    @Test
    void usuarioSinPermisoDeCompras() {
        String token = usuario("Vendedor", Set.of("REPORTES:VER", "VENTAS:VER", "INVENTARIO:VER"));
        List<String> codigos = elementos(exigir(get_(REPORTES + "/fuentes", token), 200)).stream()
                .map(f -> f.path("codigo").asText()).toList();
        assertThat(codigos).contains("VENTAS_LINEAS", "VENTAS", "STOCK", "KARDEX")
                .doesNotContain("COMPRAS_LINEAS", "CUENTAS_POR_PAGAR", "CAJA_MOVIMIENTOS", "GASTOS");
        String id = guardar("Compras", "COMPRAS_LINEAS", diseno(List.of(col("producto"))));
        assertThat(post_(REPORTES + "/" + id + "/ejecucion", token, Map.of()).estado()).isEqualTo(403);
    }

    @Test
    void moduloDeLaFuenteInactivo() {
        String id = guardar("Compras", "COMPRAS_LINEAS", diseno(List.of(col("producto"))));
        exigir(post_(REPORTES + "/" + id + "/ejecucion", e.token(), Map.of()), 200);
        desactivar("COMPRAS");
        assertThat(post_(REPORTES + "/" + id + "/ejecucion", e.token(), Map.of()).estado()).isEqualTo(403);
        assertThat(elementos(exigir(get_(REPORTES + "/fuentes", e.token()), 200)))
                .extracting(f -> f.path("codigo").asText()).doesNotContain("COMPRAS_LINEAS", "CUENTAS_POR_PAGAR");
        assertThat(elementos(exigir(get_(REPORTES, e.token()), 200))).isEmpty();
    }

    @Test
    void guardarRepetirYValidar() {
        JsonNode r = exigir(post_(REPORTES, e.token(), reporte("Ventas por categoría", "VENTAS_LINEAS",
                ventasPorCategoria())), 201);
        assertThat(r.path("fuente").asText()).isEqualTo("VENTAS_LINEAS");
        assertThat(r.path("definicion").path("agrupar").get(0).asText()).isEqualTo("categoria");
        assertThat(r.hasNonNull("creadoPor")).isTrue();
        assertThat(r.hasNonNull("creadoEn")).isTrue();

        Respuesta repetido = post_(REPORTES, e.token(), reporte("ventas POR categoría", "VENTAS_LINEAS",
                ventasPorCategoria()));
        assertThat(repetido.estado()).isEqualTo(409);
        assertThat(repetido.codigo()).isEqualTo("REPORTE_DUPLICADO");

        Respuesta talla = post_(REPORTES, e.token(), reporte("Tallas", "VENTAS_LINEAS",
                diseno(List.of(col("producto"), col("talla")))));
        assertThat(talla.estado()).isEqualTo(400);
        assertThat(talla.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("columnas[1].codigo");
        assertThat(talla.cuerpo().path("errores").get(0).path("mensaje").asText()).contains("talla");

        Respuesta fuente = post_(REPORTES, e.token(), reporte("Otra", "PLANILLA", diseno(List.of(col("x")))));
        assertThat(fuente.estado()).isEqualTo(400);
        assertThat(fuente.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("fuente");

        // Cambiar el diseño y el nombre conserva el registro.
        String id = r.path("id").asText();
        JsonNode cambiado = exigir(put_(REPORTES + "/" + id, e.token(), reporte("Ventas por categoría y mes",
                "VENTAS_LINEAS", ventasPorCategoria())), 200);
        assertThat(cambiado.path("nombre").asText()).isEqualTo("Ventas por categoría y mes");
        assertThat(cambiado.hasNonNull("modificadoEn")).isTrue();
    }

    @Test
    void usuarioSoloConVerYFuenteSinPermiso() {
        String ventas = guardar("Ventas por categoría", "VENTAS_LINEAS", ventasPorCategoria());
        String caja = guardar("Egresos", "CAJA_MOVIMIENTOS", diseno(List.of(col("naturaleza"),
                col("monto", "agregado", "SUMA")), "agrupar", List.of("naturaleza")));
        String token = usuario("Lector", Set.of("REPORTES:VER", "VENTAS:VER"));

        assertThat(put_(REPORTES + "/" + ventas, token, reporte("Otro", "VENTAS_LINEAS", ventasPorCategoria()))
                .estado()).isEqualTo(403);
        assertThat(delete_(REPORTES + "/" + ventas, token).estado()).isEqualTo(403);
        assertThat(post_(REPORTES + "/" + ventas + "/duplicado", token, Map.of()).estado()).isEqualTo(403);
        assertThat(post_(REPORTES + "/vista-previa", token, Map.of("fuente", "VENTAS_LINEAS",
                "definicion", ventasPorCategoria())).estado()).isEqualTo(403);
        assertThat(post_(REPORTES + "/" + ventas + "/ejecucion", token, Map.of()).estado()).isEqualTo(200);

        List<String> nombres = elementos(exigir(get_(REPORTES, token), 200)).stream()
                .map(n -> n.path("nombre").asText()).toList();
        assertThat(nombres).containsExactly("Ventas por categoría");
        assertThat(get_(REPORTES + "/" + caja, token).estado()).isEqualTo(403);
        assertThat(elementos(exigir(get_(REPORTES, e.token()), 200))).hasSize(2);
        assertThat(get_(REPORTES, usuario("Sin", Set.of("VENTAS:VER"))).estado()).isEqualTo(403);
    }

    @Test
    void duplicarYEliminar() {
        String id = guardar("Ventas por categoría", "VENTAS_LINEAS", ventasPorCategoria());
        JsonNode copia = exigir(post_(REPORTES + "/" + id + "/duplicado", e.token(), Map.of()), 201);
        assertThat(copia.path("nombre").asText()).isEqualTo("Ventas por categoría (copia)");
        assertThat(copia.path("definicion")).isEqualTo(exigir(get_(REPORTES + "/" + id, e.token()), 200)
                .path("definicion"));
        JsonNode otra = exigir(post_(REPORTES + "/" + id + "/duplicado", e.token(), Map.of()), 201);
        assertThat(otra.path("nombre").asText()).isEqualTo("Ventas por categoría (copia 2)");

        assertThat(delete_(REPORTES + "/" + id, e.token()).estado()).isEqualTo(204);
        assertThat(get_(REPORTES + "/" + id, e.token()).estado()).isEqualTo(404);
        assertThat(elementos(exigir(get_(REPORTES, e.token()), 200))).hasSize(2);
    }
}
