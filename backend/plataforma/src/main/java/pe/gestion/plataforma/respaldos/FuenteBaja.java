package pe.gestion.plataforma.respaldos;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import pe.gestion.compartido.api.FuenteVencimientos;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.seguridad.Modulos;

/** Aviso de baja automática próxima de una empresa vencida: puede exportar sus datos o renovar. */
@Component
class FuenteBaja implements FuenteVencimientos {

    private final BajasServicio bajas;

    FuenteBaja(BajasServicio bajas) {
        this.bajas = bajas;
    }

    @Override public String fuente() { return BAJA_EMPRESA; }
    @Override public String modulo() { return Modulos.CONFIGURACION; }
    @Override public Set<String> permisos() { return Set.of("CONFIGURACION:MODULOS"); }

    @Override
    public List<Vencimiento> pendientes(LocalDate hasta) {
        var empresaId = ContextoEmpresa.requerida();
        return bajas.fechaBajaAutomatica(empresaId)
                .filter(f -> !f.isAfter(hasta))
                .map(f -> List.of(new Vencimiento(empresaId,
                        "Baja de la empresa el " + f + ": exporte sus datos o renueve su plan", "Plataforma", null, f)))
                .orElse(List.of());
    }
}
