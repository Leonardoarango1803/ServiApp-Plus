package pe.gestion.precios.web;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PatchMapping;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.precios.promociones.PromocionesServicio;
import pe.gestion.precios.promociones.ReportePromocionesServicio;
import pe.gestion.precios.PreciosApi.PromocionDatos;
import pe.gestion.precios.promociones.PromocionesServicio.PromocionVista;
import pe.gestion.compartido.error.ErrorNegocio;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.Valid;

/** Promociones con vigencia: descuento, NxM y precio por cantidad. */
@RestController
@RequestMapping("/api/v1/promociones")
@RequiereModulo(Modulos.PRECIOS)
@Tag(name = "Promociones")
class PromocionesController {

    private final PromocionesServicio promociones;
    private final ReportePromocionesServicio reporte;

    PromocionesController(PromocionesServicio promociones, ReportePromocionesServicio reporte) {
        this.promociones = promociones;
        this.reporte = reporte;
    }

    @GetMapping("/uso")
    @PreAuthorize("hasAuthority('PRECIOS:VER')")
    @Operation(summary = "Líneas, unidades y descuento por promoción, y usos y descuento por cupón, sin ventas anuladas")
    public ReportePromocionesServicio.Reporte reporte(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) UUID sedeId) {
        return reporte.reporte(desde, hasta, sedeId);
    }

    @GetMapping
    @PreAuthorize("hasAuthority('PRECIOS:VER')")
    @Operation(summary = "Promociones, filtrables por estado (ACTIVA, PAUSADA) y por vigentes hoy")
    public List<PromocionVista> listar(@RequestParam(required = false) String estado,
                                       @RequestParam(required = false) Boolean vigentes) {
        return promociones.listar(estado, vigentes);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('PRECIOS:VER')")
    public PromocionVista consultar(@PathVariable UUID id) {
        return promociones.consultar(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('PRECIOS:PROMOCIONES')")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Registra una promoción DESCUENTO, NXM o PRECIO_CANTIDAD")
    public PromocionVista crear(@RequestBody PromocionDatos datos) {
        return promociones.crear(datos);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('PRECIOS:PROMOCIONES')")
    @Operation(summary = "Edita una promoción; con usos, solo el nombre o adelantar el fin")
    public PromocionVista actualizar(@PathVariable UUID id, @RequestBody PromocionDatos datos) {
        return promociones.actualizar(id, datos);
    }

    record EstadoSolicitud(@NotBlank String estado) {}

    @PatchMapping("/{id}/estado")
    @PreAuthorize("hasAuthority('PRECIOS:PROMOCIONES')")
    @Operation(summary = "Pausa (PAUSADA) o reanuda (ACTIVA) una promoción")
    public PromocionVista estado(@PathVariable UUID id, @Valid @RequestBody EstadoSolicitud s) {
        return switch (s.estado().trim().toUpperCase()) {
            case "PAUSADA" -> promociones.pausar(id);
            case "ACTIVA" -> promociones.reanudar(id);
            default -> throw ErrorNegocio.validacion("estado", "El estado es PAUSADA o ACTIVA");
        };
    }
}
