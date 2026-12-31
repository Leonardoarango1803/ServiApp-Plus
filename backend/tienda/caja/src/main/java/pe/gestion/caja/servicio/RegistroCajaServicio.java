package pe.gestion.caja.servicio;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import pe.gestion.caja.datos.CajaMovimiento;
import pe.gestion.caja.datos.CajaSesion;
import pe.gestion.caja.datos.RepositoriosCaja.MovimientoRepositorio;
import pe.gestion.caja.datos.RepositoriosCaja.SesionRepositorio;
import pe.gestion.compartido.api.AccesoModulo;
import pe.gestion.compartido.api.RegistroCaja;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.UsuarioActual;

/**
 * Registra en la sesión que corresponde las operaciones de otros módulos (ventas, anulaciones, cobros). Las salidas
 * de dinero (devoluciones por anulaciones) quedan en la auditoría; los ingresos de ventas y cobros no, porque son la
 * operación diaria y ya se ven en la venta o el cobro.
 */
@Service
class RegistroCajaServicio implements RegistroCaja {

    private final SesionRepositorio sesiones;
    private final MovimientoRepositorio movimientos;
    private final CategoriasCaja categorias;
    private final ConfiguracionCaja configuracion;
    private final SedeConsulta sedes;
    private final AccesoModulo acceso;
    private final RegistroAuditoria auditoria;

    @PersistenceContext
    private EntityManager em;

    RegistroCajaServicio(SesionRepositorio sesiones, MovimientoRepositorio movimientos, CategoriasCaja categorias,
                         ConfiguracionCaja configuracion, SedeConsulta sedes, AccesoModulo acceso,
                         RegistroAuditoria auditoria) {
        this.auditoria = auditoria;
        this.sesiones = sesiones;
        this.movimientos = movimientos;
        this.categorias = categorias;
        this.configuracion = configuracion;
        this.sedes = sedes;
        this.acceso = acceso;
    }

    @Override
    @Transactional
    public Optional<UUID> registrar(Operacion op) {
        if (!acceso.activo(Modulos.CAJA) || op.pagos() == null || op.pagos().isEmpty()) {
            return Optional.empty();
        }
        UUID sede = sedes.resolverParaEscribir(op.sedeId());
        boolean hayEfectivo = op.pagos().stream().anyMatch(p -> categorias.esEfectivo(p.medioPago()));
        Optional<CajaSesion> sesion = original(sede, op.referenciaOriginal())
                .or(() -> resolver(sede, op.cajaId(), hayEfectivo));
        if (sesion.isEmpty()) {
            return Optional.empty();
        }
        CajaSesion s = sesiones.bloquear(sesion.get().getId()).orElseThrow();
        // Se leyó antes del bloqueo: otra persona pudo cerrarla mientras tanto.
        em.refresh(s);
        if (!s.abierta()) {
            throw ErrorNegocio.conflicto("La sesión de caja se cerró; vuelva a intentarlo");
        }
        UUID usuario = UsuarioActual.id().orElse(null);
        String tipo = RegistroCaja.EGRESO.equals(op.tipo()) ? CajaMovimiento.EGRESO : CajaMovimiento.INGRESO;
        Map<String, BigDecimal> porMedio = new LinkedHashMap<>();
        for (Pago p : op.pagos()) {
            if (p.monto() == null || p.monto().signum() <= 0) continue;
            movimientos.save(new CajaMovimiento(s.getId(), tipo, op.origen(), null, null, p.medioPago(),
                    categorias.esEfectivo(p.medioPago()), p.monto(), op.referenciaId(), null, op.motivo(), usuario));
            porMedio.merge(p.medioPago(), p.monto(), BigDecimal::add);
        }
        if (CajaMovimiento.EGRESO.equals(tipo) && !porMedio.isEmpty()) {
            auditoria.accion(Accion.de(Modulos.CAJA, "CAJA.MOVIMIENTO_REGISTRADO", "CAJA_SESION", s.getId())
                    .sede(s.getSedeId())
                    .detalle("tipo", tipo)
                    .detalle("origen", op.origen())
                    .detalle("referenciaId", op.referenciaId())
                    .detalle("montos", porMedio)
                    .detalle("total", porMedio.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add))
                    .detalle("motivo", op.motivo()));
        }
        return Optional.of(s.getId());
    }

    /** Sesión abierta de la sede donde entró el dinero de la operación que se revierte. */
    private Optional<CajaSesion> original(UUID sede, UUID referencia) {
        return referencia == null ? Optional.empty()
                : sesiones.abiertasConIngreso(sede, referencia).stream().findFirst();
    }

    /**
     * Sesión de la operación: la propia del usuario en la sede; en modo COMPARTIDA, la caja indicada o la única
     * abierta. Sin sesión, la operación con efectivo se rechaza si la caja es obligatoria.
     */
    Optional<CajaSesion> resolver(UUID sede, UUID cajaId, boolean hayEfectivo) {
        Optional<UUID> usuario = UsuarioActual.id();
        if (usuario.isPresent()) {
            Optional<CajaSesion> propia = sesiones.findByUsuarioIdAndSedeIdAndEstado(usuario.get(), sede,
                    CajaSesion.ABIERTA);
            if (propia.isPresent()) {
                return propia;
            }
        }
        if (ConfiguracionCaja.COMPARTIDA.equals(configuracion.modoCaja(sede))) {
            if (cajaId != null) {
                Optional<CajaSesion> indicada = sesiones.findByCajaIdAndEstado(cajaId, CajaSesion.ABIERTA)
                        .filter(s -> s.getSedeId().equals(sede));
                if (indicada.isPresent()) {
                    return indicada;
                }
            } else {
                List<CajaSesion> abiertas = sesiones.findBySedeIdAndEstado(sede, CajaSesion.ABIERTA);
                if (abiertas.size() == 1) {
                    return Optional.of(abiertas.get(0));
                }
                if (abiertas.size() > 1 && hayEfectivo) {
                    throw ErrorNegocio.regla("CAJA_NO_DETERMINADA",
                                    "Hay " + abiertas.size() + " cajas abiertas en la sede; indique la caja (cajaId)")
                            .con("cajas", abiertas.stream().map(CajaSesion::getCajaId).toList());
                }
            }
        }
        if (hayEfectivo && configuracion.obligatoria(sede)) {
            throw ErrorNegocio.regla("CAJA_NO_ABIERTA",
                    "La sede exige caja: abra una sesión de caja antes de operar con efectivo");
        }
        return Optional.empty();
    }
}
