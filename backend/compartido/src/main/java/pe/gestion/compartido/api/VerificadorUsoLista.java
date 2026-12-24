package pe.gestion.compartido.api;

/** Cada módulo que referencia ítems de listas de valores informa si un ítem está en uso. */
public interface VerificadorUsoLista {

    boolean enUso(String lista, String codigo);
}
