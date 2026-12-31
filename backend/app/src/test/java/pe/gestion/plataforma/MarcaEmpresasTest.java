package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.archivos.AlmacenArchivos;

/** Cambio marca-de-empresa: marca visible según el plan, configuración por operadores, logo e historial. */
class MarcaEmpresasTest extends PruebaBackoffice {

    private static final String MARCA = "/api/v1/marca";
    private static final String LOGO = MARCA + "/logo";

    @Autowired AlmacenArchivos archivos;

    private void exigirMarca(String token, String nombre, boolean propia, String logo, boolean pie) {
        Respuesta r = get_(MARCA, token);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        assertThat(r.texto("nombre")).isEqualTo(nombre);
        assertThat(r.cuerpo().path("propia").asBoolean()).isEqualTo(propia);
        assertThat(r.cuerpo().path("logo").asText(null)).isEqualTo(logo);
        assertThat(r.cuerpo().path("mostrarPie").asBoolean()).isEqualTo(pie);
    }

    private void exigirMarcaDelProducto(String token) {
        exigirMarca(token, "ServiApp Plus", false, null, true);
        assertThat(get_(LOGO, token).estado()).isEqualTo(404);
    }

    private JsonNode eventos(UUID empresa) {
        return get_("/api/v1/plataforma/empresas/" + empresa + "/historial?tipo=MARCA", tokenOperador()).cuerpo()
                .path("contenido");
    }

    @Test
    void unCajeroVeLaMarcaCompletaDeSuEmpresa() {
        EmpresaPrueba e = empresaConPlan("BASICO");
        exigirMarca(e.token(), "Empresa " + e.ruc(), true, null, false);
        assertThat(get_(LOGO, e.token()).estado()).isEqualTo(404);

        OperadorPrueba ventas = operador("VENTAS");
        Respuesta nombre = cambiarNombreComercial(e.id(), ventas.token(), " Mercado Don Julio ");
        assertThat(nombre.estado()).as(nombre.cuerpo().toString()).isEqualTo(200);
        assertThat(nombre.texto("nombreComercial")).isEqualTo("Mercado Don Julio");
        String huella = exigirLogo(subirLogo(e.id(), ventas.token(), png(128, 128)));

        String correo = "cajero" + e.ruc() + "@empresa.test";
        assertThat(invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", "Cajero", "claveTemporal", CLAVE,
                "roles", rolMinimo(e.token()))).estado()).isEqualTo(201);
        String cajero = tokenEmpresa(correo, CLAVE, e.id());
        exigirMarca(cajero, "Mercado Don Julio", true, huella, false);
        MockHttpServletResponse logo = descargarLogo(LOGO, cajero);
        assertThat(logo.getStatus()).isEqualTo(200);
        assertThat(logo.getContentType()).isEqualTo("image/png");
        assertThat(logo.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        // Privada y confirmada en cada uso: la dirección es la misma para todas las empresas de un usuario.
        assertThat(logo.getHeader("Cache-Control")).contains("private").contains("no-cache");
        assertThat(logo.getContentAsByteArray()).isEqualTo(png(128, 128));

        cambiarNombreComercial(e.id(), null);
        exigirMarca(cajero, "Empresa " + e.ruc(), true, huella, false);
    }

    @Test
    void elPlanDePruebaMuestraLaMarcaDelProductoYNoAdmiteCambios() {
        EmpresaPrueba e = nuevaEmpresa();
        exigirMarcaDelProducto(e.token());

        assertThat(cambiarNombreComercial(e.id(), tokenOperador(), "Bodega").estado()).isEqualTo(409);
        Respuesta logo = subirLogo(e.id(), tokenOperador(), png(100, 100));
        assertThat(logo.estado()).isEqualTo(409);
        assertThat(logo.codigo()).isEqualTo("PLAN_SIN_MARCA");
        assertThat(archivos.listar(e.id())).isEmpty();
        assertThat(eventos(e.id())).isEmpty();
        assertThat(delete_(urlMarca(e.id()) + "/logo", tokenOperador()).estado()).isEqualTo(200);
    }

    @Test
    void laMarcaSeConservaAlVolverALaPruebaYReapareceAlPagar() {
        EmpresaPrueba e = nuevaEmpresa();
        String pago = pagar(e.id(), "BASICO", 49.90).texto("id");
        exigirMarca(e.token(), "Empresa " + e.ruc(), true, null, false);
        cambiarNombreComercial(e.id(), "Don Julio");
        String huella = exigirLogo(subirLogo(e.id(), tokenOperador(), png(100, 100)));

        Respuesta anulado = post_("/api/v1/plataforma/empresas/" + e.id() + "/pagos/" + pago + "/anulacion",
                tokenOperador(), Map.of("motivo", "Pago duplicado"));
        assertThat(anulado.estado()).as(anulado.cuerpo().toString()).isEqualTo(200);
        exigirMarcaDelProducto(e.token());
        Respuesta guardada = get_(urlMarca(e.id()), tokenOperador());
        assertThat(guardada.texto("nombreComercial")).isEqualTo("Don Julio");
        assertThat(guardada.texto("logo")).isEqualTo(huella);
        assertThat(guardada.cuerpo().path("planDePrueba").asBoolean()).isTrue();

        pagar(e.id(), "BASICO", 49.90);
        exigirMarca(e.token(), "Don Julio", true, huella, false);
        assertThat(descargarLogo(LOGO, e.token()).getStatus()).isEqualTo(200);
    }

    @Test
    void unaEmpresaVencidaConPlanPagadoConservaSuMarca() {
        EmpresaPrueba e = empresaConPlan("BASICO");
        cambiarNombreComercial(e.id(), "Tienda Vencida");
        terminarSuscripcion(e.id(), 30);
        vencimientos();
        assertThat(estado(e.id())).isEqualTo("VENCIDA");
        exigirMarca(e.token(), "Tienda Vencida", true, null, false);
    }

    @Test
    void cadaEmpresaSoloObtieneSuLogo() {
        EmpresaPrueba a = empresaConPlan("BASICO");
        EmpresaPrueba b = empresaConPlan("BASICO");
        exigirLogo(subirLogo(a.id(), tokenOperador(), png(100, 100)));
        assertThat(get_(LOGO, b.token()).estado()).isEqualTo(404);
        exigirMarca(b.token(), "Empresa " + b.ruc(), true, null, false);
    }

    @Test
    void soloAdminYVentasConfiguranLaMarca() {
        EmpresaPrueba e = empresaConPlan("BASICO");
        exigirLogo(subirLogo(e.id(), tokenOperador(), png(100, 100)));
        String soporte = operador("SOPORTE").token();
        assertThat(get_(urlMarca(e.id()), soporte).estado()).isEqualTo(200);
        assertThat(descargarLogo(urlMarca(e.id()) + "/logo", soporte).getStatus()).isEqualTo(200);

        for (String token : List.of(soporte, e.token())) {
            assertThat(cambiarNombreComercial(e.id(), token, "Otro").estado()).isEqualTo(403);
            assertThat(subirLogo(e.id(), token, png(100, 100)).estado()).isEqualTo(403);
            assertThat(delete_(urlMarca(e.id()) + "/logo", token).estado()).isEqualTo(403);
        }
        assertThat(get_(urlMarca(e.id()), e.token()).estado()).isEqualTo(403);
        assertThat(get_(urlMarca(e.id()) + "/logo", e.token()).estado()).isEqualTo(403);
        assertThat(get_(MARCA, null).estado()).isEqualTo(401);
        assertThat(get_(urlMarca(UUID.randomUUID()), tokenOperador()).estado()).isEqualTo(404);
    }

    @Test
    void validaElNombreComercial() {
        EmpresaPrueba e = empresaConPlan("BASICO");
        String justo = "ñ".repeat(60);
        cambiarNombreComercial(e.id(), justo);
        for (String malo : List.of("x".repeat(61), "", "   ", "Don\nJulio", "Don\u0000Julio")) {
            Respuesta r = cambiarNombreComercial(e.id(), tokenOperador(), malo);
            assertThat(r.estado()).as(malo).isEqualTo(400);
            assertThat(r.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("nombreComercial");
        }
        exigirMarca(e.token(), justo, true, null, false);
    }

    @Test
    void validaReemplazaYQuitaElLogo() {
        EmpresaPrueba e = empresaConPlan("BASICO");
        String primera = exigirLogo(subirLogo(e.id(), tokenOperador(), png(100, 100)));
        List<String> guardados = archivos.listar(e.id());
        assertThat(guardados).hasSize(1);

        byte[] svg = "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"100\" height=\"100\"/>"
                .getBytes(StandardCharsets.UTF_8);
        for (byte[] malo : List.of(svg, new byte[0], png(63, 100), png(2001, 100), new byte[1024 * 1024 + 1])) {
            Respuesta r = subirLogo(e.id(), tokenOperador(), malo);
            assertThat(r.estado()).isEqualTo(400);
            assertThat(r.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("archivo");
        }
        assertThat(archivos.listar(e.id())).isEqualTo(guardados);
        exigirMarca(e.token(), "Empresa " + e.ruc(), true, primera, false);

        String segunda = exigirLogo(subirLogo(e.id(), tokenOperador(), png(200, 100)));
        assertThat(segunda).isNotEqualTo(primera);
        assertThat(archivos.listar(e.id())).hasSize(1).doesNotContainAnyElementsOf(guardados);
        exigirMarca(e.token(), "Empresa " + e.ruc(), true, segunda, false);

        assertThat(delete_(urlMarca(e.id()) + "/logo", tokenOperador()).estado()).isEqualTo(200);
        assertThat(archivos.listar(e.id())).isEmpty();
        assertThat(get_(LOGO, e.token()).estado()).isEqualTo(404);
    }

    @Test
    void sinBaseDisponibleNoSeGuardaNada() {
        EmpresaPrueba e = empresaConPlan("BASICO");
        sql(CONTROL, "UPDATE plataforma.empresa SET en_mantenimiento = TRUE WHERE id = '" + e.id() + "'");
        assertThat(subirLogo(e.id(), tokenOperador(), png(100, 100)).codigo()).isEqualTo("EMPRESA_EN_MANTENIMIENTO");
        assertThat(cambiarNombreComercial(e.id(), tokenOperador(), "X").estado()).isEqualTo(409);
        assertThat(get_(urlMarca(e.id()), tokenOperador()).codigo()).isEqualTo("EMPRESA_EN_MANTENIMIENTO");

        sql(CONTROL, "UPDATE plataforma.empresa SET en_mantenimiento = FALSE, estado = 'ERROR_APROVISIONAMIENTO' "
                + "WHERE id = '" + e.id() + "'");
        Respuesta r = subirLogo(e.id(), tokenOperador(), png(100, 100));
        assertThat(r.estado()).isEqualTo(409);
        assertThat(r.codigo()).isEqualTo("EMPRESA_NO_DISPONIBLE");
        assertThat(get_(urlMarca(e.id()), tokenOperador()).codigo()).isEqualTo("EMPRESA_NO_DISPONIBLE");
        assertThat(archivos.listar(e.id())).isEmpty();
    }

    @Test
    void losCambiosQuedanEnElHistorial() {
        EmpresaPrueba e = empresaConPlan("BASICO");
        OperadorPrueba ventas = operador("VENTAS");
        cambiarNombreComercial(e.id(), "Don Julio");
        assertThat(cambiarNombreComercial(e.id(), ventas.token(), "Mercado Don Julio").estado()).isEqualTo(200);
        // Repetir el mismo nombre no es un cambio.
        assertThat(cambiarNombreComercial(e.id(), ventas.token(), "Mercado Don Julio").estado()).isEqualTo(200);

        JsonNode lista = eventos(e.id());
        assertThat(lista).hasSize(2);
        JsonNode ultimo = lista.get(0);
        assertThat(ultimo.path("operadorId").asText()).isEqualTo(ventas.id().toString());
        assertThat(ultimo.path("detalle").path("anterior").asText()).isEqualTo("Don Julio");
        assertThat(ultimo.path("detalle").path("nuevo").asText()).isEqualTo("Mercado Don Julio");

        exigirLogo(subirLogo(e.id(), ventas.token(), png(100, 100)));
        delete_(urlMarca(e.id()) + "/logo", ventas.token());
        assertThat(eventos(e.id())).hasSize(4);
    }

    // ---------- Marca de las empresas de una persona (cambio marca-en-lista-de-empresas) ----------

    private static String urlPropia(UUID empresa) {
        return "/api/v1/mis-empresas/" + empresa + "/marca";
    }

    private void exigirPropia(String token, UUID empresa, String nombre, String logo) {
        Respuesta r = get_(urlPropia(empresa), token);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        assertThat(r.texto("nombre")).isEqualTo(nombre);
        assertThat(r.cuerpo().path("logo").asText(null)).isEqualTo(logo);
    }

    private void exigirAjena(String token, UUID empresa) {
        for (String url : List.of(urlPropia(empresa), urlPropia(empresa) + "/logo")) {
            Respuesta r = get_(url, token);
            assertThat(r.estado()).as(url + " " + r.cuerpo()).isEqualTo(404);
            assertThat(r.cuerpo().path("detail").asText()).isEqualTo("Empresa no encontrada");
        }
    }

    /** Persona activa en esas empresas, que inició sesión y todavía no eligió ninguna. */
    private String sinElegir(String correo, EmpresaPrueba... empresas) {
        for (EmpresaPrueba e : empresas) {
            assertThat(invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", "Ana",
                    "roles", rolMinimo(e.token()))).estado()).isEqualTo(201);
        }
        return login(correo, CLAVE).texto("tokenAcceso");
    }

    @Test
    void antesDeElegirVeLaMarcaDeCadaEmpresaSuya() {
        EmpresaPrueba a = empresaConPlan("BASICO");
        EmpresaPrueba b = empresaConPlan("BASICO");
        cambiarNombreComercial(a.id(), "Mercado Don Julio");
        String huella = exigirLogo(subirLogo(a.id(), tokenOperador(), png(128, 64)));
        String ana = sinElegir("ana" + a.ruc() + "@empresa.test", a, b);

        assertThat(get_(MARCA, ana).codigo()).isEqualTo("EMPRESA_NO_SELECCIONADA");
        exigirPropia(ana, a.id(), "Mercado Don Julio", huella);
        exigirPropia(ana, b.id(), "Empresa " + b.ruc(), null);
        MockHttpServletResponse logo = descargarLogo(urlPropia(a.id()) + "/logo", ana);
        assertThat(logo.getStatus()).isEqualTo(200);
        assertThat(logo.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(logo.getHeader("Cache-Control")).contains("private").contains("no-cache");
        assertThat(logo.getContentAsByteArray()).isEqualTo(png(128, 64));
        assertThat(get_(urlPropia(b.id()) + "/logo", ana).estado()).isEqualTo(404);

        // Desde dentro de B también ve la de A, sin dejar de estar en B.
        exigirPropia(tokenEmpresa("ana" + a.ruc() + "@empresa.test", CLAVE, b.id()), a.id(), "Mercado Don Julio", huella);
    }

    @Test
    void enLaPruebaLaEmpresaPropiaVaConSuRazonSocial() {
        EmpresaPrueba e = nuevaEmpresa();
        String pago = pagar(e.id(), "BASICO", 49.90).texto("id");
        cambiarNombreComercial(e.id(), "Don Julio");
        exigirLogo(subirLogo(e.id(), tokenOperador(), png(100, 100)));
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/pagos/" + pago + "/anulacion", tokenOperador(),
                Map.of("motivo", "Pago duplicado")).estado()).isEqualTo(200);
        exigirPropia(e.token(), e.id(), "Empresa " + e.ruc(), null);
        assertThat(get_(urlPropia(e.id()) + "/logo", e.token()).estado()).isEqualTo(404);
    }

    @Test
    void unaEmpresaAjenaRespondeIgualQueUnaQueNoExiste() {
        EmpresaPrueba suya = empresaConPlan("BASICO");
        EmpresaPrueba ajena = empresaConPlan("BASICO");
        exigirLogo(subirLogo(ajena.id(), tokenOperador(), png(100, 100)));
        String correo = "ana" + suya.ruc() + "@empresa.test";
        String ana = sinElegir(correo, suya);
        exigirAjena(ana, ajena.id());
        exigirAjena(ana, UUID.randomUUID());
        // Invitada, sin aceptar.
        Respuesta invitada = post_("/api/v1/usuarios", ajena.token(),
                Map.of("correo", correo, "nombre", "Ana", "roles", rolMinimo(ajena.token())));
        assertThat(invitada.estado()).isEqualTo(201);
        exigirAjena(ana, ajena.id());

        // El equipo y un acceso de soporte tampoco pasan por aquí.
        OperadorPrueba soporte = operador("SOPORTE");
        exigirAjena(soporte.token(), suya.id());
        String deSoporte = post_("/api/v1/plataforma/empresas/" + suya.id() + "/soporte", soporte.token(),
                Map.of("motivo", "Revisar la marca", "minutos", 30, "modo", "LECTURA")).texto("token");
        assertThat(get_(MARCA, deSoporte).estado()).isEqualTo(200);
        exigirAjena(deSoporte, suya.id());
        assertThat(get_(urlPropia(suya.id()), null).estado()).isEqualTo(401);
    }

    @Test
    void alQuitarleElAccesoDejaDeVerLaMarca() {
        EmpresaPrueba a = empresaConPlan("BASICO");
        String correo = "ana" + a.ruc() + "@empresa.test";
        String ana = sinElegir(correo, a);
        exigirPropia(ana, a.id(), "Empresa " + a.ruc(), null);
        String id = filas(CONTROL, "SELECT id FROM auth.usuario WHERE correo = '" + correo + "'").get(0).get("id").toString();
        assertThat(patch_("/api/v1/usuarios/" + id + "/estado", a.token(), Map.of("activo", false)).estado()).isEqualTo(204);
        exigirAjena(ana, a.id());
    }

    @Test
    void unaEmpresaEnMantenimientoNoImpideVerLaOtra() {
        EmpresaPrueba a = empresaConPlan("BASICO");
        EmpresaPrueba b = empresaConPlan("BASICO");
        String ana = sinElegir("ana" + a.ruc() + "@empresa.test", a, b);
        sql(CONTROL, "UPDATE plataforma.empresa SET en_mantenimiento = TRUE WHERE id = '" + a.id() + "'");
        for (String url : List.of(urlPropia(a.id()), urlPropia(a.id()) + "/logo")) {
            Respuesta r = get_(url, ana);
            assertThat(r.estado()).isEqualTo(409);
            assertThat(r.codigo()).isEqualTo("EMPRESA_EN_MANTENIMIENTO");
        }
        exigirPropia(ana, b.id(), "Empresa " + b.ruc(), null);
    }

    @Test
    void laMarcaPropiaSegunElEstadoDeLaEmpresa() {
        EmpresaPrueba e = empresaConPlan("BASICO");
        cambiarNombreComercial(e.id(), "Don Julio");
        exigirLogo(subirLogo(e.id(), tokenOperador(), png(100, 100)));
        String ana = sinElegir("ana" + e.ruc() + "@empresa.test", e);
        for (String estado : List.of("SUSPENDIDA", "VENCIDA", "DADA_DE_BAJA")) {
            sql(CONTROL, "UPDATE plataforma.empresa SET estado = '" + estado + "' WHERE id = '" + e.id() + "'");
            assertThat(get_(urlPropia(e.id()), ana).texto("nombre")).as(estado).isEqualTo("Don Julio");
        }
        sql(CONTROL, "UPDATE plataforma.empresa SET estado = 'ERROR_APROVISIONAMIENTO' WHERE id = '" + e.id() + "'");
        exigirNoDisponible(ana, e.id());

        // Su base falla y la plataforma todavía no lo sabe.
        sql(CONTROL, "UPDATE plataforma.empresa SET estado = 'ACTIVA' WHERE id = '" + e.id() + "'");
        sql(baseDe(e.id()), "ALTER TABLE marca_empresa RENAME TO marca_fuera");
        try {
            exigirNoDisponible(ana, e.id());
        } finally {
            sql(baseDe(e.id()), "ALTER TABLE marca_fuera RENAME TO marca_empresa");
        }
        assertThat(get_(urlPropia(e.id()), ana).texto("nombre")).isEqualTo("Don Julio");
    }

    private void exigirNoDisponible(String token, UUID empresa) {
        for (String url : List.of(urlPropia(empresa), urlPropia(empresa) + "/logo")) {
            Respuesta r = get_(url, token);
            assertThat(r.estado()).as(url + " " + r.cuerpo()).isEqualTo(409);
            assertThat(r.codigo()).isEqualTo("EMPRESA_NO_DISPONIBLE");
        }
    }
}
