package pe.gestion.precios.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;
import pe.gestion.compartido.api.AccesoModulo;
import pe.gestion.compartido.api.PreciosConsulta;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.Cambios;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.precios.datos.PrecioProgramado;
import pe.gestion.precios.datos.PrecioSede;
import pe.gestion.precios.datos.RepositoriosPrecios.PrecioProgramadoRepositorio;
import pe.gestion.precios.datos.RepositoriosPrecios.PrecioSedeRepositorio;

/** Precio propio opcional de un producto en una sede: fijarlo, cambiarlo, programarlo y quitarlo. */
@Service
public class PreciosSedeServicio implements PreciosConsulta {

    public record PrecioSedeDatos(BigDecimal precio, String motivo, LocalDate desde) {}

    public record ProgramadoSede(UUID id, BigDecimal precio, LocalDate desde, String motivo, UUID loteId) {}

    public record PrecioSedeVista(UUID sedeId, String sedeCodigo, String sede, BigDecimal precioBase,
                                  BigDecimal precio, UUID modificadoPor, OffsetDateTime modificadoEn,
                                  List<ProgramadoSede> programados) {}

    private final PrecioSedeRepositorio preciosSede;
    private final PrecioProgramadoRepositorio programados;
    private final CatalogoApi catalogo;
    private final SedeConsulta sedes;
    private final ObjectProvider<AccesoModulo> acceso;
    private final RegistroAuditoria auditoria;

    /**
     * Resultado de fijar el precio de una sede: si cambió y el precio propio que tenía antes (nulo si regía el base).
     */
    record Aplicado(boolean cambio, BigDecimal anterior) {
        /** Precio que regía en la sede antes del cambio: el propio o, si no tenía, el base. */
        BigDecimal vigenteAntes(BigDecimal base) {
            return anterior != null ? anterior : base;
        }
    }

    PreciosSedeServicio(PrecioSedeRepositorio preciosSede, PrecioProgramadoRepositorio programados,
                        CatalogoApi catalogo, SedeConsulta sedes, ObjectProvider<AccesoModulo> acceso,
                        RegistroAuditoria auditoria) {
        this.auditoria = auditoria;
        this.preciosSede = preciosSede;
        this.programados = programados;
        this.catalogo = catalogo;
        this.sedes = sedes;
        this.acceso = acceso;
    }

    private ProductoInfo producto(UUID id) {
        return catalogo.producto(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Producto no encontrado"));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, BigDecimal> preciosDeSede(UUID sedeId, Collection<UUID> productoIds) {
        if (sedeId == null || productoIds == null || productoIds.isEmpty()) {
            return Map.of();
        }
        AccesoModulo a = acceso.getIfAvailable();
        if (a != null && !a.activo(Modulos.PRECIOS)) {
            return Map.of();
        }
        return preciosSede.findBySedeIdAndProductoIdIn(sedeId, productoIds).stream()
                .collect(Collectors.toMap(PrecioSede::getProductoId, PrecioSede::getPrecio));
    }

    /** Precios de sede del producto en las sedes del usuario, con sus cambios programados. */
    @Transactional(readOnly = true)
    public List<PrecioSedeVista> listar(UUID productoId) {
        ProductoInfo p = producto(productoId);
        Map<UUID, List<ProgramadoSede>> pendientes = programados
                .findByProductoIdAndEstadoOrderByDesdeAsc(productoId, PrecioProgramado.PENDIENTE).stream()
                .filter(x -> x.getSedeId() != null && sedes.tieneAcceso(x.getSedeId()))
                .collect(Collectors.groupingBy(PrecioProgramado::getSedeId, Collectors.mapping(
                        x -> new ProgramadoSede(x.getId(), x.getPrecio(), x.getDesde(), x.getMotivo(), x.getLoteId()),
                        Collectors.toList())));
        Map<UUID, PrecioSede> propios = preciosSede.findByProductoId(productoId).stream()
                .filter(x -> sedes.tieneAcceso(x.getSedeId()))
                .collect(Collectors.toMap(PrecioSede::getSedeId, x -> x));
        java.util.Set<UUID> conDatos = new java.util.HashSet<>(propios.keySet());
        conDatos.addAll(pendientes.keySet());
        return conDatos.stream().map(s -> {
            PrecioSede x = propios.get(s);
            return new PrecioSedeVista(s, sedes.codigo(s), sedes.nombre(s), p.precioPuesto(),
                    x == null ? null : x.getPrecio(), x == null ? null : x.getModificadoPor(),
                    x == null ? null : x.getModificadoEn(), pendientes.getOrDefault(s, List.of()));
        }).sorted(Comparator.comparing(v -> v.sedeCodigo() == null ? "" : v.sedeCodigo())).toList();
    }

    /** Sin fecha o con la de hoy fija el precio ya; con una fecha futura lo programa. */
    @Transactional
    public List<PrecioSedeVista> fijar(UUID productoId, UUID sedeId, PrecioSedeDatos d) {
        ProductoInfo p = producto(productoId);
        sedes.resolverParaEscribir(requerida(sedeId));
        if (d == null || d.precio() == null || d.precio().signum() <= 0) {
            throw ErrorNegocio.validacion("precio", "El precio de la sede debe ser mayor que cero");
        }
        BigDecimal precio = d.precio().setScale(2, RoundingMode.HALF_UP);
        if (precio.signum() <= 0) {
            throw ErrorNegocio.validacion("precio", "El precio de la sede debe ser mayor que cero");
        }
        LocalDate hoy = Fechas.hoy();
        String motivo = PreciosServicio.motivo(d.motivo());
        if (d.desde() == null || d.desde().equals(hoy)) {
            Aplicado a = aplicar(productoId, sedeId, precio, CatalogoApi.ORIGEN_CAMBIO, motivo);
            if (a.cambio()) {
                auditoria.accion(PreciosServicio.precioCambiado(productoId, sedeId, a.vigenteAntes(p.precioPuesto()), precio,
                        CatalogoApi.ORIGEN_CAMBIO, motivo).detalle("precioPropioAnterior", a.anterior()));
            }
        } else {
            UUID id = programar(productoId, sedeId, precio, d.desde(), motivo, null, hoy);
            auditoria.accion(PreciosServicio.precioProgramado(id, productoId, sedeId, precio, d.desde(), motivo));
        }
        return listar(productoId);
    }

    @Transactional
    public List<PrecioSedeVista> quitar(UUID productoId, UUID sedeId, String motivo) {
        ProductoInfo p = producto(productoId);
        sedes.resolver(requerida(sedeId));
        PrecioSede x = preciosSede.findByProductoIdAndSedeId(productoId, sedeId)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("El producto no tiene precio propio en esa sede"));
        preciosSede.delete(x);
        String m = PreciosServicio.motivo(motivo);
        catalogo.registrarCambioPrecioSede(productoId, sedeId, x.getPrecio(), null, CatalogoApi.ORIGEN_CAMBIO, m);
        // Desde ahora rige el precio base en la sede.
        auditoria.accion(Accion.de(Modulos.PRECIOS, "PRECIOS.PRECIO_SEDE_QUITADO", "PRODUCTO", productoId).sede(sedeId)
                .cambios(Cambios.nuevos().de("precio", x.getPrecio(), p.precioPuesto())).detalle("motivo", m));
        return listar(productoId);
    }

    private static UUID requerida(UUID sedeId) {
        if (sedeId == null) {
            throw ErrorNegocio.validacion("sedeId", "Indique la sede");
        }
        return sedeId;
    }

    /** Precio vigente del producto en la sede: el propio o, si no hay, el base. */
    BigDecimal vigente(ProductoInfo p, UUID sedeId) {
        return preciosSede.findByProductoIdAndSedeId(p.id(), sedeId).map(PrecioSede::getPrecio).orElse(p.precioPuesto());
    }

    /** Fija el precio de la sede sin revisar acceso (lo usan los cambios programados y los lotes). */
    Aplicado aplicar(UUID productoId, UUID sedeId, BigDecimal precio, String origen, String motivo) {
        BigDecimal nuevo = precio.setScale(2, RoundingMode.HALF_UP);
        PrecioSede x = preciosSede.findByProductoIdAndSedeId(productoId, sedeId).orElse(null);
        BigDecimal anterior = x == null ? null : x.getPrecio();
        if (anterior != null && anterior.compareTo(nuevo) == 0) {
            return new Aplicado(false, anterior);
        }
        UUID usuario = UsuarioActual.id().orElse(null);
        if (x == null) {
            preciosSede.save(new PrecioSede(productoId, sedeId, nuevo, usuario));
        } else {
            x.cambiar(nuevo, usuario);
        }
        catalogo.registrarCambioPrecioSede(productoId, sedeId, anterior, nuevo, origen, motivo);
        return new Aplicado(true, anterior);
    }

    UUID programar(UUID productoId, UUID sedeId, BigDecimal precio, LocalDate desde, String motivo, UUID loteId,
                   LocalDate hoy) {
        if (desde.isBefore(hoy)) {
            throw ErrorNegocio.validacion("desde", "La fecha del cambio no puede ser anterior a hoy");
        }
        if (programados.pendienteEn(productoId, desde, sedeId)) {
            throw new ErrorNegocio(org.springframework.http.HttpStatus.CONFLICT,
                    PreciosServicio.PRECIO_PROGRAMADO_DUPLICADO,
                    "El producto ya tiene un cambio de precio programado para el " + desde
                            + (sedeId == null ? "" : " en esa sede"))
                    .con("productoId", productoId).con("desde", desde);
        }
        return programados.save(new PrecioProgramado(productoId, sedeId, precio, desde, motivo, loteId,
                UsuarioActual.id().orElse(null))).getId();
    }
}
