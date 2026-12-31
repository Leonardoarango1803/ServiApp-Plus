package pe.gestion.caja.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.annotation.JsonInclude;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import pe.gestion.caja.datos.Caja;
import pe.gestion.caja.datos.CajaConteo;
import pe.gestion.caja.datos.CajaMovimiento;
import pe.gestion.caja.datos.CajaSesion;
import pe.gestion.caja.datos.FondoMovimiento;
import pe.gestion.caja.datos.RepositoriosCaja.CajaRepositorio;
import pe.gestion.caja.datos.RepositoriosCaja.ConteoRepositorio;
import pe.gestion.caja.datos.RepositoriosCaja.MovimientoRepositorio;
import pe.gestion.caja.datos.RepositoriosCaja.SesionRepositorio;
import pe.gestion.caja.servicio.CategoriasCaja.Categoria;
import pe.gestion.compartido.api.AccesoModulo;
import pe.gestion.compartido.api.CargosPersonal;
import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.MovimientosCuentas;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.Cambios;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.ventas.VentasApi;

/**
 * Sesiones de caja: apertura con el fondo que quedó, movimientos manuales por categoría y naturaleza, separación
 * al fondo de guardado y cierre. El cierre cuadra según el modo de ventas de la sede: arqueo contra el esperado en
 * DETALLADO o AMBOS, o cálculo de las ventas en efectivo que alimenta el reporte diario en REPORTE_DIARIO.
 */
@Service
public class SesionesServicio {

    public static final String SUPERVISAR = "CAJA:SUPERVISAR";
    public static final String ORIGEN_DEPOSITO = "DEPOSITO_CAJA";
    private static final String REPORTE_DIARIO = "REPORTE_DIARIO";
    /** Días máximos de la búsqueda de sesiones (cambio limitar-rangos-y-ejecuciones). */
    static final int MAX_DIAS_BUSQUEDA = 92;

    public record AperturaDatos(UUID cajaId, BigDecimal fondoInicial) {}

    public record MovimientoDatos(String tipo, String categoria, BigDecimal monto, String motivo, UUID empleadoId,
                                  UUID cuentaId) {}

    public record SeparacionDatos(BigDecimal monto, UUID apartadoId, String motivo) {}

    public record Denominacion(BigDecimal denominacion, Integer cantidad) {}

    public record ConteoDatos(BigDecimal contado, List<Denominacion> desglose) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ConteoVista(int numero, BigDecimal contado, Map<String, Integer> desglose, BigDecimal esperado,
                              BigDecimal diferencia, UUID usuarioId, OffsetDateTime fechaHora) {}

    public record PaseDatos(UUID sesionId, UUID apartadoId, BigDecimal monto, String responsable, String motivo) {}

    public record PaseVista(FondoServicio.MovimientoVista salida, MovimientoVista ingreso) {}

    public record CierreDatos(BigDecimal contado, List<Denominacion> desglose, Map<String, BigDecimal> declarados,
                              String observaciones, String justificacion, BigDecimal ventaSinRegistro,
                              BigDecimal guardado, List<FondoServicio.Reparto> apartados) {}

    public record MovimientoVista(UUID id, String tipo, String origen, String categoria, String naturaleza,
                                  String medioPago, boolean efectivo, BigDecimal monto, UUID referenciaId,
                                  UUID empleadoId, String motivo, UUID usuarioId, OffsetDateTime fechaHora,
                                  boolean reversion, UUID proveedorId, String proveedor, UUID cuentaId) {}

    public record Resumen(Map<String, BigDecimal> porMedioPago, Map<String, BigDecimal> egresosPorNaturaleza,
                          Map<String, BigDecimal> ingresosPorNaturaleza, BigDecimal totalEgresos,
                          BigDecimal gastoNegocio) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record SesionVista(UUID id, UUID cajaId, String cajaCodigo, UUID sedeId, UUID usuarioId, String estado,
                              LocalDate fecha, OffsetDateTime abiertaEn, OffsetDateTime cerradaEn, UUID cerradaPor,
                              String modoVentas, BigDecimal fondoPropuesto, BigDecimal fondoInicial,
                              BigDecimal diferenciaApertura, BigDecimal esperado, BigDecimal contado,
                              Map<String, Integer> desglose, Map<String, BigDecimal> declarados, BigDecimal diferencia,
                              String justificacion, BigDecimal ventaSinRegistro, BigDecimal ventasEfectivoCalculadas,
                              BigDecimal guardado, BigDecimal queda, String observaciones, Boolean deteccionFaltantes,
                              Resumen resumen, List<ConteoVista> conteos, List<MovimientoVista> movimientos) {}

    private final SesionRepositorio sesiones;
    private final MovimientoRepositorio movimientos;
    private final CajaRepositorio cajas;
    private final CajasServicio cajasServicio;
    private final CategoriasCaja categorias;
    private final ConfiguracionCaja configuracion;
    private final FondoServicio fondo;
    private final VentasApi ventas;
    private final SedeConsulta sedes;
    private final AccesoModulo acceso;
    private final ObjectProvider<CargosPersonal> personal;
    private final ObjectProvider<MovimientosCuentas> cuentas;
    private final RegistroAuditoria auditoria;
    private final ConteoRepositorio conteos;

    @PersistenceContext
    private EntityManager em;

    SesionesServicio(SesionRepositorio sesiones, MovimientoRepositorio movimientos, ConteoRepositorio conteos,
                     CajaRepositorio cajas,
                     CajasServicio cajasServicio, CategoriasCaja categorias, ConfiguracionCaja configuracion,
                     FondoServicio fondo, VentasApi ventas, SedeConsulta sedes, AccesoModulo acceso,
                     ObjectProvider<CargosPersonal> personal, ObjectProvider<MovimientosCuentas> cuentas,
                     RegistroAuditoria auditoria) {
        this.auditoria = auditoria;
        this.conteos = conteos;
        this.cuentas = cuentas;
        this.sesiones = sesiones;
        this.movimientos = movimientos;
        this.cajas = cajas;
        this.cajasServicio = cajasServicio;
        this.categorias = categorias;
        this.configuracion = configuracion;
        this.fondo = fondo;
        this.ventas = ventas;
        this.sedes = sedes;
        this.acceso = acceso;
        this.personal = personal;
    }

    private static BigDecimal dinero(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    private static boolean supervisor() {
        return UsuarioActual.permisos().contains(SUPERVISAR);
    }

    // ---------- Apertura ----------

    @Transactional
    public SesionVista abrir(AperturaDatos d) {
        if (d.cajaId() == null) {
            throw ErrorNegocio.validacion("cajaId", "Indique la caja");
        }
        if (d.fondoInicial() == null || d.fondoInicial().signum() < 0) {
            throw ErrorNegocio.validacion("fondoInicial", "Declare el fondo inicial (cero o más)");
        }
        Caja caja = cajasServicio.requerida(d.cajaId());
        // La sede de la caja, antes que su estado: el usuario debe tener acceso y la sede debe estar activa.
        sedes.resolverParaEscribir(caja.getSedeId());
        if (!caja.isActivo()) {
            throw ErrorNegocio.regla("CAJA_INACTIVA", "La caja " + caja.getCodigo() + " está desactivada");
        }
        UUID usuario = UsuarioActual.requerido();
        sesiones.findByCajaIdAndEstado(caja.getId(), CajaSesion.ABIERTA).ifPresent(s -> {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "CAJA_YA_ABIERTA",
                    "La caja " + caja.getCodigo() + " ya tiene una sesión abierta")
                    .con("sesionId", s.getId()).con("usuarioId", s.getUsuarioId());
        });
        sesiones.findByUsuarioIdAndSedeIdAndEstado(usuario, caja.getSedeId(), CajaSesion.ABIERTA).ifPresent(s -> {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "SESION_ABIERTA",
                    "Ya tiene una sesión abierta en la sede; ciérrela antes de abrir otra")
                    .con("sesionId", s.getId()).con("cajaId", s.getCajaId());
        });
        BigDecimal propuesto = cajasServicio.fondoPropuesto(caja.getId());
        try {
            CajaSesion s = sesiones.saveAndFlush(new CajaSesion(caja.getId(), caja.getSedeId(), usuario, Fechas.hoy(),
                    propuesto, dinero(d.fondoInicial())));
            auditoria.accion(Accion.de(Modulos.CAJA, "CAJA.SESION_ABIERTA", "CAJA_SESION", s.getId())
                    .sede(s.getSedeId())
                    .detalle("cajaId", caja.getId())
                    .detalle("caja", caja.getCodigo())
                    .detalle("fondoPropuesto", s.getFondoPropuesto())
                    .detalle("fondoInicial", s.getFondoInicial())
                    .detalle("diferenciaApertura", s.getDiferenciaApertura()));
            return vista(s);
        } catch (DataIntegrityViolationException e) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "CAJA_YA_ABIERTA",
                    "La caja o el usuario ya tienen una sesión abierta");
        }
    }

    // ---------- Movimientos ----------

    /** Bloquea la sesión y la vuelve a leer: quien llama pudo cargarla abierta antes de que otro la cerrara. */
    CajaSesion bloquearAbierta(UUID id) {
        CajaSesion s = sesiones.bloquear(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Sesión no encontrada"));
        em.refresh(s);
        if (!s.abierta()) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "SESION_CERRADA", "La sesión de caja está cerrada");
        }
        return s;
    }

    /** La sesión que se va a cambiar debe ser de una sede del usuario (403), aunque sea su titular. */
    private void exigirSede(UUID sesionId) {
        sedes.resolver(sesiones.sedeDe(sesionId)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Sesión no encontrada")));
    }

    /** En modo POR_USUARIO solo opera el titular (o un supervisor); en COMPARTIDA, cualquiera con CAJA:OPERAR. */
    private void autorizarOperacion(CajaSesion s) {
        boolean titular = s.getUsuarioId().equals(UsuarioActual.requerido());
        if (!titular && !supervisor() && !ConfiguracionCaja.COMPARTIDA.equals(configuracion.modoCaja(s.getSedeId()))) {
            throw ErrorNegocio.accesoDenegado("SESION_AJENA", "La sesión de caja pertenece a otro usuario");
        }
    }

    private BigDecimal esperado(CajaSesion s, List<CajaMovimiento> ms) {
        return s.getFondoInicial().add(ms.stream()
                .filter(m -> m.isEfectivo() && !CajaMovimiento.GUARDADO_CIERRE.equals(m.getOrigen()))
                .map(CajaMovimiento::neto).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    /** Efectivo esperado de una sesión abierta. */
    BigDecimal esperado(CajaSesion s) {
        return esperado(s, movimientos.findBySesionIdOrderByFechaHoraAsc(s.getId()));
    }

    /** En REPORTE_DIARIO las ventas no se registran, así que el efectivo del cajón no se conoce hasta contarlo. */
    void exigirEfectivo(CajaSesion s, BigDecimal monto) {
        if (REPORTE_DIARIO.equals(ventas.modo(s.getSedeId()))) {
            return;
        }
        BigDecimal disponible = esperado(s, movimientos.findBySesionIdOrderByFechaHoraAsc(s.getId()));
        if (disponible.compareTo(monto) < 0) {
            // Quien no supervisa no conoce el efectivo esperado: el error no dice cuánto hay (D2).
            if (!supervisor()) {
                throw ErrorNegocio.regla("EFECTIVO_INSUFICIENTE", "La caja no tiene efectivo suficiente para ese monto");
            }
            throw ErrorNegocio.regla("EFECTIVO_INSUFICIENTE", "La caja solo tiene " + disponible.toPlainString()
                    + " en efectivo").con("disponible", disponible);
        }
    }

    private void validarEmpleado(Naturaleza n, UUID empleado) {
        if (n == Naturaleza.ADELANTO_PERSONAL && empleado == null) {
            throw ErrorNegocio.validacion("empleadoId", "El adelanto requiere indicar el empleado");
        }
        if (empleado == null) {
            return;
        }
        if (n != Naturaleza.PAGO_PERSONAL && n != Naturaleza.ADELANTO_PERSONAL) {
            throw ErrorNegocio.validacion("empleadoId", "Solo los pagos y adelantos al personal indican un empleado");
        }
        personalDisponible().verificarActivoEnSede(empleado, "empleadoId");
    }

    private CargosPersonal personalDisponible() {
        CargosPersonal p = personal.getIfAvailable();
        if (p == null || !acceso.activo(Modulos.PERSONAL)) {
            throw ErrorNegocio.regla("PERSONAL_NO_DISPONIBLE",
                    "El módulo de personal no está activo: no se puede indicar un empleado");
        }
        return p;
    }

    @Transactional
    public MovimientoVista registrarMovimiento(UUID sesionId, MovimientoDatos d) {
        exigirSede(sesionId);
        String tipo = d.tipo() == null ? "" : d.tipo().trim().toUpperCase();
        if (!CajaMovimiento.INGRESO.equals(tipo) && !CajaMovimiento.EGRESO.equals(tipo)) {
            throw ErrorNegocio.validacion("tipo", "El tipo debe ser INGRESO o EGRESO");
        }
        if (d.monto() == null || d.monto().signum() <= 0) {
            throw ErrorNegocio.validacion("monto", "El monto debe ser mayor que cero");
        }
        if (d.motivo() == null || d.motivo().isBlank()) {
            throw ErrorNegocio.validacion("motivo", "El motivo es obligatorio");
        }
        BigDecimal monto = dinero(d.monto());
        boolean egreso = CajaMovimiento.EGRESO.equals(tipo);
        Categoria c = categorias.requerida(egreso ? ListasValores.CATEGORIA_EGRESO_CAJA
                : ListasValores.CATEGORIA_INGRESO_CAJA, d.categoria(), "categoria");
        if (c.sistema()) {
            throw ErrorNegocio.validacion("categoria", "Para guardar dinero use la separación al fondo de guardado");
        }
        if (egreso && c.naturaleza() == Naturaleza.RETIRO_DUENO && !supervisor()) {
            throw ErrorNegocio.accesoDenegado("ACCESO_DENEGADO", "El retiro del dueño requiere el permiso CAJA:SUPERVISAR");
        }
        validarEmpleado(c.naturaleza(), d.empleadoId());
        // Con FINANZAS activo, un depósito indica la cuenta a la que va el efectivo
        MovimientosCuentas finanzas = cuentas.getIfAvailable();
        boolean aCuenta = egreso && c.deposito() && finanzas != null && finanzas.disponible();
        if (aCuenta) {
            if (d.cuentaId() == null) {
                throw ErrorNegocio.validacion("cuentaId", "Indique la cuenta a la que se deposita");
            }
            finanzas.validarCuentaDeposito(d.cuentaId(), "cuentaId");
        }
        CajaSesion s = bloquearAbierta(sesionId);
        autorizarOperacion(s);
        if (egreso) {
            exigirEfectivo(s, monto);
        }
        CajaMovimiento m = movimientos.save(new CajaMovimiento(s.getId(), tipo, CajaMovimiento.MANUAL, c.codigo(),
                c.naturaleza().name(), categorias.medioEfectivo(), true, monto, null, d.empleadoId(), d.motivo().trim(),
                UsuarioActual.requerido()));
        if (aCuenta) {
            m.setCuentaId(d.cuentaId());
            finanzas.ingreso(d.cuentaId(), s.getFecha(), monto, MovimientosCuentas.NATURALEZA_TRASLADO, c.codigo(),
                    ORIGEN_DEPOSITO, m.getId(), "Depósito desde la caja: " + d.motivo().trim());
        }
        if (c.naturaleza() == Naturaleza.ADELANTO_PERSONAL) {
            personalDisponible().registrarCargo(CargosPersonal.ADELANTO, d.empleadoId(), s.getFecha(), monto,
                    d.motivo().trim(), "CAJA", m.getId());
        }
        auditarMovimiento(s, m);
        return vista(m);
    }

    @Transactional
    public MovimientoVista separar(UUID sesionId, SeparacionDatos d) {
        exigirSede(sesionId);
        if (d.monto() == null || d.monto().signum() <= 0) {
            throw ErrorNegocio.validacion("monto", "El monto debe ser mayor que cero");
        }
        BigDecimal monto = dinero(d.monto());
        CajaSesion s = bloquearAbierta(sesionId);
        autorizarOperacion(s);
        exigirEfectivo(s, monto);
        String motivo = d.motivo() == null || d.motivo().isBlank() ? "Separación al fondo de guardado" : d.motivo().trim();
        CajaMovimiento m = movimientos.save(new CajaMovimiento(s.getId(), CajaMovimiento.EGRESO,
                CajaMovimiento.SEPARACION, CategoriasCaja.GUARDADO, Naturaleza.TRASLADO.name(),
                categorias.medioEfectivo(), true, monto, null, null, motivo, UsuarioActual.requerido()));
        fondo.ingresarDesdeCaja(s.getSedeId(), CajaMovimiento.SEPARACION, monto,
                d.apartadoId() == null ? List.of() : List.of(new FondoServicio.Reparto(d.apartadoId(), monto)),
                s.getFecha(), s.getId(), motivo);
        auditoria.accion(Accion.de(Modulos.CAJA, "CAJA.DINERO_SEPARADO", "CAJA_MOVIMIENTO", m.getId())
                .sede(s.getSedeId())
                .detalle("sesionId", s.getId())
                .detalle("monto", monto)
                .detalle("apartadoId", d.apartadoId())
                .detalle("motivo", motivo));
        return vista(m);
    }

    /**
     * Paso de dinero del fondo de guardado de la sede a una sesión abierta (D7): la salida del fondo y el ingreso en la
     * caja, los dos TRASLADO y con referencia entre sí. Se bloquea primero la sesión y después el fondo, como al separar.
     */
    @Transactional
    public PaseVista pasarDesdeFondo(PaseDatos d) {
        if (d.sesionId() == null) {
            throw ErrorNegocio.validacion("sesionId", "Indique la sesión de caja");
        }
        if (d.monto() == null || d.monto().signum() <= 0) {
            throw ErrorNegocio.validacion("monto", "El monto debe ser mayor que cero");
        }
        String responsable = blanco(d.responsable());
        if (responsable == null) {
            throw ErrorNegocio.validacion("responsable", "Indique quién lleva el dinero a la caja");
        }
        String motivo = blanco(d.motivo());
        if (motivo == null) {
            throw ErrorNegocio.validacion("motivo", "El motivo es obligatorio");
        }
        BigDecimal monto = dinero(d.monto());
        exigirSede(d.sesionId());
        CajaSesion s = bloquearAbierta(d.sesionId());
        FondoMovimiento sale = fondo.salidaACaja(s.getSedeId(), d.apartadoId(), monto, Fechas.hoy(), responsable,
                motivo, s.getId());
        CajaMovimiento m = movimientos.save(new CajaMovimiento(s.getId(), CajaMovimiento.INGRESO,
                CajaMovimiento.PASE_FONDO, CategoriasCaja.REPOSICION_FONDO, Naturaleza.TRASLADO.name(),
                categorias.medioEfectivo(), true, monto, sale.getId(), null, motivo, UsuarioActual.requerido()));
        auditoria.accion(Accion.de(Modulos.CAJA, "CAJA.FONDO_A_CAJA", "CAJA_MOVIMIENTO", m.getId())
                .sede(s.getSedeId())
                .detalle("sesionId", s.getId())
                .detalle("fondoMovimientoId", sale.getId())
                .detalle("apartadoId", d.apartadoId())
                .detalle("monto", monto)
                .detalle("responsable", responsable)
                .detalle("motivo", motivo));
        return new PaseVista(fondo.vista(sale), vista(m));
    }

    /** Auditoría de un movimiento manual de dinero en la sesión, con su sede. */
    private void auditarMovimiento(CajaSesion s, CajaMovimiento m) {
        auditoria.accion(Accion.de(Modulos.CAJA, "CAJA.MOVIMIENTO_REGISTRADO", "CAJA_MOVIMIENTO", m.getId())
                .sede(s.getSedeId())
                .detalle("sesionId", s.getId())
                .detalle("tipo", m.getTipo())
                .detalle("origen", m.getOrigen())
                .detalle("categoria", m.getCategoria())
                .detalle("naturaleza", m.getNaturaleza())
                .detalle("monto", m.getMonto())
                .detalle("motivo", m.getMotivo())
                .detalle("empleadoId", m.getEmpleadoId())
                .detalle("cuentaId", m.getCuentaId()));
    }

    // ---------- Cierre ----------

    private static BigDecimal contado(BigDecimal contado, List<Denominacion> desglose) {
        BigDecimal porDesglose = null;
        if (desglose != null && !desglose.isEmpty()) {
            porDesglose = BigDecimal.ZERO;
            for (Denominacion x : desglose) {
                if (x.denominacion() == null || x.denominacion().signum() <= 0 || x.cantidad() == null
                        || x.cantidad() < 0) {
                    throw ErrorNegocio.validacion("desglose", "Cada denominación requiere un valor positivo y una cantidad");
                }
                porDesglose = porDesglose.add(x.denominacion().multiply(BigDecimal.valueOf(x.cantidad())));
            }
            porDesglose = dinero(porDesglose);
        }
        if (porDesglose != null && contado != null && dinero(contado).compareTo(porDesglose) != 0) {
            throw ErrorNegocio.validacion("contado", "El contado no coincide con el desglose ("
                    + porDesglose.toPlainString() + ")");
        }
        BigDecimal c = porDesglose != null ? porDesglose : contado;
        if (c == null || c.signum() < 0) {
            throw ErrorNegocio.validacion("contado", "Declare el efectivo contado");
        }
        return dinero(c);
    }

    private static Map<String, Integer> desglose(List<Denominacion> desglose) {
        if (desglose == null || desglose.isEmpty()) return null;
        Map<String, Integer> m = new LinkedHashMap<>();
        desglose.forEach(x -> m.merge(x.denominacion().stripTrailingZeros().toPlainString(), x.cantidad(),
                Integer::sum));
        return m;
    }

    private Map<String, BigDecimal> declarados(CierreDatos d) {
        Map<String, BigDecimal> r = new LinkedHashMap<>();
        if (d.declarados() == null) return r;
        d.declarados().forEach((medio, monto) -> {
            categorias.medioActivo(medio);
            if (categorias.esEfectivo(medio)) {
                throw ErrorNegocio.validacion("declarados", "El efectivo se declara como contado, no en otros medios");
            }
            if (monto == null || monto.signum() < 0) {
                throw ErrorNegocio.validacion("declarados", "Monto no válido para " + medio);
            }
            r.put(medio, dinero(monto));
        });
        return r;
    }

    // ---------- Conteo ----------

    /**
     * Conteo del efectivo sin cerrar (D3): lo registra el titular o quien supervisa, se guarda con lo que debía haber
     * en ese momento y recién entonces se responde la diferencia. Bloquea la sesión, como el cierre.
     */
    @Transactional
    public ConteoVista contar(UUID sesionId, ConteoDatos d) {
        exigirSede(sesionId);
        CajaSesion s = bloquearAbierta(sesionId);
        UUID usuario = UsuarioActual.requerido();
        if (!s.getUsuarioId().equals(usuario) && !supervisor()) {
            throw ErrorNegocio.accesoDenegado("SESION_AJENA", "Solo el titular o un supervisor cuenta la sesión");
        }
        if (REPORTE_DIARIO.equals(ventas.modo(s.getSedeId()))) {
            throw ErrorNegocio.regla("CONTEO_NO_APLICA",
                    "En modo REPORTE_DIARIO las ventas en efectivo se calculan al cerrar: no hay un monto que comparar");
        }
        BigDecimal contado = contado(d.contado(), d.desglose());
        BigDecimal esperado = esperado(s);
        int numero = conteos.findBySesionIdOrderByNumeroAsc(s.getId()).size() + 1;
        CajaConteo c = conteos.saveAndFlush(new CajaConteo(s.getId(), numero, contado, desglose(d.desglose()), esperado,
                usuario));
        auditoria.accion(Accion.de(Modulos.CAJA, "CAJA.CONTEO_REGISTRADO", "CAJA_SESION", s.getId())
                .sede(s.getSedeId())
                .detalle("conteoId", c.getId())
                .detalle("numero", numero)
                .detalle("contado", contado)
                .detalle("esperado", esperado));
        return vista(c);
    }

    private static ConteoVista vista(CajaConteo c) {
        return new ConteoVista(c.getNumero(), c.getContado(), c.getDesglose(), c.getEsperado(),
                c.getContado().subtract(c.getEsperado()), c.getUsuarioId(), c.getFechaHora());
    }

    /**
     * Quien cierra sin supervisar debe haber contado (D4): el último conteo, hecho por él, con el mismo monto y sin que
     * el esperado cambiara desde entonces. El error no dice ningún monto.
     */
    private void exigirConteoVigente(CajaSesion s, BigDecimal contado, BigDecimal esperado) {
        List<CajaConteo> cs = conteos.findBySesionIdOrderByNumeroAsc(s.getId());
        CajaConteo ultimo = cs.isEmpty() ? null : cs.get(cs.size() - 1);
        if (ultimo == null || !ultimo.getUsuarioId().equals(UsuarioActual.requerido())
                || ultimo.getContado().compareTo(contado) != 0
                || ultimo.getEsperado().compareTo(esperado) != 0) {
            throw ErrorNegocio.regla("CONTEO_REQUERIDO", "Cuente el efectivo antes de cerrar y declare el monto que "
                    + "contó; si la caja tuvo movimientos después del conteo, vuelva a contar");
        }
    }

    @Transactional
    public SesionVista cerrar(UUID sesionId, CierreDatos d) {
        exigirSede(sesionId);
        CajaSesion s = bloquearAbierta(sesionId);
        UUID usuario = UsuarioActual.requerido();
        if (!s.getUsuarioId().equals(usuario) && !supervisor()) {
            throw ErrorNegocio.accesoDenegado("SESION_AJENA", "Solo el titular o un supervisor cierra la sesión");
        }
        BigDecimal contado = contado(d.contado(), d.desglose());
        Map<String, BigDecimal> declarados = declarados(d);
        String modo = ventas.modo(s.getSedeId());
        BigDecimal esperado = esperado(s, movimientos.findBySesionIdOrderByFechaHoraAsc(s.getId()));
        if (!REPORTE_DIARIO.equals(modo) && !supervisor()) {
            exigirConteoVigente(s, contado, esperado);
        }

        BigDecimal diferencia = null;
        BigDecimal ventaSinRegistro = null;
        BigDecimal calculadas = null;
        if (REPORTE_DIARIO.equals(modo)) {
            if (d.ventaSinRegistro() != null && d.ventaSinRegistro().signum() != 0) {
                throw ErrorNegocio.validacion("ventaSinRegistro",
                        "En modo REPORTE_DIARIO todas las ventas en efectivo se calculan en el cierre");
            }
            // contado + egresos − fondo − ingresos que no son venta = contado − esperado
            calculadas = contado.subtract(esperado);
            if (calculadas.signum() < 0) {
                throw ErrorNegocio.regla("CUADRE_NEGATIVO", "El efectivo contado (" + contado.toPlainString()
                                + ") es menor que el fondo más los ingresos menos los egresos (" + esperado.toPlainString()
                                + "); revise el conteo o los movimientos")
                        .con("esperado", esperado).con("contado", contado);
            }
        } else {
            BigDecimal sobrante = contado.subtract(esperado);
            if (d.ventaSinRegistro() != null && d.ventaSinRegistro().signum() != 0) {
                ventaSinRegistro = dinero(d.ventaSinRegistro());
                if (ventaSinRegistro.signum() < 0 || ventaSinRegistro.compareTo(sobrante) > 0) {
                    throw ErrorNegocio.validacion("ventaSinRegistro", "La venta sin registro debe estar entre 0 y el sobrante ("
                            + sobrante.max(BigDecimal.ZERO).toPlainString() + ")");
                }
            }
            diferencia = sobrante.subtract(ventaSinRegistro == null ? BigDecimal.ZERO : ventaSinRegistro);
            BigDecimal tolerancia = configuracion.tolerancia(s.getSedeId());
            if (diferencia.signum() < 0 && diferencia.abs().compareTo(tolerancia) > 0
                    && (d.justificacion() == null || d.justificacion().isBlank())) {
                throw ErrorNegocio.regla("JUSTIFICACION_REQUERIDA", "Faltante de " + diferencia.abs().toPlainString()
                                + " mayor que la tolerancia (" + tolerancia.toPlainString() + "): la justificación es obligatoria")
                        .con("faltante", diferencia.abs()).con("esperado", esperado);
            }
        }

        List<FondoServicio.Reparto> reparto = d.apartados() == null ? List.of() : d.apartados();
        BigDecimal repartido = reparto.stream().map(r -> r.monto() == null ? BigDecimal.ZERO : r.monto())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal guardado = d.guardado() != null ? dinero(d.guardado()) : dinero(repartido);
        if (guardado.signum() < 0) {
            throw ErrorNegocio.validacion("guardado", "El monto a guardar no puede ser negativo");
        }
        if (guardado.compareTo(contado) > 0) {
            throw ErrorNegocio.regla("GUARDADO_EXCEDE_CONTADO", "Lo guardado (" + guardado.toPlainString()
                    + ") supera el efectivo contado (" + contado.toPlainString() + ")").con("contado", contado);
        }
        if (repartido.compareTo(guardado) > 0) {
            throw ErrorNegocio.validacion("apartados", "Lo repartido entre apartados supera el monto a guardar");
        }
        BigDecimal queda = contado.subtract(guardado);

        String estadoAntes = s.getEstado();
        s.cerrar(new CajaSesion.Cierre(usuario, modo, esperado, contado, desglose(d.desglose()), declarados, diferencia,
                blanco(d.justificacion()), ventaSinRegistro, calculadas, guardado, queda, blanco(d.observaciones())));
        sesiones.saveAndFlush(s);
        auditoria.accion(Accion.de(Modulos.CAJA, "CAJA.SESION_CERRADA", "CAJA_SESION", s.getId())
                .sede(s.getSedeId())
                .cambios(Cambios.nuevos().de("estado", estadoAntes, s.getEstado()))
                .detalle("cajaId", s.getCajaId())
                .detalle("titularId", s.getUsuarioId())
                .detalle("modoVentas", modo)
                .detalle("fondoInicial", s.getFondoInicial())
                .detalle("esperado", esperado)
                .detalle("contado", contado)
                .detalle("declarados", declarados.isEmpty() ? null : declarados)
                .detalle("diferencia", diferencia)
                .detalle("ventaSinRegistro", ventaSinRegistro)
                .detalle("ventasEfectivoCalculadas", calculadas)
                .detalle("guardado", guardado)
                .detalle("queda", queda)
                .detalle("justificacion", blanco(d.justificacion()))
                .detalle("observaciones", blanco(d.observaciones())));

        String efectivo = categorias.medioEfectivo();
        if (guardado.signum() > 0) {
            movimientos.save(new CajaMovimiento(s.getId(), CajaMovimiento.EGRESO, CajaMovimiento.GUARDADO_CIERRE,
                    CategoriasCaja.GUARDADO, Naturaleza.TRASLADO.name(), efectivo, true, guardado, null, null,
                    "Guardado al cierre", usuario));
            fondo.ingresarDesdeCaja(s.getSedeId(), CajaMovimiento.GUARDADO_CIERRE, guardado, reparto, s.getFecha(),
                    s.getId(), "Guardado al cierre");
        }
        if (calculadas != null) {
            Map<String, BigDecimal> aporte = new LinkedHashMap<>();
            aporte.put(efectivo, calculadas);
            declarados.forEach((m, v) -> aporte.merge(m, v, BigDecimal::add));
            ventas.aportarCierre(s.getSedeId(), s.getFecha(), aporte, s.getId());
        } else if (ventaSinRegistro != null && ventaSinRegistro.signum() > 0) {
            ventas.registrarVentaSinRegistro(s.getSedeId(), s.getFecha(), efectivo, ventaSinRegistro, s.getId());
        }
        return vista(s);
    }

    private static String blanco(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    // ---------- Consultas ----------

    @Transactional(readOnly = true)
    public SesionVista consultar(UUID id) {
        CajaSesion s = sesiones.findById(id).filter(x -> sedes.visible(x.getSedeId()))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Sesión no encontrada"));
        if (!s.getUsuarioId().equals(UsuarioActual.requerido()) && !supervisor()) {
            throw ErrorNegocio.accesoDenegado("ACCESO_DENEGADO", "Solo puede consultar sus propias sesiones de caja");
        }
        return vista(s);
    }

    @Transactional(readOnly = true)
    public Optional<SesionVista> actual(UUID sedeId) {
        return sesiones.findByUsuarioIdAndSedeIdAndEstado(UsuarioActual.requerido(), sedes.resolver(sedeId),
                CajaSesion.ABIERTA).map(this::vista);
    }

    /** Sesiones por filtros; sin CAJA:SUPERVISAR solo las propias. Se devuelven sin el detalle de movimientos. */
    @Transactional(readOnly = true)
    public List<SesionVista> buscar(UUID sedeId, UUID cajaId, UUID usuarioId, String estado, LocalDate desde,
                                    LocalDate hasta) {
        LocalDate d = desde == null ? Fechas.hoy() : desde;
        LocalDate h = hasta == null ? d : hasta;
        if (h.isBefore(d)) {
            throw ErrorNegocio.validacion("hasta", "El rango de fechas no es válido");
        }
        // Cada sesión se arma con sus movimientos: la búsqueda abarca hasta un trimestre.
        if (java.time.temporal.ChronoUnit.DAYS.between(d, h) + 1 > MAX_DIAS_BUSQUEDA) {
            throw ErrorNegocio.validacion("hasta", "La búsqueda abarca hasta " + MAX_DIAS_BUSQUEDA + " días");
        }
        java.util.Optional<java.util.Set<UUID>> visibles = sedes.paraConsulta(sedeId);
        UUID usuario = supervisor() ? usuarioId : UsuarioActual.requerido();
        return sesiones.findByFechaBetweenOrderByFechaDescAbiertaEnDesc(d, h).stream()
                .filter(s -> visibles.map(v -> v.contains(s.getSedeId())).orElse(true))
                .filter(s -> cajaId == null || s.getCajaId().equals(cajaId))
                .filter(s -> usuario == null || s.getUsuarioId().equals(usuario))
                .filter(s -> estado == null || s.getEstado().equalsIgnoreCase(estado))
                .map(s -> resumida(vista(s)))
                .toList();
    }

    private static SesionVista resumida(SesionVista v) {
        return new SesionVista(v.id(), v.cajaId(), v.cajaCodigo(), v.sedeId(), v.usuarioId(), v.estado(), v.fecha(),
                v.abiertaEn(), v.cerradaEn(), v.cerradaPor(), v.modoVentas(), v.fondoPropuesto(), v.fondoInicial(),
                v.diferenciaApertura(), v.esperado(), v.contado(), v.desglose(), v.declarados(), v.diferencia(),
                v.justificacion(), v.ventaSinRegistro(), v.ventasEfectivoCalculadas(), v.guardado(), v.queda(),
                v.observaciones(), v.deteccionFaltantes(), v.resumen(), v.conteos(), null);
    }

    private static MovimientoVista vista(CajaMovimiento m) {
        return new MovimientoVista(m.getId(), m.getTipo(), m.getOrigen(), m.getCategoria(), m.getNaturaleza(),
                m.getMedioPago(), m.isEfectivo(), m.getMonto(), m.getReferenciaId(), m.getEmpleadoId(), m.getMotivo(),
                m.getUsuarioId(), m.getFechaHora(), m.isReversion(), m.getProveedorId(), m.getProveedor(),
                m.getCuentaId());
    }

    /** Aporte a los egresos: un egreso suma y un ingreso de reversión (que deshace un egreso) resta. */
    private static boolean ladoEgreso(CajaMovimiento m) {
        return m.getNaturaleza() != null && m.ingreso() == m.isReversion();
    }

    /** Aporte a los ingresos que no son venta: un ingreso suma y un egreso de reversión (que deshace un ingreso) resta. */
    private static boolean ladoIngreso(CajaMovimiento m) {
        return m.getNaturaleza() != null && m.ingreso() != m.isReversion();
    }

    private static BigDecimal comoEgreso(CajaMovimiento m) {
        return m.isReversion() ? m.getMonto().negate() : m.getMonto();
    }

    private Resumen resumen(List<CajaMovimiento> ms) {
        Map<String, BigDecimal> porMedio = ms.stream().filter(m -> m.getNaturaleza() == null)
                .collect(Collectors.groupingBy(CajaMovimiento::getMedioPago, TreeMap::new,
                        Collectors.reducing(BigDecimal.ZERO, CajaMovimiento::neto, BigDecimal::add)));
        // Un ingreso de reversión resta del egreso que deshace y no cuenta como ingreso que no es venta.
        Map<String, BigDecimal> egresos = ms.stream()
                .filter(SesionesServicio::ladoEgreso)
                .collect(Collectors.groupingBy(CajaMovimiento::getNaturaleza, TreeMap::new,
                        Collectors.reducing(BigDecimal.ZERO, SesionesServicio::comoEgreso, BigDecimal::add)));
        Map<String, BigDecimal> ingresos = ms.stream()
                .filter(SesionesServicio::ladoIngreso)
                .collect(Collectors.groupingBy(CajaMovimiento::getNaturaleza, TreeMap::new,
                        Collectors.reducing(BigDecimal.ZERO, SesionesServicio::comoEgreso, BigDecimal::add)));
        // Egresos del turno: sin el guardado al cierre, que se informa aparte.
        BigDecimal totalEgresos = ms.stream().filter(m -> ladoEgreso(m)
                        && !CajaMovimiento.GUARDADO_CIERRE.equals(m.getOrigen()))
                .map(SesionesServicio::comoEgreso).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal gasto = ms.stream().filter(m -> ladoEgreso(m) && Naturaleza.esGasto(m.getNaturaleza()))
                .map(SesionesServicio::comoEgreso).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Resumen(porMedio, egresos, ingresos, totalEgresos, gasto);
    }

    private SesionVista vista(CajaSesion s) {
        List<CajaMovimiento> ms = movimientos.findBySesionIdOrderByFechaHoraAsc(s.getId());
        String codigo = cajas.findById(s.getCajaId()).map(Caja::getCodigo).orElse(null);
        // Con la sesión abierta, el esperado y el efectivo vendido son de quien supervisa, salvo en REPORTE_DIARIO, donde
        // el esperado no incluye las ventas (D1).
        boolean reservado = s.abierta() && !supervisor() && !REPORTE_DIARIO.equals(ventas.modo(s.getSedeId()));
        BigDecimal esperado = s.abierta() ? (reservado ? null : esperado(s, ms)) : s.getEsperado();
        Boolean deteccion = s.abierta() ? null : !REPORTE_DIARIO.equals(s.getModoVentas());
        Resumen resumen = resumen(ms);
        if (reservado) {
            Map<String, BigDecimal> porMedio = new TreeMap<>(resumen.porMedioPago());
            porMedio.remove(categorias.medioEfectivo());
            resumen = new Resumen(porMedio, resumen.egresosPorNaturaleza(), resumen.ingresosPorNaturaleza(),
                    resumen.totalEgresos(), resumen.gastoNegocio());
        }
        return new SesionVista(s.getId(), s.getCajaId(), codigo, s.getSedeId(), s.getUsuarioId(), s.getEstado(),
                s.getFecha(), s.getAbiertaEn(), s.getCerradaEn(), s.getCerradaPor(), s.getModoVentas(),
                s.getFondoPropuesto(), s.getFondoInicial(), s.getDiferenciaApertura(), esperado, s.getContado(),
                s.getDesglose(), s.getDeclarados(), s.getDiferencia(), s.getJustificacion(), s.getVentaSinRegistro(),
                s.getVentasEfectivoCalculadas(), s.getGuardado(), s.getQueda(), s.getObservaciones(), deteccion,
                resumen, conteos.findBySesionIdOrderByNumeroAsc(s.getId()).stream().map(c -> {
                    ConteoVista v = vista(c);
                    // Lo que debía haber al contar es de quien contó: el conteo de otra persona no lo revela.
                    return reservado && !c.getUsuarioId().equals(UsuarioActual.requerido())
                            ? new ConteoVista(v.numero(), v.contado(), v.desglose(), null, null, v.usuarioId(),
                                    v.fechaHora())
                            : v;
                }).toList(),
                ms.stream().map(SesionesServicio::vista).toList());
    }
}
