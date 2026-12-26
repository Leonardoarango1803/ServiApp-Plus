package pe.gestion.personal.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.personal.datos.CondicionPago;
import pe.gestion.personal.datos.Empleado;
import pe.gestion.personal.datos.Puesto;
import pe.gestion.personal.datos.RepositoriosPersonal.CondicionPagoRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.EmpleadoRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.PeriodoRepositorio;

/** Condiciones de pago de cada empleado: tipo, frecuencia y tarifas o sueldo con historial por vigencia. */
@Service
public class CondicionesPagoServicio {

    public static final String PERMANENTE = "PERMANENTE";
    public static final String EVENTUAL = "EVENTUAL";
    public static final String DIARIA = "DIARIA";
    public static final String SEMANAL = "SEMANAL";
    public static final String QUINCENAL = "QUINCENAL";
    public static final String MENSUAL = "MENSUAL";
    public static final String AL_TERMINO = "AL_TERMINO";
    public static final Set<String> TIPOS = Set.of(PERMANENTE, EVENTUAL);
    public static final Set<String> FRECUENCIAS = Set.of(DIARIA, SEMANAL, QUINCENAL, MENSUAL, AL_TERMINO);
    public static final Set<String> FRECUENCIAS_SUELDO = Set.of(SEMANAL, QUINCENAL, MENSUAL);
    public static final Set<String> MODALIDADES = Set.of(CondicionPago.POR_DIA, CondicionPago.SUELDO_FIJO);

    /** Datos de condiciones de pago; los nulos conservan el valor actual (o toman el valor por defecto en el alta). */
    public record Condiciones(String tipoEmpleado, LocalDate finPrevisto, String frecuenciaPago, Integer diaPago,
                              LocalDate inicioPagos, String modalidad, BigDecimal tarifaCompleto,
                              BigDecimal tarifaMedio, BigDecimal tarifaHoraExtra, BigDecimal sueldo,
                              LocalDate vigenteDesde) {}

    public record CondicionVista(LocalDate vigenteDesde, String modalidad, BigDecimal tarifaCompleto,
                                 BigDecimal tarifaMedio, BigDecimal tarifaHoraExtra, BigDecimal sueldo) {}

    public record CondicionesVista(UUID empleadoId, String tipoEmpleado, LocalDate finPrevisto, String frecuenciaPago,
                                   Integer diaPago, LocalDate inicioPagos, CondicionVista vigente,
                                   List<CondicionVista> historial) {}

    private final CondicionPagoRepositorio condiciones;
    private final EmpleadoRepositorio empleados;
    private final PeriodoRepositorio periodos;
    private final AccesoPersonal acceso;

    CondicionesPagoServicio(CondicionPagoRepositorio condiciones, EmpleadoRepositorio empleados,
                            PeriodoRepositorio periodos, AccesoPersonal acceso) {
        this.acceso = acceso;
        this.condiciones = condiciones;
        this.empleados = empleados;
        this.periodos = periodos;
    }

    private Empleado empleado(UUID id) {
        return empleados.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Empleado no encontrado"));
    }

    /**
     * Empleado que se va a cambiar, bloqueado desde la primera lectura: la sede que se revisa es la vigente y una mudanza
     * o un cese simultáneos no se pierden.
     */
    private Empleado paraEscribir(UUID id) {
        return acceso.escribir(empleados.bloquear(id)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Empleado no encontrado")));
    }

    private static BigDecimal dinero(BigDecimal v, String campo) {
        if (v.signum() < 0) {
            throw ErrorNegocio.validacion(campo, "El monto no puede ser negativo");
        }
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    /** Día de pago por defecto: el día anterior al de ingreso, para que el primer periodo semanal sea completo. */
    private static int diaPorDefecto(Empleado e) {
        return e.getFechaIngreso().minusDays(1).getDayOfWeek().getValue();
    }

    /** Aplica las condiciones del alta; sin modalidad, las propone desde el puesto. */
    @Transactional
    public void alta(Empleado e, Puesto p, Condiciones c) {
        Condiciones d = c == null ? new Condiciones(null, null, null, null, null, null, null, null, null, null, null) : c;
        String modalidad = d.modalidad();
        BigDecimal completo = d.tarifaCompleto();
        BigDecimal medio = d.tarifaMedio();
        BigDecimal sueldo = d.sueldo();
        String frecuencia = d.frecuenciaPago();
        if (modalidad == null) {
            switch (p.getTipoRemuneracion()) {
                case "DIARIA" -> {
                    modalidad = CondicionPago.POR_DIA;
                    completo = p.getMontoBase();
                    medio = p.getMontoBase().divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
                    if (frecuencia == null) frecuencia = SEMANAL;
                }
                case "MENSUAL", "QUINCENAL", "SEMANAL" -> {
                    modalidad = CondicionPago.SUELDO_FIJO;
                    sueldo = p.getMontoBase();
                    if (frecuencia == null) frecuencia = p.getTipoRemuneracion();
                }
                default -> throw ErrorNegocio.validacion("condicionesPago",
                        "El puesto se paga por hora: indique las condiciones de pago del empleado");
            }
        }
        e.setTipoEmpleado(d.tipoEmpleado() == null ? PERMANENTE : d.tipoEmpleado());
        e.setFinPrevisto(d.finPrevisto());
        e.setFrecuenciaPago(frecuencia == null ? SEMANAL : frecuencia);
        e.setDiaPago(d.diaPago());
        e.setInicioPagos(d.inicioPagos() == null ? e.getFechaIngreso() : d.inicioPagos());
        completarEmpleado(e);
        LocalDate desde = d.vigenteDesde() == null ? e.getFechaIngreso() : d.vigenteDesde();
        CondicionPago nueva = nueva(e, desde, modalidad, completo, medio, d.tarifaHoraExtra(), sueldo);
        validarCombinacion(e, nueva.getModalidad());
        condiciones.save(nueva);
    }

    private void completarEmpleado(Empleado e) {
        if (!TIPOS.contains(e.getTipoEmpleado())) {
            throw ErrorNegocio.validacion("tipoEmpleado", "Tipo de empleado no válido; use uno de " + TIPOS);
        }
        if (!EVENTUAL.equals(e.getTipoEmpleado())) {
            e.setFinPrevisto(null);
        } else if (e.getFinPrevisto() != null && e.getFinPrevisto().isBefore(e.getFechaIngreso())) {
            throw ErrorNegocio.validacion("finPrevisto", "El fin previsto no puede ser anterior al ingreso");
        }
        if (!FRECUENCIAS.contains(e.getFrecuenciaPago())) {
            throw ErrorNegocio.validacion("frecuenciaPago", "Frecuencia de pago no válida; use una de " + FRECUENCIAS);
        }
        if (SEMANAL.equals(e.getFrecuenciaPago())) {
            if (e.getDiaPago() == null) {
                e.setDiaPago(diaPorDefecto(e));
            } else if (e.getDiaPago() < 1 || e.getDiaPago() > 7) {
                throw ErrorNegocio.validacion("diaPago", "El día de pago va de 1 (lunes) a 7 (domingo)");
            }
        } else {
            e.setDiaPago(null);
        }
        if (e.getInicioPagos().isBefore(e.getFechaIngreso())) {
            throw ErrorNegocio.validacion("inicioPagos", "El inicio de pagos no puede ser anterior al ingreso");
        }
    }

    private CondicionPago nueva(Empleado e, LocalDate desde, String modalidad, BigDecimal completo, BigDecimal medio,
                                BigDecimal horaExtra, BigDecimal sueldo) {
        if (!MODALIDADES.contains(modalidad)) {
            throw ErrorNegocio.validacion("modalidad", "Modalidad de pago no válida; use una de " + MODALIDADES);
        }
        BigDecimal extra = horaExtra == null ? BigDecimal.ZERO.setScale(2) : dinero(horaExtra, "tarifaHoraExtra");
        UUID usuario = UsuarioActual.id().orElse(null);
        if (CondicionPago.POR_DIA.equals(modalidad)) {
            if (completo == null) {
                throw ErrorNegocio.validacion("tarifaCompleto", "Indique la tarifa de día completo");
            }
            BigDecimal c = dinero(completo, "tarifaCompleto");
            BigDecimal m = medio == null ? c.divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP)
                    : dinero(medio, "tarifaMedio");
            return new CondicionPago(e.getId(), desde, modalidad, c, m, extra, null, usuario);
        }
        if (sueldo == null) {
            throw ErrorNegocio.validacion("sueldo", "Indique el sueldo");
        }
        return new CondicionPago(e.getId(), desde, modalidad, null, null, extra, dinero(sueldo, "sueldo"), usuario);
    }

    private static void validarCombinacion(Empleado e, String modalidad) {
        if (CondicionPago.SUELDO_FIJO.equals(modalidad) && !FRECUENCIAS_SUELDO.contains(e.getFrecuenciaPago())) {
            throw ErrorNegocio.validacion("frecuenciaPago",
                    "El sueldo fijo se paga con frecuencia SEMANAL, QUINCENAL o MENSUAL");
        }
    }

    /** Cambia las condiciones; si se indica la modalidad, crea una vigencia nueva y conserva las anteriores. */
    @Transactional
    public CondicionesVista cambiar(UUID empleadoId, Condiciones c) {
        Empleado e = paraEscribir(empleadoId);
        if (!e.activo()) {
            throw ErrorNegocio.conflicto("El empleado está cesado");
        }
        if (c.tipoEmpleado() != null) {
            e.setTipoEmpleado(c.tipoEmpleado());
            e.setFinPrevisto(c.finPrevisto());
        } else if (c.finPrevisto() != null) {
            e.setFinPrevisto(c.finPrevisto());
        }
        if (c.frecuenciaPago() != null) {
            e.setFrecuenciaPago(c.frecuenciaPago());
            e.setDiaPago(c.diaPago());
        } else if (c.diaPago() != null) {
            e.setDiaPago(c.diaPago());
        }
        if (c.inicioPagos() != null && !c.inicioPagos().equals(e.getInicioPagos())) {
            if (!periodos.vigentesDe(e.getId()).isEmpty()) {
                throw ErrorNegocio.regla("INICIO_PAGOS_FIJO",
                        "El empleado ya tiene periodos de pago; el inicio de pagos no se puede cambiar");
            }
            e.setInicioPagos(c.inicioPagos());
        }
        completarEmpleado(e);
        String modalidad = vigente(e.getId(), Fechas.hoy()).map(CondicionPago::getModalidad).orElse(null);
        if (c.modalidad() != null) {
            LocalDate desde = c.vigenteDesde() == null ? Fechas.hoy() : c.vigenteDesde();
            if (desde.isBefore(e.getFechaIngreso())) {
                throw ErrorNegocio.validacion("vigenteDesde", "La vigencia no puede ser anterior al ingreso");
            }
            CondicionPago n = nueva(e, desde, c.modalidad(), c.tarifaCompleto(), c.tarifaMedio(), c.tarifaHoraExtra(),
                    c.sueldo());
            Optional<CondicionPago> misma = condiciones.findByEmpleadoIdAndVigenteDesde(e.getId(), desde);
            if (misma.isPresent()) {
                misma.get().actualizar(n.getModalidad(), n.getTarifaCompleto(), n.getTarifaMedio(),
                        n.getTarifaHoraExtra(), n.getSueldo(), UsuarioActual.id().orElse(null));
            } else {
                condiciones.save(n);
            }
            modalidad = n.getModalidad();
        }
        if (modalidad != null) {
            validarCombinacion(e, modalidad);
        }
        condiciones.flush();
        return vista(e);
    }

    /** Condición vigente en la fecha; antes de la primera vigencia se usa la primera. */
    @Transactional(readOnly = true)
    public Optional<CondicionPago> vigente(UUID empleadoId, LocalDate fecha) {
        List<CondicionPago> lista = condiciones.findByEmpleadoIdOrderByVigenteDesdeAsc(empleadoId);
        return vigente(lista, fecha);
    }

    public static Optional<CondicionPago> vigente(List<CondicionPago> lista, LocalDate fecha) {
        return lista.stream().filter(x -> !x.getVigenteDesde().isAfter(fecha))
                .max(Comparator.comparing(CondicionPago::getVigenteDesde))
                .or(() -> lista.stream().findFirst());
    }

    @Transactional(readOnly = true)
    public List<CondicionPago> historial(UUID empleadoId) {
        return condiciones.findByEmpleadoIdOrderByVigenteDesdeAsc(empleadoId);
    }

    static CondicionVista vista(CondicionPago c) {
        return c == null ? null : new CondicionVista(c.getVigenteDesde(), c.getModalidad(), c.getTarifaCompleto(),
                c.getTarifaMedio(), c.getTarifaHoraExtra(), c.getSueldo());
    }

    @Transactional(readOnly = true)
    public CondicionesVista consultar(UUID empleadoId) {
        return vista(acceso.leer(empleado(empleadoId)));
    }

    CondicionesVista vista(Empleado e) {
        List<CondicionPago> lista = historial(e.getId());
        return new CondicionesVista(e.getId(), e.getTipoEmpleado(), e.getFinPrevisto(), e.getFrecuenciaPago(),
                e.getDiaPago(), e.getInicioPagos(), vista(vigente(lista, Fechas.hoy()).orElse(null)),
                lista.stream().map(CondicionesPagoServicio::vista).toList());
    }
}
