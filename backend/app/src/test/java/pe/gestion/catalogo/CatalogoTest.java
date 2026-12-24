package pe.gestion.catalogo;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import pe.gestion.soporte.PruebaIntegracion;

/** Tareas 8.1 y 8.2: escenarios del spec tienda/catalogo-productos. */
class CatalogoTest extends PruebaIntegracion {

    EmpresaPrueba empresa;

    @BeforeEach
    void preparar() {
        empresa = nuevaEmpresa("FERRETERIA");
    }

    private Map<String, Object> producto(String codigo, String nombre, Object costo, Object precio) {
        Map<String, Object> m = new HashMap<>();
        m.put("codigo", codigo);
        m.put("nombre", nombre);
        m.put("unidad", "UND");
        m.put("costo", costo);
        m.put("precio", precio);
        return m;
    }

    @Test
    void altaDeProductoYCodigoDuplicado() {
        Respuesta r = post_("/api/v1/productos", empresa.token(), producto("MART-01", "Martillo 16 oz", 18.00, 25.00));
        assertThat(r.estado()).isEqualTo(201);
        assertThat(r.decimal("margen")).isEqualByComparingTo("7.00");
        assertThat(r.cuerpo().has("advertencias")).isFalse();
        assertThat(get_("/api/v1/productos/" + r.id(), empresa.token()).texto("nombre")).isEqualTo("Martillo 16 oz");

        Respuesta duplicado = post_("/api/v1/productos", empresa.token(), producto("MART-01", "Otro", 1, 2));
        assertThat(duplicado.estado()).isEqualTo(409);
    }

    @Test
    void precioPorDebajoDelCostoSeGuardaConAdvertencia() {
        Respuesta r = post_("/api/v1/productos", empresa.token(), producto("MART-02", "Martillo barato", 18.00, 15.00));
        assertThat(r.estado()).isEqualTo(201);
        assertThat(r.cuerpo().path("advertencias").toString()).contains("MARGEN_NEGATIVO");
    }

    @Test
    void unidadDeMedidaInexistenteSeRechaza() {
        Map<String, Object> p = producto("X-1", "X", 1, 2);
        p.put("unidad", "GALAXIA");
        assertThat(post_("/api/v1/productos", empresa.token(), p).estado()).isEqualTo(400);
    }

    @Test
    void busquedaPorCodigoDeBarrasYBusquedaParcial() {
        Map<String, Object> p = producto("MART-01", "Martillo 16 oz", 18, 25);
        p.put("codigosBarras", List.of("7751234567890"));
        post_("/api/v1/productos", empresa.token(), p);
        post_("/api/v1/productos", empresa.token(), producto("DEST-01", "Destornillador", 5, 8));

        Respuesta porBarras = get_("/api/v1/productos?q=7751234567890", empresa.token());
        assertThat(porBarras.cuerpo().path("total").asLong()).isEqualTo(1);
        assertThat(porBarras.cuerpo().path("contenido").get(0).path("codigo").asText()).isEqualTo("MART-01");

        Respuesta parcial = get_("/api/v1/productos?q=martil", empresa.token());
        assertThat(parcial.cuerpo().path("total").asLong()).isEqualTo(1);
        assertThat(parcial.cuerpo().findValuesAsText("nombre")).contains("Martillo 16 oz");

        // El código de barras es único dentro de la empresa.
        Map<String, Object> otro = producto("MART-03", "Otro martillo", 1, 2);
        otro.put("codigosBarras", List.of("7751234567890"));
        assertThat(post_("/api/v1/productos", empresa.token(), otro).estado()).isEqualTo(409);
    }

    @Test
    void filtroPorCategoriaPadreIncluyeSubcategorias() {
        Respuesta herramientas = post_("/api/v1/categorias", empresa.token(), Map.of("nombre", "Herramientas"));
        Respuesta manuales = post_("/api/v1/categorias", empresa.token(),
                Map.of("nombre", "Manuales", "padreId", herramientas.id()));
        Respuesta pinturas = post_("/api/v1/categorias", empresa.token(), Map.of("nombre", "Pinturas"));

        Map<String, Object> a = producto("H-1", "Taladro", 100, 150);
        a.put("categoriaId", herramientas.id());
        Map<String, Object> b = producto("M-1", "Alicate", 10, 15);
        b.put("categoriaId", manuales.id());
        Map<String, Object> c = producto("P-1", "Esmalte", 20, 30);
        c.put("categoriaId", pinturas.id());
        post_("/api/v1/productos", empresa.token(), a);
        post_("/api/v1/productos", empresa.token(), b);
        post_("/api/v1/productos", empresa.token(), c);

        Respuesta r = get_("/api/v1/productos?categoriaId=" + herramientas.id(), empresa.token());
        assertThat(r.cuerpo().findValuesAsText("codigo")).containsExactlyInAnyOrder("H-1", "M-1");
    }

    @Test
    void presentacionConFactorYDesactivacion() {
        Respuesta p = post_("/api/v1/productos", empresa.token(), producto("CLAVO-1", "Clavo 2 pulg", 0.1, 0.2));
        Respuesta caja = post_("/api/v1/productos/" + p.id() + "/presentaciones", empresa.token(),
                Map.of("nombre", "Caja", "factor", 12));
        assertThat(caja.estado()).isEqualTo(201);
        assertThat(post_("/api/v1/productos/" + p.id() + "/presentaciones", empresa.token(),
                Map.of("nombre", "Bolsa", "factor", 0)).estado()).isEqualTo(400);

        Respuesta inactivo = patch_("/api/v1/productos/" + p.id() + "/estado", empresa.token(), Map.of("activo", false));
        assertThat(inactivo.cuerpo().path("activo").asBoolean()).isFalse();
        assertThat(get_("/api/v1/productos?activo=true&q=CLAVO", empresa.token()).cuerpo().path("total").asLong())
                .isZero();
    }

    @Test
    void unidadEnUsoNoSePuedeEliminarDeLaLista() {
        post_("/api/v1/listas/UNIDAD_MEDIDA", empresa.token(), Map.of("codigo", "ROLLO", "nombre", "Rollo"));
        Map<String, Object> p = producto("CABLE-1", "Cable", 1, 2);
        p.put("unidad", "ROLLO");
        assertThat(post_("/api/v1/productos", empresa.token(), p).estado()).isEqualTo(201);
        Respuesta r = delete_("/api/v1/listas/UNIDAD_MEDIDA/items/ROLLO", empresa.token());
        assertThat(r.estado()).isEqualTo(409);
        assertThat(r.codigo()).isEqualTo("ELEMENTO_EN_USO");
    }
}
