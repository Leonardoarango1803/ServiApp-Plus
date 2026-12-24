package pe.gestion.facturacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Cambio facturacion-electronica-sunat, tarea 8.3: registro de ventas del mes en CSV, con importes por afectación y
 * estado, notas de crédito en negativo con su referencia, sin comprobantes de prueba, con fórmulas neutralizadas y
 * limitado a las sedes del usuario.
 */
class RegistroVentasTest extends PruebaConsultaComprobantes {

    private static final String REGISTRO = COMPROBANTES + "/registro-ventas";
    private static final String ENCABEZADO = "fecha,tipo,serie,numero,tipo_doc_cliente,num_doc_cliente,cliente,"
            + "gravadas,exoneradas,inafectas,igv,total,estado,referencia";

    /** Deja el comprobante como emitido en esa fecha y, si {@code real}, fuera del modo de prueba. */
    private void fechar(JsonNode c, String fecha, boolean real) {
        sql(base(), "UPDATE comprobante SET fecha_emision = DATE '" + fecha + "', prueba = " + !real + " WHERE id = '"
                + c.path("id").asText() + "'");
    }

    private String estado(JsonNode c) {
        return (String) comprobante(c.path("id").asText()).get("estado");
    }

    private MockHttpServletResponse descargar(String url, String token) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.get(url).header("Authorization", "Bearer " + token)).andReturn()
                .getResponse();
    }

    /** Filas del CSV sin el BOM ni el salto final. */
    private static List<String> lineas(MockHttpServletResponse r) throws Exception {
        String texto = r.getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(texto).startsWith("\uFEFF");
        return new ArrayList<>(Arrays.asList(texto.substring(1).split("\r\n")));
    }

    @Test
    void registroDeMarzo() throws Exception {
        List<Map<String, Object>> gravado = List.of(lineaLibre("Servicio", 1, 118, "GRAVADO"));
        JsonNode b1 = emitirManual(principal, "BOLETA", null, clienteDoc("DNI", "40111222", "Ana Díaz"), gravado);
        JsonNode f1 = emitirManual(principal, "FACTURA", null, clienteDoc("RUC", RUC_CLIENTE, "Ferretería Sur SAC"),
                List.of(lineaLibre("Servicio", 1, 236, "GRAVADO"), lineaLibre("Libros", 1, 50, "EXONERADO"),
                        lineaLibre("Asesoría", 1, 30, "INAFECTO")));
        JsonNode b2 = emitirManual(principal, "BOLETA", null, clienteDoc("DNI", "45678901", "=1+1 Comercial"),
                List.of(lineaLibre("Libros", 1, 40, "EXONERADO")));
        JsonNode prueba = emitirManual(principal, "BOLETA", null, null, gravado);
        JsonNode anulada = emitirManual(principal, "BOLETA", null, null, List.of(lineaLibre("Arreglo", 1, 59,
                "GRAVADO")));
        JsonNode rechazada = emitirManual(principal, "FACTURA", null, clienteDoc("RUC", RUC_CLIENTE, "RECHAZAR SAC"),
                gravado);
        JsonNode abril = emitirManual(principal, "BOLETA", null, null, gravado);
        JsonNode febrero = emitirManual(principal, "BOLETA", null, null, gravado);
        String norte = sedeConSeries("NOR", "Norte", "0001", "B002", "F002");
        JsonNode delNorte = emitirManual(norte, "BOLETA", null, clienteDoc("DNI", "47000111", "Rosa Quispe"),
                List.of(lineaLibre("Servicio", 1, 23.60, "GRAVADO")));

        fechar(b1, "2027-03-05", true);
        fechar(delNorte, "2027-03-07", true);
        fechar(prueba, "2027-03-08", false);
        fechar(f1, "2027-03-10", true);
        fechar(b2, "2027-03-10", true);
        fechar(rechazada, "2027-03-12", true);
        fechar(anulada, "2027-03-15", true);
        sql(base(), "UPDATE comprobante SET estado = 'ANULADO' WHERE id = '" + anulada.path("id").asText() + "'");
        fechar(abril, "2027-04-01", true);
        fechar(febrero, "2027-02-28", true);
        String nota = insertarNota(f1.path("id").asText(), 1, java.time.LocalDate.parse("2027-03-20"), "100.00",
                "18.00", false);
        // Una nota de prueba del mismo mes tampoco entra.
        insertarNota(f1.path("id").asText(), 2, java.time.LocalDate.parse("2027-03-21"), "10.00", "1.80", true);
        assertThat(estado(f1)).isEqualTo("ACEPTADO");
        assertThat(estado(rechazada)).isEqualTo("RECHAZADO");

        // El contador descarga el registro de ventas de 2027-03.
        MockHttpServletResponse r = descargar(REGISTRO + "?periodo=2027-03", e.token());
        assertThat(r.getStatus()).isEqualTo(200);
        assertThat(r.getContentType()).startsWith("text/csv");
        assertThat(r.getHeader(HttpHeaders.CONTENT_DISPOSITION)).startsWith("attachment")
                .contains("registro-ventas-" + e.ruc() + "-2027-03.csv");
        List<String> filas = lineas(r);
        String b1n = b1.path("numero").asText();
        String f1n = f1.path("numero").asText();
        assertThat(filas).containsExactly(ENCABEZADO,
                "2027-03-05,03,B001," + b1n + ",1,40111222,Ana Díaz,100.00,0.00,0.00,18.00,118.00," + estado(b1) + ",",
                "2027-03-07,03,B002,1,1,47000111,Rosa Quispe,20.00,0.00,0.00,3.60,23.60," + estado(delNorte) + ",",
                "2027-03-10,01,F001," + f1n + ",6," + RUC_CLIENTE + ",Ferretería Sur SAC,200.00,50.00,30.00,36.00,"
                        + "316.00,ACEPTADO,",
                // Fórmula neutralizada.
                "2027-03-10,03,B001," + b2.path("numero").asText() + ",1,45678901,'=1+1 Comercial,0.00,40.00,0.00,"
                        + "0.00,40.00," + estado(b2) + ",",
                // Rechazada y dada de baja: con su estado, sin importes.
                "2027-03-12,01,F001," + rechazada.path("numero").asText() + ",6," + RUC_CLIENTE + ",RECHAZAR SAC,"
                        + "0.00,0.00,0.00,0.00,0.00,RECHAZADO,",
                "2027-03-15,03,B001," + anulada.path("numero").asText() + ",0,,Clientes varios,0.00,0.00,0.00,0.00,"
                        + "0.00,ANULADO,",
                // Nota de crédito en negativo, con su factura.
                "2027-03-20,07,FC01,1,6," + RUC_CLIENTE + ",Ferretería Sur SAC,-100.00,0.00,0.00,-18.00,-118.00,"
                        + "ACEPTADO,F001-" + f1n);
        assertThat(nota).isNotBlank();

        // Otro mes no trae los de marzo.
        List<String> abrilCsv = lineas(descargar(REGISTRO + "?periodo=2027-04", e.token()));
        assertThat(abrilCsv).hasSize(2);
        assertThat(abrilCsv.get(1)).startsWith("2027-04-01,03,B001," + abril.path("numero").asText() + ",");

        // Un usuario de la sede Norte solo ve los de su sede; pedir otra sede: 403.
        String lucia = usuarioDeSede("Lucia", Set.of("FACTURACION:CONSULTAR"), norte);
        List<String> suyas = lineas(descargar(REGISTRO + "?periodo=2027-03", lucia));
        assertThat(suyas).hasSize(2);
        assertThat(suyas.get(1)).startsWith("2027-03-07,03,B002,1,");
        assertThat(descargar(REGISTRO + "?periodo=2027-03&sedeId=" + principal, lucia).getStatus()).isEqualTo(403);
        // Con sedeId, solo esa sede.
        assertThat(lineas(descargar(REGISTRO + "?periodo=2027-03&sedeId=" + norte, e.token()))).hasSize(2);

        // Periodo no válido: 400 en periodo.
        for (String periodo : List.of("", "?periodo=2027-3", "?periodo=2027-13", "?periodo=marzo")) {
            Respuesta mal = get_(REGISTRO + periodo, e.token());
            assertThat(mal.estado()).as(periodo).isEqualTo(400);
            assertThat(mal.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("periodo");
        }
        // Sin FACTURACION:CONSULTAR: 403.
        String emisor = usuarioDeSede("Mario", Set.of("FACTURACION:EMITIR"), principal);
        assertThat(descargar(REGISTRO + "?periodo=2027-03", emisor).getStatus()).isEqualTo(403);
    }

    @Test
    void mesSinComprobantes() throws Exception {
        List<String> filas = lineas(descargar(REGISTRO + "?periodo=2027-03", e.token()));
        assertThat(filas).containsExactly(ENCABEZADO);
    }
}
