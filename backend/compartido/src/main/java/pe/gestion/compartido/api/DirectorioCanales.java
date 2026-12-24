package pe.gestion.compartido.api;

import java.util.Optional;
import java.util.UUID;

/**
 * Directorio de los tokens de los webhooks de los canales de atención: resuelve la empresa a partir de la ruta pública
 * {@code /api/v1/publico/mesa-ayuda/whatsapp/{token}}. Lo implementa plataforma en la base de control.
 */
public interface DirectorioCanales {

    record Destino(UUID empresaId, UUID canalId) {}

    void registrar(String token, UUID empresaId, UUID canalId);

    void eliminar(String token);

    Optional<Destino> resolver(String token);
}
