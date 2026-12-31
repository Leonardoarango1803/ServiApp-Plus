package pe.gestion.caja.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import pe.gestion.caja.servicio.CajasServicio;
import pe.gestion.caja.servicio.CajasServicio.CajaVista;
import pe.gestion.caja.servicio.ConfiguracionCaja;
import pe.gestion.caja.servicio.SesionesServicio;
import pe.gestion.caja.servicio.SesionesServicio.ConteoVista;
import pe.gestion.caja.servicio.SesionesServicio.MovimientoVista;
import pe.gestion.caja.servicio.SesionesServicio.SesionVista;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;

/** Cajas, sesiones, movimientos y cierre (módulo CAJA). */
@RestController
@RequestMapping("/api/v1/cajas")
@RequiereModulo(Modulos.CAJA)
@Tag(name = "Caja")
class CajaController {

    record CajaSolicitud(UUID sedeId, @NotBlank String codigo, @NotBlank String nombre) {}

    record CajaEdicion(String nombre, Boolean activo) {}

    record ConfiguracionSolicitud(UUID sedeId, String modoCaja, Boolean cajaObligatoria, BigDecimal toleranciaCaja) {}

    record AperturaSolicitud(@NotNull UUID cajaId, @NotNull BigDecimal fondoInicial) {}

    private final CajasServicio cajas;
    private final SesionesServicio sesiones;
    private final ConfiguracionCaja configuracion;

    CajaController(CajasServicio cajas, SesionesServicio sesiones, ConfiguracionCaja configuracion) {
        this.cajas = cajas;
        this.sesiones = sesiones;
        this.configuracion = configuracion;
    }

    // ---- Cajas y configuración ----

    @GetMapping
    @PreAuthorize("hasAuthority('CAJA:VER')")
    @Operation(summary = "Cajas de la sede con su sesión abierta y el fondo propuesto para la siguiente apertura")
    public List<CajaVista> listar(@RequestParam(required = false) UUID sedeId) {
        return cajas.listar(sedeId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CAJA:CONFIGURAR')")
    public CajaVista crear(@Valid @RequestBody CajaSolicitud s) {
        return cajas.crear(s.sedeId(), s.codigo(), s.nombre());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('CAJA:CONFIGURAR')")
    public CajaVista editar(@PathVariable UUID id, @RequestBody CajaEdicion s) {
        return cajas.editar(id, s.nombre(), s.activo());
    }

    @GetMapping("/configuracion")
    @PreAuthorize("hasAuthority('CAJA:VER')")
    public ConfiguracionCaja.Configuracion configuracion(@RequestParam(required = false) UUID sedeId) {
        return configuracion.consultar(sedeId);
    }

    @PutMapping("/configuracion")
    @PreAuthorize("hasAuthority('CAJA:CONFIGURAR')")
    @Operation(summary = "Modo de caja (POR_USUARIO o COMPARTIDA), caja obligatoria y tolerancia, de la empresa o de una sede")
    public ConfiguracionCaja.Configuracion configurar(@RequestBody ConfiguracionSolicitud s) {
        return configuracion.establecer(s.sedeId(), s.modoCaja(), s.cajaObligatoria(), s.toleranciaCaja());
    }

    // ---- Sesiones ----

    @PostMapping("/sesiones")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CAJA:OPERAR')")
    @Operation(summary = "Abre una sesión declarando el fondo; se propone el monto que quedó en el último cierre")
    public SesionVista abrir(@Valid @RequestBody AperturaSolicitud s) {
        return sesiones.abrir(new SesionesServicio.AperturaDatos(s.cajaId(), s.fondoInicial()));
    }

    @GetMapping("/sesiones")
    @PreAuthorize("hasAuthority('CAJA:VER')")
    @Operation(summary = "Sesiones por filtros; sin CAJA:SUPERVISAR solo las propias")
    public List<SesionVista> buscar(@RequestParam(required = false) UUID sedeId,
                                    @RequestParam(required = false) UUID cajaId,
                                    @RequestParam(required = false) UUID usuarioId,
                                    @RequestParam(required = false) String estado,
                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return sesiones.buscar(sedeId, cajaId, usuarioId, estado, desde, hasta);
    }

    @GetMapping("/sesiones/actual")
    @PreAuthorize("hasAuthority('CAJA:VER')")
    public ResponseEntity<SesionVista> actual(@RequestParam(required = false) UUID sedeId) {
        return sesiones.actual(sedeId).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/sesiones/{id}")
    @PreAuthorize("hasAuthority('CAJA:VER')")
    public SesionVista sesion(@PathVariable UUID id) {
        return sesiones.consultar(id);
    }

    @PostMapping("/sesiones/{id}/movimientos")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CAJA:OPERAR')")
    @Operation(summary = "Ingreso o egreso manual de efectivo con categoría; los adelantos requieren el empleado")
    public MovimientoVista movimiento(@PathVariable UUID id, @RequestBody SesionesServicio.MovimientoDatos s) {
        return sesiones.registrarMovimiento(id, s);
    }

    @PostMapping("/sesiones/{id}/separaciones")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CAJA:OPERAR')")
    @Operation(summary = "Separa efectivo hacia el fondo de guardado, opcionalmente a un apartado")
    public MovimientoVista separar(@PathVariable UUID id, @RequestBody SesionesServicio.SeparacionDatos s) {
        return sesiones.separar(id, s);
    }

    @PostMapping("/sesiones/{id}/conteos")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CAJA:OPERAR')")
    @Operation(summary = "Guarda el efectivo contado y responde cuánto debía haber; un conteo no se edita ni se borra")
    public ConteoVista contar(@PathVariable UUID id, @RequestBody SesionesServicio.ConteoDatos s) {
        return sesiones.contar(id, s);
    }

    @PostMapping("/sesiones/{id}/cierre")
    @PreAuthorize("hasAuthority('CAJA:OPERAR')")
    @Operation(summary = "Cierra con arqueo (DETALLADO/AMBOS) o con cálculo de ventas en efectivo (REPORTE_DIARIO), "
            + "guardado y monto que queda. Sin CAJA:SUPERVISAR, el arqueo exige antes un conteo del mismo monto")
    public SesionVista cerrar(@PathVariable UUID id, @RequestBody SesionesServicio.CierreDatos s) {
        return sesiones.cerrar(id, s);
    }
}
