package pe.gestion.compartido.persistencia;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class TrasCommitTest {

    @Test
    void sinTransaccionEjecutaEnElActo() {
        AtomicInteger veces = new AtomicInteger();
        TrasCommit.ejecutar(veces::incrementAndGet);
        assertThat(veces.get()).isEqualTo(1);
    }

    @Test
    void conTransaccionEsperaAlCommit() {
        AtomicInteger veces = new AtomicInteger();
        TransactionSynchronizationManager.initSynchronization();
        try {
            TrasCommit.ejecutar(veces::incrementAndGet);
            assertThat(veces.get()).isZero();
            for (TransactionSynchronization s : TransactionSynchronizationManager.getSynchronizations()) {
                s.afterCommit();
            }
            assertThat(veces.get()).isEqualTo(1);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }
}
