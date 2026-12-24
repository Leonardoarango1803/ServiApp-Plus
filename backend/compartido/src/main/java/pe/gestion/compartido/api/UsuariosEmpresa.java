package pe.gestion.compartido.api;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Usuarios activos de la empresa actual con sus permisos, fuera de una solicitud. Lo implementa auth. */
public interface UsuariosEmpresa {

    record Destinatario(UUID id, String nombre, String correo, Set<String> permisos) {}

    List<Destinatario> activos();
}
