package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.archivos.AlmacenArchivos;
import pe.gestion.plataforma.respaldos.BajasServicio;
import pe.gestion.plataforma.respaldos.ExportacionesServicio;
import pe.gestion.plataforma.respaldos.RespaldosServicio;
import pe.gestion.plataforma.respaldos.RestauracionesServicio;

/**
 * La bodega que borra sus productos por error y la plataforma la restaura con el respaldo de la noche; meses después
 * deja de pagar, exporta sus datos, se da de baja, descarga su exportación en el plazo y se elimina. Su RUC vuelve.
 */
class RespaldosExtremoAExtremoTest extends PruebaBackoffice {

    @Autowired RespaldosServicio respaldos;
    @Autowired RestauracionesServicio restauraciones;
    @Autowired ExportacionesServicio exportaciones;
    @Autowired BajasServicio bajas;
    @Autowired AlmacenArchivos archivos;

    @Test
    void deLaRestauracionALaEliminacion() throws Exception {
        LocalDate hoy = LocalDate.now(ZoneId.of("America/Lima"));
        EmpresaPrueba bodega = nuevaEmpresa();
        String base = baseDe(bodega.id());
        for (int i = 1; i <= 5; i++) crearProducto(bodega.token(), "ROSA-" + i);
        // Un nombre que parece fórmula: el respaldo lo guarda exacto; solo la exportación lo neutraliza.
        sql(base, "UPDATE producto SET nombre = '=Producto ROSA-1' WHERE codigo = 'ROSA-1'");
        String foto = archivos.guardar(bodega.id(), "productos", "jpg", "foto".getBytes(StandardCharsets.UTF_8));
        // WhatsApp conectado: sus credenciales cifradas no deben salir en la exportación.
        sql(base, "INSERT INTO canal_atencion (id, tipo, nombre, credenciales, token, activo) VALUES ('"
                + java.util.UUID.randomUUID() + "', 'WHATSAPP', 'WhatsApp', 'CREDENCIAL-SECRETA', 'TOKEN-CANAL', true)");

        // 02:00: el respaldo nocturno de la bodega.
        respaldos.encolarNocturno(hoy, Set.of(bodega.id()));
        respaldos.ejecutarPendientes();
        JsonNode nocturno = get_("/api/v1/plataforma/empresas/" + bodega.id() + "/respaldos", tokenOperador())
                .cuerpo().get(0);
        assertThat(nocturno.path("estado").asText()).isEqualTo("COMPLETADO");
        assertThat(nocturno.path("filas").path("producto").asLong()).isEqualTo(5);

        // Por la mañana borra sus productos y su foto por error.
        sql(base, "UPDATE producto SET activo = false, nombre = 'borrado'");
        archivos.eliminar(foto);

        // Soporte toma un respaldo antes de tocar nada; el ADMIN restaura el de la noche.
        OperadorPrueba soporte = operador("SOPORTE");
        assertThat(post_("/api/v1/plataforma/empresas/" + bodega.id() + "/respaldos", soporte.token(),
                Map.of("motivo", "Antes de revisar el borrado")).estado()).isEqualTo(202);
        respaldos.ejecutarPendientes();
        Respuesta restauracion = post_("/api/v1/plataforma/empresas/" + bodega.id() + "/respaldos/"
                + nocturno.path("id").asText() + "/restauracion", tokenOperador(),
                Map.of("motivo", "Borrado accidental de productos", "ruc", bodega.ruc()));
        assertThat(restauracion.estado()).isEqualTo(202);
        assertThat(get_("/api/v1/productos", bodega.token()).estado()).isEqualTo(503);
        restauraciones.ejecutarPendientes();

        String productos = get_("/api/v1/productos", bodega.token()).cuerpo().toString();
        for (int i = 1; i <= 5; i++) assertThat(productos).contains("Producto ROSA-" + i);
        assertThat(productos).doesNotContain("borrado").contains("\"=Producto ROSA-1\"")
                .doesNotContain("'=Producto ROSA-1");
        assertThat(archivos.abrir(foto)).isPresent();
        assertThat(get_("/api/v1/plataforma/empresas/" + bodega.id() + "/respaldos", tokenOperador()).cuerpo()
                .findValuesAsText("tipo")).contains("AUTOMATICO", "MANUAL", "PREVIO_RESTAURACION");
        crearProducto(bodega.token(), "ROSA-6");

        // Meses después deja de pagar y queda vencida; exporta sus datos igual.
        terminarSuscripcion(bodega.id(), 181);
        vencimientos();
        assertThat(estado(bodega.id())).isEqualTo("VENCIDA");
        String token = tokenEmpresa(bodega.adminCorreo(), CLAVE, bodega.id());
        Respuesta exportacion = post_("/api/v1/exportaciones-datos", token, null);
        assertThat(exportacion.estado()).isEqualTo(202);
        exportaciones.ejecutarPendientes();

        // A los 181 días vencida, el proceso nocturno la da de baja; dentro del plazo descarga su exportación.
        bajas.bajasAutomaticas(LocalDate.now());
        assertThat(estado(bodega.id())).isEqualTo("DADA_DE_BAJA");
        assertThat(ficha(bodega.id()).cuerpo().path("baja").path("origen").asText()).isEqualTo("AUTOMATICA");
        MockHttpServletResponse zip = mvc.perform(get("/api/v1/exportaciones-datos/" + exportacion.texto("id")
                + "/archivo").header("Authorization", "Bearer " + token)).andReturn().getResponse();
        assertThat(zip.getStatus()).isEqualTo(200);
        List<String> nombres = new ArrayList<>();
        String csvProductos = null;
        StringBuilder todo = new StringBuilder();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip.getContentAsByteArray()))) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                nombres.add(e.getName());
                String texto = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                todo.append(texto);
                if (e.getName().equals("producto.csv")) csvProductos = texto;
            }
        }
        assertThat(nombres).contains("usuarios.csv", "diccionario.csv", "LEEME.txt", "venta.csv", "canal_atencion.csv");
        assertThat(todo.toString()).doesNotContain("CREDENCIAL-SECRETA").doesNotContain("TOKEN-CANAL");
        assertThat(nombres.stream().filter(n -> n.startsWith("archivos/"))).hasSize(1);
        assertThat(csvProductos).contains(",'=Producto ROSA-1,").contains("Producto ROSA-6").doesNotContain("borrado");

        // Fin del plazo: la eliminación definitiva deja solo el registro mínimo.
        sql(CONTROL, "UPDATE plataforma.baja_empresa SET eliminar_desde = current_date WHERE empresa_id = '"
                + bodega.id() + "'");
        bajas.eliminarVencidas(LocalDate.now());
        assertThat(estado(bodega.id())).isEqualTo("ELIMINADA");
        assertThat(filas("postgres", "SELECT 1 FROM pg_database WHERE datname LIKE '" + base + "%'")).isEmpty();
        assertThat(archivos.listar(bodega.id())).isEmpty();
        JsonNode ficha = ficha(bodega.id()).cuerpo();
        assertThat(ficha.path("razonSocial").asText()).isNotBlank();
        assertThat(ficha.path("pagos").isArray()).isTrue();
        assertThat(get_("/api/v1/plataforma/empresas/" + bodega.id() + "/historial?tipo=BAJA", tokenOperador())
                .cuerpo().toString()).contains("ELIMINADA");

        // El dueño vuelve con el mismo RUC: empresa nueva y vacía.
        Respuesta vuelve = post_("/api/v1/registro", null, solicitudRegistro(bodega.ruc(), "GENERAL",
                "vuelve" + bodega.ruc() + "@empresa.test"));
        assertThat(vuelve.estado()).isEqualTo(202);
        aprovisionador.procesarPendientes();
        String nueva = tokenEmpresa("vuelve" + bodega.ruc() + "@empresa.test", CLAVE,
                java.util.UUID.fromString(vuelve.texto("empresaId")));
        assertThat(get_("/api/v1/productos", nueva).cuerpo().toString()).doesNotContain("ROSA");
    }
}
