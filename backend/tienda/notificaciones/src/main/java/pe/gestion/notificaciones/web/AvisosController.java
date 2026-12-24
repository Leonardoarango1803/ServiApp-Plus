package pe.gestion.notificaciones.web;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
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

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.notificaciones.avisos.AvisosServicio;
import pe.gestion.notificaciones.avisos.AvisosServicio.Bandeja;
import pe.gestion.notificaciones.avisos.AvisosServicio.Lectura;
import pe.gestion.notificaciones.avisos.ConfiguracionAvisos;
import pe.gestion.notificaciones.avisos.ConfiguracionAvisos.Configuracion;
import pe.gestion.notificaciones.envios.EnviosServicio;
import pe.gestion.notificaciones.envios.EnviosServicio.EnvioVista;
import pe.gestion.notificaciones.envios.PreferenciasServicio;
import pe.gestion.notificaciones.envios.PreferenciasServicio.PreferenciasDatos;
import pe.gestion.notificaciones.envios.PreferenciasServicio.PreferenciasVista;

/** Bandeja de avisos de vencimientos del usuario y configuración de los avisos de la empresa. */
@RestController
@RequestMapping("/api/v1/avisos")
@RequiereModulo(Modulos.NOTIFICACIONES)
@Tag(name = "Avisos")
class AvisosController {

    private final AvisosServicio avisos;
    private final ConfiguracionAvisos configuracion;
    private final PreferenciasServicio preferencias;
    private final EnviosServicio envios;

    AvisosController(AvisosServicio avisos, ConfiguracionAvisos configuracion, PreferenciasServicio preferencias,
                     EnviosServicio envios) {
        this.avisos = avisos;
        this.configuracion = configuracion;
        this.preferencias = preferencias;
        this.envios = envios;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('NOTIFICACIONES:VER')")
    @Operation(summary = "Bandeja: avisos visibles con lo vencido primero, no leídos y montos por fuente")
    public Bandeja bandeja(@RequestParam(required = false) String fuente) {
        return avisos.bandeja(UsuarioActual.requerido(), UsuarioActual.permisos(), fuente);
    }

    @GetMapping("/cantidad-no-leidos")
    @PreAuthorize("hasAuthority('NOTIFICACIONES:VER')")
    @Operation(summary = "Número de avisos no leídos del usuario")
    public Map<String, Integer> noLeidos() {
        return Map.of("noLeidos", avisos.noLeidos(UsuarioActual.requerido(), UsuarioActual.permisos()));
    }

    @PostMapping("/lectura")
    @PreAuthorize("hasAuthority('NOTIFICACIONES:VER')")
    @Operation(summary = "Marca como leídos los avisos indicados o todos")
    public Map<String, Integer> leer(@RequestBody Lectura lectura) {
        return Map.of("marcados", avisos.marcarLeidos(UsuarioActual.requerido(), UsuarioActual.permisos(), lectura));
    }

    @PostMapping("/{id}/descarte")
    @PreAuthorize("hasAuthority('NOTIFICACIONES:VER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Descarta un aviso para el usuario")
    public void descartar(@PathVariable UUID id) {
        avisos.descartar(UsuarioActual.requerido(), UsuarioActual.permisos(), id);
    }

    @GetMapping("/configuracion")
    @PreAuthorize("hasAuthority('NOTIFICACIONES:GESTIONAR')")
    @Operation(summary = "Hora del resumen diario y días de anticipación por fuente")
    public Configuracion configuracion() {
        return configuracion.consultar();
    }

    @PutMapping("/configuracion")
    @PreAuthorize("hasAuthority('NOTIFICACIONES:GESTIONAR')")
    @Operation(summary = "Cambia la hora del resumen (HH:mm) y la anticipación por fuente (0 a 30 días)")
    public Configuracion actualizar(@RequestBody Configuracion c) {
        return configuracion.actualizar(c);
    }

    @GetMapping("/preferencias")
    @PreAuthorize("hasAuthority('NOTIFICACIONES:VER')")
    @Operation(summary = "Canales del resumen diario del usuario")
    public PreferenciasVista preferencias() {
        return preferencias.consultar(UsuarioActual.requerido());
    }

    @PutMapping("/preferencias")
    @PreAuthorize("hasAuthority('NOTIFICACIONES:VER')")
    @Operation(summary = "Activa o desactiva el correo y WhatsApp (+51 9XXXXXXXX y acepto = true)")
    public PreferenciasVista actualizarPreferencias(@RequestBody PreferenciasDatos datos) {
        return preferencias.actualizar(UsuarioActual.requerido(), datos);
    }

    @GetMapping("/envios")
    @PreAuthorize("hasAuthority('NOTIFICACIONES:VER')")
    @Operation(summary = "Resúmenes enviados: los propios, o los de la empresa con NOTIFICACIONES:GESTIONAR")
    public List<EnvioVista> envios(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        boolean todos = UsuarioActual.permisos().contains("NOTIFICACIONES:GESTIONAR");
        return envios.listar(UsuarioActual.requerido(), todos, desde, hasta);
    }
}
