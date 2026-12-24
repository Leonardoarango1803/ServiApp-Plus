package pe.gestion.compartido.persistencia;

import java.util.UUID;

/** Indica el nombre de la base de datos de una empresa. Lo implementa el módulo plataforma. */
public interface ResolutorBaseDatos {

    String nombreBaseDatos(UUID empresaId);
}
