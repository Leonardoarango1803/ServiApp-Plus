package pe.gestion.mesaayuda.servicio;

import pe.gestion.compartido.seguridad.UsuarioActual;

/** Permisos de la mesa de ayuda del usuario actual. */
final class Permisos {

    static final String CONFIGURAR = "MESA_AYUDA:CONFIGURAR";
    static final String ATENDER = "MESA_AYUDA:ATENDER";
    static final String SUPERVISAR = "MESA_AYUDA:SUPERVISAR";

    private Permisos() {}

    static boolean supervisa() {
        return UsuarioActual.permisos().contains(SUPERVISAR);
    }

    static boolean atiende() {
        return UsuarioActual.permisos().contains(ATENDER) || supervisa();
    }
}
