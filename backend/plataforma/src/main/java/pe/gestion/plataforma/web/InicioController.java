package pe.gestion.plataforma.web;

import java.time.LocalDate;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.plataforma.inicio.InicioServicio;
import pe.gestion.plataforma.inicio.InicioServicio.CatalogoVista;
import pe.gestion.plataforma.inicio.InicioServicio.Datos;
import pe.gestion.plataforma.inicio.InicioServicio.InicioVista;
import pe.gestion.plataforma.inicio.TareasAgendaServicio;
import pe.gestion.plataforma.inicio.TareasAgendaServicio.AgendaVista;
import pe.gestion.plataforma.inicio.TareasAgendaServicio.TareasVista;

/** Inicio de la persona de la sesión: basta una sesión con empresa. */
@RestController
@RequestMapping("/api/v1/inicio")
@Tag(name = "Inicio")
class InicioController {

    private final InicioServicio servicio;
    private final TareasAgendaServicio tareas;

    InicioController(InicioServicio servicio, TareasAgendaServicio tareas) {
        this.servicio = servicio;
        this.tareas = tareas;
    }

    @GetMapping("/tareas")
    @Operation(summary = "Tareas de hoy según los permisos, módulos y sedes de la persona; sedeId la limita a una")
    public TareasVista tareas(@RequestParam(required = false) UUID sedeId) {
        return tareas.tareas(sedeId);
    }

    @GetMapping("/agenda")
    @Operation(summary = "Agenda de la semana, de lunes a domingo, que contiene la fecha (por defecto, hoy en Lima)")
    public AgendaVista agenda(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                              LocalDate fecha, @RequestParam(required = false) UUID sedeId) {
        return tareas.agenda(fecha, sedeId);
    }

    @GetMapping
    @Operation(summary = "Inicio propio: el guardado, el del rol principal o el original, sin lo que no se puede usar")
    public InicioVista consultar() {
        return servicio.propio();
    }

    @GetMapping("/catalogo")
    @Operation(summary = "Tarjetas y accesos que la persona puede poner en su inicio")
    public CatalogoVista catalogo() {
        return servicio.catalogo();
    }

    @PutMapping
    public InicioVista guardar(@RequestBody Datos datos) {
        return servicio.guardarPropio(datos);
    }

    @DeleteMapping
    @Operation(summary = "Borra el inicio propio y vuelve al del rol principal")
    public InicioVista volver() {
        return servicio.borrarPropio();
    }
}
