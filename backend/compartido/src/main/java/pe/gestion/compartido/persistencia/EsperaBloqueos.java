package pe.gestion.compartido.persistencia;

import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;

import jakarta.persistence.EntityManager;
import jakarta.persistence.FlushModeType;

/**
 * Espera de una operación por otra. Las conexiones de empresa esperan un bloqueo como máximo
 * {@code app.bd.espera-bloqueo} ({@code lock_timeout} de PostgreSQL); al cumplirse, la transacción se deshace.
 */
public final class EsperaBloqueos {

    /** lock_not_available y deadlock_detected. */
    private static final String ESPERA_CUMPLIDA = "55P03";
    private static final String ESPERA_CRUZADA = "40P01";

    private EsperaBloqueos() {
    }

    /**
     * Quita el límite hasta el fin de la transacción en curso. Se pide antes de llamar a un servicio externo, o al
     * empezar a guardar lo que respondió: lo que ya hizo (devolver dinero, recibir un comprobante, enviar un mensaje)
     * se registra aunque tarde. Cortarlo invitaría a repetirlo. No se usa para guardar una consulta, que se repite sin
     * pérdida: una espera sin fin detiene al proceso programado y a las empresas que siguen.
     */
    public static void sinLimite(EntityManager em) {
        em.createNativeQuery("select set_config('lock_timeout', '0', true)")
                .setFlushMode(FlushModeType.COMMIT)
                .getSingleResult();
    }

    /** Si la base canceló la operación por esperar demasiado a otra, o porque se esperaban entre sí. */
    public static boolean ocupado(Throwable e) {
        for (Throwable c = e; c != null; c = c.getCause() == c ? null : c.getCause()) {
            if (c instanceof SQLException s
                    && (ESPERA_CUMPLIDA.equals(s.getSQLState()) || ESPERA_CRUZADA.equals(s.getSQLState()))) {
                return true;
            }
        }
        return false;
    }

    /** Si la empresa estaba ocupada y conviene volver a intentarlo: por otra operación o por falta de conexiones. */
    public static boolean reintentable(Throwable e) {
        return ocupado(e) || sinConexionLibre(e);
    }

    /** Si no hubo una conexión libre de la empresa. Una base que no responde trae otra causa y no cuenta. */
    public static boolean sinConexionLibre(Throwable e) {
        for (Throwable c = e; c != null; c = c.getCause() == c ? null : c.getCause()) {
            if (c instanceof SQLTransientConnectionException s) {
                return s.getCause() == null && s.getMessage() != null
                        && s.getMessage().startsWith(FuentesDatosEmpresa.PREFIJO_POOL);
            }
        }
        return false;
    }
}
