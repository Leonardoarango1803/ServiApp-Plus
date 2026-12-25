package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Cambio corregir-hallazgos-altos-seguridad, grupo 3: invitación con aceptación por enlace al correo. */
class InvitacionesTest extends PruebaBackoffice {

    private static final String ACEPTACION = "/api/v1/auth/invitaciones/aceptacion";

    private String correoNuevo(String prefijo) {
        return prefijo + UUID.randomUUID().toString().substring(0, 8) + "@empresa.test";
    }

    private Respuesta invitar(EmpresaPrueba e, String correo, Map<String, Object> extra) {
        Map<String, Object> cuerpo = new java.util.HashMap<>(Map.of("correo", correo, "nombre", "Invitado",
                "roles", rolMinimo(e.token())));
        cuerpo.putAll(extra);
        return post_("/api/v1/usuarios", e.token(), cuerpo);
    }

    private Respuesta aceptar(String token, String clave) {
        Map<String, Object> cuerpo = new java.util.HashMap<>();
        cuerpo.put("token", token);
        if (clave != null) cuerpo.put("clave", clave);
        return post_(ACEPTACION, null, cuerpo);
    }

    private JsonNode enLista(EmpresaPrueba e, String correo) {
        for (JsonNode u : get_("/api/v1/usuarios", e.token()).cuerpo()) {
            if (u.path("correo").asText().equalsIgnoreCase(correo)) return u;
        }
        return null;
    }

    private int seleccionar(String correo, String clave, UUID empresa) {
        Respuesta l = login(correo, clave);
        if (l.estado() != 200) return l.estado();
        return put_("/api/v1/auth/sesiones/actual/empresa", l.texto("tokenAcceso"), Map.of("empresaId", empresa))
                .estado();
    }

    @Test
    void invitarCorreoSinCuentaYAceptar() {
        EmpresaPrueba e = nuevaEmpresa();
        String correo = correoNuevo("ana");
        Respuesta r = invitar(e, correo, Map.of("claveTemporal", "ClaveDelQueInvita1"));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        assertThat(r.texto("estado")).isEqualTo("PENDIENTE");
        assertThat(r.cuerpo().path("activo").asBoolean()).isFalse();

        // La clave de quien invita no sirve y la cuenta no entra antes de aceptar.
        assertThat(login(correo, "ClaveDelQueInvita1").estado()).isEqualTo(401);
        assertThat(login(correo, CLAVE).estado()).isEqualTo(401);

        String token = correoPlataforma.ultimoToken(correo);
        Respuesta a = aceptar(token, "ClaveDeAna123");
        assertThat(a.estado()).as(a.cuerpo().toString()).isEqualTo(200);
        assertThat(a.texto("empresaId")).isEqualTo(e.id().toString());
        assertThat(seleccionar(correo, "ClaveDeAna123", e.id())).isEqualTo(200);
        assertThat(enLista(e, correo).path("estado").asText()).isEqualTo("ACTIVO");
        // Al aceptar queda en la sede principal.
        assertThat(filas(baseDe(e.id()), "SELECT 1 FROM usuario_sede WHERE usuario_id = '" + a.texto("usuarioId")
                + "'")).hasSize(1);
        // El enlace es de un solo uso.
        assertThat(aceptar(token, "OtraClave12345").estado()).isEqualTo(410);
    }

    @Test
    void invitarCuentaExistenteEsperaLaAceptacion() {
        EmpresaPrueba a = nuevaEmpresa();
        EmpresaPrueba b = nuevaEmpresa();
        String correo = correoNuevo("compartido");
        invitarYAceptar(a.token(), Map.of("correo", correo, "nombre", "Compartido",
                "roles", rolMinimo(a.token())));

        Respuesta r = invitar(b, correo, Map.of());
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        assertThat(r.texto("estado")).isEqualTo("PENDIENTE");
        assertThat(seleccionar(correo, CLAVE, b.id())).isEqualTo(403);

        // Cuenta ya verificada: acepta sin clave y su clave no cambia.
        Respuesta ok = aceptar(correoPlataforma.ultimoToken(correo), null);
        assertThat(ok.estado()).as(ok.cuerpo().toString()).isEqualTo(200);
        assertThat(seleccionar(correo, CLAVE, b.id())).isEqualTo(200);
        assertThat(seleccionar(correo, CLAVE, a.id())).isEqualTo(200);
    }

    /** Cambio corregir-hallazgos-bajos-seguridad (hallazgo 20): la invitación pendiente no revela el nombre. */
    @Test
    void invitacionPendienteMuestraElNombreDeQuienInvita() {
        EmpresaPrueba a = nuevaEmpresa();
        EmpresaPrueba b = nuevaEmpresa();
        String correo = correoNuevo("anamaria");
        invitarYAceptar(a.token(), Map.of("correo", correo, "nombre", "Ana María Torres",
                "roles", rolMinimo(a.token())));

        Respuesta r = invitar(b, correo, Map.of("nombre", "Ana"));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        assertThat(r.texto("nombre")).isEqualTo("Ana");
        assertThat(enLista(b, correo).path("nombre").asText()).isEqualTo("Ana");
        // El reenvío conserva el nombre de la invitación.
        UUID id = UUID.fromString(r.texto("id"));
        assertThat(post_("/api/v1/usuarios/" + id + "/invitacion", b.token(), null).estado()).isEqualTo(200);
        assertThat(enLista(b, correo).path("nombre").asText()).isEqualTo("Ana");

        assertThat(aceptar(correoPlataforma.ultimoToken(correo), null).estado()).isEqualTo(200);
        assertThat(enLista(b, correo).path("nombre").asText()).isEqualTo("Ana María Torres");
        assertThat(enLista(b, correo).path("estado").asText()).isEqualTo("ACTIVO");
    }

    @Test
    void activarSinAceptarReenviarYCancelar() {
        EmpresaPrueba e = nuevaEmpresa();
        String correo = correoNuevo("pend");
        String id = invitar(e, correo, Map.of()).texto("id");

        Respuesta activar = patch_("/api/v1/usuarios/" + id + "/estado", e.token(), Map.of("activo", true));
        assertThat(activar.estado()).as(activar.cuerpo().toString()).isEqualTo(409);
        assertThat(activar.codigo()).isEqualTo("INVITACION_NO_ACEPTADA");

        Respuesta desactivar = patch_("/api/v1/usuarios/" + id + "/estado", e.token(), Map.of("activo", false));
        assertThat(desactivar.estado()).as(desactivar.cuerpo().toString()).isEqualTo(409);
        assertThat(desactivar.codigo()).isEqualTo("INVITACION_PENDIENTE");
        assertThat(enLista(e, correo).path("estado").asText()).isEqualTo("PENDIENTE");

        String primero = correoPlataforma.ultimoToken(correo);
        Respuesta reenvio = post_("/api/v1/usuarios/" + id + "/invitacion", e.token(), null);
        assertThat(reenvio.estado()).as(reenvio.cuerpo().toString()).isEqualTo(200);
        String segundo = correoPlataforma.ultimoToken(correo);
        assertThat(segundo).isNotEqualTo(primero);
        assertThat(aceptar(primero, CLAVE).estado()).isEqualTo(410);

        assertThat(delete_("/api/v1/usuarios/" + id + "/invitacion", e.token()).estado()).isEqualTo(204);
        assertThat(aceptar(segundo, CLAVE).estado()).isEqualTo(410);
        assertThat(enLista(e, correo)).isNull();
    }

    @Test
    void sinCorreoConfiguradoNoSeInvita() {
        EmpresaPrueba e = nuevaEmpresa();
        String correo = correoNuevo("sincorreo");
        correoPlataforma.configurado.set(false);
        try {
            Respuesta r = invitar(e, correo, Map.of());
            assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(422);
            assertThat(r.codigo()).isEqualTo("CORREO_NO_CONFIGURADO");
        } finally {
            correoPlataforma.configurado.set(true);
        }
        assertThat(enLista(e, correo)).isNull();
        assertThat(filas(CONTROL, "SELECT 1 FROM auth.usuario WHERE correo = '" + correo + "'")).isEmpty();
    }

    @Test
    void pendientesCuentanParaElLimiteDelPlan() {
        String plan = planPropio(new BigDecimal("50"), null, Map.of("USUARIOS", 3));
        EmpresaPrueba e = empresaConPlan(plan);
        invitarYAceptar(e.token(), Map.of("correo", correoNuevo("activo"), "nombre", "Activo",
                "roles", rolMinimo(e.token())));
        assertThat(invitar(e, correoNuevo("pendiente"), Map.of()).estado()).isEqualTo(201);
        Respuesta excedido = invitar(e, correoNuevo("excedido"), Map.of());
        assertThat(excedido.estado()).as(excedido.cuerpo().toString()).isIn(409, 422);
        assertThat(excedido.codigo()).isEqualTo("LIMITE_PLAN");
    }

    @Test
    void cuentaConClaveAjenaPoneClaveNuevaYPierdeSesiones() {
        // Alguien registró una empresa con el correo de la víctima y una clave suya: el correo no está verificado.
        String victima = correoNuevo("victima");
        registrar("GENERAL", victima);
        aprovisionador.procesarPendientes();
        Respuesta sesionAjena = login(victima, CLAVE);
        assertThat(sesionAjena.estado()).isEqualTo(200);

        EmpresaPrueba b = nuevaEmpresa();
        assertThat(invitar(b, victima, Map.of()).estado()).isEqualTo(201);
        // Quien conoce la clave ajena no entra a B antes de que la dueña del correo acepte.
        assertThat(seleccionar(victima, CLAVE, b.id())).isEqualTo(403);

        String token = correoPlataforma.ultimoToken(victima);
        Respuesta sinClave = aceptar(token, null);
        assertThat(sinClave.estado()).as(sinClave.cuerpo().toString()).isEqualTo(400);
        assertThat(sinClave.cuerpo().toString()).contains("clave");
        assertThat(enLista(b, victima).path("estado").asText()).isEqualTo("PENDIENTE");

        assertThat(aceptar(token, "ClaveDeLaDuena1").estado()).isEqualTo(200);
        assertThat(login(victima, CLAVE).estado()).isEqualTo(401);
        assertThat(post_("/api/v1/auth/sesiones/renovacion", null,
                Map.of("tokenRenovacion", sesionAjena.texto("tokenRenovacion"))).estado()).isEqualTo(401);
        assertThat(seleccionar(victima, "ClaveDeLaDuena1", b.id())).isEqualTo(200);
    }

    @Test
    void enlacesVencidosODesconocidos() {
        EmpresaPrueba e = nuevaEmpresa();
        String correo = correoNuevo("vencido");
        invitar(e, correo, Map.of());
        String token = correoPlataforma.ultimoToken(correo);
        sql(CONTROL, "UPDATE auth.invitacion SET expira_en = now() - interval '1 hour' WHERE usuario_id = "
                + "(SELECT id FROM auth.usuario WHERE correo = '" + correo + "')");
        Respuesta vencido = aceptar(token, CLAVE);
        assertThat(vencido.estado()).isEqualTo(410);
        assertThat(vencido.codigo()).isEqualTo("INVITACION_NO_VIGENTE");

        Respuesta desconocido = aceptar("token-que-no-existe", CLAVE);
        assertThat(desconocido.estado()).isEqualTo(410);
        assertThat(desconocido.codigo()).isEqualTo("INVITACION_NO_VIGENTE");
        assertThat(enLista(e, correo).path("estado").asText()).isEqualTo("PENDIENTE");
    }
}
