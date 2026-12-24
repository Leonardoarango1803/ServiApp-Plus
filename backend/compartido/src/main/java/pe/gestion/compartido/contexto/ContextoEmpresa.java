package pe.gestion.compartido.contexto;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** Empresa sobre la que opera el hilo actual (determina la base de datos usada). */
public final class ContextoEmpresa {

    private static final ThreadLocal<UUID> ACTUAL = new ThreadLocal<>();

    private ContextoEmpresa() {}

    public static Optional<UUID> actual() { return Optional.ofNullable(ACTUAL.get()); }

    public static UUID requerida() {
        UUID id = ACTUAL.get();
        if (id == null) {
            throw new IllegalStateException("No hay empresa seleccionada en el contexto");
        }
        return id;
    }

    public static void establecer(UUID empresaId) { ACTUAL.set(empresaId); }

    public static void limpiar() { ACTUAL.remove(); }

    /** Ejecuta la acción con la empresa indicada y restaura el contexto anterior. */
    public static <T> T ejecutarComo(UUID empresaId, Supplier<T> accion) {
        UUID anterior = ACTUAL.get();
        ACTUAL.set(empresaId);
        try {
            return accion.get();
        } finally {
            if (anterior == null) ACTUAL.remove(); else ACTUAL.set(anterior);
        }
    }

    public static void ejecutarComo(UUID empresaId, Runnable accion) {
        ejecutarComo(empresaId, () -> { accion.run(); return null; });
    }
}
