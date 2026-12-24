package pe.gestion.pagos.pasarelas;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Una pasarela de pago con checkout alojado: la plataforma nunca ve datos de tarjeta. Agregar una pasarela real es
 * escribir un bean que implemente esta interfaz y registrar su código en el catálogo de la plataforma. Las fallas de
 * comunicación se informan con {@link PasarelaNoDisponible}.
 */
public interface PasarelaPago {

    /** Código del catálogo de la plataforma, por ejemplo SIMULADA. */
    String codigo();

    /** Nombres de las credenciales que pide la pasarela, en el orden en que se muestran. */
    List<String> credenciales();

    /** Si la pasarela devuelve el dinero por su API; si no, los reembolsos se registran como manuales. */
    boolean admiteReembolsos();

    /** Vacío si las credenciales son válidas; si no, el mensaje de la pasarela. */
    Optional<String> verificarCredenciales(Map<String, String> credenciales);

    record SolicitudCobro(UUID cobroId, String descripcion, BigDecimal monto, String moneda, OffsetDateTime venceEn,
                          List<String> medios, String urlNotificacion, String urlRetorno) {}

    record CobroCreado(String idExterno, String urlPago) {}

    CobroCreado crearCobro(Map<String, String> credenciales, SolicitudCobro solicitud);

    /** Estados que informa la pasarela: CREADO, PENDIENTE, APROBADO, RECHAZADO o EXPIRADO. */
    record EstadoExterno(String estado, BigDecimal monto, String moneda, BigDecimal comision, String medio) {}

    EstadoExterno consultar(Map<String, String> credenciales, String idExterno);

    /**
     * Verifica la firma de una notificación y devuelve el identificador externo del cobro al que se refiere; vacío si
     * la firma no es válida. No se confía en el resto del contenido: el estado se consulta aparte.
     */
    Optional<String> verificarNotificacion(Map<String, String> credenciales, Map<String, String> cabeceras,
                                           String cuerpo);

    record ResultadoReembolso(boolean exitoso, String referencia, String error) {}

    ResultadoReembolso reembolsar(Map<String, String> credenciales, String idExterno, BigDecimal monto);

    /** La pasarela no respondió o falló al comunicarse. */
    class PasarelaNoDisponible extends RuntimeException {
        public PasarelaNoDisponible(String mensaje) {
            super(mensaje);
        }

        public PasarelaNoDisponible(String mensaje, Throwable causa) {
            super(mensaje, causa);
        }
    }
}
