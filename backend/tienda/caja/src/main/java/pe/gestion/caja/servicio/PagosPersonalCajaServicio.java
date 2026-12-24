package pe.gestion.caja.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.caja.datos.CajaMovimiento;
import pe.gestion.caja.datos.CajaSesion;
import pe.gestion.caja.datos.FondoMovimiento;
import pe.gestion.caja.datos.RepositoriosCaja.MovimientoRepositorio;
import pe.gestion.compartido.api.AccesoModulo;
import pe.gestion.compartido.api.PagosPersonalCaja;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.UsuarioActual;

/** Dinero de la planilla: egresos y reversiones en la caja, salidas y reversiones en el fondo de guardado. */
@Service
class PagosPersonalCajaServicio implements PagosPersonalCaja {

    static final String ORIGEN_PAGO = FondoServicio.ORIGEN_PLANILLA;
    static final String ORIGEN_ANULACION = FondoServicio.ORIGEN_ANULACION_PLANILLA;

    private final RegistroCajaServicio registro;
    private final SesionesServicio sesiones;
    private final MovimientoRepositorio movimientos;
    private final CategoriasCaja categorias;
    private final FondoServicio fondo;
    private final AccesoModulo acceso;

    PagosPersonalCajaServicio(RegistroCajaServicio registro, SesionesServicio sesiones,
                              MovimientoRepositorio movimientos, CategoriasCaja categorias, FondoServicio fondo,
                              AccesoModulo acceso) {
        this.registro = registro;
        this.sesiones = sesiones;
        this.movimientos = movimientos;
        this.categorias = categorias;
        this.fondo = fondo;
        this.acceso = acceso;
    }

    @Override
    public boolean disponible() {
        return acceso.activo(Modulos.CAJA);
    }

    /** Sesión abierta determinable según MODO_CAJA, aunque la caja no sea obligatoria en la sede. */
    private CajaSesion sesion(UUID sede, UUID cajaId) {
        CajaSesion s = registro.resolver(sede, cajaId, true).orElseThrow(() -> ErrorNegocio.regla("CAJA_NO_ABIERTA",
                "No hay una sesión de caja abierta para registrar el pago; abra una sesión o indique la caja"));
        return sesiones.bloquearAbierta(s.getId());
    }

    private CajaMovimiento movimiento(CajaSesion s, String tipo, String origen, UUID empleadoId, BigDecimal monto,
                                      UUID pagoId, String motivo) {
        return movimientos.save(new CajaMovimiento(s.getId(), tipo, origen, CategoriasCaja.PAGO_PLANILLA,
                Naturaleza.PAGO_PERSONAL.name(), categorias.medioEfectivo(), true, monto, pagoId, empleadoId, motivo,
                UsuarioActual.id().orElse(null)));
    }

    @Override
    @Transactional
    public Salida pagarDesdeCaja(UUID sedeId, UUID cajaId, UUID empleadoId, BigDecimal monto, UUID pagoId,
                                 String motivo) {
        CajaSesion s = sesion(sedeId, cajaId);
        sesiones.exigirEfectivo(s, monto);
        CajaMovimiento m = movimiento(s, CajaMovimiento.EGRESO, ORIGEN_PAGO, empleadoId, monto, pagoId, motivo);
        return new Salida(m.getId(), s.getId(), null);
    }

    @Override
    @Transactional
    public Salida revertirEnCaja(UUID sedeId, UUID cajaId, UUID empleadoId, BigDecimal monto, UUID pagoId,
                                 String motivo) {
        CajaSesion s = sesion(sedeId, cajaId);
        CajaMovimiento m = movimiento(s, CajaMovimiento.INGRESO, ORIGEN_ANULACION, empleadoId, monto, pagoId, motivo);
        m.setReversion(true);
        return new Salida(m.getId(), s.getId(), null);
    }

    @Override
    @Transactional
    public Salida pagarDesdeFondo(UUID sedeId, UUID apartadoId, String responsable, BigDecimal monto, LocalDate fecha,
                                  UUID pagoId, String motivo) {
        FondoMovimiento m = fondo.salidaPlanilla(sedeId, apartadoId, responsable, monto, fecha, pagoId, motivo);
        return new Salida(m.getId(), null, m.getApartadoId());
    }

    @Override
    @Transactional
    public Salida revertirEnFondo(UUID sedeId, UUID apartadoId, BigDecimal monto, LocalDate fecha, UUID pagoId,
                                  String motivo) {
        FondoMovimiento m = fondo.reversionPlanilla(sedeId, apartadoId, monto, fecha, pagoId, motivo);
        return new Salida(m.getId(), null, m.getApartadoId());
    }

    @Override
    @Transactional(readOnly = true)
    public List<PagoCaja> pagosPersonal(UUID sedeId, UUID empleadoId, LocalDate desde, LocalDate hasta) {
        return movimientos.pagosPersonal(sedeId, empleadoId, desde, hasta, Naturaleza.PAGO_PERSONAL.name(), ORIGEN_PAGO)
                .stream().map(r -> new PagoCaja((UUID) r[0], (LocalDate) r[1], (BigDecimal) r[2])).toList();
    }
}
