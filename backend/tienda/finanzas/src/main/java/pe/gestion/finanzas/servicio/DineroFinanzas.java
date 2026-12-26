package pe.gestion.finanzas.servicio;

import static pe.gestion.finanzas.servicio.SoporteFinanzas.CAJA;
import static pe.gestion.finanzas.servicio.SoporteFinanzas.CUENTA;
import static pe.gestion.finanzas.servicio.SoporteFinanzas.EXTERNO;
import static pe.gestion.finanzas.servicio.SoporteFinanzas.FONDO;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.OperacionesDineroCaja;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.finanzas.datos.CuentaDinero;
import pe.gestion.finanzas.datos.CuentaMovimiento;
import pe.gestion.finanzas.datos.RepositoriosFinanzas.MovimientoRepositorio;

/**
 * Dinero de las finanzas (préstamos, gastos fijos y alquileres) en su origen o destino: la sesión de caja, el fondo
 * de guardado, una cuenta de dinero o por fuera del sistema (EXTERNO). Cada movimiento lleva su categoría de caja y
 * su naturaleza.
 */
@Component
class DineroFinanzas {

    static final Set<String> ORIGENES = Set.of(CAJA, FONDO, CUENTA, EXTERNO);

    /** Categoría de caja de un movimiento, si entra o sale, y su naturaleza en las cuentas. */
    record Concepto(String categoria, boolean entra, String naturaleza) {
        static final Concepto PRESTAMO_RECIBIDO = new Concepto("PRESTAMO_RECIBIDO", true, LibroCuentas.FINANCIAMIENTO);
        static final Concepto PRESTAMO_OTORGADO = new Concepto("PRESTAMO_OTORGADO", false, LibroCuentas.FINANCIAMIENTO);
        static final Concepto INTERES_PRESTAMO = new Concepto("INTERES_PRESTAMO", false, LibroCuentas.GASTO_FINANCIERO);
        static final Concepto PAGO_PRESTAMO = new Concepto("PAGO_PRESTAMO", false, LibroCuentas.FINANCIAMIENTO);
        static final Concepto INTERES_COBRADO = new Concepto("INTERES_COBRADO", true, LibroCuentas.INGRESO_FINANCIERO);
        static final Concepto COBRO_PRESTAMO = new Concepto("COBRO_PRESTAMO", true, LibroCuentas.FINANCIAMIENTO);

        /** Concepto de una categoría de las listas de caja, con la naturaleza de su atributo. */
        static Concepto de(ListasValores.Item categoria, boolean entra) {
            String n = categoria.atributoTexto("naturaleza");
            if (n == null) {
                throw ErrorNegocio.validacion("categoria", "La categoría " + categoria.codigo() + " no tiene naturaleza");
            }
            return new Concepto(categoria.codigo(), entra, n);
        }
    }

    /** Dónde está el dinero: origen y sus ids. */
    record Lugar(String origen, UUID sedeId, UUID cajaId, UUID apartadoId, UUID cuentaId) {}

    /** Movimiento registrado: su id y, en la caja, la sesión. */
    record Registro(UUID movimientoId, UUID sesionId) {}

    private final ObjectProvider<OperacionesDineroCaja> caja;
    private final LibroCuentas libro;
    private final MovimientoRepositorio movimientos;

    private final ListasValores listas;
    private final SedeConsulta sedes;

    DineroFinanzas(ObjectProvider<OperacionesDineroCaja> caja, LibroCuentas libro, MovimientoRepositorio movimientos,
                   ListasValores listas, SedeConsulta sedes) {
        this.caja = caja;
        this.libro = libro;
        this.movimientos = movimientos;
        this.listas = listas;
        this.sedes = sedes;
    }

    /** Concepto de una categoría activa de las listas de caja (de ingreso si entra, de egreso si sale). */
    Concepto concepto(String categoria, boolean entra) {
        String lista = entra ? ListasValores.CATEGORIA_INGRESO_CAJA : ListasValores.CATEGORIA_EGRESO_CAJA;
        return Concepto.de(listas.activoRequerido(lista, categoria, "categoria"), entra);
    }

    /** Valida el origen y sus datos antes de registrar nada. */
    void validar(Lugar l, String campo) {
        if (l.origen() == null || !ORIGENES.contains(l.origen())) {
            throw ErrorNegocio.validacion(campo, "El origen del dinero debe ser CAJA, FONDO, CUENTA o EXTERNO");
        }
        if (CAJA.equals(l.origen()) || FONDO.equals(l.origen())) {
            OperacionesDineroCaja c = caja.getIfAvailable();
            if (c == null || !c.disponible()) {
                throw ErrorNegocio.regla("CAJA_NO_DISPONIBLE",
                        "La caja y el fondo requieren el módulo de caja activo");
            }
        }
        if (FONDO.equals(l.origen())) {
            SoporteFinanzas.exigirPermiso("CAJA:OPERAR", "Mover dinero del fondo requiere el permiso CAJA:OPERAR");
        }
        if (CUENTA.equals(l.origen()) && l.cuentaId() == null) {
            throw ErrorNegocio.validacion("cuentaId", "Indique la cuenta de dinero");
        }
    }

    /** Registra el movimiento de un concepto; EXTERNO no mueve nada y devuelve nulo. */
    Registro mover(Lugar l, Concepto c, BigDecimal monto, LocalDate fecha, String origen, UUID referenciaCaja,
                   UUID referenciaCuenta, String contraparte, String motivo) {
        return mover(l, c, monto, fecha, origen, referenciaCaja, referenciaCuenta, null, contraparte, motivo);
    }

    /** Igual que {@link #mover(Lugar, Concepto, BigDecimal, LocalDate, String, UUID, UUID, String, String)}, con el id del proveedor. */
    Registro mover(Lugar l, Concepto c, BigDecimal monto, LocalDate fecha, String origen, UUID referenciaCaja,
                   UUID referenciaCuenta, UUID proveedorId, String contraparte, String motivo) {
        if (monto == null || monto.signum() <= 0 || EXTERNO.equals(l.origen())) {
            return null;
        }
        switch (l.origen()) {
            case CAJA -> {
                OperacionesDineroCaja.Movimiento m = c.entra()
                        ? caja.getObject().ingresoCaja(l.sedeId(), l.cajaId(), c.categoria(), monto, origen, referenciaCaja,
                                motivo)
                        : caja.getObject().egresoCaja(l.sedeId(), l.cajaId(), c.categoria(), monto, origen, referenciaCaja,
                                motivo);
                return new Registro(m.movimientoId(), m.sesionId());
            }
            case FONDO -> {
                OperacionesDineroCaja.Movimiento m = c.entra()
                        ? caja.getObject().entradaFondo(l.sedeId(), l.apartadoId(), c.categoria(), monto, fecha, origen,
                                referenciaCaja, motivo)
                        : caja.getObject().salidaFondo(l.sedeId(), l.apartadoId(), c.categoria(), monto, fecha, origen,
                                referenciaCaja, motivo);
                return new Registro(m.movimientoId(), null);
            }
            default -> {
                // La sede antes que el nombre o el estado, para no contar nada de una cuenta ajena
                SoporteFinanzas.exigirSede(sedes, libro.bloquear(l.cuentaId(), "cuentaId").getSedeId());
                CuentaDinero cuenta = libro.operable(l.cuentaId(), "cuentaId");
                CuentaMovimiento m = libro.mover(cuenta, c.entra(), fecha, monto, c.naturaleza(), c.categoria(), origen,
                        referenciaCuenta, motivo, true);
                m.proveedor(proveedorId, contraparte);
                return new Registro(m.getId(), null);
            }
        }
    }

    /** Revierte un movimiento registrado con {@link #mover}; en la caja va a la sesión abierta indicada o determinable. */
    void revertir(Lugar l, UUID movimientoId, UUID cajaAnulacion, String origen, String motivo) {
        if (movimientoId == null || EXTERNO.equals(l.origen())) {
            return;
        }
        switch (l.origen()) {
            case CAJA -> caja.getObject().revertirCaja(l.sedeId(), cajaAnulacion, movimientoId, origen, motivo);
            case FONDO -> caja.getObject().revertirFondo(l.sedeId(), movimientoId, Fechas.hoy(), origen, motivo);
            default -> movimientos.findById(movimientoId).filter(m -> !m.isRevertido())
                    .ifPresent(m -> libro.revertir(m, origen, motivo));
        }
    }

    /** Verifica antes de anular que la caja esté disponible si el dinero pasó por ella. */
    void exigirDisponible(String origen) {
        if (CAJA.equals(origen) || FONDO.equals(origen)) {
            OperacionesDineroCaja c = caja.getIfAvailable();
            if (c == null || !c.disponible()) {
                throw ErrorNegocio.regla("CAJA_NO_DISPONIBLE", "Revertir en la caja o el fondo requiere el módulo de caja");
            }
        }
    }
}
