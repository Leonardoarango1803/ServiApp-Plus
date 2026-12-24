package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.zaxxer.hikari.HikariDataSource;

import pe.gestion.compartido.archivos.AlmacenArchivos;
import pe.gestion.compartido.archivos.AlmacenRespaldos;
import pe.gestion.compartido.persistencia.AdministradorBasesDatos;
import pe.gestion.compartido.persistencia.FuentesDatosEmpresa;
import pe.gestion.compartido.respaldo.CifradoFlujo;
import pe.gestion.plataforma.empresas.MigradorEmpresas;
import pe.gestion.plataforma.respaldos.ClavesRespaldo;
import pe.gestion.plataforma.respaldos.RespaldosServicio;
import pe.gestion.plataforma.respaldos.RestauracionesServicio;

/** Restauración de un respaldo en una base nueva, con mantenimiento, verificación, fallos y limpieza. */
class RestauracionTest extends PruebaBackoffice {

    @Autowired RespaldosServicio respaldos;
    @Autowired RestauracionesServicio restauraciones;
    @Autowired AlmacenRespaldos almacen;
    @Autowired AlmacenArchivos archivos;
    @Autowired ClavesRespaldo claves;
    @Autowired AdministradorBasesDatos bd;
    @Autowired FuentesDatosEmpresa fuentes;

    private String respaldar(UUID empresa) {
        Respuesta r = post_("/api/v1/plataforma/empresas/" + empresa + "/respaldos", tokenOperador(),
                Map.of("motivo", "Para restaurar"));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(202);
        respaldos.ejecutarPendientes();
        return r.texto("id");
    }

    private Respuesta restaurar(UUID empresa, String respaldo, String ruc, String token) {
        return post_("/api/v1/plataforma/empresas/" + empresa + "/respaldos/" + respaldo + "/restauracion", token,
                Map.of("motivo", "Borrado accidental de productos", "ruc", ruc));
    }

    private JsonNode restauracion(UUID empresa, String id) {
        for (JsonNode n : get_("/api/v1/plataforma/empresas/" + empresa + "/restauraciones", tokenOperador()).cuerpo()) {
            if (n.path("id").asText().equals(id)) return n;
        }
        throw new AssertionError("Restauración no encontrada: " + id);
    }

    private String estadoRespaldo(UUID empresa, String id) {
        for (JsonNode n : get_("/api/v1/plataforma/empresas/" + empresa + "/respaldos", tokenOperador()).cuerpo()) {
            if (n.path("id").asText().equals(id)) return n.path("estado").asText();
        }
        throw new AssertionError("Respaldo no encontrado: " + id);
    }

    private String baseActual(UUID empresa) {
        return (String) filas(CONTROL, "SELECT nombre_bd FROM plataforma.empresa WHERE id = '" + empresa + "'")
                .get(0).get("nombre_bd");
    }

    private static boolean existeBase(String nombre) {
        return !filas("postgres", "SELECT 1 FROM pg_database WHERE datname = '" + nombre + "'").isEmpty();
    }

    @Test
    void restauraLosDatosYLosArchivosEnUnaBaseNueva() {
        EmpresaPrueba e = nuevaEmpresa();
        String base = baseDe(e.id());
        crearProducto(e.token(), "A1");
        crearProducto(e.token(), "A2");
        String foto = archivos.guardar(e.id(), "productos", "png", new byte[] {9, 8, 7});
        sql(base, "SELECT setval('kardex_id_seq', 500)");
        String respaldo = respaldar(e.id());

        // Después del respaldo: se pierden datos y una foto, y aparece un producto nuevo.
        sql(base, "UPDATE producto SET nombre = 'BORRADO'");
        archivos.eliminar(foto);
        crearProducto(e.token(), "NUEVO");

        assertThat(restaurar(e.id(), respaldo, "00000000000", tokenOperador()).codigo()).isEqualTo("CONFIRMACION_INVALIDA");
        assertThat(restaurar(e.id(), respaldo, e.ruc(), operador("SOPORTE").token()).estado()).isEqualTo(403);
        assertThat(restaurar(e.id(), UUID.randomUUID().toString(), e.ruc(), tokenOperador()).estado()).isEqualTo(404);

        String slug = "rest" + e.ruc();
        String tokenCanal = "canal" + e.ruc();
        sql(CONTROL, "INSERT INTO plataforma.tienda_direccion (slug, empresa_id, publicada) VALUES ('" + slug + "', '"
                + e.id() + "', true)");
        sql(CONTROL, "INSERT INTO plataforma.canal_atencion_directorio (token, empresa_id, canal_id) VALUES ('"
                + tokenCanal + "', '" + e.id() + "', '" + UUID.randomUUID() + "')");

        Respuesta r = restaurar(e.id(), respaldo, e.ruc(), tokenOperador());
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(202);
        assertThat(r.texto("estado")).isEqualTo("EN_CURSO");
        assertThat(r.texto("respaldoId")).isEqualTo(respaldo);
        assertThat(restaurar(e.id(), respaldo, e.ruc(), tokenOperador()).codigo()).isEqualTo("RESTAURACION_EN_CURSO");

        // En mantenimiento: la empresa no atiende; las demás sí.
        Respuesta enMantenimiento = get_("/api/v1/productos", e.token());
        assertThat(enMantenimiento.estado()).isEqualTo(503);
        assertThat(enMantenimiento.codigo()).isEqualTo("EMPRESA_EN_MANTENIMIENTO");
        EmpresaPrueba otra = nuevaEmpresa();
        assertThat(get_("/api/v1/productos", otra.token()).estado()).isEqualTo(200);
        Respuesta tienda = get_("/api/v1/publico/tiendas/" + slug, null);
        assertThat(tienda.estado()).isEqualTo(503);
        assertThat(tienda.codigo()).isEqualTo("EMPRESA_EN_MANTENIMIENTO");
        assertThat(post_("/api/v1/publico/mesa-ayuda/whatsapp/" + tokenCanal, null, Map.of("object", "x")).estado())
                .isEqualTo(503);

        restauraciones.ejecutarPendientes();

        JsonNode hecha = restauracion(e.id(), r.texto("id"));
        assertThat(hecha.path("estado").asText()).as(hecha.toString()).isEqualTo("COMPLETADA");
        assertThat(hecha.path("baseAnterior").asText()).isEqualTo(base);
        String previo = hecha.path("respaldoPrevioId").asText();
        assertThat(estadoRespaldo(e.id(), previo)).isEqualTo("COMPLETADO");

        String nueva = baseActual(e.id());
        assertThat(nueva).isNotEqualTo(base).startsWith(base + "_r");
        assertThat(existeBase(base)).as("la base anterior se conserva").isTrue();

        Respuesta productos = get_("/api/v1/productos", e.token());
        assertThat(productos.estado()).as(productos.cuerpo().toString()).isEqualTo(200);
        String lista = productos.cuerpo().toString();
        assertThat(lista).contains("Producto A1").contains("Producto A2").doesNotContain("BORRADO")
                .doesNotContain("NUEVO");
        assertThat(archivos.abrir(foto)).hasValueSatisfying(b -> assertThat(b).containsExactly(9, 8, 7));
        assertThat(filas(nueva, "SELECT last_value FROM kardex_id_seq").get(0).get("last_value")).isEqualTo(500L);
        assertThat(filas(nueva, "SELECT nextval('kardex_id_seq') AS n").get(0).get("n")).isEqualTo(501L);
        // Se puede seguir escribiendo en la base restaurada.
        crearProducto(e.token(), "DESPUES");

        String historial = get_("/api/v1/plataforma/empresas/" + e.id() + "/historial?tipo=RESTAURACION",
                tokenOperador()).cuerpo().toString();
        assertThat(historial).contains(respaldo).contains("Borrado accidental de productos");

        // Pasada la retención, el proceso nocturno elimina la base anterior.
        assertThat(restauraciones.limpiarAnteriores(OffsetDateTime.now().plusDays(2))).isZero();
        restauraciones.limpiarAnteriores(OffsetDateTime.now().plusDays(8));
        assertThat(existeBase(base)).isFalse();
        assertThat(restauracion(e.id(), r.texto("id")).path("anteriorEliminadaEn").asText()).isNotBlank();
    }

    @Test
    void devuelveLaMarcaQueHabiaEnElRespaldo() {
        EmpresaPrueba e = empresaConPlan("BASICO");
        cambiarNombreComercial(e.id(), "Nombre anterior");
        String logoAnterior = exigirLogo(subirLogo(e.id(), tokenOperador(), png(100, 100)));
        String respaldo = respaldar(e.id());
        cambiarNombreComercial(e.id(), "Nombre nuevo");
        assertThat(exigirLogo(subirLogo(e.id(), tokenOperador(), png(200, 100)))).isNotEqualTo(logoAnterior);

        String id = restaurar(e.id(), respaldo, e.ruc(), tokenOperador()).texto("id");
        // Con la restauración en curso no se acepta un logo nuevo ni se guarda su archivo.
        List<String> antes = archivos.listar(e.id());
        assertThat(subirLogo(e.id(), tokenOperador(), png(90, 90)).codigo()).isEqualTo("EMPRESA_EN_MANTENIMIENTO");
        assertThat(archivos.listar(e.id())).isEqualTo(antes);
        restauraciones.ejecutarPendientes();
        assertThat(restauracion(e.id(), id).path("estado").asText()).isEqualTo("COMPLETADA");

        Respuesta marca = get_("/api/v1/marca", e.token());
        assertThat(marca.texto("nombre")).isEqualTo("Nombre anterior");
        assertThat(marca.texto("logo")).isEqualTo(logoAnterior);
        assertThat(descargarLogo("/api/v1/marca/logo", e.token()).getContentAsByteArray()).isEqualTo(png(100, 100));
    }

    @Test
    void respaldoDeUnaVersionAnteriorQuedaEnLaVersionActual() {
        EmpresaPrueba e = nuevaEmpresa();
        String original = baseDe(e.id());
        String vieja = "emp_vieja_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        bd.crearSiNoExiste(vieja);
        try (HikariDataSource ds = fuentes.crearPool(vieja, 2, "prueba-vieja")) {
            Flyway.configure().dataSource(ds).locations(MigradorEmpresas.UBICACION).target("1.47").load().migrate();
        }
        sql(vieja, "INSERT INTO producto (id, codigo, nombre, unidad) VALUES ('" + UUID.randomUUID()
                + "', 'V-1', 'Producto de la versión anterior', 'UND')");
        sql(CONTROL, "UPDATE plataforma.empresa SET nombre_bd = '" + vieja + "' WHERE id = '" + e.id() + "'");
        String respaldo = respaldar(e.id());
        assertThat(get_("/api/v1/plataforma/empresas/" + e.id() + "/respaldos", tokenOperador()).cuerpo().get(0)
                .path("versionEsquema").asText()).isEqualTo("1.47");

        String id = restaurar(e.id(), respaldo, e.ruc(), tokenOperador()).texto("id");
        restauraciones.ejecutarPendientes();
        assertThat(restauracion(e.id(), id).path("estado").asText()).isEqualTo("COMPLETADA");
        String nueva = baseActual(e.id());
        assertThat(filas(nueva, "SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank DESC LIMIT 1")
                .get(0).get("version")).isEqualTo(pe.gestion.soporte.EsquemaAnterior.ULTIMA);
        // Las tablas de la 1.48 existen (con sus semillas) aunque el respaldo no las tenía.
        assertThat(filas(nueva, "SELECT count(*) AS n FROM canal_atencion").get(0).get("n")).isInstanceOf(Long.class);
        assertThat(filas(nueva, "SELECT nombre FROM producto").get(0).get("nombre"))
                .isEqualTo("Producto de la versión anterior");
        bd.eliminar(original);
    }

    @Test
    void respaldoAlteradoQuedaInvalidoYNoSeRestaura() throws Exception {
        EmpresaPrueba e = nuevaEmpresa();
        String base = baseDe(e.id());
        String respaldo = respaldar(e.id());
        String archivo = e.id() + "/" + respaldo + ".resp";
        byte[] contenido;
        try (InputStream in = almacen.leer(archivo)) {
            contenido = in.readAllBytes();
        }
        contenido[contenido.length / 2] ^= 1;
        try (AlmacenRespaldos.Escritura w = almacen.escribir(archivo)) {
            w.write(contenido);
        }

        String id = restaurar(e.id(), respaldo, e.ruc(), tokenOperador()).texto("id");
        restauraciones.ejecutarPendientes();
        JsonNode r = restauracion(e.id(), id);
        assertThat(r.path("estado").asText()).isEqualTo("FALLIDA");
        assertThat(r.path("respaldoPrevioId").isMissingNode() || r.path("respaldoPrevioId").isNull()).isTrue();
        assertThat(estadoRespaldo(e.id(), respaldo)).isEqualTo("INVALIDO");
        assertThat(baseActual(e.id())).isEqualTo(base);
        assertThat(get_("/api/v1/productos", e.token()).estado()).isEqualTo(200);

        Respuesta otraVez = restaurar(e.id(), respaldo, e.ruc(), tokenOperador());
        assertThat(otraVez.estado()).isEqualTo(409);
        assertThat(otraVez.codigo()).isEqualTo("RESPALDO_NO_RESTAURABLE");
    }

    @Test
    void conteoQueNoCoincideDejaLaEmpresaEnSuBaseOriginal() throws Exception {
        EmpresaPrueba e = nuevaEmpresa();
        String base = baseDe(e.id());
        crearProducto(e.token(), "C1");
        String respaldo = respaldar(e.id());
        reescribirConteo(e.id(), respaldo, "producto", 5);

        String id = restaurar(e.id(), respaldo, e.ruc(), tokenOperador()).texto("id");
        restauraciones.ejecutarPendientes();
        JsonNode r = restauracion(e.id(), id);
        assertThat(r.path("estado").asText()).isEqualTo("FALLIDA");
        assertThat(r.path("error").asText()).contains("producto");
        assertThat(baseActual(e.id())).isEqualTo(base);
        List<Map<String, Object>> nuevas = filas("postgres",
                "SELECT datname FROM pg_database WHERE datname LIKE '" + base + "\\_r%'");
        assertThat(nuevas).as("la base nueva se eliminó").isEmpty();
        assertThat(get_("/api/v1/productos", e.token()).cuerpo().toString()).contains("Producto C1");
        crearProducto(e.token(), "C2");
    }

    @Test
    void reinicioAMitadDejaLaRestauracionFallidaYLaEmpresaOperando() {
        EmpresaPrueba e = nuevaEmpresa();
        String respaldo = respaldar(e.id());
        String id = restaurar(e.id(), respaldo, e.ruc(), tokenOperador()).texto("id");
        assertThat(get_("/api/v1/productos", e.token()).estado()).isEqualTo(503);
        // En mantenimiento no se acepta otro respaldo: chocaría con el previo de la restauración.
        Respuesta manual = post_("/api/v1/plataforma/empresas/" + e.id() + "/respaldos", tokenOperador(),
                Map.of("motivo", "Otro"));
        assertThat(manual.estado()).isEqualTo(409);
        assertThat(manual.codigo()).isEqualTo("EMPRESA_EN_MANTENIMIENTO");

        restauraciones.reanudar();

        JsonNode r = restauracion(e.id(), id);
        assertThat(r.path("estado").asText()).isEqualTo("FALLIDA");
        assertThat(r.path("error").asText()).isEqualTo("Interrumpida por reinicio");
        assertThat(get_("/api/v1/productos", e.token()).estado()).isEqualTo(200);
    }

    @Test
    void caidaTrasCambiarLosArchivosDevuelveLosOriginales() {
        EmpresaPrueba e = nuevaEmpresa();
        String foto = archivos.guardar(e.id(), "productos", "jpg", new byte[] {7});
        String respaldo = respaldar(e.id());
        String id = restaurar(e.id(), respaldo, e.ruc(), tokenOperador()).texto("id");
        // Se simula una caída justo después de cambiar los archivos y antes de confirmar el cambio de base.
        String restaurado = e.id() + "/productos/" + UUID.randomUUID() + ".jpg";
        archivos.prepararArchivo(e.id(), "restaurando-" + id, restaurado,
                new java.io.ByteArrayInputStream(new byte[] {9}));
        archivos.activarPreparacion(e.id(), "restaurando-" + id, "anterior-" + id);
        assertThat(archivos.listar(e.id())).containsExactly(restaurado);

        restauraciones.reanudar();

        assertThat(archivos.listar(e.id())).containsExactly(foto);
        assertThat(restauracion(e.id(), id).path("estado").asText()).isEqualTo("FALLIDA");
        assertThat(get_("/api/v1/productos", e.token()).estado()).isEqualTo(200);
        archivos.eliminarTodo(e.id());
    }

    /** Reescribe el resumen del respaldo con otra cantidad de filas para una tabla y actualiza su huella. */
    private void reescribirConteo(UUID empresa, String respaldo, String tabla, long filas) throws Exception {
        String archivo = empresa + "/" + respaldo + ".resp";
        ByteArrayOutputStream zipNuevo = new ByteArrayOutputStream();
        try (InputStream in = CifradoFlujo.descifrar(almacen.leer(archivo), claves::porId);
             ZipInputStream zip = new ZipInputStream(in);
             ZipOutputStream salida = new ZipOutputStream(zipNuevo)) {
            ZipEntry entrada;
            while ((entrada = zip.getNextEntry()) != null) {
                byte[] datos = zip.readAllBytes();
                if (entrada.getName().equals("conteos.json")) {
                    ObjectNode conteos = (ObjectNode) mapper.readTree(datos);
                    ((ObjectNode) conteos.path("filas")).put(tabla, filas);
                    datos = mapper.writeValueAsBytes(conteos);
                }
                salida.putNextEntry(new ZipEntry(entrada.getName()));
                salida.write(datos);
                salida.closeEntry();
            }
        }
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        try (AlmacenRespaldos.Escritura w = almacen.escribir(archivo);
             OutputStream cifrado = CifradoFlujo.cifrar(new DigestOutputStream(w, sha), claves.actual().orElseThrow())) {
            cifrado.write(zipNuevo.toByteArray());
        }
        sql(CONTROL, "UPDATE plataforma.respaldo SET huella = '" + HexFormat.of().formatHex(sha.digest())
                + "' WHERE id = '" + respaldo + "'");
    }
}
