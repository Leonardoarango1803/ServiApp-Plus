package pe.gestion;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Punto de arranque: ensambla todos los módulos en un único desplegable. */
@SpringBootApplication(exclude = FlywayAutoConfiguration.class)
@EnableScheduling
public class GestionApplication {

    public static void main(String[] args) {
        SpringApplication.run(GestionApplication.class, args);
    }
}
