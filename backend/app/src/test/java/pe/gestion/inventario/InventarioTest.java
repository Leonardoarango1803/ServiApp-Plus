package pe.gestion.inventario;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.soporte.PruebaIntegracion;

/** Tareas 9.3 y 10.x: escenarios de movimientos de inventario y consultas de stock. */
class InventarioTest extends PruebaIntegracion {

    EmpresaPrueba e;
    String tienda;
    String alm01;

    @BeforeEach
    void preparar() {
        e = nuevaEmpresa();
        tienda = get_("/api/v1/almacenes", e.token()).cuerpo().get(0).path("id").asText();
        alm01 = post_("/api/v1/almacenes", e.token(),
                Map.of("codigo", "ALM-01", "nombre", "Almacén 1", "tipo", "PRINCIPAL")).texto("id");
    }

    private String producto(String codigo, Object costo, Object precio, Object stockMinimo) {
        Map<String, Object> p = new HashMap<>(Map.of("codigo", codigo, "nombre", "Producto " + codigo, "unidad", "UND",
                "costo", costo, "precio", precio, "stockMinimo", stockMinimo));
        return post_("/api/v1/productos", e.token(), p).texto("id");
    }

    private Map<String, Object> linea(String producto, Object cantidad, Object costo) {
        Map<String, Object> l = new HashMap<>();
        l.put("productoId", producto);
        l.put("cantidad", cantidad);
        if (costo != null) l.put("costoUnitario", costo);
        return l;
    }

    private Respuesta ingreso(String almacen, String ubicacion, Map<String, Object> linea) {
        Map<String, Object> s = new HashMap<>(Map.of("almacenId", almacen, "motivo", "COMPRA", "lineas", List.of(linea)));
        if (ubicacion != null) s.put("ubicacionId", ubicacion);
        return post_("/api/v1/inventario/ingresos", e.token(), s);
    }

    private Respuesta salida(String almacen, String producto, Object cantidad) {
        return post_("/api/v1/inventario/salidas", e.token(),
                Map.of("almacenId", almacen, "motivo", "MERMA", "lineas", List.of(linea(producto, cantidad, null))));
    }

    private JsonNode stock(String producto) {
        return get_("/api/v1/inventario/productos/" + producto + "/stock", e.token()).cuerpo();
    }

    private String ubicacion(String almacen, String padre, String codigo, String nombre) {
        Map<String, Object> s = new HashMap<>(Map.of("codigo", codigo, "nombre", nombre));
        if (padre != null) s.put("padreId", padre);
        return post_("/api/v1/almacenes/" + almacen + "/ubicaciones", e.token(), s).texto("id");
    }

    @Test
    void ingresoPorCompraAumentaStockYRegistraKardex() {
        String p = producto("P-1", 0, 30, 0);
        Respuesta r = ingreso(alm01, null, linea(p, 100, 18.00));
        assertThat(r.estado()).isEqualTo(201);
        assertThat(stock(p).path("total").decimalValue()).isEqualByComparingTo("100");
        JsonNode kardex = get_("/api/v1/inventario/productos/" + p + "/kardex?almacenId=" + alm01, e.token()).cuerpo();
        assertThat(kardex).hasSize(1);
        assertThat(kardex.get(0).path("tipo").asText()).isEqualTo("INGRESO");
        assertThat(kardex.get(0).path("saldo").decimalValue()).isEqualByComparingTo("100");
        assertThat(kardex.get(0).path("costoUnitario").decimalValue()).isEqualByComparingTo("18");
    }

    @Test
    void salidaSinStockSuficienteSeRechazaYConParametroSePermite() {
        String p = producto("P-2", 0, 5, 0);
        ingreso(tienda, null, linea(p, 4, 1));
        Respuesta r = salida(tienda, p, 10);
        assertThat(r.estado()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("STOCK_INSUFICIENTE");
        assertThat(r.cuerpo().path("disponible").decimalValue()).isEqualByComparingTo("4");

        put_("/api/v1/parametros/PERMITIR_STOCK_NEGATIVO", e.token(), Map.of("valor", "true"));
        assertThat(salida(tienda, p, 10).estado()).isEqualTo(201);
        assertThat(stock(p).path("total").decimalValue()).isEqualByComparingTo("-6");
    }

    @Test
    void reposicionDeTiendaDesdeEstante() {
        String p = producto("P-3", 0, 5, 0);
        String zona = ubicacion(alm01, null, "B", "Zona B");
        String estante = ubicacion(alm01, zona, "E4", "Estante 4");
        ingreso(alm01, estante, linea(p, 50, 2));

        Respuesta t = post_("/api/v1/inventario/transferencias", e.token(), Map.of(
                "origenAlmacenId", alm01, "origenUbicacionId", estante, "destinoAlmacenId", tienda,
                "lineas", List.of(linea(p, 20, null))));
        assertThat(t.estado()).isEqualTo(201);
        JsonNode detalle = stock(p).path("detalle");
        assertThat(detalle).hasSize(2);
        for (JsonNode d : detalle) {
            if (d.path("almacenId").asText().equals(tienda)) {
                assertThat(d.path("cantidad").decimalValue()).isEqualByComparingTo("20");
            } else {
                assertThat(d.path("cantidad").decimalValue()).isEqualByComparingTo("30");
                assertThat(d.path("ubicacion").asText()).isEqualTo("Zona B, Estante 4");
            }
        }
        assertThat(get_("/api/v1/inventario/productos/" + p + "/kardex?almacenId=" + tienda, e.token()).cuerpo()).hasSize(1);
        assertThat(get_("/api/v1/inventario/productos/" + p + "/kardex?almacenId=" + alm01, e.token()).cuerpo()).hasSize(2);
    }

    @Test
    void ajustePorConteo() {
        String p = producto("P-4", 0, 5, 0);
        ingreso(tienda, null, linea(p, 50, 1));
        Respuesta a = post_("/api/v1/inventario/ajustes", e.token(), Map.of("almacenId", tienda, "motivo", "CONTEO",
                "observacion", "Inventario mensual", "conteos", List.of(Map.of("productoId", p, "cantidadContada", 47))));
        assertThat(a.estado()).isEqualTo(201);
        JsonNode l = a.cuerpo().path("lineas").get(0);
        assertThat(l.path("cantidad").decimalValue()).isEqualByComparingTo("-3");
        assertThat(l.path("cantidadContada").decimalValue()).isEqualByComparingTo("47");
        assertThat(l.path("cantidadSistema").decimalValue()).isEqualByComparingTo("50");
        assertThat(stock(p).path("total").decimalValue()).isEqualByComparingTo("47");
    }

    @Test
    void reversionDeIngresoCreaMovimientoInversoYDejaIntactoElOriginal() {
        String p = producto("P-5", 0, 5, 0);
        Respuesta ing = ingreso(tienda, null, linea(p, 100, 2));
        Respuesta rev = post_("/api/v1/inventario/movimientos/" + ing.id() + "/reversion", e.token(),
                Map.of("observacion", "Error de digitación"));
        assertThat(rev.estado()).isEqualTo(201);
        assertThat(rev.texto("revierteA")).isEqualTo(ing.id().toString());
        assertThat(rev.cuerpo().path("lineas").get(0).path("cantidad").decimalValue()).isEqualByComparingTo("-100");
        assertThat(stock(p).path("total").decimalValue()).isEqualByComparingTo("0");

        JsonNode original = get_("/api/v1/inventario/movimientos/" + ing.id(), e.token()).cuerpo();
        assertThat(original.path("lineas").get(0).path("cantidad").decimalValue()).isEqualByComparingTo("100");
        assertThat(original.path("revertido").asBoolean()).isTrue();
        assertThat(post_("/api/v1/inventario/movimientos/" + ing.id() + "/reversion", e.token(), Map.of()).estado())
                .isEqualTo(409);
        // El kárdex no admite modificaciones directas.
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> sql(baseDe(e.id()), "DELETE FROM kardex"));
    }

    @Test
    void costoPromedioTrasDosCompras() {
        String p = producto("P-6", 0, 30, 0);
        ingreso(tienda, null, linea(p, 10, 10.00));
        ingreso(alm01, null, linea(p, 10, 20.00));
        assertThat(get_("/api/v1/productos/" + p, e.token()).decimal("costo")).isEqualByComparingTo("15.00");
    }

    @Test
    void ingresoPorPresentacionSeConvierteAUnidadBase() {
        String p = producto("P-7", 0, 1, 0);
        String caja = post_("/api/v1/productos/" + p + "/presentaciones", e.token(),
                Map.of("nombre", "Caja", "factor", 12)).texto("id");
        Map<String, Object> l = linea(p, 2, 24);
        l.put("presentacionId", caja);
        ingreso(tienda, null, l);
        assertThat(stock(p).path("total").decimalValue()).isEqualByComparingTo("24");
        assertThat(get_("/api/v1/productos/" + p, e.token()).decimal("costo")).isEqualByComparingTo("2");
    }

    @Test
    void productoDesactivadoNoAdmiteIngresosPeroConservaHistorial() {
        String p = producto("P-8", 0, 1, 0);
        ingreso(tienda, null, linea(p, 5, 1));
        patch_("/api/v1/productos/" + p + "/estado", e.token(), Map.of("activo", false));
        Respuesta r = ingreso(tienda, null, linea(p, 5, 1));
        assertThat(r.estado()).isEqualTo(422);
        assertThat(get_("/api/v1/inventario/productos/" + p + "/kardex", e.token()).cuerpo()).hasSize(1);
    }

    @Test
    void csvConErroresNoConfirmaYReportaLinea() throws Exception {
        String p = producto("CSV-1", 0, 1, 0);
        StringBuilder csv = new StringBuilder();
        for (int i = 1; i <= 200; i++) {
            csv.append(i == 37 ? "NO-EXISTE" : "CSV-1").append(",1,2.50\n");
        }
        MockMultipartFile archivo = new MockMultipartFile("archivo", "compra.csv", "text/csv",
                csv.toString().getBytes(StandardCharsets.UTF_8));
        Respuesta r = ejecutar(multipart("/api/v1/inventario/ingresos/csv").file(archivo).param("almacenId", tienda),
                e.token(), null);
        assertThat(r.estado()).isEqualTo(422);
        JsonNode errores = r.cuerpo().path("errores");
        assertThat(errores).hasSize(1);
        assertThat(errores.get(0).path("linea").asInt()).isEqualTo(37);
        assertThat(errores.get(0).path("mensaje").asText()).contains("NO-EXISTE");
        assertThat(stock(p).path("total").decimalValue()).isEqualByComparingTo("0");

        MockMultipartFile valido = new MockMultipartFile("archivo", "compra.csv", "text/csv",
                "codigo;cantidad;costo\nCSV-1;3;2.50\n".getBytes(StandardCharsets.UTF_8));
        Respuesta ok = ejecutar(multipart("/api/v1/inventario/ingresos/csv").file(valido).param("almacenId", tienda),
                e.token(), null);
        assertThat(ok.estado()).isEqualTo(201);
        assertThat(stock(p).path("total").decimalValue()).isEqualByComparingTo("3");
    }

    @Test
    void reenvioDelMismoLoteConLaMismaClave() {
        String p = producto("LOTE-1", 0, 1, 0);
        producto("LOTE-2", 0, 1, 0);
        Map<String, Object> lote = Map.of("almacenId", tienda, "motivo", "COMPRA", "lineas", List.of(
                Map.of("codigo", "LOTE-1", "cantidad", 10, "costoUnitario", 1),
                Map.of("codigo", "LOTE-2", "cantidad", 5)));
        String clave = UUID.randomUUID().toString();
        Respuesta r1 = ejecutar(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post("/api/v1/inventario/ingresos/masivo").header("Idempotency-Key", clave), e.token(), lote);
        Respuesta r2 = ejecutar(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post("/api/v1/inventario/ingresos/masivo").header("Idempotency-Key", clave), e.token(), lote);
        assertThat(r1.estado()).isEqualTo(201);
        assertThat(r2.estado()).isEqualTo(200);
        assertThat(r2.id()).isEqualTo(r1.id());
        assertThat(stock(p).path("total").decimalValue()).isEqualByComparingTo("10");
    }

    @Test
    void productoAgotadoEnTiendaIndicaDondeHay() {
        String p = producto("LOC-1", 0, 1, 0);
        String zona = ubicacion(alm01, null, "B", "Zona B");
        String estante = ubicacion(alm01, zona, "E4", "Estante 4");
        String nivel = ubicacion(alm01, estante, "N2", "Nivel 2");
        ingreso(alm01, nivel, linea(p, 30, 1));
        JsonNode d = get_("/api/v1/inventario/productos/" + p + "/disponibilidad", e.token()).cuerpo();
        assertThat(d.path("hayEnTienda").asBoolean()).isFalse();
        assertThat(d.path("mensaje").asText())
                .isEqualTo("No hay en tienda; hay 30 unidades en ALM-01, Zona B, Estante 4, Nivel 2");
    }

    @Test
    void productoBajoMinimo() {
        String p = producto("MIN-1", 0, 1, 20);
        ingreso(tienda, null, linea(p, 15, 1));
        JsonNode lista = get_("/api/v1/inventario/bajo-minimo", e.token()).cuerpo();
        JsonNode item = null;
        for (JsonNode x : lista) if (x.path("codigo").asText().equals("MIN-1")) item = x;
        assertThat(item).isNotNull();
        assertThat(item.path("faltante").decimalValue()).isEqualByComparingTo("5");
    }

    @Test
    void salidasConcurrentesNoDejanSaldosInconsistentes() throws Exception {
        String p = producto("CONC-1", 0, 1, 0);
        ingreso(tienda, null, linea(p, 30, 1));
        ExecutorService hilos = Executors.newFixedThreadPool(8);
        List<Callable<Integer>> tareas = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            tareas.add(() -> salida(tienda, p, 5).estado());
        }
        List<Integer> estados = new ArrayList<>();
        for (Future<Integer> f : hilos.invokeAll(tareas)) estados.add(f.get());
        hilos.shutdown();
        assertThat(estados.stream().filter(s -> s == 201).count()).isEqualTo(6);
        assertThat(estados.stream().filter(s -> s == 422).count()).isEqualTo(6);
        assertThat(stock(p).path("total").decimalValue()).isEqualByComparingTo("0");
        JsonNode kardex = get_("/api/v1/inventario/productos/" + p + "/kardex", e.token()).cuerpo();
        assertThat(kardex.get(kardex.size() - 1).path("saldo").decimalValue()).isEqualByComparingTo("0");
    }

    /** Cambio crear-productos-sin-precio: el primer costo conocido vale para todo el stock. */
    @Test
    void elPrimerCostoValeParaTodoElStock() {
        String p = producto("P-SIN-COSTO", 0, 30, 0);
        ingreso(tienda, null, linea(p, 10, null));
        assertThat(costo(p)).isEqualByComparingTo("0");
        Respuesta conCosto = ingreso(tienda, null, linea(p, 5, 20));
        assertThat(costo(p)).isEqualByComparingTo("20");

        assertThat(post_("/api/v1/inventario/movimientos/" + conCosto.id() + "/reversion", e.token(), Map.of())
                .estado()).isEqualTo(201);
        assertThat(costo(p)).isEqualByComparingTo("20");
        // Con costo conocido se sigue promediando
        ingreso(tienda, null, linea(p, 10, 10));
        assertThat(costo(p)).isEqualByComparingTo("15");
    }

    @Test
    void revertirUnIngresoSinCostoNoInflaElPromedio() {
        String p = producto("P-A", 0, 30, 0);
        Respuesta sinCosto = ingreso(tienda, null, linea(p, 10, null));
        ingreso(tienda, null, linea(p, 5, 20));
        revertir(sinCosto);
        assertThat(costo(p)).isEqualByComparingTo("20");

        // Las dos líneas en un mismo ingreso
        String q = producto("P-B", 0, 30, 0);
        Respuesta juntas = post_("/api/v1/inventario/ingresos", e.token(), Map.of("almacenId", tienda, "motivo",
                "COMPRA", "lineas", List.of(linea(q, 10, null), linea(q, 5, 20))));
        assertThat(costo(q)).isEqualByComparingTo("20");
        revertir(juntas);
        assertThat(costo(q)).isEqualByComparingTo("20");
        assertThat(stock(q).path("total").decimalValue()).isEqualByComparingTo("0");

        // Lo que entró gratis con el costo ya conocido sí bajó el promedio, y revertirlo lo devuelve
        String r = producto("P-C", 0, 30, 0);
        ingreso(tienda, null, linea(r, 10, 20));
        Respuesta gratis = ingreso(tienda, null, linea(r, 10, 0));
        assertThat(costo(r)).isEqualByComparingTo("10");
        revertir(gratis);
        assertThat(costo(r)).isEqualByComparingTo("20");
    }

    private void revertir(Respuesta ingreso) {
        assertThat(post_("/api/v1/inventario/movimientos/" + ingreso.id() + "/reversion", e.token(), Map.of())
                .estado()).isEqualTo(201);
    }

    private java.math.BigDecimal costo(String producto) {
        return get_("/api/v1/productos/" + producto, e.token()).cuerpo().path("costo").decimalValue();
    }
}
