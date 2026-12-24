package pe.gestion.personal.web;

import java.time.LocalDate;
import java.util.List;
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
import jakarta.validation.constraints.NotNull;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.personal.servicio.AsistenciaServicio;
import pe.gestion.personal.servicio.AsistenciaServicio.Alerta;
import pe.gestion.personal.servicio.AsistenciaServicio.Grilla;
import pe.gestion.personal.servicio.AsistenciaServicio.Marca;
import pe.gestion.personal.servicio.AsistenciaServicio.MarcaVista;
import pe.gestion.personal.servicio.AsistenciaServicio.Propuesta;
import pe.gestion.personal.servicio.AsistenciaServicio.PropuestaResultado;

/** Asistencia diaria del personal: marcas, propuesta desde horarios, grilla y alertas (módulo PERSONAL). */
@RestController
@RequestMapping("/api/v1/asistencia")
@RequiereModulo(Modulos.PERSONAL)
@Tag(name = "Asistencia")
class AsistenciaController {

    record AtencionSolicitud(@NotNull UUID empleadoId, @NotNull LocalDate desde, String nota) {}

    private final AsistenciaServicio asistencia;

    AsistenciaController(AsistenciaServicio asistencia) {
        this.asistencia = asistencia;
    }

    @PutMapping("/empleados/{empleadoId}/dias/{fecha}")
    @PreAuthorize("hasAuthority('PERSONAL:ASISTENCIA')")
    @Operation(summary = "Registra o reemplaza la marca del día: COMPLETO, MEDIO_DIA, DESCANSO o falta")
    public MarcaVista marcar(@PathVariable UUID empleadoId,
                             @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
                             @RequestBody Marca m) {
        return asistencia.marcar(empleadoId, fecha, m);
    }

    @DeleteMapping("/empleados/{empleadoId}/dias/{fecha}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('PERSONAL:ASISTENCIA')")
    public void eliminar(@PathVariable UUID empleadoId,
                         @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {
        asistencia.eliminar(empleadoId, fecha);
    }

    @PostMapping("/propuesta")
    @PreAuthorize("hasAuthority('PERSONAL:ASISTENCIA')")
    @Operation(summary = "Propone marcas desde los horarios para los días sin marca, sin reemplazar las existentes")
    public PropuestaResultado proponer(@RequestBody Propuesta p) {
        return asistencia.proponer(p);
    }

    @GetMapping("/grilla")
    @PreAuthorize("hasAuthority('PERSONAL:VER')")
    public Grilla grilla(@RequestParam(required = false) UUID sedeId,
                         @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                         @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return asistencia.grilla(sedeId, desde, hasta);
    }

    @GetMapping("/alertas")
    @PreAuthorize("hasAuthority('PERSONAL:VER')")
    public List<Alerta> alertas(@RequestParam(required = false) UUID sedeId) {
        return asistencia.alertas(sedeId);
    }

    @PostMapping("/alertas/atencion")
    @PreAuthorize("hasAuthority('PERSONAL:ASISTENCIA')")
    public Alerta atender(@Valid @RequestBody AtencionSolicitud s) {
        return asistencia.atender(s.empleadoId(), s.desde(), s.nota());
    }
}
