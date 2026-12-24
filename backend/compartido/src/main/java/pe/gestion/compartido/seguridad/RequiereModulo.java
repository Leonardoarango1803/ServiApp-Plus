package pe.gestion.compartido.seguridad;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marca un controlador u operación como perteneciente a un módulo. La operación solo
 * se permite si el módulo tiene acceso efectivo en la empresa del usuario.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface RequiereModulo {
    /** Código del módulo, por ejemplo VENTAS. */
    String value();
}
