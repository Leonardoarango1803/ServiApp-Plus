package pe.gestion.notificaciones.web;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.notificaciones.avisos.AvisosServicio.AvisoVista;
import pe.gestion.notificaciones.envios.CanalEnvio;
import pe.gestion.notificaciones.envios.CanalEnvio.Destino;
import pe.gestion.notificaciones.envios.CanalEnvio.Resumen;
import pe.gestion.notificaciones.envios.ResumenesServicio;
import pe.gestion.notificaciones.envios.ResumenesServicio.Procesamiento;

/** Canales de la plataforma para los resúmenes: estado sin credenciales, mensaje de prueba y procesamiento manual. */
@RestController
@RequestMapping("/api/v1/plataforma/notificaciones")
@PreAuthorize("hasAuthority('PLATAFORMA:ADMIN')")
@Tag(name = "Plataforma (operadores)")
class NotificacionesPlataformaController {

    private static final Pattern CORREO = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern TELEFONO = Pattern.compile("^\\+519\\d{8}$");

    record CanalVista(String canal, boolean configurado, String origen) {}

    record Prueba(String canal, String destino) {}

    private final ObjectProvider<CanalEnvio> canales;
    private final ResumenesServicio resumenes;

    NotificacionesPlataformaController(ObjectProvider<CanalEnvio> canales, ResumenesServicio resumenes) {
        this.canales = canales;
        this.resumenes = resumenes;
    }

    @GetMapping("/canales")
    @Operation(summary = "Canales de envío: si están configurados y su origen enmascarado, sin credenciales")
    public List<CanalVista> canales() {
        return canales.orderedStream().map(c -> new CanalVista(c.canal(), c.configurado(),
                c.configurado() ? c.origen() : null)).toList();
    }

    @PostMapping("/envio-prueba")
    @Operation(summary = "Envía un mensaje de prueba por un canal a un correo o teléfono +51")
    public Map<String, Object> prueba(@RequestBody Prueba p) {
        String nombre = p == null || p.canal() == null ? "" : p.canal().trim().toUpperCase();
        CanalEnvio canal = canales.orderedStream().filter(c -> c.canal().equals(nombre)).findFirst()
                .orElseThrow(() -> ErrorNegocio.validacion("canal", "El canal es CORREO o WHATSAPP"));
        String destino = p.destino() == null ? "" : p.destino().trim();
        Pattern formato = CanalEnvio.CORREO.equals(nombre) ? CORREO : TELEFONO;
        if (!formato.matcher(destino).matches()) {
            throw ErrorNegocio.validacion("destino", CanalEnvio.CORREO.equals(nombre)
                    ? "Indique un correo válido" : "Indique un teléfono +51 de 9 dígitos que empiece en 9");
        }
        if (!canal.configurado()) {
            throw ErrorNegocio.regla("CANAL_NO_CONFIGURADO", "El canal " + nombre + " no está configurado");
        }
        var hoy = Fechas.hoy();
        AvisoVista ejemplo = new AvisoVista(UUID.randomUUID(), "PRUEBA", "Mensaje de prueba", null, null, hoy,
                false, 0, false);
        try {
            canal.enviar(new Destino("Operador", destino), new Resumen("Prueba de la plataforma", hoy, List.of(ejemplo)));
        } catch (RuntimeException e) {
            throw ErrorNegocio.noDisponible("ENVIO_FALLIDO", "No se pudo enviar: " + e.getMessage());
        }
        return Map.of("canal", nombre, "enviado", true);
    }

    @PostMapping("/procesamiento")
    @Operation(summary = "Procesa ahora los resúmenes de todas las empresas activas o de una")
    public Procesamiento procesar(@RequestParam(required = false) UUID empresaId,
                                  @RequestParam(required = false)
                                  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime momento) {
        LocalDateTime ahora = momento == null ? LocalDateTime.now(Fechas.ZONA) : momento;
        return empresaId == null ? resumenes.procesar(ahora) : resumenes.procesar(ahora, List.of(empresaId));
    }
}
