package pe.gestion.compartido.api;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Sedes de la empresa actual y acceso del usuario actual a ellas.
 *
 * <p>Un usuario de la empresa opera en sus sedes asignadas; con el permiso {@link #PERMISO_TODAS} o con un acceso de
 * soporte, en todas. Sin usuario de empresa (procesos programados, tienda pública, operadores de la plataforma) no hay
 * restricción y la sede por defecto es la principal.
 */
public interface SedeConsulta {

    /** Permiso que da acceso a todas las sedes de la empresa. */
    String PERMISO_TODAS = "CONFIGURACION:TODAS_LAS_SEDES";

    /** Datos básicos de una sede. */
    record SedeInfo(UUID id, String codigo, String nombre, boolean activa, boolean principal) {}

    /** Todas las sedes de la empresa, activas e inactivas, por código. */
    default java.util.List<SedeInfo> todas() {
        return java.util.List.of();
    }

    UUID principal();

    /**
     * Sede de una operación: la indicada o, si es nula, la sede por defecto del usuario. Una sede inexistente da 400 y
     * una sin acceso 403 {@code SEDE_NO_PERMITIDA}.
     */
    UUID resolver(UUID sedeId);

    /** Como {@link #resolver}, para operaciones que registran datos: una sede inactiva da 409 {@code SEDE_INACTIVA}. */
    default UUID resolverParaEscribir(UUID sedeId) {
        return resolver(sedeId);
    }

    /**
     * Como {@link #resolverParaEscribir}, y además fija la sede hasta el fin de la transacción ({@code FOR SHARE}) y
     * vuelve a comprobar que esté activa: para dejar algo activo en ella sin que se cierre a la vez.
     */
    default UUID fijarParaEscribir(UUID sedeId) {
        return resolverParaEscribir(sedeId);
    }

    /**
     * Sedes de una consulta: con {@code sedeId}, solo esa (también inactiva) si el usuario tiene acceso, o 403; sin él,
     * las sedes del usuario. Vacío significa todas las sedes, sin filtrar.
     */
    default Optional<Set<UUID>> paraConsulta(UUID sedeId) {
        return sedeId == null ? Optional.empty() : Optional.of(Set.of(sedeId));
    }

    /** Sedes del usuario actual; vacío si tiene acceso a todas. */
    default Optional<Set<UUID>> accesibles() {
        return Optional.empty();
    }

    /** El usuario actual tiene acceso a todas las sedes (o no hay usuario de empresa). */
    default boolean accesoTotal() {
        return accesibles().isEmpty();
    }

    /** El usuario actual puede operar o consultar en la sede. */
    default boolean tieneAcceso(UUID sedeId) {
        return sedeId != null && accesibles().map(s -> s.contains(sedeId)).orElse(true);
    }

    /** El registro, con su sede (nula si es de toda la empresa), es visible para el usuario actual. */
    default boolean visible(UUID sedeId) {
        return sedeId == null || tieneAcceso(sedeId);
    }

    /**
     * Sedes de un usuario dado, aunque no sea el usuario actual (resúmenes programados); vacío = todas, si sus permisos
     * incluyen {@link #PERMISO_TODAS} o si es el acceso de soporte en curso.
     */
    default Optional<Set<UUID>> accesiblesDe(UUID usuarioId, java.util.Collection<String> permisos) {
        return Optional.empty();
    }

    /** Código de la sede, o nulo si no existe. */
    default String codigo(UUID sedeId) {
        return null;
    }

    /** Nombre de la sede, o nulo si no existe. */
    default String nombre(UUID sedeId) {
        return null;
    }

    /** Dirección de la sede (la del establecimiento en los comprobantes electrónicos), o nula si no tiene. */
    default String direccion(UUID sedeId) {
        return null;
    }

    /** La sede existe y está activa. */
    default boolean activa(UUID sedeId) {
        return sedeId != null && nombre(sedeId) != null;
    }
}
