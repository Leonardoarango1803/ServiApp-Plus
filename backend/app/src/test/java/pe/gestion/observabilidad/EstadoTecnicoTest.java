package pe.gestion.observabilidad;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

import com.fasterxml.jackson.databind.JsonNode;

/** Estado técnico de una empresa para soporte (tarea 5.6). */
class EstadoTecnicoTest extends PruebaObservabilidad {

    private Respuesta estadoTecnico(java.util.UUID empresa, String token) {
        return get_("/api/v1/plataforma/empresas/" + empresa + "/estado-tecnico", token);
    }

    @Test
    void soporteVeElEstadoDeUnaEmpresaConErroresRecientes() throws Exception {
        EmpresaPrueba e = nuevaEmpresa();
        MockHttpServletResponse error = fallo(e.token()).getResponse();
        assertThat(error.getStatus()).isEqualTo(500);
        String idSolicitud = error.getHeader("X-Id-Solicitud");

        Respuesta r = estadoTecnico(e.id(), tokenOperador("SOPORTE"));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        JsonNode c = r.cuerpo();
        assertThat(c.path("estado").asText()).isEqualTo("ACTIVA");
        assertThat(c.path("base").path("disponible").asBoolean()).isTrue();
        assertThat(c.path("base").path("esquema").path("version").asText()).isNotBlank();
        assertThat(c.path("base").path("esquema").path("estado").asText()).isEqualTo("OK");
        assertThat(c.path("pool").path("alcance").asText()).isEqualTo("INSTANCIA");
        assertThat(c.path("pool").path("abierto").asBoolean()).isTrue();
        assertThat(c.path("pool").path("maximo").asInt()).isPositive();
        assertThat(c.path("pool").has("activas")).isTrue();
        assertThat(c.path("pool").has("ociosas")).isTrue();
        assertThat(c.path("solicitudes").path("alcance").asText()).isEqualTo("INSTANCIA");
        assertThat(c.path("solicitudes").path("desde").asText()).isNotBlank();
        assertThat(c.path("solicitudes").path("servidor").asLong()).isEqualTo(1);
        assertThat(c.path("solicitudes").path("total").asLong()).isEqualTo(1);
        assertThat(c.path("ultimoError").path("alcance").asText()).isEqualTo("INSTANCIA");
        assertThat(c.path("ultimoError").path("ruta").asText()).isEqualTo("GET " + RUTA_FALLO);
        assertThat(c.path("ultimoError").path("idSolicitud").asText()).isEqualTo(idSolicitud);
        assertThat(c.path("ultimoError").path("fecha").asText()).isNotBlank();
        assertThat(c.has("ultimoRespaldo")).isFalse();

        // ADMIN también puede, y el último respaldo aparece con su estado.
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/respaldos", tokenOperador(),
                java.util.Map.of("motivo", "Estado técnico")).estado()).isEqualTo(202);
        JsonNode admin = estadoTecnico(e.id(), tokenOperador()).cuerpo();
        assertThat(admin.path("ultimoRespaldo").path("estado").asText()).isEqualTo("EN_CURSO");
        assertThat(admin.path("ultimoRespaldo").path("tipo").asText()).isEqualTo("MANUAL");
    }

    @Test
    void unOperadorDeVentasNoPuedeVerlo() {
        EmpresaPrueba e = nuevaEmpresa();
        Respuesta r = estadoTecnico(e.id(), tokenOperador("VENTAS"));
        assertThat(r.estado()).isEqualTo(403);
        assertThat(estadoTecnico(e.id(), e.token()).estado()).isEqualTo(403);
        assertThat(estadoTecnico(java.util.UUID.randomUUID(), tokenOperador()).estado()).isEqualTo(404);
    }

    @Test
    void conLaBaseDeLaEmpresaCaidaSeDevuelveIgual() {
        EmpresaPrueba e = nuevaEmpresa();
        String base = romperBase(e.id());
        try {
            Respuesta r = estadoTecnico(e.id(), tokenOperador("SOPORTE"));
            assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
            assertThat(r.cuerpo().path("base").path("disponible").asBoolean()).isFalse();
            assertThat(r.cuerpo().path("base").path("esquema").path("version").asText()).isNotBlank();
            assertThat(r.cuerpo().path("pool").path("abierto").asBoolean()).isFalse();
            assertThat(r.cuerpo().path("solicitudes").path("alcance").asText()).isEqualTo("INSTANCIA");
        } finally {
            repararBase(e.id(), base);
        }
    }
}
