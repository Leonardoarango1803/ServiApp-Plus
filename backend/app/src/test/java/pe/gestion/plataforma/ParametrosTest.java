package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.soporte.PruebaIntegracion;

/** Tareas 7.x: escenarios del spec plataforma/parametros. */
class ParametrosTest extends PruebaIntegracion {

    @Autowired Parametros parametros;

    @Test
    void valorConTipoIncorrectoSeRechaza() {
        EmpresaPrueba e = nuevaEmpresa();
        Respuesta r = put_("/api/v1/parametros/TASA_IGV", e.token(), Map.of("valor", "abc"));
        assertThat(r.estado()).isEqualTo(400);
    }

    @Test
    void herenciaGlobalEmpresaYSede() {
        EmpresaPrueba e = nuevaEmpresa();
        EmpresaPrueba otra = nuevaEmpresa();
        Respuesta igv = get_("/api/v1/parametros/TASA_IGV", e.token());
        assertThat(igv.texto("valor")).isEqualTo("0.18");
        assertThat(igv.texto("nivel")).isEqualTo("GLOBAL");

        put_("/api/v1/parametros/MONEDA", e.token(), Map.of("valor", "USD"));
        Respuesta moneda = get_("/api/v1/parametros/MONEDA", e.token());
        assertThat(moneda.texto("valor")).isEqualTo("USD");
        assertThat(moneda.texto("nivel")).isEqualTo("EMPRESA");
        assertThat(get_("/api/v1/parametros/MONEDA", otra.token()).texto("valor")).isEqualTo("PEN");

        String sede = post_("/api/v1/sedes", e.token(), Map.of("codigo", "S2", "nombre", "Sede 2")).texto("id");
        put_("/api/v1/parametros/MONEDA", e.token(), Map.of("valor", "EUR", "sedeId", sede));
        assertThat(get_("/api/v1/parametros/MONEDA?sedeId=" + sede, e.token()).texto("valor")).isEqualTo("EUR");
        assertThat(get_("/api/v1/parametros/MONEDA", e.token()).texto("valor")).isEqualTo("USD");
    }

    @Test
    void parametroProtegidoNoSePuedeSobrescribir() {
        EmpresaPrueba e = nuevaEmpresa();
        Respuesta r = put_("/api/v1/parametros/UIT", e.token(), Map.of("valor", "6000"));
        assertThat(r.estado()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("PARAMETRO_PROTEGIDO");
    }

    @Test
    void medioDePagoPropioSoloLoVeLaEmpresa() {
        EmpresaPrueba e = nuevaEmpresa();
        EmpresaPrueba otra = nuevaEmpresa();
        assertThat(post_("/api/v1/listas/MEDIO_PAGO", e.token(), Map.of("codigo", "PLIN", "nombre", "Plin")).estado())
                .isEqualTo(201);
        assertThat(get_("/api/v1/listas/MEDIO_PAGO", e.token()).cuerpo().findValuesAsText("codigo"))
                .contains("EFECTIVO", "YAPE", "TARJETA", "A_CUENTA", "PLIN");
        assertThat(get_("/api/v1/listas/MEDIO_PAGO", otra.token()).cuerpo().findValuesAsText("codigo"))
                .doesNotContain("PLIN");
    }

    @Test
    void elementoGlobalSoloSeDesactiva() {
        EmpresaPrueba e = nuevaEmpresa();
        assertThat(delete_("/api/v1/listas/MEDIO_PAGO/items/TARJETA", e.token()).estado()).isEqualTo(409);
        assertThat(patch_("/api/v1/listas/MEDIO_PAGO/items/TARJETA", e.token(), Map.of("activo", false)).estado())
                .isEqualTo(200);
        assertThat(get_("/api/v1/listas/MEDIO_PAGO", e.token()).cuerpo().findValuesAsText("codigo"))
                .doesNotContain("TARJETA");
    }

    @Test
    void historialDeCambios() {
        EmpresaPrueba e = nuevaEmpresa();
        put_("/api/v1/parametros/TASA_IGV", e.token(), Map.of("valor", "0.16"));
        JsonNode historial = get_("/api/v1/parametros/TASA_IGV/historial", e.token()).cuerpo();
        assertThat(historial).hasSize(1);
        assertThat(historial.get(0).path("valorAnterior").asText()).isEqualTo("0.18");
        assertThat(historial.get(0).path("valorNuevo").asText()).isEqualTo("0.16");
        assertThat(historial.get(0).path("usuarioId").asText()).isNotBlank();
        assertThat(historial.get(0).path("fecha").asText()).isNotBlank();
    }

    // ---- Parámetros de sede y límites públicos protegidos (hallazgos 26, 35 y 40) ----

    /** Usuario invitado con un rol de esos permisos; queda asignado solo a la sede principal. */
    private String usuarioConPermisos(EmpresaPrueba e, String nombre, String... permisos) {
        Respuesta rol = post_("/api/v1/roles", e.token(), Map.of("nombre", "Rol " + nombre, "permisos", Set.of(permisos)));
        assertThat(rol.estado()).as(rol.cuerpo().toString()).isEqualTo(201);
        String correo = nombre.toLowerCase() + e.ruc() + "@empresa.test";
        Respuesta u = invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", nombre,
                "claveTemporal", CLAVE, "roles", Set.of(rol.texto("id"))));
        assertThat(u.estado()).as(u.cuerpo().toString()).isEqualTo(201);
        return tokenEmpresa(correo, CLAVE, e.id());
    }

    private String crearSede(EmpresaPrueba e, String codigo) {
        Respuesta r = post_("/api/v1/sedes", e.token(), Map.of("codigo", codigo, "nombre", "Sede " + codigo));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.texto("id");
    }

    private String principal(EmpresaPrueba e) {
        for (JsonNode s : get_("/api/v1/sedes?todas=true", e.token()).cuerpo()) {
            if (s.path("principal").asBoolean()) return s.path("id").asText();
        }
        throw new AssertionError("Sin sede principal");
    }

    private static List<String> valoresNuevos(JsonNode historial) {
        List<String> valores = new ArrayList<>();
        historial.forEach(c -> valores.add(c.path("valorNuevo").asText()));
        return valores;
    }

    private static String global(String codigo) {
        return String.valueOf(filas(CONTROL, "SELECT valor FROM plataforma.parametro_global WHERE codigo = '"
                + codigo + "'").get(0).get("valor"));
    }

    @Test
    void consultaDeUnaSedeAjenaSeRechaza() {
        EmpresaPrueba e = nuevaEmpresa();
        String centro = principal(e);
        String norte = crearSede(e, "NORTE");
        String token = usuarioConPermisos(e, "Consulta", "CONFIGURACION:PARAMETROS");

        Respuesta ajena = get_("/api/v1/parametros/MONEDA?sedeId=" + norte, token);
        assertThat(ajena.estado()).isEqualTo(403);
        assertThat(ajena.codigo()).isEqualTo("SEDE_NO_PERMITIDA");
        Respuesta propia = get_("/api/v1/parametros/MONEDA?sedeId=" + centro, token);
        assertThat(propia.estado()).as(propia.cuerpo().toString()).isEqualTo(200);
        assertThat(get_("/api/v1/parametros/MONEDA?sedeId=" + norte, e.token()).estado()).isEqualTo(200);
    }

    @Test
    void historialMuestraSoloLasSedesDelUsuario() {
        EmpresaPrueba e = nuevaEmpresa();
        String centro = principal(e);
        String norte = crearSede(e, "NORTE");
        String token = usuarioConPermisos(e, "Historial", "CONFIGURACION:PARAMETROS");
        assertThat(put_("/api/v1/parametros/MONEDA", e.token(), Map.of("valor", "EMPRESA")).estado()).isEqualTo(200);
        assertThat(put_("/api/v1/parametros/MONEDA", e.token(), Map.of("valor", "CENTRO", "sedeId", centro)).estado())
                .isEqualTo(200);
        assertThat(put_("/api/v1/parametros/MONEDA", e.token(), Map.of("valor", "NORTE", "sedeId", norte)).estado())
                .isEqualTo(200);

        Respuesta limitado = get_("/api/v1/parametros/MONEDA/historial", token);
        assertThat(limitado.estado()).as(limitado.cuerpo().toString()).isEqualTo(200);
        assertThat(valoresNuevos(limitado.cuerpo())).containsExactlyInAnyOrder("EMPRESA", "CENTRO");

        // El administrador tiene acceso a todas las sedes y ve todos los cambios.
        assertThat(valoresNuevos(get_("/api/v1/parametros/MONEDA/historial", e.token()).cuerpo()))
                .containsExactlyInAnyOrder("EMPRESA", "CENTRO", "NORTE");
    }

    @Test
    void limitesPublicosYCaptchaSonProtegidos() {
        EmpresaPrueba e = nuevaEmpresa();
        Respuesta seguimiento = put_("/api/v1/parametros/TIENDA_WEB_SEGUIMIENTO_HORA", e.token(),
                Map.of("valor", "10000"));
        assertThat(seguimiento.estado()).isEqualTo(422);
        assertThat(seguimiento.codigo()).isEqualTo("PARAMETRO_PROTEGIDO");
        Respuesta vigente = get_("/api/v1/parametros/TIENDA_WEB_SEGUIMIENTO_HORA", e.token());
        assertThat(vigente.texto("nivel")).isEqualTo("GLOBAL");
        assertThat(vigente.texto("valor")).isEqualTo(global("TIENDA_WEB_SEGUIMIENTO_HORA"));

        Respuesta captcha = put_("/api/v1/parametros/CAPTCHA_OBLIGATORIO", e.token(), Map.of("valor", "false"));
        assertThat(captcha.estado()).isEqualTo(422);
        assertThat(captcha.codigo()).isEqualTo("PARAMETRO_PROTEGIDO");
    }

    @Test
    void limiteDelChatNoSePuedeCrearComoPropio() {
        EmpresaPrueba e = nuevaEmpresa();
        Respuesta r = post_("/api/v1/parametros", e.token(), Map.of("codigo", "TIENDA_WEB_CHAT_MENSAJES_MINUTO",
                "tipoDato", "ENTERO", "valor", "100000", "descripcion", "Sin límite"));
        assertThat(r.estado()).isEqualTo(409);
        assertThat(filas(baseDe(e.id()), "SELECT 1 FROM parametro WHERE codigo = 'TIENDA_WEB_CHAT_MENSAJES_MINUTO'"))
                .isEmpty();
    }

    @Test
    void valorPropioAnteriorALaProteccionDejaDeAplicarse() {
        EmpresaPrueba e = nuevaEmpresa();
        String codigo = "TIENDA_WEB_CONSULTAS_MINUTO";
        // Valor que la empresa guardó cuando el parámetro todavía no era protegido.
        sql(baseDe(e.id()), "INSERT INTO parametro (id, codigo, sede_id, tipo_dato, valor) "
                + "VALUES (gen_random_uuid(), '" + codigo + "', NULL, 'ENTERO', '100000')");

        Respuesta r = get_("/api/v1/parametros/" + codigo, e.token());
        assertThat(r.texto("nivel")).isEqualTo("GLOBAL");
        assertThat(r.texto("valor")).isEqualTo(global(codigo)).isNotEqualTo("100000");
        assertThat(r.cuerpo().path("protegido").asBoolean()).isTrue();
        // El límite de la tienda web lee el mismo parámetro con Parametros, sin sede.
        int aplicado = ContextoEmpresa.ejecutarComo(e.id(), () -> parametros.entero(codigo, null, -1));
        assertThat(aplicado).isEqualTo(Integer.parseInt(global(codigo)));
    }
}
