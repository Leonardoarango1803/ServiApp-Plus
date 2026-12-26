package pe.gestion.finanzas.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.stereotype.Component;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.finanzas.datos.CuentaDinero;
import pe.gestion.finanzas.datos.CuentaMovimiento;
import pe.gestion.finanzas.datos.LiquidacionTarjeta;
import pe.gestion.finanzas.datos.RepositoriosFinanzas.CuentaRepositorio;
import pe.gestion.finanzas.datos.RepositoriosFinanzas.LiquidacionRepositorio;
import pe.gestion.finanzas.datos.RepositoriosFinanzas.MovimientoRepositorio;

/**
 * Registro de movimientos en las cuentas con la fila de la cuenta bloqueada: el saldo de las cuentas BANCO,
 * BILLETERA y OTRA, y lo por liquidar de las TARJETA, agrupado por fecha de venta.
 */
@Component
class LibroCuentas {

    /** Naturalezas propias de las cuentas, además de las de caja. */
    static final String VENTA = "VENTA";
    static final String COBRO = "COBRO";
    static final String AJUSTE = "AJUSTE";
    static final String SALDO_INICIAL = "SALDO_INICIAL";
    static final String TRASLADO = "TRASLADO";
    static final String GASTO_FINANCIERO = "GASTO_FINANCIERO";
    static final String FINANCIAMIENTO = "FINANCIAMIENTO";
    static final String INGRESO_FINANCIERO = "INGRESO_FINANCIERO";
    static final String OTRO_INGRESO = "OTRO_INGRESO";
    static final String GASTO = "GASTO";

    private final CuentaRepositorio cuentas;
    private final MovimientoRepositorio movimientos;
    private final LiquidacionRepositorio liquidaciones;

    @PersistenceContext
    private EntityManager em;

    LibroCuentas(CuentaRepositorio cuentas, MovimientoRepositorio movimientos, LiquidacionRepositorio liquidaciones) {
        this.cuentas = cuentas;
        this.movimientos = movimientos;
        this.liquidaciones = liquidaciones;
    }

    /** Bloquea la cuenta y la vuelve a leer: quien llama pudo cargar su saldo antes de que otro lo cambiara. */
    CuentaDinero bloquear(UUID id, String campo) {
        if (id == null) {
            throw ErrorNegocio.validacion(campo, "Indique la cuenta");
        }
        CuentaDinero c = cuentas.bloquear(id)
                .orElseThrow(() -> ErrorNegocio.validacion(campo, "Cuenta no encontrada"));
        em.refresh(c);
        return c;
    }

    /** Cuenta activa que acepta movimientos de dinero directos (no TARJETA), bloqueada. */
    CuentaDinero operable(UUID id, String campo) {
        CuentaDinero c = bloquear(id, campo);
        if (!c.isActivo()) {
            throw ErrorNegocio.validacion(campo, "La cuenta " + c.getNombre() + " está inactiva");
        }
        if (c.esTarjeta()) {
            throw ErrorNegocio.validacion(campo, "La cuenta " + c.getNombre()
                    + " es de tarjeta: solo recibe cobros y se mueve con sus liquidaciones");
        }
        return c;
    }

    static void exigirSaldo(CuentaDinero c, BigDecimal monto) {
        if (c.getSaldo().compareTo(monto) < 0) {
            throw ErrorNegocio.regla("SALDO_CUENTA_INSUFICIENTE", "La cuenta " + c.getNombre() + " tiene "
                    + c.getSaldo() + " disponibles").con("disponible", c.getSaldo()).con("cuentaId", c.getId());
        }
    }

    /** Movimiento directo en una cuenta no TARJETA; el egreso puede controlar el saldo. */
    CuentaMovimiento mover(CuentaDinero c, boolean ingreso, LocalDate fecha, BigDecimal monto, String naturaleza,
                           String categoria, String origen, UUID referencia, String motivo, boolean controlarSaldo) {
        if (!ingreso && controlarSaldo) {
            exigirSaldo(c, monto);
        }
        c.sumarSaldo(ingreso ? monto : monto.negate());
        return movimientos.save(new CuentaMovimiento(c.getId(), fecha, ingreso ? CuentaMovimiento.INGRESO
                : CuentaMovimiento.EGRESO, monto, naturaleza, categoria, origen, referencia, motivo, usuario()));
    }

    /**
     * Movimiento automático de un cobro o su corrección: en una cuenta TARJETA va al grupo por liquidar de la fecha
     * (o al de hoy si el de esa fecha ya se confirmó); en las demás mueve el saldo sin controlarlo.
     */
    CuentaMovimiento automatico(CuentaDinero c, boolean ingreso, LocalDate fecha, BigDecimal monto, String naturaleza,
                                String origen, UUID referencia, String medio, String motivo) {
        CuentaMovimiento m;
        if (c.esTarjeta()) {
            LiquidacionTarjeta grupo = grupoPendiente(c.getId(), ingreso ? fecha : fechaReversion(c.getId(), fecha));
            BigDecimal neto = ingreso ? monto : monto.negate();
            grupo.sumar(neto);
            c.sumarPorLiquidar(neto);
            m = movimientos.save(new CuentaMovimiento(c.getId(), fecha, ingreso ? CuentaMovimiento.INGRESO
                    : CuentaMovimiento.EGRESO, monto, naturaleza, null, origen, referencia, motivo, usuario()));
            m.setLiquidacionId(grupo.getId());
        } else {
            m = mover(c, ingreso, fecha, monto, naturaleza, null, origen, referencia, motivo, false);
        }
        m.setMedioPago(medio);
        return m;
    }

    /** Revierte un movimiento en su misma cuenta, con la naturaleza y categoría del original. */
    CuentaMovimiento revertir(CuentaMovimiento o, String origen, String motivo) {
        return revertir(o, o.getMonto(), origen, motivo);
    }

    /**
     * Revierte {@code monto} de un movimiento, que puede ser menor que el original (anulación de una venta con
     * devoluciones en efectivo). El original queda marcado como revertido en cualquier caso.
     */
    CuentaMovimiento revertir(CuentaMovimiento o, BigDecimal monto, String origen, String motivo) {
        CuentaDinero c = bloquear(o.getCuentaId(), "cuentaId");
        boolean ingreso = !o.ingreso();
        LocalDate hoy = Fechas.hoy();
        CuentaMovimiento r;
        if (o.getLiquidacionId() != null && c.esTarjeta()) {
            LiquidacionTarjeta grupo = liquidaciones.bloquear(o.getLiquidacionId()).orElseThrow();
            if (!grupo.pendiente()) {
                grupo = grupoPendiente(c.getId(), hoy);
            }
            BigDecimal neto = ingreso ? monto : monto.negate();
            grupo.sumar(neto);
            c.sumarPorLiquidar(neto);
            r = movimientos.save(new CuentaMovimiento(c.getId(), hoy, ingreso ? CuentaMovimiento.INGRESO
                    : CuentaMovimiento.EGRESO, monto, o.getNaturaleza(), o.getCategoria(), origen,
                    o.getReferenciaId(), motivo, usuario()));
            r.setLiquidacionId(grupo.getId());
        } else {
            c.sumarSaldo(ingreso ? monto : monto.negate());
            r = movimientos.save(new CuentaMovimiento(c.getId(), hoy, ingreso ? CuentaMovimiento.INGRESO
                    : CuentaMovimiento.EGRESO, monto, o.getNaturaleza(), o.getCategoria(), origen,
                    o.getReferenciaId(), motivo, usuario()));
        }
        r.setMedioPago(o.getMedioPago());
        r.proveedor(o.getProveedorId(), o.getProveedor());
        r.setRevierteId(o.getId());
        o.setRevertido(true);
        return r;
    }

    /** Egreso en la cuenta TARJETA al confirmar su liquidación: baja lo por liquidar sin tocar el grupo. */
    CuentaMovimiento salidaTarjeta(CuentaDinero c, LiquidacionTarjeta grupo, LocalDate fecha, BigDecimal monto,
                                   String naturaleza, String categoria, String motivo) {
        c.sumarPorLiquidar(monto.negate());
        CuentaMovimiento m = movimientos.save(new CuentaMovimiento(c.getId(), fecha, CuentaMovimiento.EGRESO, monto,
                naturaleza, categoria, "LIQUIDACION_TARJETA", grupo.getId(), motivo, usuario()));
        m.setLiquidacionId(grupo.getId());
        return m;
    }

    /** Si el grupo de la fecha ya se confirmó, la corrección va al grupo pendiente de hoy. */
    private LocalDate fechaReversion(UUID cuenta, LocalDate fecha) {
        return liquidaciones.findByCuentaIdAndFechaVentaAndEstado(cuenta, fecha, LiquidacionTarjeta.PENDIENTE)
                .map(LiquidacionTarjeta::getFechaVenta)
                .orElseGet(() -> liquidaciones.buscar(LiquidacionTarjeta.CONFIRMADA, cuenta).stream()
                        .anyMatch(l -> l.getFechaVenta().equals(fecha)) ? Fechas.hoy() : fecha);
    }

    private LiquidacionTarjeta grupoPendiente(UUID cuenta, LocalDate fecha) {
        return liquidaciones.findByCuentaIdAndFechaVentaAndEstado(cuenta, fecha, LiquidacionTarjeta.PENDIENTE)
                .orElseGet(() -> liquidaciones.saveAndFlush(new LiquidacionTarjeta(cuenta, fecha)));
    }

    static UUID usuario() {
        return UsuarioActual.id().orElse(null);
    }
}
