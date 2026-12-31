package pe.gestion.plataforma.web;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.plataforma.inicio.InicioServicio;
import pe.gestion.plataforma.inicio.InicioServicio.CatalogoVista;
import pe.gestion.plataforma.inicio.InicioServicio.Datos;
import pe.gestion.plataforma.inicio.InicioServicio.InicioVista;

/** Inicio de la persona de la sesión: basta una sesión con empresa. */
@RestController
@RequestMapping("/api/v1/inicio")
@Tag(name = "Inicio")
class InicioController {

    private final InicioServicio servicio;

    InicioController(InicioServicio servicio) {
        this.servicio = servicio;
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
