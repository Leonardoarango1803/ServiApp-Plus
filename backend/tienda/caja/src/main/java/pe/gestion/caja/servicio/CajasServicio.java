package pe.gestion.caja.servicio;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.caja.datos.Caja;
import pe.gestion.caja.datos.CajaSesion;
import pe.gestion.caja.datos.RepositoriosCaja.CajaRepositorio;
import pe.gestion.caja.datos.RepositoriosCaja.SesionRepositorio;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;

/** Cajas (puntos de cobro) por sede. */
@Service
public class CajasServicio {

    public record CajaVista(UUID id, UUID sedeId, String codigo, String nombre, boolean activo, UUID sesionAbiertaId,
                            UUID usuarioSesion, BigDecimal fondoPropuesto) {}

    private final CajaRepositorio cajas;
    private final SesionRepositorio sesiones;
    private final SedeConsulta sedes;

    CajasServicio(CajaRepositorio cajas, SesionRepositorio sesiones, SedeConsulta sedes) {
        this.cajas = cajas;
        this.sesiones = sesiones;
        this.sedes = sedes;
    }

    @Transactional
    public CajaVista crear(UUID sedeId, String codigo, String nombre) {
        UUID sede = sedes.resolverParaEscribir(sedeId);
        String c = codigo == null ? "" : codigo.trim().toUpperCase(Locale.ROOT);
        if (!c.matches("^[A-Z0-9][A-Z0-9_-]{0,29}$")) {
            throw ErrorNegocio.validacion("codigo", "El código admite letras, números, guion y guion bajo (hasta 30)");
        }
        if (nombre == null || nombre.isBlank()) {
            throw ErrorNegocio.validacion("nombre", "El nombre es obligatorio");
        }
        if (cajas.existsBySedeIdAndCodigo(sede, c)) {
            throw ErrorNegocio.conflicto("Ya existe la caja " + c + " en la sede");
        }
        try {
            return vista(cajas.saveAndFlush(new Caja(sede, c, nombre.trim())));
        } catch (DataIntegrityViolationException e) {
            throw ErrorNegocio.conflicto("Ya existe la caja " + c + " en la sede");
        }
    }

    @Transactional
    public CajaVista editar(UUID id, String nombre, Boolean activo) {
        Caja c = cajas.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Caja no encontrada"));
        if (nombre != null && !nombre.isBlank()) {
            c.setNombre(nombre.trim());
        }
        if (Boolean.FALSE.equals(activo) && c.isActivo()) {
            sesiones.findByCajaIdAndEstado(id, CajaSesion.ABIERTA).ifPresent(s -> {
                throw new ErrorNegocio(HttpStatus.CONFLICT, "CAJA_CON_SESION_ABIERTA",
                        "La caja tiene una sesión abierta; ciérrela antes de desactivarla")
                        .con("sesionId", s.getId()).con("usuarioId", s.getUsuarioId());
            });
        }
        if (activo != null) {
            c.setActivo(activo);
        }
        return vista(c);
    }

    @Transactional(readOnly = true)
    public List<CajaVista> listar(UUID sedeId) {
        java.util.Optional<java.util.Set<UUID>> visibles = sedes.paraConsulta(sedeId);
        return cajas.findAllByOrderByCodigoAsc().stream()
                .filter(c -> visibles.map(s -> s.contains(c.getSedeId())).orElse(true))
                .map(this::vista).toList();
    }

    Caja requerida(UUID id) {
        return cajas.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Caja no encontrada"));
    }

    /** Monto que quedó en el último cierre de la caja, o nulo si nunca se cerró. */
    BigDecimal fondoPropuesto(UUID cajaId) {
        return sesiones.findFirstByCajaIdAndEstadoOrderByCerradaEnDesc(cajaId, CajaSesion.CERRADA)
                .map(CajaSesion::getQueda).orElse(null);
    }

    private CajaVista vista(Caja c) {
        var abierta = c.getId() == null ? java.util.Optional.<CajaSesion>empty()
                : sesiones.findByCajaIdAndEstado(c.getId(), CajaSesion.ABIERTA);
        BigDecimal propuesto = c.getId() == null ? null : fondoPropuesto(c.getId());
        return new CajaVista(c.getId(), c.getSedeId(), c.getCodigo(), c.getNombre(), c.isActivo(),
                abierta.map(CajaSesion::getId).orElse(null), abierta.map(CajaSesion::getUsuarioId).orElse(null),
                propuesto == null ? BigDecimal.ZERO : propuesto);
    }
}
