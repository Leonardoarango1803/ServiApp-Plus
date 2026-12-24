package pe.gestion.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.soporte.PruebaIntegracion;

/**
 * Cambio auditoria-y-observabilidad, tareas 4.1 y 4.2: consulta, detalle, auditoría limitada por sede y descarga en
 * CSV del registro de auditoría.
 */
class ConsultaAuditoriaTest extends PruebaIntegracion {

    private static final String URL = "/api/v1/registros-auditoria";

    private EmpresaPrueba e;

    record Usuario(String id, String token) {}

    @BeforeEach
    void prepararEmpresa() {
        e = nuevaEmpresa();
    }

    // ---------- Ayudas ----------

    private String base() {
        return baseDe(e.id());
    }

    /** Inserta un registro con la fecha indicada (hora de Lima) y devuelve su id. */
    private String registro(String fecha, String usuarioId, String modulo, String accion, String sedeId) {
        return registro(fecha, usuarioId, modulo, accion, sedeId, null);
    }

    private String registro(String fecha, String usuarioId, String modulo, String accion, String sedeId,
                            String extra) {
        String id = UUID.randomUUID().toString();
        sql(base(), "INSERT INTO auditoria (id, fecha, actor, usuario_id, tipo, modulo, accion, recurso_tipo, "
                + "recurso_id, sede_id, cambios) VALUES ('" + id + "', TIMESTAMPTZ '" + fecha + "-05', 'USUARIO', "
                + texto(usuarioId) + ", 'ACCION', " + texto(modulo) + ", " + texto(accion) + ", 'PRUEBA', "
                + texto(extra) + ", " + texto(sedeId) + ", "
                + "'[{\"campo\": \"valor\", \"antes\": \"MINORISTA\", \"despues\": \"MAYORISTA\"}]'::jsonb)");
        return id;
    }

    private static String texto(String valor) {
        return valor == null ? "NULL" : "'" + valor.replace("'", "''") + "'";
    }

    private static List<String> ids(JsonNode pagina) {
        List<String> ids = new ArrayList<>();
        pagina.path("contenido").forEach(n -> ids.add(n.path("id").asText()));
        return ids;
    }

    private static boolean nulo(JsonNode n) {
        return n.isNull() || n.isMissingNode();
    }

    private String idCuenta(String correo) {
        return filas(CONTROL, "SELECT id::text AS id FROM auth.usuario WHERE lower(correo) = lower('" + correo + "')")
                .get(0).get("id").toString();
    }

    private Usuario usuarioCon(String nombre, String... permisos) {
        Respuesta rol = post_("/api/v1/roles", e.token(), Map.of("nombre", "Rol " + nombre, "permisos", Set.of(permisos)));
        assertThat(rol.estado()).as(rol.cuerpo().toString()).isEqualTo(201);
        String correo = nombre.toLowerCase() + e.ruc() + "@empresa.test";
        Respuesta u = invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", nombre,
                "claveTemporal", CLAVE, "roles", Set.of(rol.texto("id"))));
        assertThat(u.estado()).as(u.cuerpo().toString()).isEqualTo(201);
        return new Usuario(u.texto("id"), tokenEmpresa(correo, CLAVE, e.id()));
    }

    private String crearSede(String codigo) {
        Respuesta r = post_("/api/v1/sedes", e.token(), Map.of("codigo", codigo, "nombre", "Sede " + codigo,
                "direccion", "Av. " + codigo, "telefono", "014445566"));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.texto("id");
    }

    private String principal() {
        for (JsonNode s : get_("/api/v1/sedes?todas=true", e.token()).cuerpo()) {
            if (s.path("principal").asBoolean()) return s.path("id").asText();
        }
        throw new AssertionError("Sin sede principal");
    }

    private Respuesta exigir(Respuesta r, int estado) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(estado);
        return r;
    }

    // ---------- Consulta ----------

    @Test
    void filtroPorUsuarioYModuloDelMasRecienteAlMasAntiguo() {
        String ana = UUID.randomUUID().toString();
        String beto = UUID.randomUUID().toString();
        String r1 = registro("2026-05-10 09:00:00", ana, "VENTAS", "VENTAS.VENTA_ANULADA", null);
        String r2 = registro("2026-05-20 18:30:00", ana, "VENTAS", "VENTAS.VENTA_ANULADA", null);
        String r3 = registro("2026-05-31 23:59:00", ana, "VENTAS", "VENTAS.VENTA_ANULADA", null);
        registro("2026-05-15 10:00:00", ana, "PRECIOS", "PRECIOS.PRECIO_CAMBIADO", null);
        registro("2026-05-12 10:00:00", beto, "VENTAS", "VENTAS.VENTA_ANULADA", null);
        registro("2026-06-01 00:00:01", ana, "VENTAS", "VENTAS.VENTA_ANULADA", null);
        registro("2026-04-30 23:59:59", ana, "VENTAS", "VENTAS.VENTA_ANULADA", null);

        JsonNode pagina = exigir(get_(URL + "?desde=2026-05-01&hasta=2026-05-31&usuarioId=" + ana
                + "&modulo=ventas", e.token()), 200).cuerpo();
        assertThat(ids(pagina)).containsExactly(r3, r2, r1);
        assertThat(pagina.path("total").asLong()).isEqualTo(3);
        JsonNode primero = pagina.path("contenido").get(0);
        assertThat(primero.path("modulo").asText()).isEqualTo("VENTAS");
        assertThat(primero.path("usuarioId").asText()).isEqualTo(ana);
        assertThat(primero.has("cambios")).as("el listado no trae los cambios").isFalse();

        // Paginado: la segunda página de tamaño 2 trae el más antiguo.
        JsonNode segunda = exigir(get_(URL + "?desde=2026-05-01&hasta=2026-05-31&usuarioId=" + ana
                + "&modulo=VENTAS&pagina=1&tamano=2", e.token()), 200).cuerpo();
        assertThat(ids(segunda)).containsExactly(r1);
        assertThat(segunda.path("tamano").asInt()).isEqualTo(2);

        // Filtros por acción y recurso.
        assertThat(ids(exigir(get_(URL + "?desde=2026-05-01&hasta=2026-05-31&accion=PRECIOS.PRECIO_CAMBIADO",
                e.token()), 200).cuerpo())).hasSize(1);
        assertThat(exigir(get_(URL + "?desde=2026-05-01&hasta=2026-05-31&recursoTipo=PRUEBA", e.token()), 200)
                .cuerpo().path("total").asLong()).isEqualTo(5);

        // El tamaño se limita a 200.
        assertThat(exigir(get_(URL + "?tamano=5000", e.token()), 200).cuerpo().path("tamano").asInt()).isEqualTo(200);
    }

    @Test
    void sinFechasDevuelveLosUltimosSieteDias() {
        java.time.LocalDate hoy = pe.gestion.compartido.tiempo.Fechas.hoy();
        String reciente = registro(hoy.minusDays(2) + " 10:00:00", null, "CONFIGURACION", "PRUEBA.RECIENTE", null);
        registro(hoy.minusDays(10) + " 10:00:00", null, "CONFIGURACION", "PRUEBA.RECIENTE", null);
        assertThat(ids(exigir(get_(URL + "?accion=PRUEBA.RECIENTE", e.token()), 200).cuerpo()))
                .containsExactly(reciente);
        // Los registros propios de la empresa (inicio de sesión del administrador) también se ven.
        assertThat(exigir(get_(URL + "?accion=SESION.INICIADA", e.token()), 200).cuerpo().path("total").asLong())
                .isPositive();
    }

    @Test
    void rangoDemasiadoAmplio() {
        Respuesta r = get_(URL + "?desde=2026-01-01&hasta=2026-06-30", e.token());
        assertThat(r.estado()).isEqualTo(400);
        assertThat(r.codigo()).isEqualTo("VALIDACION");
        assertThat(r.cuerpo().toString()).contains("92 días");
        // 92 días exactos sí se permiten.
        assertThat(get_(URL + "?desde=2026-01-01&hasta=2026-04-02", e.token()).estado()).isEqualTo(200);
        assertThat(get_(URL + "?desde=2026-01-01&hasta=2026-04-03", e.token()).estado()).isEqualTo(400);
        // Fechas invertidas o mal escritas.
        assertThat(get_(URL + "?desde=2026-05-10&hasta=2026-05-01", e.token()).estado()).isEqualTo(400);
        assertThat(get_(URL + "?desde=10-05-2026", e.token()).estado()).isEqualTo(400);
        assertThat(get_(URL + "/archivo?desde=2026-01-01&hasta=2026-06-30", e.token()).estado()).isEqualTo(400);
    }

    @Test
    void sinPermisoResponde403() {
        String id = registro("2026-05-10 09:00:00", null, "VENTAS", "VENTAS.VENTA_ANULADA", null);
        Usuario vendedor = usuarioCon("Vendedor", "VENTAS:VER", "CONFIGURACION:PARAMETROS");
        assertThat(get_(URL, vendedor.token()).estado()).isEqualTo(403);
        assertThat(get_(URL + "/" + id, vendedor.token()).estado()).isEqualTo(403);
        assertThat(get_(URL + "/archivo", vendedor.token()).estado()).isEqualTo(403);
        assertThat(get_(URL, null).estado()).isEqualTo(401);
    }

    @Test
    void laApiNoPermiteModificarLaAuditoria() {
        String id = registro("2026-05-10 09:00:00", null, "VENTAS", "VENTAS.VENTA_ANULADA", null);
        assertThat(post_(URL, e.token(), Map.of()).estado()).isIn(404, 405);
        assertThat(put_(URL + "/" + id, e.token(), Map.of()).estado()).isIn(404, 405);
        assertThat(delete_(URL + "/" + id, e.token()).estado()).isIn(404, 405);
        assertThat(filas(base(), "SELECT id FROM auditoria WHERE id = '" + id + "'")).hasSize(1);
    }

    // ---------- Detalle ----------

    @Test
    void detalleConCambiosYNombres() {
        String admin = idCuenta(e.adminCorreo());
        String sede = principal();
        String id = registro("2026-05-10 09:00:00", admin, "CONFIGURACION", "CONFIGURACION.PARAMETRO_CAMBIADO",
                sede, "MODO_VENTAS");
        sql(base(), "INSERT INTO auditoria (id, fecha, actor, operador_id, acceso_soporte_id, tipo, metodo, ruta, "
                + "estado_http) VALUES ('" + UUID.randomUUID() + "', now(), 'SOPORTE', '" + idCuenta(OPERADOR) + "', '"
                + UUID.randomUUID() + "', 'SOLICITUD', 'POST', '/api/v1/productos', 201)");

        JsonNode d = exigir(get_(URL + "/" + id, e.token()), 200).cuerpo();
        assertThat(d.path("usuarioId").asText()).isEqualTo(admin);
        assertThat(d.path("usuarioNombre").asText()).isEqualTo("Admin " + e.ruc());
        assertThat(d.path("fecha").asText()).startsWith("2026-05-10");
        assertThat(d.path("sedeId").asText()).isEqualTo(sede);
        assertThat(d.path("sedeNombre").asText()).isNotBlank();
        assertThat(d.path("recursoId").asText()).isEqualTo("MODO_VENTAS");
        JsonNode cambio = d.path("cambios").get(0);
        assertThat(cambio.path("campo").asText()).isEqualTo("valor");
        assertThat(cambio.path("antes").asText()).isEqualTo("MINORISTA");
        assertThat(cambio.path("despues").asText()).isEqualTo("MAYORISTA");

        // Un registro de soporte trae el nombre del operador.
        JsonNode soporte = exigir(get_(URL + "?usuarioId=" + idCuenta(OPERADOR), e.token()), 200)
                .cuerpo().path("contenido").get(0);
        assertThat(soporte.path("operadorNombre").asText()).isEqualTo(filas(CONTROL,
                "SELECT nombre FROM auth.usuario WHERE id = '" + idCuenta(OPERADOR) + "'").get(0).get("nombre"));
        assertThat(soporte.path("actor").asText()).isEqualTo("SOPORTE");
        assertThat(nulo(soporte.path("usuarioNombre"))).isTrue();

        // Un usuario que ya no existe: solo el id.
        String huerfano = registro("2026-05-11 09:00:00", UUID.randomUUID().toString(), "VENTAS", "X.Y", null);
        JsonNode sinNombre = exigir(get_(URL + "/" + huerfano, e.token()), 200).cuerpo();
        assertThat(sinNombre.path("usuarioId").asText()).isNotBlank();
        assertThat(nulo(sinNombre.path("usuarioNombre"))).isTrue();

        assertThat(get_(URL + "/" + UUID.randomUUID(), e.token()).estado()).isEqualTo(404);
        assertThat(get_(URL + "/no-es-un-id", e.token()).estado()).isEqualTo(400);

        // Otra empresa no ve el registro.
        EmpresaPrueba ajena = nuevaEmpresa();
        assertThat(get_(URL + "/" + id, ajena.token()).estado()).isEqualTo(404);
    }

    // ---------- Sedes ----------

    @Test
    void usuarioDeUnaSedeVeSoloSusRegistros() {
        String centro = principal();
        String norte = crearSede("NORTE");
        Usuario auditor = usuarioCon("Auditor", "CONFIGURACION:AUDITORIA");
        exigir(put_("/api/v1/usuarios/" + auditor.id() + "/sedes", e.token(),
                Map.of("sedeIds", List.of(norte), "sedePorDefectoId", norte)), 200);
        // Las sedes del usuario cambiaron: se vuelve a tomar su token.
        String token = tokenEmpresa("auditor" + e.ruc() + "@empresa.test", CLAVE, e.id());

        String deNorte = registro("2026-05-10 09:00:00", null, "VENTAS", "VENTAS.VENTA_ANULADA", norte);
        String deCentro = registro("2026-05-11 09:00:00", null, "VENTAS", "VENTAS.VENTA_ANULADA", centro);
        String sinSede = registro("2026-05-12 09:00:00", null, "VENTAS", "VENTAS.VENTA_ANULADA", null);

        String rango = "?desde=2026-05-01&hasta=2026-05-31";
        assertThat(ids(exigir(get_(URL + rango, token), 200).cuerpo())).containsExactly(deNorte);
        // Pedir la sede ajena no amplía su alcance.
        assertThat(ids(exigir(get_(URL + rango + "&sedeId=" + centro, token), 200).cuerpo())).isEmpty();
        assertThat(exigir(get_(URL + "/" + deNorte, token), 200).cuerpo().path("id").asText()).isEqualTo(deNorte);
        assertThat(get_(URL + "/" + deCentro, token).estado()).isEqualTo(404);
        assertThat(get_(URL + "/" + sinSede, token).estado()).isEqualTo(404);

        Respuesta csv = exigir(get_(URL + "/archivo" + rango, token), 200);
        assertThat(lineas(csv)).hasSize(2);

        // El administrador, con todas las sedes, ve los tres.
        assertThat(ids(exigir(get_(URL + rango, e.token()), 200).cuerpo()))
                .containsExactly(sinSede, deCentro, deNorte);
        assertThat(ids(exigir(get_(URL + rango + "&sedeId=" + centro, e.token()), 200).cuerpo()))
                .containsExactly(deCentro);
    }

    // ---------- Descarga ----------

    private static List<String> lineas(Respuesta r) {
        String texto = r.cuerpo().asText();
        assertThat(texto).startsWith("\uFEFF");
        return List.of(texto.substring(1).split("\r\n"));
    }

    @Test
    void descargaDeUnMesQuedaRegistrada() {
        registro("2026-03-01 00:00:00", null, "VENTAS", "VENTAS.VENTA_ANULADA", null);
        registro("2026-03-15 12:00:00", null, "PRECIOS", "PRECIOS.PRECIO_CAMBIADO", null,
                "=HYPERLINK(\"http://x\")");
        registro("2026-03-31 23:59:59", null, "VENTAS", "VENTAS.VENTA_ANULADA", null);
        registro("2026-04-01 00:00:00", null, "VENTAS", "VENTAS.VENTA_ANULADA", null);

        Respuesta r = exigir(get_(URL + "/archivo?desde=2026-03-01&hasta=2026-03-31", e.token()), 200);
        List<String> lineas = lineas(r);
        assertThat(lineas).hasSize(4);
        assertThat(lineas.get(0)).startsWith("Fecha,Actor,Usuario,Operador").endsWith(",Id del registro");
        assertThat(lineas.get(1)).startsWith("2026-03-31 23:59:59");
        assertThat(lineas.get(3)).startsWith("2026-03-01 00:00:00");
        // Un texto que empieza como fórmula se neutraliza.
        assertThat(lineas.get(2)).contains("'=HYPERLINK").contains("MAYORISTA");

        List<Map<String, Object>> descargas = filas(base(), "SELECT * FROM auditoria WHERE accion = "
                + "'AUDITORIA.DESCARGADA'");
        assertThat(descargas).hasSize(1);
        Map<String, Object> d = descargas.get(0);
        assertThat(d.get("modulo")).isEqualTo("CONFIGURACION");
        assertThat(d.get("estado_http")).isEqualTo(200);
        assertThat(d.get("metodo")).isEqualTo("GET");
        assertThat(d.get("usuario_id").toString()).isEqualTo(idCuenta(e.adminCorreo()));
        assertThat(d.get("detalle").toString()).contains("\"desde\": \"2026-03-01\"").contains("\"hasta\": \"2026-03-31\"")
                .contains("\"filas\": 3");
    }

    @Test
    void descargaPorLotesConFechasRepetidas() {
        // 2 500 registros, de diez en diez con la misma fecha: la descarga recorre varios lotes sin repetir ni saltar.
        sql(base(), "INSERT INTO auditoria (id, fecha, actor, tipo, accion) SELECT gen_random_uuid(), "
                + "TIMESTAMPTZ '2026-02-10 12:00:00-05' + ((g / 10) || ' seconds')::interval, 'SISTEMA', 'ACCION', "
                + "'PRUEBA.LOTE' FROM generate_series(1, 2500) g");
        Respuesta r = exigir(get_(URL + "/archivo?desde=2026-02-01&hasta=2026-02-28&accion=PRUEBA.LOTE", e.token()),
                200);
        List<String> lineas = lineas(r);
        assertThat(lineas).hasSize(2501);
        assertThat(lineas.stream().skip(1).distinct().count()).isEqualTo(2500);
    }

    @Test
    void demasiadasFilas() {
        sql(base(), "INSERT INTO auditoria (id, fecha, actor, tipo, accion) SELECT gen_random_uuid(), "
                + "TIMESTAMPTZ '2026-02-10 12:00:00-05' + (g || ' seconds')::interval, 'SISTEMA', 'ACCION', "
                + "'PRUEBA.MASIVA' FROM generate_series(1, 50001) g");
        Respuesta r = get_(URL + "/archivo?desde=2026-02-01&hasta=2026-02-28", e.token());
        assertThat(r.estado()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("AUDITORIA_DEMASIADAS_FILAS");
        assertThat(filas(base(), "SELECT id FROM auditoria WHERE accion = 'AUDITORIA.DESCARGADA'")).isEmpty();
        // El listado de ese rango sí responde, paginado.
        assertThat(exigir(get_(URL + "?desde=2026-02-01&hasta=2026-02-28", e.token()), 200).cuerpo()
                .path("total").asLong()).isEqualTo(50001);
    }
}
