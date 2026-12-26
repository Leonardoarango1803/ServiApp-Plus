package pe.gestion.finanzas.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.AccesoModulo;
import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.MovimientosCuentas;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.finanzas.datos.CuentaDinero;
import pe.gestion.finanzas.datos.CuentaMovimiento;
import pe.gestion.finanzas.datos.MedioCuenta;
import pe.gestion.finanzas.datos.PrestamoDetalle.Aporte;
import pe.gestion.finanzas.datos.RepositoriosFinanzas.AporteRepositorio;
import pe.gestion.finanzas.datos.RepositoriosFinanzas.CuentaRepositorio;
import pe.gestion.finanzas.datos.RepositoriosFinanzas.MedioCuentaRepositorio;
import pe.gestion.finanzas.datos.RepositoriosFinanzas.MovimientoRepositorio;

/** Movimientos de las cuentas que generan otros módulos: ventas, cobros, reporte diario, depósitos y compras. */
@Service
class CuentasAutomaticasServicio implements MovimientosCuentas {

    static final String ORIGEN_REPORTE = "REPORTE_DIARIO";

    private final AccesoModulo acceso;
    private final ListasValores listas;
    private final LibroCuentas libro;
    private final CuentaRepositorio cuentas;
    private final MovimientoRepositorio movimientos;
    private final MedioCuentaRepositorio medios;
    private final AporteRepositorio aportes;
    private final SedeConsulta sedes;

    CuentasAutomaticasServicio(AccesoModulo acceso, ListasValores listas, LibroCuentas libro,
                               CuentaRepositorio cuentas, MovimientoRepositorio movimientos,
                               MedioCuentaRepositorio medios, AporteRepositorio aportes, SedeConsulta sedes) {
        this.sedes = sedes;
        this.acceso = acceso;
        this.listas = listas;
        this.libro = libro;
        this.cuentas = cuentas;
        this.movimientos = movimientos;
        this.medios = medios;
        this.aportes = aportes;
    }

    @Override
    public boolean disponible() {
        return acceso.activo(Modulos.FINANZAS);
    }

    /** Efectivo, "a cuenta" y descuento por planilla no van a cuentas. */
    boolean asociable(String medio) {
        return listas.item(ListasValores.MEDIO_PAGO, medio)
                .map(i -> !i.atributoVerdadero("efectivo") && !i.atributoVerdadero("aCuenta")
                        && !i.atributoVerdadero("planilla"))
                .orElse(false);
    }

    /** Cuenta activa del medio en la sede; la asociación de la sede prevalece sobre la de la empresa. */
    Optional<UUID> cuentaDe(String medio, UUID sede) {
        if (medio == null || !asociable(medio)) {
            return Optional.empty();
        }
        List<MedioCuenta> asociaciones = medios.findByMedioPago(medio);
        Optional<MedioCuenta> m = asociaciones.stream().filter(a -> sede != null && sede.equals(a.getSedeId()))
                .findFirst().or(() -> asociaciones.stream().filter(a -> a.getSedeId() == null).findFirst());
        return m.map(MedioCuenta::getCuentaId)
                .filter(id -> cuentas.findById(id).map(CuentaDinero::isActivo).orElse(false));
    }

    /** Igual que {@link #cuentaDe}, con la cuenta bloqueada: si la desactivaron durante la espera, no hay cuenta. */
    private Optional<CuentaDinero> cuentaBloqueada(String medio, UUID sede) {
        return cuentaDe(medio, sede).map(id -> libro.bloquear(id, "cuentaId")).filter(CuentaDinero::isActivo);
    }

    private static String naturalezaDe(String origen) {
        return "VENTA".equals(origen) ? LibroCuentas.VENTA : LibroCuentas.COBRO;
    }

    @Override
    @Transactional
    public void entradas(UUID sedeId, LocalDate fecha, String origen, UUID referenciaId, List<Pago> pagos) {
        if (!disponible()) {
            return;
        }
        for (Pago p : pagos) {
            if (p.monto() == null || p.monto().signum() <= 0) {
                continue;
            }
            cuentaBloqueada(p.medioPago(), sedeId).ifPresent(c -> libro.automatico(c, true, fecha, p.monto(),
                    naturalezaDe(origen), origen, referenciaId, p.medioPago(), nombreMedio(p.medioPago())));
        }
    }

    @Override
    @Transactional
    public void revertir(String origen, UUID referenciaId, String origenReversion, String motivo) {
        for (CuentaMovimiento m : movimientos.vigentes(origen, referenciaId)) {
            libro.revertir(m, origenReversion, motivo);
        }
    }

    @Override
    @Transactional
    public void revertir(String origen, UUID referenciaId, String origenReversion, String motivo,
                         Map<String, BigDecimal> topes) {
        Map<String, BigDecimal> restante = new java.util.HashMap<>(topes);
        for (CuentaMovimiento m : movimientos.vigentes(origen, referenciaId)) {
            BigDecimal tope = restante.getOrDefault(m.getMedioPago(), BigDecimal.ZERO);
            BigDecimal monto = m.getMonto().min(tope);
            if (monto.signum() <= 0) {
                continue;
            }
            restante.put(m.getMedioPago(), tope.subtract(monto));
            libro.revertir(m, monto, origenReversion, motivo);
        }
    }

    @Override
    @Transactional
    public void sincronizarReporte(UUID reporteId, UUID sedeId, LocalDate fecha, Map<String, BigDecimal> montos) {
        if (!disponible()) {
            return;
        }
        Map<String, Aporte> previos = new java.util.HashMap<>();
        aportes.findByReporteId(reporteId).forEach(a -> previos.put(a.getMedioPago(), a));
        Set<String> medios = new LinkedHashSet<>(montos.keySet());
        medios.addAll(previos.keySet());
        for (String medio : medios) {
            UUID destino = cuentaDe(medio, sedeId).orElse(null);
            Aporte previo = previos.get(medio);
            BigDecimal declarado = SoporteFinanzas.cero(montos.getOrDefault(medio, BigDecimal.ZERO));
            if (destino != null && !sinCambios(previo, destino, declarado)) {
                if (previo != null && !destino.equals(previo.getCuentaId())) {
                    libro.bloquear(previo.getCuentaId(), "cuentaId");
                }
                destino = cuentaBloqueada(medio, sedeId).map(CuentaDinero::getId).orElse(null);
            }
            BigDecimal nuevo = destino == null ? BigDecimal.ZERO : declarado;
            BigDecimal aportado = BigDecimal.ZERO;
            if (previo != null) {
                aportado = previo.getMonto();
                if (destino == null || !destino.equals(previo.getCuentaId())) {
                    // El medio ahora va a otra cuenta (o a ninguna): se retira lo aportado de la cuenta anterior
                    mover(previo.getCuentaId(), aportado.negate(), fecha, reporteId, medio);
                    aportado = BigDecimal.ZERO;
                }
            }
            BigDecimal diferencia = nuevo.subtract(aportado);
            if (destino != null && diferencia.signum() != 0) {
                mover(destino, diferencia, fecha, reporteId, medio);
            }
            if (previo != null) {
                if (destino == null || nuevo.signum() == 0) {
                    aportes.delete(previo);
                } else {
                    previo.setCuentaId(destino);
                    previo.setMonto(nuevo);
                }
            } else if (destino != null && nuevo.signum() != 0) {
                aportes.save(new Aporte(reporteId, medio, destino, nuevo));
            }
        }
    }

    /** El medio ya aportó ese monto a esa cuenta (o no hay nada que aportar): no hace falta bloquearla. */
    private static boolean sinCambios(Aporte previo, UUID destino, BigDecimal monto) {
        return previo == null ? monto.signum() == 0
                : destino.equals(previo.getCuentaId()) && monto.compareTo(previo.getMonto()) == 0;
    }

    private void mover(UUID cuenta, BigDecimal neto, LocalDate fecha, UUID reporteId, String medio) {
        if (neto.signum() == 0) {
            return;
        }
        CuentaDinero c = libro.bloquear(cuenta, "cuentaId");
        libro.automatico(c, neto.signum() > 0, fecha, neto.abs(), LibroCuentas.VENTA, ORIGEN_REPORTE, reporteId,
                medio, "Reporte diario del " + fecha + " (" + nombreMedio(medio) + ")");
    }

    private String nombreMedio(String medio) {
        return listas.item(ListasValores.MEDIO_PAGO, medio).map(ListasValores.Item::nombre).orElse(medio);
    }

    @Override
    @Transactional
    public void exigirSede(UUID cuentaId, String campo) {
        UUID sede = libro.bloquear(cuentaId, campo).getSedeId();
        if (sede != null) {
            sedes.resolver(sede);
        }
    }

    @Override
    @Transactional
    public String validarCuentaDeposito(UUID cuentaId, String campo) {
        // La sede primero, para no revelar el nombre ni el estado de una cuenta ajena. Sin sede, es de toda la empresa.
        exigirSede(cuentaId, campo);
        CuentaDinero c = libro.operable(cuentaId, campo);
        return listas.item(ListasValores.ENTIDAD_FINANCIERA, c.getEntidad()).map(ListasValores.Item::nombre)
                .orElse(c.getEntidad());
    }

    @Override
    @Transactional
    public UUID ingreso(UUID cuentaId, LocalDate fecha, BigDecimal monto, String naturaleza, String categoria,
                        String origen, UUID referenciaId, String motivo) {
        CuentaDinero c = libro.operable(cuentaId, "cuentaId");
        return libro.mover(c, true, fecha, monto, naturaleza, categoria, origen, referenciaId, motivo, false).getId();
    }

    @Override
    @Transactional
    public UUID egreso(UUID cuentaId, LocalDate fecha, BigDecimal monto, String naturaleza, String categoria,
                       UUID proveedorId, String proveedor, String origen, UUID referenciaId, String motivo) {
        CuentaDinero c = libro.operable(cuentaId, "cuentaId");
        CuentaMovimiento m = libro.mover(c, false, fecha, monto, naturaleza, categoria, origen, referenciaId, motivo,
                true);
        m.proveedor(proveedorId, proveedor);
        return m.getId();
    }
}
