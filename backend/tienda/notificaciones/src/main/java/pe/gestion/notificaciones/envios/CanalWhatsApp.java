package pe.gestion.notificaciones.envios;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import pe.gestion.notificaciones.avisos.AvisosServicio.AvisoVista;

/**
 * Resumen por WhatsApp con una plantilla aprobada por Meta: empresa, número de vencidos, número por vencer y hasta tres
 * títulos, sin montos. El envío HTTP lo hace {@link ClienteWhatsApp}.
 */
@Component
@Order(2)
public class CanalWhatsApp implements CanalEnvio {

    static final int MAXIMO_TITULOS = 3;

    private final ClienteWhatsApp cliente;

    CanalWhatsApp(ClienteWhatsApp cliente) {
        this.cliente = cliente;
    }

    @Override public String canal() { return WHATSAPP; }
    @Override public boolean configurado() { return cliente.configurado(); }
    @Override public String origen() { return Enmascarado.telefono(cliente.numero()); }

    /** Parámetros del cuerpo de la plantilla, en orden. Meta no acepta saltos de línea ni tabulaciones. */
    public static List<String> parametros(Resumen r) {
        String titulos = r.avisos().stream().limit(MAXIMO_TITULOS).map(AvisoVista::titulo)
                .map(CanalWhatsApp::limpio).collect(Collectors.joining(" · "));
        if (titulos.isEmpty()) titulos = "-";
        return List.of(limpio(r.empresa()), String.valueOf(r.vencidos()), String.valueOf(r.porVencer()), titulos);
    }

    private static String limpio(String s) {
        return s == null ? "" : s.replaceAll("[\\r\\n\\t]+", " ").replaceAll(" {4,}", "   ").trim();
    }

    @Override
    public void enviar(Destino destino, Resumen resumen) {
        cliente.enviarPlantilla(destino.direccion(), parametros(resumen));
    }

    /** Cuerpo JSON del mensaje de plantilla de la API de WhatsApp Cloud. */
    public static Map<String, Object> cuerpo(String telefono, String plantilla, List<String> parametros) {
        return Map.of(
                "messaging_product", "whatsapp",
                "to", telefono.replace("+", ""),
                "type", "template",
                "template", Map.of(
                        "name", plantilla,
                        "language", Map.of("code", "es"),
                        "components", List.of(Map.of(
                                "type", "body",
                                "parameters", parametros.stream()
                                        .map(p -> Map.of("type", "text", "text", limpiar(p))).toList()))));
    }

    /**
     * WhatsApp rechaza parámetros de plantilla con saltos de línea, tabulaciones o más de cuatro espacios seguidos: los
     * caracteres de control, los separadores Unicode (U+2028, U+2029, NEL, espacios anchos) y los controles de dirección
     * del texto, y los espacios seguidos, pasan a un solo espacio (cambio proteger-reversion-chat-y-avisos).
     */
    static String limpiar(String p) {
        return p == null ? "" : p.replaceAll("[\\p{Cc}\\p{Z}\\s\\u202A-\\u202E\\u2066-\\u2069]+", " ").trim();
    }
}
