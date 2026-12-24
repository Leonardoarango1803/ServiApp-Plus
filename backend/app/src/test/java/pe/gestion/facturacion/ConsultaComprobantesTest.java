package pe.gestion.facturacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.archivos.AlmacenArchivos;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.plataforma.facturacion.CatalogoProveedoresFacturacionServicio;
import pe.gestion.plataforma.respaldos.PaqueteRespaldo;

/**
 * Cambio facturacion-electronica-sunat, tareas 8.1 y 8.2: lista paginada con filtros, ventas por emitir, detalle con
 * los datos para imprimir (hash y QR), sedes del usuario y descarga del XML, la constancia y el PDF.
 */
class ConsultaComprobantesTest extends PruebaConsultaComprobantes {

    @Autowired AlmacenArchivos almacen;
    @Autowired CatalogoProveedoresFacturacionServicio catalogo;
    @Autowired PaqueteRespaldo paquete;

    @AfterEach
    void restaurarCatalogo() {
        sql(CONTROL, "UPDATE plataforma.proveedor_facturacion SET resumen_por_plataforma = TRUE "
                + "WHERE codigo = 'SIMULADO'");
        catalogo.invalidar();
    }

    /** El simulado deja de esperar el resumen diario: las boletas se envían solas y quedan aceptadas. */
    private void boletasSinResumen() {
        sql(CONTROL, "UPDATE plataforma.proveedor_facturacion SET resumen_por_plataforma = FALSE "
                + "WHERE codigo = 'SIMULADO'");
        catalogo.invalidar();
    }

    private MockHttpServletResponse descargar(String url, String token) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.get(url).header("Authorization", "Bearer " + token)).andReturn()
                .getResponse();
    }

    private List<String> numeros(JsonNode pagina) {
        List<String> r = new ArrayList<>();
        pagina.path("contenido").forEach(n -> r.add(n.path("numeroCompleto").asText()));
        return r;
    }

    private JsonNode lista(String consulta) {
        return exigir(get_(COMPROBANTES + consulta, e.token()), 200);
    }

    // ---------- Sedes ----------

    @Test
    void comprobanteDeOtraSede() throws Exception {
        String norte = sedeConSeries("NOR", "Norte", "0001", "B002", "F002");
        JsonNode boletaCentro = emitirManual(principal, "BOLETA", null, null,
                List.of(lineaLibre("Servicio de costura", 1, 20, "GRAVADO")));
        JsonNode facturaCentro = emitirManual(principal, "FACTURA", null,
                clienteDoc("RUC", RUC_CLIENTE, "Ferretería Sur SAC"),
                List.of(lineaLibre("Servicio de costura", 1, 50, "GRAVADO")));
        assertThat(comprobante(facturaCentro.path("id").asText()).get("cdr_ruta")).isNotNull();
        JsonNode boletaNorte = emitirManual(norte, "BOLETA", null, null,
                List.of(lineaLibre("Servicio de planchado", 1, 15, "GRAVADO")));
        String lucia = usuarioDeSede("Lucia", Set.of("FACTURACION:CONSULTAR"), norte);

        // Un usuario con acceso solo a la sede Norte abre una boleta de la sede Centro: 404.
        Respuesta r = get_(COMPROBANTES + "/" + boletaCentro.path("id").asText(), lucia);
        assertThat(r.estado()).isEqualTo(404);
        // Tampoco descarga los archivos de una factura de Centro, aunque existan.
        for (String archivo : List.of("xml", "cdr", "pdf")) {
            assertThat(descargar(COMPROBANTES + "/" + facturaCentro.path("id").asText() + "/" + archivo, lucia)
                    .getStatus()).as(archivo).isEqualTo(404);
        }
        // Un comprobante inexistente responde igual.
        assertThat(get_(COMPROBANTES + "/" + java.util.UUID.randomUUID(), lucia).estado()).isEqualTo(404);

        // El de su sede sí lo ve, y la lista solo trae los de su sede.
        JsonNode propio = exigir(get_(COMPROBANTES + "/" + boletaNorte.path("id").asText(), lucia), 200);
        assertThat(propio.path("numeroCompleto").asText()).isEqualTo("B002-1");
        assertThat(propio.path("emisor").path("codigoEstablecimiento").asText()).isEqualTo("0001");
        assertThat(propio.path("emisor").path("sedeNombre").asText()).isEqualTo("Norte");
        JsonNode suya = exigir(get_(COMPROBANTES, lucia), 200);
        assertThat(numeros(suya)).containsExactly("B002-1");
        assertThat(suya.path("total").asLong()).isEqualTo(1);
        // Pedir la sede Centro: 403.
        assertThat(get_(COMPROBANTES + "?sedeId=" + principal, lucia).estado()).isEqualTo(403);

        // Quien tiene todas las sedes ve los tres.
        assertThat(lista("").path("total").asLong()).isEqualTo(3);
        assertThat(numeros(lista("?sedeId=" + norte))).containsExactly("B002-1");
    }

    // ---------- Detalle ----------

    @Test
    void datosParaImprimir() {
        boletasSinResumen();
        sql(base(), "UPDATE sede SET direccion = 'Av. Los Olivos 123, Lima' WHERE id = '" + principal + "'");
        siguiente("B001", 42);
        String polo = producto("POLO", 10, 118, null, 10);
        String ana = cliente("DNI", "40111222", "Ana Díaz");
        String venta = venderOk(ana, "BOLETA", polo, 1, 118);
        Map<String, Object> c = comprobanteDeVenta(venta);
        assertThat(c.get("serie") + "-" + c.get("numero")).isEqualTo("B001-42");
        assertThat(c.get("estado")).isEqualTo("ACEPTADO");
        String hash = (String) c.get("hash");
        assertThat(hash).isNotBlank();

        JsonNode d = exigir(get_(COMPROBANTES + "/" + c.get("id"), e.token()), 200);
        // El hash y el texto del QR: RUC, tipo, serie, número, IGV, total, fecha, documento del cliente y hash.
        assertThat(d.path("hash").asText()).isEqualTo(hash);
        String hoy = Fechas.hoy().toString();
        assertThat(d.path("qr").asText()).isEqualTo(e.ruc() + "|03|B001|42|18.00|118.00|" + hoy + "|1|40111222|"
                + hash);

        // Emisor, cliente, líneas, importes, forma de pago, historial, respuesta y archivos.
        assertThat(d.path("tipo").asText()).isEqualTo("BOLETA");
        assertThat(d.path("tipoSunat").asText()).isEqualTo("03");
        assertThat(d.path("ventaId").asText()).isEqualTo(venta);
        assertThat(d.path("prueba").asBoolean()).isTrue();
        assertThat(d.path("fueraDePlazo").asBoolean()).isFalse();
        assertThat(d.path("emisor").path("ruc").asText()).isEqualTo(e.ruc());
        assertThat(d.path("emisor").path("razonSocial").asText()).isNotBlank();
        assertThat(d.path("emisor").path("sedeId").asText()).isEqualTo(principal);
        assertThat(d.path("emisor").path("codigoEstablecimiento").asText()).isEqualTo("0000");
        assertThat(d.path("emisor").path("direccion").asText()).isEqualTo("Av. Los Olivos 123, Lima");
        assertThat(d.path("cliente").path("tipoDocumento").asText()).isEqualTo("1");
        assertThat(d.path("cliente").path("numeroDocumento").asText()).isEqualTo("40111222");
        assertThat(d.path("cliente").path("nombre").asText()).isEqualTo("Ana Díaz");
        assertThat(d.path("lineas")).hasSize(1);
        JsonNode l = d.path("lineas").get(0);
        assertThat(l.path("codigo").asText()).isEqualTo("POLO");
        assertThat(l.path("unidad").asText()).isEqualTo("NIU");
        assertThat(l.path("codigoAfectacion").asText()).isEqualTo("10");
        assertThat(l.path("valorVenta").decimalValue()).isEqualByComparingTo("100.00");
        assertThat(l.path("igv").decimalValue()).isEqualByComparingTo("18.00");
        assertThat(l.path("importe").decimalValue()).isEqualByComparingTo("118.00");
        JsonNode imp = d.path("importes");
        assertThat(imp.path("gravadas").decimalValue()).isEqualByComparingTo("100.00");
        assertThat(imp.path("exoneradas").decimalValue()).isEqualByComparingTo("0");
        assertThat(imp.path("inafectas").decimalValue()).isEqualByComparingTo("0");
        assertThat(imp.path("igv").decimalValue()).isEqualByComparingTo("18.00");
        assertThat(imp.path("total").decimalValue()).isEqualByComparingTo("118.00");
        assertThat(imp.path("tasaIgv").decimalValue()).isEqualByComparingTo("0.18");
        assertThat(imp.path("moneda").asText()).isEqualTo("PEN");
        assertThat(d.path("pago").path("forma").asText()).isEqualTo("CONTADO");
        assertThat(d.path("pago").path("cuotas")).isEmpty();
        assertThat(d.path("referencia").isNull() || d.path("referencia").isMissingNode()).isTrue();
        JsonNode historial = d.path("historial");
        assertThat(historial.size()).isGreaterThanOrEqualTo(2);
        assertThat(historial.get(0).path("origen").asText()).isEqualTo("EMISION");
        assertThat(historial.get(historial.size() - 1).path("estado").asText()).isEqualTo("ACEPTADO");
        for (int i = 1; i < historial.size(); i++) {
            assertThat(historial.get(i).path("registradoEn").asText())
                    .isGreaterThanOrEqualTo(historial.get(i - 1).path("registradoEn").asText());
        }
        assertThat(d.path("respuesta").path("codigo").asText()).isEqualTo("0");
        assertThat(d.path("respuesta").path("proveedor").asText()).isEqualTo("SIMULADO");
        assertThat(d.path("archivos").path("xml").asBoolean()).isTrue();
        assertThat(d.path("archivos").path("cdr").asBoolean()).isTrue();
        assertThat(d.path("archivos").path("pdf").asBoolean()).isTrue();

        // Sin hash (el proveedor no respondió) no hay QR ni archivos.
        JsonNode pendiente = emitirManual(principal, "BOLETA", null,
                clienteDoc("DNI", "45678901", "SIN RESPUESTA Juan"), List.of(lineaLibre("Arreglo", 1, 10, "GRAVADO")));
        JsonNode dp = exigir(get_(COMPROBANTES + "/" + pendiente.path("id").asText(), e.token()), 200);
        assertThat(dp.path("estado").asText()).isEqualTo("PENDIENTE");
        assertThat(dp.path("qr").isNull() || dp.path("qr").isMissingNode()).isTrue();
        assertThat(dp.path("archivos").path("xml").asBoolean()).isFalse();
    }

    @Test
    void facturaAlCreditoYNotaDeCreditoConSuReferencia() {
        JsonNode f = emitirManual(principal, "FACTURA", null, clienteDoc("RUC", RUC_CLIENTE, "Ferretería Sur SAC"),
                List.of(lineaLibre("Servicio", 1, 236, "GRAVADO"), lineaLibre("Libros", 1, 50, "EXONERADO"),
                        lineaLibre("Asesoría", 1, 30, "INAFECTO")));
        String fid = f.path("id").asText();
        String nota = insertarNota(fid, 1, Fechas.hoy(), "100.00", "18.00", true);

        JsonNode dn = exigir(get_(COMPROBANTES + "/" + nota, e.token()), 200);
        assertThat(dn.path("tipo").asText()).isEqualTo("NOTA_CREDITO");
        assertThat(dn.path("referencia").path("id").asText()).isEqualTo(fid);
        assertThat(dn.path("referencia").path("tipoSunat").asText()).isEqualTo("01");
        assertThat(dn.path("referencia").path("numeroCompleto").asText()).isEqualTo("F001-1");
        assertThat(dn.path("referencia").path("motivoCodigo").asText()).isEqualTo("01");
        assertThat(dn.path("referencia").path("motivo").asText()).isEqualTo("Anulación de la operación");

        JsonNode df = exigir(get_(COMPROBANTES + "/" + fid, e.token()), 200);
        assertThat(df.path("importes").path("gravadas").decimalValue()).isEqualByComparingTo("200.00");
        assertThat(df.path("importes").path("exoneradas").decimalValue()).isEqualByComparingTo("50.00");
        assertThat(df.path("importes").path("inafectas").decimalValue()).isEqualByComparingTo("30.00");
        assertThat(df.path("importes").path("igv").decimalValue()).isEqualByComparingTo("36.00");
        assertThat(df.path("importes").path("total").decimalValue()).isEqualByComparingTo("316.00");
        assertThat(df.path("notas")).hasSize(1);
        assertThat(df.path("notas").get(0).path("numeroCompleto").asText()).isEqualTo("FC01-1");

        // Forma de pago al crédito con sus cuotas.
        sql(base(), "UPDATE comprobante SET forma_pago = 'CREDITO', monto_pendiente = 116.00 WHERE id = '" + fid
                + "'");
        sql(base(), "INSERT INTO comprobante_cuota (id, comprobante_id, numero, monto, vencimiento) VALUES "
                + "(gen_random_uuid(), '" + fid + "', 1, 116.00, DATE '" + Fechas.hoy().plusDays(30) + "')");
        JsonNode pago = exigir(get_(COMPROBANTES + "/" + fid, e.token()), 200).path("pago");
        assertThat(pago.path("forma").asText()).isEqualTo("CREDITO");
        assertThat(pago.path("montoPendiente").decimalValue()).isEqualByComparingTo("116.00");
        assertThat(pago.path("cuotas")).hasSize(1);
        assertThat(pago.path("cuotas").get(0).path("vencimiento").asText())
                .isEqualTo(Fechas.hoy().plusDays(30).toString());

        // En la lista, la nota trae la serie-número de su factura.
        JsonNode notas = lista("?tipo=NOTA_CREDITO");
        assertThat(numeros(notas)).containsExactly("FC01-1");
        assertThat(notas.path("contenido").get(0).path("referencia").asText()).isEqualTo("F001-1");
    }

    // ---------- Lista ----------

    @Test
    void filtrosYPaginacion() {
        LocalDate hoy = Fechas.hoy();
        List<Map<String, Object>> servicio = List.of(lineaLibre("Servicio", 1, 20, "GRAVADO"));
        emitirManual(principal, "BOLETA", hoy.minusDays(2), null, servicio);                         // B001-1
        emitirManual(principal, "BOLETA", hoy.minusDays(1), clienteDoc("DNI", "40111222", "Ana Díaz"),
                servicio);                                                                            // B001-2
        emitirManual(principal, "FACTURA", hoy.minusDays(1), clienteDoc("RUC", RUC_CLIENTE, "Ferretería Sur SAC"),
                servicio);                                                                            // F001-1
        emitirManual(principal, "BOLETA", hoy, clienteDoc("DNI", "45678901", "Luis Pérez"), servicio); // B001-3
        emitirManual(principal, "FACTURA", hoy, clienteDoc("RUC", RUC_CLIENTE, "RECHAZAR SAC"), servicio); // F001-2
        String polo = producto("POLO", 10, 35, null, 10);
        String venta = venderOk(null, "BOLETA", polo, 1, 35);                                         // B001-4
        assertThat(comprobantePorNumero("F001", 2).get("estado")).isEqualTo("RECHAZADO");

        // Del más reciente al más antiguo.
        JsonNode todos = lista("");
        assertThat(todos.path("total").asLong()).isEqualTo(6);
        assertThat(numeros(todos)).containsExactly("B001-4", "F001-2", "B001-3", "F001-1", "B001-2", "B001-1");
        JsonNode primera = todos.path("contenido").get(0);
        assertThat(primera.path("ventaId").asText()).isEqualTo(venta);
        assertThat(primera.path("sedeNombre").asText()).isNotBlank();
        assertThat(primera.path("tipoSunat").asText()).isEqualTo("03");

        // Paginación.
        JsonNode p0 = lista("?tamano=4");
        JsonNode p1 = lista("?tamano=4&pagina=1");
        assertThat(numeros(p0)).containsExactly("B001-4", "F001-2", "B001-3", "F001-1");
        assertThat(numeros(p1)).containsExactly("B001-2", "B001-1");
        assertThat(p1.path("total").asLong()).isEqualTo(6);
        assertThat(p1.path("pagina").asInt()).isEqualTo(1);
        assertThat(p1.path("tamano").asInt()).isEqualTo(4);
        Set<String> vistos = new HashSet<>(numeros(p0));
        vistos.addAll(numeros(p1));
        assertThat(vistos).hasSize(6);

        // Filtros.
        assertThat(numeros(lista("?tipo=factura"))).containsExactly("F001-2", "F001-1");
        assertThat(numeros(lista("?serie=f001&numero=2"))).containsExactly("F001-2");
        assertThat(numeros(lista("?estado=RECHAZADO"))).containsExactly("F001-2");
        assertThat(numeros(lista("?cliente=ANA"))).containsExactly("B001-2");
        assertThat(numeros(lista("?cliente=40111"))).containsExactly("B001-2");
        assertThat(numeros(lista("?cliente=2051234"))).containsExactly("F001-2", "F001-1");
        assertThat(numeros(lista("?cliente=varios"))).containsExactly("B001-4", "B001-1");
        assertThat(numeros(lista("?cliente=%25"))).isEmpty();
        assertThat(numeros(lista("?desde=" + hoy.minusDays(1) + "&hasta=" + hoy.minusDays(1))))
                .containsExactly("F001-1", "B001-2");
        assertThat(numeros(lista("?desde=" + hoy))).containsExactly("B001-4", "F001-2", "B001-3");
        assertThat(numeros(lista("?hasta=" + hoy.minusDays(2)))).containsExactly("B001-1");
        assertThat(numeros(lista("?ventaId=" + venta))).containsExactly("B001-4");
        assertThat(lista("?sedeId=" + principal).path("total").asLong()).isEqualTo(6);
        assertThat(numeros(lista("?tipo=BOLETA&cliente=luis&desde=" + hoy))).containsExactly("B001-3");

        // Valores no válidos.
        Respuesta tipo = get_(COMPROBANTES + "?tipo=TICKET", e.token());
        assertThat(tipo.estado()).isEqualTo(400);
        assertThat(tipo.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("tipo");
        assertThat(get_(COMPROBANTES + "?estado=PERDIDO", e.token()).estado()).isEqualTo(400);
        assertThat(get_(COMPROBANTES + "?tamano=101", e.token()).estado()).isEqualTo(400);
        assertThat(get_(COMPROBANTES + "?pagina=-1", e.token()).estado()).isEqualTo(400);
        assertThat(get_(COMPROBANTES + "?desde=" + hoy + "&hasta=" + hoy.minusDays(1), e.token()).estado())
                .isEqualTo(400);

        // Sin FACTURACION:CONSULTAR: 403.
        String emisor = usuarioDeSede("Mario", Set.of("FACTURACION:EMITIR"), principal);
        assertThat(get_(COMPROBANTES, emisor).estado()).isEqualTo(403);
        assertThat(get_(COMPROBANTES + "/" + primera.path("id").asText(), emisor).estado()).isEqualTo(403);
    }

    @Test
    void ventasPorEmitir() {
        String norte = nuevaSede("NOR", "Norte");
        desactivarCuenta();
        String polo = producto("POLO", 10, 35, null, 10);
        String v1 = venderOk(null, "BOLETA", polo, 1, 35);
        String v2 = venderOk(clienteRuc("Ferretería Sur SAC"), "FACTURA", polo, 2, 70);

        JsonNode p = exigir(get_(COMPROBANTES + "/por-emitir", e.token()), 200);
        assertThat(p.path("total").asLong()).isEqualTo(2);
        List<String> ventas = new ArrayList<>();
        p.path("contenido").forEach(n -> ventas.add(n.path("ventaId").asText()));
        assertThat(ventas).containsExactly(v1, v2);
        JsonNode f = p.path("contenido").get(1);
        assertThat(f.path("tipo").asText()).isEqualTo("FACTURA");
        assertThat(f.path("motivo").asText()).isEqualTo("SIN_CUENTA");
        assertThat(f.path("ventaNumero").asLong()).isPositive();
        assertThat(f.path("sedeId").asText()).isEqualTo(principal);
        assertThat(f.path("sedeNombre").asText()).isNotBlank();
        assertThat(f.path("total").decimalValue()).isEqualByComparingTo("70");
        assertThat(f.path("clienteNombre").asText()).isEqualTo("Ferretería Sur SAC");
        assertThat(f.path("fechaVenta").asText()).isEqualTo(Fechas.hoy().toString());
        assertThat(f.path("vencimientoEnvio").asText()).isEqualTo(Fechas.hoy().plusDays(3).toString());
        assertThat(f.path("dentroDelPlazo").asBoolean()).isTrue();

        JsonNode pag = exigir(get_(COMPROBANTES + "/por-emitir?tamano=1&pagina=1", e.token()), 200);
        assertThat(pag.path("total").asLong()).isEqualTo(2);
        assertThat(pag.path("contenido")).hasSize(1);
        assertThat(pag.path("contenido").get(0).path("ventaId").asText()).isEqualTo(v2);

        // Un usuario de otra sede no ve las ventas por emitir de la principal.
        String lucia = usuarioDeSede("Lucia", Set.of("FACTURACION:CONSULTAR"), norte);
        assertThat(exigir(get_(COMPROBANTES + "/por-emitir", lucia), 200).path("total").asLong()).isZero();
        assertThat(get_(COMPROBANTES + "/por-emitir?sedeId=" + principal, lucia).estado()).isEqualTo(403);
    }

    // ---------- Archivos ----------

    @Test
    void constanciaDeUnaFacturaAceptada() throws Exception {
        siguiente("F001", 122);
        String polo = producto("POLO", 10, 236, null, 10);
        String venta = venderOk(clienteRuc("Textiles Andinos SAC"), "FACTURA", polo, 1, 236);
        Map<String, Object> c = comprobanteDeVenta(venta);
        assertThat(c.get("serie") + "-" + c.get("numero")).isEqualTo("F001-122");
        assertThat(c.get("estado")).isEqualTo("ACEPTADO");
        String url = COMPROBANTES + "/" + c.get("id");

        // Se recibe el archivo que devolvió el proveedor.
        MockHttpServletResponse cdr = descargar(url + "/cdr", e.token());
        assertThat(cdr.getStatus()).isEqualTo(200);
        assertThat(cdr.getContentType()).startsWith("application/xml");
        assertThat(cdr.getHeader(HttpHeaders.CONTENT_DISPOSITION)).startsWith("attachment")
                .contains("R-" + e.ruc() + "-01-F001-122.xml");
        assertThat(cdr.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        byte[] guardada = almacen.abrir((String) c.get("cdr_ruta")).orElseThrow();
        assertThat(cdr.getContentAsByteArray()).isEqualTo(guardada);
        assertThat(new String(guardada, java.nio.charset.StandardCharsets.UTF_8)).contains("F001-122");

        MockHttpServletResponse xml = descargar(url + "/xml", e.token());
        assertThat(xml.getStatus()).isEqualTo(200);
        assertThat(xml.getContentType()).startsWith("application/xml");
        assertThat(xml.getHeader(HttpHeaders.CONTENT_DISPOSITION)).contains(e.ruc() + "-01-F001-122.xml");
        assertThat(xml.getContentAsByteArray()).isEqualTo(almacen.abrir((String) c.get("xml_ruta")).orElseThrow());
        MockHttpServletResponse pdf = descargar(url + "/pdf", e.token());
        assertThat(pdf.getStatus()).isEqualTo(200);
        assertThat(pdf.getContentType()).isEqualTo("application/pdf");
        assertThat(pdf.getHeader(HttpHeaders.CONTENT_DISPOSITION)).contains(e.ruc() + "-01-F001-122.pdf");
        assertThat(pdf.getContentAsByteArray()).startsWith("%PDF".getBytes());

        // Lo que el proveedor no entregó: 404. Una factura rechazada trae constancia, pero no PDF.
        String otra = producto("GORRA", 5, 50, null, 10);
        Map<String, Object> rechazada = comprobanteDeVenta(venderOk(clienteRuc("RECHAZAR SAC"), "FACTURA", otra, 1,
                50));
        assertThat(rechazada.get("estado")).isEqualTo("RECHAZADO");
        assertThat(descargar(COMPROBANTES + "/" + rechazada.get("id") + "/cdr", e.token()).getStatus())
                .isEqualTo(200);
        Respuesta sinPdf = get_(COMPROBANTES + "/" + rechazada.get("id") + "/pdf", e.token());
        assertThat(sinPdf.estado()).isEqualTo(404);
        Map<String, Object> boleta = comprobanteDeVenta(venderOk(null, "BOLETA", otra, 1, 50));
        assertThat(boleta.get("estado")).isEqualTo("PENDIENTE");
        for (String archivo : List.of("xml", "cdr", "pdf")) {
            assertThat(descargar(COMPROBANTES + "/" + boleta.get("id") + "/" + archivo, e.token()).getStatus())
                    .as(archivo).isEqualTo(404);
        }
        // El archivo que ya no está en el almacén: 404.
        almacen.eliminar((String) rechazada.get("cdr_ruta"));
        assertThat(descargar(COMPROBANTES + "/" + rechazada.get("id") + "/cdr", e.token()).getStatus())
                .isEqualTo(404);

        // Sin FACTURACION:CONSULTAR no se descarga.
        String emisor = usuarioDeSede("Mario", Set.of("FACTURACION:EMITIR"), principal);
        assertThat(descargar(url + "/cdr", emisor).getStatus()).isEqualTo(403);

        // La constancia está en la carpeta privada de la empresa y entra en su respaldo.
        String ruta = (String) c.get("cdr_ruta");
        assertThat(ruta).startsWith(e.id() + "/facturacion/cdr/");
        assertThat(almacen.listar(e.id())).contains(ruta);
        ByteArrayOutputStream respaldo = new ByteArrayOutputStream();
        PaqueteRespaldo.Resultado res = paquete.escribir(e.id(), e.ruc(), baseDe(e.id()), respaldo);
        assertThat(res.archivos()).isGreaterThanOrEqualTo(3);
        byte[] enRespaldo = null;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(respaldo.toByteArray()))) {
            ZipEntry entrada;
            while ((entrada = zip.getNextEntry()) != null) {
                if (entrada.getName().equals("archivos/" + ruta)) {
                    enRespaldo = zip.readAllBytes();
                }
            }
        }
        assertThat(enRespaldo).as("constancia en el respaldo").isEqualTo(guardada);
        assertThat(res.filas().get("comprobante")).isEqualTo(3L);
        assertThat(BigDecimal.valueOf(res.tamanoArchivos())).isPositive();
    }
}
