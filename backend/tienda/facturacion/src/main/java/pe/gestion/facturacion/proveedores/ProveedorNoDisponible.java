package pe.gestion.facturacion.proveedores;

/**
 * El proveedor no respondió o falló al comunicarse (red, tiempo de espera, error 5xx). El comprobante, resumen o baja
 * sigue PENDIENTE y se reintenta. El mensaje no debe llevar credenciales.
 */
public class ProveedorNoDisponible extends RuntimeException {
    public ProveedorNoDisponible(String mensaje) {
        super(mensaje);
    }
}
