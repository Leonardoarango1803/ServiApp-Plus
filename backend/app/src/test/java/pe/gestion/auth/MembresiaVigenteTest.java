package pe.gestion.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.soporte.PruebaIntegracion;

/**
 * Cambio corregir-hallazgos-bajos-seguridad (hallazgos 21 y 23): el token de empresa deja de servir en cuanto la
 * membresía se desactiva o cambian los permisos del usuario, y desactivar revoca las renovaciones de esa empresa.
 */
class MembresiaVigenteTest extends PruebaIntegracion {

    @Autowired
    JwtEncoder encoder;

    @Autowired
    JwtDecoder decoder;

    private record Usuario(String id, String correo) {}

    private record Sesion(String acceso, String renovacion) {}

    private Usuario invitar(EmpresaPrueba e, String prefijo, Set<String> roles) {
        String correo = prefijo + UUID.randomUUID().toString().substring(0, 8) + "@empresa.test";
        Respuesta r = invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", prefijo, "claveTemporal", CLAVE,
                "roles", roles));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return new Usuario(r.texto("id"), correo);
    }

    private Sesion sesion(Usuario u, UUID empresa) {
        String acceso = login(u.correo(), CLAVE).texto("tokenAcceso");
        Respuesta r = put_("/api/v1/auth/sesiones/actual/empresa", acceso, Map.of("empresaId", empresa));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        return new Sesion(r.texto("tokenAcceso"), r.texto("tokenRenovacion"));
    }

    private String rol(EmpresaPrueba e, String nombre, Set<String> permisos) {
        return post_("/api/v1/roles", e.token(), Map.of("nombre", nombre, "permisos", permisos)).texto("id");
    }

    private int version(Usuario u, UUID empresa) {
        return ((Number) filas(CONTROL, "SELECT version FROM auth.membresia WHERE usuario_id = '" + u.id()
                + "' AND empresa_id = '" + empresa + "'").get(0).get("version")).intValue();
    }

    private String tienda(EmpresaPrueba e) {
        return get_("/api/v1/almacenes", e.token()).cuerpo().get(0).path("id").asText();
    }

    private String productoConStock(EmpresaPrueba e) {
        Respuesta p = post_("/api/v1/productos", e.token(), Map.of("codigo", "P-" + UUID.randomUUID().toString()
                .substring(0, 6), "nombre", "Arroz", "unidad", "UND", "costo", 3, "precio", 5));
        assertThat(p.estado()).as(p.cuerpo().toString()).isEqualTo(201);
        String producto = p.texto("id");
        assertThat(post_("/api/v1/inventario/ingresos", e.token(), Map.of("almacenId", tienda(e), "motivo", "COMPRA",
                "lineas", List.of(Map.of("productoId", producto, "cantidad", 20, "costoUnitario", 3)))).estado())
                .isEqualTo(201);
        return producto;
    }

    private Respuesta vender(String token, String producto) {
        return post_("/api/v1/ventas", token, Map.of("lineas", List.of(Map.of("productoId", producto, "cantidad", 1)),
                "pagos", List.of(Map.of("medioPago", "EFECTIVO", "monto", 5))));
    }

    private long ventas(EmpresaPrueba e) {
        return (long) filas(baseDe(e.id()), "SELECT count(*) AS n FROM venta").get(0).get("n");
    }

    @Test
    void elTokenDeEmpresaLlevaLaVersionDeLaMembresia() {
        EmpresaPrueba e = nuevaEmpresa();
        Usuario u = invitar(e, "version", rolMinimo(e.token()));
        Sesion s = sesion(u, e.id());
        assertThat(((Number) decoder.decode(s.acceso()).getClaims().get(UsuarioActual.CLAIM_VERSION_MEMBRESIA))
                .intValue()).isEqualTo(version(u, e.id()));
    }

    @Test
    void usuarioDesactivadoConElTokenVigente() {
        EmpresaPrueba e = nuevaEmpresa();
        String producto = productoConStock(e);
        Usuario cajero = invitar(e, "cajero", Set.of(rol(e, "Cajero", Set.of("VENTAS:VER", "VENTAS:CREAR"))));
        Sesion s = sesion(cajero, e.id());
        assertThat(vender(s.acceso(), producto).estado()).isEqualTo(201);
        long antes = ventas(e);

        assertThat(patch_("/api/v1/usuarios/" + cajero.id() + "/estado", e.token(), Map.of("activo", false)).estado())
                .isEqualTo(204);
        assertThat(vender(s.acceso(), producto).estado()).isEqualTo(401);
        assertThat(ventas(e)).isEqualTo(antes);

        // Reactivado, el token anterior tampoco vuelve a servir.
        assertThat(patch_("/api/v1/usuarios/" + cajero.id() + "/estado", e.token(), Map.of("activo", true)).estado())
                .isEqualTo(204);
        assertThat(vender(s.acceso(), producto).estado()).isEqualTo(401);
        assertThat(vender(sesion(cajero, e.id()).acceso(), producto).estado()).isEqualTo(201);
    }

    @Test
    void usuarioConMenosRolesYRenovacionConLosPermisosNuevos() {
        EmpresaPrueba e = nuevaEmpresa();
        String almacenero = rol(e, "Almacenero", Set.of("INVENTARIO:VER", "INVENTARIO:AJUSTAR"));
        String consulta = rol(e, "Consulta", Set.of("INVENTARIO:VER"));
        Usuario u = invitar(e, "almacen", Set.of(almacenero, consulta));
        Sesion s = sesion(u, e.id());
        int antes = version(u, e.id());

        assertThat(put_("/api/v1/usuarios/" + u.id() + "/roles", e.token(), Map.of("roles", Set.of(consulta)))
                .estado()).isEqualTo(204);
        assertThat(version(u, e.id())).isEqualTo(antes + 1);
        Respuesta ajuste = post_("/api/v1/inventario/ajustes", s.acceso(), Map.of("almacenId", tienda(e),
                "motivo", "CONTEO", "conteos", List.of(Map.of("productoId", UUID.randomUUID(), "cantidadContada", 1))));
        assertThat(ajuste.estado()).isEqualTo(401);
        assertThat(get_("/api/v1/almacenes", s.acceso()).estado()).isEqualTo(401);

        Respuesta renovada = post_("/api/v1/auth/sesiones/renovacion", null, Map.of("tokenRenovacion", s.renovacion()));
        assertThat(renovada.estado()).as(renovada.cuerpo().toString()).isEqualTo(200);
        String nuevo = renovada.texto("tokenAcceso");
        assertThat(((Number) decoder.decode(nuevo).getClaims().get(UsuarioActual.CLAIM_VERSION_MEMBRESIA)).intValue())
                .isEqualTo(antes + 1);
        assertThat(decoder.decode(nuevo).getClaimAsStringList(UsuarioActual.CLAIM_PERMISOS))
                .contains("INVENTARIO:VER").doesNotContain("INVENTARIO:AJUSTAR");
        assertThat(get_("/api/v1/almacenes", nuevo).estado()).isNotEqualTo(401);
        assertThat(post_("/api/v1/inventario/ajustes", nuevo, Map.of("almacenId", tienda(e), "motivo", "CONTEO",
                "conteos", List.of(Map.of("productoId", UUID.randomUUID(), "cantidadContada", 1)))).estado())
                .isEqualTo(403);
    }

    @Test
    void edicionDeUnRolCompartido() {
        EmpresaPrueba e = nuevaEmpresa();
        String cajero = rol(e, "Cajero", Set.of("VENTAS:VER", "VENTAS:CREAR"));
        Usuario ana = invitar(e, "ana", Set.of(cajero));
        Usuario luis = invitar(e, "luis", Set.of(cajero));
        // El administrador no tiene el rol: su versión no cambia. (El plan de prueba admite pocos usuarios.)
        Usuario admin = new Usuario(filas(CONTROL, "SELECT id FROM auth.usuario WHERE lower(correo) = lower('"
                + e.adminCorreo() + "')").get(0).get("id").toString(), e.adminCorreo());
        int vAna = version(ana, e.id());
        int vLuis = version(luis, e.id());
        int vAdmin = version(admin, e.id());
        Sesion sAna = sesion(ana, e.id());

        // Solo cambia el nombre: los permisos son los mismos y nadie pierde la sesión.
        assertThat(put_("/api/v1/roles/" + cajero, e.token(), Map.of("nombre", "Caja",
                "permisos", Set.of("VENTAS:VER", "VENTAS:CREAR"))).estado()).isEqualTo(200);
        assertThat(version(ana, e.id())).isEqualTo(vAna);
        assertThat(get_("/api/v1/ventas/configuracion", sAna.acceso()).estado()).isEqualTo(200);

        assertThat(put_("/api/v1/roles/" + cajero, e.token(), Map.of("nombre", "Caja",
                "permisos", Set.of("VENTAS:VER"))).estado()).isEqualTo(200);
        assertThat(version(ana, e.id())).isEqualTo(vAna + 1);
        assertThat(version(luis, e.id())).isEqualTo(vLuis + 1);
        assertThat(version(admin, e.id())).isEqualTo(vAdmin);
        assertThat(get_("/api/v1/ventas/configuracion", sAna.acceso()).estado()).isEqualTo(401);
    }

    @Test
    void tokenSinVersionFuncionaMientrasLaMembresiaNoCambie() {
        EmpresaPrueba e = nuevaEmpresa();
        Usuario u = invitar(e, "antiguo", Set.of(rol(e, "Lector", Set.of("VENTAS:VER"))));
        assertThat(version(u, e.id())).isZero();
        Instant ahora = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("gestion")
                .subject(u.id())
                .issuedAt(ahora)
                .expiresAt(ahora.plusSeconds(600))
                .claim("correo", u.correo())
                .claim(UsuarioActual.CLAIM_PLATAFORMA, false)
                .claim(UsuarioActual.CLAIM_PERMISOS, List.of("VENTAS:VER"))
                .claim(UsuarioActual.CLAIM_EMPRESA, e.id().toString())
                .build();
        String antiguo = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(),
                claims)).getTokenValue();
        assertThat(get_("/api/v1/ventas/configuracion", antiguo).estado()).isEqualTo(200);

        assertThat(patch_("/api/v1/usuarios/" + u.id() + "/estado", e.token(), Map.of("activo", false)).estado())
                .isEqualTo(204);
        assertThat(get_("/api/v1/ventas/configuracion", antiguo).estado()).isEqualTo(401);
    }

    @Test
    void desactivarRevocaLaRenovacionSoloEnEsaEmpresa() {
        EmpresaPrueba a = nuevaEmpresa();
        EmpresaPrueba b = nuevaEmpresa();
        String correo = "doble" + UUID.randomUUID().toString().substring(0, 8) + "@empresa.test";
        String id = invitarYAceptar(a.token(), Map.of("correo", correo, "nombre", "Doble", "claveTemporal", CLAVE,
                "roles", rolMinimo(a.token()))).texto("id");
        invitarYAceptar(b.token(), Map.of("correo", correo, "nombre", "Doble",
                "roles", rolMinimo(b.token())));
        Usuario u = new Usuario(id, correo);
        Sesion enA = sesion(u, a.id());
        Sesion enB = sesion(u, b.id());

        assertThat(patch_("/api/v1/usuarios/" + id + "/estado", a.token(), Map.of("activo", false)).estado())
                .isEqualTo(204);
        assertThat(post_("/api/v1/auth/sesiones/renovacion", null, Map.of("tokenRenovacion", enA.renovacion()))
                .estado()).isEqualTo(401);
        Respuesta renovadaB = post_("/api/v1/auth/sesiones/renovacion", null,
                Map.of("tokenRenovacion", enB.renovacion()));
        assertThat(renovadaB.estado()).as(renovadaB.cuerpo().toString()).isEqualTo(200);
        assertThat(get_("/api/v1/auth/sesiones/actual", enB.acceso()).estado()).isEqualTo(200);
    }
}
