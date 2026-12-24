package pe.gestion.plataforma.empresas;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import pe.gestion.compartido.api.ContadorRecursos;
import pe.gestion.compartido.contexto.ContextoEmpresa;

/** Cuenta los recursos de una empresa en su propia base; vacío si la base no responde. */
@Component
public class RecursosEmpresa {

    private static final Logger log = LoggerFactory.getLogger(RecursosEmpresa.class);

    private final ObjectProvider<ContadorRecursos> contadores;
    private final EstadoEmpresas estados;

    RecursosEmpresa(ObjectProvider<ContadorRecursos> contadores, EstadoEmpresas estados) {
        this.contadores = contadores;
        this.estados = estados;
    }

    public Optional<Map<String, Long>> contar(UUID empresaId) {
        boolean operable = estados.de(empresaId).map(v -> v.operable() && !v.noDisponible()).orElse(false);
        if (!operable) {
            return Optional.empty();
        }
        List<ContadorRecursos> lista = contadores.orderedStream().toList();
        try {
            return Optional.of(ContextoEmpresa.ejecutarComo(empresaId, () -> {
                Map<String, Long> r = new HashMap<>();
                for (ContadorRecursos c : lista) {
                    r.putAll(c.contar());
                }
                return r;
            }));
        } catch (RuntimeException e) {
            log.warn("No se pudieron contar los recursos de la empresa {}: {}", empresaId, e.getMessage());
            return Optional.empty();
        }
    }
}
