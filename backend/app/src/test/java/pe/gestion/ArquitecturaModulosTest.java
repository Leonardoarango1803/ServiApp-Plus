package pe.gestion;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/** Tarea 13.1: los módulos solo dependen de la API pública de otros módulos y no forman ciclos. */
class ArquitecturaModulosTest {

    @Test
    void losModulosRespetanSusLimites() {
        ApplicationModules.of(GestionApplication.class).verify();
    }
}
