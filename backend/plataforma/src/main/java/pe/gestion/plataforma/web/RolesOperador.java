package pe.gestion.plataforma.web;

/** Expresiones de {@code @PreAuthorize} por rol de operador; ADMIN entra en todas. */
final class RolesOperador {

    static final String ADMIN = "hasAuthority('PLATAFORMA:ADMIN')";
    static final String TODOS = "hasAnyAuthority('PLATAFORMA:ADMIN','PLATAFORMA:SOPORTE','PLATAFORMA:VENTAS')";
    static final String VENTAS = "hasAnyAuthority('PLATAFORMA:ADMIN','PLATAFORMA:VENTAS')";
    static final String SOPORTE = "hasAnyAuthority('PLATAFORMA:ADMIN','PLATAFORMA:SOPORTE')";

    private RolesOperador() {}
}
