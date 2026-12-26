package pe.gestion.caja;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.finanzas.PruebaFinanzas;

/** Cambio no-mover-dinero-en-caja-cerrada (issue #51): operaciones que coinciden con el cierre de su caja. */
class CierreSimultaneoTest extends PruebaFinanzas {

    private static final String VENTAS = "/api/v1/ventas";
    private static final String COBROS = "/api/v1/cuentas-por-cobrar/cobros";

    private String uni;
    private String sesion;

    @BeforeEach
    void prepararCaja() {
        uni = producto("UNI", 1, 1000);   // precio 1: la cantidad es el total
        sesion = abrirOk(e.token(), caja("CAJA-1"), 100);
    }

    private Supplier<Respuesta> vender(int cantidad, String medio, String cliente) {
        Map<String, Object> v = new HashMap<>(Map.of("lineas", List.of(Map.of("productoId", uni, "cantidad", cantidad)),
                "pagos", List.of(pago(medio, cantidad))));
        if (cliente != null) v.put("clienteId", cliente);
        return () -> post_(VENTAS, e.token(), v);
    }

    private Supplier<Respuesta> cerrar(int contado) {
        return () -> cerrar(e.token(), sesion, Map.of("contado", contado));
    }

    private BigDecimal cifra(String consulta) {
        return new BigDecimal(filas(baseDe(e.id()), "SELECT (" + consulta + ") AS n").get(0).get("n").toString());
    }

    /** Ventas, stock, deuda, dinero en cuentas y compras: lo que una operación rechazada no debe tocar. */
    private List<BigDecimal> estado() {
        return List.of(cifra("SELECT count(*) FROM venta"), cifra("SELECT count(*) FROM venta WHERE estado = 'CONFIRMADA'"),
                cifra("SELECT count(*) FROM venta_devolucion"), cifra("SELECT sum(cantidad) FROM stock"),
                cifra("SELECT coalesce(sum(saldo), 0) FROM cliente"), cifra("SELECT count(*) FROM cobro"),
                cifra("SELECT count(*) FROM compra"), cifra("SELECT coalesce(sum(saldo), 0) FROM cuenta_dinero"),
                cifra("SELECT count(*) FROM caja_movimiento"));
    }

    /** El cierre va primero y la operación espera su turno: se rechaza completa y el arqueo no la cuenta. */
    private void rechazada(int esperado, String codigo, Supplier<Respuesta> operacion) throws Exception {
        List<BigDecimal> antes = estado();
        List<Respuesta> r = aLaVez(fila("caja_sesion", sesion), List.of(), cerrar(esperado), operacion);
        exigir(r.get(0), 200);
        assertThat(r.get(1).estado()).as(r.get(1).cuerpo().toString()).isEqualTo(409);
        assertThat(r.get(1).codigo()).isEqualTo(codigo);
        JsonNode s = sesion(e.token(), sesion);
        assertThat(s.path("estado").asText()).isEqualTo("CERRADA");
        assertThat(d(s.path("esperado"))).isEqualByComparingTo(String.valueOf(esperado));
        assertThat(estado()).usingElementComparator(BigDecimal::compareTo).isEqualTo(antes);
    }

    @Test
    void ventaDuranteElCierre() throws Exception {
        exigir(vender(30, "EFECTIVO", null).get(), 201);
        rechazada(130, "CONFLICTO", vender(50, "EFECTIVO", null));
    }

    @Test
    void anulacionDuranteElCierre() throws Exception {
        String venta = exigir(vender(30, "EFECTIVO", null).get(), 201).path("id").asText();
        rechazada(130, "CONFLICTO", () -> post_(VENTAS + "/" + venta + "/anulacion", e.token(),
                Map.of("motivo", "Error")));
    }

    @Test
    void devolucionDuranteElCierre() throws Exception {
        JsonNode venta = exigir(vender(30, "EFECTIVO", null).get(), 201);
        String linea = venta.path("lineas").get(0).path("id").asText();
        rechazada(130, "CONFLICTO", () -> post_(VENTAS + "/" + venta.path("id").asText() + "/devoluciones", e.token(),
                Map.of("motivo", "Talla", "lineas", List.of(Map.of("lineaId", linea, "cantidad", 10)))));
    }

    @Test
    void cobroDuranteElCierre() throws Exception {
        String rosa = exigir(post_("/api/v1/clientes", e.token(), Map.of("tipoDocumento", "DNI", "numeroDocumento",
                "45678912", "nombre", "Rosa Huamán")), 201).path("id").asText();
        exigir(vender(100, "A_CUENTA", rosa).get(), 201);
        rechazada(100, "CONFLICTO", () -> post_(COBROS, e.token(), Map.of("clienteId", rosa, "medioPago", "EFECTIVO",
                "monto", 40)));
    }

    @Test
    void pagoDeCompraDuranteElCierre() throws Exception {
        rechazada(100, "SESION_CERRADA", () -> comprar(mapa("pagos", List.of(pagoCompra("CAJA", 50)),
                "lineas", List.of(lineaCompra("Polo", 5, 10)))));
    }

    @Test
    void anulacionDeCompraDuranteElCierre() throws Exception {
        String compra = comprarOk(mapa("pagos", List.of(pagoCompra("CAJA", 50)),
                "lineas", List.of(lineaCompra("Polo", 5, 10)))).path("id").asText();
        rechazada(50, "SESION_CERRADA", () -> post_("/api/v1/compras/" + compra + "/anulacion", e.token(),
                Map.of("motivo", "Error")));
    }

    @Test
    void retiroDeUnaCuentaDuranteElCierre() throws Exception {
        String bcp = banco("BCP", 1000, Fechas.hoy().toString());
        rechazada(100, "SESION_CERRADA", () -> post_(CUENTAS + "/retiros", e.token(), Map.of("cuentaId", bcp,
                "monto", 200, "motivo", "Vuelto")));
    }

    @Test
    void ventaQueLlegoAntesDelCierre() throws Exception {
        exigir(vender(30, "EFECTIVO", null).get(), 201);
        List<Respuesta> r = aLaVez(fila("caja_sesion", sesion), List.of(), vender(50, "EFECTIVO", null), cerrar(180));
        exigir(r.get(0), 201);
        assertThat(d(exigir(r.get(1), 200).path("esperado"))).isEqualByComparingTo("180");
    }
}
