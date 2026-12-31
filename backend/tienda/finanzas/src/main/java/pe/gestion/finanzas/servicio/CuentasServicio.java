package pe.gestion.finanzas.servicio;

import static pe.gestion.finanzas.servicio.SoporteFinanzas.cero;
import static pe.gestion.finanzas.servicio.SoporteFinanzas.dinero;
import static pe.gestion.finanzas.servicio.SoporteFinanzas.largo;
import static pe.gestion.finanzas.servicio.SoporteFinanzas.obligatorio;
import static pe.gestion.finanzas.servicio.SoporteFinanzas.positivo;
import static pe.gestion.finanzas.servicio.SoporteFinanzas.texto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.OperacionesDineroCaja;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.finanzas.datos.CuentaDinero;
import pe.gestion.finanzas.datos.CuentaMovimiento;
import pe.gestion.finanzas.datos.LiquidacionTarjeta;
import pe.gestion.finanzas.datos.MedioCuenta;
import pe.gestion.finanzas.datos.RepositoriosFinanzas.CuentaRepositorio;
import pe.gestion.finanzas.datos.RepositoriosFinanzas.LiquidacionRepositorio;
import pe.gestion.finanzas.datos.RepositoriosFinanzas.MedioCuentaRepositorio;
import pe.gestion.finanzas.datos.RepositoriosFinanzas.MovimientoRepositorio;

/**
 * Cuentas de dinero: registro, medios de pago asociados, movimientos manuales, traslados, retiros a la caja,
 * ajustes al extracto, liquidaciones de tarjeta, consulta de movimientos y posición de dinero.
 */
@Service
public class CuentasServicio {

    public record CuentaDatos(String nombre, String tipo, String entidad, String numero, UUID sedeId,
                              BigDecimal saldoInicial, LocalDate fechaSaldo, BigDecimal comision, Integer diasAbono,
                              UUID cuentaAbonoId) {}

    public record CuentaVista(UUID id, String nombre, String tipo, String entidad, String entidadNombre,
                              String numero, UUID sedeId, BigDecimal saldo, BigDecimal porLiquidar,
                              BigDecimal comision, Integer diasAbono, UUID cuentaAbonoId, boolean activo) {}

    public record MedioDatos(String medioPago, UUID sedeId, UUID cuentaId) {}

    public record MedioVista(UUID id, String medioPago, String medioNombre, UUID sedeId, UUID cuentaId,
                             String cuenta) {}

    public record MedioSinCuenta(String medioPago, String medioNombre, UUID sedeId) {}

    public record MovimientoDatos(String tipo, String categoria, BigDecimal monto, LocalDate fecha, String motivo,
                                  String referencia) {}

    public record MovimientoVista(UUID id, UUID cuentaId, String cuenta, LocalDate fecha, String tipo,
                                  BigDecimal monto, BigDecimal neto, String naturaleza, String categoria,
                                  String origen, UUID referenciaId, String referencia, String medioPago,
                                  UUID proveedorId, String proveedor, UUID liquidacionId, UUID revierteId,
                                  boolean revertido, String motivo, UUID usuarioId, OffsetDateTime registradoEn,
                                  BigDecimal saldo) {}

    public record ConsultaMovimientos(UUID cuentaId, String cuenta, LocalDate desde, LocalDate hasta,
                                      BigDecimal saldoInicial, BigDecimal ingresos, BigDecimal egresos,
                                      BigDecimal saldoFinal, Map<String, BigDecimal> ingresosPorNaturaleza,
                                      Map<String, BigDecimal> egresosPorNaturaleza,
                                      List<MovimientoVista> movimientos) {}

    public record Anulacion(String motivo) {}

    public record TrasladoDatos(UUID desdeId, UUID haciaId, BigDecimal monto, LocalDate fecha, String motivo) {}

    public record TrasladoVista(UUID trasladoId, MovimientoVista salida, MovimientoVista entrada) {}

    public record RetiroDatos(UUID cuentaId, BigDecimal monto, UUID sedeId, UUID cajaId, String motivo) {}

    public record RetiroVista(MovimientoVista movimiento, UUID sesionId, UUID movimientoCajaId) {}

    public record AjusteDatos(BigDecimal saldo, LocalDate fecha, String nota) {}

    public record AjusteVista(BigDecimal saldoCalculado, BigDecimal saldoExtracto, BigDecimal diferencia,
                              MovimientoVista movimiento) {}

    public record LiquidacionVista(UUID id, UUID cuentaId, String cuenta, LocalDate fechaVenta, BigDecimal bruto,
                                   BigDecimal comisionPorcentaje, BigDecimal netoPropuesto, LocalDate fechaEsperada,
                                   String estado, boolean vencida, BigDecimal montoRecibido, BigDecimal comision,
                                   LocalDate fechaAbono) {}

    public record ConfirmacionDatos(BigDecimal montoRecibido, LocalDate fecha) {}

    public record PosicionCuenta(UUID id, String nombre, String tipo, BigDecimal saldo, BigDecimal porLiquidar) {}

    public record Posicion(UUID sedeId, boolean conCaja, BigDecimal efectivoCaja, BigDecimal fondoGeneral,
                           BigDecimal fondoApartados, BigDecimal fondoTotal, List<PosicionCuenta> cuentas,
                           BigDecimal totalCuentas, BigDecimal porLiquidar, BigDecimal total) {}

    static final String ORIGEN_MANUAL = "MANUAL";
    static final String ORIGEN_ANULACION = "ANULACION_MANUAL";
    static final String ORIGEN_TRASLADO = "TRASLADO";
    static final String ORIGEN_RETIRO = "RETIRO_CUENTA";
    static final String ORIGEN_AJUSTE = "AJUSTE";
    static final String ORIGEN_SALDO_INICIAL = "SALDO_INICIAL";
    private static final Set<String> NO_ANULABLES = Set.of(ORIGEN_SALDO_INICIAL);

    private final CuentaRepositorio cuentas;
    private final MovimientoRepositorio movimientos;
    private final MedioCuentaRepositorio medios;
    private final LiquidacionRepositorio liquidaciones;
    private final LibroCuentas libro;
    private final CuentasAutomaticasServicio automaticas;
    private final ListasValores listas;
    private final SedeConsulta sedes;
    private final ObjectProvider<OperacionesDineroCaja> caja;

    @PersistenceContext
    private EntityManager em;

    CuentasServicio(CuentaRepositorio cuentas, MovimientoRepositorio movimientos, MedioCuentaRepositorio medios,
                    LiquidacionRepositorio liquidaciones, LibroCuentas libro, CuentasAutomaticasServicio automaticas,
                    ListasValores listas, SedeConsulta sedes, ObjectProvider<OperacionesDineroCaja> caja) {
        this.cuentas = cuentas;
        this.movimientos = movimientos;
        this.medios = medios;
        this.liquidaciones = liquidaciones;
        this.libro = libro;
        this.automaticas = automaticas;
        this.listas = listas;
        this.sedes = sedes;
        this.caja = caja;
    }

    // ---------- Sede ----------

    /** Cuenta que el usuario puede ver; una de otra sede responde como inexistente. */
    private CuentaDinero visible(UUID id) {
        return cuentas.findById(id).filter(c -> sedes.visible(c.getSedeId()))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Cuenta no encontrada"));
    }

    /** Cuenta bloqueada de una sede del usuario o de toda la empresa, antes de mirar su estado. */
    private CuentaDinero propia(UUID id, String campo) {
        CuentaDinero c = libro.bloquear(id, campo);
        SoporteFinanzas.exigirSede(sedes, c.getSedeId());
        return c;
    }

    /** Cuenta propia, activa y que acepta movimientos directos. */
    private CuentaDinero operable(UUID id, String campo) {
        propia(id, campo);
        return libro.operable(id, campo);
    }

    // ---------- Cuentas ----------

    @Transactional
    public CuentaVista registrar(CuentaDatos d) {
        SoporteFinanzas.exigirSedeOTodas(sedes, d.sedeId());
        String tipo = obligatorio(d.tipo(), "tipo", "Indique el tipo de cuenta");
        if (!CuentaDinero.TIPOS.contains(tipo)) {
            throw ErrorNegocio.validacion("tipo", "Tipo de cuenta no válido: " + tipo);
        }
        CuentaDinero c = new CuentaDinero(tipo);
        aplicar(c, d);
        BigDecimal inicial = SoporteFinanzas.noNegativo(d.saldoInicial(), "saldoInicial");
        if (c.esTarjeta() && inicial.signum() > 0) {
            throw ErrorNegocio.validacion("saldoInicial", "Una cuenta de tarjeta no tiene saldo inicial");
        }
        try {
            cuentas.saveAndFlush(c);
        } catch (DataIntegrityViolationException e) {
            throw ErrorNegocio.conflicto("Ya existe una cuenta activa con el nombre " + c.getNombre());
        }
        if (inicial.signum() > 0) {
            CuentaDinero bloqueada = libro.bloquear(c.getId(), "id");
            libro.mover(bloqueada, true, SoporteFinanzas.fecha(d.fechaSaldo(), "fechaSaldo"), inicial,
                    LibroCuentas.SALDO_INICIAL, null, ORIGEN_SALDO_INICIAL, c.getId(), "Saldo inicial", false);
        }
        return vista(c);
    }

    @Transactional
    public CuentaVista editar(UUID id, CuentaDatos d) {
        CuentaDinero c = libro.bloquear(id, "id");
        SoporteFinanzas.exigirSedeOTodas(sedes, c.getSedeId());
        SoporteFinanzas.exigirSedeOTodas(sedes, d.sedeId());
        if (d.tipo() != null && !d.tipo().equals(c.getTipo())) {
            throw ErrorNegocio.validacion("tipo", "El tipo de la cuenta no se puede cambiar");
        }
        aplicar(c, d);
        try {
            cuentas.saveAndFlush(c);
        } catch (DataIntegrityViolationException e) {
            throw ErrorNegocio.conflicto("Ya existe una cuenta activa con el nombre " + c.getNombre());
        }
        return vista(c);
    }

    private void aplicar(CuentaDinero c, CuentaDatos d) {
        String nombre = largo(obligatorio(d.nombre(), "nombre", "El nombre es obligatorio"), 120, "nombre");
        if (cuentas.nombreEnUso(nombre, c.getId() == null ? new UUID(0, 0) : c.getId())) {
            throw ErrorNegocio.conflicto("Ya existe una cuenta activa con el nombre " + nombre);
        }
        String entidad = obligatorio(d.entidad(), "entidad", "Indique la entidad financiera");
        listas.activoRequerido(ListasValores.ENTIDAD_FINANCIERA, entidad, "entidad");
        c.setNombre(nombre);
        c.setEntidad(entidad);
        c.setNumero(largo(texto(d.numero()), 40, "numero"));
        c.setSedeId(d.sedeId() == null ? null : sedes.resolverParaEscribir(d.sedeId()));
        if (c.esTarjeta()) {
            if (d.comision() == null || d.comision().signum() < 0 || d.comision().compareTo(BigDecimal.valueOf(100)) >= 0) {
                throw ErrorNegocio.validacion("comision", "Indique el porcentaje de comisión de la tarjeta");
            }
            if (d.diasAbono() == null || d.diasAbono() < 0) {
                throw ErrorNegocio.validacion("diasAbono", "Indique en cuántos días abona el POS");
            }
            if (d.cuentaAbonoId() == null) {
                throw ErrorNegocio.validacion("cuentaAbonoId", "Indique la cuenta de banco donde abona el POS");
            }
            if (!d.cuentaAbonoId().equals(c.getCuentaAbonoId())) {
                cuentas.findById(d.cuentaAbonoId())
                        .ifPresent(a -> SoporteFinanzas.exigirSede(sedes, a.getSedeId()));
            }
            CuentaDinero abono = cuentas.findById(d.cuentaAbonoId())
                    .filter(a -> a.isActivo() && CuentaDinero.BANCO.equals(a.getTipo()))
                    .orElseThrow(() -> ErrorNegocio.validacion("cuentaAbonoId",
                            "La cuenta de abono debe ser una cuenta BANCO activa"));
            c.setComision(d.comision());
            c.setDiasAbono(d.diasAbono());
            c.setCuentaAbonoId(abono.getId());
        }
    }

    @Transactional
    public CuentaVista activar(UUID id, boolean activo) {
        CuentaDinero c = libro.bloquear(id, "id");
        SoporteFinanzas.exigirSedeOTodas(sedes, c.getSedeId());
        if (!activo && c.isActivo()) {
            // Desactivarla quita sus medios de pago: los de otra sede o de toda la empresa piden acceso a ellos
            List<MedioCuenta> asociados = medios.findByCuentaId(c.getId());
            asociados.forEach(m -> SoporteFinanzas.exigirSedeOTodas(sedes, m.getSedeId()));
            if (c.getSaldo().signum() != 0 || c.getPorLiquidar().signum() != 0) {
                throw ErrorNegocio.regla("CUENTA_CON_SALDO", "La cuenta " + c.getNombre() + " tiene saldo "
                        + c.getSaldo() + " y " + c.getPorLiquidar() + " por liquidar")
                        .con("saldo", c.getSaldo()).con("porLiquidar", c.getPorLiquidar());
            }
            medios.deleteAll(asociados);
        }
        if (activo && !c.isActivo() && cuentas.nombreEnUso(c.getNombre(), c.getId())) {
            throw ErrorNegocio.conflicto("Ya existe una cuenta activa con el nombre " + c.getNombre());
        }
        c.setActivo(activo);
        return vista(cuentas.saveAndFlush(c));
    }

    @Transactional(readOnly = true)
    public List<CuentaVista> listar(UUID sedeId) {
        java.util.function.Predicate<UUID> enSedes = enSedes(sedeId);
        return cuentas.findAllByOrderByNombreAsc().stream().filter(c -> enSedes.test(c.getSedeId()))
                .map(this::vista).toList();
    }

    /** Con {@code sedeId}, esa sede; sin él, las sedes del usuario. Lo de toda la empresa (sin sede) siempre entra. */
    private java.util.function.Predicate<UUID> enSedes(UUID sedeId) {
        java.util.Optional<java.util.Set<UUID>> visibles = sedes.paraConsulta(sedeId);
        return id -> id == null || visibles.map(v -> v.contains(id)).orElse(true);
    }


    @Transactional(readOnly = true)
    public CuentaVista consultar(UUID id) {
        return vista(visible(id));
    }

    private CuentaVista vista(CuentaDinero c) {
        String entidad = listas.item(ListasValores.ENTIDAD_FINANCIERA, c.getEntidad())
                .map(ListasValores.Item::nombre).orElse(c.getEntidad());
        return new CuentaVista(c.getId(), c.getNombre(), c.getTipo(), c.getEntidad(), entidad, c.getNumero(),
                c.getSedeId(), c.getSaldo(), c.getPorLiquidar(), c.getComision(), c.getDiasAbono(),
                c.getCuentaAbonoId(), c.isActivo());
    }

    // ---------- Medios de pago ----------

    @Transactional
    public List<MedioVista> asociar(MedioDatos d) {
        SoporteFinanzas.exigirSedeOTodas(sedes, d.sedeId());
        String medio = obligatorio(d.medioPago(), "medioPago", "Indique el medio de pago");
        listas.activoRequerido(ListasValores.MEDIO_PAGO, medio, "medioPago");
        if (!automaticas.asociable(medio)) {
            throw ErrorNegocio.validacion("medioPago",
                    "El efectivo, las ventas a cuenta y el descuento por planilla no se asocian a cuentas");
        }
        UUID sede = d.sedeId() == null ? null : sedes.resolverParaEscribir(d.sedeId());
        MedioCuenta actual = medios.findByMedioPago(medio).stream()
                .filter(m -> sede == null ? m.getSedeId() == null : sede.equals(m.getSedeId())).findFirst()
                .orElse(null);
        if (d.cuentaId() == null) {
            if (actual != null) {
                medios.delete(actual);
            }
            return medios();
        }
        cuentas.findById(d.cuentaId()).ifPresent(x -> SoporteFinanzas.exigirSede(sedes, x.getSedeId()));
        CuentaDinero c = cuentas.findById(d.cuentaId()).filter(CuentaDinero::isActivo)
                .orElseThrow(() -> ErrorNegocio.validacion("cuentaId", "La cuenta no existe o está inactiva"));
        if (actual == null) {
            medios.save(new MedioCuenta(medio, sede, c.getId()));
        } else {
            actual.setCuentaId(c.getId());
        }
        medios.flush();
        return medios();
    }

    @Transactional(readOnly = true)
    public List<MedioVista> medios() {
        // El nombre de una cuenta de otra sede no se muestra, aunque reciba un medio de la empresa
        Map<UUID, String> nombres = cuentas.findAll().stream().filter(c -> sedes.visible(c.getSedeId()))
                .collect(Collectors.toMap(CuentaDinero::getId, CuentaDinero::getNombre));
        return medios.findAll().stream().filter(m -> sedes.visible(m.getSedeId()))
                .sorted(Comparator.comparing(MedioCuenta::getMedioPago)
                        .thenComparing(m -> m.getSedeId() == null ? "" : m.getSedeId().toString()))
                .map(m -> new MedioVista(m.getId(), m.getMedioPago(), nombreMedio(m.getMedioPago()), m.getSedeId(),
                        m.getCuentaId(), nombres.get(m.getCuentaId())))
                .toList();
    }

    /** Medios activos que no son efectivo, a cuenta ni planilla y no tienen cuenta en la sede (o en la empresa). */
    @Transactional(readOnly = true)
    public List<MedioSinCuenta> sinCuenta(UUID sedeId) {
        UUID sede = sedes.resolver(sedeId);
        return listas.items(ListasValores.MEDIO_PAGO).stream()
                .filter(i -> i.activo() && automaticas.asociable(i.codigo()))
                .filter(i -> automaticas.cuentaDe(i.codigo(), sede).isEmpty())
                .map(i -> new MedioSinCuenta(i.codigo(), i.nombre(), sede)).toList();
    }

    private String nombreMedio(String medio) {
        return listas.item(ListasValores.MEDIO_PAGO, medio).map(ListasValores.Item::nombre).orElse(medio);
    }

    // ---------- Movimientos manuales ----------

    /** Categoría de las listas de caja con su naturaleza; las de sistema no se usan a mano. */
    private String[] categoria(boolean ingreso, String codigo) {
        String lista = ingreso ? ListasValores.CATEGORIA_INGRESO_CAJA : ListasValores.CATEGORIA_EGRESO_CAJA;
        String c = obligatorio(codigo, "categoria", "La categoría es obligatoria");
        ListasValores.Item i = listas.activoRequerido(lista, c, "categoria");
        if (i.atributoVerdadero("sistema")) {
            throw ErrorNegocio.validacion("categoria", "La categoría " + i.nombre() + " la registra el sistema");
        }
        String naturaleza = i.atributoTexto("naturaleza");
        if (naturaleza == null) {
            throw ErrorNegocio.validacion("categoria", "La categoría " + c + " no tiene naturaleza");
        }
        return new String[] {i.codigo(), naturaleza};
    }

    @Transactional
    public MovimientoVista registrarMovimiento(UUID cuentaId, MovimientoDatos d) {
        CuentaDinero c = propia(cuentaId, "cuentaId");
        String tipo = obligatorio(d.tipo(), "tipo", "Indique si es ingreso o egreso");
        if (!CuentaMovimiento.INGRESO.equals(tipo) && !CuentaMovimiento.EGRESO.equals(tipo)) {
            throw ErrorNegocio.validacion("tipo", "El tipo debe ser INGRESO o EGRESO");
        }
        boolean ingreso = CuentaMovimiento.INGRESO.equals(tipo);
        BigDecimal monto = positivo(d.monto(), "monto");
        String motivo = largo(obligatorio(d.motivo(), "motivo", "El motivo es obligatorio"), 300, "motivo");
        String[] cat = categoria(ingreso, d.categoria());
        if (c.esTarjeta()) {
            throw ErrorNegocio.regla("MOVIMIENTO_NO_PERMITIDO", "La cuenta de tarjeta " + c.getNombre()
                    + " no recibe movimientos manuales: se mueve con sus cobros y liquidaciones");
        }
        if (!c.isActivo()) {
            throw ErrorNegocio.validacion("cuentaId", "La cuenta " + c.getNombre() + " está inactiva");
        }
        CuentaMovimiento m = libro.mover(c, ingreso, SoporteFinanzas.fecha(d.fecha(), "fecha"), monto, cat[1], cat[0],
                ORIGEN_MANUAL, null, motivo, true);
        m.setReferencia(largo(texto(d.referencia()), 100, "referencia"));
        return vista(m, c.getNombre(), null);
    }

    @Transactional
    public MovimientoVista anularMovimiento(UUID movimientoId, String motivo) {
        CuentaMovimiento m = movimientos.findById(movimientoId)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Movimiento no encontrado"));
        propia(m.getCuentaId(), "cuentaId");
        // Se leyó antes de bloquear la cuenta: otra persona pudo anularlo mientras tanto.
        em.refresh(m);
        String razon = largo(obligatorio(motivo, "motivo", "El motivo de anulación es obligatorio"), 300, "motivo");
        if (!ORIGEN_MANUAL.equals(m.getOrigen()) && !ORIGEN_AJUSTE.equals(m.getOrigen())) {
            throw ErrorNegocio.regla("MOVIMIENTO_NO_ANULABLE",
                    "Solo se anulan movimientos manuales y ajustes; los demás se anulan desde su operación");
        }
        if (m.esReversion() || m.isRevertido() || NO_ANULABLES.contains(m.getOrigen())) {
            throw ErrorNegocio.conflicto("El movimiento ya está anulado");
        }
        CuentaMovimiento r = libro.revertir(m, ORIGEN_ANULACION, razon);
        return vista(r, cuentas.findById(r.getCuentaId()).map(CuentaDinero::getNombre).orElse(null), null);
    }

    // ---------- Traslados, retiros y ajustes ----------

    @Transactional
    public TrasladoVista trasladar(TrasladoDatos d) {
        if (d.desdeId() != null && d.desdeId().equals(d.haciaId())) {
            throw ErrorNegocio.validacion("haciaId", "Las cuentas de origen y destino deben ser distintas");
        }
        BigDecimal monto = positivo(d.monto(), "monto");
        LocalDate fecha = SoporteFinanzas.fecha(d.fecha(), "fecha");
        String motivo = largo(texto(d.motivo()), 300, "motivo");
        // Se bloquean en orden de id para evitar bloqueos cruzados
        boolean primero = d.desdeId() != null && d.haciaId() != null && d.desdeId().compareTo(d.haciaId()) < 0;
        CuentaDinero desde;
        CuentaDinero hacia;
        if (primero) {
            desde = operable(d.desdeId(), "desdeId");
            hacia = operable(d.haciaId(), "haciaId");
        } else {
            hacia = operable(d.haciaId(), "haciaId");
            desde = operable(d.desdeId(), "desdeId");
        }
        UUID traslado = UUID.randomUUID();
        String texto = motivo == null ? "Traslado de " + desde.getNombre() + " a " + hacia.getNombre() : motivo;
        CuentaMovimiento salida = libro.mover(desde, false, fecha, monto, LibroCuentas.TRASLADO, null,
                ORIGEN_TRASLADO, traslado, texto, true);
        CuentaMovimiento entrada = libro.mover(hacia, true, fecha, monto, LibroCuentas.TRASLADO, null,
                ORIGEN_TRASLADO, traslado, texto, false);
        return new TrasladoVista(traslado, vista(salida, desde.getNombre(), null), vista(entrada, hacia.getNombre(), null));
    }

    @Transactional
    public RetiroVista retirar(RetiroDatos d) {
        OperacionesDineroCaja c = caja.getIfAvailable();
        if (c == null || !c.disponible()) {
            throw ErrorNegocio.regla("CAJA_NO_DISPONIBLE", "Retirar a la caja requiere el módulo de caja");
        }
        BigDecimal monto = positivo(d.monto(), "monto");
        CuentaDinero cuenta = operable(d.cuentaId(), "cuentaId");
        UUID sede = sedes.resolverParaEscribir(d.sedeId() != null ? d.sedeId() : cuenta.getSedeId());
        String motivo = texto(d.motivo()) == null ? "Retiro de " + cuenta.getNombre() : texto(d.motivo());
        CuentaMovimiento m = libro.mover(cuenta, false, Fechas.hoy(), monto, LibroCuentas.TRASLADO, "RETIRO_BANCO",
                ORIGEN_RETIRO, null, largo(motivo, 300, "motivo"), true);
        OperacionesDineroCaja.Movimiento mc = c.ingresoCaja(sede, d.cajaId(), "RETIRO_BANCO", monto, ORIGEN_RETIRO,
                m.getId(), motivo);
        return new RetiroVista(vista(m, cuenta.getNombre(), null), mc.sesionId(), mc.movimientoId());
    }

    @Transactional
    public AjusteVista ajustar(UUID cuentaId, AjusteDatos d) {
        propia(cuentaId, "cuentaId");
        String nota = largo(obligatorio(d.nota(), "nota", "La nota del ajuste es obligatoria"), 300, "nota");
        if (d.saldo() == null) {
            throw ErrorNegocio.validacion("saldo", "Indique el saldo del extracto");
        }
        BigDecimal extracto = dinero(d.saldo());
        LocalDate fecha = SoporteFinanzas.fecha(d.fecha(), "fecha");
        CuentaDinero c = libro.operable(cuentaId, "cuentaId");
        BigDecimal calculado = movimientos.deCuenta(c.getId(), null, fecha).stream().map(CuentaMovimiento::neto)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal diferencia = extracto.subtract(calculado);
        if (diferencia.signum() == 0) {
            return new AjusteVista(calculado, extracto, diferencia, null);
        }
        CuentaMovimiento m = libro.mover(c, diferencia.signum() > 0, fecha, diferencia.abs(), LibroCuentas.AJUSTE,
                null, ORIGEN_AJUSTE, null, nota, false);
        return new AjusteVista(calculado, extracto, diferencia, vista(m, c.getNombre(), null));
    }

    // ---------- Consulta de movimientos ----------

    @Transactional(readOnly = true)
    public ConsultaMovimientos movimientos(UUID cuentaId, LocalDate desde, LocalDate hasta) {
        CuentaDinero c = visible(cuentaId);
        LocalDate d = desde == null ? Fechas.hoy().withDayOfMonth(1) : desde;
        LocalDate h = hasta == null ? Fechas.hoy() : hasta;
        if (h.isBefore(d)) {
            throw ErrorNegocio.validacion("hasta", "El rango de fechas no es válido");
        }
        List<CuentaMovimiento> todos = movimientos.deCuenta(c.getId(), null, h);
        BigDecimal inicial = BigDecimal.ZERO;
        List<CuentaMovimiento> rango = new ArrayList<>();
        for (CuentaMovimiento m : todos) {
            // El saldo inicial de la cuenta forma parte del saldo de apertura de la consulta
            if (m.getFecha().isBefore(d) || LibroCuentas.SALDO_INICIAL.equals(m.getNaturaleza())) {
                inicial = inicial.add(m.neto());
            } else {
                rango.add(m);
            }
        }
        // Las reversiones se muestran junto al movimiento que revierten
        Map<UUID, List<CuentaMovimiento>> reversiones = rango.stream().filter(CuentaMovimiento::esReversion)
                .collect(Collectors.groupingBy(CuentaMovimiento::getRevierteId));
        List<CuentaMovimiento> ordenados = new ArrayList<>();
        for (CuentaMovimiento m : rango) {
            if (m.esReversion() && rango.stream().anyMatch(o -> o.getId().equals(m.getRevierteId()))) {
                continue;
            }
            ordenados.add(m);
            ordenados.addAll(reversiones.getOrDefault(m.getId(), List.of()));
        }
        BigDecimal saldo = inicial;
        List<MovimientoVista> vistas = new ArrayList<>();
        Map<String, BigDecimal> ingresos = new TreeMap<>();
        Map<String, BigDecimal> egresos = new TreeMap<>();
        BigDecimal totalIngresos = BigDecimal.ZERO;
        BigDecimal totalEgresos = BigDecimal.ZERO;
        for (CuentaMovimiento m : ordenados) {
            saldo = saldo.add(m.neto());
            vistas.add(vista(m, c.getNombre(), saldo));
            if (ladoIngreso(m)) {
                BigDecimal v = m.ingreso() ? m.getMonto() : m.getMonto().negate();
                ingresos.merge(m.getNaturaleza(), v, BigDecimal::add);
                totalIngresos = totalIngresos.add(v);
            } else {
                BigDecimal v = m.ingreso() ? m.getMonto().negate() : m.getMonto();
                egresos.merge(m.getNaturaleza(), v, BigDecimal::add);
                totalEgresos = totalEgresos.add(v);
            }
        }
        return new ConsultaMovimientos(c.getId(), c.getNombre(), d, h, inicial, totalIngresos, totalEgresos, saldo,
                ingresos, egresos, vistas);
    }

    /**
     * Lado del resumen: un ingreso suma a los ingresos y su reversión los resta; un egreso suma a los egresos y su
     * reversión los resta. Las correcciones a menos de ventas y cobros (reporte diario) restan de los ingresos.
     */
    private static boolean ladoIngreso(CuentaMovimiento m) {
        boolean deVenta = LibroCuentas.VENTA.equals(m.getNaturaleza()) || LibroCuentas.COBRO.equals(m.getNaturaleza());
        if (deVenta) {
            return true;
        }
        return m.ingreso() != m.esReversion();
    }

    private MovimientoVista vista(CuentaMovimiento m, String cuenta, BigDecimal saldo) {
        return new MovimientoVista(m.getId(), m.getCuentaId(), cuenta, m.getFecha(), m.getTipo(), m.getMonto(),
                m.neto(), m.getNaturaleza(), m.getCategoria(), m.getOrigen(), m.getReferenciaId(), m.getReferencia(),
                m.getMedioPago(), m.getProveedorId(), m.getProveedor(), m.getLiquidacionId(), m.getRevierteId(),
                m.isRevertido(), m.getMotivo(), m.getUsuarioId(), m.getRegistradoEn(), saldo);
    }

    // ---------- Liquidaciones de tarjeta ----------

    @Transactional(readOnly = true)
    public List<LiquidacionVista> liquidaciones(String estado, UUID cuentaId) {
        Map<UUID, CuentaDinero> porId = cuentas.findAll().stream()
                .collect(Collectors.toMap(CuentaDinero::getId, c -> c));
        return liquidaciones.buscar(texto(estado), cuentaId).stream()
                .filter(l -> sedes.visible(porId.get(l.getCuentaId()).getSedeId()))
                .filter(l -> !l.pendiente() || l.getBruto().signum() != 0)
                .map(l -> vista(l, porId.get(l.getCuentaId()))).toList();
    }

    private LiquidacionVista vista(LiquidacionTarjeta l, CuentaDinero c) {
        BigDecimal pct = c.getComision() == null ? BigDecimal.ZERO : c.getComision();
        BigDecimal neto = l.getBruto().subtract(l.getBruto().multiply(pct)
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP));
        LocalDate esperada = l.getFechaVenta().plusDays(c.getDiasAbono() == null ? 0 : c.getDiasAbono());
        boolean vencida = l.pendiente() && esperada.isBefore(Fechas.hoy());
        return new LiquidacionVista(l.getId(), c.getId(), c.getNombre(), l.getFechaVenta(), l.getBruto(), pct,
                dinero(neto), esperada, l.getEstado(), vencida, l.getMontoRecibido(), l.getComision(),
                l.getFechaAbono());
    }

    @Transactional
    public LiquidacionVista confirmar(UUID liquidacionId, ConfirmacionDatos d) {
        LiquidacionTarjeta l = liquidaciones.findById(liquidacionId)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Liquidación no encontrada"));
        CuentaDinero pos = propia(l.getCuentaId(), "cuentaId");
        l = liquidaciones.bloquear(liquidacionId).orElseThrow();
        // Se leyó antes del bloqueo: pudo confirmarse o recibir otra venta mientras tanto.
        em.refresh(l);
        if (!l.pendiente()) {
            throw ErrorNegocio.conflicto("La liquidación ya está confirmada");
        }
        if (l.getBruto().signum() <= 0) {
            throw ErrorNegocio.regla("LIQUIDACION_SIN_MONTO", "El grupo no tiene monto por liquidar");
        }
        BigDecimal recibido = positivo(d.montoRecibido(), "montoRecibido");
        if (recibido.compareTo(l.getBruto()) > 0) {
            throw ErrorNegocio.validacion("montoRecibido", "El abono no puede ser mayor que lo vendido ("
                    + l.getBruto() + ")");
        }
        LocalDate fecha = SoporteFinanzas.fecha(d.fecha(), "fecha");
        CuentaDinero abono = libro.operable(pos.getCuentaAbonoId(), "cuentaAbonoId");
        BigDecimal comision = l.getBruto().subtract(recibido);
        String texto = "Liquidación de tarjeta del " + l.getFechaVenta();
        libro.salidaTarjeta(pos, l, fecha, recibido, LibroCuentas.TRASLADO, null, texto);
        if (comision.signum() > 0) {
            libro.salidaTarjeta(pos, l, fecha, comision, LibroCuentas.GASTO_FINANCIERO, "COMISION_TARJETA",
                    "Comisión de tarjeta del " + l.getFechaVenta());
        }
        CuentaMovimiento entrada = libro.mover(abono, true, fecha, recibido, LibroCuentas.TRASLADO, null,
                "LIQUIDACION_TARJETA", l.getId(), texto, false);
        entrada.setLiquidacionId(l.getId());
        l.confirmar(recibido, comision, fecha, LibroCuentas.usuario());
        return vista(l, pos);
    }

    // ---------- Posición ----------

    @Transactional(readOnly = true)
    public Posicion posicion(UUID sedeId) {
        // Con sedeId, esa sede; sin él, las sedes del usuario (todas si tiene acceso total).
        java.util.Optional<java.util.Set<UUID>> visibles = sedes.paraConsulta(sedeId);
        UUID sede = sedeId;
        OperacionesDineroCaja c = caja.getIfAvailable();
        boolean conCaja = c != null && c.disponible();
        BigDecimal efectivo = BigDecimal.ZERO;
        OperacionesDineroCaja.SaldoFondo fondo = new OperacionesDineroCaja.SaldoFondo(BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO);
        if (conCaja && visibles.isEmpty()) {
            efectivo = c.efectivoEsperado(null);
            fondo = c.saldoFondo(null);
        } else if (conCaja) {
            BigDecimal general = BigDecimal.ZERO;
            BigDecimal apartados = BigDecimal.ZERO;
            BigDecimal total = BigDecimal.ZERO;
            for (UUID s : visibles.get()) {
                efectivo = efectivo.add(c.efectivoEsperado(s));
                OperacionesDineroCaja.SaldoFondo f = c.saldoFondo(s);
                general = general.add(f.general());
                apartados = apartados.add(f.apartados());
                total = total.add(f.total());
            }
            fondo = new OperacionesDineroCaja.SaldoFondo(general, apartados, total);
        }
        java.util.function.Predicate<UUID> enSedes = id -> id == null || visibles.map(v -> v.contains(id)).orElse(true);
        List<PosicionCuenta> lista = cuentas.findAllByOrderByNombreAsc().stream()
                .filter(CuentaDinero::isActivo)
                .filter(x -> enSedes.test(x.getSedeId()))
                .map(x -> new PosicionCuenta(x.getId(), x.getNombre(), x.getTipo(), x.getSaldo(), x.getPorLiquidar()))
                .toList();
        BigDecimal saldos = lista.stream().map(PosicionCuenta::saldo).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal porLiquidar = lista.stream().map(PosicionCuenta::porLiquidar).reduce(BigDecimal.ZERO,
                BigDecimal::add);
        BigDecimal total = efectivo.add(fondo.total()).add(saldos).add(porLiquidar);
        return new Posicion(sede, conCaja, cero(efectivo), cero(fondo.general()), cero(fondo.apartados()),
                cero(fondo.total()), lista, cero(saldos), cero(porLiquidar), cero(total));
    }
}
