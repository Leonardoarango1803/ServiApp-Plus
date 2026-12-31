package pe.gestion.ventas;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.plataforma.empresas.MigradorEmpresas;
import pe.gestion.precios.PruebaPrecios;

/** Cambio permisos-ventas-y-aviso-deuda: descuento a mano con permiso propio y anulación de cobros. */
class PermisosVentasTest extends PruebaPrecios {

    private static final String COBROS = "/api/v1/cuentas-por-cobrar/cobros";

    @Autowired
    MigradorEmpresas migrador;

    String prenda;

    @BeforeEach
    void prepararPrenda() {
        prenda = producto("PRENDA", 10, 50, null, 100);
    }

    private String vendedor(String nombre, String... extra) {
        Set<String> permisos = new java.util.HashSet<>(Set.of("VENTAS:VER", "VENTAS:CREAR", "CAJA:VER", "CAJA:OPERAR"));
        permisos.addAll(List.of(extra));
        return usuario(nombre, permisos);
    }

    /** Ventas, pagos, salidas de stock y movimientos de caja guardados. */
    private String registrado() {
        return filas(baseDe(e.id()), "SELECT (SELECT count(*) FROM venta) || '-' || (SELECT count(*) FROM venta_pago) "
                + "|| '-' || (SELECT count(*) FROM movimiento) || '-' "
                + "|| (SELECT count(*) FROM caja_movimiento)").toString();
    }

    private void rechazada(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(403);
        assertThat(r.codigo()).isEqualTo("ACCESO_DENEGADO");
    }

    // ---------- Descuento a mano ----------

    @Test
    void sinElPermisoNoSeDescuentaNiSeBajaElPrecio() {
        String cajero = vendedor("Cajero");
        abrirOk(cajero, caja("CAJA-1"), 0);
        String antes = registrado();

        Respuesta r = post_(VENTAS, cajero, venta(List.of(linea(prenda, 1, "descuento", 5)), null, 45));
        rechazada(r);
        assertThat(r.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("lineas[0].descuento");

        r = post_(VENTAS, cajero, venta(List.of(linea(prenda, 1), linea(prenda, 1, "precioUnitario", 45)), null, 95));
        rechazada(r);
        assertThat(r.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("lineas[1].precioUnitario");

        // Subir el precio y descontar la diferencia también es un descuento
        rechazada(post_(VENTAS, cajero, venta(List.of(linea(prenda, 1, "precioUnitario", 60, "descuento", 10)), null, 50)));
        rechazada(post_(VENTAS + "/calculo", cajero, venta(List.of(linea(prenda, 1, "descuento", 5)), null, null)));
        rechazada(post_(VENTAS + "/calculo", cajero,
                venta(List.of(linea(prenda, 1, "precioUnitario", new BigDecimal("49.999"))), null, null)));
        assertThat(registrado()).isEqualTo(antes);
    }

    @Test
    void precioIgualOMayorYDescuentoCeroNoPidenElPermiso() {
        String cajero = vendedor("Cajero");
        exigir(post_(VENTAS, cajero, venta(List.of(linea(prenda, 1, "precioUnitario", 50, "descuento", 0)), null, 50)), 201);
        exigir(post_(VENTAS, cajero, venta(List.of(linea(prenda, 1, "precioUnitario", 55)), null, 55)), 201);
    }

    @Test
    void seComparaConElPrecioPropioDeLaSede() {
        String ropa = categoria("Ropa", null);
        String polo = producto("POLO", 10, 40, ropa, 20);
        String sede = get_("/api/v1/sedes", e.token()).cuerpo().get(0).path("id").asText();
        exigir(post_(PRECIOS + "/lotes", e.token(), Map.of("categoriaId", ropa, "modo", "PORCENTAJE",
                "porcentaje", 10, "sedeId", sede, "motivo", "Temporada")), 201);
        String cajero = vendedor("Cajero");
        // 40 es el precio del catálogo, pero en la sede vale 44
        rechazada(post_(VENTAS, cajero, venta(List.of(linea(polo, 1, "precioUnitario", 40)), null, 40)));
        exigir(post_(VENTAS, cajero, venta(List.of(linea(polo, 1, "precioUnitario", 44)), null, 44)), 201);
    }

    @Test
    void promocionYDescuentoDePersonalNoPidenElPermiso() {
        assertThat(put_("/api/v1/parametros/DESCUENTO_PERSONAL", e.token(), Map.of("valor", "20")).estado())
                .isEqualTo(200);
        String polo = producto("POLO", 10, 40, categoria("Ropa", null), 20);
        crearPromocion("Liquidación", "DESCUENTO", Map.of("porcentaje", 50, "productos", List.of(polo)));
        crearCupon("HOLA", "MONTO", 5, Map.of());
        String companera = empleado("Melany", "45000001");

        Map<String, Object> v = new HashMap<>(venta(List.of(linea(polo, 1), linea(prenda, 1)), "HOLA", 55));
        v.put("empleadoId", companera);
        v.put("aplicarDescuentoPersonal", true);
        JsonNode r = exigir(post_(VENTAS, vendedor("Cajero"), v), 201);
        assertThat(r.path("lineas").findValuesAsText("origenDescuento")).containsExactlyInAnyOrder("PROMOCION", "PERSONAL");
        assertThat(d(r.path("total"))).isEqualByComparingTo("55");
    }

    @Test
    void conElPermisoSeDescuenta() {
        String encargada = vendedor("Encargada", "VENTAS:DESCONTAR");
        assertThat(d(exigir(post_(VENTAS, encargada, venta(List.of(linea(prenda, 1, "descuento", 5)), null, 45)), 201)
                .path("total"))).isEqualByComparingTo("45");
        assertThat(d(exigir(post_(VENTAS, encargada, venta(List.of(linea(prenda, 1, "precioUnitario", 45)), null, 45)),
                201).path("total"))).isEqualByComparingTo("45");
    }

    @Test
    void elAdministradorRecibeElPermisoYLosDemasRolesNo() {
        assertThat(permisos(e.token())).contains("VENTAS:DESCONTAR");
        vendedor("Encargada", "VENTAS:ANULAR");
        String base = baseDe(e.id());
        // Una empresa anterior al cambio: nadie tiene el permiso
        sql(base, "DELETE FROM rol_permiso WHERE permiso = 'VENTAS:DESCONTAR'");
        migrador.migrar(e.id(), base);
        assertThat(permisos(tokenEmpresa(e.adminCorreo(), CLAVE, e.id()))).contains("VENTAS:DESCONTAR");
        assertThat(filas(base, "SELECT rol_id FROM rol_permiso WHERE permiso = 'VENTAS:DESCONTAR'")).hasSize(1);
    }

    private String permisos(String token) {
        return get_("/api/v1/auth/sesiones/actual", token).cuerpo().path("permisos").toString();
    }

    // ---------- Anulación de cobros ----------

    /** Cliente que debe 50 por una venta a cuenta. */
    private String deudor() {
        String cliente = exigir(post_("/api/v1/clientes", e.token(), Map.of("tipoDocumento", "DNI",
                "numeroDocumento", "41000001", "nombre", "Clienta")), 201).path("id").asText();
        exigir(post_(VENTAS, e.token(), Map.of("clienteId", cliente, "lineas", List.of(linea(prenda, 1)),
                "pagos", List.of(pago("A_CUENTA", 50)))), 201);
        return cliente;
    }

    private String cobrar(String token, String cliente) {
        return exigir(post_(COBROS, token, Map.of("clienteId", cliente, "medioPago", "EFECTIVO", "monto", 40)), 201)
                .path("id").asText();
    }

    private BigDecimal saldo(String cliente) {
        return d(get_("/api/v1/clientes/" + cliente, e.token()).cuerpo().path("saldo"));
    }

    private BigDecimal esperado(String sesion) {
        return d(sesion(e.token(), sesion).path("esperado"));
    }

    @Test
    void cobrarNoBastaParaAnularUnCobro() {
        String cajero = vendedor("Cajero", "VENTAS:COBRAR");
        String sesion = abrirOk(cajero, caja("CAJA-1"), 100);
        String cliente = deudor();
        String cobro = cobrar(cajero, cliente);

        Respuesta r = post_(COBROS + "/" + cobro + "/anulacion", cajero, Map.of("motivo", "Error"));
        assertThat(r.estado()).isEqualTo(403);
        assertThat(get_(COBROS + "/" + cobro, e.token()).texto("estado")).isEqualTo("VIGENTE");
        assertThat(saldo(cliente)).isEqualByComparingTo("10");
        assertThat(esperado(sesion)).isEqualByComparingTo("140");
    }

    @Test
    void elEfectivoSaleDeLaSesionDondeEntro() {
        String cajero = vendedor("Cajero", "VENTAS:COBRAR");
        String encargada = vendedor("Encargada", "VENTAS:ANULAR");
        String delCajero = abrirOk(cajero, caja("CAJA-1"), 100);
        String otraCaja = caja("CAJA-2");
        String deLaEncargada = abrirOk(encargada, otraCaja, 100);
        String cliente = deudor();
        String cobro = cobrar(cajero, cliente);

        exigir(post_(COBROS + "/" + cobro + "/anulacion", encargada, Map.of("motivo", "Error", "cajaId", otraCaja)), 200);
        assertThat(saldo(cliente)).isEqualByComparingTo("50");
        assertThat(esperado(delCajero)).isEqualByComparingTo("100");
        assertThat(sesion(e.token(), delCajero).path("movimientos").findValuesAsText("origen"))
                .contains("COBRO", "ANULACION_COBRO");
        assertThat(sesion(e.token(), deLaEncargada).path("movimientos")).isEmpty();
    }

    @Test
    void sinCajaPropiaTambienSaleDeLaSesionDondeEntro() {
        String cajero = vendedor("Cajero", "VENTAS:COBRAR");
        String delCajero = abrirOk(cajero, caja("CAJA-1"), 100);
        String cobro = cobrar(cajero, deudor());
        exigir(post_(COBROS + "/" + cobro + "/anulacion", vendedor("Encargada", "VENTAS:ANULAR"),
                Map.of("motivo", "Error")), 200);
        assertThat(esperado(delCajero)).isEqualByComparingTo("100");
    }

    @Test
    void siLaSesionSeCierraMientrasSeAnulaNoCambiaNada() throws Exception {
        String cajero = vendedor("Cajero", "VENTAS:COBRAR");
        String encargada = vendedor("Encargada", "VENTAS:ANULAR");
        String delCajero = abrirOk(cajero, caja("CAJA-1"), 100);
        String deLaEncargada = abrirOk(encargada, caja("CAJA-2"), 100);
        String cliente = deudor();
        String cobro = cobrar(cajero, cliente);
        exigir(contar(cajero, delCajero, 140), 201);

        List<Respuesta> r = aLaVez(fila("caja_sesion", delCajero), List.of(),
                () -> cerrar(cajero, delCajero, Map.of("contado", 140)),
                () -> post_(COBROS + "/" + cobro + "/anulacion", encargada, Map.of("motivo", "Error")));
        exigir(r.get(0), 200);
        assertThat(r.get(1).estado()).as(r.get(1).cuerpo().toString()).isEqualTo(409);
        assertThat(saldo(cliente)).isEqualByComparingTo("10");
        // Al repetirla sale de la caja de quien anula
        exigir(post_(COBROS + "/" + cobro + "/anulacion", encargada, Map.of("motivo", "Error")), 200);
        assertThat(esperado(deLaEncargada)).isEqualByComparingTo("60");
    }

    @Test
    void conLaSesionCerradaSaleDeLaDeQuienAnula() {
        String cajero = vendedor("Cajero", "VENTAS:COBRAR");
        String encargada = vendedor("Encargada", "VENTAS:ANULAR");
        String delCajero = abrirOk(cajero, caja("CAJA-1"), 100);
        String deLaEncargada = abrirOk(encargada, caja("CAJA-2"), 100);
        String cobro = cobrar(cajero, deudor());
        exigir(contar(cajero, delCajero, 140), 201);
        assertThat(cerrar(cajero, delCajero, Map.of("contado", 140)).estado()).isEqualTo(200);
        JsonNode cerrada = sesion(e.token(), delCajero);

        exigir(post_(COBROS + "/" + cobro + "/anulacion", encargada, Map.of("motivo", "Error")), 200);
        assertThat(esperado(deLaEncargada)).isEqualByComparingTo("60");
        assertThat(sesion(e.token(), delCajero)).isEqualTo(cerrada);
    }
}
