package pe.gestion.compartido.api;

import java.util.List;
import java.util.Optional;

/**
 * Catálogo de pasarelas de pago que ofrece la plataforma, con los medios que soportan y los modelos de cobro que
 * admiten. Lo implementa plataforma; lo consulta el módulo de pagos.
 */
public interface CatalogoPasarelas {

    /** El negocio cobra en su propia cuenta de la pasarela. */
    String CUENTA_PROPIA = "CUENTA_PROPIA";
    /** La plataforma cobra y liquida al negocio; reservado para una pasarela propia. */
    String PLATAFORMA = "PLATAFORMA";

    /** Pasarela del catálogo: medios que soporta, modelos de cobro y modos (PRUEBA, PRODUCCION) que admite. */
    record Pasarela(String codigo, String nombre, List<String> medios, List<String> modelos, List<String> modos,
                    boolean reembolsoParcial, boolean activa) {

        public boolean admite(String modelo) {
            return modelos.contains(modelo);
        }
    }

    List<Pasarela> listar();

    Optional<Pasarela> pasarela(String codigo);

    /** Si alguna pasarela activa admite el modelo de cobro. */
    default boolean modeloDisponible(String modelo) {
        return listar().stream().anyMatch(p -> p.activa() && p.admite(modelo));
    }
}
