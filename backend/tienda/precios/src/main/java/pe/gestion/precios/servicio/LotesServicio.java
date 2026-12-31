package pe.gestion.precios.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.precios.datos.PrecioLote;
import pe.gestion.precios.datos.RepositoriosPrecios.PrecioLoteRepositorio;

/** Cambio de precios de varios productos con un porcentaje o con el precio sugerido: simulación y aplicación. */
@Service
public class LotesServicio {

    public static final String PORCENTAJE = "PORCENTAJE";
    public static final String SUGERIDO = "SUGERIDO";
    public static final String SIN_CAMBIO = "SIN_CAMBIO";
    /** Productos del lote que se detallan en la auditoría; el resto queda en el historial de precios. */
    static final int MAX_PRODUCTOS_AUDITORIA = 200;
    /** Porcentaje máximo de un cambio en lote: multiplica el precio por 11. */
    static final BigDecimal MAXIMO_PORCENTAJE = BigDecimal.valueOf(1000);

    /** {@code sedeId}: cambia el precio de esa sede, partiendo del vigente en ella; vacío = precio base. */
    public record LoteDatos(UUID categoriaId, List<UUID> productoIds, String modo, BigDecimal porcentaje,
                            LocalDate desde, String motivo, UUID sedeId) {}

    public record LineaLote(UUID productoId, String codigo, String nombre, BigDecimal precioActual,
                            BigDecimal precioNuevo, BigDecimal costoBase, BigDecimal margenActual,
                            BigDecimal margenNuevo, boolean cambia, String motivo) {}

    public record ResultadoLote(UUID loteId, String modo, BigDecimal porcentaje, LocalDate desde, boolean programado,
                                int cambian, int omitidos, List<LineaLote> productos, UUID sedeId) {}

    private final CatalogoApi catalogo;
    private final MargenesServicio margenes;
    private final PreciosServicio precios;
    private final PrecioLoteRepositorio lotes;
    private final PreciosSedeServicio preciosSede;
    private final pe.gestion.compartido.api.SedeConsulta sedes;
    private final RegistroAuditoria auditoria;

    LotesServicio(CatalogoApi catalogo, MargenesServicio margenes, PreciosServicio precios, PrecioLoteRepositorio lotes,
                  PreciosSedeServicio preciosSede, pe.gestion.compartido.api.SedeConsulta sedes,
                  RegistroAuditoria auditoria) {
        this.auditoria = auditoria;
        this.preciosSede = preciosSede;
        this.sedes = sedes;
        this.catalogo = catalogo;
        this.margenes = margenes;
        this.precios = precios;
        this.lotes = lotes;
    }

    @Transactional(readOnly = true)
    public ResultadoLote simular(LoteDatos d) {
        return calcular(d, Fechas.hoy());
    }

    @Transactional
    public ResultadoLote aplicar(LoteDatos d) {
        LocalDate hoy = Fechas.hoy();
        ResultadoLote r = calcular(d, hoy);
        if (r.cambian() == 0) {
            throw ErrorNegocio.regla("LOTE_SIN_CAMBIOS", "Ningún producto del lote cambia de precio");
        }
        String motivo = PreciosServicio.motivo(d.motivo());
        Map<String, Object> criterio = new LinkedHashMap<>();
        if (d.categoriaId() != null) criterio.put("categoriaId", d.categoriaId().toString());
        else criterio.put("productoIds", d.productoIds().stream().map(UUID::toString).toList());
        PrecioLote lote = lotes.saveAndFlush(new PrecioLote(r.modo(), r.porcentaje(), r.desde(), criterio, r.cambian(),
                motivo, UsuarioActual.id().orElse(null)));
        UUID sede = r.sedeId();
        lote.setSedeId(sede);
        List<Map<String, Object>> productos = new ArrayList<>();
        for (LineaLote l : r.productos()) {
            if (!l.cambia()) continue;
            if (productos.size() < MAX_PRODUCTOS_AUDITORIA) {
                Map<String, Object> linea = new LinkedHashMap<>();
                linea.put("productoId", l.productoId().toString());
                linea.put("antes", l.precioActual());
                linea.put("despues", l.precioNuevo());
                productos.add(linea);
            }
            if (r.programado()) {
                preciosSede.programar(l.productoId(), sede, l.precioNuevo(), r.desde(), motivo, lote.getId(), hoy);
            } else if (sede != null) {
                preciosSede.aplicar(l.productoId(), sede, l.precioNuevo(), CatalogoApi.ORIGEN_LOTE, motivo);
            } else {
                catalogo.cambiarPrecio(l.productoId(), l.precioNuevo(), CatalogoApi.ORIGEN_LOTE, motivo);
            }
        }
        auditoria.accion(Accion.de(Modulos.PRECIOS, "PRECIOS.LOTE_APLICADO", "LOTE_PRECIOS", lote.getId()).sede(sede)
                .detalle("modo", r.modo()).detalle("porcentaje", r.porcentaje())
                .detalle("desde", r.desde() == null ? null : r.desde().toString()).detalle("programado", r.programado())
                .detalle("criterio", criterio).detalle("cambian", r.cambian()).detalle("motivo", motivo)
                .detalle("productos", productos));
        return new ResultadoLote(lote.getId(), r.modo(), r.porcentaje(), r.desde(), r.programado(), r.cambian(),
                r.omitidos(), r.productos(), sede);
    }

    private ResultadoLote calcular(LoteDatos d, LocalDate hoy) {
        if (d == null) throw ErrorNegocio.validacion("modo", "Faltan los datos del lote");
        boolean porCategoria = d.categoriaId() != null;
        boolean porLista = d.productoIds() != null && !d.productoIds().isEmpty();
        if (porCategoria == porLista) {
            throw ErrorNegocio.validacion("categoriaId", "Indique una categoría o una lista de productos, no ambas");
        }
        if (!PORCENTAJE.equals(d.modo()) && !SUGERIDO.equals(d.modo())) {
            throw ErrorNegocio.validacion("modo", "El modo debe ser PORCENTAJE o SUGERIDO");
        }
        if (PORCENTAJE.equals(d.modo()) && (d.porcentaje() == null || d.porcentaje().signum() == 0
                || d.porcentaje().compareTo(BigDecimal.valueOf(-100)) <= 0
                || d.porcentaje().compareTo(MAXIMO_PORCENTAJE) > 0)) {
            throw ErrorNegocio.validacion("porcentaje",
                    "El porcentaje debe ser distinto de 0, mayor que -100 y de hasta 1000");
        }
        if (d.desde() != null && d.desde().isBefore(hoy)) {
            throw ErrorNegocio.validacion("desde", "La fecha del cambio no puede ser anterior a hoy");
        }
        UUID sede = d.sedeId() == null ? null : sedes.resolverParaEscribir(d.sedeId());
        Map<UUID, BigDecimal> deSede = Map.of();
        List<ProductoInfo> seleccion;
        Tarifario t;
        if (porCategoria) {
            List<ProductoInfo> activos = catalogo.activos();
            t = margenes.tarifario(activos.stream().map(ProductoInfo::id).toList());
            if (!t.existeCategoria(d.categoriaId())) {
                throw ErrorNegocio.validacion("categoriaId", "Categoría no válida");
            }
            Set<UUID> categorias = t.descendientes(d.categoriaId());
            seleccion = activos.stream().filter(p -> p.categoriaId() != null && categorias.contains(p.categoriaId()))
                    .toList();
        } else {
            Map<UUID, ProductoInfo> encontrados = catalogo.productos(d.productoIds());
            for (UUID id : d.productoIds()) {
                if (!encontrados.containsKey(id)) {
                    throw ErrorNegocio.validacion("productoIds", "Producto no encontrado: " + id);
                }
            }
            seleccion = new ArrayList<>(encontrados.values());
            t = margenes.tarifario(encontrados.keySet());
        }
        if (sede != null) {
            deSede = preciosSede.preciosDeSede(sede, seleccion.stream().map(ProductoInfo::id).toList());
        }
        List<LineaLote> lineas = new ArrayList<>();
        int cambian = 0;
        for (ProductoInfo p : seleccion.stream().sorted(Comparator.comparing(ProductoInfo::nombre)).toList()) {
            Tarifario.Calculo c = t.calcular(p);
            // Nulo si el producto no tiene precio base ni de la sede: el sugerido lo completa, un porcentaje no.
            BigDecimal actual = deSede.getOrDefault(p.id(), p.precioPuesto());
            BigDecimal nuevo = SUGERIDO.equals(d.modo()) ? c.precioSugerido() : actual == null ? null
                    : CalculoPrecio.conPorcentaje(actual, d.porcentaje(), t.redondeo());
            String motivo = null;
            if (nuevo == null) motivo = SUGERIDO.equals(d.modo()) ? Tarifario.SIN_COSTO : Tarifario.SIN_PRECIO;
            else if (actual != null && nuevo.compareTo(actual) == 0) motivo = SIN_CAMBIO;
            else if (sede != null && nuevo.signum() <= 0) motivo = SIN_CAMBIO;
            boolean cambia = motivo == null;
            if (cambia) cambian++;
            lineas.add(new LineaLote(p.id(), p.codigo(), p.nombre(), actual, nuevo, c.costoBase(),
                    sede == null ? c.margenReal() : CalculoPrecio.margen(actual, c.costoBase()),
                    nuevo == null ? null : CalculoPrecio.margen(nuevo, c.costoBase()), cambia, motivo));
        }
        boolean programado = d.desde() != null && d.desde().isAfter(hoy);
        return new ResultadoLote(null, d.modo(), PORCENTAJE.equals(d.modo()) ? d.porcentaje() : null,
                programado ? d.desde() : null, programado, cambian, lineas.size() - cambian, lineas, sede);
    }
}
