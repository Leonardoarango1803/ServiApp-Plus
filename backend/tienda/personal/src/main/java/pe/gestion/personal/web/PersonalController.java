package pe.gestion.personal.web;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.personal.servicio.CargosServicio;
import pe.gestion.personal.servicio.CondicionesPagoServicio;
import pe.gestion.personal.servicio.HorariosServicio;
import pe.gestion.personal.servicio.HorariosServicio.Programacion;
import pe.gestion.personal.servicio.HorariosServicio.Programado;
import pe.gestion.personal.servicio.HorariosServicio.TurnoVista;
import pe.gestion.personal.servicio.PersonalServicio;
import pe.gestion.personal.servicio.PersonalServicio.DatosEmpleado;
import pe.gestion.personal.servicio.PersonalServicio.EmpleadoVista;
import pe.gestion.personal.servicio.PersonalServicio.PuestoVista;

/** Personal: puestos, empleados, turnos y horarios (módulo PERSONAL). */
@RestController
@RequestMapping("/api/v1/personal")
@RequiereModulo(Modulos.PERSONAL)
@Tag(name = "Personal")
class PersonalController {

    record PuestoSolicitud(@NotBlank String nombre, String descripcion, @NotBlank String tipoRemuneracion,
                           @NotNull BigDecimal montoBase, LocalDate vigenteDesde) {}

    record PuestoEdicion(String nombre, String descripcion, String tipoRemuneracion, Boolean activo) {}

    record RemuneracionSolicitud(@NotNull BigDecimal monto, LocalDate vigenteDesde) {}

    record EmpleadoSolicitud(@NotBlank String tipoDocumento, @NotBlank String numeroDocumento, @NotBlank String nombres,
                             @NotBlank String apellidos, String telefono, LocalDate fechaIngreso, @NotNull UUID puestoId,
                             UUID sedeId, UUID usuarioId, String regimenLaboral, String sistemaPension, String afp,
                             String cuspp, CondicionesPagoServicio.Condiciones condicionesPago) {
        DatosEmpleado datos() {
            return new DatosEmpleado(tipoDocumento, numeroDocumento, nombres, apellidos, telefono, fechaIngreso, puestoId,
                    sedeId, usuarioId, regimenLaboral, sistemaPension, afp, cuspp, condicionesPago);
        }
    }

    record CeseSolicitud(LocalDate fecha, @NotBlank String motivo) {}

    record TurnoSolicitud(@NotBlank String nombre, @NotNull LocalTime horaInicio, @NotNull LocalTime horaFin,
                          Integer descansoMinutos, String jornada) {}

    record AsignacionSolicitud(@NotNull UUID empleadoId, @NotNull UUID turnoId, List<LocalDate> fechas,
                               LocalDate desde, LocalDate hasta, Set<DayOfWeek> diasSemana) {}

    private final PersonalServicio personal;
    private final HorariosServicio horarios;
    private final CargosServicio cargos;
    private final CondicionesPagoServicio condiciones;

    PersonalController(PersonalServicio personal, HorariosServicio horarios, CargosServicio cargos,
                       CondicionesPagoServicio condiciones) {
        this.personal = personal;
        this.horarios = horarios;
        this.cargos = cargos;
        this.condiciones = condiciones;
    }

    // ---- Puestos ----

    @GetMapping("/puestos")
    @PreAuthorize("hasAuthority('PERSONAL:VER')")
    public List<PuestoVista> puestos() {
        return personal.puestos();
    }

    @GetMapping("/puestos/{id}")
    @PreAuthorize("hasAuthority('PERSONAL:VER')")
    public PuestoVista puesto(@PathVariable UUID id) {
        return personal.consultarPuesto(id);
    }

    @PostMapping("/puestos")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('PERSONAL:EDITAR')")
    public PuestoVista crearPuesto(@Valid @RequestBody PuestoSolicitud s) {
        return personal.crearPuesto(s.nombre(), s.descripcion(), s.tipoRemuneracion(), s.montoBase(), s.vigenteDesde());
    }

    @PutMapping("/puestos/{id}")
    @PreAuthorize("hasAuthority('PERSONAL:EDITAR')")
    public PuestoVista editarPuesto(@PathVariable UUID id, @RequestBody PuestoEdicion s) {
        return personal.editarPuesto(id, s.nombre(), s.descripcion(), s.tipoRemuneracion(), s.activo());
    }

    @PostMapping("/puestos/{id}/remuneraciones")
    @PreAuthorize("hasAuthority('PERSONAL:EDITAR')")
    @Operation(summary = "Nuevo monto base con fecha de vigencia (conserva el historial)")
    public PuestoVista cambiarRemuneracion(@PathVariable UUID id, @Valid @RequestBody RemuneracionSolicitud s) {
        return personal.cambiarRemuneracion(id, s.monto(), s.vigenteDesde());
    }

    // ---- Empleados ----

    @GetMapping("/empleados")
    @PreAuthorize("hasAuthority('PERSONAL:VER')")
    public List<EmpleadoVista> empleados(@RequestParam(required = false) UUID sedeId,
                                         @RequestParam(required = false) String estado) {
        return personal.empleados(sedeId, estado);
    }

    @GetMapping("/empleados/{id}")
    @PreAuthorize("hasAuthority('PERSONAL:VER')")
    public EmpleadoVista empleado(@PathVariable UUID id) {
        return personal.consultarEmpleado(id);
    }

    @GetMapping("/empleados/{id}/adelantos")
    @PreAuthorize("hasAuthority('PERSONAL:VER')")
    @Operation(summary = "Adelantos del empleado entregados desde la caja y total pendiente de descontar")
    public CargosServicio.AdelantosEmpleado adelantos(@PathVariable UUID id) {
        return cargos.adelantos(id);
    }

    @GetMapping("/empleados/{id}/cargos")
    @PreAuthorize("hasAuthority('PERSONAL:VER')")
    @Operation(summary = "Cargos del empleado (adelantos y consumos) con sus descuentos y total pendiente")
    public CargosServicio.CargosEmpleado cargos(@PathVariable UUID id, @RequestParam(required = false) String tipo,
                                                @RequestParam(required = false) String estado) {
        return cargos.deEmpleado(id, tipo, estado);
    }

    @GetMapping("/empleados/{id}/condiciones-pago")
    @PreAuthorize("hasAuthority('PERSONAL:VER')")
    public CondicionesPagoServicio.CondicionesVista condicionesPago(@PathVariable UUID id) {
        return condiciones.consultar(id);
    }

    @PutMapping("/empleados/{id}/condiciones-pago")
    @PreAuthorize("hasAuthority('PERSONAL:EDITAR')")
    @Operation(summary = "Cambia tipo, frecuencia o inicio de pagos; con modalidad, crea una vigencia de tarifas")
    public CondicionesPagoServicio.CondicionesVista cambiarCondiciones(
            @PathVariable UUID id, @RequestBody CondicionesPagoServicio.Condiciones s) {
        return condiciones.cambiar(id, s);
    }

    @PostMapping("/empleados")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('PERSONAL:EDITAR')")
    public EmpleadoVista crearEmpleado(@Valid @RequestBody EmpleadoSolicitud s) {
        return personal.crearEmpleado(s.datos());
    }

    @PutMapping("/empleados/{id}")
    @PreAuthorize("hasAuthority('PERSONAL:EDITAR')")
    public EmpleadoVista editarEmpleado(@PathVariable UUID id, @Valid @RequestBody EmpleadoSolicitud s) {
        return personal.editarEmpleado(id, s.datos());
    }

    @PostMapping("/empleados/{id}/cese")
    @PreAuthorize("hasAuthority('PERSONAL:EDITAR')")
    @Operation(summary = "Cesa al empleado; si tiene usuario vinculado, pierde el acceso a la empresa")
    public EmpleadoVista cesar(@PathVariable UUID id, @Valid @RequestBody CeseSolicitud s) {
        return personal.cesar(id, s.fecha(), s.motivo());
    }

    // ---- Turnos y horarios ----

    @GetMapping("/turnos")
    @PreAuthorize("hasAuthority('PERSONAL:VER')")
    public List<TurnoVista> turnos() {
        return horarios.turnos();
    }

    @PostMapping("/turnos")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('PERSONAL:HORARIOS')")
    public TurnoVista crearTurno(@Valid @RequestBody TurnoSolicitud s) {
        return horarios.crearTurno(s.nombre(), s.horaInicio(), s.horaFin(), s.descansoMinutos(), s.jornada());
    }

    @PostMapping("/horarios")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('PERSONAL:HORARIOS')")
    @Operation(summary = "Asigna un turno por fechas o por patrón semanal; rechaza superposiciones")
    public List<Programado> asignar(@Valid @RequestBody AsignacionSolicitud s) {
        return horarios.asignar(new HorariosServicio.Asignacion(s.empleadoId(), s.turnoId(), s.fechas(), s.desde(),
                s.hasta(), s.diasSemana()));
    }

    @DeleteMapping("/horarios/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('PERSONAL:HORARIOS')")
    public void eliminarHorario(@PathVariable UUID id) {
        horarios.eliminar(id);
    }

    @GetMapping("/horarios")
    @PreAuthorize("hasAuthority('PERSONAL:VER')")
    public Programacion programacion(@RequestParam(required = false) UUID empleadoId,
                                     @RequestParam(required = false) UUID sedeId,
                                     @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                     @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return horarios.programacion(empleadoId, sedeId, desde, hasta);
    }
}
