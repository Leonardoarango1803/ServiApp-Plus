package pe.gestion.compartido.api;

import java.util.List;
import java.util.Optional;

/**
 * Catálogo de proveedores de facturación electrónica (OSE/PSE) que ofrece la plataforma. Lo implementa plataforma
 * sobre {@code plataforma.proveedor_facturacion}; lo consulta el módulo de facturación. Un ADMIN activa y desactiva
 * cada proveedor: uno desactivado no acepta cuentas ni comprobantes nuevos, pero lo ya enviado se sigue consultando.
 */
public interface CatalogoProveedoresFacturacion {

    /**
     * Proveedor del catálogo: credenciales que pide (nombres, en orden), modos que admite (PRUEBA, PRODUCCION), si
     * espera que la plataforma arme el resumen diario de boletas y si está activo.
     */
    record Proveedor(String codigo, String nombre, List<String> credenciales, List<String> modos,
                     boolean resumenPorPlataforma, boolean activo) {

        public boolean admite(String modo) {
            return modos.contains(modo);
        }
    }

    List<Proveedor> listar();

    Optional<Proveedor> proveedor(String codigo);
}
