package pe.gestion.compartido.api;

import java.util.List;
import java.util.UUID;

/** Empresas operables de la plataforma, para tareas programadas por empresa. Lo implementa plataforma. */
public interface EmpresasActivas {

    List<UUID> activas();
}
