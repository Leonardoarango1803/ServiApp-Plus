package pe.gestion.compartido.auditoria;

import java.util.UUID;

/**
 * Registro de auditoría de la empresa en curso. Lo implementa la plataforma; los módulos solo lo usan.
 */
public interface RegistroAuditoria {

    /**
     * Acción sensible de la solicitud en curso. Se guarda al terminar la solicitud, solo si responde con éxito, junto
     * con el usuario, la ruta, el código y la IP. Fuera de una solicitud (una tarea programada) se comporta como
     * {@link #sistema(Accion)}.
     */
    void accion(Accion accion);

    /** Acción hecha por el sistema (actor {@code SISTEMA}): se guarda tras el commit en la empresa del contexto. */
    void sistema(Accion accion);

    /** Inicio de sesión de un usuario en una empresa: se guarda en el acto en la base de esa empresa. */
    void sesionIniciada(UUID empresaId, UUID usuarioId);
}
