package pe.gestion.plataforma.suscripciones;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import pe.gestion.compartido.api.FuenteVencimientos;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.persistencia.TransaccionControl;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.plataforma.control.Empresa;
import pe.gestion.plataforma.control.Repositorios.EmpresaRepositorio;
import pe.gestion.plataforma.control.Repositorios.PlanRepositorio;
import pe.gestion.plataforma.control.RepositoriosBackoffice.SuscripcionRepositorio;

/** Aviso de renovación de la suscripción en la bandeja de la empresa (no aplica a la prueba). */
@Component
class FuenteSuscripcion implements FuenteVencimientos {

    private final SuscripcionRepositorio suscripciones;
    private final PlanRepositorio planes;
    private final EmpresaRepositorio empresas;

    FuenteSuscripcion(SuscripcionRepositorio suscripciones, PlanRepositorio planes, EmpresaRepositorio empresas) {
        this.suscripciones = suscripciones;
        this.planes = planes;
        this.empresas = empresas;
    }

    @Override public String fuente() { return SUSCRIPCION; }
    @Override public String modulo() { return Modulos.CONFIGURACION; }
    @Override public Set<String> permisos() { return Set.of("CONFIGURACION:MODULOS"); }

    @Override
    @TransaccionControl(readOnly = true)
    public List<Vencimiento> pendientes(LocalDate hasta) {
        var empresaId = ContextoEmpresa.requerida();
        boolean suspendida = empresas.findById(empresaId).map(e -> e.getEstado() == Empresa.Estado.SUSPENDIDA)
                .orElse(true);
        if (suspendida) {
            return List.of();
        }
        return suscripciones.findById(empresaId)
                .filter(s -> !s.getFin().isAfter(hasta))
                .flatMap(s -> planes.findById(s.getPlanId()).filter(p -> !p.isEsPrueba())
                        // El monto es lo que costará renovar: el precio actual del plan en su ciclo.
                        .map(p -> new Vencimiento(s.getPeriodoId(), "Renovación del plan " + p.getNombre(),
                                "Plataforma", p.precioDe(s.getCiclo()) == null ? s.getPrecio() : p.precioDe(s.getCiclo()),
                                s.getFin())))
                .map(List::of).orElse(List.of());
    }
}
