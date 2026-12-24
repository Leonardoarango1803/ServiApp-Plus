package pe.gestion.tiendaweb.proteccion;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.tiendaweb.datos.Pedidos.Rechazo;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.RechazoRepositorio;

/** Registra cada rechazo por abuso con su motivo y el teléfono enmascarado, aunque la solicitud falle después. */
@Component
public class Rechazos {

    private final RechazoRepositorio rechazos;

    Rechazos(RechazoRepositorio rechazos) {
        this.rechazos = rechazos;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void registrar(String motivo, String telefono) {
        rechazos.save(new Rechazo(motivo, enmascarar(telefono)));
    }

    /** {@code +51 9** *** 678}; nulo si no parece un teléfono. */
    public static String enmascarar(String telefono) {
        if (telefono == null || !telefono.matches("\\+51\\d{9}")) return null;
        return "+51 " + telefono.charAt(3) + "** *** " + telefono.substring(9);
    }
}
