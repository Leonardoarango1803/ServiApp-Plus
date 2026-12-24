package pe.gestion.compartido.api;

import java.util.Set;

/** Permisos que existen en el catálogo de módulos de la plataforma: los únicos que admite un rol de empresa. */
public interface CatalogoPermisos {

    /** Todos los permisos de todos los módulos del catálogo, contratados o no. */
    Set<String> todos();
}
