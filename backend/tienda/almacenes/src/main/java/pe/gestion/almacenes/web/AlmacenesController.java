package pe.gestion.almacenes.web;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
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
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import pe.gestion.almacenes.servicio.AlmacenesServicio;
import pe.gestion.almacenes.servicio.AlmacenesServicio.AlmacenVista;
import pe.gestion.almacenes.servicio.AlmacenesServicio.ElementoPlano;
import pe.gestion.almacenes.AlmacenesApi.Espacio;
import pe.gestion.almacenes.servicio.AlmacenesServicio.NivelVista;
import pe.gestion.almacenes.servicio.AlmacenesServicio.UbicacionVista;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;

/** Almacenes y ubicaciones (módulo ALMACENES). */
@RestController
@RequestMapping("/api/v1/almacenes")
@RequiereModulo(Modulos.ALMACENES)
@Tag(name = "Almacenes y ubicaciones")
class AlmacenesController {

    record AlmacenSolicitud(@NotBlank @Size(max = 30) String codigo, @NotBlank @Size(max = 120) String nombre,
                            @NotBlank String tipo, UUID sedeId, @Size(max = 300) String direccion) {}

    record EstadoSolicitud(@NotNull Boolean activo) {}

    record NivelesSolicitud(@NotEmpty List<String> niveles) {}

    record UbicacionSolicitud(UUID padreId, Integer nivel, @NotBlank @Size(max = 30) String codigo,
                              @NotBlank @Size(max = 120) String nombre, Espacio espacio) {}

    /** {@code padreId}, {@code codigo} y {@code nivel} no se pueden cambiar: si vienen, deben ser los actuales. */
    record UbicacionEdicion(@NotBlank @Size(max = 120) String nombre, Espacio espacio, UUID padreId, String codigo,
                            Integer nivel) {}

    record MedidasSolicitud(BigDecimal ancho, BigDecimal alto, BigDecimal profundidad) {}

    record PlanoSolicitud(List<ElementoPlano> ubicaciones) {}

    private final AlmacenesServicio servicio;

    AlmacenesController(AlmacenesServicio servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('ALMACENES:VER')")
    @Operation(summary = "Almacenes de las sedes del usuario; con sedeId, solo los de esa sede (403 si no tiene acceso)")
    public List<AlmacenVista> listar(@RequestParam(required = false) UUID sedeId) {
        return servicio.listar(sedeId);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('ALMACENES:VER')")
    public AlmacenVista consultar(@PathVariable UUID id) {
        return servicio.consultar(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('ALMACENES:EDITAR')")
    public AlmacenVista crear(@Valid @RequestBody AlmacenSolicitud s) {
        return servicio.crear(s.codigo(), s.nombre(), s.tipo(), s.sedeId(), s.direccion());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('ALMACENES:EDITAR')")
    public AlmacenVista actualizar(@PathVariable UUID id, @Valid @RequestBody AlmacenSolicitud s) {
        return servicio.actualizar(id, s.nombre(), s.tipo(), s.sedeId(), s.direccion());
    }

    @PutMapping("/{id}/medidas")
    @PreAuthorize("hasAuthority('ALMACENES:EDITAR')")
    @Operation(summary = "Medidas del almacén en metros (ancho x, alto y, profundidad z), las tres obligatorias")
    public AlmacenVista definirMedidas(@PathVariable UUID id, @RequestBody MedidasSolicitud s) {
        return servicio.definirMedidas(id, s.ancho(), s.alto(), s.profundidad());
    }

    @DeleteMapping("/{id}/medidas")
    @PreAuthorize("hasAuthority('ALMACENES:EDITAR')")
    @Operation(summary = "Quita las medidas del almacén")
    public AlmacenVista quitarMedidas(@PathVariable UUID id) {
        return servicio.quitarMedidas(id);
    }

    @PutMapping("/{id}/plano")
    @PreAuthorize("hasAuthority('ALMACENES:EDITAR')")
    @Operation(summary = "Guarda el espacio (posición relativa al padre, medidas y giro) de hasta 500 ubicaciones; se aplica completo o no se aplica")
    public List<UbicacionVista> guardarPlano(@PathVariable UUID id, @RequestBody PlanoSolicitud s) {
        return servicio.guardarPlano(id, s.ubicaciones());
    }

    @PatchMapping("/{id}/estado")
    @PreAuthorize("hasAuthority('ALMACENES:EDITAR')")
    public AlmacenVista cambiarEstado(@PathVariable UUID id, @Valid @RequestBody EstadoSolicitud s) {
        return servicio.cambiarEstado(id, s.activo());
    }

    @GetMapping("/niveles")
    @PreAuthorize("hasAuthority('ALMACENES:VER')")
    public List<NivelVista> niveles() {
        return servicio.niveles();
    }

    @PutMapping("/niveles")
    @PreAuthorize("hasAuthority('ALMACENES:EDITAR')")
    public List<NivelVista> definirNiveles(@Valid @RequestBody NivelesSolicitud s) {
        return servicio.definirNiveles(s.niveles());
    }

    @GetMapping("/{id}/ubicaciones")
    @PreAuthorize("hasAuthority('ALMACENES:VER')")
    public List<UbicacionVista> ubicaciones(@PathVariable UUID id) {
        return servicio.ubicacionesDe(id);
    }

    @GetMapping("/{almacenId}/ubicaciones/{ubicacionId}")
    @PreAuthorize("hasAuthority('ALMACENES:VER')")
    public UbicacionVista ubicacion(@PathVariable("almacenId") UUID id, @PathVariable UUID ubicacionId) {
        return servicio.ubicacion(id, ubicacionId);
    }

    @PostMapping("/{id}/ubicaciones")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('ALMACENES:EDITAR')")
    public UbicacionVista crearUbicacion(@PathVariable UUID id, @Valid @RequestBody UbicacionSolicitud s) {
        return servicio.crearUbicacion(id, s.padreId(), s.nivel(), s.codigo(), s.nombre(), s.espacio());
    }

    @PutMapping("/{almacenId}/ubicaciones/{ubicacionId}")
    @PreAuthorize("hasAuthority('ALMACENES:EDITAR')")
    @Operation(summary = "Cambia el nombre y el espacio de una ubicación; el código, el nivel y el padre no cambian")
    public UbicacionVista editarUbicacion(@PathVariable("almacenId") UUID id, @PathVariable UUID ubicacionId,
                                          @Valid @RequestBody UbicacionEdicion s) {
        return servicio.editarUbicacion(id, ubicacionId, s.nombre(), s.espacio(), s.padreId(), s.codigo(), s.nivel());
    }

    @PatchMapping("/{almacenId}/ubicaciones/{ubicacionId}/estado")
    @PreAuthorize("hasAuthority('ALMACENES:EDITAR')")
    public UbicacionVista cambiarEstadoUbicacion(@PathVariable("almacenId") UUID id, @PathVariable UUID ubicacionId,
                                                 @Valid @RequestBody EstadoSolicitud s) {
        return servicio.cambiarEstadoUbicacion(id, ubicacionId, s.activo());
    }
}
