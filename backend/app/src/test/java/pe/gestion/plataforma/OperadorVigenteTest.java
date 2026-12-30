package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import pe.gestion.auth.CuentasApi;

/** Cambio corregir-hallazgos-medios-seguridad, tarea 2.5: vigencia y promoción de operadores. */
class OperadorVigenteTest extends PruebaBackoffice {

    @Autowired CuentasApi cuentas;

    @Test
    void operadorDesactivadoConElTokenVigente() {
        OperadorPrueba op = operador("SOPORTE");
        assertThat(get_("/api/v1/plataforma/empresas", op.token()).estado()).isEqualTo(200);
        assertThat(patch_("/api/v1/plataforma/operadores/" + op.id() + "/estado", tokenOperador(),
                Map.of("activo", false)).estado()).isEqualTo(200);
        // El token de acceso no venció, pero el operador ya no está activo.
        assertThat(get_("/api/v1/plataforma/empresas", op.token()).estado()).isEqualTo(401);
    }

    @Test
    void administradorDegradado() {
        OperadorPrueba admin = operador("ADMIN");
        String ruta = "/api/v1/plataforma/empresas/" + UUID.randomUUID() + "/respaldos/" + UUID.randomUUID()
                + "/restauracion";
        // Con el rol vigente, la ruta llega al servicio (respaldo inexistente).
        assertThat(post_(ruta, admin.token(), Map.of("motivo", "prueba")).estado()).isEqualTo(404);
        assertThat(put_("/api/v1/plataforma/operadores/" + admin.id() + "/rol", tokenOperador(),
                Map.of("rol", "VENTAS")).estado()).isEqualTo(200);
        assertThat(post_(ruta, admin.token(), Map.of("motivo", "prueba")).estado()).isEqualTo(401);
        assertThat(get_("/api/v1/plataforma/operadores", admin.token()).estado()).isEqualTo(401);
    }

    @Test
    void operadorReactivado() {
        OperadorPrueba op = operador("VENTAS");
        patch_("/api/v1/plataforma/operadores/" + op.id() + "/estado", tokenOperador(), Map.of("activo", false));
        assertThat(get_("/api/v1/plataforma/empresas", op.token()).estado()).isEqualTo(401);
        patch_("/api/v1/plataforma/operadores/" + op.id() + "/estado", tokenOperador(), Map.of("activo", true));
        String nuevo = login(op.correo(), CLAVE).texto("tokenAcceso");
        assertThat(get_("/api/v1/plataforma/empresas", nuevo).estado()).isEqualTo(200);
    }

    @Test
    void promoverUnaCuentaVerificada() {
        EmpresaPrueba e = nuevaEmpresa();
        String correo = "verificada" + e.ruc() + "@empresa.test";
        invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", "Usuaria verificada",
                "roles", rolMinimo(e.token())));
        String renovacion = login(correo, CLAVE).renovacion();

        Respuesta r = post_("/api/v1/plataforma/operadores", tokenOperador(), Map.of("correo", correo,
                "nombre", "Soporte", "rol", "SOPORTE", "clave", "OtraClave123"));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        // Su sesión anterior se cerró.
        assertThat(renovar(renovacion).estado())
                .isEqualTo(401);
        // Entra con su propia clave, no con la clave inicial enviada.
        assertThat(login(correo, "OtraClave123").estado()).isEqualTo(401);
        String token = login(correo, CLAVE).texto("tokenAcceso");
        assertThat(get_("/api/v1/plataforma/empresas", token).estado()).isEqualTo(200);
    }

    @Test
    void promoverUnaCuentaSinVerificar() {
        // La cuenta la creó el registro público: quien registró eligió la clave y nunca verificó el correo.
        EmpresaPrueba e = nuevaEmpresa();
        Respuesta r = post_("/api/v1/plataforma/operadores", tokenOperador(), Map.of("correo", e.adminCorreo(),
                "nombre", "Intento", "rol", "ADMIN", "clave", "OtraClave123"));
        assertThat(r.estado()).isEqualTo(409);
        assertThat(r.codigo()).isEqualTo("CORREO_NO_VERIFICADO");
        assertThat(filas(CONTROL, "SELECT 1 FROM auth.usuario WHERE correo = '" + e.adminCorreo()
                + "' AND (operador OR rol_operador IS NOT NULL)")).isEmpty();
        String token = login(e.adminCorreo(), CLAVE).texto("tokenAcceso");
        assertThat(get_("/api/v1/plataforma/empresas", token).estado()).isEqualTo(403);
    }

    @Test
    void operadorInicialConUnaCuentaSinVerificar() {
        EmpresaPrueba e = nuevaEmpresa();
        String renovacion = login(e.adminCorreo(), CLAVE).renovacion();

        cuentas.asegurarOperador(e.adminCorreo(), "ClaveConfigurada1");

        assertThat(login(e.adminCorreo(), CLAVE).estado()).isEqualTo(401);
        assertThat(renovar(renovacion).estado())
                .isEqualTo(401);
        String token = login(e.adminCorreo(), "ClaveConfigurada1").texto("tokenAcceso");
        assertThat(get_("/api/v1/plataforma/operadores", token).estado()).isEqualTo(200);
        assertThat(filas(CONTROL, "SELECT 1 FROM auth.usuario WHERE correo = '" + e.adminCorreo()
                + "' AND correo_verificado")).hasSize(1);
        // Quedaría como otro ADMIN activo para las pruebas del último administrador.
        sql(CONTROL, "UPDATE auth.usuario SET operador = false WHERE correo = '" + e.adminCorreo() + "'");
    }
}
