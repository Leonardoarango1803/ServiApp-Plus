package pe.gestion.ventas.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.ComprobantesVenta;
import pe.gestion.compartido.api.Pagina;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.ventas.datos.Cliente;
import pe.gestion.ventas.datos.RepositoriosVentas.ClienteRepositorio;
import pe.gestion.ventas.datos.RepositoriosVentas.DevolucionRepositorio;
import pe.gestion.ventas.datos.RepositoriosVentas.LineaVentaRepositorio;
import pe.gestion.ventas.datos.RepositoriosVentas.PagoVentaRepositorio;
import pe.gestion.ventas.datos.RepositoriosVentas.VentaRepositorio;
import pe.gestion.ventas.datos.Venta;
import pe.gestion.ventas.datos.VentaDetalle;

/**
 * Lista de ventas de una sede y la venta por su número. No trae importes acumulados, y sin {@code VENTAS:REPORTE} solo
 * lista las de hoy: con el total del día, el cajero sabría cuánto debe haber en el cajón antes de contarlo.
 */
@Service
public class ListaVentasServicio {

    /** Las anuladas, las devueltas por completo y las que tienen alguna devolución. */
    public static final String ANULADAS_Y_DEVUELTAS = "ANULADAS_Y_DEVUELTAS";
    public static final int MAX_DIAS = 92;

    private static final String PERMISO_OTRAS_FECHAS = "VENTAS:REPORTE";
    private static final Set<String> ESTADOS = Set.of(Venta.CONFIRMADA, Venta.ANULADA, Venta.DEVUELTA,
            ANULADAS_Y_DEVUELTAS);
    private static final LocalDate PRIMER_DIA = LocalDate.of(2000, 1, 1);
    private static final Pattern NUMERO = Pattern.compile("\\d{1,18}");
    private static final Pattern COMPROBANTE = Pattern.compile("([BF][A-Z0-9]{3})-?(\\d{1,18})");

    public record PagoFila(String medioPago, BigDecimal monto) {}

    /** {@code productos}: cuántos productos distintos lleva. {@code empleado}: el nombre de quien compró, si es del personal. */
    public record VentaFila(UUID id, long numero, OffsetDateTime fechaHora, String cliente, String empleado,
                            int productos, List<PagoFila> pagos, BigDecimal total, String estado,
                            boolean conDevolucion, String canal, String comprobante) {}

    private final VentaRepositorio ventas;
    private final LineaVentaRepositorio lineas;
    private final PagoVentaRepositorio pagos;
    private final DevolucionRepositorio devoluciones;
    private final ClienteRepositorio clientes;
    private final PersonalVentas personal;
    private final ObjectProvider<ComprobantesVenta> comprobantes;
    private final SedeConsulta sedes;

    ListaVentasServicio(VentaRepositorio ventas, LineaVentaRepositorio lineas, PagoVentaRepositorio pagos,
                        DevolucionRepositorio devoluciones, ClienteRepositorio clientes, PersonalVentas personal,
                        ObjectProvider<ComprobantesVenta> comprobantes, SedeConsulta sedes) {
        this.ventas = ventas;
        this.lineas = lineas;
        this.pagos = pagos;
        this.devoluciones = devoluciones;
        this.clientes = clientes;
        this.personal = personal;
        this.comprobantes = comprobantes;
        this.sedes = sedes;
    }

    /** Sin fechas, las de hoy; con una sola, {@code desde} llega hasta hoy y {@code hasta} es ese único día. */
    @Transactional(readOnly = true)
    public Pagina<VentaFila> listar(UUID sedeId, LocalDate desde, LocalDate hasta, String medioPago, String estado,
                                    int pagina, int tamano) {
        UUID sede = sedes.resolver(sedeId);
        LocalDate hoy = Fechas.hoy();
        LocalDate fin = hasta == null ? hoy : hasta;
        LocalDate inicio = desde == null ? fin : desde;
        if (!(inicio.equals(hoy) && fin.equals(hoy)) && !UsuarioActual.permisos().contains(PERMISO_OTRAS_FECHAS)) {
            throw ErrorNegocio.accesoDenegado("ACCESO_DENEGADO",
                    "Solo puede listar las ventas de hoy; busque por su número las de otro día");
        }
        validar(inicio, fin, hoy);
        String e = limpio(estado);
        if (!e.isEmpty() && !ESTADOS.contains(e)) {
            throw ErrorNegocio.validacion("estado", "Estado no válido; use CONFIRMADA, ANULADA, DEVUELTA o "
                    + ANULADAS_Y_DEVUELTAS);
        }
        String medio = limpio(medioPago);
        if (medio.chars().anyMatch(Character::isISOControl)) {
            throw ErrorNegocio.validacion("medioPago", "Medio de pago no válido");
        }
        boolean corregidas = ANULADAS_Y_DEVUELTAS.equals(e);
        Page<Venta> p = ventas.listar(sede, inicio.atStartOfDay(Fechas.ZONA).toOffsetDateTime(),
                fin.plusDays(1).atStartOfDay(Fechas.ZONA).toOffsetDateTime(), corregidas ? "" : e, medio,
                corregidas, PageRequest.of(Math.min(Math.max(pagina, 0), 100_000), Math.min(Math.max(tamano, 1), 100)));
        return new Pagina<>(filas(p.getContent()), p.getTotalElements(), p.getNumber(), p.getSize());
    }

    private static void validar(LocalDate desde, LocalDate hasta, LocalDate hoy) {
        if (desde.isBefore(PRIMER_DIA)) {
            throw ErrorNegocio.validacion("desde", "La fecha no es válida");
        }
        if (hasta.isAfter(hoy)) {
            throw ErrorNegocio.validacion("hasta", "La fecha no puede ser futura");
        }
        if (desde.isAfter(hasta)) {
            throw ErrorNegocio.validacion("hasta", "La fecha final no puede ser anterior a la inicial");
        }
        if (ChronoUnit.DAYS.between(desde, hasta) >= MAX_DIAS) {
            throw ErrorNegocio.validacion("desde", "Se pueden pedir hasta " + MAX_DIAS + " días");
        }
    }

    private static String limpio(String v) {
        return v == null ? "" : v.trim().toUpperCase(Locale.ROOT);
    }

    /** Venta de la sede por su número (1396) o el de su comprobante (B001-84), de cualquier fecha. */
    @Transactional(readOnly = true)
    public VentaFila porNumero(UUID sedeId, String numero) {
        UUID sede = sedes.resolver(sedeId);
        String n = limpio(numero).replaceAll("\\s+", "");
        if (n.isEmpty()) {
            throw ErrorNegocio.validacion("numero", "Indique el número de la venta o del comprobante");
        }
        // La misma respuesta si no existe o si es de otra sede: no dice cuál de las dos.
        Venta v = buscar(sede, n).filter(x -> x.getSedeId().equals(sede))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No hay una venta con ese número en esta sede"));
        return filas(List.of(v)).getFirst();
    }

    private Optional<Venta> buscar(UUID sede, String numero) {
        if (NUMERO.matcher(numero).matches()) {
            return ventas.findBySedeIdAndNumero(sede, Long.parseLong(numero));
        }
        Matcher m = COMPROBANTE.matcher(numero);
        ComprobantesVenta c = comprobantes.getIfAvailable();
        return c == null || !m.matches() ? Optional.empty()
                : c.ventaDe(m.group(1), Long.parseLong(m.group(2))).flatMap(ventas::findById);
    }

    /** Arma las filas con una consulta por dato y no por venta. */
    private List<VentaFila> filas(List<Venta> lista) {
        if (lista.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = lista.stream().map(Venta::getId).toList();
        Map<UUID, List<PagoFila>> porVenta = pagos.findByVentaIdIn(ids).stream().collect(Collectors.groupingBy(
                VentaDetalle.Pago::getVentaId, Collectors.mapping(p -> new PagoFila(p.getMedioPago(), p.getMonto()),
                        Collectors.toList())));
        Map<UUID, Integer> productos = new HashMap<>();
        lineas.productosPorVenta(ids).forEach(f -> productos.put((UUID) f[0], ((Number) f[1]).intValue()));
        Set<UUID> devueltas = devoluciones.conDevolucion(ids);
        Map<UUID, Cliente> compradores = clientes.findAllById(distintos(lista, Venta::getClienteId)).stream()
                .collect(Collectors.toMap(Cliente::getId, Function.identity()));
        Map<UUID, String> empleados = personal.nombres(distintos(lista, Venta::getEmpleadoId));
        ComprobantesVenta c = comprobantes.getIfAvailable();
        Map<UUID, String> numeros = c == null ? Map.of() : c.numeros(ids);
        return lista.stream().map(v -> {
            Cliente cliente = v.getClienteId() == null ? null : compradores.get(v.getClienteId());
            return new VentaFila(v.getId(), v.getNumero(), v.getFechaHora(), cliente == null ? null : cliente.getNombre(),
                    v.getEmpleadoId() == null ? null : empleados.get(v.getEmpleadoId()),
                    productos.getOrDefault(v.getId(), 0), porVenta.getOrDefault(v.getId(), List.of()), v.getTotal(),
                    v.getEstado(), devueltas.contains(v.getId()), v.getCanal(), numeros.get(v.getId()));
        }).toList();
    }

    private static List<UUID> distintos(List<Venta> lista, Function<Venta, UUID> dato) {
        return lista.stream().map(dato).filter(Objects::nonNull).distinct().toList();
    }
}
