package pe.gestion.plataforma.auditoria;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import pe.gestion.compartido.auditoria.Accion;

/** Acciones sensibles de la solicitud en curso, que {@link FiltroAuditoria} guarda al terminar. */
final class SolicitudAuditada {

    private static final ThreadLocal<List<Accion>> ACTUAL = new ThreadLocal<>();

    private SolicitudAuditada() {
    }

    static void abrir() {
        ACTUAL.set(new ArrayList<>());
    }

    static Optional<List<Accion>> actual() {
        return Optional.ofNullable(ACTUAL.get());
    }

    static List<Accion> cerrar() {
        List<Accion> acciones = ACTUAL.get();
        ACTUAL.remove();
        return acciones == null ? List.of() : acciones;
    }
}
