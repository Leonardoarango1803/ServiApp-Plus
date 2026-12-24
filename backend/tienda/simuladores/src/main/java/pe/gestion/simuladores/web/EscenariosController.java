package pe.gestion.simuladores.web;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.compartido.exportacion.Exportacion;
import pe.gestion.simuladores.servicio.EscenariosServicio;
import pe.gestion.simuladores.servicio.EscenariosServicio.Comparacion;
import pe.gestion.simuladores.servicio.EscenariosServicio.CrearPromocion;
import pe.gestion.simuladores.servicio.EscenariosServicio.EscenarioResumen;
import pe.gestion.simuladores.servicio.EscenariosServicio.EscenarioVista;
import pe.gestion.simuladores.servicio.EscenariosServicio.Guardar;

/** Escenarios de simulación guardados, su promoción y su comparación con lo real. */
@RestController
@RequestMapping("/api/v1/simuladores/escenarios")
@RequiereModulo(Modulos.SIMULADORES)
@Tag(name = "Simuladores")
class EscenariosController {

    private final EscenariosServicio escenarios;

    EscenariosController(EscenariosServicio escenarios) {
        this.escenarios = escenarios;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('SIMULADORES:VER')")
    @Operation(summary = "Escenarios guardados, del más reciente al más antiguo")
    public List<EscenarioResumen> listar() {
        return escenarios.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('SIMULADORES:SIMULAR')")
    @Operation(summary = "Guarda una simulación (PROMOCION o PRECIO), recalculada en el servidor")
    public EscenarioVista guardar(@RequestBody Guardar datos) {
        return escenarios.guardar(datos);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('SIMULADORES:VER')")
    @Operation(summary = "Escenario con su resultado congelado; con formato=csv|xlsx descarga el archivo")
    public ResponseEntity<?> consultar(@PathVariable UUID id, @RequestParam(required = false) String formato) {
        String f = Exportacion.formato(formato);
        if (f == null) return ResponseEntity.ok(escenarios.consultar(id));
        return Exportacion.descarga(escenarios.tablaEscenario(id), f, "escenario-" + id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('SIMULADORES:SIMULAR')")
    @Operation(summary = "Elimina un escenario")
    public void eliminar(@PathVariable UUID id) {
        escenarios.eliminar(id);
    }

    @PostMapping("/{id}/promocion")
    @PreAuthorize("hasAuthority('SIMULADORES:SIMULAR')")
    @Operation(summary = "Crea la promoción real del escenario (también requiere PRECIOS:PROMOCIONES)")
    public EscenarioVista crearPromocion(@PathVariable UUID id, @RequestBody(required = false) CrearPromocion datos) {
        return escenarios.crearPromocion(id, datos);
    }

    @GetMapping("/{id}/comparacion")
    @PreAuthorize("hasAuthority('SIMULADORES:VER')")
    @Operation(summary = "Compara lo estimado con lo vendido; con formato=csv|xlsx descarga el archivo")
    public ResponseEntity<?> comparacion(@PathVariable UUID id, @RequestParam(required = false) String formato) {
        String f = Exportacion.formato(formato);
        Comparacion c = escenarios.comparar(id);
        if (f == null) return ResponseEntity.ok(c);
        return Exportacion.descarga(EscenariosServicio.tablaComparacion(escenarios.nombre(id), c), f,
                "comparacion-" + id);
    }
}
