package pe.gestion.auth;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;

import pe.gestion.auth.control.TokenRenovacionRepositorio;
import pe.gestion.auth.servicio.SesionesPersona;
import pe.gestion.soporte.PruebaIntegracion;

/** Cambio ordenar-sesiones-por-persona (issue #64): lo que se hace con la cuenta de una persona va en orden. */
class SesionesPorPersonaTest extends PruebaIntegracion {

    private static final String NUEVA = "ClaveNueva2026";
    private static final String OPERADORES = "/api/v1/plataforma/operadores";

    // ---------- Contraseña nueva ----------

    /** Cuenta sin verificar con una invitación pendiente de otra empresa: aceptarla exige una clave nueva. */
    private EmpresaPrueba conInvitacion() {
        EmpresaPrueba suya = nuevaEmpresa();
        EmpresaPrueba otra = nuevaEmpresa();
        assertThat(post_("/api/v1/usuarios", otra.token(), Map.of("correo", suya.adminCorreo(), "nombre", "Ana",
                "roles", rolMinimo(otra.token()))).estado()).isEqualTo(201);
        return suya;
    }

    private static String cuenta(String correo) {
        return "auth.usuario WHERE correo = '" + correo + "'";
    }

    private void soloSirveLaClaveNueva(String correo) {
        assertThat(login(correo, CLAVE).estado()).isEqualTo(401);
        assertThat(login(correo, NUEVA).estado()).isEqualTo(200);
        assertThat(filas(CONTROL, "SELECT correo_verificado FROM " + cuenta(correo)).get(0).get("correo_verificado"))
                .isEqualTo(true);
    }

    @Test
    void entrarConLaClaveAnteriorMientrasSeCambiaNoLaRestaura() {
        String correo = conInvitacion().adminCorreo();
        assertThat(login(correo, "otraClave123").estado()).isEqualTo(401);

        List<Respuesta> r = conLaFilaRetenida(cuenta(correo), () -> aceptarInvitacion(correo, NUEVA),
                () -> login(correo, CLAVE));
        assertThat(r).extracting(Respuesta::estado).containsExactly(200, 401);
        soloSirveLaClaveNueva(correo);
    }

    @Test
    void cambiarLaClaveCierraLaSesionQueSeAbriaEnEseMomento() {
        String correo = conInvitacion().adminCorreo();
        List<Respuesta> r = conLaFilaRetenida(cuenta(correo), () -> login(correo, CLAVE),
                () -> aceptarInvitacion(correo, NUEVA));
        assertThat(r).extracting(Respuesta::estado).containsExactly(200, 200);
        assertThat(renovar(r.get(0).renovacion()).estado()).isEqualTo(401);
        soloSirveLaClaveNueva(correo);
    }

    @Test
    void cambiarLaClaveCierraLaSesionQueSeRenovaba() {
        String correo = conInvitacion().adminCorreo();
        String renovacion = login(correo, CLAVE).renovacion();
        List<Respuesta> r = conLaFilaRetenida(cuenta(correo), () -> renovar(renovacion),
                () -> aceptarInvitacion(correo, NUEVA));
        assertThat(r).extracting(Respuesta::estado).containsExactly(200, 200);
        assertThat(renovar(r.get(0).renovacion()).estado()).isEqualTo(401);
    }

    @Test
    void cambiarLaClaveCierraLaSesionQueElegiaEmpresa() {
        EmpresaPrueba e = conInvitacion();
        Respuesta entrada = login(e.adminCorreo(), CLAVE);
        List<Respuesta> r = conLaFilaRetenida(cuenta(e.adminCorreo()), () -> elegirEmpresa(entrada, e.id()),
                () -> aceptarInvitacion(e.adminCorreo(), NUEVA));
        assertThat(r).extracting(Respuesta::estado).containsExactly(200, 200);
        assertThat(renovar(r.get(0).renovacion()).estado()).isEqualTo(401);
    }

    @Test
    void renovarOElegirDespuesDeCambiarLaClaveSeRechaza() {
        EmpresaPrueba e = conInvitacion();
        String renovacion = login(e.adminCorreo(), CLAVE).renovacion();
        Respuesta entrada = login(e.adminCorreo(), CLAVE);
        List<Respuesta> r = conLaFilaRetenida(cuenta(e.adminCorreo()), () -> aceptarInvitacion(e.adminCorreo(), NUEVA),
                () -> renovar(renovacion), () -> elegirEmpresa(entrada, e.id()));
        assertThat(r).extracting(Respuesta::estado).containsExactly(200, 401, 401);
    }

    // ---------- Operadores ----------

    private record Operadora(String id, String correo, String renovacion) {}

    private Operadora operadora() {
        String correo = "op" + UUID.randomUUID().toString().substring(0, 8) + "@plataforma.test";
        Respuesta r = post_(OPERADORES, tokenOperador(), Map.of("correo", correo, "nombre", "Operadora",
                "rol", "SOPORTE", "clave", CLAVE));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return new Operadora(r.texto("id"), correo, login(correo, CLAVE).renovacion());
    }

    private void despuesNoSeRenueva(Operadora o, Supplier<Respuesta> operacion) {
        List<Respuesta> r = conLaFilaRetenida(cuenta(o.correo()), operacion, () -> renovar(o.renovacion()));
        assertThat(r).extracting(Respuesta::estado).containsExactly(200, 401);
    }

    private void seCierraLaSesionQueSeRenovaba(Operadora o, Supplier<Respuesta> operacion) {
        List<Respuesta> r = conLaFilaRetenida(cuenta(o.correo()), () -> renovar(o.renovacion()), operacion);
        assertThat(r).extracting(Respuesta::estado).containsExactly(200, 200);
        patch_(OPERADORES + "/" + o.id() + "/estado", tokenOperador(), Map.of("activo", true));
        assertThat(renovar(r.get(0).renovacion()).estado()).isEqualTo(401);
    }

    @Test
    void desactivarOCambiarElRolCierraLaSesionQueSeRenovaba() {
        String token = tokenOperador();
        Operadora desactivada = operadora();
        seCierraLaSesionQueSeRenovaba(desactivada, () -> patch_(OPERADORES + "/" + desactivada.id() + "/estado", token,
                Map.of("activo", false)));
        Operadora conOtroRol = operadora();
        seCierraLaSesionQueSeRenovaba(conOtroRol, () -> put_(OPERADORES + "/" + conOtroRol.id() + "/rol", token,
                Map.of("rol", "VENTAS")));

        Operadora yaDesactivada = operadora();
        despuesNoSeRenueva(yaDesactivada, () -> patch_(OPERADORES + "/" + yaDesactivada.id() + "/estado", token,
                Map.of("activo", false)));
        Operadora yaConOtroRol = operadora();
        despuesNoSeRenueva(yaConOtroRol, () -> put_(OPERADORES + "/" + yaConOtroRol.id() + "/rol", token,
                Map.of("rol", "VENTAS")));
    }

    @Test
    void entrarMientrasSeDesactivaNoDevuelveElRol() {
        Operadora o = operadora();
        assertThat(login(o.correo(), "otraClave123").estado()).isEqualTo(401);
        String token = tokenOperador();
        List<Respuesta> r = conLaFilaRetenida(cuenta(o.correo()),
                () -> patch_(OPERADORES + "/" + o.id() + "/estado", token, Map.of("activo", false)),
                () -> login(o.correo(), CLAVE));
        assertThat(r).extracting(Respuesta::estado).containsExactly(200, 200);
        assertThat(get_("/api/v1/plataforma/empresas", r.get(1).texto("tokenAcceso")).estado()).isEqualTo(403);
        assertThat(filas(CONTROL, "SELECT operador FROM " + cuenta(o.correo())).get(0).get("operador"))
                .isEqualTo(false);
    }

    @Test
    void dosAdministradoresQueSeCambianEntreSiNoSeBloquean() {
        Operadora a = operadora();
        Operadora b = operadora();
        String token = tokenOperador();
        for (Operadora o : List.of(a, b)) {
            assertThat(put_(OPERADORES + "/" + o.id() + "/rol", token, Map.of("rol", "ADMIN")).estado()).isEqualTo(200);
        }
        List<Respuesta> r = conLaFilaRetenida(cuenta(b.correo()),
                () -> put_(OPERADORES + "/" + a.id() + "/rol", token, Map.of("rol", "SOPORTE")),
                () -> put_(OPERADORES + "/" + b.id() + "/rol", token, Map.of("rol", "SOPORTE")));
        assertThat(r).extracting(Respuesta::estado).containsExactly(200, 200);
    }

    // ---------- Acceso a una empresa ----------

    @Test
    void quitarElAccesoCierraLaSesionQueSeAbriaAunqueSeDevuelva() {
        EmpresaPrueba e = nuevaEmpresa();
        String correo = "ana" + e.ruc() + "@empresa.test";
        String id = invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", "Ana",
                "roles", rolMinimo(e.token()))).texto("id");
        String estado = "/api/v1/usuarios/" + id + "/estado";
        Supplier<Respuesta> quitar = () -> patch_(estado, e.token(), Map.of("activo", false));

        String renovacion = elegirEmpresa(login(correo, CLAVE), e.id()).renovacion();
        Respuesta entrada = login(correo, CLAVE);
        for (Supplier<Respuesta> abre : List.<Supplier<Respuesta>>of(() -> renovar(renovacion),
                () -> elegirEmpresa(entrada, e.id()))) {
            List<Respuesta> r = conLaFilaRetenida(cuenta(correo), abre, quitar);
            assertThat(r.get(0).estado()).isEqualTo(200);
            assertThat(r.get(1).estado()).isBetween(200, 204);
            assertThat(patch_(estado, e.token(), Map.of("activo", true)).estado()).isBetween(200, 204);
            assertThat(renovar(r.get(0).renovacion()).estado()).isEqualTo(401);
        }

        // En el otro orden, ni una ni otra llega a abrirse.
        String otra = elegirEmpresa(login(correo, CLAVE), e.id()).renovacion();
        Respuesta otraEntrada = login(correo, CLAVE);
        List<Respuesta> r = conLaFilaRetenida(cuenta(correo), quitar, () -> renovar(otra),
                () -> elegirEmpresa(otraEntrada, e.id()));
        assertThat(r).extracting(Respuesta::estado).endsWith(401, 403);
    }

    // ---------- Registro público con una cuenta existente ----------

    @Test
    void registrarUnaEmpresaNoQuitaUnBloqueoQueSePusoMientrasTanto() throws Exception {
        String correo = nuevaEmpresa().adminCorreo();
        CompletableFuture<Respuesta> registro;
        try (var c = java.sql.DriverManager.getConnection(urlBase(CONTROL), "postgres", "");
             var st = c.createStatement()) {
            c.setAutoCommit(false);
            st.execute("UPDATE auth.usuario SET bloqueado_hasta = now() + interval '15 minutes' WHERE correo = '"
                    + correo + "'");
            registro = CompletableFuture.supplyAsync(() -> post_("/api/v1/registro", null,
                    solicitudRegistro(nuevoRuc(), "GENERAL", correo)));
            TimeUnit.SECONDS.sleep(3);
            assertThat(registro).as("espera el turno").isNotDone();
            c.commit();
        }
        assertThat(registro.get(30, TimeUnit.SECONDS).codigo()).isEqualTo("CUENTA_BLOQUEADA");
        assertThat(login(correo, CLAVE).estado()).as("sigue bloqueada").isEqualTo(401);
    }

    // ---------- Otras personas ----------

    @Test
    void otraPersonaNoEspera() {
        String ana = nuevaEmpresa().adminCorreo();
        Respuesta luis = login(nuevaEmpresa().adminCorreo(), CLAVE);
        String anaRenueva = login(ana, CLAVE).renovacion();
        conLaFilaRetenida(cuenta(ana), () -> renovar(anaRenueva), () -> {
            // Con la cuenta de Ana retenida, Luis renueva; recién después Ana vuelve a pedir algo y espera.
            assertThat(CompletableFuture.supplyAsync(() -> renovar(luis.renovacion())).orTimeout(5, TimeUnit.SECONDS)
                    .join().estado()).isEqualTo(200);
            return login(ana, CLAVE);
        });
    }

    @Test
    void lasSesionesDeUnaPersonaSeCierranSoloConSuTurno() {
        // accessTargetWhere incluye las referencias (tokens::revocarDeUsuario), no solo las llamadas.
        noClasses().that().doNotHaveFullyQualifiedName(SesionesPersona.class.getName())
                .should().accessTargetWhere(DescribedPredicate.describe("cierra las sesiones de una persona",
                        a -> a.getTargetOwner().isEquivalentTo(TokenRenovacionRepositorio.class)
                                && a.getTarget().getName().startsWith("revocarDeUsuario")))
                .check(new ClassFileImporter().withImportOption(new ImportOption.DoNotIncludeTests())
                        .importPackages("pe.gestion.auth"));
    }
}
