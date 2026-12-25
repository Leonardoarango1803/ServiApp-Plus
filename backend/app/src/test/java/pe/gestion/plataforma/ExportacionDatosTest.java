package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

import pe.gestion.compartido.archivos.AlmacenArchivos;
import pe.gestion.plataforma.respaldos.ExportacionesServicio;

/** Exportación de los datos de la empresa: pedido, contenido, secretos fuera, descarga, vencimiento y fallos. */
class ExportacionDatosTest extends PruebaBackoffice {

    private static final String URL = "/api/v1/exportaciones-datos";

    @Autowired ExportacionesServicio exportaciones;
    @Autowired AlmacenArchivos archivos;

    private MockHttpServletResponse descargar(String id, String token) throws Exception {
        return mvc.perform(get(URL + "/" + id + "/archivo").header("Authorization", "Bearer " + token))
                .andReturn().getResponse();
    }

    /** Las entradas del ZIP: nombre → contenido. */
    private static Map<String, byte[]> entradas(byte[] zip) throws Exception {
        Map<String, byte[]> m = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) m.put(e.getName(), in.readAllBytes());
        }
        return m;
    }

    private static List<String> lineas(byte[] csv) {
        assertThat(csv).startsWith((byte) 0xEF, (byte) 0xBB, (byte) 0xBF);
        String texto = new String(csv, 3, csv.length - 3, StandardCharsets.UTF_8);
        return texto.isEmpty() ? List.of() : List.of(texto.split("\r?\n"));
    }

    @Test
    void exportacionCompletaSinSecretos() throws Exception {
        EmpresaPrueba e = nuevaEmpresa();
        String base = baseDe(e.id());
        crearProducto(e.token(), "E1");
        crearProducto(e.token(), "E2");
        sql(base, "UPDATE producto SET nombre = 'Azúcar rubia, 1 kg \"extra\"' WHERE codigo = 'E1'");
        // Textos que una hoja de cálculo tomaría por fórmula; el costo negativo es un número y no cambia.
        sql(base, "UPDATE producto SET nombre = '=HIPERVINCULO(\"x\")', descripcion = '@SUMA(A1)', "
                + "costo = -5 WHERE codigo = 'E2'");
        sql(base, "INSERT INTO canal_atencion (id, tipo, nombre, credenciales, token, token_verificacion) VALUES ('"
                + UUID.randomUUID() + "', 'WHATSAPP', 'WhatsApp', 'SECRETO-CIFRADO', 'TOKEN-PUBLICO', 'VERIFICA-123')");
        archivos.guardar(e.id(), "productos", "png", new byte[] {1, 2, 3});
        archivos.guardar(e.id(), "logos", "png", new byte[] {4});
        assertThat(invitarYAceptar(e.token(), Map.of("correo", "cajero" + e.ruc() + "@empresa.test",
                "nombre", "Cajero", "claveTemporal", CLAVE, "roles", rolMinimo(e.token()))).estado()).isEqualTo(201);
        sql(CONTROL, "UPDATE auth.usuario SET nombre = '+Cajero' WHERE correo = 'cajero" + e.ruc() + "@empresa.test'");

        Respuesta pedido = post_(URL, e.token(), null);
        assertThat(pedido.estado()).as(pedido.cuerpo().toString()).isEqualTo(202);
        assertThat(pedido.texto("estado")).isEqualTo("PENDIENTE");
        Respuesta otro = post_(URL, e.token(), null);
        assertThat(otro.estado()).isEqualTo(409);
        assertThat(otro.codigo()).isEqualTo("EXPORTACION_EN_CURSO");

        exportaciones.ejecutarPendientes();
        Respuesta lista = get_(URL, e.token());
        assertThat(lista.cuerpo().get(0).path("estado").asText()).isEqualTo("LISTA");
        assertThat(lista.cuerpo().get(0).path("venceEn").asText()).isNotBlank();

        MockHttpServletResponse r = descargar(pedido.texto("id"), e.token());
        assertThat(r.getStatus()).isEqualTo(200);
        assertThat(r.getHeader("Content-Disposition")).contains("exportacion-" + e.ruc() + "-");
        Map<String, byte[]> zip = entradas(r.getContentAsByteArray());

        List<String> productos = lineas(zip.get("producto.csv"));
        assertThat(productos).hasSize(3);
        assertThat(productos.get(0)).startsWith("id,").contains("nombre");
        assertThat(String.join("\n", productos)).contains("\"Azúcar rubia, 1 kg \"\"extra\"\"\"")
                .contains("\"'=HIPERVINCULO(\"\"x\"\")\"").contains(",'@SUMA(A1),").contains(",-5.0000,")
                .doesNotContain("'-5");

        List<String> canales = lineas(zip.get("canal_atencion.csv"));
        assertThat(canales.get(0)).doesNotContain("credenciales").doesNotContain("token");
        String todo = new String(r.getContentAsByteArray(), StandardCharsets.ISO_8859_1);
        assertThat(String.join("\n", canales)).doesNotContain("SECRETO-CIFRADO").doesNotContain("TOKEN-PUBLICO")
                .doesNotContain("VERIFICA-123");
        String diccionario = String.join("\n", lineas(zip.get("diccionario.csv")));
        assertThat(diccionario).contains("canal_atencion.csv,canal_atencion,2,credenciales token token_verificacion")
                .contains("producto.csv,producto,2,");

        List<String> usuarios = lineas(zip.get("usuarios.csv"));
        assertThat(usuarios).hasSize(3);
        assertThat(usuarios.get(0)).isEqualTo("id,nombre,correo,activo,roles");
        assertThat(String.join("\n", usuarios)).contains(e.adminCorreo()).contains("Administrador")
                .contains("cajero" + e.ruc()).contains(",'+Cajero,").doesNotContain("$2");

        // Una tabla vacía lleva solo el encabezado.
        assertThat(lineas(zip.get("prestamo.csv"))).hasSize(1);
        assertThat(zip.keySet().stream().filter(n -> n.startsWith("archivos/"))).hasSize(2);
        assertThat(new String(zip.get("LEEME.txt"), StandardCharsets.UTF_8)).contains(e.ruc()).contains(pe.gestion.soporte.EsquemaAnterior.ULTIMA)
                .contains("apóstrofo");
        assertThat(zip).doesNotContainKey("flyway_schema_history.csv");
        assertThat(todo).doesNotContain("SECRETO-CIFRADO");

        assertThat(filas(CONTROL, "SELECT count(*) AS n FROM plataforma.exportacion_descarga WHERE exportacion_id = '"
                + pedido.texto("id") + "'").get(0).get("n")).isEqualTo(1L);

        // Otra empresa no la ve.
        EmpresaPrueba otra = nuevaEmpresa();
        assertThat(descargar(pedido.texto("id"), otra.token()).getStatus()).isEqualTo(404);
    }

    @Test
    void laMarcaVaEnLaExportacion() throws Exception {
        EmpresaPrueba e = empresaConPlan("BASICO");
        cambiarNombreComercial(e.id(), "Bodega Exportada");
        exigirLogo(subirLogo(e.id(), tokenOperador(), png(100, 100)));
        String id = post_(URL, e.token(), null).texto("id");
        exportaciones.ejecutarPendientes();

        Map<String, byte[]> zip = entradas(descargar(id, e.token()).getContentAsByteArray());
        assertThat(String.join("\n", lineas(zip.get("marca_empresa.csv")))).contains("Bodega Exportada");
        assertThat(zip.keySet().stream().filter(n -> n.startsWith("archivos/marca/"))).singleElement()
                .satisfies(n -> assertThat(zip.get(n)).isEqualTo(png(100, 100)));
    }

    @Test
    void sinPermisoYEmpresaVencida() {
        EmpresaPrueba e = nuevaEmpresa();
        String correo = "sinpermiso" + e.ruc() + "@empresa.test";
        assertThat(invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", "Sin permiso",
                "claveTemporal", CLAVE, "roles", rolMinimo(e.token()))).estado()).isEqualTo(201);
        String token = tokenEmpresa(correo, CLAVE, e.id());
        assertThat(post_(URL, token, null).estado()).isEqualTo(403);

        terminarSuscripcion(e.id(), 30);
        vencimientos();
        assertThat(estado(e.id())).isEqualTo("VENCIDA");
        String admin = tokenEmpresa(e.adminCorreo(), CLAVE, e.id());
        assertThat(post_("/api/v1/productos", admin, Map.of("codigo", "X", "nombre", "X", "unidad", "UND"))
                .estado()).isEqualTo(403);
        Respuesta r = post_(URL, admin, null);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(202);
        exportaciones.ejecutarPendientes();
        assertThat(get_(URL, admin).cuerpo().get(0).path("estado").asText()).isEqualTo("LISTA");
    }

    @Test
    void vencidaFallidaYReinicio() throws Exception {
        EmpresaPrueba e = nuevaEmpresa();
        String id = post_(URL, e.token(), null).texto("id");
        exportaciones.ejecutarPendientes();

        // A los 8 días ya no se descarga.
        sql(CONTROL, "UPDATE plataforma.exportacion_datos SET vence_en = now() - interval '1 day' WHERE id = '" + id + "'");
        MockHttpServletResponse vencida = descargar(id, e.token());
        assertThat(vencida.getStatus()).isEqualTo(410);
        assertThat(vencida.getContentAsString()).contains("EXPORTACION_VENCIDA");
        exportaciones.limpiar(java.time.OffsetDateTime.now());
        assertThat(get_(URL, e.token()).cuerpo().get(0).path("estado").asText()).isEqualTo("VENCIDA");

        // Falla: la base de la empresa no responde; queda FALLIDA con un mensaje entendible y se puede pedir otra.
        String base = baseDe(e.id());
        String fallida = post_(URL, e.token(), null).texto("id");
        sql(CONTROL, "UPDATE plataforma.empresa SET nombre_bd = 'emp_no_existe_exp' WHERE id = '" + e.id() + "'");
        try {
            exportaciones.ejecutarPendientes();
        } finally {
            sql(CONTROL, "UPDATE plataforma.empresa SET nombre_bd = '" + base + "' WHERE id = '" + e.id() + "'");
        }
        var fila = get_(URL, e.token()).cuerpo().get(0);
        assertThat(fila.path("id").asText()).isEqualTo(fallida);
        assertThat(fila.path("estado").asText()).isEqualTo("FALLIDA");
        assertThat(fila.path("error").asText()).contains("pida una nueva");

        // Reinicio con una exportación EN_CURSO: vuelve a la cola y termina LISTA.
        String interrumpida = post_(URL, e.token(), null).texto("id");
        assertThat(interrumpida).isNotEqualTo(fallida);
        sql(CONTROL, "UPDATE plataforma.exportacion_datos SET estado = 'EN_CURSO', intentos = 1 WHERE id = '"
                + interrumpida + "'");
        exportaciones.reanudar();
        exportaciones.ejecutarPendientes();
        assertThat(get_(URL, e.token()).cuerpo().get(0).path("estado").asText()).isEqualTo("LISTA");
    }
}
