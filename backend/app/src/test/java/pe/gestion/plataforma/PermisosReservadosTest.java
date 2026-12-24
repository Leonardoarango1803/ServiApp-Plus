package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import pe.gestion.auth.seguridad.ConvertidorPrueba;
import pe.gestion.compartido.seguridad.UsuarioActual;

/** Cambio corregir-hallazgos-altos-seguridad, grupo 1: espacio reservado de permisos de la plataforma. */
class PermisosReservadosTest extends PruebaBackoffice {

    @Test
    void rolNoAceptaPermisosDeLaPlataformaNiFueraDelCatalogo() {
        EmpresaPrueba e = nuevaEmpresa();
        Respuesta plataforma = post_("/api/v1/roles", e.token(), Map.of("nombre", "Escalada",
                "permisos", Set.of("VENTAS:VER", "PLATAFORMA:ADMIN")));
        assertThat(plataforma.estado()).as(plataforma.cuerpo().toString()).isEqualTo(400);
        assertThat(plataforma.cuerpo().toString()).contains("permisos");

        Respuesta inventado = post_("/api/v1/roles", e.token(), Map.of("nombre", "Inventado",
                "permisos", Set.of("VENTAS:BORRAR_TODO")));
        assertThat(inventado.estado()).as(inventado.cuerpo().toString()).isEqualTo(400);
        assertThat(inventado.cuerpo().toString()).contains("permisos");

        Respuesta real = post_("/api/v1/roles", e.token(), Map.of("nombre", "Vendedor",
                "permisos", Set.of("VENTAS:VER", "VENTAS:CREAR")));
        assertThat(real.estado()).as(real.cuerpo().toString()).isEqualTo(201);
        Respuesta escalar = put_("/api/v1/roles/" + real.texto("id"), e.token(), Map.of("nombre", "Vendedor",
                "permisos", Set.of("VENTAS:VER", "PLATAFORMA:SOPORTE")));
        assertThat(escalar.estado()).as(escalar.cuerpo().toString()).isEqualTo(400);
    }

    @Test
    void catalogoNoAceptaElModuloPlataforma() {
        Respuesta r = post_("/api/v1/plataforma/modulos", tokenOperador(), Map.of("codigo", "PLATAFORMA",
                "nombre", "Reservado", "descripcion", "x", "dependencias", Set.of(), "permisos", Set.of()));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(400);
        assertThat(r.cuerpo().toString()).contains("codigo");
    }

    @Test
    void convertidorIgnoraPermisosReservados() {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "RS256").subject("u")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60))
                .claim(UsuarioActual.CLAIM_PERMISOS, List.of("VENTAS:VER", "PLATAFORMA:ADMIN", "PLATAFORMA"))
                .claim(UsuarioActual.CLAIM_PLATAFORMA, false)
                .build();
        List<String> autoridades = ConvertidorPrueba.autoridades(jwt).stream()
                .map(GrantedAuthority::getAuthority).toList();
        assertThat(autoridades).containsExactly("VENTAS:VER");
    }

    @Test
    void operadorConPermisoDePlataformaEnSuEmpresaNoEsAdmin() {
        EmpresaPrueba e = nuevaEmpresa();
        // El administrador de la empresa, con el correo verificado, es también operador SOPORTE de la plataforma.
        sql(CONTROL, "UPDATE auth.usuario SET correo_verificado = true WHERE correo = '" + e.adminCorreo() + "'");
        Respuesta op = post_("/api/v1/plataforma/operadores", tokenOperador(), Map.of("correo", e.adminCorreo(),
                "nombre", "Soporte con empresa", "rol", "SOPORTE", "clave", CLAVE));
        assertThat(op.estado()).as(op.cuerpo().toString()).isEqualTo(201);
        // Un rol con PLATAFORMA:ADMIN guardado antes de la regla (directo en la base).
        sql(baseDe(e.id()), "INSERT INTO rol_permiso (rol_id, permiso) SELECT id, 'PLATAFORMA:ADMIN' FROM rol "
                + "WHERE nombre = 'Administrador'");

        String token = tokenEmpresa(e.adminCorreo(), CLAVE, e.id());
        assertThat(get_("/api/v1/plataforma/operadores", token).estado()).isEqualTo(403);
        assertThat(get_("/api/v1/plataforma/empresas/" + e.id(), token).estado()).isEqualTo(200);
    }
}
