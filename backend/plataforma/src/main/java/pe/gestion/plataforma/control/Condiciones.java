package pe.gestion.plataforma.control;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Módulos y límites de un plan copiados al iniciar un período de la suscripción. */
public record Condiciones(List<String> modulos, Map<String, Integer> limites) {

    public Condiciones {
        modulos = modulos == null ? List.of() : List.copyOf(modulos);
        limites = limites == null ? Map.of() : Map.copyOf(limites);
    }

    public static Condiciones de(Plan plan) {
        return new Condiciones(plan.getModulos().stream().sorted().toList(), new TreeMap<>(plan.getLimites()));
    }
}
