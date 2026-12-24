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
import pe.gestion.caja.datos.RepositoriosCaja.SesionRepositorio;
import pe.gestion.caja.servicio.CategoriasCaja.Categoria;
import pe.gestion.compartido.api.AccesoModulo;
import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.OperacionesDineroCaja;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.UsuarioActual;

/** Dinero de las finanzas (préstamos, sus pagos y cobros, retiros de cuentas) en la caja y en el fondo. */
@Service
class OperacionesDineroCajaServicio implements OperacionesDineroCaja {

    private final RegistroCajaServicio registro;
    private final SesionesServicio sesiones;
    private final SesionRepositorio sesionesRepo;
    private final MovimientoRepositorio movimientos;
    private final CategoriasCaja categorias;
    private final FondoServicio fondo;
    private final AccesoModulo acceso;
    private final RegistroAuditoria auditoria;

    OperacionesDineroCajaServicio(RegistroCajaServicio registro, SesionesServicio sesiones,
                                  SesionRepositorio sesionesRepo, MovimientoRepositorio movimientos,
                                  CategoriasCaja categorias, FondoServicio fondo, AccesoModulo acceso,
                                  RegistroAuditoria auditoria) {
        this.auditoria = auditoria;
        this.registro = registro;
        this.sesiones = sesiones;
        this.sesionesRepo = sesionesRepo;
        this.movimientos = movimientos;
        this.categorias = categorias;
        this.fondo = fondo;
        this.acceso = acceso;
    }

    @Override
    public boolean disponible() {
        return acceso.activo(Modulos.CAJA);
    }

    private CajaSesion sesion(UUID sede, UUID cajaId) {
        CajaSesion s = registro.resolver(sede, cajaId, true).orElseThrow(() -> ErrorNegocio.regla("CAJA_NO_ABIERTA",
                "No hay una sesión de caja abierta para registrar el movimiento; abra una sesión o indique la caja"));
        return sesiones.bloquearAbierta(s.getId());
    }

    private CajaMovimiento guardar(CajaSesion s, String tipo, String origen, Categoria c, BigDecimal monto,
                                   UUID referencia, String motivo) {
        CajaMovimiento m = movimientos.save(new CajaMovimiento(s.getId(), tipo, origen, c.codigo(),
                c.naturaleza().name(), categorias.medioEfectivo(), true, monto, referencia, null, motivo,
                UsuarioActual.id().orElse(null)));
        auditarCaja("CAJA.MOVIMIENTO_REGISTRADO", s, m, null);
        return m;
    }

    /** Auditoría de un movimiento de efectivo de las finanzas en la caja, con la sede de la sesión. */
    private void auditarCaja(String codigo, CajaSesion s, CajaMovimiento m, UUID revierteA) {
        auditoria.accion(Accion.de(Modulos.CAJA, codigo, "CAJA_MOVIMIENTO", m.getId())
                .sede(s.getSedeId())
                .detalle("sesionId", s.getId())
                .detalle("tipo", m.getTipo())
                .detalle("origen", m.getOrigen())
                .detalle("categoria", m.getCategoria())
                .detalle("monto", m.getMonto())
                .detalle("referenciaId", m.getReferenciaId())
                .detalle("revierteA", revierteA)
                .detalle("motivo", m.getMotivo()));
    }

    /** Auditoría de un movimiento de las finanzas en el fondo de guardado, con su sede. */
    private void auditarFondo(String codigo, FondoMovimiento m, UUID revierteA) {
        auditoria.accion(Accion.de(Modulos.CAJA, codigo, "FONDO_MOVIMIENTO", m.getId())
                .sede(m.getSedeId())
                .detalle("tipo", m.getTipo())
                .detalle("origen", m.getOrigen())
                .detalle("categoria", m.getCategoria())
                .detalle("apartadoId", m.getApartadoId())
                .detalle("monto", m.getMonto())
                .detalle("referenciaId", m.getReferenciaId())
                .detalle("revierteA", revierteA)
                .detalle("motivo", m.getMotivo()));
    }

    @Override
    @Transactional
    public Movimiento ingresoCaja(UUID sedeId, UUID cajaId, String categoria, BigDecimal monto, String origen,
                                  UUID referenciaId, String motivo) {
        Categoria c = categorias.requerida(ListasValores.CATEGORIA_INGRESO_CAJA, categoria, "categoria");
        CajaSesion s = sesion(sedeId, cajaId);
        CajaMovimiento m = guardar(s, CajaMovimiento.INGRESO, origen, c, monto, referenciaId, motivo);
        return new Movimiento(m.getId(), s.getId(), null);
    }

    @Override
    @Transactional
    public Movimiento egresoCaja(UUID sedeId, UUID cajaId, String categoria, BigDecimal monto, String origen,
                                 UUID referenciaId, String motivo) {
        Categoria c = categorias.requerida(ListasValores.CATEGORIA_EGRESO_CAJA, categoria, "categoria");
        CajaSesion s = sesion(sedeId, cajaId);
        sesiones.exigirEfectivo(s, monto);
        CajaMovimiento m = guardar(s, CajaMovimiento.EGRESO, origen, c, monto, referenciaId, motivo);
        return new Movimiento(m.getId(), s.getId(), null);
    }

    @Override
    @Transactional
    public Movimiento revertirCaja(UUID sedeId, UUID cajaId, UUID movimientoId, String origen, String motivo) {
        CajaMovimiento o = movimientos.findById(movimientoId)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Movimiento de caja no encontrado"));
        // Si no se indica la caja y la sesión original sigue abierta, la reversión va a esa misma sesión
        UUID caja = cajaId;
        if (caja == null) {
            caja = sesionesRepo.findById(o.getSesionId()).filter(CajaSesion::abierta).map(CajaSesion::getCajaId)
                    .orElse(null);
        }
        CajaSesion s = sesion(sedeId, caja);
        String tipo = o.ingreso() ? CajaMovimiento.EGRESO : CajaMovimiento.INGRESO;
        if (o.ingreso()) {
            sesiones.exigirEfectivo(s, o.getMonto());
        }
        CajaMovimiento m = movimientos.save(new CajaMovimiento(s.getId(), tipo, origen, o.getCategoria(),
                o.getNaturaleza(), categorias.medioEfectivo(), true, o.getMonto(), o.getReferenciaId(), null, motivo,
                UsuarioActual.id().orElse(null)));
        m.setReversion(true);
        auditarCaja("CAJA.MOVIMIENTO_REVERTIDO", s, m, o.getId());
        return new Movimiento(m.getId(), s.getId(), null);
    }

    @Override
    @Transactional
    public Movimiento entradaFondo(UUID sedeId, UUID apartadoId, String categoria, BigDecimal monto, LocalDate fecha,
                                   String origen, UUID referenciaId, String motivo) {
        Categoria c = categorias.requerida(ListasValores.CATEGORIA_INGRESO_CAJA, categoria, "categoria");
        FondoMovimiento m = fondo.moverSistema(sedeId, apartadoId, true, c, monto, fecha, origen, referenciaId, motivo);
        auditarFondo("CAJA.FONDO_INGRESADO", m, null);
        return new Movimiento(m.getId(), null, m.getApartadoId());
    }

    @Override
    @Transactional
    public Movimiento salidaFondo(UUID sedeId, UUID apartadoId, String categoria, BigDecimal monto, LocalDate fecha,
                                  String origen, UUID referenciaId, String motivo) {
        Categoria c = categorias.requerida(ListasValores.CATEGORIA_EGRESO_CAJA, categoria, "categoria");
        FondoMovimiento m = fondo.moverSistema(sedeId, apartadoId, false, c, monto, fecha, origen, referenciaId,
                motivo);
        auditarFondo("CAJA.FONDO_RETIRADO", m, null);
        return new Movimiento(m.getId(), null, m.getApartadoId());
    }

    @Override
    @Transactional
    public Movimiento revertirFondo(UUID sedeId, UUID movimientoId, LocalDate fecha, String origen, String motivo) {
        FondoMovimiento m = fondo.revertirMovimiento(sedeId, movimientoId, fecha, origen, motivo);
        auditarFondo("CAJA.FONDO_REVERTIDO", m, movimientoId);
        return new Movimiento(m.getId(), null, m.getApartadoId());
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal efectivoEsperado(UUID sedeId) {
        List<CajaSesion> abiertas = sedeId == null ? sesionesRepo.findByEstado(CajaSesion.ABIERTA)
                : sesionesRepo.findBySedeIdAndEstado(sedeId, CajaSesion.ABIERTA);
        return abiertas.stream().map(sesiones::esperado).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Override
    @Transactional(readOnly = true)
    public SaldoFondo saldoFondo(UUID sedeId) {
        BigDecimal[] s = fondo.saldo(sedeId);
        return new SaldoFondo(s[0], s[1], s[0].add(s[1]));
    }
}
