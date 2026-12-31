package pe.gestion.catalogo;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import pe.gestion.plataforma.empresas.MigradorEmpresas;
import pe.gestion.precios.PruebaPrecios;

/** Migración de crear-productos-sin-precio: separa los productos en 0 por si alguna vez se vendieron. */
class ProductosSinPrecioMigracionTest extends PruebaPrecios {

    private static final String MODELOS = "/api/v1/modelos-producto";

    @Autowired
    MigradorEmpresas migrador;

    private String modelo(String codigo, Object precio) {
        return exigir(post_(MODELOS, e.token(), Map.of("codigo", codigo, "nombre", codigo, "unidad", "UND", "costo", 10,
                "precio", precio, "atributos", List.of("TALLA"))), 201).path("id").asText();
    }

    private List<String> variantes(String modelo) {
        return elementos(exigir(post_(MODELOS + "/" + modelo + "/variantes/generacion", e.token(),
                Map.of("valores", Map.of("TALLA", List.of("S", "M")))), 200).path("creadas")).stream()
                .map(v -> v.path("id").asText()).toList();
    }

    private void vender(String producto) {
        ingreso(producto, "INVENTARIO_INICIAL", 5, 10);
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(producto, 1, "precioUnitario", 15)), null, 15)), 201);
    }

    private boolean sinPrecio(String ruta) {
        return exigir(get_(ruta, e.token()), 200).path("sinPrecio").asBoolean();
    }

    @Test
    void losQueEstanEnCeroSeSeparanPorSusVentas() {
        String olvidado = producto("OLVIDADO", 10, 0, null, 5);
        String escrito = producto("ESCRITO", 10, 0, null, null);
        vender(escrito);
        String normal = producto("NORMAL", 10, 20, null, null);
        String sinVender = modelo("SIN-VENDER", 0);
        List<String> nuevas = variantes(sinVender);
        String vendido = modelo("VENDIDO", 0);
        List<String> usadas = variantes(vendido);
        vender(usadas.get(0));
        String conPrecio = modelo("CON-PRECIO", 40);
        // Como quedaba una variante al editarla sin enviar el precio: en 0 y como si fuera un precio propio
        String borrada = variantes(conPrecio).get(0);
        exigir(put_(MODELOS + "/" + conPrecio + "/variantes/" + borrada + "/precio-propio", e.token(),
                Map.of("precio", 0)), 200);

        String base = baseDe(e.id());
        String valores = "SELECT id, precio, costo FROM producto UNION ALL SELECT id, precio, costo FROM modelo ORDER BY id";
        var antes = filas(base, valores);
        sql(base, "ALTER TABLE producto DROP COLUMN sin_precio; ALTER TABLE modelo DROP COLUMN sin_precio;"
                + " DELETE FROM flyway_schema_history WHERE version = '1.75'");
        migrador.migrar(e.id(), base);

        assertThat(filas(base, valores)).isEqualTo(antes);
        assertThat(sinPrecio("/api/v1/productos/" + olvidado)).isTrue();
        assertThat(sinPrecio("/api/v1/productos/" + escrito)).isFalse();
        assertThat(sinPrecio("/api/v1/productos/" + normal)).isFalse();
        assertThat(sinPrecio(MODELOS + "/" + sinVender)).isTrue();
        assertThat(nuevas).allMatch(v -> sinPrecio("/api/v1/productos/" + v));
        assertThat(sinPrecio(MODELOS + "/" + vendido)).isFalse();
        assertThat(sinPrecio("/api/v1/productos/" + usadas.get(0))).isFalse();
        assertThat(sinPrecio("/api/v1/productos/" + usadas.get(1))).isTrue();
        assertThat(sinPrecio(MODELOS + "/" + conPrecio)).isFalse();
        assertThat(sinPrecio("/api/v1/productos/" + borrada)).isTrue();

        // El que tenía ventas se sigue vendiendo, y la variante toma el precio de su modelo al volver a ponerlo
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(escrito, 1, "precioUnitario", 15)), null, 15)), 201);
        exigir(put_(MODELOS + "/" + conPrecio, e.token(), Map.of("codigo", "CON-PRECIO", "nombre", "CON-PRECIO",
                "unidad", "UND", "precio", 40)), 200);
        assertThat(sinPrecio("/api/v1/productos/" + borrada)).isFalse();
    }
}
