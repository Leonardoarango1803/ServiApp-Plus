package pe.gestion.facturacion.proveedores;

/** El proveedor rechazó las credenciales de la cuenta; el mensaje es el del proveedor, sin credenciales. */
public class CredencialesRechazadas extends RuntimeException {
    public CredencialesRechazadas(String mensaje) {
        super(mensaje);
    }
}
