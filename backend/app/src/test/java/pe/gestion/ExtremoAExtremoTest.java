package pe.gestion;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.soporte.PruebaIntegracion;

/** Tareas 13.1 y 13.2: flujo completo de dos empresas y cobertura de la documentación OpenAPI. */
class ExtremoAExtremoTest extends PruebaIntegracion {

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping rutas;

    private record Empresa(UUID id, String correo, String tokenEstado, String token) {}

    private Empresa registrarYAprovisionar(String rubro) {
        String ruc = nuevoRuc();
        String correo = "e2e" + ruc + "@empresa.test";
        Respuesta registro = post_("/api/v1/registro", null, solicitudRegistro(ruc, rubro, correo));
        assertThat(registro.estado()).isEqualTo(202);
        UUID id = UUID.fromString(registro.texto("empresaId"));
        return new Empresa(id, correo, registro.texto("tokenEstado"), null);
    }

    private Empresa sesion(Empresa e) {
        Respuesta login = login(e.correo(), CLAVE);
        assertThat(login.estado()).isEqualTo(200);
        assertThat(login.cuerpo().path("empresas").findValuesAsText("id")).containsExactly(e.id().toString());
        Respuesta sel = elegirEmpresa(login, e.id());
        assertThat(sel.estado()).isEqualTo(200);
        return new Empresa(e.id(), e.correo(), e.tokenEstado(), sel.texto("tokenAcceso"));
    }

    @Test
    void dosEmpresasDesdeElRegistroHastaLaVenta() {
        Empresa a = registrarYAprovisionar("FERRETERIA");
        Empresa b = registrarYAprovisionar("BODEGA");
        aprovisionador.procesarPendientes();
        assertThat(estadoRegistro(a.id(), a.tokenEstado()).texto("estado")).isEqualTo("LISTA");
        assertThat(estadoRegistro(b.id(), b.tokenEstado()).texto("estado")).isEqualTo("LISTA");
        a = sesion(a);
        b = sesion(b);

        // Empresa A: producto, stock y venta.
        String tiendaA = get_("/api/v1/almacenes", a.token()).cuerpo().get(0).path("id").asText();
        String producto = post_("/api/v1/productos", a.token(), Map.of("codigo", "CLAVO-2", "nombre", "Clavo 2 pulgadas",
                "unidad", "KG", "costo", 6, "precio", 9)).texto("id");
        assertThat(post_("/api/v1/inventario/ingresos", a.token(), Map.of("almacenId", tiendaA, "motivo", "COMPRA",
                "lineas", List.of(Map.of("productoId", producto, "cantidad", 20, "costoUnitario", 6)))).estado())
                .isEqualTo(201);
        Respuesta venta = post_("/api/v1/ventas", a.token(), Map.of(
                "lineas", List.of(Map.of("productoId", producto, "cantidad", 3)),
                "pagos", List.of(Map.of("medioPago", "EFECTIVO", "monto", 20), Map.of("medioPago", "YAPE", "monto", 7))));
        assertThat(venta.estado()).isEqualTo(201);
        assertThat(venta.decimal("total")).isEqualByComparingTo("27");
        JsonNode stock = get_("/api/v1/inventario/productos/" + producto + "/stock", a.token()).cuerpo();
        assertThat(stock.path("total").decimalValue()).isEqualByComparingTo("17");
        JsonNode kardex = get_("/api/v1/inventario/productos/" + producto + "/kardex", a.token()).cuerpo();
        assertThat(kardex.toString()).contains("INGRESO", "SALIDA");

        // Aislamiento: B no ve ni puede usar el producto de A.
        assertThat(get_("/api/v1/productos/" + producto, b.token()).estado()).isEqualTo(404);
        assertThat(get_("/api/v1/inventario/productos/" + producto + "/stock", b.token()).estado()).isEqualTo(404);
        assertThat(get_("/api/v1/productos", b.token()).cuerpo().path("content")).isEmpty();
        String tiendaB = get_("/api/v1/almacenes", b.token()).cuerpo().get(0).path("id").asText();
        assertThat(post_("/api/v1/inventario/ingresos", b.token(), Map.of("almacenId", tiendaB, "motivo", "COMPRA",
                "lineas", List.of(Map.of("productoId", producto, "cantidad", 1, "costoUnitario", 1)))).estado())
                .isIn(404, 422);
        assertThat(get_("/api/v1/almacenes/" + tiendaA, b.token()).estado()).isEqualTo(404);

        // Acceso por módulo: B desactiva VENTAS y pierde el acceso; A lo conserva.
        assertThat(patch_("/api/v1/modulos/VENTAS", b.token(), Map.of("activo", false)).estado()).isEqualTo(200);
        Respuesta sinModulo = get_("/api/v1/ventas/configuracion", b.token());
        assertThat(sinModulo.estado()).isEqualTo(403);
        assertThat(sinModulo.codigo()).isEqualTo("MODULO_SIN_ACCESO");
        assertThat(get_("/api/v1/ventas/configuracion", a.token()).estado()).isEqualTo(200);
    }

    @Test
    void laDocumentacionOpenApiCubreTodasLasRutas() {
        Set<String> documentadas = new HashSet<>();
        get_("/v3/api-docs", null).cuerpo().path("paths").fieldNames().forEachRemaining(documentadas::add);
        Set<String> expuestas = new HashSet<>();
        rutas.getHandlerMethods().keySet().forEach(info -> info.getPatternValues().stream()
                .filter(p -> p.startsWith("/api/"))
                // OpenAPI documenta {tipo:pedidos|recepciones} como {tipo}.
                .map(p -> p.replaceAll("\\{([^}:]+):[^}]*\\}", "{$1}"))
                .forEach(expuestas::add));
        assertThat(expuestas).isNotEmpty();
        assertThat(documentadas).containsAll(expuestas);
    }

    /** Hay muchas clases con el mismo nombre corto (Anulacion, Linea, CompraDatos): cada ruta documenta la suya. */
    @Test
    void elContratoNoConfundeClasesConElMismoNombre() {
        JsonNode contrato = get_("/v3/api-docs", null).cuerpo();
        assertThat(campos(contrato, "/api/v1/compras")).contains("proveedorId", "lineas").doesNotContain("compraId");
        assertThat(campos(contrato, "/api/v1/prestamos/{id}/compras")).containsExactlyInAnyOrder("compraId", "monto");
    }

    private static Set<String> campos(JsonNode contrato, String ruta) {
        String ref = contrato.path("paths").path(ruta).path("post").path("requestBody").path("content")
                .path("application/json").path("schema").path("$ref").asText();
        Set<String> campos = new HashSet<>();
        contrato.at(ref.substring(1)).path("properties").fieldNames().forEachRemaining(campos::add);
        return campos;
    }
}
