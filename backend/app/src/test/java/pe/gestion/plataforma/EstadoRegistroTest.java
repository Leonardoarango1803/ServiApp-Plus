package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import pe.gestion.soporte.PruebaIntegracion;

/**
 * Cambio corregir-hallazgos-bajos-seguridad, tarea 5.5 (hallazgo 25): la consulta del estado del registro exige el
 * token del registro y responde solo EN_PROCESO, LISTA o FALLIDA.
 */
class EstadoRegistroTest extends PruebaIntegracion {

    private static final String MENSAJE_FALLIDA =
            "No pudimos preparar la empresa. El equipo de la plataforma ya fue avisado.";

    private Respuesta registrarPublico() {
        String ruc = nuevoRuc();
        Respuesta r = post_("/api/v1/registro", null, solicitudRegistro(ruc, "GENERAL", "estado" + ruc + "@empresa.test"));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(202);
        return r;
    }

    private static UUID id(Respuesta registro) {
        return UUID.fromString(registro.texto("empresaId"));
    }

    private static String token(Respuesta registro) {
        return registro.texto("tokenEstado");
    }

    private static void noEncontrado(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(404);
        assertThat(r.codigo()).isEqualTo("REGISTRO_NO_ENCONTRADO");
        assertThat(r.cuerpo().toString()).doesNotContain("PENDIENTE", "ACTIVA");
    }

    private static void activadaHace(UUID empresa, int horas) {
        sql(CONTROL, "UPDATE plataforma.empresa SET activada_en = now() - interval '" + horas + " hours' WHERE id = '"
                + empresa + "'");
    }

    @Test
    void registroValidoDevuelveTokenYConsultaEnProceso() {
        Respuesta r = registrarPublico();
        assertThat(r.texto("estado")).isEqualTo("EN_PROCESO");
        assertThat(token(r)).isNotBlank();
        // Solo se guarda la huella del token.
        String huella = (String) filas(CONTROL, "SELECT hash_token_registro AS h FROM plataforma.empresa WHERE id = '"
                + id(r) + "'").get(0).get("h");
        assertThat(huella).hasSize(64).isNotEqualTo(token(r));

        Respuesta estado = estadoRegistro(id(r), token(r));
        assertThat(estado.estado()).isEqualTo(200);
        assertThat(estado.texto("estado")).isEqualTo("EN_PROCESO");
        assertThat(estado.texto("registradoEn")).isNotBlank();
        assertThat(estado.cuerpo().has("error")).isFalse();
        aprovisionador.procesarPendientes();
    }

    @Test
    void consultaSinTokenOConTokenEquivocado() {
        Respuesta r = registrarPublico();
        noEncontrado(estadoRegistro(id(r), null));
        noEncontrado(estadoRegistro(id(r), ""));
        noEncontrado(estadoRegistro(id(r), token(r) + "x"));
        aprovisionador.procesarPendientes();
    }

    @Test
    void tokenDeOtraEmpresaRespondeIgualQueUnaInexistente() {
        Respuesta a = registrarPublico();
        Respuesta b = registrarPublico();
        Respuesta conTokenAjeno = estadoRegistro(id(a), token(b));
        Respuesta inexistente = estadoRegistro(UUID.randomUUID(), token(b));
        noEncontrado(conTokenAjeno);
        noEncontrado(inexistente);
        assertThat(conTokenAjeno.texto("detail")).isEqualTo(inexistente.texto("detail"));
        // Con su propio token cada una sí se consulta.
        assertThat(estadoRegistro(id(b), token(b)).estado()).isEqualTo(200);
        aprovisionador.procesarPendientes();
    }

    @Test
    void empresaRegistradaPorLaPlataformaNoTieneConsultaPublica() {
        String ruc = nuevoRuc();
        Respuesta r = post_("/api/v1/plataforma/empresas", tokenOperador(), Map.of(
                "empresa", solicitudRegistro(ruc, "GENERAL", "plataforma" + ruc + "@empresa.test"),
                "plan", "PRUEBA", "prioritaria", false));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(202);
        assertThat(r.cuerpo().has("tokenEstado")).isFalse();
        noEncontrado(estadoRegistro(r.id(), null));
        noEncontrado(estadoRegistro(r.id(), "cualquiera"));
        aprovisionador.procesarPendientes();
    }

    @Test
    void listaHastaUnDiaDespuesDeActivarse() {
        Respuesta r = registrarPublico();
        aprovisionador.procesarPendientes();
        Respuesta lista = estadoRegistro(id(r), token(r));
        assertThat(lista.texto("estado")).isEqualTo("LISTA");
        assertThat(lista.cuerpo().toString()).doesNotContain("ACTIVA");

        activadaHace(id(r), 23);
        assertThat(estadoRegistro(id(r), token(r)).texto("estado")).isEqualTo("LISTA");
        activadaHace(id(r), 25);
        noEncontrado(estadoRegistro(id(r), token(r)));
    }

    @Test
    void empresaSuspendidaPocoDespuesDeActivarseSigueLista() {
        Respuesta r = registrarPublico();
        aprovisionador.procesarPendientes();
        activadaHace(id(r), 3);
        assertThat(post_("/api/v1/plataforma/empresas/" + id(r) + "/suspension", tokenOperador(),
                Map.of("motivo", "Prueba del estado del registro")).texto("estado")).isEqualTo("SUSPENDIDA");

        Respuesta estado = estadoRegistro(id(r), token(r));
        assertThat(estado.estado()).isEqualTo(200);
        assertThat(estado.texto("estado")).isEqualTo("LISTA");
        assertThat(estado.cuerpo().toString()).doesNotContain("SUSPENDIDA");
    }

    @Test
    void aprovisionamientoFallidoConMensajeGenerico() {
        Respuesta r = registrarPublico();
        UUID id = id(r);
        // Se fuerza la falla: la base ya existe con una tabla que choca con una migración.
        sql("postgres", "CREATE DATABASE " + baseDe(id));
        sql(baseDe(id), "CREATE TABLE categoria (x INT)");
        aprovisionador.procesarPendientes();

        Respuesta estado = estadoRegistro(id, token(r));
        assertThat(estado.estado()).isEqualTo(200);
        assertThat(estado.texto("estado")).isEqualTo("FALLIDA");
        assertThat(estado.texto("mensaje")).isEqualTo(MENSAJE_FALLIDA);
        assertThat(estado.cuerpo().has("error")).isFalse();
        assertThat(estado.cuerpo().toString()).doesNotContain("ERROR_APROVISIONAMIENTO", "categoria");

        // Se deja la empresa aprovisionada para no dejar fallas en la base compartida.
        sql(baseDe(id), "DROP TABLE categoria");
        assertThat(post_("/api/v1/plataforma/empresas/" + id + "/reintento-aprovisionamiento", tokenOperador(), null)
                .estado()).isEqualTo(200);
        aprovisionador.procesarPendientes();
        assertThat(estadoRegistro(id, token(r)).texto("estado")).isEqualTo("LISTA");
    }
}
