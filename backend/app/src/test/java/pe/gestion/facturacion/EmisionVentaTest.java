package pe.gestion.facturacion;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;

/**
 * Cambio facturacion-electronica-sunat, tareas 4.2 y 4.3: comprobante pedido en la venta, numeración bajo
 * concurrencia, reglas que revierten la venta, ventas por emitir, forma de emisión, módulo inactivo e importes.
 */
class EmisionVentaTest extends PruebaFacturacion {

    private static BigDecimal dec(Object v) {
        return new BigDecimal(String.valueOf(v));
    }

    private static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }

    private String productoAfecto(String codigo, Object precio, String afectacion, String unidad) {
        Map<String, Object> p = new HashMap<>(Map.of("codigo", codigo, "nombre", "Producto " + codigo,
                "unidad", unidad, "costo", 1, "precio", precio, "afectacionIgv", afectacion));
        String id = exigir(post_("/api/v1/productos", e.token(), p), 201).path("id").asText();
        ingreso(id, "INVENTARIO_INICIAL", 100, 1);
        return id;
    }

    // ---------- Comprobante pedido y numeración ----------

    @Test
    void facturaAUnClienteConRuc() {
        siguiente("F001", 120);
        String p = producto("POLO", 10, 35, null, 50);
        String cliente = clienteRuc("Ferretería Sur SAC");
        String venta = venderOk(cliente, "FACTURA", p, 2, 70);

        Map<String, Object> c = comprobanteDeVenta(venta);
        assertThat(c.get("tipo")).isEqualTo("FACTURA");
        assertThat(c.get("tipo_sunat")).isEqualTo("01");
        assertThat(c.get("serie")).isEqualTo("F001");
        assertThat(c.get("numero")).isEqualTo(120L);
        assertThat(c.get("sede_id").toString()).isEqualTo(principal);
        assertThat(c.get("origen")).isEqualTo("VENTA");
        assertThat(c.get("cliente_id").toString()).isEqualTo(cliente);
        assertThat(c.get("cliente_tipo_documento")).isEqualTo("6");
        assertThat(c.get("cliente_numero_documento")).isEqualTo(RUC_CLIENTE);
        assertThat(c.get("cliente_nombre")).isEqualTo("Ferretería Sur SAC");
        assertThat(dec(c.get("total"))).isEqualByComparingTo("70");
        assertThat(c.get("forma_pago")).isEqualTo("CONTADO");
        assertThat(c.get("prueba")).isEqualTo(true);
        assertThat(c.get("cuenta_id").toString()).isEqualTo(cuentaId);
        assertThat(c.get("proveedor")).isEqualTo("SIMULADO");
        assertThat(dec(c.get("tasa_igv"))).isEqualByComparingTo("0.18");
        // El primer envío ocurrió tras el commit: la factura ya está aceptada.
        assertThat(c.get("estado")).isEqualTo("ACEPTADO");
        List<Map<String, Object>> eventos = eventosDe(c.get("id"));
        assertThat(eventos).extracting(x -> x.get("origen")).containsExactly("EMISION", "ENVIO");
        assertThat(eventos.get(0).get("estado")).isEqualTo("PENDIENTE");
        assertThat(eventos.get(0).get("usuario_id")).isNotNull();
        assertThat(eventos.get(1).get("anterior")).isEqualTo("PENDIENTE");
        assertThat(filas(base(), "SELECT siguiente FROM serie_comprobante WHERE serie = 'F001'").get(0)
                .get("siguiente")).isEqualTo(121L);
        assertThat(porEmitir(venta)).isNull();
    }

    @Test
    void boletaSinCliente() {
        siguiente("B001", 42);
        String p = producto("GORRA", 5, 25, null, 10);
        String venta = venderOk(null, null, p, 1, 25);

        Map<String, Object> c = comprobanteDeVenta(venta);
        assertThat(c.get("tipo")).isEqualTo("BOLETA");
        assertThat(c.get("tipo_sunat")).isEqualTo("03");
        assertThat(c.get("serie") + "-" + c.get("numero")).isEqualTo("B001-42");
        // El simulado espera el resumen diario: la boleta no se envía sola.
        assertThat(c.get("estado")).isEqualTo("PENDIENTE");
        assertThat(c.get("intentos")).isEqualTo(0);
        assertThat(c.get("cliente_nombre")).isEqualTo("Clientes varios");
        assertThat(c.get("cliente_tipo_documento")).isEqualTo("0");
        assertThat(c.get("cliente_numero_documento")).isNull();
        assertThat(dec(c.get("total"))).isEqualByComparingTo("25");
        assertThat(eventosDe(c.get("id"))).extracting(x -> x.get("origen")).containsExactly("EMISION");
    }

    @Test
    void ventasSimultaneas() throws Exception {
        siguiente("B001", 43);
        String p = producto("MEDIA", 2, 10, null, 100);
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        CountDownLatch listos = new CountDownLatch(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            List<Future<Respuesta>> r = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                Callable<Respuesta> venta = () -> {
                    listos.countDown();
                    inicio.await();
                    return vender(null, "BOLETA", List.of(linea(p, 1)), List.of(pago("EFECTIVO", 10)));
                };
                r.add(hilos.submit(venta));
            }
            assertThat(listos.await(10, TimeUnit.SECONDS)).isTrue();
            inicio.countDown();
            List<Long> numeros = new ArrayList<>();
            for (Future<Respuesta> f : r) {
                Respuesta x = f.get(60, TimeUnit.SECONDS);
                assertThat(x.estado()).as(x.cuerpo().toString()).isEqualTo(201);
                numeros.add((Long) comprobanteDeVenta(x.texto("id")).get("numero"));
            }
            assertThat(numeros).containsExactlyInAnyOrder(43L, 44L);
        } finally {
            hilos.shutdownNow();
        }
    }

    // ---------- Reglas del comprobante pedido ----------

    @Test
    void facturaSinRuc() {
        String p = producto("POLO", 10, 35, null, 50);
        String dni = cliente("DNI", "40111222", "Ana Díaz");
        Respuesta r = vender(dni, "FACTURA", List.of(linea(p, 1)), List.of(pago("EFECTIVO", 35)));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("CLIENTE_SIN_RUC");
        // La venta no se registró: ni venta, ni stock, ni comprobante.
        assertThat(filas(base(), "SELECT id FROM venta")).isEmpty();
        assertThat(filas(base(), "SELECT id FROM comprobante")).isEmpty();
        assertThat(d(stock(p).path("total"))).isEqualByComparingTo("50");
        // Sin cliente, tampoco.
        assertThat(vender(null, "FACTURA", List.of(linea(p, 1)), List.of(pago("EFECTIVO", 35))).codigo())
                .isEqualTo("CLIENTE_SIN_RUC");
        assertThat(filas(base(), "SELECT siguiente FROM serie_comprobante WHERE serie = 'F001'").get(0)
                .get("siguiente")).isEqualTo(1L);
    }

    @Test
    void boletaGrandeSinComprador() {
        String p = producto("CASACA", 100, 425, null, 10);
        Respuesta r = vender(null, "BOLETA", List.of(linea(p, 2)), List.of(pago("EFECTIVO", 850)));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("COMPRADOR_REQUERIDO");
        assertThat(filas(base(), "SELECT id FROM venta")).isEmpty();
        // Sin comprobante pedido (CADA_VENTA: boleta) también.
        assertThat(vender(null, null, List.of(linea(p, 2)), List.of(pago("EFECTIVO", 850))).codigo())
                .isEqualTo("COMPRADOR_REQUERIDO");
        // Con un comprador identificado, o de 700.00 o menos, se registra.
        String dni = cliente("DNI", "40111223", "Luis Rojas");
        String venta = venderOk(dni, "BOLETA", p, 2, 850);
        Map<String, Object> c = comprobanteDeVenta(venta);
        assertThat(c.get("cliente_tipo_documento")).isEqualTo("1");
        assertThat(c.get("cliente_numero_documento")).isEqualTo("40111223");
        String chico = producto("LLAVERO", 100, 700, null, 10);
        assertThat(comprobanteDeVenta(venderOk(null, "BOLETA", chico, 1, 700)).get("cliente_nombre"))
                .isEqualTo("Clientes varios");
    }

    @Test
    void bodegaEnElNrus() {
        regimen("NRUS", Fechas.hoy().withDayOfMonth(1).minusMonths(1));
        String p = producto("POLO", 10, 35, null, 50);
        String cliente = clienteRuc("Ferretería Sur SAC");
        Respuesta r = vender(cliente, "FACTURA", List.of(linea(p, 1)), List.of(pago("EFECTIVO", 35)));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("FACTURA_NO_PERMITIDA");
        assertThat(filas(base(), "SELECT id FROM venta")).isEmpty();
        // Las boletas sí.
        assertThat(comprobanteDeVenta(venderOk(cliente, "BOLETA", p, 1, 35)).get("tipo")).isEqualTo("BOLETA");
    }

    @Test
    void sinRegimenConfiguradoLaFacturaSePermite() {
        String p = producto("POLO", 10, 35, null, 50);
        String venta = venderOk(clienteRuc("Ferretería Sur SAC"), "FACTURA", p, 1, 35);
        assertThat(comprobanteDeVenta(venta).get("tipo")).isEqualTo("FACTURA");
    }

    // ---------- Venta sin facturación lista ----------

    @Test
    void sedeSinSerieDeBoletas() {
        String norte = nuevaSede("NORTE", "Norte");
        String p = producto("POLO", 10, 35, null, 50);
        Map<String, Object> v = solicitudVenta(null, null, List.of(linea(p, 1)), List.of(pago("EFECTIVO", 35)));
        v.put("sedeId", norte);
        v.put("almacenId", tiendaDeSede(norte, "T-NOR", p, 10));
        JsonNode venta = exigir(post_(VENTAS, e.token(), v), 201);
        String id = venta.path("id").asText();
        assertThat(comprobanteDeVenta(id)).isNull();
        Map<String, Object> pe = porEmitir(id);
        assertThat(pe).isNotNull();
        assertThat(pe.get("motivo")).isEqualTo("SIN_SERIE");
        assertThat(pe.get("tipo")).isEqualTo("BOLETA");
        assertThat(pe.get("sede_id").toString()).isEqualTo(norte);
        assertThat(pe.get("venta_numero")).isEqualTo(venta.path("numero").asLong());
        assertThat(dec(pe.get("total"))).isEqualByComparingTo("35");
        assertThat(pe.get("fecha_venta").toString()).isEqualTo(Fechas.hoy().toString());

        // Con su serie y su código de establecimiento, se emite después desde la venta.
        crearSerie(norte, "BOLETA", "B002");
        exigir(put_("/api/v1/facturacion/sedes/" + norte + "/establecimiento", e.token(),
                Map.of("codigoEstablecimiento", "0001")), 200);
        JsonNode c = exigir(post_(VENTAS + "/" + id + "/comprobante", e.token(), Map.of("tipo", "BOLETA")), 201);
        assertThat(c.path("numeroCompleto").asText()).isEqualTo("B002-1");
        assertThat(c.path("estado").asText()).isEqualTo("PENDIENTE");
        assertThat(porEmitir(id)).isNull();
    }

    @Test
    void sinCuentaActivaLaVentaQuedaPorEmitir() {
        desactivarCuenta();
        String p = producto("POLO", 10, 35, null, 50);
        String cliente = clienteRuc("Ferretería Sur SAC");
        String venta = venderOk(cliente, "FACTURA", p, 1, 35);
        assertThat(comprobanteDeVenta(venta)).isNull();
        Map<String, Object> pe = porEmitir(venta);
        assertThat(pe.get("motivo")).isEqualTo("SIN_CUENTA");
        assertThat(pe.get("tipo")).isEqualTo("FACTURA");
        assertThat(pe.get("cliente_nombre")).isEqualTo("Ferretería Sur SAC");
        // Sin cuenta, la emisión posterior responde 422 SIN_CUENTA.
        Respuesta r = post_(VENTAS + "/" + venta + "/comprobante", e.token(), Map.of("tipo", "FACTURA"));
        assertThat(r.estado()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("SIN_CUENTA");
        // Las reglas valen aunque no haya cuenta: una factura sin RUC no se registra.
        Respuesta sinRuc = vender(null, "FACTURA", List.of(linea(p, 1)), List.of(pago("EFECTIVO", 35)));
        assertThat(sinRuc.codigo()).isEqualTo("CLIENTE_SIN_RUC");
    }

    // ---------- Forma de emisión ----------

    @Test
    void ventaSinComprobanteAPedido() {
        String p = producto("POLO", 10, 35, null, 50);
        // En CADA_VENTA no se puede pedir NINGUNO.
        Respuesta ninguno = vender(null, "NINGUNO", List.of(linea(p, 1)), List.of(pago("EFECTIVO", 35)));
        assertThat(ninguno.estado()).isEqualTo(422);
        assertThat(ninguno.codigo()).isEqualTo("COMPROBANTE_REQUERIDO");

        formaDeEmision("A_PEDIDO", principal);
        String sinPedir = venderOk(null, null, p, 1, 35);
        String conNinguno = venderOk(null, "NINGUNO", p, 1, 35);
        for (String v : List.of(sinPedir, conNinguno)) {
            assertThat(comprobanteDeVenta(v)).isNull();
            assertThat(porEmitir(v)).isNull();
        }
        // Pedirlo en la venta, en A_PEDIDO, lo emite.
        assertThat(comprobanteDeVenta(venderOk(null, "BOLETA", p, 1, 35)).get("serie")).isEqualTo("B001");

        // Y después, desde la venta, dentro del plazo de envío.
        JsonNode c = exigir(post_(VENTAS + "/" + sinPedir + "/comprobante", e.token(), Map.of("tipo", "boleta")), 201);
        assertThat(c.path("tipo").asText()).isEqualTo("BOLETA");
        assertThat(c.path("ventaId").asText()).isEqualTo(sinPedir);
        assertThat(c.path("origen").asText()).isEqualTo("VENTA");
        assertThat(c.path("fechaEmision").asText()).isEqualTo(Fechas.hoy().toString());
        assertThat(post_(VENTAS + "/" + sinPedir + "/comprobante", e.token(), Map.of("tipo", "BOLETA")).codigo())
                .isEqualTo("COMPROBANTE_VIGENTE");
        assertThat(post_(VENTAS + "/" + conNinguno + "/comprobante", e.token(), Map.of("tipo", "OTRO")).estado())
                .isEqualTo(400);

        // Fuera del plazo de envío (3 días por defecto) ya no.
        sql(base(), "UPDATE venta SET fecha_hora = fecha_hora - INTERVAL '5 days' WHERE id = '" + conNinguno + "'");
        Respuesta tarde = post_(VENTAS + "/" + conNinguno + "/comprobante", e.token(), Map.of("tipo", "BOLETA"));
        assertThat(tarde.estado()).isEqualTo(422);
        assertThat(tarde.codigo()).isEqualTo("FUERA_DE_PLAZO");
    }

    // ---------- Módulo inactivo ----------

    @Test
    void sinNingunaCuentaConectadaLaFacturacionNoTocaLasVentas() {
        // El módulo viene en el plan y está activo, pero la empresa nunca conectó una cuenta del proveedor.
        sql(base(), "DELETE FROM cuenta_facturacion");
        String p = producto("CASACA", 100, 425, null, 10);
        // Sin reglas: una boleta de 850.00 sin comprador y una factura sin RUC se registran.
        String grande = exigir(vender(null, null, List.of(linea(p, 2)), List.of(pago("EFECTIVO", 850))), 201)
                .path("id").asText();
        String factura = exigir(vender(null, "FACTURA", List.of(linea(p, 1)), List.of(pago("EFECTIVO", 425))), 201)
                .path("id").asText();
        // Sin comprobante ni ventas por emitir (y por eso sin avisos).
        for (String venta : List.of(grande, factura)) {
            assertThat(comprobanteDeVenta(venta)).isNull();
            assertThat(porEmitir(venta)).isNull();
        }
        assertThat(filas(base(), "SELECT venta_id FROM venta_por_emitir")).isEmpty();
    }

    @Test
    void moduloInactivo() {
        String p = producto("POLO", 10, 35, null, 50);
        desactivarFacturacion();
        String venta = venderOk(clienteRuc("Ferretería Sur SAC"), "FACTURA", p, 1, 35);
        assertThat(comprobanteDeVenta(venta)).isNull();
        assertThat(porEmitir(venta)).isNull();
        Respuesta r = post_(COMPROBANTES, e.token(), Map.of("tipo", "BOLETA"));
        assertThat(r.estado()).isEqualTo(403);
        assertThat(r.codigo()).isEqualTo("MODULO_SIN_ACCESO");
        assertThat(post_(VENTAS + "/" + venta + "/comprobante", e.token(), Map.of("tipo", "BOLETA")).codigo())
                .isEqualTo("MODULO_SIN_ACCESO");
    }

    // ---------- Importes ----------

    @Test
    void ventaConGravadoYExonerado() {
        unidad("KG", "Kilo", "KGM");
        String gaseosa = productoAfecto("GASEOSA", bd("5.90"), "GRAVADO", "UND");
        String arroz = productoAfecto("ARROZ", bd("4.20"), "EXONERADO", "KG");
        String venta = exigir(vender(null, null, List.of(linea(gaseosa, 1), linea(arroz, 1)),
                List.of(pago("EFECTIVO", bd("10.10")))), 201).path("id").asText();
        Map<String, Object> c = comprobanteDeVenta(venta);
        assertThat(dec(c.get("gravadas"))).isEqualByComparingTo("5.00");
        assertThat(dec(c.get("igv"))).isEqualByComparingTo("0.90");
        assertThat(dec(c.get("exoneradas"))).isEqualByComparingTo("4.20");
        assertThat(dec(c.get("inafectas"))).isEqualByComparingTo("0");
        assertThat(dec(c.get("total"))).isEqualByComparingTo("10.10");
        List<Map<String, Object>> ls = new ArrayList<>(lineasDe(c.get("id")));
        ls.sort(java.util.Comparator.comparing(l -> String.valueOf(l.get("codigo"))));
        ls = List.of(ls.get(1), ls.get(0));
        assertThat(ls).hasSize(2);
        assertThat(ls.get(0).get("afectacion")).isEqualTo("GRAVADO");
        assertThat(ls.get(0).get("codigo_afectacion")).isEqualTo("10");
        assertThat(ls.get(0).get("unidad_sunat")).isEqualTo("NIU");
        assertThat(ls.get(0).get("codigo")).isEqualTo("GASEOSA");
        assertThat(ls.get(0).get("producto_id").toString()).isEqualTo(gaseosa);
        assertThat(ls.get(0).get("venta_linea_id")).isNotNull();
        assertThat(dec(ls.get(0).get("valor_venta"))).isEqualByComparingTo("5.00");
        assertThat(dec(ls.get(0).get("igv"))).isEqualByComparingTo("0.90");
        assertThat(ls.get(1).get("afectacion")).isEqualTo("EXONERADO");
        assertThat(ls.get(1).get("codigo_afectacion")).isEqualTo("20");
        assertThat(ls.get(1).get("unidad_sunat")).isEqualTo("KGM");
        assertThat(dec(ls.get(1).get("igv"))).isEqualByComparingTo("0");
        // La tasa se toma al emitir y se guarda: cambiarla no altera lo emitido.
        exigir(put_("/api/v1/parametros/TASA_IGV", e.token(), Map.of("valor", "0.10")), 200);
        String otra = exigir(vender(null, null, List.of(linea(gaseosa, 1)), List.of(pago("EFECTIVO", bd("5.90")))), 201)
                .path("id").asText();
        assertThat(dec(comprobanteDeVenta(otra).get("tasa_igv"))).isEqualByComparingTo("0.10");
        assertThat(dec(comprobanteDeVenta(otra).get("igv"))).isEqualByComparingTo("0.54");
        assertThat(dec(comprobante(c.get("id")).get("tasa_igv"))).isEqualByComparingTo("0.18");
    }

    @Test
    void cuponRepartido() {
        String a = producto("CAMISA", 10, 60, null, 10);
        String b = producto("CORREA", 10, 40, null, 10);
        crearCupon("DIEZ", "MONTO", 10, Map.of());
        Map<String, Object> v = solicitudVenta(null, null, List.of(linea(a, 1), linea(b, 1)),
                List.of(pago("EFECTIVO", 90)));
        v.put("cupon", "DIEZ");
        JsonNode venta = exigir(post_(VENTAS, e.token(), v), 201);
        assertThat(venta.path("total").decimalValue()).isEqualByComparingTo("90");
        Map<String, Object> c = comprobanteDeVenta(venta.path("id").asText());
        assertThat(dec(c.get("total"))).isEqualByComparingTo("90.00");
        List<Map<String, Object>> ls = lineasDe(c.get("id"));
        assertThat(ls).extracting(l -> dec(l.get("importe")).setScale(2))
                .containsExactlyInAnyOrder(new BigDecimal("54.00"), new BigDecimal("36.00"));
        assertThat(dec(c.get("gravadas")).add(dec(c.get("igv")))).isEqualByComparingTo("90.00");
    }

    @Test
    void redondeo() {
        String a = producto("A1", 1, bd("3.33"), null, 10);
        String b = producto("A2", 1, bd("3.33"), null, 10);
        String d = producto("A3", 1, bd("3.33"), null, 10);
        JsonNode venta = exigir(vender(null, null, List.of(linea(a, 1), linea(b, 1), linea(d, 1)),
                List.of(pago("EFECTIVO", bd("9.99")))), 201);
        Map<String, Object> c = comprobanteDeVenta(venta.path("id").asText());
        assertThat(dec(c.get("total"))).isEqualByComparingTo("9.99")
                .isEqualByComparingTo(venta.path("total").decimalValue());
        assertThat(dec(c.get("gravadas")).add(dec(c.get("igv")))).isEqualByComparingTo("9.99");
        BigDecimal suma = BigDecimal.ZERO;
        for (Map<String, Object> l : lineasDe(c.get("id"))) {
            suma = suma.add(dec(l.get("valor_venta"))).add(dec(l.get("igv")));
        }
        assertThat(suma).isEqualByComparingTo("9.99");
    }

    @Test
    void facturaConParteACuenta() {
        String p = producto("TERNO", 100, 500, null, 10);
        String cliente = clienteRuc("Ferretería Sur SAC");
        String venta = exigir(vender(cliente, "FACTURA", List.of(linea(p, 1)),
                List.of(pago("EFECTIVO", 200), pago("A_CUENTA", 300))), 201).path("id").asText();
        Object vencimiento = filas(base(), "SELECT vencimiento FROM cuenta_cobrar WHERE venta_id = '" + venta + "'")
                .get(0).get("vencimiento");
        Map<String, Object> c = comprobanteDeVenta(venta);
        assertThat(c.get("forma_pago")).isEqualTo("CREDITO");
        assertThat(dec(c.get("monto_pendiente"))).isEqualByComparingTo("300");
        assertThat(dec(c.get("total"))).isEqualByComparingTo("500");
        List<Map<String, Object>> cuotas = cuotasDe(c.get("id"));
        assertThat(cuotas).hasSize(1);
        assertThat(cuotas.get(0).get("numero")).isEqualTo(1);
        assertThat(dec(cuotas.get(0).get("monto"))).isEqualByComparingTo("300");
        assertThat(cuotas.get(0).get("vencimiento")).isEqualTo(vencimiento);
        // Todo pagado en el acto: contado y sin cuotas; una boleta con parte a cuenta también es al contado.
        String contado = venderOk(cliente, "FACTURA", p, 1, 500);
        assertThat(comprobanteDeVenta(contado).get("forma_pago")).isEqualTo("CONTADO");
        assertThat(cuotasDe(comprobanteDeVenta(contado).get("id"))).isEmpty();
        String boleta = exigir(vender(cliente, "BOLETA", List.of(linea(p, 1)),
                List.of(pago("EFECTIVO", 200), pago("A_CUENTA", 300))), 201).path("id").asText();
        assertThat(comprobanteDeVenta(boleta).get("forma_pago")).isEqualTo("CONTADO");
    }

    @Test
    void ventaPorKilos() {
        unidad("KG", "Kilo", "KGM");
        String arroz = productoAfecto("ARROZ", bd("4.20"), "EXONERADO", "KG");
        String venta = exigir(vender(null, null, List.of(linea(arroz, bd("1.5"))), List.of(pago("EFECTIVO", bd("6.30")))), 201)
                .path("id").asText();
        Map<String, Object> l = lineasDe(comprobanteDeVenta(venta).get("id")).get(0);
        assertThat(l.get("unidad_sunat")).isEqualTo("KGM");
        assertThat(dec(l.get("cantidad"))).isEqualByComparingTo("1.5");
        assertThat(dec(l.get("importe"))).isEqualByComparingTo("6.30");
        assertThat(dec(l.get("precio_unitario"))).isEqualByComparingTo("4.20");
    }
}
