package pe.gestion.plataforma.web;

import pe.gestion.auth.AccesosApi.Entrega;

/** Pedido de otro acceso; sin cuerpo o sin entrega, va por correo. */
record NuevoAcceso(Entrega entrega) {

    static Entrega entrega(NuevoAcceso s) {
        return Entrega.oPorDefecto(s == null ? null : s.entrega());
    }
}
