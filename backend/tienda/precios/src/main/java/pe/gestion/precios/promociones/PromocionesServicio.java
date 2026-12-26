package pe.gestion.precios.promociones;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.CatalogoApi.CategoriaInfo;
import pe.gestion.compartido.api.PromocionesVenta;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.Cambios;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.precios.PreciosApi.EscalaDatos;
import pe.gestion.precios.PreciosApi.PromocionDatos;
import pe.gestion.precios.PreciosApi.PromocionSimulada;
import pe.gestion.precios.datos.Promocion;
import pe.gestion.precios.datos.RepositoriosPrecios.PromocionRepositorio;
import pe.gestion.precios.datos.RepositoriosPrecios.UsoPromocionRepositorio;

/** Registro, edición, pausa y consulta de promociones con vigencia. */
@Service
public class PromocionesServicio {

    public static final String PROMOCION_CON_USOS = "PROMOCION_CON_USOS";
    static final Set<String> TIPOS = Set.of(Promocion.DESCUENTO, Promocion.NXM, Promocion.PRECIO_CANTIDAD,
            Promocion.PRECIO_OFERTA);
    static final Map<String, DayOfWeek> DIAS = new LinkedHashMap<>();
    static {
        DIAS.put("LUNES", DayOfWeek.MONDAY);
        DIAS.put("MARTES", DayOfWeek.TUESDAY);
        DIAS.put("MIERCOLES", DayOfWeek.WEDNESDAY);
        DIAS.put("JUEVES", DayOfWeek.THURSDAY);
        DIAS.put("VIERNES", DayOfWeek.FRIDAY);
        DIAS.put("SABADO", DayOfWeek.SATURDAY);
        DIAS.put("DOMINGO", DayOfWeek.SUNDAY);
    }


    public record PromocionVista(UUID id, String nombre, String tipo, BigDecimal porcentaje, BigDecimal monto,
                                 Integer lleva, Integer paga, LocalDate desde, LocalDate hasta, List<String> dias,
                                 List<UUID> productos, List<UUID> categorias, List<UUID> sedes,
                                 List<EscalaDatos> escalas, String estado, boolean vigenteHoy, boolean conUsos,
                                 List<UUID> modelos, List<String> canales, BigDecimal precioOferta,
                                 LocalTime horaDesde, LocalTime horaHasta, BigDecimal cupo, BigDecimal cupoRestante,
                                 BigDecimal maxPorPedido, UUID campanaId) {}

    private final PromocionRepositorio promociones;
    private final UsoPromocionRepositorio usos;
    private final CatalogoApi catalogo;
    private final SedeConsulta sedes;
    private final PromocionesVenta motor;
    private final RegistroAuditoria auditoria;

    PromocionesServicio(PromocionRepositorio promociones, UsoPromocionRepositorio usos, CatalogoApi catalogo,
                        SedeConsulta sedes, PromocionesVenta motor, RegistroAuditoria auditoria) {
        this.auditoria = auditoria;
        this.motor = motor;
        this.promociones = promociones;
        this.usos = usos;
        this.catalogo = catalogo;
        this.sedes = sedes;
    }

    // ---------- Sedes ----------

    /** Se ve la promoción sin sedes (de toda la empresa) y la que incluye alguna del usuario. */
    public static boolean visible(Promocion p, SedeConsulta sedes) {
        return p.getSedes().isEmpty() || p.getSedes().stream().anyMatch(sedes::tieneAcceso);
    }

    /**
     * Regla D5 de limitar-ventas-por-sede: cambiar una promoción exige acceso a todas sus sedes, y a todas las de la
     * empresa si no indica ninguna. Para que baste el permiso en las de toda la empresa, se quita el primer bloque.
     */
    public static void exigirCambio(Set<UUID> sedesPromocion, SedeConsulta sedes) {
        if (sedesPromocion.isEmpty() && !sedes.accesoTotal()) {
            throw ErrorNegocio.accesoDenegado("SEDE_NO_PERMITIDA",
                    "Solo quien tiene acceso a todas las sedes cambia una promoción de toda la empresa; indique la sede");
        }
        sedesPromocion.forEach(sedes::resolver);
    }

    // ---------- Vistas ----------

    static String nombreDia(DayOfWeek d) {
        return DIAS.entrySet().stream().filter(e -> e.getValue() == d).findFirst().orElseThrow().getKey();
    }

    static List<EscalaDatos> escalasOrdenadas(Promocion p) {
        return p.getEscalas().stream().sorted(Comparator.comparing(Promocion.Escala::getDesdeCantidad))
                .map(e -> new EscalaDatos(e.getDesdeCantidad(), e.getPrecio())).toList();
    }

    PromocionVista vista(Promocion p) {
        LocalDate hoy = Fechas.hoy();
        boolean vigente = Promocion.ACTIVA.equals(p.getEstado()) && !hoy.isBefore(p.getDesde())
                && !hoy.isAfter(p.getHasta());
        return new PromocionVista(p.getId(), p.getNombre(), p.getTipo(), p.getPorcentaje(), p.getMonto(), p.getLleva(),
                p.getPaga(), p.getDesde(), p.getHasta(),
                MotorPromociones.dias(p.getDiasSemana()).stream().map(PromocionesServicio::nombreDia).toList(),
                List.copyOf(p.getProductos()), List.copyOf(p.getCategorias()), List.copyOf(p.getSedes()),
                escalasOrdenadas(p), p.getEstado(), vigente, p.getId() != null && usos.existsByPromocionId(p.getId()),
                List.copyOf(p.getModelos()), List.copyOf(p.getCanales()), p.getPrecioOferta(), p.getHoraDesde(),
                p.getHoraHasta(), p.getCupo(), p.getCupo() == null || p.getId() == null ? null
                        : motor.ofertas(List.of(p.getId())).get(p.getId()).restante(),
                p.getMaxPorPedido(), p.getCampanaId());
    }

    private Promocion entidad(UUID id) {
        return promociones.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Promoción no encontrada"));
    }

    /** Promoción que se va a cambiar: 403 si el usuario no tiene acceso a sus sedes. */
    private Promocion editable(UUID id) {
        Promocion p = entidad(id);
        exigirCambio(p.getSedes(), sedes);
        return p;
    }

    @Transactional(readOnly = true)
    public List<PromocionVista> listar(String estado, Boolean vigentes) {
        LocalDate hoy = Fechas.hoy();
        return promociones.findAllByOrderByDesdeDescNombreAsc().stream()
                .filter(p -> visible(p, sedes) && (estado == null || estado.equals(p.getEstado())))
                .map(this::vista)
                .filter(v -> vigentes == null || v.vigenteHoy() == vigentes)
                .toList();
    }

    @Transactional(readOnly = true)
    public PromocionVista consultar(UUID id) {
        Promocion p = entidad(id);
        if (!visible(p, sedes)) {
            throw ErrorNegocio.noEncontrado("Promoción no encontrada");
        }
        return vista(p);
    }

    // ---------- Registro y edición ----------

    // ---------- Auditoría ----------

    /** Campos de la promoción que se comparan en la auditoría; las fechas y horas como texto. */
    static Map<String, Object> foto(Promocion p) {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("nombre", p.getNombre());
        f.put("tipo", p.getTipo());
        f.put("porcentaje", p.getPorcentaje());
        f.put("monto", p.getMonto());
        f.put("lleva", p.getLleva());
        f.put("paga", p.getPaga());
        f.put("precioOferta", p.getPrecioOferta());
        f.put("desde", texto(p.getDesde()));
        f.put("hasta", texto(p.getHasta()));
        f.put("diasSemana", p.getDiasSemana() == null || p.getDiasSemana() == 0 ? null : p.getDiasSemana().intValue());
        f.put("horaDesde", texto(p.getHoraDesde()));
        f.put("horaHasta", texto(p.getHoraHasta()));
        f.put("cupo", p.getCupo());
        f.put("maxPorPedido", p.getMaxPorPedido());
        f.put("productos", Set.copyOf(p.getProductos()));
        f.put("categorias", Set.copyOf(p.getCategorias()));
        f.put("modelos", Set.copyOf(p.getModelos()));
        f.put("sedes", Set.copyOf(p.getSedes()));
        f.put("canales", Set.copyOf(p.getCanales()));
        f.put("escalas", escalasOrdenadas(p).stream().map(e -> e.desde().stripTrailingZeros().toPlainString() + ":"
                + e.precio().stripTrailingZeros().toPlainString()).toList());
        f.put("estado", p.getEstado());
        return f;
    }

    private static String texto(Object valor) {
        return valor == null ? null : valor.toString();
    }

    /** Campos que cambiaron entre dos fotos; sin foto anterior, todos los que tienen valor. */
    public static Cambios cambios(Map<String, Object> antes, Map<String, Object> despues) {
        Cambios c = Cambios.nuevos();
        despues.forEach((campo, valor) -> {
            Object anterior = antes == null ? null : antes.get(campo);
            if (antes == null && valor instanceof java.util.Collection<?> col && col.isEmpty()) return;
            c.de(campo, anterior, valor);
        });
        return c;
    }

    /** Acción sobre la promoción; con una sola sede, el registro queda en esa sede. */
    private void auditar(String codigo, Promocion p, Cambios cambios) {
        Accion a = Accion.de(Modulos.PRECIOS, codigo, "PROMOCION", p.getId()).cambios(cambios)
                .detalle("nombre", p.getNombre());
        if (p.getSedes().size() == 1) {
            a = a.sede(p.getSedes().iterator().next());
        }
        auditoria.accion(a);
    }

    @Transactional
    public PromocionVista crear(PromocionDatos d) {
        Promocion p = new Promocion();
        Normalizada n = validar(d);
        exigirCambio(n.sedes(), sedes);
        aplicar(p, n);
        PromocionVista v = vista(promociones.saveAndFlush(p));
        auditar("PRECIOS.PROMOCION_CREADA", p, cambios(null, foto(p)));
        return v;
    }

    @Transactional
    public PromocionVista actualizar(UUID id, PromocionDatos d) {
        Promocion p = editable(id);
        Map<String, Object> antes = foto(p);
        Normalizada n = validar(d);
        exigirCambio(n.sedes(), sedes);
        if (usos.existsByPromocionId(id)) {
            boolean mismaRegla = Objects.equals(n.tipo(), p.getTipo()) && iguales(n.porcentaje(), p.getPorcentaje())
                    && iguales(n.precioOferta(), p.getPrecioOferta()) && iguales(n.cupo(), p.getCupo())
                    && iguales(n.maxPorPedido(), p.getMaxPorPedido()) && Objects.equals(n.horaDesde(), p.getHoraDesde())
                    && Objects.equals(n.horaHasta(), p.getHoraHasta()) && n.canales().equals(p.getCanales())
                    && iguales(n.monto(), p.getMonto()) && Objects.equals(n.lleva(), p.getLleva())
                    && Objects.equals(n.paga(), p.getPaga()) && n.desde().equals(p.getDesde())
                    && Objects.equals(n.dias(), p.getDiasSemana() == null ? (short) 0 : p.getDiasSemana())
                    && n.productos().equals(p.getProductos()) && n.categorias().equals(p.getCategorias())
                    && n.modelos().equals(p.getModelos())
                    && n.sedes().equals(p.getSedes()) && n.escalas().equals(escalasOrdenadas(p).stream()
                            .map(e -> new EscalaDatos(e.desde().stripTrailingZeros(), e.precio().stripTrailingZeros()))
                            .toList());
            if (!mismaRegla || n.hasta().isAfter(p.getHasta())) {
                throw new ErrorNegocio(HttpStatus.CONFLICT, PROMOCION_CON_USOS,
                        "La promoción ya se aplicó en ventas: solo puede cambiar su nombre, pausarse o terminar antes")
                        .con("promocionId", id);
            }
            p.setNombre(n.nombre());
            p.setHasta(n.hasta());
            auditar("PRECIOS.PROMOCION_EDITADA", p, cambios(antes, foto(p)));
            return vista(p);
        }
        aplicar(p, n);
        PromocionVista v = vista(promociones.saveAndFlush(p));
        auditar("PRECIOS.PROMOCION_EDITADA", p, cambios(antes, foto(p)));
        return v;
    }

    @Transactional
    public PromocionVista pausar(UUID id) {
        Promocion p = editable(id);
        String antes = p.getEstado();
        p.setEstado(Promocion.PAUSADA);
        auditar("PRECIOS.PROMOCION_PAUSADA", p, Cambios.nuevos().de("estado", antes, p.getEstado()));
        return vista(p);
    }

    @Transactional
    public PromocionVista reanudar(UUID id) {
        Promocion p = editable(id);
        String antes = p.getEstado();
        p.setEstado(Promocion.ACTIVA);
        auditar("PRECIOS.PROMOCION_REANUDADA", p, Cambios.nuevos().de("estado", antes, p.getEstado()));
        return vista(p);
    }

    private static boolean iguales(BigDecimal a, BigDecimal b) {
        return a == null ? b == null : b != null && a.compareTo(b) == 0;
    }

    /** Valida los datos como al registrar una promoción, sin guardar nada. */
    public PromocionSimulada validarSinGuardar(PromocionDatos d) {
        Normalizada n = validar(d);
        return new PromocionSimulada(n.nombre(), n.tipo(), n.porcentaje(), n.monto(), n.lleva(), n.paga(), n.desde(),
                n.hasta(), MotorPromociones.dias(n.dias()), n.productos(), n.categorias(), n.sedes(), n.escalas(),
                n.modelos(), n.canales(), n.precioOferta(), n.horaDesde(), n.horaHasta(), n.cupo(), n.maxPorPedido());
    }

    private record Normalizada(String nombre, String tipo, BigDecimal porcentaje, BigDecimal monto, Integer lleva,
                               Integer paga, LocalDate desde, LocalDate hasta, short dias, Set<UUID> productos,
                               Set<UUID> categorias, Set<UUID> sedes, List<EscalaDatos> escalas,
                               Set<UUID> modelos, Set<String> canales, BigDecimal precioOferta, LocalTime horaDesde,
                               LocalTime horaHasta, BigDecimal cupo, BigDecimal maxPorPedido) {}

    /** Canales válidos (vacío = todos). */
    public static Set<String> canales(List<String> canales) {
        Set<String> r = new LinkedHashSet<>();
        if (canales == null) return r;
        for (String c : canales) {
            String x = c == null ? null : c.trim().toUpperCase(java.util.Locale.ROOT);
            if (!PromocionesVenta.CANALES.contains(x)) {
                throw ErrorNegocio.validacion("canales", "Canal no válido: " + c + ". Use MOSTRADOR, WHATSAPP o WEB");
            }
            r.add(x);
        }
        return r;
    }

    private static BigDecimal unidades(BigDecimal v, String campo, String nombre) {
        if (v == null) return null;
        if (v.signum() <= 0 || v.stripTrailingZeros().scale() > 3) {
            throw ErrorNegocio.validacion(campo, nombre + " debe ser mayor que 0, con hasta 3 decimales");
        }
        return v.stripTrailingZeros();
    }

    private Normalizada validar(PromocionDatos d) {
        if (d == null) throw ErrorNegocio.validacion("nombre", "Faltan los datos de la promoción");
        if (d.nombre() == null || d.nombre().isBlank() || d.nombre().trim().length() > 120) {
            throw ErrorNegocio.validacion("nombre", "El nombre es obligatorio y tiene hasta 120 caracteres");
        }
        if (d.tipo() == null || !TIPOS.contains(d.tipo())) {
            throw ErrorNegocio.validacion("tipo", "El tipo debe ser DESCUENTO, NXM, PRECIO_CANTIDAD o PRECIO_OFERTA");
        }
        if (d.desde() == null || d.hasta() == null) {
            throw ErrorNegocio.validacion("desde", "Las fechas de inicio y fin son obligatorias");
        }
        if (d.hasta().isBefore(d.desde())) {
            throw ErrorNegocio.validacion("hasta", "La fecha de fin no puede ser anterior a la de inicio");
        }
        Set<UUID> productos = d.productos() == null ? Set.of() : new LinkedHashSet<>(d.productos());
        Set<UUID> categorias = d.categorias() == null ? Set.of() : new LinkedHashSet<>(d.categorias());
        Set<UUID> modelos = d.modelos() == null ? Set.of() : new LinkedHashSet<>(d.modelos());
        if (productos.isEmpty() && categorias.isEmpty() && modelos.isEmpty()) {
            throw ErrorNegocio.validacion("productos", "Indique al menos un producto, un modelo o una categoría");
        }
        if (!modelos.isEmpty()) {
            Set<UUID> existentes = catalogo.modelosExistentes(modelos);
            for (UUID id : modelos) {
                if (!existentes.contains(id)) throw ErrorNegocio.validacion("modelos", "Modelo no encontrado: " + id);
            }
        }
        if (!productos.isEmpty()) {
            Set<UUID> encontrados = catalogo.productos(productos).keySet();
            for (UUID id : productos) {
                if (!encontrados.contains(id)) throw ErrorNegocio.validacion("productos", "Producto no encontrado: " + id);
            }
        }
        if (!categorias.isEmpty()) {
            Set<UUID> existentes = catalogo.categorias().stream().map(CategoriaInfo::id).collect(Collectors.toSet());
            for (UUID id : categorias) {
                if (!existentes.contains(id)) throw ErrorNegocio.validacion("categorias", "Categoría no encontrada: " + id);
            }
        }
        Set<UUID> sedesPromocion = d.sedes() == null ? Set.of() : new LinkedHashSet<>(d.sedes());
        for (UUID s : sedesPromocion) {
            try {
                sedes.resolver(s);
            } catch (ErrorNegocio e) {
                if ("SEDE_NO_PERMITIDA".equals(e.codigo())) throw e;
                throw ErrorNegocio.validacion("sedes", "Sede no encontrada: " + s);
            }
        }
        Set<DayOfWeek> dias = new HashSet<>();
        if (d.dias() != null) {
            for (String dia : d.dias()) {
                DayOfWeek x = dia == null ? null : DIAS.get(dia.trim().toUpperCase(java.util.Locale.ROOT));
                if (x == null) {
                    throw ErrorNegocio.validacion("dias", "Día no válido: " + dia + ". Use LUNES a DOMINGO");
                }
                dias.add(x);
            }
        }
        if ((d.horaDesde() == null) != (d.horaHasta() == null)) {
            throw ErrorNegocio.validacion("horaHasta", "El horario necesita hora de inicio y de fin");
        }
        if (d.horaDesde() != null && !d.horaHasta().isAfter(d.horaDesde())) {
            throw ErrorNegocio.validacion("horaHasta", "La hora de fin debe ser mayor que la de inicio");
        }
        Set<String> canales = canales(d.canales());
        BigDecimal cupo = unidades(d.cupo(), "cupo", "El cupo");
        BigDecimal maxPorPedido = unidades(d.maxPorPedido(), "maxPorPedido", "El máximo por pedido");
        BigDecimal porcentaje = null, monto = null, precioOferta = null;
        Integer lleva = null, paga = null;
        List<EscalaDatos> escalas = List.of();
        if (!Promocion.PRECIO_OFERTA.equals(d.tipo()) && d.precioOferta() != null) {
            throw ErrorNegocio.validacion("precioOferta", "El precio de oferta solo va en una promoción PRECIO_OFERTA");
        }
        switch (d.tipo()) {
            case Promocion.PRECIO_OFERTA -> {
                if (d.precioOferta() == null || d.precioOferta().signum() <= 0) {
                    throw ErrorNegocio.validacion("precioOferta", "El precio de oferta debe ser mayor que 0");
                }
                precioOferta = d.precioOferta().setScale(2, java.math.RoundingMode.HALF_UP);
            }
            case Promocion.DESCUENTO -> {
                if ((d.porcentaje() == null) == (d.monto() == null)) {
                    throw ErrorNegocio.validacion("porcentaje", "Indique un porcentaje o un monto por unidad");
                }
                if (d.porcentaje() != null && (d.porcentaje().signum() <= 0
                        || d.porcentaje().compareTo(BigDecimal.valueOf(100)) > 0)) {
                    throw ErrorNegocio.validacion("porcentaje", "El porcentaje debe ser mayor que 0 y hasta 100");
                }
                if (d.monto() != null && d.monto().signum() <= 0) {
                    throw ErrorNegocio.validacion("monto", "El monto por unidad debe ser mayor que 0");
                }
                porcentaje = d.porcentaje();
                monto = d.monto();
            }
            case Promocion.NXM -> {
                if (d.lleva() == null || d.paga() == null || d.paga() < 1 || d.lleva() <= d.paga()) {
                    throw ErrorNegocio.validacion("lleva", "Lleva N y paga M requiere N > M ≥ 1");
                }
                lleva = d.lleva();
                paga = d.paga();
            }
            default -> {
                if (d.escalas() == null || d.escalas().isEmpty()) {
                    throw ErrorNegocio.validacion("escalas", "Indique al menos una escala de precio por cantidad");
                }
                List<EscalaDatos> ordenadas = new ArrayList<>();
                EscalaDatos anterior = null;
                for (EscalaDatos e : d.escalas()) {
                    if (e == null || e.desde() == null || e.precio() == null || e.desde().signum() <= 0
                            || e.precio().signum() < 0) {
                        throw ErrorNegocio.validacion("escalas", "Cada escala necesita una cantidad mayor que 0 y un precio");
                    }
                    if (anterior != null && (e.desde().compareTo(anterior.desde()) <= 0
                            || e.precio().compareTo(anterior.precio()) >= 0)) {
                        throw ErrorNegocio.validacion("escalas",
                                "Las escalas deben tener cantidades crecientes y precios decrecientes");
                    }
                    ordenadas.add(new EscalaDatos(e.desde().stripTrailingZeros(), e.precio().stripTrailingZeros()));
                    anterior = e;
                }
                escalas = ordenadas;
            }
        }
        return new Normalizada(d.nombre().trim(), d.tipo(), porcentaje, monto, lleva, paga, d.desde(), d.hasta(),
                MotorPromociones.mascara(dias), productos, categorias, sedesPromocion, escalas, modelos, canales,
                precioOferta, d.horaDesde(), d.horaHasta(), cupo, maxPorPedido);
    }

    private static void aplicar(Promocion p, Normalizada n) {
        p.setNombre(n.nombre());
        p.setTipo(n.tipo());
        p.setPorcentaje(n.porcentaje());
        p.setMonto(n.monto());
        p.setLleva(n.lleva());
        p.setPaga(n.paga());
        p.setDesde(n.desde());
        p.setHasta(n.hasta());
        p.setDiasSemana(n.dias() == 0 ? null : n.dias());
        p.getProductos().clear();
        p.getProductos().addAll(n.productos());
        p.getCategorias().clear();
        p.getCategorias().addAll(n.categorias());
        p.getModelos().clear();
        p.getModelos().addAll(n.modelos());
        p.getSedes().clear();
        p.getSedes().addAll(n.sedes());
        p.getEscalas().clear();
        n.escalas().forEach(e -> p.getEscalas().add(new Promocion.Escala(e.desde(), e.precio())));
        p.setPrecioOferta(n.precioOferta());
        p.setHoraDesde(n.horaDesde());
        p.setHoraHasta(n.horaHasta());
        p.setCupo(n.cupo());
        p.setMaxPorPedido(n.maxPorPedido());
        p.getCanales().clear();
        p.getCanales().addAll(n.canales());
    }
}
