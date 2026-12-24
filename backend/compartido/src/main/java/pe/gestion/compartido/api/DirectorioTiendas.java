package pe.gestion.compartido.api;

import java.util.Optional;
import java.util.UUID;

/**
 * Directorio de las direcciones públicas (slug) de las tiendas web, único en toda la plataforma. Guarda solo lo que
 * hace falta para enrutar una solicitud pública a su empresa. Lo implementa plataforma.
 */
public interface DirectorioTiendas {

    /** Dirección y publicación de una empresa. */
    record Direccion(String slug, UUID empresaId, boolean publicada) {}

    /**
     * Asigna la dirección a la empresa, reemplazando la anterior. Lanza 409 {@code DIRECCION_EN_USO} si otra empresa
     * ya la usa, y 400 en el campo {@code slug} si es una palabra reservada o está mal formada.
     */
    void reservar(UUID empresaId, String slug);

    /** Publica o despublica la tienda de la empresa. */
    void publicar(UUID empresaId, boolean publicada);

    /** La dirección de la empresa, si tiene. */
    Optional<Direccion> deEmpresa(UUID empresaId);

    /** La dirección registrada con ese slug, publicada o no. */
    Optional<Direccion> resolver(String slug);
}
