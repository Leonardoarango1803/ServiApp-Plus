package pe.gestion.auth;

import java.util.UUID;

/**
 * Un operador fue desactivado o cambió de rol. Se publica dentro de la transacción del cambio: quien lo escucha (los
 * accesos de soporte) cierra lo que el operador tenía abierto de forma atómica con el cambio.
 */
public record OperadorRevocado(UUID operadorId, String motivo) {

    public static final String DESACTIVADO = "OPERADOR_DESACTIVADO";
    public static final String CAMBIO_DE_ROL = "OPERADOR_CAMBIO_DE_ROL";
}
