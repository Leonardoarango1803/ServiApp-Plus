package pe.gestion.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.soporte.PruebaIntegracion;

/** Cambio recuperar-contrasena: el enlace que pide la persona y el que pide un operador ADMIN. */
@ExtendWith(OutputCaptureExtension.class)
class RecuperacionContrasenaTest extends PruebaIntegracion {

    private static final String NUEVA = "MiClaveNueva9";
    private static final String MOTIVO = "Llamó porque olvidó su contraseña";
    private static final String PLATAFORMA = "/api/v1/plataforma";

    @Autowired
    RecuperacionApi recuperacion;

    @AfterEach
    void correoComoSiempre() {
        correoPlataforma.configurado.set(true);
        correoPlataforma.fallosPendientes.set(0);
    }

    // ---------- Ayudantes ----------

    /** Espera lo que ocurre después de responder: una tarea por solicitud. */
    private Respuesta esperando(java.util.function.Supplier<Respuesta> solicitud) {
        long antes = recuperacion.tareasTerminadas();
        Respuesta r = solicitud.get();
        hastaTerminar(antes + 1);
        return r;
    }

    private void hastaTerminar(long tareas) {
        hasta("la tarea no terminó", () -> recuperacion.tareasTerminadas() >= tareas);
    }

    private static void hasta(String que, java.util.function.BooleanSupplier listo) {
        long limite = System.nanoTime() + 9_000_000_000L;
        while (!listo.getAsBoolean()) {
            assertThat(System.nanoTime()).as(que).isLessThan(limite);
            Thread.onSpinWait();
        }
    }

    private Respuesta pedir(String correo) {
        return esperando(() -> post_("/api/v1/auth/recuperacion", null, Map.of("correo", correo)));
    }

    private String enlace(String correo) {
        assertThat(pedir(correo).estado()).isEqualTo(202);
        return correoPlataforma.ultimoToken(correo);
    }

    private Respuesta usar(String token, String clave) {
        return post_("/api/v1/auth/contrasena", null, Map.of("token", token, "clave", clave));
    }

    private Respuesta usarYAvisar(String token, String clave) {
        return esperando(() -> usar(token, clave));
    }

    private List<String> asuntos(String correo) {
        synchronized (correoPlataforma.enviados) {
            return correoPlataforma.enviados.stream().filter(m -> m.para().equalsIgnoreCase(correo))
                    .map(m -> m.asunto()).toList();
        }
    }

    private static void noVigente(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(410);
        assertThat(r.codigo()).isEqualTo("ENLACE_NO_VIGENTE");
    }

    private Respuesta paraAdministrador(UUID empresa, String token) {
        return post_(PLATAFORMA + "/empresas/" + empresa + "/administrador/recuperacion", token,
                Map.of("motivo", MOTIVO));
    }

    private Respuesta paraOperador(String id, String token) {
        return post_(PLATAFORMA + "/operadores/" + id + "/recuperacion", token, Map.of("motivo", MOTIVO));
    }

    private JsonNode eventos(UUID empresa) {
        return get_(PLATAFORMA + "/empresas/" + empresa + "/historial?tipo=RECUPERACION", tokenOperador()).cuerpo()
                .path("contenido");
    }

    private Respuesta pendiente(String correo, String entrega) {
        Respuesta r = post_(PLATAFORMA + "/empresas", tokenOperador(), Map.of("empresa",
                solicitudRegistro(nuevoRuc(), "GENERAL", correo), "plan", "PRUEBA", "prioritaria", false,
                "entrega", entrega));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(202);
        return r;
    }

    private String correoNuevo() {
        return "ana" + nuevoRuc() + "@ejemplo.test";
    }

    // ---------- La propia persona ----------

    @Test
    void contrasenaOlvidada(CapturedOutput salida) {
        EmpresaPrueba e = nuevaEmpresa();
        String correo = e.adminCorreo();
        String uno = login(correo, CLAVE).renovacion();
        String dos = login(correo, CLAVE).renovacion();
        String token = enlace(correo);
        assertThat(filas(CONTROL, "SELECT hash_token FROM auth.enlace_contrasena").toString()).doesNotContain(token);

        // Pedirlo, aunque lo haga otra persona, no cambia nada.
        assertThat(login(correo, CLAVE).estado()).isEqualTo(200);
        uno = renovar(uno).renovacion();
        assertThat(uno).isNotNull();

        sql(CONTROL, "UPDATE auth.enlace_contrasena SET expira_en = expira_en - interval '20 minutes' WHERE usuario_id = "
                + "(SELECT id FROM auth.usuario WHERE correo = '" + correo + "')");
        Respuesta r = usarYAvisar(token, NUEVA);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(204);
        assertThat(login(correo, NUEVA).estado()).isEqualTo(200);
        assertThat(login(correo, CLAVE).estado()).isEqualTo(401);
        assertThat(renovar(uno).estado()).isEqualTo(401);
        assertThat(renovar(dos).estado()).isEqualTo(401);
        assertThat(asuntos(correo)).containsExactly("Recupera tu contraseña", "Tu contraseña cambió");
        noVigente(usar(token, "OtraClave555"));
        assertThat(salida.getAll()).doesNotContain(token);
    }

    @Test
    void laMismaRespuestaConYSinCuenta() {
        String correo = nuevaEmpresa().adminCorreo();
        String inexistente = correoNuevo();
        Respuesta con = pedir(correo);
        Respuesta sin = pedir(inexistente);
        assertThat(sin.estado()).isEqualTo(con.estado()).isEqualTo(202);
        assertThat(sin.cuerpo()).isEqualTo(con.cuerpo());
        assertThat(asuntos(inexistente)).isEmpty();

        sql(CONTROL, "UPDATE auth.usuario SET activo = false WHERE correo = '" + correo + "'");
        assertThat(pedir(correo).cuerpo()).isEqualTo(con.cuerpo());
        assertThat(asuntos(correo)).hasSize(1);
        assertThat(post_("/api/v1/auth/recuperacion", null, Map.of("correo", "no-es-un-correo")).estado())
                .isEqualTo(400);
    }

    @Test
    void enlaceVencido() {
        String correo = nuevaEmpresa().adminCorreo();
        String token = enlace(correo);
        sql(CONTROL, "UPDATE auth.enlace_contrasena SET expira_en = expira_en - interval '2 hours' WHERE usuario_id = "
                + "(SELECT id FROM auth.usuario WHERE correo = '" + correo + "')");
        noVigente(usar(token, NUEVA));
        assertThat(login(correo, CLAVE).estado()).isEqualTo(200);
    }

    @Test
    void cuartoPedidoEnUnaHora() {
        EmpresaPrueba e = nuevaEmpresa();
        String correo = e.adminCorreo();
        String primero = enlace(correo);
        String segundo = enlace(correo);
        String tercero = enlace(correo);
        Respuesta cuarto = pedir(correo);
        assertThat(cuarto.estado()).isEqualTo(202);
        assertThat(asuntos(correo)).hasSize(3);

        // El operador sí se entera, y su pedido cuenta para el mismo máximo.
        Respuesta operador = paraAdministrador(e.id(), tokenOperador());
        assertThat(operador.estado()).isEqualTo(429);
        assertThat(operador.codigo()).isEqualTo("DEMASIADOS_ENVIOS");
        assertThat(eventos(e.id())).isEmpty();

        noVigente(usar(primero, NUEVA));
        noVigente(usar(segundo, NUEVA));
        assertThat(usarYAvisar(tercero, NUEVA).estado()).isEqualTo(204);

        sql(CONTROL, "UPDATE auth.enlace_contrasena SET creado_en = creado_en - interval '61 minutes' WHERE usuario_id = "
                + "(SELECT id FROM auth.usuario WHERE correo = '" + correo + "')");
        assertThat(paraAdministrador(e.id(), tokenOperador()).estado()).isEqualTo(202);
    }

    @Test
    void dosPedidosALaVezNoPasanElMaximoNiDemoranLaRespuesta() {
        String correo = nuevaEmpresa().adminCorreo();
        enlace(correo);
        enlace(correo);
        long antes = recuperacion.tareasTerminadas();
        java.util.concurrent.atomic.AtomicBoolean respondio = new java.util.concurrent.atomic.AtomicBoolean();
        java.util.function.Supplier<Respuesta> pedido = () -> post_("/api/v1/auth/recuperacion", null,
                Map.of("correo", correo));
        List<Respuesta> r = conLaFilaRetenida("auth.usuario WHERE correo = '" + correo + "'", () -> {
            Respuesta x = pedido.get();
            respondio.set(true);
            return x;
        }, () -> {
            // La fila sigue retenida: el primer pedido ya respondió sin haber podido mirar la cuenta.
            hasta("respondió después de buscar la cuenta", respondio::get);
            return pedido.get();
        });
        assertThat(r).extracting(Respuesta::estado).containsExactly(202, 202);
        hastaTerminar(antes + 2);
        assertThat(asuntos(correo)).hasSize(3);
    }

    @Test
    void unEnvioQueFallaNoCuentaNiAnulaElAnterior(CapturedOutput salida) {
        EmpresaPrueba e = nuevaEmpresa();
        String correo = e.adminCorreo();
        String primero = enlace(correo);
        correoPlataforma.fallosPendientes.set(3);
        for (int i = 0; i < 3; i++) assertThat(pedir(correo).estado()).isEqualTo(202);
        assertThat(asuntos(correo)).hasSize(1);
        assertThat(salida.getAll()).contains("No se pudo enviar el enlace de recuperación a la cuenta")
                .doesNotContain(primero).doesNotContain("token=");
        assertThat(usar(primero, "corta").estado()).as("sigue vigente").isEqualTo(400);
        assertThat(paraAdministrador(e.id(), tokenOperador()).estado()).isEqualTo(202);
        noVigente(usar(primero, NUEVA));
    }

    @Test
    void sinElNombreQuePudoEscribirOtraPersona() {
        String correo = nuevaEmpresa().adminCorreo();
        sql(CONTROL, "UPDATE auth.usuario SET nombre = 'Entra a sitio-malo.test' WHERE correo = '" + correo + "'");
        assertThat(usarYAvisar(enlace(correo), NUEVA).estado()).isEqualTo(204);
        synchronized (correoPlataforma.enviados) {
            assertThat(correoPlataforma.enviados.stream().filter(m -> m.para().equals(correo)).toList()).hasSize(2)
                    .allSatisfy(m -> assertThat(m.texto() + m.html()).startsWith("Hola,").doesNotContain("sitio-malo"));
        }
        // Verificado, ya es su nombre.
        assertThat(pedir(correo).estado()).isEqualTo(202);
        synchronized (correoPlataforma.enviados) {
            assertThat(correoPlataforma.enviados.getLast().texto()).startsWith("Hola Entra a");
        }
    }

    @Test
    void cuentaBloqueadaPorIntentos() {
        String correo = nuevaEmpresa().adminCorreo();
        for (int i = 0; i < 5; i++) login(correo, "mala" + i);
        assertThat(login(correo, CLAVE).estado()).isEqualTo(401);
        assertThat(usarYAvisar(enlace(correo), NUEVA).estado()).isEqualTo(204);
        assertThat(login(correo, NUEVA).estado()).isEqualTo(200);
    }

    @Test
    void cuentaDelRegistroPublico() {
        String correo = nuevaEmpresa().adminCorreo();
        Map<String, Object> otra = new HashMap<>(Map.of("empresa", solicitudRegistro(nuevoRuc(), "GENERAL", correo),
                "plan", "PRUEBA", "prioritaria", false));
        assertThat(post_(PLATAFORMA + "/empresas", tokenOperador(), otra).codigo()).isEqualTo("CORREO_NO_VERIFICADO");
        assertThat(usarYAvisar(enlace(correo), NUEVA).estado()).isEqualTo(204);
        assertThat(post_(PLATAFORMA + "/empresas", tokenOperador(), otra).estado()).isEqualTo(202);
    }

    @Test
    void elAvisoQueFallaNoDeshaceElCambio() {
        String correo = nuevaEmpresa().adminCorreo();
        String token = enlace(correo);
        correoPlataforma.fallosPendientes.set(1);
        assertThat(usarYAvisar(token, NUEVA).estado()).isEqualTo(204);
        assertThat(login(correo, NUEVA).estado()).isEqualTo(200);
        assertThat(asuntos(correo)).containsExactly("Recupera tu contraseña");
    }

    @Test
    void plataformaSinCorreo() {
        EmpresaPrueba e = nuevaEmpresa();
        correoPlataforma.configurado.set(false);
        for (String correo : List.of(e.adminCorreo(), correoNuevo())) {
            Respuesta r = post_("/api/v1/auth/recuperacion", null, Map.of("correo", correo));
            assertThat(r.estado()).isEqualTo(422);
            assertThat(r.codigo()).isEqualTo("CORREO_NO_CONFIGURADO");
        }
        assertThat(paraAdministrador(e.id(), tokenOperador()).codigo()).isEqualTo("CORREO_NO_CONFIGURADO");
    }

    @Test
    void elMismoEnlaceDosVecesALaVez() {
        String correo = nuevaEmpresa().adminCorreo();
        String token = enlace(correo);
        long antes = recuperacion.tareasTerminadas();
        List<Respuesta> r = conLaFilaRetenida("auth.usuario WHERE correo = '" + correo + "'",
                () -> usar(token, NUEVA), () -> usar(token, "OtraClave555"));
        assertThat(r).extracting(Respuesta::estado).containsExactly(204, 410);
        hastaTerminar(antes + 1);
        assertThat(login(correo, NUEVA).estado()).isEqualTo(200);
    }

    // ---------- Con el primer acceso pendiente ----------

    @Test
    void primerAccesoVencido() {
        String correo = correoNuevo();
        Respuesta empresa = pendiente(correo, "PANTALLA");
        String temporal = empresa.cuerpo().path("accesoNuevo").path("claveTemporal").asText();
        sql(CONTROL, "UPDATE auth.usuario SET acceso_pendiente_hasta = now() - interval '1 hour' WHERE correo = '"
                + correo + "'");
        String token = enlace(correo);
        // El enlace de recuperación no se confunde con el del primer acceso.
        JsonNode acceso = get_(PLATAFORMA + "/empresas/" + empresa.id(), tokenOperador()).cuerpo()
                .path("accesoAdministrador");
        assertThat(acceso.path("estado").asText()).isEqualTo("VENCIDO");
        assertThat(acceso.path("entrega").asText()).isEqualTo("PANTALLA");

        assertThat(usarYAvisar(token, NUEVA).estado()).isEqualTo(204);
        assertThat(login(correo, NUEVA).estado()).isEqualTo(200);
        assertThat(login(correo, temporal).estado()).isEqualTo(401);
        assertThat(get_(PLATAFORMA + "/empresas/" + empresa.id(), tokenOperador()).cuerpo()
                .path("accesoAdministrador").path("estado").asText()).isEqualTo("CREADO");
    }

    @Test
    void pedirNoAnulaElPrimerAccesoPeroUsarloSi() {
        String correo = correoNuevo();
        pendiente(correo, "CORREO");
        String primerAcceso = correoPlataforma.ultimoToken(correo);
        String recuperar = enlace(correo);
        synchronized (correoPlataforma.enviados) {
            // Los dos correos dicen el vencimiento en la hora de Lima.
            assertThat(correoPlataforma.enviados.stream().filter(m -> m.para().equalsIgnoreCase(correo)).toList())
                    .hasSize(2).allSatisfy(m -> assertThat(m.texto())
                            .containsPattern("antes del \\S+ \\d+ de \\S+ a las? \\d+:\\d\\d [ap]\\. m\\.")
                            .doesNotContain("UTC"));
        }
        assertThat(usar(primerAcceso, "corta").estado()).as("sigue vigente").isEqualTo(400);
        assertThat(usarYAvisar(recuperar, NUEVA).estado()).isEqualTo(204);
        noVigente(usar(primerAcceso, "OtraClave555"));

        // Al revés: crear la contraseña con el primer acceso anula el de recuperación.
        String otro = correoNuevo();
        pendiente(otro, "CORREO");
        primerAcceso = correoPlataforma.ultimoToken(otro);
        recuperar = enlace(otro);
        assertThat(usar(primerAcceso, NUEVA).estado()).isEqualTo(204);
        noVigente(usar(recuperar, "OtraClave555"));
    }

    // ---------- Pedido por un operador ----------

    @Test
    void clienteQuePideAyuda(CapturedOutput salida) {
        EmpresaPrueba e = nuevaEmpresa();
        Respuesta r = paraAdministrador(e.id(), tokenOperador());
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(202);
        assertThat(r.texto("correo")).isEqualTo(e.adminCorreo());
        assertThat(r.cuerpo().path("correoEnviado").asBoolean()).isTrue();
        String token = correoPlataforma.ultimoToken(e.adminCorreo());
        JsonNode eventos = eventos(e.id());
        assertThat(eventos).hasSize(1);
        assertThat(eventos.get(0).path("detalle").path("motivo").asText()).isEqualTo(MOTIVO);
        assertThat(eventos.get(0).path("operadorId").asText()).isNotBlank();
        assertThat(r.cuerpo().toString() + eventos + salida.getAll()).doesNotContain(token);
        assertThat(filas(baseDe(e.id()), "SELECT * FROM auditoria").toString()).doesNotContain(token);
        assertThat(filas(CONTROL, "SELECT 1 FROM auth.enlace_contrasena WHERE origen = 'OPERADOR' AND pedido_por IS NOT "
                + "NULL AND motivo = '" + MOTIVO + "' AND usuario_id = (SELECT id FROM auth.usuario WHERE correo = '"
                + e.adminCorreo() + "')")).hasSize(1);
        assertThat(usarYAvisar(token, NUEVA).estado()).isEqualTo(204);
        assertThat(login(e.adminCorreo(), NUEVA).estado()).isEqualTo(200);
    }

    @Test
    void motivoObligatorio() {
        EmpresaPrueba e = nuevaEmpresa();
        for (String motivo : List.of(" ", "x".repeat(301))) {
            assertThat(post_(PLATAFORMA + "/empresas/" + e.id() + "/administrador/recuperacion", tokenOperador(),
                    Map.of("motivo", motivo)).estado()).isEqualTo(400);
        }
        assertThat(asuntos(e.adminCorreo())).isEmpty();
    }

    @Test
    void soporteYVentasNoEnvianEnlaces() {
        EmpresaPrueba e = nuevaEmpresa();
        for (String rol : List.of("SOPORTE", "VENTAS")) {
            String correo = correoNuevo();
            Respuesta op = crearOperador(correo, rol);
            String token = login(correo, CLAVE).texto("tokenAcceso");
            assertThat(paraAdministrador(e.id(), token).estado()).isEqualTo(403);
            assertThat(paraOperador(op.texto("id"), token).estado()).isEqualTo(403);
            assertThat(asuntos(correo)).isEmpty();
        }
        assertThat(asuntos(e.adminCorreo())).isEmpty();
    }

    @Test
    void administradorQueTodaviaNoCreaSuContrasena() {
        String correo = correoNuevo();
        Respuesta empresa = pendiente(correo, "PANTALLA");
        Respuesta r = paraAdministrador(empresa.id(), tokenOperador());
        assertThat(r.estado()).isEqualTo(409);
        assertThat(r.codigo()).isEqualTo("ACCESO_PENDIENTE");
        assertThat(asuntos(correo)).isEmpty();
    }

    @Test
    void empresaDadaDeBajaYCorreoQueFalla() {
        EmpresaPrueba e = nuevaEmpresa();
        correoPlataforma.fallosPendientes.set(1);
        Respuesta r = paraAdministrador(e.id(), tokenOperador());
        assertThat(r.estado()).isEqualTo(202);
        assertThat(r.cuerpo().path("correoEnviado").asBoolean(true)).isFalse();
        sql(CONTROL, "UPDATE plataforma.empresa SET estado = 'DADA_DE_BAJA' WHERE id = '" + e.id() + "'");
        assertThat(paraAdministrador(e.id(), tokenOperador()).estado()).isEqualTo(409);
        assertThat(paraAdministrador(UUID.randomUUID(), tokenOperador()).estado()).isEqualTo(404);
    }

    @Test
    void operadorQueOlvidoSuContrasena() {
        String correo = correoNuevo();
        String id = crearOperador(correo, "SOPORTE").texto("id");
        Respuesta r = paraOperador(id, tokenOperador());
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(202);
        assertThat(usarYAvisar(correoPlataforma.ultimoToken(correo), NUEVA).estado()).isEqualTo(204);
        String token = login(correo, NUEVA).texto("tokenAcceso");
        assertThat(get_(PLATAFORMA + "/empresas", token).estado()).isEqualTo(200);
        assertThat(get_(PLATAFORMA + "/operadores", token).estado()).as("mismo rol").isEqualTo(403);

        patch_(PLATAFORMA + "/operadores/" + id + "/estado", tokenOperador(), Map.of("activo", false));
        Respuesta inactivo = paraOperador(id, tokenOperador());
        assertThat(inactivo.estado()).isEqualTo(409);
        assertThat(inactivo.codigo()).isEqualTo("OPERADOR_INACTIVO");
        assertThat(asuntos(correo)).containsExactly("Recupera tu contraseña", "Tu contraseña cambió");
    }
}
