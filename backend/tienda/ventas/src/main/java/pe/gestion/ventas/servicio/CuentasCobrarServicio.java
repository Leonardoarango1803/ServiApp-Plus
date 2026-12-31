package pe.gestion.ventas.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.annotation.JsonInclude;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.api.MovimientosCuentas;
import pe.gestion.compartido.api.RegistroCaja;
import pe.gestion.compartido.api.SaldosClientes;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.ventas.datos.Cliente;
import pe.gestion.ventas.datos.Cobro;
import pe.gestion.ventas.datos.CobroAplicacion;
import pe.gestion.ventas.datos.CuentaCobrar;
import pe.gestion.ventas.datos.RepositoriosVentas.ClienteRepositorio;
import pe.gestion.ventas.datos.RepositoriosVentas.CobroAplicacionRepositorio;
import pe.gestion.ventas.datos.RepositoriosVentas.CobroRepositorio;
import pe.gestion.ventas.datos.RepositoriosVentas.CuentaCobrarRepositorio;
import pe.gestion.ventas.datos.Venta;

/**
 * Cuentas por cobrar: documentos generados por ventas a cuenta, cobros aplicados a documentos elegidos o a los más
 * antiguos, anulación de cobros, estado de cuenta y antigüedad de la deuda. El saldo del cliente es siempre la suma de
 * los saldos de sus documentos y se actualiza con la fila del cliente bloqueada.
 */
@Service
public class CuentasCobrarServicio implements SaldosClientes {

    public record DocumentoVista(UUID id, UUID clienteId, UUID ventaId, UUID sedeId, LocalDate emision,
                                 LocalDate vencimiento, BigDecimal monto, BigDecimal saldo, String estado,
                                 long diasVencidos) {}

    public record CobroDatos(UUID clienteId, UUID sedeId, String medioPago, BigDecimal monto, LocalDate fecha,
                             String nota, List<UUID> documentos, UUID cajaId) {}

    public record AplicacionVista(UUID documentoId, UUID ventaId, BigDecimal monto) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record CobroVista(UUID id, UUID clienteId, UUID sedeId, LocalDate fecha, String medioPago, BigDecimal monto,
                             String nota, String estado, String motivoAnulacion, UUID anuladoPor,
                             OffsetDateTime anuladoEn, BigDecimal saldoCliente, List<AplicacionVista> aplicaciones) {}

    public record ResultadoCobro(CobroVista cobro, boolean repetido) {}

    public record MovimientoCuenta(LocalDate fecha, String tipo, UUID id, UUID ventaId, String medioPago,
                                   BigDecimal cargo, BigDecimal abono, String estado, boolean anulado) {}

    public record EstadoCuenta(UUID clienteId, String cliente, LocalDate desde, LocalDate hasta,
                               BigDecimal saldoInicial, List<MovimientoCuenta> movimientos, BigDecimal cargos,
                               BigDecimal abonos, BigDecimal saldoFinal, BigDecimal saldoActual,
                               BigDecimal limiteCredito, List<DocumentoVista> pendientes) {}

    public record Tramos(BigDecimal porVencer, BigDecimal de1a30, BigDecimal de31a60, BigDecimal de61a90,
                         BigDecimal masDe90, BigDecimal total) {}

    public record AntiguedadCliente(UUID clienteId, String cliente, String numeroDocumento, Tramos tramos) {}

    public record Antiguedad(LocalDate corte, Tramos totales, int pagina, int tamano, long totalClientes,
                             List<AntiguedadCliente> clientes) {}

    @PersistenceContext
    private EntityManager em;

    private final CuentaCobrarRepositorio cuentas;
    private final CobroRepositorio cobros;
    private final CobroAplicacionRepositorio aplicaciones;
    private final ClienteRepositorio clientes;
    private final ModoVentas modo;
    private final ListasValores listas;
    private final Parametros parametros;
    private final SedeConsulta sedes;
    private final ObjectProvider<RegistroCaja> caja;
    private final ObjectProvider<MovimientosCuentas> cuentasDinero;
    private final SaldosVisibles saldos;

    CuentasCobrarServicio(CuentaCobrarRepositorio cuentas, CobroRepositorio cobros,
                          CobroAplicacionRepositorio aplicaciones, ClienteRepositorio clientes, ModoVentas modo,
                          ListasValores listas, Parametros parametros, SedeConsulta sedes,
                          ObjectProvider<RegistroCaja> caja, ObjectProvider<MovimientosCuentas> cuentasDinero,
                          SaldosVisibles saldos) {
        this.saldos = saldos;
        this.cuentasDinero = cuentasDinero;
        this.cuentas = cuentas;
        this.cobros = cobros;
        this.aplicaciones = aplicaciones;
        this.clientes = clientes;
        this.modo = modo;
        this.listas = listas;
        this.parametros = parametros;
        this.sedes = sedes;
        this.caja = caja;
    }

    private static BigDecimal dinero(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    private static final BigDecimal CERO = BigDecimal.ZERO.setScale(2);

    // ---------- Integración con ventas ----------

    /** Bloquea la fila del cliente y recarga su saldo: serializa ventas a cuenta, cobros y anulaciones. */
    void bloquear(Cliente c) {
        em.flush();
        em.refresh(c, LockModeType.PESSIMISTIC_WRITE);
    }

    /** Rechaza la venta si su monto a cuenta más el saldo actual supera el límite de crédito del cliente. */
    void verificarLimite(Cliente c, BigDecimal aCuenta) {
        if (c.getLimiteCredito() == null) {
            return;
        }
        if (c.getSaldo().add(aCuenta).compareTo(c.getLimiteCredito()) > 0) {
            BigDecimal disponible = c.getLimiteCredito().subtract(c.getSaldo()).max(BigDecimal.ZERO);
            ErrorNegocio error = ErrorNegocio.regla("LIMITE_CREDITO", "La venta excede el límite de crédito del cliente: disponible "
                            + disponible.toPlainString())
                    .con("disponible", disponible).con("limiteCredito", c.getLimiteCredito());
            // El límite es de toda la empresa; la deuda en otras sedes solo se muestra a quien las tiene todas.
            throw sedes.accesoTotal() ? error.con("saldo", c.getSaldo()) : error;
        }
    }

    /** Genera el documento por cobrar de una venta a cuenta y suma su monto al saldo del cliente bloqueado. */
    CuentaCobrar generar(Cliente c, Venta v, BigDecimal aCuenta) {
        LocalDate emision = Fechas.hoy();
        int plazo = parametros.entero(Parametros.PLAZO_CREDITO_DIAS, v.getSedeId(), 30);
        CuentaCobrar d = cuentas.save(new CuentaCobrar(c.getId(), v.getId(), v.getSedeId(), emision,
                emision.plusDays(plazo), aCuenta));
        c.sumarSaldo(aCuenta);
        return d;
    }

    /**
     * Anula el documento de una venta que se anula: sin cobros vigentes lo anula y resta su saldo del cliente; con
     * cobros, rechaza la anulación indicando cuáles anular primero. Una venta sin documento no cambia el saldo.
     */
    void anularDeVenta(Venta v) {
        Optional<CuentaCobrar> doc = cuentas.findByVentaId(v.getId());
        if (doc.isEmpty()) {
            return;
        }
        CuentaCobrar d = doc.get();
        if (CuentaCobrar.ANULADA.equals(d.getEstado())) {
            return;
        }
        Cliente c = clientes.findById(d.getClienteId()).orElseThrow();
        bloquear(c);
        // Se leyó antes del bloqueo: un cobro o su anulación pudo cambiar su saldo.
        em.refresh(d);
        if (CuentaCobrar.ANULADA.equals(d.getEstado())) {
            return;
        }
        List<UUID> vigentes = aplicaciones.findByCuentaId(d.getId()).stream().map(CobroAplicacion::getCobroId)
                .distinct().map(cobros::findById).flatMap(Optional::stream).filter(Cobro::vigente)
                .map(Cobro::getId).toList();
        if (!vigentes.isEmpty()) {
            throw ErrorNegocio.regla("VENTA_CON_COBROS", "La venta tiene " + vigentes.size()
                            + " cobro(s) vigente(s) aplicados a su documento por cobrar; anúlelos primero")
                    .con("cobros", vigentes);
        }
        c.sumarSaldo(d.getSaldo().negate());
        d.anular();
    }

    /**
     * Reduce por una devolución el documento por cobrar de la venta: baja su monto y su saldo pendiente hasta ese saldo
     * (lo ya cobrado no se toca) y el saldo del cliente, con su fila bloqueada. Devuelve lo reducido: cero si la venta
     * no tiene documento o ya no le queda saldo.
     */
    BigDecimal reducir(Venta v, BigDecimal monto) {
        Optional<CuentaCobrar> doc = cuentas.findByVentaId(v.getId());
        if (doc.isEmpty() || monto == null || monto.signum() <= 0) {
            return CERO;
        }
        CuentaCobrar d = doc.get();
        Cliente c = clientes.findById(d.getClienteId()).orElseThrow();
        bloquear(c);
        em.refresh(d);
        if (CuentaCobrar.ANULADA.equals(d.getEstado()) || d.getSaldo().signum() <= 0) {
            return CERO;
        }
        BigDecimal parte = dinero(monto.min(d.getSaldo()));
        d.reducir(parte);
        c.sumarSaldo(parte.negate());
        return parte;
    }

    /** Vencimiento del documento por cobrar de la venta, si lo tiene. */
    Optional<LocalDate> vencimientoDeVenta(UUID ventaId) {
        return cuentas.findByVentaId(ventaId).map(CuentaCobrar::getVencimiento);
    }

    // ---------- Cobros ----------

    private Cliente clienteBloqueado(UUID id, String campo) {
        if (id == null) {
            throw ErrorNegocio.validacion(campo, "Indique el cliente");
        }
        return clientes.bloquear(id).orElseThrow(() -> ErrorNegocio.validacion(campo, "Cliente no encontrado"));
    }

    /**
     * Regla D3 de limitar-ventas-por-sede: el usuario cobra solo la deuda de sus sedes. Para que cualquier sede cobre
     * toda la deuda del cliente basta con que devuelva siempre verdadero.
     */
    private boolean cobrable(CuentaCobrar d) {
        return sedes.tieneAcceso(d.getSedeId());
    }

    @Transactional
    public ResultadoCobro cobrar(CobroDatos d, String clave) {
        String idem = clave == null || clave.isBlank() ? null : clave.trim();
        if (idem != null) {
            Optional<Cobro> previo = cobros.findByIdempotencia(idem);
            if (previo.isPresent()) {
                // La clave usada en otra sede no muestra su cobro
                sedes.resolver(previo.get().getSedeId());
                return new ResultadoCobro(vista(previo.get()), true);
            }
        }
        if (d.monto() == null || d.monto().signum() <= 0) {
            throw ErrorNegocio.validacion("monto", "El monto debe ser mayor que cero");
        }
        BigDecimal monto = dinero(d.monto());
        if (d.medioPago() == null || d.medioPago().isBlank()) {
            throw ErrorNegocio.validacion("medioPago", "Indique el medio de pago");
        }
        listas.activoRequerido(ListasValores.MEDIO_PAGO, d.medioPago(), "medioPago");
        if (modo.esACuenta(d.medioPago()) || modo.esPlanilla(d.medioPago()) || modo.esEnLinea(d.medioPago())) {
            throw ErrorNegocio.validacion("medioPago", "Un cobro no puede registrarse con el medio " + d.medioPago());
        }
        LocalDate fecha = d.fecha() == null ? Fechas.hoy() : d.fecha();
        if (fecha.isAfter(Fechas.hoy())) {
            throw ErrorNegocio.validacion("fecha", "La fecha del cobro no puede ser futura");
        }
        UUID sede = sedes.resolverParaEscribir(d.sedeId());
        Cliente c = clienteBloqueado(d.clienteId(), "clienteId");

        List<CuentaCobrar> destino;
        if (d.documentos() != null && !d.documentos().isEmpty()) {
            destino = new ArrayList<>();
            for (UUID id : new LinkedHashSet<>(d.documentos())) {
                CuentaCobrar doc = cuentas.findById(id).filter(x -> x.getClienteId().equals(c.getId()) && cobrable(x))
                        .orElseThrow(() -> ErrorNegocio.validacion("documentos", "El documento " + id
                                + " no pertenece al cliente"));
                if (!doc.pendiente()) {
                    throw ErrorNegocio.validacion("documentos", "El documento " + id + " no está pendiente");
                }
                destino.add(doc);
            }
        } else {
            destino = cuentas.findByClienteIdAndEstadoOrderByEmisionAscCreadoEnAsc(c.getId(), CuentaCobrar.PENDIENTE)
                    .stream().filter(this::cobrable).toList();
        }
        BigDecimal deuda = destino.stream().map(CuentaCobrar::getSaldo).reduce(CERO, BigDecimal::add);
        if (monto.compareTo(deuda) > 0) {
            throw ErrorNegocio.regla("COBRO_EXCEDE_DEUDA", "El cobro de " + monto.toPlainString()
                            + " supera la deuda pendiente de " + deuda.toPlainString())
                    .con("deuda", deuda);
        }

        Cobro cobro;
        try {
            cobro = cobros.saveAndFlush(new Cobro(c.getId(), sede, fecha, d.medioPago(), monto,
                    d.nota() == null || d.nota().isBlank() ? null : d.nota().trim(), idem));
        } catch (DataIntegrityViolationException e) {
            throw ErrorNegocio.conflicto("Ya se está procesando un cobro con la misma clave de idempotencia");
        }
        BigDecimal resto = monto;
        for (CuentaCobrar doc : destino) {
            if (resto.signum() == 0) break;
            BigDecimal parte = resto.min(doc.getSaldo());
            doc.ajustarSaldo(parte.negate());
            aplicaciones.save(new CobroAplicacion(cobro.getId(), doc.getId(), parte));
            resto = resto.subtract(parte);
        }
        c.sumarSaldo(monto.negate());
        registrarEnCaja(sede, d.cajaId(), RegistroCaja.INGRESO, "COBRO", cobro, "Cobro a " + c.getNombre());
        MovimientosCuentas finanzas = cuentasDinero.getIfAvailable();
        if (finanzas != null) {
            finanzas.entradas(sede, cobro.getFecha(), "COBRO", cobro.getId(),
                    List.of(new MovimientosCuentas.Pago(cobro.getMedioPago(), cobro.getMonto())));
        }
        em.flush();
        return new ResultadoCobro(vista(cobro), false);
    }

    private void registrarEnCaja(UUID sede, UUID cajaId, String tipo, String origen, Cobro cobro, String motivo) {
        RegistroCaja registro = caja.getIfAvailable();
        if (registro != null) {
            // La anulación sale de la sesión donde entró el cobro, si sigue abierta.
            UUID original = RegistroCaja.EGRESO.equals(tipo) ? cobro.getId() : null;
            registro.registrar(new RegistroCaja.Operacion(sede, cajaId, tipo, origen, cobro.getId(), motivo,
                    List.of(new RegistroCaja.Pago(cobro.getMedioPago(), cobro.getMonto())), original));
        }
    }

    @Transactional
    public CobroVista anularCobro(UUID id, String motivo, UUID cajaId) {
        Cobro cobro = cobros.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Cobro no encontrado"));
        // Anular devuelve la deuda a sus documentos: exige la sede del cobro y las de ellos.
        sedes.resolver(cobro.getSedeId());
        aplicaciones.findByCobroId(id).forEach(a -> cuentas.findById(a.getCuentaId())
                .ifPresent(doc -> sedes.resolver(doc.getSedeId())));
        if (motivo == null || motivo.isBlank()) {
            throw ErrorNegocio.validacion("motivo", "El motivo de anulación es obligatorio");
        }
        Cliente c = clienteBloqueado(cobro.getClienteId(), "clienteId");
        em.refresh(cobro);
        if (!cobro.vigente()) {
            throw ErrorNegocio.conflicto("El cobro ya está anulado");
        }
        for (CobroAplicacion a : aplicaciones.findByCobroId(cobro.getId())) {
            cuentas.findById(a.getCuentaId()).ifPresent(doc -> {
                // Se leyó antes del bloqueo, al revisar su sede: otro cobro pudo cambiar su saldo.
                em.refresh(doc);
                doc.ajustarSaldo(a.getMonto());
            });
        }
        c.sumarSaldo(cobro.getMonto());
        cobro.anular(motivo.trim(), UsuarioActual.id().orElse(null));
        registrarEnCaja(cobro.getSedeId(), cajaId, RegistroCaja.EGRESO, "ANULACION_COBRO", cobro,
                "Anulación del cobro a " + c.getNombre() + ": " + motivo.trim());
        MovimientosCuentas finanzas = cuentasDinero.getIfAvailable();
        if (finanzas != null) {
            finanzas.revertir("COBRO", cobro.getId(), "ANULACION_COBRO",
                    "Anulación del cobro a " + c.getNombre() + ": " + motivo.trim());
        }
        em.flush();
        return vista(cobro);
    }

    @Transactional(readOnly = true)
    public CobroVista consultarCobro(UUID id) {
        return vista(cobros.findById(id).filter(c -> sedes.visible(c.getSedeId())).orElseThrow(() -> ErrorNegocio.noEncontrado("Cobro no encontrado")));
    }

    private CobroVista vista(Cobro c) {
        // De un documento de otra sede solo se muestra el monto que se le aplicó.
        List<AplicacionVista> apl = aplicaciones.findByCobroId(c.getId()).stream().map(a -> cuentas
                .findById(a.getCuentaId()).filter(d -> sedes.visible(d.getSedeId()))
                .map(d -> new AplicacionVista(d.getId(), d.getVentaId(), a.getMonto()))
                .orElseGet(() -> new AplicacionVista(null, null, a.getMonto()))).toList();
        BigDecimal saldo = clientes.findById(c.getClienteId()).map(saldos::de).orElse(null);
        return new CobroVista(c.getId(), c.getClienteId(), c.getSedeId(), c.getFecha(), c.getMedioPago(),
                c.getMonto(), c.getNota(), c.getEstado(), c.getMotivoAnulacion(), c.getAnuladoPor(), c.getAnuladoEn(),
                saldo, apl);
    }

    // ---------- Consultas ----------

    private static long diasVencidos(CuentaCobrar d, LocalDate corte) {
        return ChronoUnit.DAYS.between(d.getVencimiento(), corte);
    }

    private static DocumentoVista vista(CuentaCobrar d, LocalDate corte) {
        return new DocumentoVista(d.getId(), d.getClienteId(), d.getVentaId(), d.getSedeId(), d.getEmision(),
                d.getVencimiento(), d.getMonto(), d.getSaldo(), d.getEstado(),
                d.pendiente() ? Math.max(0, diasVencidos(d, corte)) : 0);
    }

    @Transactional(readOnly = true)
    public List<DocumentoVista> documentos(UUID clienteId, String estado, UUID sedeId) {
        if (clienteId == null) {
            throw ErrorNegocio.validacion("clienteId", "Indique el cliente");
        }
        LocalDate hoy = Fechas.hoy();
        java.util.Optional<java.util.Set<UUID>> visibles = sedes.paraConsulta(sedeId);
        return cuentas.findByClienteIdOrderByEmisionAscCreadoEnAsc(clienteId).stream()
                .filter(d -> visibles.map(v -> v.contains(d.getSedeId())).orElse(true))
                .filter(d -> estado == null || d.getEstado().equalsIgnoreCase(estado))
                .map(d -> vista(d, hoy)).toList();
    }

    @Transactional(readOnly = true)
    public EstadoCuenta estadoCuenta(UUID clienteId, LocalDate desde, LocalDate hasta) {
        Cliente c = clientes.findById(clienteId).orElseThrow(() -> ErrorNegocio.noEncontrado("Cliente no encontrado"));
        LocalDate hoy = Fechas.hoy();
        LocalDate d = desde == null ? hoy.withDayOfMonth(1) : desde;
        LocalDate h = hasta == null ? hoy : hasta;
        if (h.isBefore(d)) {
            throw ErrorNegocio.validacion("hasta", "El rango de fechas no es válido");
        }
        // Solo los documentos de las sedes del usuario, y de cada cobro la parte que los pagó: así el saldo cuadra.
        List<CuentaCobrar> docs = cuentas.findByClienteIdOrderByEmisionAscCreadoEnAsc(clienteId).stream()
                .filter(x -> sedes.visible(x.getSedeId())).toList();
        Map<UUID, BigDecimal> abonado = abonado(docs);
        List<Cobro> cs = cobros.findByClienteIdOrderByFechaAscCreadoEnAsc(clienteId).stream()
                .filter(x -> abonado.containsKey(x.getId())).toList();
        BigDecimal inicial = docs.stream().filter(x -> !CuentaCobrar.ANULADA.equals(x.getEstado())
                        && x.getEmision().isBefore(d)).map(CuentaCobrar::getMonto).reduce(CERO, BigDecimal::add)
                .subtract(cs.stream().filter(x -> x.vigente() && x.getFecha().isBefore(d))
                        .map(x -> abonado.get(x.getId()))
                        .reduce(CERO, BigDecimal::add));

        List<Object[]> lineas = new ArrayList<>();
        for (CuentaCobrar x : docs) {
            if (x.getEmision().isBefore(d) || x.getEmision().isAfter(h)) continue;
            boolean anulado = CuentaCobrar.ANULADA.equals(x.getEstado());
            lineas.add(new Object[] {x.getCreadoEn(), new MovimientoCuenta(x.getEmision(), "DOCUMENTO", x.getId(),
                    x.getVentaId(), null, x.getMonto(), CERO, x.getEstado(), anulado)});
        }
        for (Cobro x : cs) {
            if (x.getFecha().isBefore(d) || x.getFecha().isAfter(h)) continue;
            lineas.add(new Object[] {x.getCreadoEn(), new MovimientoCuenta(x.getFecha(), "COBRO", x.getId(), null,
                    x.getMedioPago(), CERO, abonado.get(x.getId()), x.getEstado(), !x.vigente())});
        }
        lineas.sort(Comparator.<Object[], LocalDate>comparing(o -> ((MovimientoCuenta) o[1]).fecha())
                .thenComparing(o -> (OffsetDateTime) o[0], Comparator.nullsFirst(Comparator.naturalOrder())));
        List<MovimientoCuenta> movimientos = lineas.stream().map(o -> (MovimientoCuenta) o[1]).toList();
        BigDecimal cargos = movimientos.stream().filter(m -> !m.anulado()).map(MovimientoCuenta::cargo)
                .reduce(CERO, BigDecimal::add);
        BigDecimal abonos = movimientos.stream().filter(m -> !m.anulado()).map(MovimientoCuenta::abono)
                .reduce(CERO, BigDecimal::add);
        List<DocumentoVista> pendientes = docs.stream().filter(CuentaCobrar::pendiente).map(x -> vista(x, hoy))
                .toList();
        return new EstadoCuenta(c.getId(), c.getNombre(), d, h, inicial, movimientos, cargos, abonos,
                inicial.add(cargos).subtract(abonos), saldos.de(c), c.getLimiteCredito(), pendientes);
    }

    /** Lo que cada cobro aplicó a los documentos indicados. */
    private Map<UUID, BigDecimal> abonado(List<CuentaCobrar> docs) {
        return docs.isEmpty() ? Map.of() : aplicaciones.findByCuentaIdIn(docs.stream().map(CuentaCobrar::getId).toList())
                .stream().collect(Collectors.toMap(CobroAplicacion::getCobroId, CobroAplicacion::getMonto,
                        BigDecimal::add));
    }

    private static Tramos tramos(List<CuentaCobrar> docs, LocalDate corte) {
        BigDecimal[] t = {CERO, CERO, CERO, CERO, CERO};
        for (CuentaCobrar d : docs) {
            long dias = diasVencidos(d, corte);
            int i = dias <= 0 ? 0 : dias <= 30 ? 1 : dias <= 60 ? 2 : dias <= 90 ? 3 : 4;
            t[i] = t[i].add(d.getSaldo());
        }
        return new Tramos(t[0], t[1], t[2], t[3], t[4], t[0].add(t[1]).add(t[2]).add(t[3]).add(t[4]));
    }

    private static Tramos sumar(List<Tramos> lista) {
        Function<Function<Tramos, BigDecimal>, BigDecimal> s = f -> lista.stream().map(f).reduce(CERO, BigDecimal::add);
        return new Tramos(s.apply(Tramos::porVencer), s.apply(Tramos::de1a30), s.apply(Tramos::de31a60),
                s.apply(Tramos::de61a90), s.apply(Tramos::masDe90), s.apply(Tramos::total));
    }

    /** Saldo pendiente por cliente a la fecha de corte, en tramos de días vencidos; paginado por cliente. */
    @Transactional(readOnly = true)
    public Antiguedad antiguedad(LocalDate corte, UUID sedeId, int pagina, int tamano) {
        LocalDate c = corte == null ? Fechas.hoy() : corte;
        if (pagina < 0 || tamano < 1 || tamano > 200) {
            throw ErrorNegocio.validacion("tamano", "Página desde 0 y tamaño entre 1 y 200");
        }
        java.util.Optional<java.util.Set<UUID>> visibles = sedes.paraConsulta(sedeId);
        Map<UUID, List<CuentaCobrar>> porCliente = cuentas.findByEstadoAndEmisionLessThanEqual(
                        CuentaCobrar.PENDIENTE, c).stream()
                .filter(d -> d.getSaldo().signum() > 0)
                .filter(d -> visibles.map(v -> v.contains(d.getSedeId())).orElse(true))
                .collect(Collectors.groupingBy(CuentaCobrar::getClienteId, LinkedHashMap::new, Collectors.toList()));
        Map<UUID, Cliente> datos = clientes.findAllById(porCliente.keySet()).stream()
                .collect(Collectors.toMap(Cliente::getId, x -> x));
        List<AntiguedadCliente> todos = porCliente.entrySet().stream().map(e -> {
                    Cliente cl = datos.get(e.getKey());
                    return new AntiguedadCliente(e.getKey(), cl == null ? null : cl.getNombre(),
                            cl == null ? null : cl.getNumeroDocumento(), tramos(e.getValue(), c));
                })
                .sorted(Comparator.comparing(AntiguedadCliente::cliente, Comparator.nullsLast(String::compareToIgnoreCase)))
                .toList();
        Tramos totales = sumar(todos.stream().map(AntiguedadCliente::tramos).toList());
        List<AntiguedadCliente> paginaActual = todos.stream().skip((long) pagina * tamano).limit(tamano).toList();
        return new Antiguedad(c, totales, pagina, tamano, todos.size(), paginaActual);
    }

    // ---------- Mantenimiento ----------

    @Override
    @Transactional
    public int recalcular() {
        int corregidos = 0;
        for (Cliente c : clientes.findAll()) {
            bloquear(c);
            BigDecimal saldo = cuentas.findByClienteIdOrderByEmisionAscCreadoEnAsc(c.getId()).stream()
                    .filter(d -> !CuentaCobrar.ANULADA.equals(d.getEstado())).map(CuentaCobrar::getSaldo)
                    .reduce(CERO, BigDecimal::add);
            if (c.getSaldo().compareTo(saldo) != 0) {
                c.setSaldo(saldo);
                corregidos++;
            }
        }
        return corregidos;
    }
}
