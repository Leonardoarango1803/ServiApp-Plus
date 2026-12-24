package pe.gestion.catalogo;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.plataforma.empresas.MigradorEmpresas;
import pe.gestion.soporte.EsquemaAnterior;
import pe.gestion.soporte.PruebaIntegracion;

/**
 * Cambio facturacion-electronica-sunat, tareas 2.1 y 2.2: afectación al IGV de productos y modelos (alta, edición,
 * vista, búsqueda, herencia a las variantes y migración) y código SUNAT de las unidades de medida.
 */
class AfectacionIgvTest extends PruebaIntegracion {

    @Autowired CatalogoApi catalogo;
    @Autowired MigradorEmpresas migrador;

    private static JsonNode exigir(Respuesta r, int estado) {
        assertThat(r.estado()).as(String.valueOf(r.cuerpo())).isEqualTo(estado);
        return r.cuerpo();
    }

    private static Map<String, Object> producto(String codigo, String nombre, Object precio, String afectacion) {
        Map<String, Object> m = new HashMap<>(Map.of("codigo", codigo, "nombre", nombre, "unidad", "UND",
                "precio", precio, "costo", 1));
        if (afectacion != null) m.put("afectacionIgv", afectacion);
        return m;
    }

    private static void campoInvalido(Respuesta r, String campo) {
        assertThat(r.estado()).as(String.valueOf(r.cuerpo())).isEqualTo(400);
        assertThat(r.codigo()).isEqualTo("VALIDACION");
        assertThat(r.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo(campo);
    }

    @Test
    void arrozExonerado() {
        EmpresaPrueba e = nuevaEmpresa();
        JsonNode arroz = exigir(post_("/api/v1/productos", e.token(),
                producto("ARROZ-1", "Arroz extra 1 kg", 4.20, "EXONERADO")), 201);
        assertThat(arroz.path("afectacionIgv").asText()).isEqualTo("EXONERADO");
        String id = arroz.path("id").asText();
        assertThat(exigir(get_("/api/v1/productos/" + id, e.token()), 200).path("afectacionIgv").asText())
                .isEqualTo("EXONERADO");
        JsonNode busqueda = exigir(get_("/api/v1/productos?q=arroz", e.token()), 200).path("contenido");
        assertThat(busqueda).hasSize(1);
        assertThat(busqueda.get(0).path("afectacionIgv").asText()).isEqualTo("EXONERADO");

        // Lo que ven los otros módulos (ventas lo pasa a cada línea del comprobante).
        CatalogoApi.ProductoInfo info = ContextoEmpresa.ejecutarComo(e.id(),
                () -> catalogo.producto(UUID.fromString(id))).orElseThrow();
        assertThat(info.afectacionIgv()).isEqualTo(CatalogoApi.EXONERADO);
        assertThat(info.precio()).isEqualByComparingTo(new BigDecimal("4.20"));
        assertThat(ContextoEmpresa.ejecutarComo(e.id(), () -> catalogo.porCodigo("ARROZ-1")).orElseThrow()
                .afectacionIgv()).isEqualTo("EXONERADO");

        // Sin indicarla, gravado; un valor desconocido responde 400 en afectacionIgv.
        assertThat(exigir(post_("/api/v1/productos", e.token(), producto("AZU-1", "Azúcar rubia", 3.50, null)), 201)
                .path("afectacionIgv").asText()).isEqualTo("GRAVADO");
        campoInvalido(post_("/api/v1/productos", e.token(), producto("SAL-1", "Sal", 1, "EXENTO")), "afectacionIgv");
        campoInvalido(post_("/api/v1/productos", e.token(), producto("SAL-1", "Sal", 1, "exonerado")),
                "afectacionIgv");

        // Edición: cambia con el valor indicado y se conserva si no se indica.
        JsonNode inafecto = exigir(put_("/api/v1/productos/" + id, e.token(),
                producto("ARROZ-1", "Arroz extra 1 kg", 4.20, "INAFECTO")), 200);
        assertThat(inafecto.path("afectacionIgv").asText()).isEqualTo("INAFECTO");
        JsonNode sinIndicar = exigir(put_("/api/v1/productos/" + id, e.token(),
                producto("ARROZ-1", "Arroz extra 1 kg", 4.30, null)), 200);
        assertThat(sinIndicar.path("afectacionIgv").asText()).isEqualTo("INAFECTO");
        campoInvalido(put_("/api/v1/productos/" + id, e.token(), producto("ARROZ-1", "Arroz", 4.30, "IGV")),
                "afectacionIgv");
        assertThat(filas(baseDe(e.id()), "SELECT afectacion_igv FROM producto WHERE codigo = 'ARROZ-1'").get(0)
                .get("afectacion_igv")).isEqualTo("INAFECTO");
    }

    @Test
    void variantesHeredanLaAfectacionDelModelo() {
        EmpresaPrueba e = nuevaEmpresa();
        String atributo = exigir(post_("/api/v1/atributos-variante", e.token(),
                Map.of("codigo", "TAMANO", "nombre", "Tamaño")), 201).path("id").asText();
        for (String v : List.of("CH", "GR", "ME")) {
            exigir(post_("/api/v1/atributos-variante/" + atributo + "/valores", e.token(),
                    Map.of("codigo", v, "nombre", v)), 201);
        }
        Map<String, Object> datos = new HashMap<>(Map.of("codigo", "AGUA", "nombre", "Agua de mesa", "unidad", "UND",
                "precio", 2.50, "costo", 1, "atributos", List.of("TAMANO"), "afectacionIgv", "INAFECTO"));
        JsonNode modelo = exigir(post_("/api/v1/modelos-producto", e.token(), datos), 201);
        assertThat(modelo.path("afectacionIgv").asText()).isEqualTo("INAFECTO");
        String modeloId = modelo.path("id").asText();
        Map<String, Object> malo = new HashMap<>(datos);
        malo.put("codigo", "AGUA2");
        malo.put("afectacionIgv", "LIBRE");
        campoInvalido(post_("/api/v1/modelos-producto", e.token(), malo), "afectacionIgv");

        // Las variantes generadas toman la afectación del modelo, como el precio.
        JsonNode generadas = exigir(post_("/api/v1/modelos-producto/" + modeloId + "/variantes/generacion", e.token(),
                Map.of("valores", Map.of("TAMANO", List.of("CH", "GR")))), 200).path("creadas");
        assertThat(generadas).hasSize(2);
        generadas.forEach(v -> assertThat(v.path("afectacionIgv").asText()).isEqualTo("INAFECTO"));
        String chica = null;
        String grande = null;
        for (JsonNode v : generadas) {
            if (v.path("codigo").asText().endsWith("-CH")) chica = v.path("id").asText();
            else grande = v.path("id").asText();
        }

        // Una variante puede cambiar la suya.
        JsonNode cambiada = exigir(put_("/api/v1/productos/" + chica, e.token(),
                producto("AGUA-CH", "Agua", 2.50, "GRAVADO")), 200);
        assertThat(cambiada.path("afectacionIgv").asText()).isEqualTo("GRAVADO");

        // El modelo cambia: lo toman las variantes que tenían la del modelo, no la que se cambió.
        datos.put("afectacionIgv", "EXONERADO");
        exigir(put_("/api/v1/modelos-producto/" + modeloId, e.token(), datos), 200);
        assertThat(exigir(get_("/api/v1/productos/" + grande, e.token()), 200).path("afectacionIgv").asText())
                .isEqualTo("EXONERADO");
        assertThat(exigir(get_("/api/v1/productos/" + chica, e.token()), 200).path("afectacionIgv").asText())
                .isEqualTo("GRAVADO");
        JsonNode nueva = exigir(post_("/api/v1/modelos-producto/" + modeloId + "/variantes/generacion", e.token(),
                Map.of("valores", Map.of("TAMANO", List.of("ME")))), 200).path("creadas");
        assertThat(nueva.get(0).path("afectacionIgv").asText()).isEqualTo("EXONERADO");

        // Editar el modelo sin indicarla la conserva.
        datos.remove("afectacionIgv");
        assertThat(exigir(put_("/api/v1/modelos-producto/" + modeloId, e.token(), datos), 200).path("afectacionIgv")
                .asText()).isEqualTo("EXONERADO");
        assertThat(exigir(get_("/api/v1/modelos-producto/" + modeloId, e.token()), 200).path("variantes")
                .findValuesAsText("afectacionIgv")).containsExactlyInAnyOrder("GRAVADO", "EXONERADO", "EXONERADO");
    }

    @Test
    void productosExistentes() {
        EmpresaPrueba e = nuevaEmpresa("BODEGA");
        String base = baseDe(e.id());
        exigir(post_("/api/v1/productos", e.token(), producto("VIEJO-1", "Fideos", 2.10, null)), 201);
        exigir(post_("/api/v1/listas/UNIDAD_MEDIDA", e.token(), Map.of("codigo", "BOLSA", "nombre", "Bolsa")), 201);

        // La empresa vuelve al esquema anterior a la facturación (V1_54) y se migra.
        String sinFacturacion = EsquemaAnterior.SIN_MULTI_SEDE.substring(0,
                EsquemaAnterior.SIN_MULTI_SEDE.indexOf("WHERE version = '1.55';") + "WHERE version = '1.55';".length());
        sql(base, sinFacturacion);
        sql(base, "UPDATE producto SET nombre = 'Fideos canuto'");
        assertThat(filas(base, "SELECT column_name FROM information_schema.columns WHERE table_name = 'producto' "
                + "AND column_name = 'afectacion_igv'")).isEmpty();
        assertThat(migrador.migrar(e.id(), base)).isEqualTo(EsquemaAnterior.ULTIMA);

        // Todos sus productos quedan GRAVADO, y sus unidades con su código SUNAT.
        assertThat(filas(base, "SELECT afectacion_igv FROM producto")).isNotEmpty()
                .allSatisfy(f -> assertThat(f.get("afectacion_igv")).isEqualTo("GRAVADO"));
        JsonNode viejo = exigir(get_("/api/v1/productos?q=fideos", e.token()), 200).path("contenido").get(0);
        assertThat(viejo.path("afectacionIgv").asText()).isEqualTo("GRAVADO");
        Map<String, String> codigos = new HashMap<>();
        exigir(get_("/api/v1/listas/UNIDAD_MEDIDA?incluirInactivos=true", e.token()), 200)
                .forEach(i -> codigos.put(i.path("codigo").asText(), i.path("atributos").path("codigoSunat").asText()));
        assertThat(codigos).containsEntry("UND", "NIU").containsEntry("KG", "KGM").containsEntry("LT", "LTR")
                .containsEntry("PAQ", "PK").containsEntry("BOLSA", "NIU");
    }

    @Test
    void codigoSunatDeLasUnidades() {
        EmpresaPrueba e = nuevaEmpresa("BODEGA");
        String lista = "/api/v1/listas/UNIDAD_MEDIDA";

        // Las unidades globales llegan a la empresa nueva con su código.
        Map<String, JsonNode> items = new HashMap<>();
        exigir(get_(lista, e.token()), 200).forEach(i -> items.put(i.path("codigo").asText(), i));
        assertThat(items.get("UND").path("atributos").path("codigoSunat").asText()).isEqualTo("NIU");
        assertThat(items.get("KG").path("atributos").path("codigoSunat").asText()).isEqualTo("KGM");
        assertThat(items.get("LT").path("atributos").path("codigoSunat").asText()).isEqualTo("LTR");

        // Una unidad propia sin código queda NIU; con código lo conserva; un código mal formado responde 400.
        JsonNode bolsa = exigir(post_(lista, e.token(), Map.of("codigo", "BOLSA", "nombre", "Bolsa")), 201);
        assertThat(bolsa.path("atributos").path("codigoSunat").asText()).isEqualTo("NIU");
        JsonNode kilo = exigir(post_(lista, e.token(), Map.of("codigo", "KILOGRAMO", "nombre", "Kilogramo",
                "atributos", Map.of("codigoSunat", "KGM"))), 201);
        assertThat(kilo.path("atributos").path("codigoSunat").asText()).isEqualTo("KGM");
        campoInvalido(post_(lista, e.token(), Map.of("codigo", "ROLLO", "nombre", "Rollo",
                "atributos", Map.of("codigoSunat", "kgm"))), "codigoSunat");
        campoInvalido(post_(lista, e.token(), Map.of("codigo", "ROLLO", "nombre", "Rollo",
                "atributos", Map.of("codigoSunat", "ROLLO"))), "codigoSunat");
        campoInvalido(post_(lista, e.token(), Map.of("codigo", "ROLLO", "nombre", "Rollo",
                "atributos", Map.of("codigoSunat", 12))), "codigoSunat");

        // Editar sin el código lo conserva; con otro, lo cambia.
        JsonNode editada = exigir(put_(lista + "/items/KILOGRAMO", e.token(), Map.of("nombre", "Kilo fino",
                "atributos", Map.of("nota", "a granel"))), 200);
        assertThat(editada.path("atributos").path("codigoSunat").asText()).isEqualTo("KGM");
        assertThat(editada.path("atributos").path("nota").asText()).isEqualTo("a granel");
        assertThat(exigir(put_(lista + "/items/BOLSA", e.token(), Map.of("atributos", Map.of("codigoSunat", "BG"))),
                200).path("atributos").path("codigoSunat").asText()).isEqualTo("BG");
        campoInvalido(put_(lista + "/items/BOLSA", e.token(), Map.of("atributos", Map.of("codigoSunat", "B"))),
                "codigoSunat");

        // Otras listas no llevan código SUNAT.
        JsonNode otra = exigir(post_("/api/v1/listas/MOTIVO_PRUEBA", e.token(), Map.of("codigo", "OTRO",
                "nombre", "Otro")), 201);
        assertThat(otra.path("atributos").has("codigoSunat")).isFalse();
    }
}
