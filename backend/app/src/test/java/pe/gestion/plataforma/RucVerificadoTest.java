package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Cambio corregir-hallazgos-bajos-seguridad, tarea 5.5 (hallazgo 24): un RUC registrado desde el formulario público
 * queda sin verificar y no impide otro registro; solo un RUC verificado queda reservado.
 */
class RucVerificadoTest extends PruebaBackoffice {

    private Respuesta registroPublico(String ruc, String prefijo) {
        return post_("/api/v1/registro", null, solicitudRegistro(ruc, "GENERAL", prefijo + ruc + "@empresa.test"));
    }

    private UUID registrarPublico(String ruc, String prefijo) {
        Respuesta r = registroPublico(ruc, prefijo);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(202);
        return UUID.fromString(r.texto("empresaId"));
    }

    private Respuesta registroPlataforma(String token, String ruc, String prefijo) {
        return post_("/api/v1/plataforma/empresas", token, Map.of(
                "empresa", solicitudRegistro(ruc, "GENERAL", prefijo + ruc + "@empresa.test"),
                "plan", "PRUEBA", "prioritaria", false));
    }

    private Respuesta verificar(UUID empresa, String token) {
        return post_("/api/v1/plataforma/empresas/" + empresa + "/verificacion-ruc", token, null);
    }

    private static boolean verificado(UUID empresa) {
        return (Boolean) filas(CONTROL, "SELECT ruc_verificado AS v FROM plataforma.empresa WHERE id = '" + empresa
                + "'").get(0).get("v");
    }

    private JsonNode repetido(String token, String ruc) {
        Respuesta r = get_("/api/v1/plataforma/ruc-repetidos", token);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        for (JsonNode grupo : r.cuerpo()) {
            if (grupo.path("ruc").asText().equals(ruc)) return grupo;
        }
        return null;
    }

    @Test
    void registroDesdeLaPlataformaQuedaVerificadoYElPublicoNo() {
        OperadorPrueba ventas = operador("VENTAS");
        String ruc = nuevoRuc();
        Respuesta r = registroPlataforma(ventas.token(), ruc, "v");
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(202);
        assertThat(verificado(r.id())).isTrue();

        UUID publica = registrarPublico(nuevoRuc(), "p");
        assertThat(verificado(publica)).isFalse();
        aprovisionador.procesarPendientes();
    }

    @Test
    void rucSinVerificarNoImpideOtroRegistro() {
        String ruc = nuevoRuc();
        UUID primera = registrarPublico(ruc, "a");
        UUID segunda = registrarPublico(ruc, "b");
        assertThat(segunda).isNotEqualTo(primera);
        assertThat(verificado(primera)).isFalse();
        assertThat(verificado(segunda)).isFalse();
        // Un operador también registra ese RUC: queda como la única empresa con el RUC verificado.
        Respuesta operador = registroPlataforma(tokenOperador(), ruc, "c");
        assertThat(operador.estado()).as(operador.cuerpo().toString()).isEqualTo(202);
        assertThat(verificado(operador.id())).isTrue();
        aprovisionador.procesarPendientes();
    }

    @Test
    void rucVerificadoRechazaOtroRegistro() {
        String ruc = nuevoRuc();
        Respuesta primera = registroPlataforma(tokenOperador(), ruc, "a");
        assertThat(primera.estado()).as(primera.cuerpo().toString()).isEqualTo(202);

        Respuesta publico = registroPublico(ruc, "b");
        assertThat(publico.estado()).isEqualTo(409);
        Respuesta plataforma = registroPlataforma(tokenOperador(), ruc, "c");
        assertThat(plataforma.estado()).isEqualTo(409);
        assertThat(filas(CONTROL, "SELECT 1 FROM plataforma.empresa WHERE ruc = '" + ruc + "'")).hasSize(1);
        assertThat(filas(CONTROL, "SELECT 1 FROM auth.usuario WHERE correo IN ('b" + ruc + "@empresa.test', 'c" + ruc
                + "@empresa.test')")).isEmpty();
        aprovisionador.procesarPendientes();
    }

    @Test
    void verificarAlDuenoLegitimoYLuegoAOtraEmpresa() {
        String ruc = nuevoRuc();
        UUID legitima = registrarPublico(ruc, "a");
        UUID otra = registrarPublico(ruc, "b");
        OperadorPrueba ventas = operador("VENTAS");

        Respuesta r = verificar(legitima, ventas.token());
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        assertThat(r.cuerpo().path("rucVerificado").asBoolean()).isTrue();
        assertThat(verificado(legitima)).isTrue();
        assertThat(verificado(otra)).isFalse();
        JsonNode historial = get_("/api/v1/plataforma/empresas/" + legitima + "/historial?tipo=RUC_VERIFICADO",
                tokenOperador()).cuerpo();
        assertThat(historial.toString()).contains("RUC_VERIFICADO", ruc);

        // Desde ahí el RUC queda reservado.
        assertThat(registroPublico(ruc, "c").estado()).isEqualTo(409);

        // La empresa queda ACTIVA y nadie más puede verificar ese RUC.
        aprovisionador.procesarPendientes();
        assertThat(estado(legitima)).isEqualTo("ACTIVA");
        Respuesta conflicto = verificar(otra, tokenOperador());
        assertThat(conflicto.estado()).isEqualTo(409);
        assertThat(conflicto.codigo()).isEqualTo("RUC_VERIFICADO_EN_OTRA");
        assertThat(verificado(otra)).isFalse();

        // Verificar de nuevo la misma empresa no cambia nada.
        assertThat(verificar(legitima, ventas.token()).estado()).isEqualTo(200);
        assertThat(filas(CONTROL, "SELECT 1 FROM plataforma.empresa_evento WHERE empresa_id = '" + legitima
                + "' AND tipo = 'RUC_VERIFICADO'")).hasSize(1);
    }

    @Test
    void soportePuedeVerLosRepetidosPeroNoVerificar() {
        String ruc = nuevoRuc();
        UUID empresa = registrarPublico(ruc, "a");
        OperadorPrueba soporte = operador("SOPORTE");
        Respuesta r = verificar(empresa, soporte.token());
        assertThat(r.estado()).isEqualTo(403);
        assertThat(verificado(empresa)).isFalse();
        assertThat(get_("/api/v1/plataforma/ruc-repetidos", soporte.token()).estado()).isEqualTo(200);
        aprovisionador.procesarPendientes();
    }

    @Test
    void verificarEmpresaInexistente() {
        assertThat(verificar(UUID.randomUUID(), tokenOperador()).estado()).isEqualTo(404);
    }

    @Test
    void rucRepetidosParaRevision() {
        String ruc = nuevoRuc();
        UUID primera = registrarPublico(ruc, "a");
        UUID segunda = registrarPublico(ruc, "b");
        String unico = nuevoRuc();
        registrarPublico(unico, "c");

        OperadorPrueba ventas = operador("VENTAS");
        JsonNode grupo = repetido(ventas.token(), ruc);
        assertThat(grupo).isNotNull();
        List<String> ids = grupo.path("empresas").findValuesAsText("id");
        assertThat(ids).containsExactly(primera.toString(), segunda.toString());
        for (JsonNode e : grupo.path("empresas")) {
            assertThat(e.path("rucVerificado").asBoolean()).isFalse();
            assertThat(e.path("razonSocial").asText()).isNotBlank();
            assertThat(e.path("estado").asText()).isEqualTo("PENDIENTE");
            assertThat(e.path("registradoEn").asText()).isNotBlank();
        }
        assertThat(repetido(ventas.token(), unico)).isNull();

        // Tras verificar una, el RUC sigue en la lista para revisar la otra.
        assertThat(verificar(primera, ventas.token()).estado()).isEqualTo(200);
        JsonNode despues = repetido(tokenOperador(), ruc);
        assertThat(despues.path("empresas").findValuesAsText("rucVerificado")).containsExactly("true", "false");
        aprovisionador.procesarPendientes();
    }

    @Test
    void empresasRegistradasAntesDelCambioQuedanVerificadas() {
        String base = "migracion_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        sql("postgres", "CREATE DATABASE " + base);
        try {
            Flyway.configure().dataSource(urlBase(base), "postgres", "").locations("classpath:db/control")
                    .target(MigrationVersion.fromVersion("1.23")).load().migrate();
            String activa = UUID.randomUUID().toString();
            String publica = UUID.randomUUID().toString();
            sql(base, "INSERT INTO plataforma.empresa (id, ruc, razon_social, tipo_contribuyente, rubro, correo_contacto,"
                    + " estado, plan_id, nombre_bd) VALUES ('" + activa + "', '20000000011', 'Empresa A', 'RUC20',"
                    + " 'GENERAL', 'a@x.test', 'ACTIVA', '00000000-0000-0000-0000-000000000002', 'emp_a')");
            sql(base, "INSERT INTO plataforma.empresa (id, ruc, razon_social, tipo_contribuyente, rubro, correo_contacto,"
                    + " estado, plan_id, nombre_bd, origen) VALUES ('" + publica + "', '20000000012', 'Empresa B',"
                    + " 'RUC20', 'GENERAL', 'b@x.test', 'PENDIENTE', '00000000-0000-0000-0000-000000000001', 'emp_b',"
                    + " 'REGISTRO')");

            Flyway.configure().dataSource(urlBase(base), "postgres", "").locations("classpath:db/control").load()
                    .migrate();

            assertThat(filas(base, "SELECT ruc_verificado AS v FROM plataforma.empresa"))
                    .hasSize(2).allMatch(f -> Boolean.TRUE.equals(f.get("v")));
            // El índice único reserva solo los RUC verificados.
            assertThat(filas(base, "SELECT indexname FROM pg_indexes WHERE indexname = 'ux_empresa_ruc_verificado'"))
                    .hasSize(1);
        } finally {
            sql("postgres", "DROP DATABASE " + base);
        }
    }
}
