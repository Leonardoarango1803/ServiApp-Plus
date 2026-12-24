package pe.gestion.compartido.api;

import java.util.Optional;
import java.util.UUID;

/**
 * Directorio de los tokens de notificación de las cuentas de pasarela: resuelve la empresa a partir de la ruta pública
 * {@code /api/v1/publico/pagos/notificaciones/{token}}. Lo implementa plataforma en la base de control.
 */
public interface DirectorioPagos {

    record Destino(UUID empresaId, UUID cuentaId) {}

    void registrar(String token, UUID empresaId, UUID cuentaId);

    void eliminar(String token);

    Optional<Destino> resolver(String token);
}
