package pe.gestion.plataforma.empresas;

import java.time.LocalDate;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.TransaccionControl;
import pe.gestion.plataforma.control.Empresa;
import pe.gestion.plataforma.control.Plan;
import pe.gestion.plataforma.control.Repositorios.EmpresaRepositorio;
import pe.gestion.plataforma.control.Repositorios.PlanRepositorio;
import pe.gestion.plataforma.control.Repositorios.TrabajoRepositorio;
import pe.gestion.plataforma.suscripciones.Suscripciones;

/** Ciclo de vida de la empresa: vencimiento, suspensión y reactivación, cambio de plan y reintentos. */
@Service
public class CicloVidaEmpresas {

    public record EmpresaVista(UUID id, String ruc, String razonSocial, String tipoContribuyente, String rubro,
                               String estado, String plan, LocalDate venceEn, String error) {}

    private final EmpresaRepositorio empresas;
    private final PlanRepositorio planes;
    private final TrabajoRepositorio trabajos;
    private final EstadoEmpresas estados;
    private final Suscripciones suscripciones;
    private final HistorialEmpresas historial;

    CicloVidaEmpresas(EmpresaRepositorio empresas, PlanRepositorio planes, TrabajoRepositorio trabajos,
                      EstadoEmpresas estados, Suscripciones suscripciones, HistorialEmpresas historial) {
        this.empresas = empresas;
        this.planes = planes;
        this.trabajos = trabajos;
        this.estados = estados;
        this.suscripciones = suscripciones;
        this.historial = historial;
    }

    private Empresa empresa(UUID id) {
        return empresas.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Empresa no encontrada"));
    }

    private static String motivo(String motivo) {
        if (motivo == null || motivo.isBlank()) {
            throw ErrorNegocio.validacion("motivo", "El motivo es obligatorio");
        }
        if (motivo.length() > 300) {
            throw ErrorNegocio.validacion("motivo", "El motivo admite hasta 300 caracteres");
        }
        return motivo.trim();
    }

    @TransaccionControl(readOnly = true)
    public EmpresaVista consultar(UUID id) {
        Empresa e = empresa(id);
        String plan = planes.findById(e.getPlanId()).map(Plan::getCodigo).orElse(null);
        return new EmpresaVista(e.getId(), e.getRuc(), e.getRazonSocial(), e.getTipoContribuyente(), e.getRubro(),
                e.getEstado().name(), plan, e.getVenceEn(), e.getError());
    }

    /** Proceso de las 00:10: aplica los períodos que empiezan y vence lo que pasó su plazo. */
    public int vencer() {
        return suscripciones.procesar();
    }

    @TransaccionControl
    public EmpresaVista suspender(UUID id, String motivo) {
        String m = motivo(motivo);
        Empresa e = empresa(id);
        if (e.getEstado() != Empresa.Estado.ACTIVA) {
            throw ErrorNegocio.conflicto("Solo se puede suspender una empresa activa");
        }
        e.setEstado(Empresa.Estado.SUSPENDIDA);
        historial.registrar(id, HistorialEmpresas.ESTADO, HistorialEmpresas.detalle(
                "de", Empresa.Estado.ACTIVA, "a", Empresa.Estado.SUSPENDIDA, "motivo", m));
        estados.invalidar(id);
        return consultar(id);
    }

    /** Vuelve a ACTIVA, o a VENCIDA si su período y su gracia ya terminaron. */
    @TransaccionControl
    public EmpresaVista reactivar(UUID id, String motivo) {
        String m = motivo(motivo);
        Empresa e = empresa(id);
        if (e.getEstado() != Empresa.Estado.SUSPENDIDA) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "NO_SUSPENDIDA", "Solo se reactiva una empresa suspendida");
        }
        e.setEstado(Empresa.Estado.ACTIVA);
        historial.registrar(id, HistorialEmpresas.ESTADO, HistorialEmpresas.detalle(
                "de", Empresa.Estado.SUSPENDIDA, "a", Empresa.Estado.ACTIVA, "motivo", m));
        empresas.flush();
        suscripciones.aplicar(id);
        estados.invalidar(id);
        return consultar(id);
    }

    /** Cambia el plan del período vigente sin cobrar; una empresa vencida necesita un pago. */
    @TransaccionControl
    public EmpresaVista asignarPlan(UUID id, String planCodigo) {
        suscripciones.asignarPlan(id, planCodigo);
        return consultar(id);
    }

    /** Vuelve a encolar el aprovisionamiento de una empresa con error. */
    @TransaccionControl
    public EmpresaVista reintentar(UUID id) {
        Empresa e = empresa(id);
        if (e.getEstado() != Empresa.Estado.ERROR_APROVISIONAMIENTO) {
            throw ErrorNegocio.conflicto("Solo se reintenta una empresa con error de aprovisionamiento");
        }
        trabajos.findFirstByEmpresaIdOrderByCreadoEnDesc(id)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("La empresa no tiene trabajo de aprovisionamiento"))
                .reencolar();
        e.setEstado(Empresa.Estado.PENDIENTE);
        estados.invalidar(id);
        return consultar(id);
    }
}
