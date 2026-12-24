package pe.gestion.compras;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;

/** Tareas 3.1, 3.2 y 5.1 a 5.6: compras, comprobante, pedido de origen, pagos, anulación, adjuntos y consulta. */
class ComprasTest extends PruebaCompras {

    private static Map<String, Object> externo(Object monto) {
        return pagoCompra("EXTERNO", monto, "medio", "Dinero del dueño");
    }

    private JsonNode egresoDe(JsonNode sesion, String referencia, boolean reversion) {
        for (JsonNode m : sesion.path("movimientos")) {
            if (m.path("referenciaId").asText().equals(referencia) && m.path("reversion").asBoolean() == reversion) {
                return m;
            }
        }
        return null;
    }

    @Test
    void registroConTotalIdempotenciaYValidaciones() {
        Map<String, Object> datos = mapa("fecha", "2026-12-03", "pagos", List.of(externo(1840)), "lineas", List.of(
                lineaCompra("Polo negro varón", 80, 9.50), lineaCompra("Polo blanco varón", 120, 9.00)));
        Respuesta primera = ejecutar(post("/api/v1/compras").header("Idempotency-Key", "compra-0312"), e.token(), datos);
        assertThat(primera.estado()).as(primera.cuerpo().toString()).isEqualTo(201);
        assertThat(primera.decimal("total")).isEqualByComparingTo("1840");
        assertThat(primera.decimal("pagado")).isEqualByComparingTo("1840");
        assertThat(primera.decimal("credito")).isEqualByComparingTo("0");
        assertThat(primera.cuerpo().path("pagos").get(0).path("medio").asText()).isEqualTo("Dinero del dueño");
        assertThat(primera.cuerpo().path("pagos").get(0).path("movimientoId").isMissingNode()
                || primera.cuerpo().path("pagos").get(0).path("movimientoId").isNull()).isTrue();
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("0");

        Respuesta segunda = ejecutar(post("/api/v1/compras").header("Idempotency-Key", "compra-0312"), e.token(), datos);
        assertThat(segunda.estado()).isEqualTo(200);
        assertThat(segunda.id()).isEqualTo(primera.id());
        assertThat(exigir(get_("/api/v1/compras?desde=2026-12-01&hasta=2026-12-31", e.token()), 200)
                .path("cantidad").asInt()).isEqualTo(1);

        Respuesta futura = comprar(mapa("fecha", Fechas.hoy().plusDays(1).toString(), "pagos", List.of(externo(10)),
                "lineas", List.of(lineaCompra("Polo", 1, 10))));
        assertThat(futura.estado()).isEqualTo(400);
        assertThat(futura.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("fecha");

        JsonNode polera = comprarOk(mapa("pagos", List.of(externo(888)), "lineas", List.of(
                lineaCompra("Polera dama ciene talla M", 35, 22, "tallas", List.of("M")),
                lineaCompra("Factura con IGV", 1, 118))));
        assertThat(d(polera.path("total"))).isEqualByComparingTo("888");
        JsonNode l0 = polera.path("lineas").get(0);
        assertThat(l0.path("productoId").isMissingNode() || l0.path("productoId").isNull()).isTrue();
        assertThat(d(l0.path("importe"))).isEqualByComparingTo("770");
        assertThat(d(polera.path("lineas").get(1).path("costoUnitario"))).isEqualByComparingTo("118");

        Respuesta cero = comprar(mapa("pagos", List.of(externo(0)), "lineas", List.of(lineaCompra("Polo", 0, 10))));
        assertThat(cero.estado()).isEqualTo(400);
        assertThat(cero.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("lineas[0].cantidad");
    }

    @Test
    void comprobanteUnicoYCorreccion() {
        String norte = proveedor("Textil Norte");
        Map<String, Object> datos = mapa("proveedorId", norte, "tipoComprobante", "FACTURA", "serie", "F001",
                "numero", "345", "pagos", List.of(externo(100)), "lineas", List.of(lineaCompra("Polo", 10, 10)));
        JsonNode c = comprarOk(datos);
        Respuesta repetida = comprar(datos);
        assertThat(repetida.estado()).isEqualTo(409);

        JsonNode corregida = exigir(put_("/api/v1/compras/" + c.path("id").asText() + "/comprobante", e.token(),
                Map.of("tipoComprobante", "FACTURA", "serie", "F001", "numero", "354")), 200);
        assertThat(corregida.path("numero").asText()).isEqualTo("354");
        assertThat(corregida.path("modificadoPor").asText()).isNotBlank();
        // El número original ya quedó libre
        comprarOk(datos);
        Respuesta tipo = comprar(mapa("tipoComprobante", "TICKET", "numero", "1", "pagos", List.of(externo(10)),
                "lineas", List.of(lineaCompra("Polo", 1, 10))));
        assertThat(tipo.estado()).isEqualTo(400);
    }

    @Test
    void compraDesdeElPedidoYSuAnulacion() {
        anotar(e.token(), "descripcion", "Polo varón", "cantidad", 12);
        JsonNode p = enviar(e.token());
        String pedidoId = p.path("id").asText();
        String linea = linea(p, "Polo varón").path("id").asText();

        JsonNode c1 = comprarOk(mapa("pedidoId", pedidoId, "pagos", List.of(externo(80)), "lineas",
                List.of(lineaCompra("Polo varón", 8, 10, "pedidoLineaId", linea))));
        JsonNode l = linea(pedido(pedidoId), "Polo varón");
        assertThat(l.path("estado").asText()).isEqualTo("COMPRADO_PARCIAL");
        assertThat(d(l.path("cantidadComprada"))).isEqualByComparingTo("8");
        assertThat(pedido(pedidoId).path("estado").asText()).isEqualTo("EN_COMPRA");
        assertThat(c1.path("pedido").asText()).isEqualTo("P-0001");

        JsonNode c2 = comprarOk(mapa("pedidoId", pedidoId, "pagos", List.of(externo(40)), "lineas",
                List.of(lineaCompra("Polo varón", 4, 10, "pedidoLineaId", linea))));
        l = linea(pedido(pedidoId), "Polo varón");
        assertThat(l.path("estado").asText()).isEqualTo("COMPRADO");
        assertThat(d(l.path("cantidadComprada"))).isEqualByComparingTo("12");
        assertThat(l.path("compras").toString()).contains(c1.path("id").asText(), c2.path("id").asText());

        // Una marca de no comprado se rechaza mientras haya compras ligadas
        assertThat(marcar(linea, "estado", "NO_COMPRADO", "motivo", "NO_HABIA").estado()).isEqualTo(409);

        // Al anular la segunda compra la línea vuelve a estar comprada en parte
        exigir(post_("/api/v1/compras/" + c2.path("id").asText() + "/anulacion", e.token(),
                Map.of("motivo", "Registrada dos veces")), 200);
        l = linea(pedido(pedidoId), "Polo varón");
        assertThat(l.path("estado").asText()).isEqualTo("COMPRADO_PARCIAL");
        assertThat(d(l.path("cantidadComprada"))).isEqualByComparingTo("8");

        // Pedido cerrado: no se le ligan compras
        exigir(post_("/api/v1/compras/pedidos/" + pedidoId + "/cierre", e.token(), Map.of("decisiones",
                List.of(mapa("lineaId", linea, "decision", "DESISTIR", "motivo", "Con 8 basta")))), 200);
        Respuesta cerrado = comprar(mapa("pedidoId", pedidoId, "pagos", List.of(externo(10)), "lineas",
                List.of(lineaCompra("Polo", 1, 10, "pedidoLineaId", linea))));
        assertThat(cerrado.estado()).isEqualTo(422);
        assertThat(cerrado.codigo()).isEqualTo("PEDIDO_NO_EN_CURSO");
    }

    @Test
    void pagoMixtoCreditoYValidacionesDePago() {
        String rosita = proveedor("Confecciones Rosita");
        assertThat(post_("/api/v1/fondo-guardado/entradas", e.token(), Map.of("categoria", "APORTE_DUENO",
                "monto", 700, "motivo", "Aporte")).estado()).isEqualTo(201);
        Map<String, Object> grande = mapa("proveedorId", rosita, "pagos", List.of(pagoCompra("FONDO", 900)),
                "lineas", List.of(lineaCompra("Polo", 100, 18.40)));
        Respuesta sinSaldo = comprar(grande);
        assertThat(sinSaldo.estado()).isEqualTo(422);
        assertThat(sinSaldo.codigo()).isEqualTo("SALDO_INSUFICIENTE");

        JsonNode c = comprarOk(mapa("proveedorId", rosita, "fecha", "2026-12-03", "pagos",
                List.of(pagoCompra("FONDO", 500)), "lineas", List.of(lineaCompra("Polo", 100, 18.40))));
        assertThat(d(c.path("total"))).isEqualByComparingTo("1840");
        assertThat(d(c.path("pagado"))).isEqualByComparingTo("500");
        assertThat(d(c.path("credito"))).isEqualByComparingTo("1340");
        assertThat(d(c.path("documento").path("saldo"))).isEqualByComparingTo("1340");
        assertThat(c.path("documento").path("proveedor").asText()).isEqualTo("Confecciones Rosita");
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("200");
        JsonNode movs = get_("/api/v1/fondo-guardado/movimientos?desde=2026-01-01&hasta=" + Fechas.hoy(), e.token())
                .cuerpo();
        JsonNode salida = null;
        for (JsonNode m : movs.path("movimientos")) {
            if (m.path("tipo").asText().equals("SALIDA")) salida = m;
        }
        assertThat(salida.path("naturaleza").asText()).isEqualTo("COMPRA_MERCADERIA");
        assertThat(salida.path("proveedor").asText()).isEqualTo("Confecciones Rosita");
        assertThat(salida.path("referenciaId").asText()).isEqualTo(c.path("id").asText());

        Respuesta sinProveedor = comprar(mapa("pagos", List.of(externo(400)), "lineas",
                List.of(lineaCompra("Polo", 60, 10))));
        assertThat(sinProveedor.estado()).isEqualTo(422);
        assertThat(sinProveedor.codigo()).isEqualTo("CREDITO_SIN_PROVEEDOR");

        Respuesta demas = comprar(mapa("proveedorId", rosita, "pagos", List.of(externo(350)), "lineas",
                List.of(lineaCompra("Polo", 30, 10))));
        assertThat(demas.estado()).isEqualTo(400);
        assertThat(demas.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("pagos");

        // Sin permiso de caja no se paga desde el fondo
        String comprador = usuario("Comprador", java.util.Set.of("COMPRAS:GESTIONAR"));
        Respuesta sinPermiso = post_("/api/v1/compras", comprador, mapa("pagos", List.of(pagoCompra("FONDO", 10)),
                "lineas", List.of(lineaCompra("Polo", 1, 10))));
        assertThat(sinPermiso.estado()).isEqualTo(403);
    }

    @Test
    void pagoDesdeLaCajaReversionYEfectivoInsuficiente() {
        modoVentas("DETALLADO");
        String caja = caja("CAJA-1");
        String sesion = abrirOk(e.token(), caja, 400);
        String norte = proveedor("Textil Norte");
        JsonNode c = comprarOk(mapa("proveedorId", norte, "pagos", List.of(pagoCompra("CAJA", 150, "cajaId", caja)),
                "lineas", List.of(lineaCompra("Polo", 10, 15))));
        JsonNode s = sesion(e.token(), sesion);
        assertThat(d(s.path("esperado"))).isEqualByComparingTo("250");
        JsonNode egreso = egresoDe(s, c.path("id").asText(), false);
        assertThat(egreso.path("categoria").asText()).isEqualTo("COMPRA_MERCADERIA");
        assertThat(egreso.path("naturaleza").asText()).isEqualTo("COMPRA_MERCADERIA");
        assertThat(egreso.path("proveedor").asText()).isEqualTo("Textil Norte");
        assertThat(egreso.path("proveedorId").asText()).isEqualTo(norte);
        assertThat(c.path("pagos").get(0).path("sesionId").asText()).isEqualTo(sesion);

        Respuesta insuficiente = comprar(mapa("pagos", List.of(pagoCompra("CAJA", 500, "cajaId", caja)),
                "lineas", List.of(lineaCompra("Polo", 50, 10))));
        assertThat(insuficiente.estado()).isEqualTo(422);
        assertThat(insuficiente.codigo()).isEqualTo("EFECTIVO_INSUFICIENTE");

        exigir(post_("/api/v1/compras/" + c.path("id").asText() + "/anulacion", e.token(),
                Map.of("motivo", "Registrada dos veces", "cajaId", caja)), 200);
        s = sesion(e.token(), sesion);
        assertThat(d(s.path("esperado"))).isEqualByComparingTo("400");
        assertThat(egresoDe(s, c.path("id").asText(), true)).isNotNull();
        assertThat(d(s.path("resumen").path("egresosPorNaturaleza").path("COMPRA_MERCADERIA")))
                .isEqualByComparingTo("0");
        JsonNode anulada = exigir(get_("/api/v1/compras/" + c.path("id").asText(), e.token()), 200);
        assertThat(anulada.path("estado").asText()).isEqualTo("ANULADA");
        assertThat(anulada.path("pagos").get(0).path("revertido").asBoolean()).isTrue();
        // Una compra anulada no se vuelve a anular
        assertThat(post_("/api/v1/compras/" + c.path("id").asText() + "/anulacion", e.token(),
                Map.of("motivo", "otra vez", "cajaId", caja)).estado()).isEqualTo(409);
    }

    @Test
    void sinCajaActivaNoSePagaDesdeLaCajaNiElFondo() {
        assertThat(patch_("/api/v1/modulos/CAJA", e.token(), Map.of("activo", false)).estado()).isEqualTo(200);
        for (String origen : List.of("CAJA", "FONDO")) {
            Respuesta r = comprar(mapa("pagos", List.of(pagoCompra(origen, 10)), "lineas",
                    List.of(lineaCompra("Polo", 1, 10))));
            assertThat(r.estado()).isEqualTo(422);
            assertThat(r.codigo()).isEqualTo("CAJA_NO_DISPONIBLE");
        }
        // Con dinero del dueño la compra se registra igual
        comprarOk(mapa("pagos", List.of(externo(10)), "lineas", List.of(lineaCompra("Polo", 1, 10))));
    }

    @Test
    void anulacionConAbonoVigenteSeRechaza() {
        String rosita = proveedor("Confecciones Rosita");
        JsonNode c = comprarOk(mapa("proveedorId", rosita, "lineas", List.of(lineaCompra("Polo", 10, 30))));
        JsonNode abono = exigir(post_("/api/v1/cuentas-por-pagar/abonos", e.token(), Map.of("proveedorId", rosita,
                "origen", "EXTERNO", "medio", "YAPE", "monto", 100)), 201);
        Respuesta r = post_("/api/v1/compras/" + c.path("id").asText() + "/anulacion", e.token(),
                Map.of("motivo", "Error"));
        assertThat(r.estado()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("COMPRA_CON_ABONOS");
        exigir(post_("/api/v1/cuentas-por-pagar/abonos/" + abono.path("id").asText() + "/anulacion", e.token(),
                Map.of("motivo", "Error")), 200);
        JsonNode anulada = exigir(post_("/api/v1/compras/" + c.path("id").asText() + "/anulacion", e.token(),
                Map.of("motivo", "Error")), 200);
        assertThat(anulada.path("documento").path("estado").asText()).isEqualTo("ANULADO");
        assertThat(d(exigir(get_("/api/v1/proveedores/" + rosita, e.token()), 200).path("deuda")))
                .isEqualByComparingTo("0");
    }

    @Test
    void adjuntosDeLaCompra() throws Exception {
        JsonNode c = comprarOk(mapa("pagos", List.of(externo(10)), "lineas", List.of(lineaCompra("Polo", 1, 10))));
        String url = "/api/v1/compras/" + c.path("id").asText() + "/adjuntos";
        byte[] jpg = new byte[2 * 1024 * 1024];
        jpg[0] = (byte) 0xFF;
        jpg[1] = (byte) 0xD8;
        jpg[2] = (byte) 0xFF;
        Respuesta subido = ejecutar(multipart(url).file(new MockMultipartFile("archivo", "factura.jpg", "image/jpeg",
                jpg)).param("descripcion", "Foto de la factura"), e.token(), null);
        assertThat(subido.estado()).as(subido.cuerpo().toString()).isEqualTo(201);
        assertThat(subido.cuerpo().path("tamano").asLong()).isEqualTo(jpg.length);

        JsonNode detalle = exigir(get_("/api/v1/compras/" + c.path("id").asText(), e.token()), 200);
        assertThat(detalle.path("adjuntos")).hasSize(1);
        assertThat(detalle.path("adjuntos").get(0).path("nombre").asText()).isEqualTo("factura.jpg");
        var descarga = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get(url + "/" + subido.texto("id")).header("Authorization", "Bearer " + e.token())).andReturn()
                .getResponse();
        assertThat(descarga.getStatus()).isEqualTo(200);
        assertThat(descarga.getContentType()).isEqualTo("image/jpeg");
        assertThat(Arrays.equals(descarga.getContentAsByteArray(), jpg)).isTrue();

        Respuesta exe = ejecutar(multipart(url).file(new MockMultipartFile("archivo", "programa.exe",
                "application/octet-stream", new byte[] {'M', 'Z', 0, 0})), e.token(), null);
        assertThat(exe.estado()).isEqualTo(400);
        // Una imagen renombrada no engaña la validación
        Respuesta falsa = ejecutar(multipart(url).file(new MockMultipartFile("archivo", "foto.png", "image/png",
                new byte[] {'M', 'Z', 0, 0})), e.token(), null);
        assertThat(falsa.estado()).isEqualTo(400);
        byte[] grande = new byte[8 * 1024 * 1024];
        grande[0] = (byte) 0xFF;
        grande[1] = (byte) 0xD8;
        grande[2] = (byte) 0xFF;
        Respuesta pesada = ejecutar(multipart(url).file(new MockMultipartFile("archivo", "foto.jpg", "image/jpeg",
                grande)), e.token(), null);
        assertThat(pesada.estado()).isEqualTo(400);

        // Quien solo anota no adjunta a una compra
        String cajera = usuario("Cajera", java.util.Set.of("COMPRAS:ANOTAR"));
        assertThat(ejecutar(multipart(url).file(new MockMultipartFile("archivo", "factura.jpg", "image/jpeg", jpg)),
                cajera, null).estado()).isEqualTo(403);
        assertThat(delete_(url + "/" + subido.texto("id"), e.token()).estado()).isEqualTo(204);
        assertThat(exigir(get_(url, e.token()), 200)).isEmpty();
    }

    @Test
    void adjuntosDePedidosYRecepciones() {
        anotar(e.token(), "descripcion", "Polo");
        String pedidoId = enviar(e.token()).path("id").asText();
        JsonNode rec = recibir(mapa("origen", "ENTREGA_DIRECTA", "lineas",
                List.of(mapa("descripcion", "Polo", "cantidad", 1))));
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0};
        byte[] pdf = {'%', 'P', 'D', 'F', '-', '1', '.', '7'};
        Respuesta foto = ejecutar(multipart("/api/v1/compras/pedidos/" + pedidoId + "/adjuntos")
                .file(new MockMultipartFile("archivo", "lista.png", "image/png", png)), e.token(), null);
        assertThat(foto.estado()).as(foto.cuerpo().toString()).isEqualTo(201);
        assertThat(pedido(pedidoId).path("adjuntos")).hasSize(1);
        Respuesta recibo = ejecutar(multipart("/api/v1/compras/recepciones/" + rec.path("id").asText() + "/adjuntos")
                .file(new MockMultipartFile("archivo", "recibo.pdf", "application/pdf", pdf)), e.token(), null);
        assertThat(recibo.estado()).as(recibo.cuerpo().toString()).isEqualTo(201);
        assertThat(recepcion(rec.path("id").asText(), e.token()).path("adjuntos").get(0).path("tipoContenido")
                .asText()).isEqualTo("application/pdf");
        assertThat(get_("/api/v1/compras/otros/" + pedidoId + "/adjuntos", e.token()).estado()).isEqualTo(404);
    }

    @Test
    void consultaDelMesPorProveedor() {
        String rosita = proveedor("Confecciones Rosita");
        String norte = proveedor("Textil Norte");
        comprarOk(mapa("proveedorId", rosita, "fecha", "2026-12-02", "pagos", List.of(externo(100)),
                "lineas", List.of(lineaCompra("Polo", 10, 30))));
        comprarOk(mapa("proveedorId", rosita, "fecha", "2026-12-05", "lineas", List.of(lineaCompra("Short", 10, 20))));
        comprarOk(mapa("proveedorId", rosita, "fecha", "2026-11-28", "lineas", List.of(lineaCompra("Blusa", 1, 50))));
        comprarOk(mapa("proveedorId", norte, "fecha", "2026-12-03", "lineas", List.of(lineaCompra("Jean", 1, 80))));

        JsonNode r = exigir(get_("/api/v1/compras?proveedorId=" + rosita + "&desde=2026-12-01&hasta=2026-12-31",
                e.token()), 200);
        assertThat(r.path("cantidad").asInt()).isEqualTo(2);
        assertThat(d(r.path("total"))).isEqualByComparingTo("500");
        assertThat(d(r.path("pagado"))).isEqualByComparingTo("100");
        assertThat(d(r.path("credito"))).isEqualByComparingTo("400");
        JsonNode primera = r.path("compras").get(0);
        assertThat(primera.path("fecha").asText()).isEqualTo("2026-12-05");
        assertThat(d(primera.path("credito"))).isEqualByComparingTo("200");
        assertThat(primera.path("lineas")).hasSize(1);
    }
}
