package pe.gestion;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.precios.PruebaPrecios;

/**
 * Cambio convencion-de-rutas, tarea 3.2: las rutas renombradas responden igual que las anteriores y las anteriores
 * ya no existen.
 */
class RutasApiTest extends PruebaPrecios {

    private record Llamada(String metodo, String url, boolean plataforma) {}

    private Respuesta llamar(Llamada l) {
        String token = l.plataforma() ? tokenOperador() : e.token();
        return switch (l.metodo()) {
            case "GET" -> get_(l.url(), token);
            case "POST" -> post_(l.url(), token, Map.of());
            case "PUT" -> put_(l.url(), token, Map.of());
            default -> throw new IllegalArgumentException(l.metodo());
        };
    }

    @Test
    void lasRutasAnterioresYaNoExisten() {
        String producto = producto("RUT-1", 10, 20, null, 5);
        String promocion = crearPromocion("Rutas", "DESCUENTO", Map.of("porcentaje", 10,
                "productos", List.of(producto)));
        String empresa = e.id().toString();
        List<Llamada> anteriores = List.of(
                new Llamada("POST", "/api/v1/auth/login", false),
                new Llamada("POST", "/api/v1/auth/seleccionar-empresa", false),
                new Llamada("POST", "/api/v1/auth/renovar", false),
                new Llamada("POST", "/api/v1/auth/salir", false),
                new Llamada("GET", "/api/v1/auth/yo", false),
                new Llamada("POST", "/api/v1/plataforma/aprovisionamiento/procesar", true),
                new Llamada("POST", "/api/v1/plataforma/empresas/" + empresa + "/reintentar", true),
                new Llamada("POST", "/api/v1/plataforma/empresas/" + empresa + "/suspender", true),
                new Llamada("POST", "/api/v1/plataforma/empresas/" + empresa + "/prueba/extension", true),
                new Llamada("POST", "/api/v1/plataforma/notificaciones/prueba", true),
                new Llamada("PUT", "/api/v1/plataforma/cronograma-tributario/MENSUAL/2060-01", true),
                new Llamada("POST", "/api/v1/plataforma/planes/PRUEBA/desactivacion", true),
                new Llamada("POST", "/api/v1/promociones/" + promocion + "/pausa", false),
                new Llamada("POST", "/api/v1/promociones/" + promocion + "/reanudacion", false),
                new Llamada("PUT", "/api/v1/listas/UNIDAD_MEDIDA/UND", false),
                new Llamada("GET", "/api/v1/inventario/stock/" + producto, false),
                new Llamada("GET", "/api/v1/inventario/kardex/" + producto, false),
                new Llamada("GET", "/api/v1/inventario/disponibilidad/" + producto, false),
                new Llamada("GET", "/api/v1/proveedores/costos/" + producto, false),
                new Llamada("GET", "/api/v1/compras/compras/" + producto + "/adjuntos", false),
                new Llamada("POST", "/api/v1/simuladores/precio", false),
                new Llamada("POST", "/api/v1/simuladores/promocion", false),
                new Llamada("GET", "/api/v1/avisos/no-leidos", false));
        for (Llamada l : anteriores) {
            assertThat(llamar(l).estado()).as(l.metodo() + " " + l.url()).isEqualTo(404);
        }
        // Una ruta anterior que hoy coincide con la consulta de un recurso por su identificador responde 400.
        assertThat(get_("/api/v1/promociones/reporte", e.token()).estado()).isEqualTo(400);
    }

    @Test
    void sesionConRutasNuevas() {
        Respuesta sesion = login(e.adminCorreo(), CLAVE);
        assertThat(sesion.estado()).isEqualTo(200);
        String acceso = sesion.texto("tokenAcceso");
        Respuesta conEmpresa = put_("/api/v1/auth/sesiones/actual/empresa", acceso, Map.of("empresaId", e.id()));
        assertThat(conEmpresa.estado()).isEqualTo(200);
        JsonNode actual = get_("/api/v1/auth/sesiones/actual", conEmpresa.texto("tokenAcceso")).cuerpo();
        assertThat(actual.path("empresaId").asText()).isEqualTo(e.id().toString());

        Respuesta renovada = post_("/api/v1/auth/sesiones/renovacion", null,
                Map.of("tokenRenovacion", conEmpresa.texto("tokenRenovacion")));
        assertThat(renovada.estado()).isEqualTo(200);
        assertThat(post_("/api/v1/auth/sesiones/cierre", null,
                Map.of("tokenRenovacion", renovada.texto("tokenRenovacion"))).estado()).isEqualTo(204);
        assertThat(post_("/api/v1/auth/sesiones/renovacion", null,
                Map.of("tokenRenovacion", renovada.texto("tokenRenovacion"))).estado()).isEqualTo(401);
    }

    @Test
    void estadoDePromocionYAvisosConRutasNuevas() {
        String producto = producto("RUT-2", 10, 20, null, 5);
        String promocion = crearPromocion("Estado", "DESCUENTO", Map.of("porcentaje", 10,
                "productos", List.of(producto)));
        String url = PROMOCIONES + "/" + promocion + "/estado";
        assertThat(exigir(patch_(url, e.token(), Map.of("estado", "PAUSADA")), 200).path("estado").asText())
                .isEqualTo("PAUSADA");
        assertThat(exigir(patch_(url, e.token(), Map.of("estado", "ACTIVA")), 200).path("estado").asText())
                .isEqualTo("ACTIVA");
        assertThat(patch_(url, e.token(), Map.of("estado", "BORRADA")).estado()).isEqualTo(400);

        String cupon = exigir(post_(CUPONES, e.token(), cupon("RUTAS10", "PORCENTAJE", 10, Map.of())), 201)
                .path("id").asText();
        assertThat(patch_(CUPONES + "/" + cupon + "/estado", e.token(), Map.of("activo", true)).codigo())
                .isEqualTo("CUPON_NO_REACTIVABLE");
        assertThat(exigir(patch_(CUPONES + "/" + cupon + "/estado", e.token(), Map.of("activo", false)), 200)
                .path("activo").asBoolean()).isFalse();

        assertThat(exigir(get_("/api/v1/avisos/cantidad-no-leidos", e.token()), 200).has("noLeidos")).isTrue();
    }
}
