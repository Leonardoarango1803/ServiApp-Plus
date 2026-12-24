package pe.gestion.facturacion.proveedores;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import pe.gestion.compartido.api.CatalogoProveedoresFacturacion;
import pe.gestion.compartido.api.CatalogoProveedoresFacturacion.Proveedor;
import pe.gestion.compartido.error.ErrorNegocio;

/**
 * Implementaciones de {@link ProveedorFacturacion} registradas como beans, por código, junto con el catálogo de la
 * plataforma. Un proveedor es <em>disponible</em> (para conectar cuentas y enviar comprobantes nuevos) si tiene
 * implementación y está activo en el catálogo; para consultar lo ya enviado basta la implementación.
 */
@Component
public class RegistroProveedores {

    /** Proveedor disponible: su fila del catálogo y su implementación. */
    public record Disponible(Proveedor catalogo, ProveedorFacturacion implementacion) {}

    private final Map<String, ProveedorFacturacion> porCodigo;
    private final CatalogoProveedoresFacturacion catalogo;

    RegistroProveedores(List<ProveedorFacturacion> proveedores, CatalogoProveedoresFacturacion catalogo) {
        this.porCodigo = proveedores.stream().collect(Collectors.toUnmodifiableMap(ProveedorFacturacion::codigo,
                Function.identity()));
        this.catalogo = catalogo;
    }

    /** Proveedores activos del catálogo que tienen implementación. */
    public List<Disponible> disponibles() {
        return catalogo.listar().stream().filter(Proveedor::activo)
                .flatMap(p -> implementacion(p.codigo()).stream().map(impl -> new Disponible(p, impl))).toList();
    }

    /** El proveedor, si tiene implementación y está activo en el catálogo. */
    public Optional<Disponible> disponible(String codigo) {
        if (codigo == null) {
            return Optional.empty();
        }
        return catalogo.proveedor(codigo).filter(Proveedor::activo)
                .flatMap(p -> implementacion(codigo).map(impl -> new Disponible(p, impl)));
    }

    /** Como {@link #disponible}, o 422 {@code PROVEEDOR_NO_DISPONIBLE}. */
    public Disponible disponibleRequerido(String codigo) {
        return disponible(codigo).orElseThrow(() -> ErrorNegocio.regla("PROVEEDOR_NO_DISPONIBLE",
                "El proveedor de facturación " + codigo + " no está disponible"));
    }

    /**
     * Implementación del proveedor para consultar lo que ya se le envió (estado de un comprobante, tickets de
     * resúmenes y bajas), aunque un ADMIN lo haya desactivado en el catálogo: lo enviado se sigue consultando hasta
     * su estado final. No sirve para enviar comprobantes nuevos: para eso, {@link #disponible}.
     */
    public Optional<ProveedorFacturacion> paraConsultar(String codigo) {
        return implementacion(codigo);
    }

    /** Fila del catálogo, activa o no. */
    public Optional<Proveedor> catalogo(String codigo) {
        return codigo == null ? Optional.empty() : catalogo.proveedor(codigo);
    }

    private Optional<ProveedorFacturacion> implementacion(String codigo) {
        return Optional.ofNullable(codigo).map(porCodigo::get);
    }
}
