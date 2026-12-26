package pe.gestion.finanzas.servicio;

import static pe.gestion.finanzas.servicio.SoporteFinanzas.largo;
import static pe.gestion.finanzas.servicio.SoporteFinanzas.obligatorio;
import static pe.gestion.finanzas.servicio.SoporteFinanzas.positivo;
import static pe.gestion.finanzas.servicio.SoporteFinanzas.texto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.finanzas.datos.GastoFijo;
import pe.gestion.finanzas.datos.GastoObligacion;
import pe.gestion.finanzas.datos.GastoPago;
import pe.gestion.finanzas.datos.RepositoriosGastosAlquileres.GastoPagoRepositorio;
import pe.gestion.finanzas.datos.RepositoriosGastosAlquileres.GastoRepositorio;
import pe.gestion.finanzas.datos.RepositoriosGastosAlquileres.ObligacionRepositorio;
import pe.gestion.finanzas.servicio.CalculoPeriodos.Periodo;
import pe.gestion.finanzas.servicio.DineroFinanzas.Concepto;
import pe.gestion.finanzas.servicio.DineroFinanzas.Lugar;
import pe.gestion.finanzas.servicio.DineroFinanzas.Registro;

/**
 * Gastos fijos programados (luz, agua, internet, alquiler, vigilancia): sus obligaciones por período, generadas al
 * consultar u operar; el recibo con el monto real; los pagos desde caja, fondo, cuenta o por fuera, con anulación; la
 * omisión de un período; los vencimientos y el resumen estimado contra real.
 */
@Service
public class GastosFijosServicio {

    static final String OMITIDA = "OMITIDA";
    private static final String ORIGEN_PAGO = "GASTO_FIJO";
    private static final String ORIGEN_ANULACION = "ANULACION_GASTO_FIJO";

    public record GastoDatos(String nombre, String categoria, String frecuencia, Integer dia, YearMonth mesInicio,
                             YearMonth mesFin, UUID sedeId, UUID proveedorId, String proveedor, String suministro,
                             String forma, BigDecimal monto, BigDecimal estimado, String nota) {}

    public record GastoVista(UUID id, String nombre, String categoria, String categoriaNombre, String frecuencia,
                             int dia, YearMonth mesInicio, YearMonth mesFin, UUID sedeId, UUID proveedorId,
                             String proveedor, String suministro, String forma, BigDecimal monto, BigDecimal estimado,
                             boolean activo, String nota, BigDecimal pendiente, LocalDate proximoVencimiento) {}

    public record ReciboDatos(BigDecimal monto, String numero, LocalDate emision, LocalDate vencimiento) {}

    public record PagoDatos(LocalDate fecha, BigDecimal monto, String origen, UUID sedeId, UUID cajaId,
                            UUID apartadoId, UUID cuentaId, String medio, String referencia) {}

    public record PagoVista(UUID id, UUID obligacionId, LocalDate fecha, BigDecimal monto, String origen, UUID sedeId,
                            UUID cajaId, UUID apartadoId, UUID cuentaId, String medio, String referencia,
                            UUID movimientoId, String estado, String motivoAnulacion) {}

    public record ObligacionVista(UUID id, UUID gastoId, String gasto, String categoria, LocalDate periodoInicio,
                                  LocalDate periodoFin, LocalDate vencimiento, BigDecimal estimado, BigDecimal monto,
                                  BigDecimal pagado, BigDecimal pendiente, String estado, boolean esperaRecibo,
                                  boolean recibo, String reciboNumero, LocalDate reciboEmision, String motivoOmision,
                                  List<PagoVista> pagos) {}

    public record ResultadoPago(PagoVista pago, ObligacionVista obligacion, boolean repetido) {}

    public record Vencimiento(UUID obligacionId, UUID gastoId, String gasto, UUID sedeId, LocalDate periodoInicio,
                              LocalDate periodoFin, LocalDate vencimiento, BigDecimal monto, BigDecimal pendiente,
                              boolean esperaRecibo, boolean vencida) {}

    public record ResumenGasto(UUID gastoId, String nombre, BigDecimal estimado, BigDecimal real, BigDecimal pagado,
                               BigDecimal pendiente, BigDecimal diferencia, int omitidas) {}

    public record ResumenCategoria(String categoria, String nombre, BigDecimal estimado, BigDecimal real,
                                   BigDecimal pagado, BigDecimal pendiente, BigDecimal diferencia, int omitidas,
                                   List<ResumenGasto> gastos) {}

    public record Resumen(YearMonth desde, YearMonth hasta, BigDecimal estimado, BigDecimal real, BigDecimal pagado,
                          BigDecimal pendiente, BigDecimal diferencia, int omitidas, List<ResumenCategoria> categorias) {}

    private final GastoRepositorio gastos;
    private final ObligacionRepositorio obligaciones;
    private final GastoPagoRepositorio pagos;
    private final DineroFinanzas dinero;
    private final RepartoServicios reparto;
    private final ListasValores listas;
    private final SedeConsulta sedes;

    @PersistenceContext
    private EntityManager em;

    GastosFijosServicio(GastoRepositorio gastos, ObligacionRepositorio obligaciones, GastoPagoRepositorio pagos,
                        DineroFinanzas dinero, RepartoServicios reparto, ListasValores listas, SedeConsulta sedes) {
        this.gastos = gastos;
        this.obligaciones = obligaciones;
        this.pagos = pagos;
        this.dinero = dinero;
        this.reparto = reparto;
        this.listas = listas;
        this.sedes = sedes;
    }

    // =====================================================================
    // Registro y edición
    // =====================================================================

    /** Categoría activa de egreso de caja que no es de sistema. */
    private ListasValores.Item categoria(String codigo) {
        String c = obligatorio(codigo, "categoria", "Indique la categoría de egreso del gasto");
        ListasValores.Item i = listas.activoRequerido(ListasValores.CATEGORIA_EGRESO_CAJA, c, "categoria");
        if (i.atributoVerdadero("sistema")) {
            throw ErrorNegocio.validacion("categoria", "La categoría " + i.nombre() + " la registra el sistema");
        }
        if (i.atributoTexto("naturaleza") == null) {
            throw ErrorNegocio.validacion("categoria", "La categoría " + i.nombre() + " no tiene naturaleza");
        }
        return i;
    }

    private void aplicar(GastoFijo g, GastoDatos d) {
        g.setNombre(largo(obligatorio(d.nombre(), "nombre", "Indique el nombre del gasto"), 120, "nombre"));
        g.setCategoria(categoria(d.categoria()).codigo());
        String frecuencia = obligatorio(d.frecuencia(), "frecuencia", "Indique la frecuencia");
        Integer meses = CalculoPeriodos.FRECUENCIAS.get(frecuencia);
        if (meses == null) {
            throw ErrorNegocio.validacion("frecuencia",
                    "La frecuencia debe ser MENSUAL, BIMESTRAL, TRIMESTRAL, SEMESTRAL o ANUAL");
        }
        g.setFrecuencia(frecuencia);
        g.setMeses(meses);
        if (d.dia() == null || d.dia() < 1 || d.dia() > 31) {
            throw ErrorNegocio.validacion("dia", "Indique el día de vencimiento (1 a 31)");
        }
        g.setDia(d.dia());
        if (d.mesInicio() == null) {
            throw ErrorNegocio.validacion("mesInicio", "Indique el mes de inicio");
        }
        g.setMesInicio(d.mesInicio().atDay(1));
        if (d.mesFin() != null && d.mesFin().isBefore(d.mesInicio())) {
            throw ErrorNegocio.validacion("mesFin", "El mes de fin no puede ser anterior al de inicio");
        }
        g.setMesFin(d.mesFin() == null ? null : d.mesFin().atDay(1));
        g.setSedeId(d.sedeId() == null ? null : sedes.resolverParaEscribir(d.sedeId()));
        g.setProveedorId(d.proveedorId());
        g.setProveedor(largo(texto(d.proveedor()), 200, "proveedor"));
        g.setSuministro(largo(texto(d.suministro()), 60, "suministro"));
        String forma = obligatorio(d.forma(), "forma", "Indique si el monto es FIJO o por RECIBO");
        if (GastoFijo.FIJO.equals(forma)) {
            g.setMonto(positivo(d.monto(), "monto"));
            g.setEstimado(null);
        } else if (GastoFijo.RECIBO.equals(forma)) {
            g.setMonto(null);
            g.setEstimado(d.estimado() == null ? null : SoporteFinanzas.noNegativo(d.estimado(), "estimado"));
        } else {
            throw ErrorNegocio.validacion("forma", "La forma debe ser FIJO o RECIBO");
        }
        g.setForma(forma);
        g.setNota(largo(texto(d.nota()), 300, "nota"));
    }

    @Transactional
    public GastoVista registrar(GastoDatos d) {
        SoporteFinanzas.tomarTurno(em);
        SoporteFinanzas.exigirSedeOTodas(sedes, d.sedeId());
        GastoFijo g = new GastoFijo();
        aplicar(g, d);
        g = gastos.saveAndFlush(g);
        List<GastoObligacion> lista = generar(g);
        return vista(g, lista);
    }

    /** Obligación sin pagos ni recibo: sus montos, vencimiento y categoría siguen al gasto. */
    private static boolean editable(GastoObligacion o) {
        return o.getPagado().signum() == 0 && !o.isRecibo();
    }

    @Transactional
    public GastoVista editar(UUID id, GastoDatos d) {
        SoporteFinanzas.tomarTurno(em);
        GastoFijo g = bloquear(id);
        SoporteFinanzas.exigirSedeOTodas(sedes, g.getSedeId());
        SoporteFinanzas.exigirSedeOTodas(sedes, d.sedeId());
        int mesesAntes = g.getMeses();
        LocalDate inicioAntes = g.getMesInicio();
        aplicar(g, d);
        List<GastoObligacion> lista = obligaciones.findByGastoIdOrderByPeriodoInicioAsc(g.getId());
        if (mesesAntes != g.getMeses() || !inicioAntes.equals(g.getMesInicio())) {
            // Otra frecuencia o inicio rehace los períodos: solo si ninguno tiene recibo, omisión o pagos
            boolean usado = lista.stream().anyMatch(o -> !editable(o) || o.isOmitida()
                    || pagos.existsByObligacionId(o.getId()));
            if (usado) {
                throw ErrorNegocio.conflicto("El gasto ya tiene obligaciones con pagos, recibos u omisiones; "
                        + "no puede cambiar su frecuencia ni su mes de inicio");
            }
            obligaciones.deleteAll(lista);
            obligaciones.flush();
        } else {
            for (GastoObligacion o : lista) {
                boolean fueraDelFin = g.getMesFin() != null && o.getPeriodoInicio().isAfter(g.getMesFin());
                if (fueraDelFin && editable(o) && !o.isOmitida() && !pagos.existsByObligacionId(o.getId())) {
                    obligaciones.delete(o);
                } else if (editable(o) && !fueraDelFin) {
                    seguirAlGasto(g, o);
                    reparto.repartir(g, o);
                }
            }
            obligaciones.flush();
        }
        return vista(g, generar(g));
    }

    private static void seguirAlGasto(GastoFijo g, GastoObligacion o) {
        o.setCategoria(g.getCategoria());
        o.setEstimado(g.porRecibo() ? g.getEstimado() : g.getMonto());
        o.setMonto(g.porRecibo() ? SoporteFinanzas.cero(g.getEstimado()) : g.getMonto());
        LocalDate ultimoMes = o.getPeriodoFin().withDayOfMonth(1);
        o.setVencimiento(CalculoPeriodos.dia(ultimoMes, g.getDia()));
    }

    @Transactional
    public GastoVista activar(UUID id, boolean activo) {
        SoporteFinanzas.tomarTurno(em);
        GastoFijo g = bloquear(id);
        SoporteFinanzas.exigirSedeOTodas(sedes, g.getSedeId());
        if (activo && !g.isActivo()) {
            g.setActivo(true);
        } else if (!activo) {
            g.setActivo(false);
        }
        return vista(g, generar(g));
    }

    // =====================================================================
    // Generación de obligaciones
    // =====================================================================

    /** Genera las obligaciones que faltan de un gasto activo (bloqueado) y devuelve todas, en orden de período. */
    private List<GastoObligacion> generar(GastoFijo g) {
        List<GastoObligacion> existentes = obligaciones.findByGastoIdOrderByPeriodoInicioAsc(g.getId());
        if (!g.isActivo()) {
            return existentes;
        }
        Set<LocalDate> hechos = existentes.stream().map(GastoObligacion::getPeriodoInicio).collect(Collectors.toSet());
        List<GastoObligacion> r = new ArrayList<>(existentes);
        boolean nuevas = false;
        for (Periodo p : CalculoPeriodos.periodos(g.getMesInicio(), g.getMesFin(), g.getMeses(), g.getDia(),
                Fechas.hoy())) {
            if (hechos.contains(p.inicio())) {
                continue;
            }
            GastoObligacion o = new GastoObligacion();
            o.setGastoId(g.getId());
            o.setPeriodoInicio(p.inicio());
            o.setPeriodoFin(p.fin());
            o.setVencimiento(p.vencimiento());
            seguirAlGasto(g, o);
            o = obligaciones.save(o);
            reparto.repartir(g, o);
            r.add(o);
            nuevas = true;
        }
        if (nuevas) {
            r.sort(Comparator.comparing(GastoObligacion::getPeriodoInicio));
        }
        return r;
    }

    /** Genera las obligaciones de todos los gastos activos, cada uno con su fila bloqueada. */
    private Map<UUID, GastoFijo> generarTodos() {
        Map<UUID, GastoFijo> r = new HashMap<>();
        for (GastoFijo g : gastos.findAllByOrderByNombreAsc()) {
            if (g.isActivo()) {
                g = bloquear(g.getId());
                generar(g);
            }
            r.put(g.getId(), g);
        }
        return r;
    }

    /** Bloquea el gasto y lo vuelve a leer: quien llama pudo cargarlo antes de que otro lo cambiara. */
    private GastoFijo bloquear(UUID id) {
        GastoFijo g = gastos.bloquear(id)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Gasto fijo no encontrado"));
        em.refresh(g);
        return g;
    }

    /** Gasto bloqueado que el usuario puede ver; uno de otra sede responde como inexistente. */
    private GastoFijo visible(UUID id) {
        GastoFijo g = bloquear(id);
        if (!sedes.visible(g.getSedeId())) {
            throw ErrorNegocio.noEncontrado("Gasto fijo no encontrado");
        }
        return g;
    }

    /** Obligación bloqueada de un gasto de las sedes del usuario o de toda la empresa, antes de mirar su estado. */
    private GastoObligacion bloquearObligacion(UUID id) {
        GastoObligacion o = obligaciones.bloquear(id)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Obligación no encontrada"));
        em.refresh(o);
        SoporteFinanzas.exigirSede(sedes, gastos.findById(o.getGastoId()).orElseThrow().getSedeId());
        return o;
    }

    // =====================================================================
    // Recibo, omisión y pagos
    // =====================================================================

    @Transactional
    public ObligacionVista registrarRecibo(UUID obligacionId, ReciboDatos d) {
        SoporteFinanzas.tomarTurno(em);
        GastoObligacion o = bloquearObligacion(obligacionId);
        GastoFijo g = gastos.findById(o.getGastoId()).orElseThrow();
        if (o.isOmitida()) {
            throw ErrorNegocio.conflicto("La obligación está omitida; reábrala para registrar su recibo");
        }
        if (o.getPagado().signum() > 0) {
            throw ErrorNegocio.conflicto("La obligación ya tiene pagos; anúlelos para corregir el recibo")
                    .con("pagado", o.getPagado());
        }
        if (g.porRecibo()) {
            o.setMonto(positivo(d.monto(), "monto"));
        }
        o.setRecibo(true);
        o.setReciboNumero(largo(texto(d.numero()), 60, "numero"));
        o.setReciboEmision(d.emision());
        if (d.vencimiento() != null) {
            o.setVencimiento(d.vencimiento());
        }
        obligaciones.flush();
        reparto.repartir(g, o);
        return vista(o, g);
    }

    @Transactional
    public ObligacionVista omitir(UUID obligacionId, String motivo) {
        SoporteFinanzas.tomarTurno(em);
        GastoObligacion o = bloquearObligacion(obligacionId);
        if (o.getPagado().signum() > 0) {
            throw ErrorNegocio.conflicto("La obligación tiene pagos; no se puede omitir").con("pagado", o.getPagado());
        }
        if (o.isOmitida()) {
            throw ErrorNegocio.conflicto("La obligación ya está omitida");
        }
        o.setOmitida(true);
        o.setMotivoOmision(largo(obligatorio(motivo, "motivo", "Indique por qué se omite el período"), 300, "motivo"));
        return vista(o, gastos.findById(o.getGastoId()).orElseThrow());
    }

    @Transactional
    public ObligacionVista reabrir(UUID obligacionId) {
        SoporteFinanzas.tomarTurno(em);
        GastoObligacion o = bloquearObligacion(obligacionId);
        if (!o.isOmitida()) {
            throw ErrorNegocio.conflicto("La obligación no está omitida");
        }
        o.setOmitida(false);
        o.setMotivoOmision(null);
        GastoFijo g = gastos.findById(o.getGastoId()).orElseThrow();
        reparto.repartir(g, o);
        return vista(o, g);
    }

    @Transactional
    public ResultadoPago pagar(UUID obligacionId, PagoDatos d, String clave) {
        SoporteFinanzas.tomarTurno(em);
        String idem = SoporteFinanzas.clave(clave);
        if (idem != null) {
            Optional<GastoPago> previo = pagos.findByIdempotencia(idem);
            if (previo.isPresent()) {
                GastoObligacion o = obligaciones.findById(previo.get().getObligacionId()).orElseThrow();
                GastoFijo g = gastos.findById(o.getGastoId()).orElseThrow();
                SoporteFinanzas.exigirSede(sedes, g.getSedeId());
                SoporteFinanzas.exigirSede(sedes, previo.get().getSedeId());
                return new ResultadoPago(vista(previo.get()), vista(o, g), true);
            }
        }
        GastoObligacion o = bloquearObligacion(obligacionId);
        GastoFijo g = gastos.findById(o.getGastoId()).orElseThrow();
        if (o.isOmitida()) {
            throw ErrorNegocio.conflicto("La obligación está omitida; reábrala para pagarla");
        }
        if (g.porRecibo() && !o.isRecibo()) {
            throw ErrorNegocio.regla("RECIBO_PENDIENTE", "Registre el recibo de " + g.getNombre()
                    + " antes de pagarlo");
        }
        BigDecimal monto = positivo(d.monto(), "monto");
        BigDecimal pendiente = o.getMonto().subtract(o.getPagado());
        if (monto.compareTo(pendiente) > 0) {
            throw ErrorNegocio.regla("PAGO_EXCEDE_DEUDA", "El pago de " + monto + " supera lo pendiente de " + pendiente)
                    .con("pendiente", pendiente);
        }
        LocalDate fecha = SoporteFinanzas.fecha(d.fecha(), "fecha");
        String origen = obligatorio(d.origen(), "origen", "Indique el origen del dinero");
        UUID sede = sedes.resolverParaEscribir(d.sedeId() != null ? d.sedeId() : g.getSedeId());
        Lugar lugar = new Lugar(origen, sede, d.cajaId(), d.apartadoId(), d.cuentaId());
        dinero.validar(lugar, "origen");
        Concepto concepto = dinero.concepto(o.getCategoria(), false);

        GastoPago p = new GastoPago();
        p.setObligacionId(o.getId());
        p.setFecha(fecha);
        p.setMonto(monto);
        p.setOrigen(origen);
        p.setSedeId(sede);
        p.setCajaId(d.cajaId());
        p.setApartadoId(SoporteFinanzas.FONDO.equals(origen) ? d.apartadoId() : null);
        p.setCuentaId(SoporteFinanzas.CUENTA.equals(origen) ? d.cuentaId() : null);
        p.setMedio(largo(texto(d.medio()), 60, "medio"));
        p.setReferencia(largo(texto(d.referencia()), 100, "referencia"));
        p.setIdempotencia(idem);
        try {
            p = pagos.saveAndFlush(p);
        } catch (DataIntegrityViolationException e) {
            throw ErrorNegocio.conflicto("Ya se está procesando un pago con la misma clave de idempotencia");
        }
        String motivo = "Pago de " + g.getNombre() + " " + YearMonth.from(o.getPeriodoInicio())
                + (p.getReferencia() == null ? "" : " — " + p.getReferencia());
        Registro r = dinero.mover(lugar, concepto, monto, fecha, ORIGEN_PAGO, p.getId(), p.getId(), g.getProveedorId(),
                g.getProveedor(), motivo);
        p.setMovimientoId(r == null ? null : r.movimientoId());
        o.setPagado(o.getPagado().add(monto));
        obligaciones.flush();
        return new ResultadoPago(vista(p), vista(o, g), false);
    }

    @Transactional
    public PagoVista anularPago(UUID pagoId, String motivo, UUID cajaId) {
        SoporteFinanzas.tomarTurno(em);
        GastoPago p = pagos.bloquear(pagoId).orElseThrow(() -> ErrorNegocio.noEncontrado("Pago no encontrado"));
        GastoObligacion o = bloquearObligacion(p.getObligacionId());
        SoporteFinanzas.exigirSede(sedes, p.getSedeId());
        if (!p.vigente()) {
            throw ErrorNegocio.conflicto("El pago ya está anulado");
        }
        String texto = largo(obligatorio(motivo, "motivo", "Indique el motivo de la anulación"), 300, "motivo");
        dinero.exigirDisponible(p.getOrigen());
        Lugar lugar = new Lugar(p.getOrigen(), p.getSedeId(), p.getCajaId(), p.getApartadoId(), p.getCuentaId());
        dinero.revertir(lugar, p.getMovimientoId(), cajaId, ORIGEN_ANULACION, texto);
        o.setPagado(o.getPagado().subtract(p.getMonto()));
        p.anular(texto, LibroCuentas.usuario());
        return vista(p);
    }

    // =====================================================================
    // Consultas
    // =====================================================================

    @Transactional
    public List<GastoVista> listar(UUID sedeId) {
        SoporteFinanzas.tomarTurno(em);
        java.util.function.Predicate<UUID> enSedes = enSedes(sedeId);
        List<GastoVista> r = new ArrayList<>();
        for (GastoFijo g : gastos.findAllByOrderByNombreAsc()) {
            if (!enSedes.test(g.getSedeId())) continue;
            GastoFijo b = g.isActivo() ? bloquear(g.getId()) : g;
            r.add(vista(b, generar(b)));
        }
        return r;
    }

    @Transactional
    public GastoVista consultar(UUID id) {
        SoporteFinanzas.tomarTurno(em);
        GastoFijo g = visible(id);
        return vista(g, generar(g));
    }

    @Transactional
    public List<ObligacionVista> obligacionesDe(UUID gastoId) {
        SoporteFinanzas.tomarTurno(em);
        GastoFijo g = visible(gastoId);
        return generar(g).stream().map(o -> vista(o, g)).toList();
    }

    /** Vencimientos de las sedes que el usuario consulta (y los de toda la empresa). */
    @Transactional
    public List<Vencimiento> vencimientos(Integer dias, UUID sedeId) {
        SoporteFinanzas.tomarTurno(em);
        java.util.function.Predicate<UUID> enSedes = enSedes(sedeId);
        return vencimientos(dias).stream().filter(v -> enSedes.test(v.sedeId())).toList();
    }

    /** Con {@code sedeId}, esa sede; sin él, las sedes del usuario. Lo de toda la empresa (sin sede) siempre entra. */
    private java.util.function.Predicate<UUID> enSedes(UUID sedeId) {
        java.util.Optional<java.util.Set<UUID>> visibles = sedes.paraConsulta(sedeId);
        return id -> id == null || visibles.map(v -> v.contains(id)).orElse(true);
    }

    /** Vencimientos de todas las sedes, para los avisos. */
    @Transactional
    public List<Vencimiento> vencimientos(Integer dias) {
        SoporteFinanzas.tomarTurno(em);
        int n = dias == null ? 7 : dias;
        if (n < 0 || n > 366) {
            throw ErrorNegocio.validacion("dias", "Indique de 0 a 366 días");
        }
        LocalDate hoy = Fechas.hoy();
        Map<UUID, GastoFijo> todos = generarTodos();
        List<Vencimiento> r = new ArrayList<>();
        for (GastoObligacion o : obligaciones.noOmitidasHasta(hoy.plusDays(n))) {
            GastoFijo g = todos.get(o.getGastoId());
            boolean espera = esperaRecibo(g, o);
            BigDecimal pendiente = o.getMonto().subtract(o.getPagado());
            if (!espera && pendiente.signum() <= 0) {
                continue;
            }
            r.add(new Vencimiento(o.getId(), g.getId(), g.getNombre(), g.getSedeId(), o.getPeriodoInicio(),
                    o.getPeriodoFin(), o.getVencimiento(), o.getMonto(), pendiente, espera,
                    o.getVencimiento().isBefore(hoy)));
        }
        r.sort(Comparator.comparing(Vencimiento::vencimiento).thenComparing(Vencimiento::gasto));
        return r;
    }

    @Transactional
    public Resumen resumen(YearMonth desde, YearMonth hasta, UUID sedeId) {
        SoporteFinanzas.tomarTurno(em);
        if (desde == null || hasta == null || hasta.isBefore(desde)) {
            throw ErrorNegocio.validacion("hasta", "Indique un rango de meses válido (desde y hasta)");
        }
        java.util.function.Predicate<UUID> enSedes = enSedes(sedeId);
        Map<UUID, GastoFijo> todos = generarTodos();
        List<GastoObligacion> lista = obligaciones.venceEntre(desde.atDay(1), hasta.atEndOfMonth()).stream()
                .filter(o -> enSedes.test(todos.get(o.getGastoId()).getSedeId())).toList();
        // categoría → gasto → acumulado [estimado, real, pagado, pendiente, diferencia, omitidas]
        Map<String, Map<UUID, BigDecimal[]>> porCategoria = new LinkedHashMap<>();
        for (GastoObligacion o : lista) {
            GastoFijo g = todos.get(o.getGastoId());
            BigDecimal[] a = porCategoria.computeIfAbsent(o.getCategoria(), k -> new LinkedHashMap<>())
                    .computeIfAbsent(g.getId(), k -> nuevos());
            if (o.isOmitida()) {
                a[5] = a[5].add(BigDecimal.ONE);
                continue;
            }
            BigDecimal estimado = SoporteFinanzas.cero(o.getEstimado());
            a[0] = a[0].add(estimado);
            a[2] = a[2].add(o.getPagado());
            a[3] = a[3].add(o.getMonto().subtract(o.getPagado()).max(BigDecimal.ZERO));
            if (RepartoServicios.tieneMontoReal(g, o)) {
                a[1] = a[1].add(o.getMonto());
                a[4] = a[4].add(o.getMonto().subtract(estimado));
            }
        }
        List<ResumenCategoria> categorias = new ArrayList<>();
        BigDecimal[] total = nuevos();
        for (var c : porCategoria.entrySet()) {
            BigDecimal[] sc = nuevos();
            List<ResumenGasto> detalle = new ArrayList<>();
            for (var x : c.getValue().entrySet()) {
                BigDecimal[] a = x.getValue();
                detalle.add(new ResumenGasto(x.getKey(), todos.get(x.getKey()).getNombre(), a[0], a[1], a[2], a[3], a[4],
                        a[5].intValue()));
                sumar(sc, a);
            }
            sumar(total, sc);
            String nombre = listas.item(ListasValores.CATEGORIA_EGRESO_CAJA, c.getKey()).map(ListasValores.Item::nombre)
                    .orElse(c.getKey());
            categorias.add(new ResumenCategoria(c.getKey(), nombre, sc[0], sc[1], sc[2], sc[3], sc[4],
                    sc[5].intValue(), detalle));
        }
        return new Resumen(desde, hasta, total[0], total[1], total[2], total[3], total[4], total[5].intValue(),
                categorias);
    }

    private static BigDecimal[] nuevos() {
        BigDecimal[] a = new BigDecimal[6];
        java.util.Arrays.fill(a, BigDecimal.ZERO);
        return a;
    }

    private static void sumar(BigDecimal[] a, BigDecimal[] b) {
        for (int i = 0; i < a.length; i++) a[i] = a[i].add(b[i]);
    }

    // =====================================================================
    // Vistas
    // =====================================================================

    private static boolean esperaRecibo(GastoFijo g, GastoObligacion o) {
        return g.porRecibo() && !o.isRecibo() && !o.isOmitida();
    }

    static String estado(GastoFijo g, GastoObligacion o, LocalDate hoy) {
        if (o.isOmitida()) return OMITIDA;
        boolean saldada = !esperaRecibo(g, o) && o.getPagado().compareTo(o.getMonto()) >= 0;
        if (saldada) return CuotasAlquiler.PAGADA;
        if (o.getVencimiento().isBefore(hoy)) return CuotasAlquiler.VENCIDA;
        return o.getPagado().signum() > 0 ? CuotasAlquiler.PARCIAL : CuotasAlquiler.PENDIENTE;
    }

    private GastoVista vista(GastoFijo g, List<GastoObligacion> lista) {
        LocalDate hoy = Fechas.hoy();
        BigDecimal pendiente = BigDecimal.ZERO;
        LocalDate proximo = null;
        for (GastoObligacion o : lista) {
            String e = estado(g, o, hoy);
            if (OMITIDA.equals(e) || CuotasAlquiler.PAGADA.equals(e)) continue;
            pendiente = pendiente.add(o.getMonto().subtract(o.getPagado()));
            if (proximo == null || o.getVencimiento().isBefore(proximo)) proximo = o.getVencimiento();
        }
        String categoriaNombre = listas.item(ListasValores.CATEGORIA_EGRESO_CAJA, g.getCategoria())
                .map(ListasValores.Item::nombre).orElse(g.getCategoria());
        return new GastoVista(g.getId(), g.getNombre(), g.getCategoria(), categoriaNombre, g.getFrecuencia(), g.getDia(),
                YearMonth.from(g.getMesInicio()), g.getMesFin() == null ? null : YearMonth.from(g.getMesFin()),
                g.getSedeId(), g.getProveedorId(), g.getProveedor(), g.getSuministro(), g.getForma(), g.getMonto(),
                g.getEstimado(), g.isActivo(), g.getNota(), pendiente, proximo);
    }

    private ObligacionVista vista(GastoObligacion o, GastoFijo g) {
        List<PagoVista> lista = pagos.findByObligacionIdOrderByFechaAscCreadoEnAsc(o.getId()).stream()
                .map(GastosFijosServicio::vista).toList();
        BigDecimal pendiente = o.isOmitida() ? BigDecimal.ZERO : o.getMonto().subtract(o.getPagado());
        return new ObligacionVista(o.getId(), g.getId(), g.getNombre(), o.getCategoria(), o.getPeriodoInicio(),
                o.getPeriodoFin(), o.getVencimiento(), o.getEstimado(), o.getMonto(), o.getPagado(), pendiente,
                estado(g, o, Fechas.hoy()), esperaRecibo(g, o), o.isRecibo(), o.getReciboNumero(), o.getReciboEmision(),
                o.getMotivoOmision(), lista);
    }

    private static PagoVista vista(GastoPago p) {
        return new PagoVista(p.getId(), p.getObligacionId(), p.getFecha(), p.getMonto(), p.getOrigen(), p.getSedeId(),
                p.getCajaId(), p.getApartadoId(), p.getCuentaId(), p.getMedio(), p.getReferencia(), p.getMovimientoId(),
                p.getEstado(), p.getMotivoAnulacion());
    }
}
