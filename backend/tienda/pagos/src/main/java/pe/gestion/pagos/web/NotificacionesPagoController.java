package pe.gestion.pagos.web;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.pagos.servicio.NotificacionesServicio;

/**
 * Notificaciones de las pasarelas. La empresa sale del token de la dirección (lo resuelve el filtro de contexto).
 * Responde 200 enseguida si la firma es válida, 401 {@code FIRMA_INVALIDA} si no.
 */
@RestController
@RequestMapping("/api/v1/publico/pagos/notificaciones")
@Tag(name = "Pagos en línea (público)")
class NotificacionesPagoController {

    private final NotificacionesServicio notificaciones;

    NotificacionesPagoController(NotificacionesServicio notificaciones) {
        this.notificaciones = notificaciones;
    }

    @PostMapping("/{token}")
    @Operation(summary = "Recibe la notificación firmada de un cobro; el estado se consulta a la pasarela")
    public Map<String, String> recibir(@PathVariable String token, @RequestHeader HttpHeaders cabeceras,
                                       @RequestBody(required = false) String cuerpo) {
        Map<String, String> planas = new LinkedHashMap<>();
        cabeceras.forEach((k, v) -> planas.put(k, v.isEmpty() ? "" : v.get(0)));
        notificaciones.recibir(token, planas, cuerpo);
        return Map.of("recibido", "true");
    }
}
