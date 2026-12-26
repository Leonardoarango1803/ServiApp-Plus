package pe.gestion.personal.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.auth.AdministradoresApi;
import pe.gestion.auth.CuentasApi;
import pe.gestion.auth.RolesApi;
import pe.gestion.compartido.api.AccesoModulo;
import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.api.VerificadorUsoLista;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.personal.datos.Empleado;
import pe.gestion.personal.datos.Puesto;
import pe.gestion.personal.datos.RepositoriosPersonal.EmpleadoRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.HorarioRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.PuestoRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.RemuneracionRepositorio;

/** Empleados (alta, edición, cese y vínculo con usuario) y puestos con historial de remuneración. */
@Service
public class PersonalServicio implements VerificadorUsoLista {

    public static final Set<String> TIPOS_REMUNERACION = Set.of("MENSUAL", "QUINCENAL", "SEMANAL", "DIARIA", "POR_HORA");

    public record Remuneracion(BigDecimal monto, LocalDate vigenteDesde, OffsetDateTime registradoEn) {}

    public record PuestoVista(UUID id, String nombre, String descripcion, String tipoRemuneracion, BigDecimal montoBase,
                              BigDecimal montoVigente, boolean activo, List<Remuneracion> historial) {}

    public static final Set<String> REGIMENES = Set.of("SIN_PLANILLA", "MYPE_MICRO", "MYPE_PEQUENA", "GENERAL");
    public static final Set<String> SISTEMAS_PENSION = Set.of("NINGUNO", "ONP", "AFP");
    public static final Set<String> AFPS = Set.of("INTEGRA", "PRIMA", "PROFUTURO", "HABITAT");

    public record DatosEmpleado(String tipoDocumento, String numeroDocumento, String nombres, String apellidos,
                                String telefono, LocalDate fechaIngreso, UUID puestoId, UUID sedeId, UUID usuarioId,
                                String regimenLaboral, String sistemaPension, String afp, String cuspp,
                                CondicionesPagoServicio.Condiciones condicionesPago) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record EmpleadoVista(UUID id, String tipoDocumento, String numeroDocumento, String nombres,
                                String apellidos, String telefono, LocalDate fechaIngreso, UUID puestoId, String puesto,
                                UUID sedeId, String estado, LocalDate fechaCese, String motivoCese, UUID usuarioId,
                                String regimenLaboral, String sistemaPension, String afp, String cuspp,
                                String tipoEmpleado, LocalDate finPrevisto, String frecuenciaPago, Integer diaPago,
                                LocalDate inicioPagos, CondicionesPagoServicio.CondicionVista condicionPago,
                                BigDecimal adelantosPendientes, BigDecimal cargosPendientes,
                                Boolean liquidacionPendiente) {}

    private final PuestoRepositorio puestos;
    private final RemuneracionRepositorio remuneraciones;
    private final EmpleadoRepositorio empleados;
    private final HorarioRepositorio horarios;
    private final ListasValores listas;
    private final SedeConsulta sedes;
    private final CuentasApi cuentas;
    private final AdministradoresApi administradores;
    private final RolesApi roles;
    private final CargosServicio cargos;
    private final CondicionesPagoServicio condiciones;
    private final AccesoModulo acceso;
    private final AccesoPersonal accesoSede;

    PersonalServicio(PuestoRepositorio puestos, RemuneracionRepositorio remuneraciones, EmpleadoRepositorio empleados,
                     HorarioRepositorio horarios, ListasValores listas, SedeConsulta sedes, CuentasApi cuentas,
                     AdministradoresApi administradores, RolesApi roles,
                     CargosServicio cargos, CondicionesPagoServicio condiciones, AccesoModulo acceso,
                     AccesoPersonal accesoSede) {
        this.accesoSede = accesoSede;
        this.cargos = cargos;
        this.condiciones = condiciones;
        this.acceso = acceso;
        this.puestos = puestos;
        this.remuneraciones = remuneraciones;
        this.empleados = empleados;
        this.horarios = horarios;
        this.listas = listas;
        this.sedes = sedes;
        this.cuentas = cuentas;
        this.administradores = administradores;
        this.roles = roles;
    }

    // ---------- Puestos ----------

    private Puesto puesto(UUID id) {
        return puestos.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Puesto no encontrado"));
    }

    private PuestoVista vista(Puesto p) {
        List<Remuneracion> historial = remuneraciones.findByPuestoIdOrderByVigenteDesdeAscRegistradoEnAsc(p.getId())
                .stream().map(r -> new Remuneracion(r.getMonto(), r.getVigenteDesde(), r.getRegistradoEn())).toList();
        LocalDate hoy = Fechas.hoy();
        BigDecimal vigente = historial.stream().filter(r -> !r.vigenteDesde().isAfter(hoy))
                .max(Comparator.comparing(Remuneracion::vigenteDesde).thenComparing(Remuneracion::registradoEn))
                .map(Remuneracion::monto).orElse(p.getMontoBase());
        return new PuestoVista(p.getId(), p.getNombre(), p.getDescripcion(), p.getTipoRemuneracion(), p.getMontoBase(),
                vigente, p.isActivo(), historial);
    }

    private static void validarRemuneracion(String tipo, BigDecimal monto) {
        if (!TIPOS_REMUNERACION.contains(tipo)) {
            throw ErrorNegocio.validacion("tipoRemuneracion", "Tipo de remuneración no válido; use uno de " + TIPOS_REMUNERACION);
        }
        if (monto == null || monto.signum() < 0) {
            throw ErrorNegocio.validacion("montoBase", "El monto base no puede ser negativo");
        }
    }

    @Transactional(readOnly = true)
    public List<PuestoVista> puestos() {
        return puestos.findAll().stream().sorted(Comparator.comparing(Puesto::getNombre)).map(this::vista).toList();
    }

    @Transactional(readOnly = true)
    public PuestoVista consultarPuesto(UUID id) {
        return vista(puesto(id));
    }

    @Transactional
    public PuestoVista crearPuesto(String nombre, String descripcion, String tipo, BigDecimal monto, LocalDate vigenteDesde) {
        accesoSede.escribirEnTodas();
        validarRemuneracion(tipo, monto);
        if (puestos.existsByNombreIgnoreCase(nombre)) {
            throw ErrorNegocio.conflicto("Ya existe el puesto " + nombre);
        }
        Puesto p = puestos.saveAndFlush(new Puesto(nombre, descripcion, tipo, monto));
        remuneraciones.save(new Puesto.Remuneracion(p.getId(), monto, vigenteDesde == null ? Fechas.hoy() : vigenteDesde,
                UsuarioActual.id().orElse(null)));
        return vista(p);
    }

    @Transactional
    public PuestoVista editarPuesto(UUID id, String nombre, String descripcion, String tipo, Boolean activo) {
        accesoSede.escribirEnTodas();
        Puesto p = puesto(id);
        if (nombre != null && !nombre.equalsIgnoreCase(p.getNombre()) && puestos.existsByNombreIgnoreCase(nombre)) {
            throw ErrorNegocio.conflicto("Ya existe el puesto " + nombre);
        }
        if (tipo != null) {
            validarRemuneracion(tipo, p.getMontoBase());
            p.setTipoRemuneracion(tipo);
        }
        if (nombre != null) p.setNombre(nombre);
        p.setDescripcion(descripcion);
        if (activo != null) p.setActivo(activo);
        return vista(p);
    }

    /** Registra un nuevo monto base con su fecha de vigencia; el historial conserva los anteriores. */
    @Transactional
    public PuestoVista cambiarRemuneracion(UUID id, BigDecimal monto, LocalDate vigenteDesde) {
        accesoSede.escribirEnTodas();
        Puesto p = puesto(id);
        validarRemuneracion(p.getTipoRemuneracion(), monto);
        LocalDate desde = vigenteDesde == null ? Fechas.hoy() : vigenteDesde;
        remuneraciones.save(new Puesto.Remuneracion(p.getId(), monto, desde, UsuarioActual.id().orElse(null)));
        if (!desde.isAfter(Fechas.hoy())) {
            p.setMontoBase(monto);
        }
        remuneraciones.flush();
        return vista(p);
    }

    // ---------- Empleados ----------

    private Empleado empleado(UUID id) {
        return empleados.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Empleado no encontrado"));
    }

    /**
     * Empleado que se va a cambiar, bloqueado desde la primera lectura: la sede que se revisa es la vigente y una mudanza
     * o un cese simultáneos no se pierden.
     */
    private Empleado paraEscribir(UUID id) {
        return accesoSede.escribir(empleados.bloquear(id)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Empleado no encontrado")));
    }

    EmpleadoVista vista(Empleado e) {
        return vista(e, null, null, null);
    }

    private EmpleadoVista vista(Empleado e, BigDecimal adelantos, BigDecimal pendientes, Boolean liquidacion) {
        String puesto = puestos.findById(e.getPuestoId()).map(Puesto::getNombre).orElse(null);
        return new EmpleadoVista(e.getId(), e.getTipoDocumento(), e.getNumeroDocumento(), e.getNombres(),
                e.getApellidos(), e.getTelefono(), e.getFechaIngreso(), e.getPuestoId(), puesto, e.getSedeId(),
                e.getEstado(), e.getFechaCese(), e.getMotivoCese(), e.getUsuarioId(), e.getRegimenLaboral(),
                e.getSistemaPension(), e.getAfp(), e.getCuspp(), e.getTipoEmpleado(), e.getFinPrevisto(),
                e.getFrecuenciaPago(), e.getDiaPago(), e.getInicioPagos(),
                e.getId() == null ? null : CondicionesPagoServicio.vista(
                        condiciones.vigente(e.getId(), Fechas.hoy()).orElse(null)),
                adelantos, pendientes, liquidacion);
    }

    private void validarUsuario(UUID usuarioId, UUID empleadoId) {
        if (usuarioId == null) return;
        UUID empresa = ContextoEmpresa.requerida();
        if (cuentas.membresia(usuarioId, empresa).isEmpty()) {
            throw ErrorNegocio.validacion("usuarioId", "El usuario no pertenece a la empresa");
        }
        empleados.findAll().stream()
                .filter(x -> usuarioId.equals(x.getUsuarioId()) && !x.getId().equals(empleadoId) && x.activo())
                .findFirst().ifPresent(x -> {
                    if (!accesoSede.visible(x.getSedeId())) {
                        throw ErrorNegocio.conflicto("El usuario ya está vinculado a un empleado de otra sede");
                    }
                    throw ErrorNegocio.conflicto("El usuario ya está vinculado al empleado " + x.nombreCompleto());
                });
    }

    @Transactional
    public EmpleadoVista crearEmpleado(DatosEmpleado d) {
        listas.activoRequerido(ListasValores.TIPO_DOCUMENTO, d.tipoDocumento(), "tipoDocumento");
        String numero = d.numeroDocumento() == null ? "" : d.numeroDocumento().trim();
        if ("DNI".equals(d.tipoDocumento()) && !numero.matches("\\d{8}")) {
            throw ErrorNegocio.validacion("numeroDocumento", "El DNI debe tener 8 dígitos");
        }
        if (numero.isEmpty()) {
            throw ErrorNegocio.validacion("numeroDocumento", "El número de documento es obligatorio");
        }
        empleados.findByTipoDocumentoAndNumeroDocumento(d.tipoDocumento(), numero).ifPresent(x -> {
            if (!accesoSede.visible(x.getSedeId())) {
                throw ErrorNegocio.conflicto("Ya existe un empleado con " + d.tipoDocumento() + " " + numero
                        + " en otra sede");
            }
            throw ErrorNegocio.conflicto("Ya existe un empleado con " + d.tipoDocumento() + " " + numero)
                    .con("empleadoId", x.getId());
        });
        Empleado e = new Empleado(d.tipoDocumento(), numero);
        Puesto p = aplicar(e, d);
        e.setInicioPagos(e.getFechaIngreso());
        e = empleados.saveAndFlush(e);
        condiciones.alta(e, p, d.condicionesPago());
        return vista(empleados.saveAndFlush(e));
    }

    @Transactional
    public EmpleadoVista editarEmpleado(UUID id, DatosEmpleado d) {
        Empleado e = paraEscribir(id);
        if (!e.activo()) {
            throw ErrorNegocio.conflicto("El empleado está cesado");
        }
        aplicar(e, d);
        if (e.getInicioPagos().isBefore(e.getFechaIngreso())) {
            e.setInicioPagos(e.getFechaIngreso());
        }
        return vista(e);
    }

    private Puesto aplicar(Empleado e, DatosEmpleado d) {
        Puesto p = puestos.findById(d.puestoId()).filter(Puesto::isActivo)
                .orElseThrow(() -> ErrorNegocio.validacion("puestoId", "Puesto no válido"));
        validarUsuario(d.usuarioId(), e.getId());
        e.setNombres(d.nombres());
        e.setApellidos(d.apellidos());
        e.setTelefono(d.telefono());
        e.setFechaIngreso(d.fechaIngreso() == null ? Fechas.hoy() : d.fechaIngreso());
        e.setPuestoId(p.getId());
        // Al editar sin indicar la sede, o con la misma, el empleado se queda en la suya aunque esté cerrada.
        if (e.getSedeId() == null || d.sedeId() != null && !d.sedeId().equals(e.getSedeId())) {
            e.setSedeId(sedes.resolverParaEscribir(d.sedeId()));
        }
        e.setUsuarioId(d.usuarioId());
        regimen(e, d);
        return p;
    }

    private static void regimen(Empleado e, DatosEmpleado d) {
        if (d.regimenLaboral() != null) {
            if (!REGIMENES.contains(d.regimenLaboral())) {
                throw ErrorNegocio.validacion("regimenLaboral", "Régimen laboral no válido; use uno de " + REGIMENES);
            }
            e.setRegimenLaboral(d.regimenLaboral());
        }
        if (d.sistemaPension() != null) {
            if (!SISTEMAS_PENSION.contains(d.sistemaPension())) {
                throw ErrorNegocio.validacion("sistemaPension",
                        "Sistema de pensión no válido; use uno de " + SISTEMAS_PENSION);
            }
            e.setSistemaPension(d.sistemaPension());
            e.setAfp(d.afp());
            e.setCuspp(d.cuspp() == null || d.cuspp().isBlank() ? null : d.cuspp().trim());
        }
        if ("AFP".equals(e.getSistemaPension())) {
            if (e.getAfp() == null || !AFPS.contains(e.getAfp())) {
                throw ErrorNegocio.validacion("afp", "Indique la administradora de la AFP: una de " + AFPS);
            }
        } else {
            e.setAfp(null);
            e.setCuspp(null);
        }
    }

    /** Cesa al empleado: conserva su historial, retira su programación futura y le quita el acceso a la empresa. */
    @Transactional
    public EmpleadoVista cesar(UUID id, LocalDate fecha, String motivo) {
        Empleado e = paraEscribir(id);
        if (!e.activo()) {
            throw ErrorNegocio.conflicto("El empleado ya está cesado");
        }
        if (motivo == null || motivo.isBlank()) {
            throw ErrorNegocio.validacion("motivo", "El motivo de cese es obligatorio");
        }
        LocalDate f = fecha == null ? Fechas.hoy() : fecha;
        if (f.isBefore(e.getFechaIngreso())) {
            throw ErrorNegocio.validacion("fecha", "La fecha de cese no puede ser anterior al ingreso");
        }
        if (e.getUsuarioId() != null) {
            administradores.exigirOtraAdministradora(e.getUsuarioId());
        }
        e.cesar(f, motivo);
        horarios.eliminarPosteriores(e.getId(), f);
        if (e.getUsuarioId() != null) {
            // Sin membresía tampoco conserva sus roles.
            if (cuentas.quitarAcceso(e.getUsuarioId(), ContextoEmpresa.requerida())) {
                roles.asignarRoles(e.getUsuarioId(), Set.of());
            }
        }
        // Los cargos pendientes se informan para su liquidación; no impiden el cese.
        var adelantos = cargos.adelantos(e.getId()).totalPendiente();
        return vista(e, adelantos, cargos.pendiente(e.getId()), acceso.activo(Modulos.PLANILLA) ? Boolean.TRUE : null);
    }

    @Transactional(readOnly = true)
    public EmpleadoVista consultarEmpleado(UUID id) {
        return vista(accesoSede.leer(empleado(id)));
    }

    @Transactional(readOnly = true)
    public List<EmpleadoVista> empleados(UUID sedeId, String estado) {
        java.util.Optional<java.util.Set<UUID>> visibles = sedes.paraConsulta(sedeId);
        return empleados.findAllByOrderByApellidosAscNombresAsc().stream()
                .filter(e -> visibles.map(v -> v.contains(e.getSedeId())).orElse(true))
                .filter(e -> estado == null || estado.equals(e.getEstado())).map(this::vista).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean enUso(String lista, String codigo) {
        return ListasValores.TIPO_DOCUMENTO.equals(lista) && empleados.existsByTipoDocumento(codigo);
    }
}
