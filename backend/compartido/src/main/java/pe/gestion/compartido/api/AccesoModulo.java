package pe.gestion.compartido.api;

/** Indica si un módulo tiene acceso efectivo en la empresa actual. Lo implementa plataforma. */
public interface AccesoModulo {

    boolean activo(String modulo);
}
