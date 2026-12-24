package pe.gestion.ventas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.api.ComprobantesVenta;
import pe.gestion.compartido.api.VentasComprobante;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.tiendaweb.PruebaTiendaWeb;

/**
 * Cambio facturacion-electronica-sunat, tarea 4.1: el comprobante pedido en la venta, el aviso a facturación al
 * confirmar y anular (con una implementación de prueba de {@code ComprobantesVenta}) y las líneas netas de
 * {@code VentasComprobante}, cuya suma es el total de la venta.
 */
class VentasComprobanteTest extends PruebaTiendaWeb {

    @MockitoBean
    ComprobantesVenta comprobantes;

    @Autowired
    VentasComprobante ventasComprobante;

    private VentasComprobante.Venta leer(String ventaId) {
        return ContextoEmpresa.ejecutarComo(e.id(), () -> ventasComprobante.venta(UUID.fromString(ventaId)))
                .orElseThrow();
    }

    private static BigDecimal suma(VentasComprobante.Venta v) {
        return v.lineas().stream().map(VentasComprobante.Linea::importe).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private Map<String, Object> ruc() {
        return Map.of("tipoDocumento", "RUC", "numeroDocumento", "20512345678", "nombre", "Cliente Empresa SAC");
    }

    @Test
    void lineasNetasDeUnaVentaDeMostradorSumanElTotal() {
        String a = producto("ARROZ", 2, new BigDecimal("4.37"), null, 50);
        String b = producto("ACEITE", 5, new BigDecimal("12.90"), null, 50);
        String c = producto("AZUCAR", 2, new BigDecimal("3.33"), null, 50);
        crearPromocion("Aceite", "DESCUENTO", Map.of("porcentaje", 15, "productos", List.of(b)));
        crearCupon("TRES", "MONTO", new BigDecimal("3.33"), Map.of());
        Map<String, Object> venta = venta(List.of(linea(a, 7), linea(b, 2), linea(c, 3)), "TRES", null);
        JsonNode calculo = exigir(post_(VENTAS + "/calculo", e.token(), venta), 200);
        BigDecimal total = calculo.path("total").decimalValue();
        venta.put("pagos", List.of(pago("EFECTIVO", total)));
        JsonNode v = exigir(post_(VENTAS, e.token(), venta), 201);
        assertThat(v.path("descuento").decimalValue()).isPositive();
        assertThat(v.path("descuentoCupon").decimalValue()).isEqualByComparingTo("3.33");

        VentasComprobante.Venta leida = leer(v.path("id").asText());
        assertThat(leida.lineas()).hasSize(3).noneMatch(VentasComprobante.Linea::servicio);
        assertThat(suma(leida)).isEqualByComparingTo(leida.total()).isEqualByComparingTo(total);
        // Cada línea es su subtotal menos su parte del cupón; el cupón entero se reparte.
        BigDecimal subtotales = BigDecimal.ZERO;
        for (JsonNode l : v.path("lineas")) subtotales = subtotales.add(l.path("subtotal").decimalValue());
        assertThat(subtotales.subtract(suma(leida))).isEqualByComparingTo("3.33");
        VentasComprobante.Linea arroz = leida.lineas().stream().filter(l -> l.codigo().equals("ARROZ")).findFirst()
                .orElseThrow();
        assertThat(arroz.unidad()).isEqualTo("UND");
        assertThat(arroz.afectacion()).isEqualTo("GRAVADO");
        assertThat(arroz.cantidad()).isEqualByComparingTo("7");
        assertThat(leida.aCuenta()).isEqualByComparingTo("0");
        assertThat(leida.vencimientoCuenta()).isNull();
        assertThat(leida.cliente()).isNull();
    }

    @Test
    void lineasNetasDeUnPedidoWebConCuponPromocionYEnvio() {
        String polo = producto("POLO", 10, new BigDecimal("12.35"), null, 20);
        String gorra = producto("GORRA", 5, new BigDecimal("9.90"), null, 20);
        crearPromocion("Gorras", "DESCUENTO", Map.of("porcentaje", 10, "productos", List.of(gorra)));
        crearCupon("WEB10", "PORCENTAJE", 10, Map.of());
        tiendaLista(polo);
        publicar(gorra);
        List<Map<String, Object>> carrito = List.of(lineaPedido(polo, 3), lineaPedido(gorra, 1));
        JsonNode calculo = exigir(publico(post(pub("/calculo-carrito")), ipAzar(),
                Map.of("lineas", carrito, "entrega", delivery(), "cupon", "WEB10")), 200);
        JsonNode registrado = registrarOk(pedido("WEB", carrito, delivery(), calculo.path("total"), "cupon", "WEB10"));
        String id = idPedido(registrado.path("numero").asText());
        exigir(post_(PW + "/" + id + "/confirmacion", e.token(), null), 200);

        AtomicReference<VentasComprobante.Venta> enLaTransaccion = new AtomicReference<>();
        doAnswer(inv -> {
            enLaTransaccion.set(ventasComprobante.venta(inv.getArgument(0)).orElseThrow());
            return null;
        }).when(comprobantes).alConfirmar(any(), any());
        JsonNode entregado = exigir(post_(PW + "/" + id + "/entrega", e.token(),
                Map.of("comprobante", "factura", "cliente", ruc())), 200);
        String ventaId = entregado.path("ventaId").asText();
        verify(comprobantes).alConfirmar(UUID.fromString(ventaId), ComprobantesVenta.FACTURA);

        JsonNode venta = exigir(get_(VENTAS + "/" + ventaId, e.token()), 200);
        assertThat(venta.path("cargoEnvio").decimalValue()).isEqualByComparingTo("8");
        assertThat(venta.path("descuentoCupon").decimalValue()).isPositive();
        assertThat(venta.path("descuento").decimalValue()).isPositive();

        // Facturación ve la venta completa dentro de su transacción, igual que después del commit.
        VentasComprobante.Venta leida = enLaTransaccion.get();
        assertThat(leida).isNotNull();
        assertThat(leida.total()).isEqualByComparingTo(venta.path("total").decimalValue());
        assertThat(suma(leida)).isEqualByComparingTo(leida.total());
        assertThat(leida.lineas()).hasSize(3);
        VentasComprobante.Linea envio = leida.lineas().get(2);
        assertThat(envio.servicio()).isTrue();
        assertThat(envio.descripcion()).isEqualTo("Envío");
        assertThat(envio.productoId()).isNull();
        assertThat(envio.unidad()).isNull();
        assertThat(envio.afectacion()).isEqualTo("GRAVADO");
        assertThat(envio.importe()).isEqualByComparingTo("8");
        assertThat(suma(leer(ventaId))).isEqualByComparingTo(venta.path("total").decimalValue());
        // El pedido se factura al cliente con RUC indicado en la entrega.
        assertThat(leida.cliente()).isNotNull();
        assertThat(leida.cliente().tipoDocumento()).isEqualTo("RUC");
        assertThat(leida.cliente().nombre()).isEqualTo("Cliente Empresa SAC");
        assertThat(venta.path("clienteId").asText()).isEqualTo(leida.cliente().id().toString());
    }

    @Test
    void ventaDeMostradorAvisaElComprobantePedidoYLaAnulacion() {
        String p = producto("P1", 5, 25, null, 10);
        Map<String, Object> v = new HashMap<>(venta(List.of(linea(p, 2)), null, 50));
        v.put("comprobante", "BOLETA");
        String id = exigir(post_(VENTAS, e.token(), v), 201).path("id").asText();
        verify(comprobantes).alConfirmar(UUID.fromString(id), ComprobantesVenta.BOLETA);

        String sinPedido = exigir(post_(VENTAS, e.token(), venta(List.of(linea(p, 1)), null, 25)), 201)
                .path("id").asText();
        verify(comprobantes).alConfirmar(eq(UUID.fromString(sinPedido)), isNull());

        // Repetir con la misma clave de idempotencia no vuelve a avisar.
        Map<String, Object> repetida = new HashMap<>(venta(List.of(linea(p, 1)), null, 25));
        repetida.put("comprobante", "NINGUNO");
        String clave = UUID.randomUUID().toString();
        String r1 = exigir(ejecutar(post(VENTAS).header("Idempotency-Key", clave), e.token(), repetida), 201)
                .path("id").asText();
        exigir(ejecutar(post(VENTAS).header("Idempotency-Key", clave), e.token(), repetida), 200);
        verify(comprobantes).alConfirmar(UUID.fromString(r1), ComprobantesVenta.NINGUNO);

        verify(comprobantes, never()).alAnular(any());
        exigir(post_(VENTAS + "/" + id + "/anulacion", e.token(), Map.of("motivo", "Error")), 200);
        verify(comprobantes).alAnular(UUID.fromString(id));
    }

    @Test
    void comprobanteNoValido() {
        String p = producto("P1", 5, 25, null, 10);
        Map<String, Object> v = new HashMap<>(venta(List.of(linea(p, 1)), null, 25));
        v.put("comprobante", "OTRO");
        Respuesta r = post_(VENTAS, e.token(), v);
        assertThat(r.estado()).isEqualTo(400);
        assertThat(r.codigo()).isEqualTo("VALIDACION");
        assertThat(r.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("comprobante");
        verify(comprobantes, never()).alConfirmar(any(), any());
        assertThat(stockTienda(p)).isEqualByComparingTo("10");
    }

    @Test
    void comprobanteRechazadoRevierteTodaLaVenta() {
        String p = producto("P1", 5, 10, null, 20);
        String sesion = abrirOk(e.token(), caja("C1"), 100);
        String cliente = exigir(post_("/api/v1/clientes", e.token(), Map.of("tipoDocumento", "DNI",
                "numeroDocumento", "40111222", "nombre", "Ana Díaz")), 201).path("id").asText();
        doThrow(ErrorNegocio.regla("CLIENTE_SIN_RUC", "Una factura requiere un cliente con RUC"))
                .when(comprobantes).alConfirmar(any(), eq(ComprobantesVenta.FACTURA));

        Map<String, Object> v = new HashMap<>(Map.of("lineas", List.of(linea(p, 5)), "clienteId", cliente,
                "comprobante", "FACTURA", "pagos", List.of(pago("EFECTIVO", 20), pago("A_CUENTA", 30))));
        Respuesta r = post_(VENTAS, e.token(), v);
        assertThat(r.estado()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("CLIENTE_SIN_RUC");

        // Nada de la venta quedó: ni la venta, ni el stock, ni la caja, ni el documento por cobrar.
        String base = baseDe(e.id());
        assertThat(filas(base, "SELECT id FROM venta")).isEmpty();
        assertThat(filas(base, "SELECT id FROM movimiento WHERE motivo = 'VENTA'")).isEmpty();
        assertThat(filas(base, "SELECT id FROM cuenta_cobrar")).isEmpty();
        assertThat(stockTienda(p)).isEqualByComparingTo("20");
        assertThat(sesion(e.token(), sesion).path("movimientos")).isEmpty();
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("100");
        assertThat(d(get_("/api/v1/clientes/" + cliente, e.token()).cuerpo().path("saldo"))).isEqualByComparingTo("0");

        // La misma venta con boleta se registra.
        v.put("comprobante", "BOLETA");
        exigir(post_(VENTAS, e.token(), v), 201);
        assertThat(stockTienda(p)).isEqualByComparingTo("15");
    }

    @Test
    void devolucionAvisaAFacturacionYDaSusLineas() {
        String p = producto("P1", 5, new BigDecimal("35"), null, 10);
        String id = exigir(post_(VENTAS, e.token(), venta(List.of(linea(p, 3)), null, 105)), 201).path("id").asText();
        String linea = exigir(get_(VENTAS + "/" + id, e.token()), 200).path("lineas").get(0).path("id").asText();
        JsonNode dev = exigir(post_(VENTAS + "/" + id + "/devoluciones", e.token(), Map.of("motivo", "Talla",
                "lineas", List.of(Map.of("lineaId", linea, "cantidad", 1)))), 201);
        UUID devolucion = UUID.fromString(dev.path("id").asText());
        verify(comprobantes).alDevolver(UUID.fromString(id), devolucion);

        VentasComprobante.Devolucion leida = ContextoEmpresa.ejecutarComo(e.id(),
                () -> ventasComprobante.devolucion(devolucion)).orElseThrow();
        assertThat(leida.ventaId().toString()).isEqualTo(id);
        assertThat(leida.total()).isEqualByComparingTo("35");
        assertThat(leida.lineas()).hasSize(1);
        assertThat(leida.lineas().get(0).cantidad()).isEqualByComparingTo("1");
        assertThat(leida.lineas().get(0).importe()).isEqualByComparingTo("35");
        assertThat(leida.lineas().get(0).ventaLineaId().toString()).isEqualTo(linea);
        assertThat(leida.motivo()).isEqualTo("Talla");
    }
}
