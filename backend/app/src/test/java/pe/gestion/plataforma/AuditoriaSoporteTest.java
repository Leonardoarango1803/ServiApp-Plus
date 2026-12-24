package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Cambio auditoria-y-observabilidad, tarea 4.3: escenarios de plataforma/acceso-soporte sobre la auditoría de la
 * empresa.
 */
class AuditoriaSoporteTest extends PruebaBackoffice {

    private static final String URL = "/api/v1/registros-auditoria";

    private Respuesta abrir(OperadorPrueba op, EmpresaPrueba e, String modo) {
        Respuesta r = post_("/api/v1/plataforma/empresas/" + e.id() + "/soporte", op.token(),
                Map.of("motivo", "Revisar la auditoría", "minutos", 30, "modo", modo));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r;
    }

    private static UUID acceso(Respuesta apertura) {
        return UUID.fromString(apertura.cuerpo().path("acceso").path("id").asText());
    }

    @Test
    void cambioConAccesoCompletoFirmadoPorElOperador() {
        OperadorPrueba op = operador("SOPORTE");
        EmpresaPrueba e = nuevaEmpresa();
        assertThat(put_("/api/v1/parametros/SOPORTE_ESCRITURA", e.token(), Map.of("valor", "true")).estado())
                .isEqualTo(200);
        Respuesta a = abrir(op, e, "COMPLETO");
        UUID acceso = acceso(a);
        String producto = crearProducto(a.texto("token"), "AUD-SOP-1");
        Respuesta precio = put_("/api/v1/productos/" + producto, a.texto("token"), Map.of("codigo", "AUD-SOP-1",
                "nombre", "Producto corregido", "unidad", "UND", "costo", 1, "precio", 3));
        assertThat(precio.estado()).as(precio.cuerpo().toString()).isLessThan(300);

        List<Map<String, Object>> filas = filas(baseDe(e.id()), "SELECT * FROM auditoria WHERE acceso_soporte_id = '"
                + acceso + "' ORDER BY fecha");
        assertThat(filas).isNotEmpty();
        assertThat(filas).allSatisfy(f -> {
            assertThat(f.get("actor")).isEqualTo("SOPORTE");
            assertThat(f.get("operador_id").toString()).isEqualTo(op.id().toString());
            assertThat(f.get("usuario_id")).isNull();
        });
        assertThat(filas).extracting(f -> f.get("ruta"))
                .contains("/api/v1/productos", "/api/v1/productos/" + producto);

        // La empresa lo ve en su auditoría con el nombre del operador y el acceso.
        JsonNode lista = get_(URL + "?usuarioId=" + op.id(), e.token()).cuerpo().path("contenido");
        assertThat(lista.size()).isGreaterThanOrEqualTo(2);
        JsonNode r = lista.get(0);
        assertThat(r.path("actor").asText()).isEqualTo("SOPORTE");
        assertThat(r.path("operadorId").asText()).isEqualTo(op.id().toString());
        assertThat(r.path("operadorNombre").asText()).isEqualTo("Operador SOPORTE");
        assertThat(r.path("accesoSoporteId").asText()).isEqualTo(acceso.toString());
        // Y el registro del acceso incluye la solicitud.
        assertThat(get_("/api/v1/soporte/accesos/" + acceso, e.token()).cuerpo().path("registro")
                .findValuesAsText("ruta")).contains("/api/v1/productos/" + producto);
    }

    @Test
    void consultaConAccesoDeLecturaAbierto() {
        OperadorPrueba op = operador("SOPORTE");
        EmpresaPrueba e = nuevaEmpresa();
        crearProducto(e.token(), "AUD-SOP-2");
        Respuesta a = abrir(op, e, "LECTURA");
        UUID acceso = acceso(a);
        String token = a.texto("token");

        Respuesta lista = get_(URL + "?modulo=INVENTARIO", token);
        assertThat(lista.estado()).as(lista.cuerpo().toString()).isEqualTo(200);
        JsonNode contenido = lista.cuerpo().path("contenido");
        assertThat(contenido.size()).isPositive();
        String registro = contenido.get(0).path("id").asText();
        assertThat(get_(URL + "/" + registro, token).estado()).isEqualTo(200);
        assertThat(get_(URL + "/archivo", token).estado()).isEqualTo(200);

        List<String> rutas = get_("/api/v1/plataforma/soporte/" + acceso, op.token()).cuerpo().path("registro")
                .findValuesAsText("ruta");
        assertThat(rutas).contains(URL, URL + "/" + registro, URL + "/archivo");
    }

    @Test
    void tokenDePlataformaSinAccesoNoObtieneRegistros() {
        OperadorPrueba op = operador("SOPORTE");
        EmpresaPrueba e = nuevaEmpresa();
        crearProducto(e.token(), "AUD-SOP-3");
        String registro = get_(URL, e.token()).cuerpo().path("contenido").get(0).path("id").asText();

        for (String token : List.of(op.token(), tokenOperador())) {
            Respuesta lista = get_(URL, token);
            assertThat(lista.estado()).isGreaterThanOrEqualTo(300);
            assertThat(lista.cuerpo().path("contenido").isMissingNode()).isTrue();
            assertThat(get_(URL + "/" + registro, token).estado()).isGreaterThanOrEqualTo(300);
            assertThat(get_(URL + "/archivo", token).estado()).isGreaterThanOrEqualTo(300);
            // Tampoco hay una ruta de auditoría de empresas bajo la API de plataforma.
            assertThat(get_("/api/v1/plataforma/empresas/" + e.id() + "/registros-auditoria", token).estado())
                    .isGreaterThanOrEqualTo(300);
        }
    }
}
