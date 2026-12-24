package pe.gestion.compartido.api;

import java.util.Map;

/**
 * El módulo dueño de una lista de valores valida los atributos de sus ítems al agregarlos o editarlos.
 * Lanza un ErrorNegocio si los atributos no son válidos.
 */
public interface ValidadorLista {

    boolean aplica(String lista);

    /**
     * @param anteriores atributos actuales del ítem, o nulo si el ítem es nuevo
     * @param nuevos     atributos que se quieren guardar
     */
    void validar(String lista, String codigo, Map<String, Object> anteriores, Map<String, Object> nuevos);
}
