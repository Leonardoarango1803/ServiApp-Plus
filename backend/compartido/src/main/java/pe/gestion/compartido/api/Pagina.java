package pe.gestion.compartido.api;

import java.util.List;
import java.util.function.Function;

import org.springframework.data.domain.Page;

/** Resultado paginado estable para la API. */
public record Pagina<T>(List<T> contenido, long total, int pagina, int tamano) {

    public static <E, T> Pagina<T> de(Page<E> page, Function<E, T> mapeo) {
        return new Pagina<>(page.getContent().stream().map(mapeo).toList(), page.getTotalElements(),
                page.getNumber(), page.getSize());
    }
}
