package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import com.fasterxml.jackson.databind.JsonNode;

/** Cambio clave-temporal: primer acceso del administrador de una empresa y de los operadores. */
@ExtendWith(OutputCaptureExtension.class)
class AccesoAdministradorTest extends PruebaBackoffice {

    private static final String EMPRESAS = "/api/v1/plataforma/empresas";
    private static final String OPERADORES = "/api/v1/plataforma/operadores";
    private static final String PROPIA = "MiPropiaClave9";

    @AfterEach
    void correoComoSiempre() {
        correoPlataforma.configurado.set(true);
        correoPlataforma.fallosPendientes.set(0);
    }

    private Respuesta registrar(String token, String correo, String entrega) {
        Map<String, Object> s = new HashMap<>(Map.of("empresa", solicitudRegistro(nuevoRuc(), "GENERAL", correo),
                "plan", "PRUEBA", "prioritaria", false));
        if (entrega != null) s.put("entrega", entrega);
        return post_(EMPRESAS, token, s);
    }

    private Respuesta registrada(String correo, String entrega) {
        Respuesta r = registrar(tokenOperador(), correo, entrega);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(202);
        return r;
    }

    private String correoNuevo() {
        return "ana" + nuevoRuc() + "@ejemplo.test";
    }

    private Respuesta otroAcceso(UUID empresa, String token, String entrega) {
        return post_(EMPRESAS + "/" + empresa + "/administrador/acceso", token, Map.of("entrega", entrega));
    }

    private JsonNode accesoEnFicha(UUID empresa) {
        return ficha(empresa).cuerpo().path("accesoAdministrador");
    }

    private long empresas() {
        return (long) filas(CONTROL, "SELECT count(*) AS n FROM plataforma.empresa").get(0).get("n");
    }

    private JsonNode eventos(UUID empresa) {
        return get_(EMPRESAS + "/" + empresa + "/historial?tipo=ACCESO", tokenOperador()).cuerpo().path("contenido");
    }

    private static long enviadosA(java.util.List<pe.gestion.soporte.CanalesDePrueba.CorreoPlataformaDePrueba.Mensaje> l,
                                  String correo) {
        synchronized (l) {
            return l.stream().filter(m -> m.para().equals(correo)).count();
        }
    }

    // ---------- Registro ----------

    @Test
    void entregaEnPantalla(CapturedOutput salida) {
        OperadorPrueba ventas = operador("VENTAS");
        String correo = correoNuevo();
        Respuesta r = registrar(ventas.token(), correo, "PANTALLA");
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(202);
        assertThat(r.texto("estado")).isEqualTo("PENDIENTE");
        JsonNode acceso = r.cuerpo().path("accesoNuevo");
        String clave = acceso.path("claveTemporal").asText();
        assertThat(clave).hasSize(14);
        assertThat(acceso.path("vence").asText()).isNotBlank();
        assertThat(acceso.has("correoEnviado")).isFalse();
        assertThat(enviadosA(correoPlataforma.enviados, correo)).isZero();
        // La clave que mandó el operador no sirve.
        assertThat(login(correo, CLAVE).estado()).isEqualTo(401);

        // Se muestra una sola vez.
        aprovisionador.procesarPendientes();
        JsonNode ficha = ficha(r.id()).cuerpo();
        assertThat(ficha.path("accesoAdministrador").path("estado").asText()).isEqualTo("PENDIENTE");
        assertThat(ficha.path("accesoAdministrador").path("entrega").asText()).isEqualTo("PANTALLA");
        assertThat(ficha.path("accesoAdministrador").path("vence").asText()).isNotBlank();
        String historial = get_(EMPRESAS + "/" + r.id() + "/historial", tokenOperador()).cuerpo().toString();
        assertThat(ficha.toString() + historial + salida.getAll()).doesNotContain(clave);
        assertThat(filas(baseDe(r.id()), "SELECT * FROM auditoria").toString()).doesNotContain(clave);
        assertThat(eventos(r.id())).hasSize(1);
        assertThat(eventos(r.id()).get(0).path("operadorId").asText()).isEqualTo(ventas.id().toString());
        assertThat(eventos(r.id()).get(0).path("detalle").path("entrega").asText()).isEqualTo("PANTALLA");

        assertThat(crearClaveInicial(correo, clave, PROPIA).estado()).isEqualTo(200);
        assertThat(accesoEnFicha(r.id()).toString()).isEqualTo("{\"estado\":\"CREADO\"}");
    }

    @Test
    void entregaPorCorreoEsLaDeSiempre(CapturedOutput salida) {
        String correo = correoNuevo();
        Respuesta r = registrada(correo, null);
        JsonNode acceso = r.cuerpo().path("accesoNuevo");
        assertThat(acceso.path("entrega").asText()).isEqualTo("CORREO");
        assertThat(acceso.path("correoEnviado").asBoolean()).isTrue();
        assertThat(acceso.has("claveTemporal")).isFalse();
        assertThat(enviadosA(correoPlataforma.enviados, correo)).isEqualTo(1);
        String token = correoPlataforma.ultimoToken(correo);
        String historial = get_(EMPRESAS + "/" + r.id() + "/historial", tokenOperador()).cuerpo().toString();
        assertThat(r.cuerpo().toString() + ficha(r.id()).cuerpo() + historial + salida.getAll()).doesNotContain(token);
        assertThat(accesoEnFicha(r.id()).path("entrega").asText()).isEqualTo("CORREO");
    }

    @Test
    void respuestasConClaveNoSeGuardan() throws Exception {
        String correo = correoNuevo();
        var r = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(EMPRESAS)
                .header("Authorization", "Bearer " + tokenOperador()).contentType("application/json")
                .content(mapper.writeValueAsString(Map.of("empresa", solicitudRegistro(nuevoRuc(), "GENERAL", correo),
                        "plan", "PRUEBA", "prioritaria", false, "entrega", "PANTALLA")))).andReturn().getResponse();
        assertThat(r.getStatus()).isEqualTo(202);
        assertThat(r.getHeader("Cache-Control")).contains("no-store");
    }

    @Test
    void plataformaSinCorreo() {
        correoPlataforma.configurado.set(false);
        String correo = correoNuevo();
        long antes = empresas();
        Respuesta r = registrar(tokenOperador(), correo, "CORREO");
        assertThat(r.estado()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("CORREO_NO_CONFIGURADO");
        assertThat(filas(CONTROL, "SELECT 1 FROM auth.usuario WHERE correo = '" + correo + "'")).isEmpty();
        assertThat(empresas()).isEqualTo(antes);
        Respuesta operador = post_(OPERADORES, tokenOperador(), Map.of("correo", correo, "nombre", "Luis",
                "rol", "SOPORTE"));
        assertThat(operador.codigo()).isEqualTo("CORREO_NO_CONFIGURADO");
        registrada(correo, "PANTALLA");
        // Quien ya tiene cuenta no necesita el correo.
        assertThat(registrada(correo, "CORREO").cuerpo().hasNonNull("accesoNuevo")).isFalse();
    }

    @Test
    void correoQueNoSePudoEnviar() {
        correoPlataforma.fallosPendientes.set(1);
        String correo = correoNuevo();
        Respuesta r = registrada(correo, "CORREO");
        assertThat(r.cuerpo().path("accesoNuevo").path("correoEnviado").asBoolean(true)).isFalse();
        Respuesta otro = otroAcceso(r.id(), tokenOperador(), "CORREO");
        assertThat(otro.cuerpo().path("correoEnviado").asBoolean()).isTrue();
        assertThat(post_("/api/v1/auth/contrasena", null, Map.of("token", correoPlataforma.ultimoToken(correo),
                "clave", PROPIA)).estado()).isEqualTo(204);
    }

    // ---------- Administrador con cuenta ----------

    @Test
    void segundaEmpresaDelMismoCliente() {
        String correo = correoNuevo();
        Respuesta primera = registrada(correo, "PANTALLA");
        String clave = primera.cuerpo().path("accesoNuevo").path("claveTemporal").asText();
        // Con la clave todavía pendiente: no recibe otra y la anterior sigue sirviendo.
        Respuesta segunda = registrada(correo, "PANTALLA");
        assertThat(segunda.cuerpo().hasNonNull("accesoNuevo")).isFalse();
        assertThat(eventos(segunda.id())).isEmpty();
        assertThat(crearClaveInicial(correo, clave, PROPIA).estado()).isEqualTo(200);

        Respuesta tercera = registrada(correo, "PANTALLA");
        assertThat(tercera.cuerpo().hasNonNull("accesoNuevo")).isFalse();
        aprovisionador.procesarPendientes();
        assertThat(login(correo, PROPIA).cuerpo().path("empresas").findValuesAsText("id"))
                .containsExactlyInAnyOrder(primera.id().toString(), segunda.id().toString(), tercera.id().toString());
    }

    @Test
    void cuentaSinVerificarODesactivada() {
        String correo = nuevaEmpresa().adminCorreo();
        long antes = empresas();
        assertThat(registrar(tokenOperador(), correo, "PANTALLA").codigo()).isEqualTo("CORREO_NO_VERIFICADO");
        sql(CONTROL, "UPDATE auth.usuario SET correo_verificado = true, activo = false WHERE correo = '" + correo + "'");
        assertThat(registrar(tokenOperador(), correo, "PANTALLA").codigo()).isEqualTo("CUENTA_INACTIVA");
        assertThat(empresas()).isEqualTo(antes);
    }

    // ---------- Otro acceso ----------

    @Test
    void otroAccesoAnulaElAnterior() {
        String correo = correoNuevo();
        Respuesta r = registrada(correo, "PANTALLA");
        String primera = r.cuerpo().path("accesoNuevo").path("claveTemporal").asText();
        sql(CONTROL, "UPDATE auth.usuario SET acceso_pendiente_hasta = now() - interval '1 hour' WHERE correo = '"
                + correo + "'");
        assertThat(accesoEnFicha(r.id()).path("estado").asText()).isEqualTo("VENCIDO");

        assertThat(otroAcceso(r.id(), tokenOperador(), "CORREO").estado()).isEqualTo(200);
        assertThat(accesoEnFicha(r.id()).path("estado").asText()).isEqualTo("PENDIENTE");
        assertThat(login(correo, primera).estado()).isEqualTo(401);
        assertThat(eventos(r.id()).findValuesAsText("entrega")).containsExactlyInAnyOrder("PANTALLA", "CORREO");

        String clave = otroAcceso(r.id(), tokenOperador(), "PANTALLA").texto("claveTemporal");
        assertThat(crearClaveInicial(correo, clave, PROPIA).estado()).isEqualTo(200);
        Respuesta tarde = otroAcceso(r.id(), tokenOperador(), "PANTALLA");
        assertThat(tarde.estado()).isEqualTo(409);
        assertThat(tarde.codigo()).isEqualTo("CLAVE_YA_CREADA");
        assertThat(login(correo, PROPIA).estado()).isEqualTo(200);
        assertThat(eventos(r.id())).hasSize(3);
    }

    @Test
    void otroAccesoMientrasSeCreaLaContrasena() {
        String correo = correoNuevo();
        Respuesta r = registrada(correo, "PANTALLA");
        String clave = r.cuerpo().path("accesoNuevo").path("claveTemporal").asText();
        String token = tokenOperador();
        List<Respuesta> a = conLaFilaRetenida("auth.usuario WHERE correo = '" + correo + "'",
                () -> crearClaveInicial(correo, clave, PROPIA), () -> otroAcceso(r.id(), token, "PANTALLA"));
        assertThat(a).extracting(Respuesta::estado).containsExactly(200, 409);
        assertThat(login(correo, PROPIA).estado()).isEqualTo(200);
    }

    @Test
    void otroAccesoMientrasSeUsaElEnlace() {
        String correo = correoNuevo();
        Respuesta r = registrada(correo, "CORREO");
        String enlace = correoPlataforma.ultimoToken(correo);
        String token = tokenOperador();
        List<Respuesta> a = conLaFilaRetenida("auth.usuario WHERE correo = '" + correo + "'",
                () -> otroAcceso(r.id(), token, "PANTALLA"),
                () -> post_("/api/v1/auth/contrasena", null, Map.of("token", enlace, "clave", PROPIA)));
        assertThat(a).extracting(Respuesta::estado).containsExactly(200, 410);
        assertThat(crearClaveInicial(correo, a.get(0).texto("claveTemporal"), PROPIA).estado()).isEqualTo(200);
    }

    @Test
    void elAccesoQuedaEnCadaEmpresaQueAdministra(CapturedOutput salida) {
        String correo = correoNuevo();
        Respuesta operador = operadorPendiente(correo);
        Respuesta una = registrada(correo, "PANTALLA");
        Respuesta otra = registrada(correo, "PANTALLA");
        String clave = post_(OPERADORES + "/" + operador.texto("id") + "/acceso", tokenOperador(),
                Map.of("entrega", "PANTALLA")).texto("claveTemporal");
        assertThat(eventos(una.id())).hasSize(1);
        assertThat(otroAcceso(una.id(), tokenOperador(), "PANTALLA").estado()).isEqualTo(200);
        assertThat(eventos(una.id())).hasSize(2);
        assertThat(eventos(otra.id())).hasSize(2);
        assertThat(salida.getAll()).contains("contraseña de la cuenta " + operador.texto("id") + " emitido por")
                .doesNotContain(clave);
    }

    @Test
    void correoDeOperadorMalEscrito() {
        assertThat(post_(OPERADORES, tokenOperador(), Map.of("correo", "luis", "nombre", "Luis", "rol", "SOPORTE",
                "entrega", "PANTALLA")).estado()).isEqualTo(400);
    }

    @Test
    void soloAdminGeneraOtroAcceso() {
        Respuesta r = registrada(correoNuevo(), "PANTALLA");
        String luis = operadorPendiente(correoNuevo()).texto("id");
        for (String rol : List.of("VENTAS", "SOPORTE")) {
            String token = operador(rol).token();
            assertThat(otroAcceso(r.id(), token, "PANTALLA").estado()).isEqualTo(403);
            assertThat(post_(OPERADORES + "/" + luis + "/acceso", token, null).estado()).isEqualTo(403);
        }
        assertThat(registrar(operador("SOPORTE").token(), correoNuevo(), "PANTALLA").estado()).isEqualTo(403);
    }

    @Test
    void empresaDadaDeBajaOConClavePropia() {
        EmpresaPrueba publica = nuevaEmpresa();
        assertThat(accesoEnFicha(publica.id()).path("estado").asText()).isEqualTo("CREADO");
        assertThat(otroAcceso(publica.id(), tokenOperador(), "PANTALLA").codigo()).isEqualTo("CLAVE_YA_CREADA");

        Respuesta r = registrada(correoNuevo(), "PANTALLA");
        for (String estado : List.of("DADA_DE_BAJA", "ELIMINADA")) {
            sql(CONTROL, "UPDATE plataforma.empresa SET estado = '" + estado + "' WHERE id = '" + r.id() + "'");
            assertThat(otroAcceso(r.id(), tokenOperador(), "PANTALLA").estado()).isEqualTo(409);
        }
        assertThat(otroAcceso(UUID.randomUUID(), tokenOperador(), "PANTALLA").estado()).isEqualTo(404);
    }

    // ---------- Operadores ----------

    private Respuesta operadorPendiente(String correo) {
        Respuesta r = post_(OPERADORES, tokenOperador(), Map.of("correo", correo, "nombre", "Luis", "rol", "SOPORTE",
                "entrega", "PANTALLA", "clave", CLAVE));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r;
    }

    private JsonNode enLista(String correo) {
        for (JsonNode o : get_(OPERADORES, tokenOperador()).cuerpo()) {
            if (o.path("correo").asText().equals(correo)) return o.path("acceso");
        }
        throw new AssertionError("No está " + correo);
    }

    @Test
    void primerAccesoDeUnOperador() {
        String correo = correoNuevo();
        Respuesta r = operadorPendiente(correo);
        String vencida = r.cuerpo().path("accesoNuevo").path("claveTemporal").asText();
        assertThat(login(correo, CLAVE).estado()).isEqualTo(401);
        assertThat(enLista(correo).path("estado").asText()).isEqualTo("PENDIENTE");
        assertThat(enLista(OPERADOR).path("estado").asText()).isEqualTo("CREADO");
        sql(CONTROL, "UPDATE auth.usuario SET acceso_pendiente_hasta = now() - interval '1 hour' WHERE correo = '"
                + correo + "'");
        assertThat(enLista(correo).path("estado").asText()).isEqualTo("VENCIDO");

        String ruta = OPERADORES + "/" + r.texto("id") + "/acceso";
        String clave = post_(ruta, tokenOperador(), Map.of("entrega", "PANTALLA")).texto("claveTemporal");
        assertThat(crearClaveInicial(correo, vencida, PROPIA).estado()).isEqualTo(401);
        Respuesta sesion = crearClaveInicial(correo, clave, PROPIA);
        assertThat(get_(EMPRESAS, sesion.texto("tokenAcceso")).estado()).isEqualTo(200);
        assertThat(post_(ruta, tokenOperador(), Map.of("entrega", "PANTALLA")).codigo()).isEqualTo("CLAVE_YA_CREADA");
    }

    @Test
    void operadorPorCorreoYDesactivado() {
        String correo = correoNuevo();
        Respuesta r = post_(OPERADORES, tokenOperador(), Map.of("correo", correo, "nombre", "Luis", "rol", "VENTAS"));
        assertThat(r.cuerpo().path("accesoNuevo").path("correoEnviado").asBoolean()).isTrue();
        assertThat(enLista(correo).path("entrega").asText()).isEqualTo("CORREO");
        patch_(OPERADORES + "/" + r.texto("id") + "/estado", tokenOperador(), Map.of("activo", false));
        Respuesta otro = post_(OPERADORES + "/" + r.texto("id") + "/acceso", tokenOperador(), null);
        assertThat(otro.estado()).isEqualTo(409);
        assertThat(otro.codigo()).isEqualTo("OPERADOR_INACTIVO");
    }
}
