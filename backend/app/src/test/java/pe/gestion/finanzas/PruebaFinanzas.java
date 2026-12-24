package pe.gestion.finanzas;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.compras.PruebaCompras;

/** Utilidades comunes para las pruebas de cuentas de dinero y préstamos (empresa de ropa con todos los módulos). */
public abstract class PruebaFinanzas extends PruebaCompras {

    protected static final String CUENTAS = "/api/v1/cuentas-dinero";
    protected static final String PRESTAMOS = "/api/v1/prestamos";

    // ---------- Cuentas ----------

    protected Respuesta registrarCuenta(Object... kv) {
        return post_(CUENTAS, e.token(), mapa(kv));
    }

    /** Cuenta BANCO del BCP con saldo inicial al día indicado. */
    protected String banco(String nombre, Object saldo, String fecha) {
        return exigir(registrarCuenta("nombre", nombre, "tipo", "BANCO", "entidad", "BCP", "saldoInicial", saldo,
                "fechaSaldo", fecha), 201).path("id").asText();
    }

    /** Cuenta TARJETA de Niubiz que abona en la cuenta indicada. */
    protected String pos(String nombre, Object comision, int dias, String abono) {
        return exigir(registrarCuenta("nombre", nombre, "tipo", "TARJETA", "entidad", "NIUBIZ", "comision", comision,
                "diasAbono", dias, "cuentaAbonoId", abono), 201).path("id").asText();
    }

    protected JsonNode cuenta(String id) {
        return exigir(get_(CUENTAS + "/" + id, e.token()), 200);
    }

    protected BigDecimal saldo(String cuenta) {
        return d(cuenta(cuenta).path("saldo"));
    }

    protected void asociar(String medio, String sedeId, String cuenta) {
        exigir(put_(CUENTAS + "/medios", e.token(), mapa("medioPago", medio, "sedeId", sedeId, "cuentaId", cuenta)),
                200);
    }

    protected JsonNode movimientos(String cuenta, Object desde, Object hasta) {
        return exigir(get_(CUENTAS + "/" + cuenta + "/movimientos?desde=" + desde + "&hasta=" + hasta, e.token()),
                200);
    }

    /** Movimientos de la cuenta registrados hoy (incluye los automáticos de ventas y cobros). */
    protected JsonNode movimientosHoy(String cuenta) {
        return movimientos(cuenta, Fechas.hoy(), Fechas.hoy()).path("movimientos");
    }

    protected JsonNode liquidaciones(String cuenta) {
        return exigir(get_(CUENTAS + "/liquidaciones?cuentaId=" + cuenta, e.token()), 200);
    }

    /** Agrega un medio de pago a la lista de la empresa (Plin, Transferencia). */
    protected void medio(String codigo, String nombre) {
        Respuesta r = post_("/api/v1/listas/MEDIO_PAGO", e.token(), Map.of("codigo", codigo, "nombre", nombre));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
    }

    protected void modulo(String codigo, boolean activo) {
        Respuesta r = patch_("/api/v1/modulos/" + codigo, e.token(), Map.of("activo", activo));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
    }

    protected Respuesta entradaFondo(String apartado, Object monto) {
        return post_("/api/v1/fondo-guardado/entradas", e.token(), mapa("categoria", "APORTE_DUENO", "monto", monto,
                "motivo", "Aporte", "apartadoId", apartado));
    }

    // ---------- Préstamos ----------

    protected Respuesta registrarPrestamo(Object... kv) {
        return post_(PRESTAMOS, e.token(), mapa(kv));
    }

    protected JsonNode prestamoOk(Object... kv) {
        return exigir(registrarPrestamo(kv), 201);
    }

    protected JsonNode prestamo(String id) {
        return exigir(get_(PRESTAMOS + "/" + id, e.token()), 200);
    }

    protected Respuesta pagar(String prestamo, Object... kv) {
        return post_(PRESTAMOS + "/" + prestamo + "/pagos", e.token(), mapa(kv));
    }

    protected JsonNode pagarOk(String prestamo, Object... kv) {
        return exigir(pagar(prestamo, kv), 201);
    }

    protected static Map<String, Object> cuota(String vencimiento, Object capital, Object interes, Object cargos) {
        return mapa("vencimiento", vencimiento, "capital", capital, "interes", interes, "cargos", cargos);
    }

    protected static List<JsonNode> lista(JsonNode arreglo) {
        List<JsonNode> r = new java.util.ArrayList<>();
        arreglo.forEach(r::add);
        return r;
    }
}
