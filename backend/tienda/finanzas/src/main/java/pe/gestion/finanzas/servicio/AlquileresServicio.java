package pe.gestion.finanzas.servicio;

import static pe.gestion.finanzas.servicio.CalculoPeriodos.mes;
import static pe.gestion.finanzas.servicio.SoporteFinanzas.largo;
import static pe.gestion.finanzas.servicio.SoporteFinanzas.obligatorio;
import static pe.gestion.finanzas.servicio.SoporteFinanzas.positivo;
import static pe.gestion.finanzas.servicio.SoporteFinanzas.texto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.finanzas.datos.AlquilerAplicacion;
import pe.gestion.finanzas.datos.AlquilerCargo;
import pe.gestion.finanzas.datos.AlquilerContrato;
import pe.gestion.finanzas.datos.AlquilerCuota;
import pe.gestion.finanzas.datos.AlquilerEvento;
import pe.gestion.finanzas.datos.AlquilerGarantia;
import pe.gestion.finanzas.datos.AlquilerPago;
import pe.gestion.finanzas.datos.AlquilerPagoMovimiento;
import pe.gestion.finanzas.datos.AlquilerRenta;
import pe.gestion.finanzas.datos.AlquilerServicio;
import pe.gestion.finanzas.datos.GastoFijo;
import pe.gestion.finanzas.datos.GastoObligacion;
import pe.gestion.finanzas.datos.RepositoriosGastosAlquileres.AlquilerAplicacionRepositorio;
import pe.gestion.finanzas.datos.RepositoriosGastosAlquileres.AlquilerEventoRepositorio;
import pe.gestion.finanzas.datos.RepositoriosGastosAlquileres.AlquilerPagoRepositorio;
import pe.gestion.finanzas.datos.RepositoriosGastosAlquileres.CargoRepositorio;
import pe.gestion.finanzas.datos.RepositoriosGastosAlquileres.ContratoRepositorio;
import pe.gestion.finanzas.datos.RepositoriosGastosAlquileres.CuotaAlquilerRepositorio;
import pe.gestion.finanzas.datos.RepositoriosGastosAlquileres.GarantiaRepositorio;
import pe.gestion.finanzas.datos.RepositoriosGastosAlquileres.GastoRepositorio;
import pe.gestion.finanzas.datos.RepositoriosGastosAlquileres.ObligacionRepositorio;
import pe.gestion.finanzas.datos.RepositoriosGastosAlquileres.PagoMovimientoRepositorio;
import pe.gestion.finanzas.datos.RepositoriosGastosAlquileres.RentaRepositorio;
import pe.gestion.finanzas.datos.RepositoriosGastosAlquileres.ServicioRepositorio;
import pe.gestion.finanzas.servicio.CuotasAlquiler.Estado;
import pe.gestion.finanzas.servicio.DineroFinanzas.Concepto;
import pe.gestion.finanzas.servicio.DineroFinanzas.Lugar;
import pe.gestion.finanzas.servicio.DineroFinanzas.Registro;

/**
 * Contratos de alquiler COBRADOS (la tienda alquila o subarrienda un espacio) y PAGADOS (la tienda alquila su local):
 * cuotas mensuales con la renta vigente, servicios repartidos, cargos, mora por atraso, ajustes de renta, cobros y
 * pagos con el origen del dinero, garantía con su liquidación al finalizar, y las consultas de deuda, vencimientos y
 * neto del local subarrendado.
 */
@Service
public class AlquileresServicio {

    private static final String ORIGEN_PAGO = "ALQUILER_PAGO";
    private static final String ORIGEN_ANULACION = "ANULACION_ALQUILER";
    private static final String ORIGEN_GARANTIA = "ALQUILER_GARANTIA";

    // Categorías de caja de los alquileres
    private static final String ALQUILER = "ALQUILER";
    private static final String ALQUILER_COBRADO = "ALQUILER_COBRADO";
    private static final String REEMBOLSO_SERVICIOS = "REEMBOLSO_SERVICIOS";
    private static final String MORA_COBRADA = "MORA_COBRADA";
    private static final String DANOS_COBRADOS = "DANOS_COBRADOS";
    private static final String SERVICIOS = "SERVICIOS";
    private static final String GARANTIA_RECIBIDA = "GARANTIA_RECIBIDA";
    private static final String GARANTIA_ENTREGADA = "GARANTIA_ENTREGADA";
    private static final String GARANTIA_RECUPERADA = "GARANTIA_RECUPERADA";
    private static final String DEVOLUCION_GARANTIA = "DEVOLUCION_GARANTIA";
    /** Renta pagada de más que la tienda devuelve (COBRADO) o que el arrendador le devuelve (PAGADO). */
    private static final String DEVOLUCION_ALQUILER = "DEVOLUCION_ALQUILER";
    private static final String ALQUILER_DEVUELTO = "ALQUILER_DEVUELTO";
    private static final String ORIGEN_RENTA_DEVUELTA = "ALQUILER_RENTA_DEVUELTA";
    static final String ULTIMO_COMPLETO = "COMPLETO";
    static final String ULTIMO_PROPORCIONAL = "PROPORCIONAL";

    // ---------- Datos ----------

    public record ServicioDatos(UUID gastoId, String tipo, BigDecimal valor) {}

    public record ContratoDatos(String direccion, String contraparte, String documento, String telefono,
                                String espacio, UUID sedeId, LocalDate inicio, LocalDate fin, Integer diaPago,
                                BigDecimal renta, UUID contratoLocalId, BigDecimal garantia, String moraTipo,
                                BigDecimal moraMonto, Integer moraGracia, List<ServicioDatos> servicios, String nota) {}

    public record ServiciosDatos(List<ServicioDatos> servicios) {}

    public record RentaDatos(YearMonth desde, BigDecimal renta, String nota) {}

    public record LugarDatos(String origen, UUID sedeId, UUID cajaId, UUID apartadoId, UUID cuentaId) {}

    public record GarantiaDatos(LocalDate fecha, BigDecimal monto, String origen, UUID sedeId, UUID cajaId,
                                UUID apartadoId, UUID cuentaId) {}

    public record CargoDatos(String concepto, BigDecimal monto, String categoria) {}

    public record PagoDatos(LocalDate fecha, BigDecimal monto, String origen, UUID sedeId, UUID cajaId,
                            UUID apartadoId, UUID cuentaId, String medio, String referencia) {}

    public record CondonacionDatos(UUID cuotaId, BigDecimal monto, String nota) {}

    public record DanoDatos(String concepto, BigDecimal monto) {}

    /** {@code ultimoMes}: COMPLETO (por defecto) o PROPORCIONAL, por los días usados del mes de fin. */
    public record FinalizacionDatos(LocalDate fin, String origen, UUID sedeId, UUID cajaId, UUID apartadoId,
                                    UUID cuentaId, List<DanoDatos> danos, String nota, String ultimoMes) {}

    // ---------- Vistas ----------

    public record CargoVista(UUID id, String concepto, String categoria, BigDecimal monto, BigDecimal pagado,
                             UUID servicioId, UUID obligacionId) {}

    public record CuotaVista(UUID id, YearMonth mes, LocalDate vencimiento, BigDecimal renta, BigDecimal cargos,
                             BigDecimal mora, BigDecimal moraCondonada, BigDecimal pagado, BigDecimal saldo,
                             BigDecimal saldoMora, String estado, List<CargoVista> detalleCargos,
                             BigDecimal rentaCompleta, BigDecimal rentaDevuelta) {}

    public record AplicacionVista(UUID cuotaId, YearMonth mes, String concepto, UUID cargoId, BigDecimal monto) {}

    public record PagoVista(UUID id, UUID contratoId, LocalDate fecha, BigDecimal monto, String origen, UUID sedeId,
                            UUID cajaId, UUID apartadoId, UUID cuentaId, String medio, String referencia,
                            boolean conGarantia, String estado, String motivoAnulacion,
                            List<AplicacionVista> aplicaciones) {}

    public record GarantiaVista(UUID id, String tipo, LocalDate fecha, BigDecimal monto, String concepto,
                                String origen, UUID pagoId) {}

    public record ServicioVista(UUID id, UUID gastoId, String gasto, String tipo, BigDecimal valor) {}

    public record RentaVista(YearMonth desde, BigDecimal renta, String nota, OffsetDateTime registradoEn) {}

    public record EventoVista(String tipo, UUID cuotaId, BigDecimal monto, String detalle, UUID usuarioId,
                              OffsetDateTime registradoEn) {}

    public record ContratoVista(UUID id, String numero, String direccion, String contraparte, String documento,
                                String telefono, String espacio, UUID sedeId, LocalDate inicio, LocalDate fin,
                                int diaPago, BigDecimal renta, UUID contratoLocalId, BigDecimal garantia,
                                String garantiaEstado, String moraTipo, BigDecimal moraMonto, int moraGracia,
                                String estado, String nota, String motivoAnulacion, BigDecimal deuda,
                                BigDecimal vencido, LocalDate proximoVencimiento, List<CuotaVista> cuotas,
                                List<PagoVista> pagos, List<GarantiaVista> garantias, List<ServicioVista> servicios,
                                List<RentaVista> rentas, List<EventoVista> eventos) {}

    public record ResumenContrato(UUID id, String numero, String direccion, String contraparte, String espacio,
                                  String estado, BigDecimal renta, BigDecimal deuda, BigDecimal vencido,
                                  LocalDate proximoVencimiento) {}

    public record ListaContratos(List<ResumenContrato> contratos, BigDecimal deuda, BigDecimal vencido) {}

    public record ResultadoContrato(ContratoVista contrato, boolean repetido) {}

    public record ResultadoPago(PagoVista pago, ContratoVista contrato, boolean repetido) {}

    public record Vencimiento(UUID contratoId, String numero, String contraparte, String direccion, UUID cuotaId,
                              YearMonth mes, LocalDate vencimiento, BigDecimal saldo, BigDecimal mora,
                              boolean vencida, UUID sedeId) {}

    public record NetoMes(YearMonth mes, BigDecimal local, BigDecimal cobrado, BigDecimal neto) {}

    public record Neto(UUID contratoId, String numero, YearMonth desde, YearMonth hasta, BigDecimal local,
                       BigDecimal cobrado, BigDecimal neto, List<ResumenContrato> subarriendos, List<NetoMes> meses) {}

    @PersistenceContext
    private EntityManager em;

    private final ContratoRepositorio contratos;
    private final RentaRepositorio rentas;
    private final CuotaAlquilerRepositorio cuotasRepo;
    private final ServicioRepositorio servicios;
    private final CargoRepositorio cargos;
    private final AlquilerPagoRepositorio pagos;
    private final AlquilerAplicacionRepositorio aplicaciones;
    private final PagoMovimientoRepositorio pagoMovimientos;
    private final GarantiaRepositorio garantias;
    private final AlquilerEventoRepositorio eventos;
    private final GastoRepositorio gastos;
    private final ObligacionRepositorio obligaciones;
    private final CuotasAlquiler cuotas;
    private final RepartoServicios reparto;
    private final DineroFinanzas dinero;
    private final ListasValores listas;
    private final SedeConsulta sedes;

    AlquileresServicio(ContratoRepositorio contratos, RentaRepositorio rentas, CuotaAlquilerRepositorio cuotasRepo,
                       ServicioRepositorio servicios, CargoRepositorio cargos, AlquilerPagoRepositorio pagos,
                       AlquilerAplicacionRepositorio aplicaciones, PagoMovimientoRepositorio pagoMovimientos,
                       GarantiaRepositorio garantias, AlquilerEventoRepositorio eventos, GastoRepositorio gastos,
                       ObligacionRepositorio obligaciones, CuotasAlquiler cuotas, RepartoServicios reparto,
                       DineroFinanzas dinero, ListasValores listas, SedeConsulta sedes) {
        this.contratos = contratos;
        this.rentas = rentas;
        this.cuotasRepo = cuotasRepo;
        this.servicios = servicios;
        this.cargos = cargos;
        this.pagos = pagos;
        this.aplicaciones = aplicaciones;
        this.pagoMovimientos = pagoMovimientos;
        this.garantias = garantias;
        this.eventos = eventos;
        this.gastos = gastos;
        this.obligaciones = obligaciones;
        this.cuotas = cuotas;
        this.reparto = reparto;
        this.dinero = dinero;
        this.listas = listas;
        this.sedes = sedes;
    }

    // =====================================================================
    // Registro
    // =====================================================================

    @Transactional
    public ResultadoContrato registrar(ContratoDatos d, String clave) {
        SoporteFinanzas.tomarTurno(em);
        String idem = SoporteFinanzas.clave(clave);
        if (idem != null) {
            Optional<AlquilerContrato> previo = contratos.findByIdempotencia(idem);
            if (previo.isPresent()) {
                SoporteFinanzas.exigirSede(sedes, previo.get().getSedeId());
                return new ResultadoContrato(vista(previo.get(), refrescar(previo.get(), Fechas.hoy())), true);
            }
        }
        String direccion = obligatorio(d.direccion(), "direccion", "Indique si el alquiler es COBRADO o PAGADO");
        if (!AlquilerContrato.COBRADO.equals(direccion) && !AlquilerContrato.PAGADO.equals(direccion)) {
            throw ErrorNegocio.validacion("direccion", "La dirección debe ser COBRADO o PAGADO");
        }
        AlquilerContrato c = new AlquilerContrato();
        c.setDireccion(direccion);
        c.setContraparte(largo(obligatorio(d.contraparte(), "contraparte", "Indique la contraparte"), 200,
                "contraparte"));
        c.setDocumento(largo(texto(d.documento()), 20, "documento"));
        c.setTelefono(largo(texto(d.telefono()), 30, "telefono"));
        c.setEspacio(largo(obligatorio(d.espacio(), "espacio", "Describa el espacio alquilado"), 200, "espacio"));
        c.setSedeId(sedes.resolverParaEscribir(d.sedeId()));
        if (d.inicio() == null) {
            throw ErrorNegocio.validacion("inicio", "Indique la fecha de inicio");
        }
        c.setInicio(d.inicio());
        if (d.fin() != null && d.fin().isBefore(d.inicio())) {
            throw ErrorNegocio.validacion("fin", "La fecha de fin no puede ser anterior al inicio");
        }
        c.setFin(d.fin());
        if (d.diaPago() == null || d.diaPago() < 1 || d.diaPago() > 31) {
            throw ErrorNegocio.validacion("diaPago", "Indique el día de pago (1 a 31)");
        }
        c.setDiaPago(d.diaPago());
        c.setRenta(positivo(d.renta(), "renta"));
        if (d.contratoLocalId() != null) {
            if (!c.cobrado()) {
                throw ErrorNegocio.validacion("contratoLocalId", "Solo un contrato COBRADO subarrienda un local");
            }
            AlquilerContrato local = contratos.findById(d.contratoLocalId())
                    .filter(x -> sedes.visible(x.getSedeId())).orElseThrow(() -> ErrorNegocio.validacion("contratoLocalId", "Contrato del local no encontrado"));
            if (local.cobrado() || !local.vigente()) {
                throw ErrorNegocio.validacion("contratoLocalId",
                        "El contrato del local debe ser un contrato PAGADO vigente");
            }
            c.setContratoLocalId(local.getId());
        }
        if (d.garantia() != null) {
            c.setGarantia(positivo(d.garantia(), "garantia"));
            c.setGarantiaEstado(AlquilerContrato.PENDIENTE);
        }
        mora(c, d);
        c.setEstado(AlquilerContrato.VIGENTE);
        c.setNota(largo(texto(d.nota()), 300, "nota"));
        c.setIdempotencia(idem);
        c.setNumero(String.format("AL-%04d", siguienteNumero()));
        try {
            c = contratos.saveAndFlush(c);
        } catch (DataIntegrityViolationException e) {
            throw ErrorNegocio.conflicto("Ya se está procesando un contrato con la misma clave de idempotencia");
        }
        AlquilerRenta r = new AlquilerRenta();
        r.setContratoId(c.getId());
        r.setDesde(mes(c.getInicio()));
        r.setRenta(c.getRenta());
        r.setUsuarioId(LibroCuentas.usuario());
        rentas.saveAndFlush(r);
        cuotas.generar(c);
        if (d.servicios() != null && !d.servicios().isEmpty()) {
            aplicarServicios(c, d.servicios());
        }
        em.flush();
        return new ResultadoContrato(vista(c, refrescar(c, Fechas.hoy())), false);
    }

    private static void mora(AlquilerContrato c, ContratoDatos d) {
        String tipo = texto(d.moraTipo());
        if (tipo == null) {
            c.setMoraTipo(null);
            c.setMoraMonto(null);
            c.setMoraGracia(0);
            return;
        }
        if (!AlquilerContrato.MORA_FIJA.equals(tipo) && !AlquilerContrato.MORA_POR_DIA.equals(tipo)) {
            throw ErrorNegocio.validacion("moraTipo", "La mora debe ser FIJA o POR_DIA");
        }
        c.setMoraTipo(tipo);
        c.setMoraMonto(positivo(d.moraMonto(), "moraMonto"));
        int gracia = d.moraGracia() == null ? 0 : d.moraGracia();
        if (gracia < 0 || gracia > 90) {
            throw ErrorNegocio.validacion("moraGracia", "Los días de gracia van de 0 a 90");
        }
        c.setMoraGracia(gracia);
    }

    private long siguienteNumero() {
        Object valor = em.createNativeQuery("""
                        INSERT INTO secuencia (clave, valor) VALUES ('ALQUILER', 1)
                        ON CONFLICT (clave) DO UPDATE SET valor = secuencia.valor + 1
                        RETURNING valor""").getSingleResult();
        return ((Number) valor).longValue();
    }

    /** Bloquea el contrato y lo vuelve a leer: quien llama pudo cargarlo antes de que otro lo cambiara. */
    private AlquilerContrato bloquear(UUID id) {
        AlquilerContrato c = contratos.bloquear(id)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Contrato de alquiler no encontrado"));
        em.refresh(c);
        return c;
    }

    /** Contrato bloqueado de una sede del usuario, antes de mirar su estado. */
    private AlquilerContrato propio(UUID id) {
        AlquilerContrato c = bloquear(id);
        SoporteFinanzas.exigirSede(sedes, c.getSedeId());
        return c;
    }

    /** Contrato bloqueado que el usuario puede ver; uno de otra sede responde como inexistente. */
    private AlquilerContrato visible(UUID id) {
        AlquilerContrato c = bloquear(id);
        if (!sedes.visible(c.getSedeId())) {
            throw ErrorNegocio.noEncontrado("Contrato de alquiler no encontrado");
        }
        return c;
    }

    private static void exigirVigente(AlquilerContrato c) {
        if (!c.vigente()) {
            throw ErrorNegocio.regla("CONTRATO_NO_VIGENTE", "El contrato " + c.getNumero() + " está "
                    + c.getEstado().toLowerCase());
        }
    }

    /** Genera las cuotas que faltan y actualiza la mora de las no fijadas a la fecha. */
    private List<Estado> refrescar(AlquilerContrato c, LocalDate fecha) {
        List<Estado> lista = cuotas.estados(cuotas.generar(c), c.getId());
        for (Estado e : lista) {
            CuotasAlquiler.actualizarMora(c, e, fecha);
        }
        return lista;
    }

    // =====================================================================
    // Servicios repartidos, cargos y ajustes
    // =====================================================================

    @Transactional
    public ContratoVista cambiarServicios(UUID id, ServiciosDatos d) {
        SoporteFinanzas.tomarTurno(em);
        AlquilerContrato c = propio(id);
        exigirVigente(c);
        aplicarServicios(c, d.servicios() == null ? List.of() : d.servicios());
        em.flush();
        return vista(c, refrescar(c, Fechas.hoy()));
    }

    private void aplicarServicios(AlquilerContrato c, List<ServicioDatos> lista) {
        if (!c.cobrado() && !lista.isEmpty()) {
            throw ErrorNegocio.validacion("servicios", "Solo los contratos COBRADOS reparten servicios");
        }
        Map<UUID, AlquilerServicio> previos = servicios.findByContratoId(c.getId()).stream()
                .collect(Collectors.toMap(AlquilerServicio::getGastoId, s -> s));
        // Gastos de otra sede que ya se repartían: se conservan tal cual, sin recalcularlos
        Set<UUID> ajenos = new HashSet<>();
        Map<UUID, ServicioDatos> nuevos = new LinkedHashMap<>();
        for (ServicioDatos s : lista) {
            if (s.gastoId() == null) {
                throw ErrorNegocio.validacion("servicios.gastoId", "Indique el gasto fijo que se reparte");
            }
            if (nuevos.put(s.gastoId(), s) != null) {
                throw ErrorNegocio.validacion("servicios.gastoId", "Un gasto fijo se reparte una sola vez");
            }
            GastoFijo gasto = gastos.findById(s.gastoId()).orElse(null);
            if (gasto != null && !sedes.visible(gasto.getSedeId()) && sinCambios(previos.get(s.gastoId()), s)) {
                ajenos.add(gasto.getId());
                continue;
            }
            if (gasto == null || !sedes.visible(gasto.getSedeId())) {
                throw ErrorNegocio.validacion("servicios.gastoId", "Gasto fijo no encontrado");
            }
            if (!AlquilerServicio.MONTO.equals(s.tipo()) && !AlquilerServicio.PORCENTAJE.equals(s.tipo())) {
                throw ErrorNegocio.validacion("servicios.tipo", "El reparto debe ser MONTO o PORCENTAJE");
            }
            if (s.valor() == null || s.valor().signum() <= 0
                    || (AlquilerServicio.PORCENTAJE.equals(s.tipo()) && s.valor().compareTo(BigDecimal.valueOf(100)) > 0)) {
                throw ErrorNegocio.validacion("servicios.valor",
                        "Indique un monto mayor que cero o un porcentaje de hasta 100");
            }
        }
        // Quitados: se borran sus cargos sin pagos
        for (AlquilerServicio s : servicios.findByContratoId(c.getId())) {
            if (!nuevos.containsKey(s.getGastoId())) {
                cargos.findByServicioId(s.getId()).stream().filter(x -> x.getPagado().signum() == 0)
                        .forEach(cargos::delete);
                servicios.delete(s);
            }
        }
        servicios.flush();
        Map<UUID, AlquilerServicio> actuales = servicios.findByContratoId(c.getId()).stream()
                .collect(Collectors.toMap(AlquilerServicio::getGastoId, s -> s));
        for (ServicioDatos d : nuevos.values()) {
            if (ajenos.contains(d.gastoId())) {
                continue;
            }
            AlquilerServicio s = actuales.get(d.gastoId());
            if (s == null) {
                s = new AlquilerServicio();
                s.setContratoId(c.getId());
                s.setGastoId(d.gastoId());
            }
            s.setTipo(d.tipo());
            s.setValor(d.valor());
            s = servicios.saveAndFlush(s);
            GastoFijo g = gastos.findById(d.gastoId()).orElseThrow();
            for (GastoObligacion o : obligaciones.findByGastoIdOrderByPeriodoInicioAsc(g.getId())) {
                reparto.repartir(c, s, g, o);
            }
        }
    }

    private static boolean sinCambios(AlquilerServicio previo, ServicioDatos d) {
        return previo != null && previo.getTipo().equals(d.tipo()) && d.valor() != null
                && previo.getValor().compareTo(d.valor()) == 0;
    }

    @Transactional
    public ContratoVista ajustarRenta(UUID id, RentaDatos d) {
        SoporteFinanzas.tomarTurno(em);
        AlquilerContrato c = propio(id);
        exigirVigente(c);
        if (d.desde() == null) {
            throw ErrorNegocio.validacion("desde", "Indique desde qué mes rige la renta");
        }
        LocalDate desde = d.desde().atDay(1);
        if (desde.isBefore(mes(c.getInicio())) || (c.getFin() != null && desde.isAfter(mes(c.getFin())))) {
            throw ErrorNegocio.validacion("desde", "El mes debe estar dentro del contrato");
        }
        BigDecimal renta = positivo(d.renta(), "renta");
        List<AlquilerCuota> lista = cuotas.generar(c);
        for (AlquilerCuota q : lista) {
            if (!q.getMes().isBefore(desde) && aplicaciones.existsByCuotaId(q.getId())) {
                throw ErrorNegocio.conflicto("La cuota de " + YearMonth.from(q.getMes())
                        + " ya tiene pagos; ajuste la renta desde un mes sin pagos").con("mes", YearMonth.from(q.getMes()));
            }
        }
        BigDecimal anterior = CuotasAlquiler.renta(cuotas.historial(c.getId()), desde);
        AlquilerRenta r = new AlquilerRenta();
        r.setContratoId(c.getId());
        r.setDesde(desde);
        r.setRenta(renta);
        r.setNota(largo(texto(d.nota()), 300, "nota"));
        r.setUsuarioId(LibroCuentas.usuario());
        rentas.saveAndFlush(r);
        for (AlquilerCuota q : lista) {
            if (!q.getMes().isBefore(desde)) {
                q.setRenta(renta);
            }
        }
        evento(c, "AJUSTE_RENTA", null, renta, "Renta de " + anterior + " a " + renta + " desde " + d.desde()
                + (r.getNota() == null ? "" : " — " + r.getNota()));
        em.flush();
        return vista(c, refrescar(c, Fechas.hoy()));
    }

    @Transactional
    public ContratoVista agregarCargo(UUID cuotaId, CargoDatos d) {
        SoporteFinanzas.tomarTurno(em);
        AlquilerCuota q = cuotasRepo.findById(cuotaId).orElseThrow(() -> ErrorNegocio.noEncontrado("Cuota no encontrada"));
        AlquilerContrato c = propio(q.getContratoId());
        if (c.anulado()) {
            throw ErrorNegocio.regla("CONTRATO_NO_VIGENTE", "El contrato " + c.getNumero() + " está anulado");
        }
        AlquilerCargo x = new AlquilerCargo();
        x.setContratoId(c.getId());
        x.setCuotaId(q.getId());
        x.setConcepto(largo(obligatorio(d.concepto(), "concepto", "Indique el concepto del cargo"), 200, "concepto"));
        x.setMonto(positivo(d.monto(), "monto"));
        if (!c.cobrado()) {
            String cat = texto(d.categoria()) == null ? SERVICIOS : d.categoria().trim();
            ListasValores.Item i = listas.activoRequerido(ListasValores.CATEGORIA_EGRESO_CAJA, cat, "categoria");
            if (i.atributoVerdadero("sistema")) {
                throw ErrorNegocio.validacion("categoria", "La categoría " + i.nombre() + " la registra el sistema");
            }
            x.setCategoria(i.codigo());
        }
        x.setUsuarioId(LibroCuentas.usuario());
        cargos.saveAndFlush(x);
        return vista(c, refrescar(c, Fechas.hoy()));
    }

    @Transactional
    public ContratoVista quitarCargo(UUID cargoId) {
        SoporteFinanzas.tomarTurno(em);
        AlquilerCargo x = cargos.findById(cargoId).orElseThrow(() -> ErrorNegocio.noEncontrado("Cargo no encontrado"));
        AlquilerContrato c = propio(x.getContratoId());
        if (x.getPagado().signum() > 0) {
            throw ErrorNegocio.conflicto("El cargo ya tiene pagos aplicados").con("pagado", x.getPagado());
        }
        cargos.delete(x);
        cargos.flush();
        return vista(c, refrescar(c, Fechas.hoy()));
    }

    @Transactional
    public ContratoVista condonar(UUID contratoId, CondonacionDatos d) {
        SoporteFinanzas.tomarTurno(em);
        AlquilerContrato c = propio(contratoId);
        String nota = largo(obligatorio(d.nota(), "nota", "Indique por qué se condona la mora"), 300, "nota");
        List<Estado> lista = refrescar(c, Fechas.hoy());
        Estado e = lista.stream().filter(x -> x.cuota().getId().equals(d.cuotaId())).findFirst()
                .orElseThrow(() -> ErrorNegocio.validacion("cuotaId", "La cuota no es de este contrato"));
        BigDecimal pendiente = e.saldoMora();
        if (pendiente.signum() <= 0) {
            throw ErrorNegocio.validacion("cuotaId", "La cuota no tiene mora pendiente");
        }
        BigDecimal monto = d.monto() == null ? pendiente : positivo(d.monto(), "monto");
        if (monto.compareTo(pendiente) > 0) {
            throw ErrorNegocio.validacion("monto", "La mora pendiente es " + pendiente);
        }
        AlquilerCuota q = e.cuota();
        q.setMoraCondonada(q.getMoraCondonada().add(monto));
        q.setMoraFijada(true);
        evento(c, "CONDONACION", q.getId(), monto, "Mora de " + YearMonth.from(q.getMes()) + " — " + nota);
        em.flush();
        return vista(c, refrescar(c, Fechas.hoy()));
    }

    // =====================================================================
    // Garantía
    // =====================================================================

    private Lugar lugar(AlquilerContrato c, String origen, UUID sedeId, UUID cajaId, UUID apartadoId, UUID cuentaId) {
        String o = obligatorio(origen, "origen", "Indique el origen o destino del dinero");
        Lugar l = new Lugar(o, sedes.resolverParaEscribir(sedeId != null ? sedeId : c.getSedeId()), cajaId,
                SoporteFinanzas.FONDO.equals(o) ? apartadoId : null, SoporteFinanzas.CUENTA.equals(o) ? cuentaId : null);
        dinero.validar(l, "origen");
        return l;
    }

    private Registro mover(Lugar l, String categoria, boolean entra, BigDecimal monto, LocalDate fecha, String origen,
                           UUID referencia, AlquilerContrato c, String detalle) {
        Concepto concepto = dinero.concepto(categoria, entra);
        return dinero.mover(l, concepto, monto, fecha, origen, referencia, referencia, null, c.getContraparte(),
                detalle + " — " + c.getNumero() + " " + c.getContraparte());
    }

    private AlquilerGarantia garantia(AlquilerContrato c, String tipo, LocalDate fecha, BigDecimal monto,
                                      String concepto, Lugar l) {
        AlquilerGarantia x = new AlquilerGarantia();
        x.setContratoId(c.getId());
        x.setTipo(tipo);
        x.setFecha(fecha);
        x.setMonto(monto);
        x.setConcepto(concepto);
        x.setOrigen(l.origen());
        x.setSedeId(l.sedeId());
        x.setCajaId(l.cajaId());
        x.setApartadoId(l.apartadoId());
        x.setCuentaId(l.cuentaId());
        x.setUsuarioId(LibroCuentas.usuario());
        return garantias.saveAndFlush(x);
    }

    @Transactional
    public ContratoVista registrarGarantia(UUID contratoId, GarantiaDatos d) {
        SoporteFinanzas.tomarTurno(em);
        AlquilerContrato c = propio(contratoId);
        exigirVigente(c);
        if (c.garantiaVigente() || AlquilerContrato.LIQUIDADA.equals(c.getGarantiaEstado())) {
            throw ErrorNegocio.conflicto("La garantía del contrato ya se registró");
        }
        BigDecimal monto = d.monto() != null ? positivo(d.monto(), "monto") : c.getGarantia();
        if (monto == null) {
            throw ErrorNegocio.validacion("monto", "Indique el monto de la garantía");
        }
        LocalDate fecha = SoporteFinanzas.fecha(d.fecha(), "fecha");
        Lugar l = lugar(c, d.origen(), d.sedeId(), d.cajaId(), d.apartadoId(), d.cuentaId());
        boolean entra = c.cobrado();
        AlquilerGarantia g = garantia(c, entra ? AlquilerGarantia.ENTRADA : AlquilerGarantia.SALIDA, fecha, monto, null, l);
        Registro r = mover(l, entra ? GARANTIA_RECIBIDA : GARANTIA_ENTREGADA, entra, monto, fecha, ORIGEN_GARANTIA,
                g.getId(), c, entra ? "Garantía recibida" : "Garantía entregada");
        g.setMovimientoId(r == null ? null : r.movimientoId());
        c.setGarantia(monto);
        c.setGarantiaEstado(entra ? AlquilerContrato.RECIBIDA : AlquilerContrato.ENTREGADA);
        em.flush();
        return vista(c, refrescar(c, Fechas.hoy()));
    }

    // =====================================================================
    // Cobros y pagos
    // =====================================================================

    /** Categoría de caja de una parte aplicada: renta, mora o cargo. */
    private static String categoria(AlquilerContrato c, String concepto, AlquilerCargo cargo) {
        if (c.cobrado()) {
            return switch (concepto) {
                case AlquilerAplicacion.RENTA -> ALQUILER_COBRADO;
                case AlquilerAplicacion.MORA -> MORA_COBRADA;
                default -> REEMBOLSO_SERVICIOS;
            };
        }
        if (AlquilerAplicacion.CARGO.equals(concepto)) {
            return cargo.getCategoria() == null ? SERVICIOS : cargo.getCategoria();
        }
        return ALQUILER;
    }

    /**
     * Aplica un monto a las cuotas en orden (mora, cargos, renta) y devuelve lo aplicado por categoría de caja. Una
     * cuota que queda saldada fija su mora; la aplicación lo recuerda para liberarla si se anula el pago.
     */
    private Map<String, BigDecimal> aplicar(AlquilerContrato c, AlquilerPago pago, List<Estado> lista) {
        Map<String, BigDecimal> porCategoria = new LinkedHashMap<>();
        BigDecimal restante = pago.getMonto();
        for (Estado e : lista) {
            if (restante.signum() <= 0) break;
            if (e.saldo().signum() <= 0) continue;
            AlquilerCuota q = e.cuota();
            boolean salda = restante.compareTo(e.saldo()) >= 0;
            List<AlquilerAplicacion> hechas = new ArrayList<>();
            BigDecimal m = restante.min(e.saldoMora());
            if (m.signum() > 0) {
                q.setPagadoMora(q.getPagadoMora().add(m));
                hechas.add(aplicacion(pago, q, null, AlquilerAplicacion.MORA, m));
                porCategoria.merge(categoria(c, AlquilerAplicacion.MORA, null), m, BigDecimal::add);
                restante = restante.subtract(m);
            }
            for (AlquilerCargo x : e.cargos()) {
                BigDecimal s = restante.min(x.getMonto().subtract(x.getPagado()));
                if (s.signum() > 0) {
                    x.setPagado(x.getPagado().add(s));
                    hechas.add(aplicacion(pago, q, x.getId(), AlquilerAplicacion.CARGO, s));
                    porCategoria.merge(categoria(c, AlquilerAplicacion.CARGO, x), s, BigDecimal::add);
                    restante = restante.subtract(s);
                }
            }
            BigDecimal r = restante.min(e.saldoRenta());
            if (r.signum() > 0) {
                q.setPagadoRenta(q.getPagadoRenta().add(r));
                hechas.add(aplicacion(pago, q, null, AlquilerAplicacion.RENTA, r));
                porCategoria.merge(categoria(c, AlquilerAplicacion.RENTA, null), r, BigDecimal::add);
                restante = restante.subtract(r);
            }
            if (salda && !q.isMoraFijada() && !hechas.isEmpty()) {
                q.setMoraFijada(true);
                hechas.get(0).setFijo(true);
            }
            aplicaciones.saveAll(hechas);
        }
        return porCategoria;
    }

    private static AlquilerAplicacion aplicacion(AlquilerPago p, AlquilerCuota q, UUID cargoId, String concepto,
                                                 BigDecimal monto) {
        AlquilerAplicacion a = new AlquilerAplicacion();
        a.setPagoId(p.getId());
        a.setCuotaId(q.getId());
        a.setCargoId(cargoId);
        a.setConcepto(concepto);
        a.setMonto(monto);
        return a;
    }

    /** Registra el dinero de un cobro o pago: un movimiento por categoría, en el sentido del contrato. */
    private void moverPago(AlquilerContrato c, AlquilerPago p, Lugar l, Map<String, BigDecimal> porCategoria) {
        String etiqueta = c.cobrado() ? "Cobro de alquiler" : "Pago de alquiler";
        for (var x : porCategoria.entrySet()) {
            Registro r = mover(l, x.getKey(), c.cobrado(), x.getValue(), p.getFecha(), ORIGEN_PAGO, p.getId(), c,
                    etiqueta + (p.getReferencia() == null ? "" : " " + p.getReferencia()));
            if (r != null) {
                AlquilerPagoMovimiento m = new AlquilerPagoMovimiento();
                m.setPagoId(p.getId());
                m.setCategoria(x.getKey());
                m.setMonto(x.getValue());
                m.setMovimientoId(r.movimientoId());
                pagoMovimientos.save(m);
            }
        }
    }

    private static BigDecimal deuda(List<Estado> lista) {
        return lista.stream().map(Estado::saldo).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Transactional
    public ResultadoPago pagar(UUID contratoId, PagoDatos d, String clave) {
        SoporteFinanzas.tomarTurno(em);
        String idem = SoporteFinanzas.clave(clave);
        if (idem != null) {
            Optional<AlquilerPago> previo = pagos.findByIdempotencia(idem);
            if (previo.isPresent()) {
                AlquilerContrato c = contratos.findById(previo.get().getContratoId()).orElseThrow();
                SoporteFinanzas.exigirSede(sedes, c.getSedeId());
                SoporteFinanzas.exigirSede(sedes, previo.get().getSedeId());
                return new ResultadoPago(vista(previo.get()), vista(c, refrescar(c, Fechas.hoy())), true);
            }
        }
        AlquilerContrato c = propio(contratoId);
        if (c.anulado()) {
            throw ErrorNegocio.regla("CONTRATO_NO_VIGENTE", "El contrato " + c.getNumero() + " está anulado");
        }
        LocalDate fecha = SoporteFinanzas.fecha(d.fecha(), "fecha");
        if (fecha.isBefore(c.getInicio())) {
            throw ErrorNegocio.validacion("fecha", "La fecha no puede ser anterior al inicio del contrato");
        }
        BigDecimal monto = positivo(d.monto(), "monto");
        Lugar l = lugar(c, d.origen(), d.sedeId(), d.cajaId(), d.apartadoId(), d.cuentaId());
        List<Estado> lista = refrescar(c, fecha);
        BigDecimal total = deuda(lista);
        if (monto.compareTo(total) > 0) {
            throw ErrorNegocio.regla("PAGO_EXCEDE_DEUDA", "El monto de " + monto + " supera lo pendiente de " + total)
                    .con("pendiente", total);
        }
        AlquilerPago p = nuevoPago(c, l, fecha, monto, d.medio(), d.referencia(), idem, false);
        Map<String, BigDecimal> porCategoria = aplicar(c, p, lista);
        moverPago(c, p, l, porCategoria);
        em.flush();
        return new ResultadoPago(vista(p), vista(c, refrescar(c, Fechas.hoy())), false);
    }

    private AlquilerPago nuevoPago(AlquilerContrato c, Lugar l, LocalDate fecha, BigDecimal monto, String medio,
                                   String referencia, String idem, boolean conGarantia) {
        AlquilerPago p = new AlquilerPago();
        p.setContratoId(c.getId());
        p.setFecha(fecha);
        p.setMonto(monto);
        p.setOrigen(l.origen());
        p.setSedeId(l.sedeId());
        p.setCajaId(l.cajaId());
        p.setApartadoId(l.apartadoId());
        p.setCuentaId(l.cuentaId());
        p.setMedio(largo(texto(medio), 60, "medio"));
        p.setReferencia(largo(texto(referencia), 100, "referencia"));
        p.setConGarantia(conGarantia);
        p.setIdempotencia(idem);
        try {
            return pagos.saveAndFlush(p);
        } catch (DataIntegrityViolationException e) {
            throw ErrorNegocio.conflicto("Ya se está procesando un cobro con la misma clave de idempotencia");
        }
    }

    @Transactional
    public PagoVista anularPago(UUID pagoId, String motivo, UUID cajaId) {
        SoporteFinanzas.tomarTurno(em);
        AlquilerPago p = pagos.bloquear(pagoId).orElseThrow(() -> ErrorNegocio.noEncontrado("Cobro o pago no encontrado"));
        AlquilerContrato c = propio(p.getContratoId());
        SoporteFinanzas.exigirSede(sedes, p.getSedeId());
        if (!p.vigente()) {
            throw ErrorNegocio.conflicto("El cobro o pago ya está anulado");
        }
        if (p.isConGarantia()) {
            throw ErrorNegocio.conflicto("El cobro se hizo con la garantía al finalizar el contrato; no se anula");
        }
        String texto = largo(obligatorio(motivo, "motivo", "Indique el motivo de la anulación"), 300, "motivo");
        List<AlquilerAplicacion> aplicadas = aplicaciones.findByPagoId(p.getId());
        // La renta de un mes con renta pagada de más ya se devolvió o se usó al finalizar: anularla la devolvería dos
        // veces (cambio cobrar-ultimo-mes-alquiler).
        for (AlquilerAplicacion a : aplicadas) {
            if (AlquilerAplicacion.RENTA.equals(a.getConcepto()) && cuotasRepo.findById(a.getCuotaId())
                    .map(q -> q.getRentaDevuelta().signum() > 0).orElse(false)) {
                throw ErrorNegocio.conflicto("El cobro o pago se aplicó a la renta de un mes cuya renta pagada de más "
                        + "ya se devolvió al finalizar el contrato; no se anula");
            }
        }
        dinero.exigirDisponible(p.getOrigen());
        Lugar l = new Lugar(p.getOrigen(), p.getSedeId(), p.getCajaId(), p.getApartadoId(), p.getCuentaId());
        for (AlquilerPagoMovimiento m : pagoMovimientos.findByPagoId(p.getId())) {
            dinero.revertir(l, m.getMovimientoId(), cajaId, ORIGEN_ANULACION, texto);
        }
        Map<UUID, AlquilerCuota> porId = new HashMap<>();
        for (AlquilerAplicacion a : aplicadas) {
            AlquilerCuota q = porId.computeIfAbsent(a.getCuotaId(), k -> cuotasRepo.findById(k).orElseThrow());
            switch (a.getConcepto()) {
                case AlquilerAplicacion.MORA -> q.setPagadoMora(q.getPagadoMora().subtract(a.getMonto()));
                case AlquilerAplicacion.RENTA -> q.setPagadoRenta(q.getPagadoRenta().subtract(a.getMonto()));
                default -> cargos.findById(a.getCargoId())
                        .ifPresent(x -> x.setPagado(x.getPagado().subtract(a.getMonto())));
            }
            if (a.isFijo()) {
                q.setMoraFijada(false);
            }
        }
        p.anular(texto, LibroCuentas.usuario());
        em.flush();
        refrescar(c, Fechas.hoy());
        return vista(p);
    }

    // =====================================================================
    // Finalización y anulación
    // =====================================================================

    @Transactional
    public ContratoVista finalizar(UUID contratoId, FinalizacionDatos d) {
        SoporteFinanzas.tomarTurno(em);
        AlquilerContrato c = propio(contratoId);
        exigirVigente(c);
        if (d.fin() == null) {
            throw ErrorNegocio.validacion("fin", "Indique la fecha de fin del contrato");
        }
        if (d.fin().isBefore(c.getInicio())) {
            throw ErrorNegocio.validacion("fin", "La fecha de fin no puede ser anterior al inicio");
        }
        String ultimoMes = texto(d.ultimoMes()) == null ? ULTIMO_COMPLETO : d.ultimoMes().trim();
        if (!ULTIMO_COMPLETO.equals(ultimoMes) && !ULTIMO_PROPORCIONAL.equals(ultimoMes)) {
            throw ErrorNegocio.validacion("ultimoMes", "El último mes se cobra COMPLETO o PROPORCIONAL");
        }
        // Por días con un fin futuro, los meses que faltan hasta el fin aún no existen: se devolvería la renta y la
        // garantía sin cubrirlos.
        if (ULTIMO_PROPORCIONAL.equals(ultimoMes) && d.fin().isAfter(Fechas.hoy())) {
            throw ErrorNegocio.validacion("fin", "Para cobrar el último mes por días, la fecha de fin no puede ser "
                    + "futura");
        }
        c.setFin(d.fin());
        // Cuotas posteriores al fin sin pagos: se quitan con sus cargos
        for (AlquilerCuota q : cuotasRepo.findByContratoIdOrderByMesAsc(c.getId())) {
            if (q.getMes().isAfter(mes(d.fin())) && !aplicaciones.existsByCuotaId(q.getId())) {
                List<AlquilerCargo> suyos = cargos.findByCuotaIdOrderByRegistradoEnAsc(q.getId());
                if (suyos.stream().allMatch(x -> x.getPagado().signum() == 0)) {
                    cargos.deleteAll(suyos);
                    cuotasRepo.delete(q);
                }
            }
        }
        em.flush();
        LocalDate hoy = Fechas.hoy();
        StringBuilder resumen = new StringBuilder("Fin " + d.fin());
        BigDecimal rentaDeMas = BigDecimal.ZERO;
        if (ULTIMO_PROPORCIONAL.equals(ultimoMes)) {
            cuotas.cuotaDelMes(c, d.fin());
            // La mora se calcula a hoy antes de bajar la renta.
            rentaDeMas = rentaPorDias(c, refrescar(c, hoy), resumen);
            em.flush();
        }
        List<Estado> lista = refrescar(c, hoy);
        BigDecimal disponible = c.garantiaVigente() ? c.getGarantia() : BigDecimal.ZERO;
        List<DanoDatos> danos = d.danos() == null ? List.of() : d.danos();
        BigDecimal totalDanos = BigDecimal.ZERO;
        for (DanoDatos x : danos) {
            obligatorio(x.concepto(), "danos.concepto", "Indique el concepto del descuento");
            totalDanos = totalDanos.add(positivo(x.monto(), "danos.monto"));
        }
        // Dos fuentes, primero la garantía y después la renta pagada de más: cubren la deuda, luego los daños, y lo
        // que queda de cada una se devuelve por separado.
        BigDecimal deuda = deuda(lista);
        BigDecimal aplicado = deuda.min(disponible);
        BigDecimal aplicadoRenta = deuda.subtract(aplicado).min(rentaDeMas);
        BigDecimal libreGarantia = disponible.subtract(aplicado);
        BigDecimal libreRenta = rentaDeMas.subtract(aplicadoRenta);
        if (totalDanos.compareTo(libreGarantia.add(libreRenta)) > 0) {
            throw ErrorNegocio.validacion("danos", "Los descuentos superan la garantía y la renta pagada de más "
                    + "disponibles después de cubrir la deuda (" + libreGarantia.add(libreRenta) + ")");
        }
        BigDecimal danosGarantia = totalDanos.min(libreGarantia);
        BigDecimal resto = libreGarantia.subtract(danosGarantia);
        BigDecimal restoRenta = libreRenta.subtract(totalDanos.subtract(danosGarantia));
        boolean cobrado = c.cobrado();
        Lugar l = disponible.signum() > 0 || rentaDeMas.signum() > 0
                ? lugar(c, d.origen(), d.sedeId(), d.cajaId(), d.apartadoId(), d.cuentaId()) : null;
        // Parte de cada daño que cubre la renta, después de lo que cubre la garantía
        List<BigDecimal> danosRenta = new ArrayList<>();
        if (disponible.signum() > 0) {
            // La compensación de la garantía: sale en un COBRADO (se devuelve) y entra en un PAGADO (se recupera)
            String compensa = cobrado ? DEVOLUCION_GARANTIA : GARANTIA_RECUPERADA;
            if (aplicado.signum() > 0) {
                AlquilerPago p = nuevoPago(c, l, hoy, aplicado, null, "Garantía", null, true);
                AlquilerGarantia g = garantia(c, AlquilerGarantia.APLICACION_DEUDA, hoy, aplicado, "Deuda pendiente", l);
                g.setPagoId(p.getId());
                Map<String, BigDecimal> porCategoria = aplicar(c, p, lista);
                if (cobrado) {
                    moverPago(c, p, l, porCategoria);
                    g.setMovimientoId(id(mover(l, compensa, false, aplicado, hoy, ORIGEN_GARANTIA, g.getId(), c,
                            "Garantía aplicada a la deuda")));
                } else {
                    g.setMovimientoId(id(mover(l, compensa, true, aplicado, hoy, ORIGEN_GARANTIA, g.getId(), c,
                            "Garantía aplicada a la deuda")));
                    moverPago(c, p, l, porCategoria);
                }
                resumen.append("; garantía aplicada a la deuda ").append(aplicado);
            }
            BigDecimal queda = libreGarantia;
            for (DanoDatos x : danos) {
                BigDecimal total = positivo(x.monto(), "danos.monto");
                BigDecimal monto = total.min(queda);
                queda = queda.subtract(monto);
                danosRenta.add(total.subtract(monto));
                if (monto.signum() <= 0) continue;
                String concepto = largo(x.concepto().trim(), 200, "danos.concepto");
                AlquilerGarantia g = garantia(c, AlquilerGarantia.DESCUENTO, hoy, monto, concepto, l);
                // Primero lo que entra, para que la regla de efectivo solo mire lo que de verdad sale
                if (cobrado) {
                    g.setMovimientoId(id(mover(l, DANOS_COBRADOS, true, monto, hoy, ORIGEN_GARANTIA, g.getId(), c,
                            "Daños: " + concepto)));
                    g.setMovimiento2Id(id(mover(l, compensa, false, monto, hoy, ORIGEN_GARANTIA, g.getId(), c,
                            "Garantía retenida por daños")));
                } else {
                    g.setMovimiento2Id(id(mover(l, compensa, true, monto, hoy, ORIGEN_GARANTIA, g.getId(), c,
                            "Garantía retenida por daños")));
                    g.setMovimientoId(id(mover(l, ALQUILER, false, monto, hoy, ORIGEN_GARANTIA, g.getId(), c,
                            "Daños: " + concepto)));
                }
                resumen.append("; daños ").append(monto).append(" (").append(concepto).append(")");
            }
            if (resto.signum() > 0) {
                AlquilerGarantia g = garantia(c, AlquilerGarantia.DEVOLUCION, hoy, resto, null, l);
                g.setMovimientoId(id(mover(l, compensa, !cobrado, resto, hoy, ORIGEN_GARANTIA, g.getId(), c,
                        cobrado ? "Devolución de garantía" : "Garantía recuperada")));
                resumen.append(cobrado ? "; garantía devuelta " : "; garantía recuperada ").append(resto);
            }
            c.setGarantiaEstado(AlquilerContrato.LIQUIDADA);
        } else {
            danos.forEach(x -> danosRenta.add(x.monto()));
        }
        if (rentaDeMas.signum() > 0) {
            liquidarRenta(c, l, hoy, lista, aplicadoRenta, danos, danosRenta, restoRenta, resumen);
        }
        c.setEstado(AlquilerContrato.FINALIZADO);
        String nota = largo(texto(d.nota()), 300, "nota");
        evento(c, "FINALIZACION", null, null, resumen + (nota == null ? "" : " — " + nota));
        em.flush();
        return vista(c, refrescar(c, hoy));
    }

    /**
     * Cobra por días la renta del mes de fin y deja en cero la de los meses posteriores que quedaron por tener pagos.
     * Lo pagado por encima de la renta nueva pasa a {@code rentaDevuelta}; devuelve su total. Los cargos y la mora no
     * se reparten: si la cuota ya no debe renta ni cargos, su mora se fija para que no baje a cero.
     */
    private BigDecimal rentaPorDias(AlquilerContrato c, List<Estado> lista, StringBuilder resumen) {
        LocalDate mesFin = mes(c.getFin());
        BigDecimal total = BigDecimal.ZERO;
        BigDecimal usada = BigDecimal.ZERO;
        for (Estado e : lista) {
            AlquilerCuota q = e.cuota();
            if (q.getMes().isBefore(mesFin)) continue;
            BigDecimal anterior = q.getRenta();
            String detalle;
            BigDecimal nueva;
            if (q.getMes().equals(mesFin)) {
                CalculoPeriodos.RentaPorDias r = CalculoPeriodos.rentaPorDias(anterior, c.getInicio(), c.getFin());
                nueva = r.monto();
                detalle = YearMonth.from(q.getMes()) + ": " + r.usados() + " de " + r.delMes() + " días";
            } else {
                nueva = BigDecimal.ZERO.setScale(2);
                detalle = YearMonth.from(q.getMes()) + ": 0 días";
            }
            usada = usada.add(nueva);
            if (nueva.compareTo(anterior) == 0) continue;
            q.setRentaCompleta(anterior);
            q.setRenta(nueva);
            BigDecimal deMas = q.getPagadoRenta().subtract(nueva).max(BigDecimal.ZERO);
            if (deMas.signum() > 0) {
                q.setRentaDevuelta(deMas);
                q.setPagadoRenta(nueva);
                total = total.add(deMas);
            }
            if (e.saldoRenta().add(e.saldoCargos()).signum() <= 0) {
                q.setMoraFijada(true);
            }
            evento(c, "ULTIMO_MES", q.getId(), nueva, detalle + ", de " + anterior.setScale(2) + " a "
                    + nueva.setScale(2) + (deMas.signum() > 0 ? "; pagado de más " + deMas.setScale(2) : ""));
        }
        resumen.append("; último mes por días, renta usada ").append(usada.setScale(2));
        if (total.signum() > 0) {
            resumen.append(", renta pagada de más ").append(total.setScale(2));
        }
        return total;
    }

    /**
     * La renta pagada de más, después de la garantía: cubre la deuda con un cobro o pago compensado, luego la parte de
     * los daños que la garantía no alcanzó, y el resto se devuelve. Aparte de la garantía: en un COBRADO sale como
     * DEVOLUCION_ALQUILER (GASTO) y en un PAGADO entra como ALQUILER_DEVUELTO (OTRO_INGRESO). Primero lo que entra.
     */
    private void liquidarRenta(AlquilerContrato c, Lugar l, LocalDate hoy, List<Estado> lista, BigDecimal aplicado,
                               List<DanoDatos> danos, List<BigDecimal> danosRenta, BigDecimal resto,
                               StringBuilder resumen) {
        boolean cobrado = c.cobrado();
        String compensa = cobrado ? DEVOLUCION_ALQUILER : ALQUILER_DEVUELTO;
        if (aplicado.signum() > 0) {
            AlquilerPago p = nuevoPago(c, l, hoy, aplicado, null, "Renta pagada de más", null, true);
            Map<String, BigDecimal> porCategoria = aplicar(c, p, lista);
            if (cobrado) {
                moverPago(c, p, l, porCategoria);
                mover(l, compensa, false, aplicado, hoy, ORIGEN_RENTA_DEVUELTA, c.getId(), c,
                        "Renta pagada de más aplicada a la deuda");
            } else {
                mover(l, compensa, true, aplicado, hoy, ORIGEN_RENTA_DEVUELTA, c.getId(), c,
                        "Renta pagada de más aplicada a la deuda");
                moverPago(c, p, l, porCategoria);
            }
            resumen.append("; renta pagada de más aplicada a la deuda ").append(aplicado);
        }
        for (int i = 0; i < danos.size(); i++) {
            BigDecimal monto = danosRenta.get(i);
            if (monto.signum() <= 0) continue;
            String concepto = largo(danos.get(i).concepto().trim(), 200, "danos.concepto");
            if (cobrado) {
                mover(l, DANOS_COBRADOS, true, monto, hoy, ORIGEN_RENTA_DEVUELTA, c.getId(), c, "Daños: " + concepto);
                mover(l, compensa, false, monto, hoy, ORIGEN_RENTA_DEVUELTA, c.getId(), c,
                        "Renta pagada de más retenida por daños");
            } else {
                mover(l, compensa, true, monto, hoy, ORIGEN_RENTA_DEVUELTA, c.getId(), c,
                        "Renta pagada de más retenida por daños");
                mover(l, ALQUILER, false, monto, hoy, ORIGEN_RENTA_DEVUELTA, c.getId(), c, "Daños: " + concepto);
            }
            resumen.append("; daños con renta pagada de más ").append(monto).append(" (").append(concepto).append(")");
        }
        if (resto.signum() > 0) {
            mover(l, compensa, !cobrado, resto, hoy, ORIGEN_RENTA_DEVUELTA, c.getId(), c,
                    cobrado ? "Devolución de alquiler" : "Alquiler devuelto");
            resumen.append(cobrado ? "; alquiler devuelto " : "; alquiler recuperado ").append(resto.setScale(2));
        }
    }

    private static UUID id(Registro r) {
        return r == null ? null : r.movimientoId();
    }

    @Transactional
    public ContratoVista anular(UUID contratoId, String motivo) {
        SoporteFinanzas.tomarTurno(em);
        AlquilerContrato c = propio(contratoId);
        if (c.anulado()) {
            throw ErrorNegocio.conflicto("El contrato ya está anulado");
        }
        String texto = largo(obligatorio(motivo, "motivo", "Indique el motivo de la anulación"), 300, "motivo");
        boolean conCobros = pagos.findByContratoIdOrderByFechaAscCreadoEnAsc(c.getId()).stream()
                .anyMatch(AlquilerPago::vigente);
        if (conCobros || !garantias.findByContratoIdOrderByRegistradoEnAsc(c.getId()).isEmpty()) {
            throw ErrorNegocio.regla("CONTRATO_CON_MOVIMIENTOS", "El contrato " + c.getNumero()
                    + " tiene cobros, pagos o movimientos de garantía; anúlelos o finalice el contrato");
        }
        c.setEstado(AlquilerContrato.ANULADO);
        c.setMotivoAnulacion(texto);
        evento(c, "ANULACION", null, null, texto);
        em.flush();
        return vista(c, cuotas.estados(cuotasRepo.findByContratoIdOrderByMesAsc(c.getId()), c.getId()));
    }

    private void evento(AlquilerContrato c, String tipo, UUID cuotaId, BigDecimal monto, String detalle) {
        AlquilerEvento e = new AlquilerEvento();
        e.setContratoId(c.getId());
        e.setTipo(tipo);
        e.setCuotaId(cuotaId);
        e.setMonto(monto);
        e.setDetalle(detalle.length() > 1000 ? detalle.substring(0, 1000) : detalle);
        e.setUsuarioId(LibroCuentas.usuario());
        eventos.save(e);
    }

    // =====================================================================
    // Consultas
    // =====================================================================

    @Transactional
    public ContratoVista consultar(UUID id) {
        SoporteFinanzas.tomarTurno(em);
        AlquilerContrato c = visible(id);
        return vista(c, refrescar(c, Fechas.hoy()));
    }

    @Transactional
    public ListaContratos listar(String direccion, String estado, String contraparte, UUID sedeId) {
        SoporteFinanzas.tomarTurno(em);
        java.util.function.Predicate<UUID> enSedes = enSedes(sedeId);
        String texto = texto(contraparte) == null ? null : "%" + contraparte.trim().toLowerCase() + "%";
        List<ResumenContrato> r = new ArrayList<>();
        BigDecimal deuda = BigDecimal.ZERO;
        BigDecimal vencido = BigDecimal.ZERO;
        for (AlquilerContrato x : contratos.buscar(texto(direccion), texto(estado), texto)) {
            if (!enSedes.test(x.getSedeId())) continue;
            AlquilerContrato c = x.anulado() ? x : bloquear(x.getId());
            List<Estado> lista = c.anulado() ? List.of() : refrescar(c, Fechas.hoy());
            ResumenContrato s = resumen(c, lista);
            deuda = deuda.add(s.deuda());
            vencido = vencido.add(s.vencido());
            r.add(s);
        }
        return new ListaContratos(r, deuda, vencido);
    }

    /** Cuotas por vencer de los contratos de las sedes que el usuario consulta. */
    @Transactional
    public List<Vencimiento> vencimientos(Integer dias, UUID sedeId) {
        SoporteFinanzas.tomarTurno(em);
        java.util.function.Predicate<UUID> enSedes = enSedes(sedeId);
        java.util.Set<UUID> contratosVisibles = new java.util.HashSet<>();
        contratos.findAll().forEach(c -> {
            if (enSedes.test(c.getSedeId())) contratosVisibles.add(c.getId());
        });
        return vencimientos(dias).stream().filter(v -> contratosVisibles.contains(v.contratoId())).toList();
    }

    /** Con {@code sedeId}, esa sede; sin él, las sedes del usuario. Lo de toda la empresa (sin sede) siempre entra. */
    private java.util.function.Predicate<UUID> enSedes(UUID sedeId) {
        java.util.Optional<java.util.Set<UUID>> visibles = sedes.paraConsulta(sedeId);
        return id -> id == null || visibles.map(v -> v.contains(id)).orElse(true);
    }

    /** Cuotas por vencer de todas las sedes, para los avisos. */
    @Transactional
    public List<Vencimiento> vencimientos(Integer dias) {
        SoporteFinanzas.tomarTurno(em);
        int n = dias == null ? 7 : dias;
        if (n < 0 || n > 366) {
            throw ErrorNegocio.validacion("dias", "Indique de 0 a 366 días");
        }
        LocalDate hoy = Fechas.hoy();
        LocalDate hasta = hoy.plusDays(n);
        List<Vencimiento> r = new ArrayList<>();
        for (AlquilerContrato x : contratos.findByEstadoIn(List.of(AlquilerContrato.VIGENTE,
                AlquilerContrato.FINALIZADO))) {
            AlquilerContrato c = bloquear(x.getId());
            for (Estado e : refrescar(c, hoy)) {
                AlquilerCuota q = e.cuota();
                if (e.saldo().signum() > 0 && !q.getVencimiento().isAfter(hasta)) {
                    r.add(new Vencimiento(c.getId(), c.getNumero(), c.getContraparte(), c.getDireccion(), q.getId(),
                            YearMonth.from(q.getMes()), q.getVencimiento(), e.saldo(), e.saldoMora(),
                            q.getVencimiento().isBefore(hoy), c.getSedeId()));
                }
            }
        }
        r.sort(Comparator.comparing(Vencimiento::vencimiento).thenComparing(Vencimiento::numero));
        return r;
    }

    @Transactional
    public Neto neto(UUID contratoId, YearMonth desde, YearMonth hasta) {
        SoporteFinanzas.tomarTurno(em);
        if (desde == null || hasta == null || hasta.isBefore(desde)) {
            throw ErrorNegocio.validacion("hasta", "Indique un rango de meses válido (desde y hasta)");
        }
        AlquilerContrato local = visible(contratoId);
        if (local.cobrado()) {
            throw ErrorNegocio.validacion("contratoId", "El neto se consulta sobre un contrato PAGADO");
        }
        LocalDate hoy = Fechas.hoy();
        Map<LocalDate, BigDecimal> costo = montosPorMes(local.anulado() ? List.of() : refrescar(local, hoy));
        List<ResumenContrato> subarriendos = new ArrayList<>();
        Map<LocalDate, BigDecimal> cobrado = new HashMap<>();
        for (AlquilerContrato x : contratos.findByContratoLocalId(local.getId())) {
            if (x.anulado() || !sedes.visible(x.getSedeId())) continue;
            AlquilerContrato c = bloquear(x.getId());
            List<Estado> lista = refrescar(c, hoy);
            subarriendos.add(resumen(c, lista));
            montosPorMes(lista).forEach((k, v) -> cobrado.merge(k, v, BigDecimal::add));
        }
        List<NetoMes> meses = new ArrayList<>();
        BigDecimal tl = BigDecimal.ZERO;
        BigDecimal tc = BigDecimal.ZERO;
        for (YearMonth m = desde; !m.isAfter(hasta); m = m.plusMonths(1)) {
            BigDecimal l = costo.getOrDefault(m.atDay(1), BigDecimal.ZERO);
            BigDecimal cb = cobrado.getOrDefault(m.atDay(1), BigDecimal.ZERO);
            meses.add(new NetoMes(m, l, cb, l.subtract(cb)));
            tl = tl.add(l);
            tc = tc.add(cb);
        }
        return new Neto(local.getId(), local.getNumero(), desde, hasta, tl, tc, tl.subtract(tc), subarriendos, meses);
    }

    /** Renta más cargos de cada mes, pagados o no. */
    private static Map<LocalDate, BigDecimal> montosPorMes(List<Estado> lista) {
        Map<LocalDate, BigDecimal> r = new HashMap<>();
        for (Estado e : lista) {
            r.merge(e.cuota().getMes(), e.cuota().getRenta().add(e.totalCargos()), BigDecimal::add);
        }
        return r;
    }

    // =====================================================================
    // Vistas
    // =====================================================================

    private ResumenContrato resumen(AlquilerContrato c, List<Estado> lista) {
        LocalDate hoy = Fechas.hoy();
        BigDecimal deuda = BigDecimal.ZERO;
        BigDecimal vencido = BigDecimal.ZERO;
        LocalDate proximo = null;
        for (Estado e : lista) {
            BigDecimal s = e.saldo();
            if (s.signum() <= 0) continue;
            deuda = deuda.add(s);
            if (e.cuota().getVencimiento().isBefore(hoy)) vencido = vencido.add(s);
            if (proximo == null || e.cuota().getVencimiento().isBefore(proximo)) proximo = e.cuota().getVencimiento();
        }
        return new ResumenContrato(c.getId(), c.getNumero(), c.getDireccion(), c.getContraparte(), c.getEspacio(),
                c.getEstado(), rentaVigente(c), deuda, vencido, proximo);
    }

    private BigDecimal rentaVigente(AlquilerContrato c) {
        List<AlquilerRenta> h = cuotas.historial(c.getId());
        return h.isEmpty() ? c.getRenta() : CuotasAlquiler.renta(h, mes(Fechas.hoy()));
    }

    private ContratoVista vista(AlquilerContrato c, List<Estado> lista) {
        LocalDate hoy = Fechas.hoy();
        ResumenContrato s = resumen(c, lista);
        List<CuotaVista> cuotasV = lista.stream().map(e -> new CuotaVista(e.cuota().getId(),
                YearMonth.from(e.cuota().getMes()), e.cuota().getVencimiento(), e.cuota().getRenta(), e.totalCargos(),
                e.cuota().getMora(), e.cuota().getMoraCondonada(), e.pagado(), e.saldo(), e.saldoMora(),
                c.anulado() ? AlquilerContrato.ANULADO : e.estado(hoy),
                e.cargos().stream().map(x -> new CargoVista(x.getId(), x.getConcepto(), x.getCategoria(), x.getMonto(),
                        x.getPagado(), x.getServicioId(), x.getObligacionId())).toList(),
                e.cuota().getRentaCompleta(), e.cuota().getRentaDevuelta())).toList();
        List<PagoVista> pagosV = pagos.findByContratoIdOrderByFechaAscCreadoEnAsc(c.getId()).stream()
                .map(this::vista).toList();
        List<GarantiaVista> garantiasV = garantias.findByContratoIdOrderByRegistradoEnAsc(c.getId()).stream()
                .map(g -> new GarantiaVista(g.getId(), g.getTipo(), g.getFecha(), g.getMonto(), g.getConcepto(),
                        g.getOrigen(), g.getPagoId())).toList();
        Set<UUID> ids = new HashSet<>();
        List<AlquilerServicio> suyos = servicios.findByContratoId(c.getId());
        suyos.forEach(x -> ids.add(x.getGastoId()));
        Map<UUID, String> nombres = gastos.findAllById(ids).stream()
                .collect(Collectors.toMap(GastoFijo::getId, GastoFijo::getNombre));
        List<ServicioVista> serviciosV = suyos.stream().map(x -> new ServicioVista(x.getId(), x.getGastoId(),
                nombres.get(x.getGastoId()), x.getTipo(), x.getValor())).toList();
        List<RentaVista> rentasV = cuotas.historial(c.getId()).stream()
                .map(r -> new RentaVista(YearMonth.from(r.getDesde()), r.getRenta(), r.getNota(), r.getRegistradoEn()))
                .toList();
        List<EventoVista> eventosV = eventos.findByContratoIdOrderByRegistradoEnAsc(c.getId()).stream()
                .map(e -> new EventoVista(e.getTipo(), e.getCuotaId(), e.getMonto(), e.getDetalle(), e.getUsuarioId(),
                        e.getRegistradoEn())).toList();
        return new ContratoVista(c.getId(), c.getNumero(), c.getDireccion(), c.getContraparte(), c.getDocumento(),
                c.getTelefono(), c.getEspacio(), c.getSedeId(), c.getInicio(), c.getFin(), c.getDiaPago(), s.renta(),
                c.getContratoLocalId(), c.getGarantia(), c.getGarantiaEstado(), c.getMoraTipo(), c.getMoraMonto(),
                c.getMoraGracia(), c.getEstado(), c.getNota(), c.getMotivoAnulacion(), s.deuda(), s.vencido(),
                s.proximoVencimiento(), cuotasV, pagosV, garantiasV, serviciosV, rentasV, eventosV);
    }

    private PagoVista vista(AlquilerPago p) {
        Map<UUID, LocalDate> meses = new HashMap<>();
        List<AplicacionVista> apps = aplicaciones.findByPagoId(p.getId()).stream()
                .map(a -> new AplicacionVista(a.getCuotaId(), YearMonth.from(meses.computeIfAbsent(a.getCuotaId(),
                        k -> cuotasRepo.findById(k).map(AlquilerCuota::getMes).orElse(LocalDate.of(1, 1, 1)))),
                        a.getConcepto(), a.getCargoId(), a.getMonto())).toList();
        return new PagoVista(p.getId(), p.getContratoId(), p.getFecha(), p.getMonto(), p.getOrigen(), p.getSedeId(),
                p.getCajaId(), p.getApartadoId(), p.getCuentaId(), p.getMedio(), p.getReferencia(), p.isConGarantia(),
                p.getEstado(), p.getMotivoAnulacion(), apps);
    }
}
