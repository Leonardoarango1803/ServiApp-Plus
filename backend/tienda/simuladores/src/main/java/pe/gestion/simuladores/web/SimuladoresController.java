package pe.gestion.simuladores.web;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.simuladores.servicio.ConfiguracionSimuladores;
import pe.gestion.simuladores.servicio.ConfiguracionSimuladores.Configuracion;
import pe.gestion.simuladores.servicio.SimulacionServicio;
import pe.gestion.simuladores.servicio.SimulacionServicio.PrecioSolicitud;
import pe.gestion.simuladores.servicio.SimulacionServicio.PromocionSolicitud;
import pe.gestion.simuladores.servicio.SimulacionServicio.SimulacionPrecio;
import pe.gestion.simuladores.servicio.SimulacionServicio.SimulacionPromocion;

/** Configuración y simulaciones de promociones y de precios. */
@RestController
@RequestMapping("/api/v1/simuladores")
@RequiereModulo(Modulos.SIMULADORES)
@Tag(name = "Simuladores")
class SimuladoresController {

    private final ConfiguracionSimuladores configuracion;
    private final SimulacionServicio simulacion;

    SimuladoresController(ConfiguracionSimuladores configuracion, SimulacionServicio simulacion) {
        this.configuracion = configuracion;
        this.simulacion = simulacion;
    }

    @GetMapping("/configuracion")
    @PreAuthorize("hasAuthority('SIMULADORES:SIMULAR')")
    @Operation(summary = "Estimación del aumento (MANUAL o HISTORIAL) y días del período base")
    public Configuracion configuracion() {
        return configuracion.consultar();
    }

    @PutMapping("/configuracion")
    @PreAuthorize("hasAuthority('SIMULADORES:SIMULAR')")
    @Operation(summary = "Cambia la estimación o los días del período base")
    public Configuracion actualizar(@RequestBody Configuracion datos) {
        return configuracion.actualizar(datos);
    }

    @PostMapping("/simulacion-promocion")
    @PreAuthorize("hasAuthority('SIMULADORES:SIMULAR')")
    @Operation(summary = "Simula una promoción con las ventas del período base")
    public SimulacionPromocion promocion(@RequestBody PromocionSolicitud solicitud) {
        return simulacion.promocion(solicitud);
    }

    @PostMapping("/simulacion-campana")
    @PreAuthorize("hasAuthority('SIMULADORES:SIMULAR')")
    @Operation(summary = "Simula una campaña: sus promociones activas a la vez, en sus canales")
    public SimulacionServicio.SimulacionCampana campana(@RequestBody SimulacionServicio.CampanaSolicitud solicitud) {
        return simulacion.campana(solicitud);
    }

    @PostMapping("/simulacion-precio")
    @PreAuthorize("hasAuthority('SIMULADORES:SIMULAR')")
    @Operation(summary = "Simula un precio nuevo o un porcentaje para productos o una categoría")
    public SimulacionPrecio precio(@RequestBody PrecioSolicitud solicitud) {
        return simulacion.precio(solicitud);
    }
}
