package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.api.CatalogoPermisos;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.plataforma.inicio.CatalogoInicio;

/** Cambio inicio-por-rol-y-persona: inicio original, de cada rol y de cada persona. */
class InicioPersonalizadoTest extends PruebaBackoffice {

    private static final String INICIO = "/api/v1/inicio";
    private static final String ROLES = "/api/v1/roles";

    @Autowired
    CatalogoPermisos permisos;

    private EmpresaPrueba e;

    // ---------- Capas ----------

    @Test
    void lasTresCapasYSuOrigen() {
        e = empresaConPlan("PRO");
        String cajero = rol("Cajero", "VENTAS:CREAR", "VENTAS:COBRAR", "INVENTARIO:VER");
        String luis = tokenDe(persona("luis", cajero));
        String ana = tokenDe(persona("ana", cajero));

        Respuesta original = get_(INICIO, luis);
        assertThat(original.estado()).as(original.cuerpo().toString()).isEqualTo(200);
        assertThat(original.texto("origen")).isEqualTo("ORIGINAL");
        assertThat(original.texto("rolId")).isEqualTo(cajero);
        assertThat(tarjetas(original)).containsExactly("RESUMEN:3", "TAREAS:5", "AGENDA:4");
        assertThat(accesos(original)).containsExactly("NUEVA_VENTA", "REGISTRAR_COBRO");

        // Quien administra arma el inicio del rol.
        Respuesta delRol = put_(ROLES + "/" + cajero + "/inicio", e.token(),
                inicio(List.of("REGISTRAR_COBRO", "NUEVA_VENTA"), "POR_REPONER", 6, "RESUMEN", 3));
        assertThat(delRol.estado()).as(delRol.cuerpo().toString()).isEqualTo(200);
        assertThat(delRol.texto("origen")).isEqualTo("ROL");
        Respuesta vistoPorLuis = get_(INICIO, luis);
        assertThat(vistoPorLuis.texto("origen")).isEqualTo("ROL");
        assertThat(tarjetas(vistoPorLuis)).containsExactly("POR_REPONER:6", "RESUMEN:3");
        assertThat(accesos(vistoPorLuis)).containsExactly("REGISTRAR_COBRO", "NUEVA_VENTA");

        // Luis personaliza el suyo; Ana no.
        Respuesta propio = put_(INICIO, luis, inicio(List.of("NUEVA_VENTA"), "TAREAS", 12));
        assertThat(propio.estado()).as(propio.cuerpo().toString()).isEqualTo(200);
        assertThat(propio.texto("origen")).isEqualTo("PERSONA");

        // Un cambio del rol solo llega a quien no personalizó el suyo.
        assertThat(put_(ROLES + "/" + cajero + "/inicio", e.token(), inicio(List.of(), "AGENDA", 4)).estado())
                .isEqualTo(200);
        assertThat(tarjetas(get_(INICIO, ana))).containsExactly("AGENDA:4");
        Respuesta suyo = get_(INICIO, luis);
        assertThat(suyo.texto("origen")).isEqualTo("PERSONA");
        assertThat(tarjetas(suyo)).containsExactly("TAREAS:12");

        // Volver al de su rol, y el rol al original.
        Respuesta vuelta = delete_(INICIO, luis);
        assertThat(vuelta.estado()).isEqualTo(200);
        assertThat(vuelta.texto("origen")).isEqualTo("ROL");
        assertThat(tarjetas(vuelta)).containsExactly("AGENDA:4");
        assertThat(delete_(ROLES + "/" + cajero + "/inicio", e.token()).texto("origen")).isEqualTo("ORIGINAL");
        assertThat(get_(INICIO, ana).texto("origen")).isEqualTo("ORIGINAL");

        // El inicio del rol se audita; el de cada persona, no.
        List<Map<String, Object>> registro = filas(baseDe(e.id()), "SELECT accion, recurso_id FROM auditoria"
                + " WHERE accion LIKE 'ROLES.INICIO%' ORDER BY fecha");
        assertThat(registro).extracting(f -> f.get("accion"))
                .containsExactly("ROLES.INICIO_CAMBIADO", "ROLES.INICIO_CAMBIADO", "ROLES.INICIO_ORIGINAL");
        assertThat(registro).allMatch(f -> cajero.equals(f.get("recurso_id").toString()));
        assertThat(filas(baseDe(e.id()), "SELECT 1 FROM auditoria WHERE accion LIKE '%INICIO%'"
                + " AND accion NOT LIKE 'ROLES.%'")).isEmpty();
    }

    @Test
    void conVariosRolesMandaElPrincipalYElCatalogoSumaLosDos() {
        e = empresaConPlan("PRO");
        String cajero = rol("Cajero", "VENTAS:CREAR");
        String almacenero = rol("Almacenero", "INVENTARIO:VER", "INVENTARIO:TRASLADAR");
        put_(ROLES + "/" + almacenero + "/inicio", e.token(), inicio(List.of("NUEVO_TRASLADO"), "POR_REPONER", 4));
        put_(ROLES + "/" + cajero + "/inicio", e.token(), inicio(List.of("NUEVA_VENTA"), "RESUMEN", 3));
        String id = persona("mixta", cajero);
        assertThat(put_("/api/v1/usuarios/" + id + "/roles", e.token(), Map.of("roles", List.of(cajero, almacenero)))
                .estado()).isEqualTo(204);
        String token = tokenDe(id);

        Respuesta r = get_(INICIO, token);
        assertThat(r.texto("origen")).isEqualTo("ROL");
        assertThat(r.texto("rolId")).isEqualTo(cajero);
        assertThat(accesos(r)).containsExactly("NUEVA_VENTA");

        Respuesta catalogo = get_(INICIO + "/catalogo", token);
        assertThat(catalogo.cuerpo().path("tarjetas").findValuesAsText("codigo")).contains("POR_REPONER", "RESUMEN")
                .doesNotContain("EQUIPO_HOY", "MI_CAJA");
        assertThat(textos(catalogo.cuerpo().path("accesos"))).containsExactly("NUEVA_VENTA", "NUEVO_TRASLADO");
        assertThat(put_(INICIO, token, inicio(List.of("NUEVO_TRASLADO", "NUEVA_VENTA"), "POR_REPONER", 4))
                .estado()).isEqualTo(200);
    }

    // ---------- Originales ----------

    @Test
    void elOriginalDelAdministradorSegunSusModulos() {
        e = empresaConPlan("BASICO");
        Respuesta r = get_(INICIO, e.token());
        assertThat(r.texto("origen")).isEqualTo("ORIGINAL");
        // Sin compras ni planilla no hay visto bueno; sin compras ni finanzas, solo queda la nueva venta.
        assertThat(tarjetas(r)).containsExactly("RESUMEN:3", "TAREAS:5", "AGENDA:4", "SEDES:6");
        assertThat(accesos(r)).containsExactly("NUEVA_VENTA");

        e = empresaConPlan("PRO");
        Respuesta pro = get_(INICIO, e.token());
        List<String> catalogo = textos(get_(INICIO + "/catalogo", e.token()).cuerpo().path("accesos"));
        assertThat(tarjetas(pro)).startsWith("RESUMEN:3", "TAREAS:5", "AGENDA:4", "SEDES:6");
        assertThat(accesos(pro)).isEqualTo(List.of("NUEVA_VENTA", "RECIBIR_PEDIDO", "REGISTRAR_GASTO").stream()
                .filter(catalogo::contains).toList());
    }

    @Test
    void unRolCreadoPorLaEmpresaEmpiezaConLoBasico() {
        e = nuevaEmpresa();
        String apoyo = rol("Apoyo de campaña", "VENTAS:CREAR");
        Respuesta r = get_(INICIO, tokenDe(persona("apoyo", apoyo)));
        assertThat(r.texto("origen")).isEqualTo("ORIGINAL");
        assertThat(tarjetas(r)).containsExactly("RESUMEN:3", "TAREAS:5", "AGENDA:4");
        assertThat(accesos(r)).containsExactly("NUEVA_VENTA");
        Respuesta delRol = get_(ROLES + "/" + apoyo + "/inicio", e.token());
        assertThat(delRol.texto("origen")).isEqualTo("ORIGINAL");
        assertThat(accesos(delRol)).containsExactly("NUEVA_VENTA");
    }

    // ---------- Catálogo ----------

    @Test
    void cadaPermisoYModuloDelCatalogoExiste() {
        Set<String> todos = permisos.todos();
        Set<String> modulos = Set.of(Modulos.CONFIGURACION, Modulos.INVENTARIO, Modulos.ALMACENES, Modulos.VENTAS,
                Modulos.PERSONAL, Modulos.CAJA, Modulos.PLANILLA, Modulos.COMPRAS, Modulos.FINANZAS,
                Modulos.NOTIFICACIONES, Modulos.PRECIOS, Modulos.SIMULADORES, Modulos.REPORTES, Modulos.TIENDA_WEB,
                Modulos.PAGOS_EN_LINEA, Modulos.MESA_AYUDA, Modulos.FACTURACION);
        for (CatalogoInicio.Tarjeta t : CatalogoInicio.Tarjeta.values()) {
            assertThat(todos).as(t.name()).containsAll(t.permisos());
            if (t.modulo() != null) assertThat(modulos).as(t.name()).contains(t.modulo());
            assertThat(t.minimo()).as(t.name()).isBetween(1, t.inicial());
        }
        for (CatalogoInicio.Acceso a : CatalogoInicio.Acceso.values()) {
            assertThat(todos).as(a.name()).containsAll(a.permisos());
            assertThat(modulos).as(a.name()).contains(a.modulo());
            assertThat(a.permisos()).allMatch(p -> p.startsWith(a.modulo() + ":"));
        }
        assertThat(Arrays.stream(CatalogoInicio.Tarjeta.values()).map(Enum::name)).doesNotHaveDuplicates();
    }

    @Test
    void unModuloQueSeApagaYVuelve() {
        e = empresaConPlan("BASICO");
        String op = tokenOperador();
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/modulos", op, Map.of("modulo", "CAJA")).estado())
                .isEqualTo(201);
        String cajero = rol("Cajero", "CAJA:OPERAR", "VENTAS:CREAR");
        String id = persona("caja", cajero);
        String token = tokenDe(id);
        assertThat(put_(INICIO, token, inicio(List.of("CERRAR_CAJA", "NUEVA_VENTA"), "RESUMEN", 3, "MI_CAJA", 5,
                "AGENDA", 4)).estado()).isEqualTo(200);

        assertThat(delete_("/api/v1/plataforma/empresas/" + e.id() + "/modulos/CAJA", op).estado()).isEqualTo(204);
        Respuesta sin = get_(INICIO, tokenEmpresa(correoDe(id), CLAVE, e.id()));
        assertThat(tarjetas(sin)).containsExactly("RESUMEN:3", "AGENDA:4");
        assertThat(accesos(sin)).containsExactly("NUEVA_VENTA");

        post_("/api/v1/plataforma/empresas/" + e.id() + "/modulos", op, Map.of("modulo", "CAJA"));
        Respuesta con = get_(INICIO, tokenEmpresa(correoDe(id), CLAVE, e.id()));
        assertThat(tarjetas(con)).containsExactly("RESUMEN:3", "MI_CAJA:5", "AGENDA:4");
        assertThat(accesos(con)).containsExactly("CERRAR_CAJA", "NUEVA_VENTA");
    }

    @Test
    void sinElPermisoDesapareceElAcceso() {
        e = empresaConPlan("PRO");
        String almacenero = rol("Almacenero", "COMPRAS:RECIBIR", "INVENTARIO:VER");
        String id = persona("almacen", almacenero);
        assertThat(accesos(get_(INICIO, tokenDe(id)))).contains("RECIBIR_PEDIDO");
        assertThat(put_(ROLES + "/" + almacenero, e.token(), Map.of("nombre", "Almacenero",
                "permisos", Set.of("INVENTARIO:VER"))).estado()).isEqualTo(200);
        assertThat(accesos(get_(INICIO, tokenDe(id)))).doesNotContain("RECIBIR_PEDIDO");
    }

    // ---------- Validaciones ----------

    @Test
    void validacionesAlGuardarElPropio() {
        e = empresaConPlan("PRO");
        String token = tokenDe(persona("cajera", rol("Cajero", "VENTAS:CREAR", "VENTAS:COBRAR", "CAJA:OPERAR")));
        assertThat(put_(INICIO, token, inicio(List.of("NUEVA_VENTA"), "RESUMEN", 3)).estado()).isEqualTo(200);

        List<String> siete = List.of("NUEVA_VENTA", "REGISTRAR_COBRO", "CERRAR_CAJA", "RECIBIR_PEDIDO",
                "NUEVO_TRASLADO", "AGREGAR_PRODUCTO", "CAMBIAR_PRECIO");
        exige(put_(INICIO, token, inicio(siete, "RESUMEN", 3)), "accesos");
        exige(put_(INICIO, token, inicio(List.of("NUEVA_VENTA", "NUEVA_VENTA"), "RESUMEN", 3)), "accesos");
        exige(put_(INICIO, token, inicio(List.of("NO_EXISTE"), "RESUMEN", 3)), "accesos");
        exige(put_(INICIO, token, inicio(List.of("RECIBIR_PEDIDO"), "RESUMEN", 3)), "accesos");
        exige(put_(INICIO, token, inicio(List.of("NUEVA_VENTA"))), "tarjetas");
        exige(put_(INICIO, token, inicio(List.of(), "EQUIPO_HOY", 5)), "tarjetas");
        exige(put_(INICIO, token, inicio(List.of(), "RESUMEN", 3, "RESUMEN", 4)), "tarjetas");
        exige(put_(INICIO, token, inicio(List.of(), "TAREAS", 3)), "tarjetas");
        exige(put_(INICIO, token, inicio(List.of(), "TAREAS", 13)), "tarjetas");
        exige(put_(INICIO, token, inicio(List.of(), "X".repeat(5000), 4)), "tarjetas");
        exige(put_(INICIO, token, Map.of("tarjetas", List.of(Map.of("codigo", "RESUMEN", "ancho", 3)))), "accesos");

        // El inicio anterior queda como estaba.
        Respuesta r = get_(INICIO, token);
        assertThat(r.texto("origen")).isEqualTo("PERSONA");
        assertThat(tarjetas(r)).containsExactly("RESUMEN:3");
        assertThat(accesos(r)).containsExactly("NUEVA_VENTA");
    }

    @Test
    void elInicioDeUnRolSeValidaConSusPermisos() {
        e = empresaConPlan("PRO");
        String cajero = rol("Cajero", "VENTAS:CREAR");
        // Quien administra sí tiene PERSONAL:VER, pero el rol no.
        exige(put_(ROLES + "/" + cajero + "/inicio", e.token(), inicio(List.of(), "EQUIPO_HOY", 5)), "tarjetas");
        assertThat(get_(ROLES + "/" + cajero + "/inicio", e.token()).texto("origen")).isEqualTo("ORIGINAL");
        assertThat(get_(ROLES + "/" + UUID.randomUUID() + "/inicio", e.token()).estado()).isEqualTo(404);

        // El del Administrador también se puede cambiar.
        String admin = rolId("Administrador");
        Respuesta r = put_(ROLES + "/" + admin + "/inicio", e.token(), inicio(List.of("NUEVA_VENTA"), "EQUIPO_HOY", 5));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        assertThat(tarjetas(get_(INICIO, e.token()))).containsExactly("EQUIPO_HOY:5");
    }

    @Test
    void sinPermisoDeRolesNoSeTocaElInicioDeUnRol() {
        e = nuevaEmpresa();
        String cajero = rol("Cajero", "VENTAS:CREAR");
        String token = tokenDe(persona("gestora", rol("Gestora", "CONFIGURACION:USUARIOS", "VENTAS:CREAR")));
        assertThat(put_(ROLES + "/" + cajero + "/inicio", token, inicio(List.of(), "RESUMEN", 3)).estado())
                .isEqualTo(403);
        assertThat(get_(ROLES + "/" + cajero + "/inicio", token).estado()).isEqualTo(403);
        assertThat(delete_(ROLES + "/" + cajero + "/inicio", token).estado()).isEqualTo(403);
        assertThat(filas(baseDe(e.id()), "SELECT 1 FROM inicio_rol")).isEmpty();
    }

    @Test
    void borrarElRolBorraSuInicio() {
        e = nuevaEmpresa();
        String temporal = rol("Temporal", "VENTAS:CREAR");
        assertThat(put_(ROLES + "/" + temporal + "/inicio", e.token(), inicio(List.of(), "RESUMEN", 3)).estado())
                .isEqualTo(200);
        assertThat(delete_(ROLES + "/" + temporal, e.token()).estado()).isEqualTo(204);
        assertThat(filas(baseDe(e.id()), "SELECT 1 FROM inicio_rol")).isEmpty();
    }

    @Test
    void dosEmpresasNoSeMezclan() {
        e = nuevaEmpresa();
        String cajero = rol("Cajero", "VENTAS:CREAR");
        put_(INICIO, e.token(), inicio(List.of(), "AGENDA", 4));
        EmpresaPrueba otra = nuevaEmpresa();
        assertThat(get_(INICIO, otra.token()).texto("origen")).isEqualTo("ORIGINAL");
        assertThat(get_(ROLES + "/" + cajero + "/inicio", otra.token()).estado()).isEqualTo(404);
        assertThat(put_(ROLES + "/" + cajero + "/inicio", otra.token(), inicio(List.of(), "RESUMEN", 3)).estado())
                .isEqualTo(404);
        assertThat(get_(INICIO, e.token()).texto("origen")).isEqualTo("PERSONA");
    }

    // ---------- Soporte ----------

    @Test
    void unAccesoDeSoporteVeElOriginalYNoGuarda() {
        e = nuevaEmpresa();
        String cajero = rol("Cajero", "VENTAS:CREAR");
        assertThat(put_("/api/v1/parametros/SOPORTE_ESCRITURA", e.token(), Map.of("valor", "true")).estado())
                .isEqualTo(200);
        OperadorPrueba op = operador("SOPORTE");
        Respuesta a = post_("/api/v1/plataforma/empresas/" + e.id() + "/soporte", op.token(),
                Map.of("motivo", "Revisar el inicio", "minutos", 30, "modo", "COMPLETO"));
        assertThat(a.estado()).as(a.cuerpo().toString()).isEqualTo(201);
        String soporte = a.texto("token");

        Respuesta r = get_(INICIO, soporte);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        assertThat(r.texto("origen")).isEqualTo("ORIGINAL");
        assertThat(put_(INICIO, soporte, inicio(List.of(), "RESUMEN", 3)).estado()).isEqualTo(403);
        assertThat(delete_(INICIO, soporte).estado()).isEqualTo(403);
        assertThat(put_(ROLES + "/" + cajero + "/inicio", soporte, inicio(List.of(), "RESUMEN", 3)).estado())
                .isEqualTo(403);
        assertThat(filas(baseDe(e.id()), "SELECT 1 FROM inicio_usuario")).isEmpty();
        assertThat(filas(baseDe(e.id()), "SELECT 1 FROM inicio_rol")).isEmpty();
    }

    // ---------- Ayudas ----------

    private static Map<String, Object> inicio(List<String> accesos, Object... tarjetas) {
        List<Map<String, Object>> t = new ArrayList<>();
        for (int i = 0; i < tarjetas.length; i += 2) {
            t.add(Map.of("codigo", tarjetas[i], "ancho", tarjetas[i + 1]));
        }
        return Map.of("accesos", accesos, "tarjetas", t);
    }

    private static void exige(Respuesta r, String campo) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(400);
        assertThat(r.cuerpo().path("errores").findValuesAsText("campo")).contains(campo);
    }

    private static List<String> textos(JsonNode lista) {
        List<String> l = new ArrayList<>();
        lista.forEach(n -> l.add(n.asText()));
        return l;
    }

    private static List<String> accesos(Respuesta r) {
        return textos(r.cuerpo().path("accesos"));
    }

    private static List<String> tarjetas(Respuesta r) {
        List<String> l = new ArrayList<>();
        r.cuerpo().path("tarjetas").forEach(n -> l.add(n.path("codigo").asText() + ":" + n.path("ancho").asInt()));
        return l;
    }

    private String rol(String nombre, String... permisos) {
        Respuesta r = post_(ROLES, e.token(), Map.of("nombre", nombre, "permisos", Set.of(permisos)));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.texto("id");
    }

    private String rolId(String nombre) {
        for (JsonNode r : get_(ROLES, e.token()).cuerpo()) {
            if (nombre.equals(r.path("nombre").asText())) return r.path("id").asText();
        }
        throw new IllegalStateException("No existe el rol " + nombre);
    }

    private String persona(String prefijo, String rol) {
        Respuesta r = invitarYAceptar(e.token(), Map.of("correo", prefijo + UUID.randomUUID().toString()
                .substring(0, 8) + "@empresa.test", "nombre", prefijo, "roles", List.of(rol)));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.texto("id");
    }

    private String correoDe(String id) {
        for (JsonNode u : get_("/api/v1/usuarios", e.token()).cuerpo()) {
            if (id.equals(u.path("id").asText())) return u.path("correo").asText();
        }
        throw new IllegalStateException("No está el usuario " + id);
    }

    private String tokenDe(String id) {
        return tokenEmpresa(correoDe(id), CLAVE, e.id());
    }
}
