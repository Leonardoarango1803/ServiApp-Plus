package pe.gestion.plataforma.datos;

import java.util.List;

/** Un inicio completo: los accesos rápidos en orden y las tarjetas en orden, con su ancho en doce columnas. */
public record ContenidoInicio(List<String> accesos, List<Tarjeta> tarjetas) {

    public record Tarjeta(String codigo, int ancho) {}

    public ContenidoInicio {
        accesos = accesos == null ? List.of() : List.copyOf(accesos);
        tarjetas = tarjetas == null ? List.of() : List.copyOf(tarjetas);
    }
}
