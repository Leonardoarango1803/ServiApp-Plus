package pe.gestion.compras.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.compartido.api.Pagina;
import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compras.datos.Proveedor;
import pe.gestion.compras.datos.RepositoriosCompras.CompraLineaRepositorio;
import pe.gestion.compras.datos.RepositoriosCompras.ProveedorRepositorio;

/** Proveedores de la empresa: registro, edición, desactivación, búsqueda e historial de costos por producto. */
@Service
public class ProveedoresServicio {

    private static final UUID NINGUNO = new UUID(0, 0);

    public record ProveedorDatos(String nombre, String tipoDocumento, String numeroDocumento, String telefono,
                                 String whatsapp, String contacto, String lugar, Integer plazoCreditoDias,
                                 String notas) {}

    /**
     * {@code deuda}: solo para quien tiene COMPRAS:VER o COMPRAS:PAGAR, como las cuentas por pagar; para los demás el
     * campo falta, no llega en cero (cambio ocultar-deuda-de-proveedores).
     */
    public record ProveedorVista(UUID id, String nombre, String tipoDocumento, String numeroDocumento, String telefono,
                                 String whatsapp, String contacto, String lugar, int plazoCreditoDias, String notas,
                                 boolean activo,
                                 @com.fasterxml.jackson.annotation.JsonInclude(
                                         com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
                                 BigDecimal deuda) {}

    public record CostoProveedor(UUID proveedorId, String proveedor, LocalDate fecha, BigDecimal costoUnitario,
                                 UUID compraId) {}

    public record HistorialCostos(UUID productoId, String codigo, String nombre, List<CostoProveedor> ultimos,
                                  List<CostoProveedor> historial) {}

    private final ProveedorRepositorio proveedores;
    private final SoporteCompras soporte;
    private final SedeConsulta sedes;
    private final CompraLineaRepositorio lineas;
    private final Parametros parametros;
    private final CatalogoApi catalogo;

    ProveedoresServicio(ProveedorRepositorio proveedores, SoporteCompras soporte, SedeConsulta sedes,
                        CompraLineaRepositorio lineas, Parametros parametros, CatalogoApi catalogo) {
        this.proveedores = proveedores;
        this.soporte = soporte;
        this.sedes = sedes;
        this.lineas = lineas;
        this.parametros = parametros;
        this.catalogo = catalogo;
    }

    private void aplicar(Proveedor p, ProveedorDatos d) {
        String nombre = SoporteCompras.largo(SoporteCompras.obligatorio(d.nombre(), "nombre",
                "El nombre del proveedor es obligatorio"), 200, "nombre");
        String numero = SoporteCompras.texto(d.numeroDocumento());
        String tipo = SoporteCompras.texto(d.tipoDocumento());
        if (numero != null) {
            if (tipo == null) {
                tipo = numero.length() == 11 ? "RUC" : "DNI";
            }
            tipo = tipo.toUpperCase();
            if ("RUC".equals(tipo) && !numero.matches("(10|15|17|20)\\d{9}")) {
                throw ErrorNegocio.validacion("numeroDocumento", "El RUC debe tener 11 dígitos y empezar con 10, 15, 17 o 20");
            }
            if ("DNI".equals(tipo) && !numero.matches("\\d{8}")) {
                throw ErrorNegocio.validacion("numeroDocumento", "El DNI debe tener 8 dígitos");
            }
            if (!"RUC".equals(tipo) && !"DNI".equals(tipo)) {
                throw ErrorNegocio.validacion("tipoDocumento", "El tipo de documento debe ser RUC o DNI");
            }
        } else {
            tipo = null;
        }
        UUID id = p.getId() == null ? NINGUNO : p.getId();
        if (proveedores.nombreEnUso(nombre, id)) {
            throw ErrorNegocio.conflicto("Ya existe un proveedor activo llamado " + nombre);
        }
        if (numero != null && proveedores.documentoEnUso(numero, id)) {
            throw ErrorNegocio.conflicto("Ya existe un proveedor activo con el documento " + numero);
        }
        if (d.plazoCreditoDias() != null && d.plazoCreditoDias() < 0) {
            throw ErrorNegocio.validacion("plazoCreditoDias", "El plazo de crédito no puede ser negativo");
        }
        p.setNombre(nombre);
        p.setTipoDocumento(tipo);
        p.setNumeroDocumento(numero);
        p.setTelefono(SoporteCompras.largo(SoporteCompras.texto(d.telefono()), 30, "telefono"));
        p.setWhatsapp(SoporteCompras.largo(SoporteCompras.texto(d.whatsapp()), 30, "whatsapp"));
        p.setContacto(SoporteCompras.largo(SoporteCompras.texto(d.contacto()), 120, "contacto"));
        p.setLugar(SoporteCompras.largo(SoporteCompras.texto(d.lugar()), 300, "lugar"));
        p.setNotas(SoporteCompras.largo(SoporteCompras.texto(d.notas()), 500, "notas"));
        if (d.plazoCreditoDias() != null) {
            p.setPlazoCreditoDias(d.plazoCreditoDias());
        } else if (p.getPlazoCreditoDias() == null) {
            p.setPlazoCreditoDias(parametros.entero(Parametros.PLAZO_CREDITO_PROVEEDOR, null, 15));
        }
    }

    @Transactional
    public ProveedorVista registrar(ProveedorDatos d) {
        Proveedor p = new Proveedor();
        aplicar(p, d);
        return vista(proveedores.saveAndFlush(p));
    }

    @Transactional
    public ProveedorVista editar(UUID id, ProveedorDatos d) {
        Proveedor p = buscar(id);
        aplicar(p, d);
        return vista(proveedores.saveAndFlush(p));
    }

    @Transactional
    public ProveedorVista activar(UUID id, boolean activo) {
        Proveedor p = buscar(id);
        if (activo && !p.isActivo()) {
            if (proveedores.nombreEnUso(p.getNombre(), p.getId())) {
                throw ErrorNegocio.conflicto("Ya existe un proveedor activo llamado " + p.getNombre());
            }
            if (p.getNumeroDocumento() != null && proveedores.documentoEnUso(p.getNumeroDocumento(), p.getId())) {
                throw ErrorNegocio.conflicto("Ya existe un proveedor activo con el documento " + p.getNumeroDocumento());
            }
        }
        p.setActivo(activo);
        return vista(proveedores.saveAndFlush(p));
    }

    private Proveedor buscar(UUID id) {
        return proveedores.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Proveedor no encontrado"));
    }

    @Transactional(readOnly = true)
    public ProveedorVista consultar(UUID id) {
        return vista(buscar(id));
    }

    @Transactional(readOnly = true)
    public Pagina<ProveedorVista> buscar(String texto, Boolean activo, int pagina, int tamano) {
        if (pagina < 0 || tamano < 1 || tamano > 200) {
            throw ErrorNegocio.validacion("tamano", "Página desde 0 y tamaño entre 1 y 200");
        }
        String t = SoporteCompras.texto(texto);
        return Pagina.de(proveedores.buscar(t == null ? null : "%" + t.toLowerCase() + "%", activo,
                PageRequest.of(pagina, tamano)), this::vista);
    }

    ProveedorVista vista(Proveedor p) {
        return new ProveedorVista(p.getId(), p.getNombre(), p.getTipoDocumento(), p.getNumeroDocumento(),
                p.getTelefono(), p.getWhatsapp(), p.getContacto(), p.getLugar(), p.getPlazoCreditoDias(),
                p.getNotas(), p.isActivo(),
                SoporteCompras.tiene("COMPRAS:VER", "COMPRAS:PAGAR") ? soporte.deuda(p.getId()) : null);
    }

    /**
     * Último costo con cada proveedor y el historial del producto en las sedes del usuario, del más reciente al más
     * antiguo.
     */
    @Transactional(readOnly = true)
    public HistorialCostos historialCostos(UUID productoId) {
        CatalogoApi.ProductoInfo producto = catalogo.producto(productoId)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Producto no encontrado"));
        Map<UUID, String> nombres = new LinkedHashMap<>();
        List<CostoProveedor> historial = new ArrayList<>();
        Optional<Set<UUID>> propias = sedes.accesibles();
        for (Object[] f : lineas.historialCostos(productoId, propias.isEmpty(), SoporteCompras.enConsulta(propias))) {
            UUID prov = (UUID) f[1];
            String nombre = prov == null ? "Sin proveedor"
                    : nombres.computeIfAbsent(prov, x -> proveedores.findById(x).map(Proveedor::getNombre).orElse(null));
            LocalDate fecha = f[2] instanceof java.sql.Date sd ? sd.toLocalDate() : (LocalDate) f[2];
            historial.add(new CostoProveedor(prov, nombre, fecha, (BigDecimal) f[3], (UUID) f[4]));
        }
        Map<String, CostoProveedor> ultimos = new LinkedHashMap<>();
        for (CostoProveedor c : historial) {
            ultimos.putIfAbsent(Objects.toString(c.proveedorId()), c);
        }
        return new HistorialCostos(producto.id(), producto.codigo(), producto.nombre(),
                new ArrayList<>(ultimos.values()), historial);
    }
}
