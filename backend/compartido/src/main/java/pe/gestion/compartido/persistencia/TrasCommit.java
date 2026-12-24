package pe.gestion.compartido.persistencia;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Ejecuta una acción después del commit de la transacción en curso, o en el acto si no hay ninguna. Sirve para vaciar
 * cachés sin que una lectura concurrente, hecha antes del commit, vuelva a guardar el valor anterior.
 */
public final class TrasCommit {

    private TrasCommit() {
    }

    public static void ejecutar(Runnable accion) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    accion.run();
                }
            });
        } else {
            accion.run();
        }
    }
}
