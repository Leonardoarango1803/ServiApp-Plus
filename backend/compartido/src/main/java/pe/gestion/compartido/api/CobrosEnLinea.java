package pe.gestion.compartido.api;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * Cobros en línea de la empresa actual con su cuenta de pasarela. Lo implementa el módulo de pagos; lo usa la tienda
 * web, que identifica cada cobro con la referencia de su pedido. Los cambios de estado llegan como el evento de Spring
 * {@link CobroCambiado}, publicado dentro de la transacción que cambia el cobro.
 */
public interface CobrosEnLinea {

    String CREADO = "CREADO";
    String PENDIENTE = "PENDIENTE";
    String APROBADO = "APROBADO";
    String RECHAZADO = "RECHAZADO";
    String EXPIRADO = "EXPIRADO";
    String EN_REVISION = "EN_REVISION";
    String REEMBOLSADO = "REEMBOLSADO";
    String REEMBOLSADO_PARCIAL = "REEMBOLSADO_PARCIAL";

    /** Si hay una cuenta activa para cobrar, si cobra en modo de prueba y la pasarela. */
    record Disponibilidad(boolean disponible, boolean prueba, String pasarela) {

        public static Disponibilidad no() {
            return new Disponibilidad(false, false, null);
        }
    }

    Disponibilidad disponibilidad();

    record CobroCreado(UUID cobroId, String urlPago, OffsetDateTime venceEn) {}

    /**
     * Crea el cobro en la cuenta activa, en soles, con una descripción legible (por ejemplo, el número del pedido) y la
     * dirección a la que la pasarela devuelve al cliente. Lanza 503 {@code PASARELA_NO_DISPONIBLE} si no hay cuenta
     * activa o la pasarela no responde en 10 segundos.
     */
    CobroCreado crearCobro(String referencia, String descripcion, BigDecimal monto, OffsetDateTime venceEn,
                           String urlRetorno);

    record CobroInfo(UUID cobroId, String estado, BigDecimal monto, BigDecimal reembolsado, String urlPago,
                     OffsetDateTime venceEn, boolean prueba) {

        /** Lo cobrado menos lo reembolsado. */
        public BigDecimal neto() {
            return monto.subtract(reembolsado);
        }

        public boolean aprobado() {
            return APROBADO.equals(estado) || REEMBOLSADO_PARCIAL.equals(estado);
        }
    }

    Optional<CobroInfo> cobro(String referencia);

    /** Consulta el cobro a la pasarela y aplica su estado (retorno del cliente). */
    Optional<CobroInfo> actualizar(String referencia);

    /** Un reembolso hecho o, si {@code pendiente}, anotado y todavía sin pedir a la pasarela. */
    record Reembolsado(UUID reembolsoId, String tipo, BigDecimal monto, String estadoCobro, boolean pendiente) {}

    /** La pasarela devolvió el dinero, con esta referencia. */
    record RespuestaReembolso(String referencia) {}

    /**
     * Primer paso de un reembolso, en la transacción de quien llama: lo anota sobre el cobro aprobado. Va por la pasarela si admite reembolsos, si no como reembolso
     * manual con la referencia de la devolución (obligatoria en ese caso). Con {@code monto} nulo reembolsa todo lo que
     * queda. Lanza 422 {@code REEMBOLSO_EXCEDIDO} si pasa de lo cobrado y 409 {@code REEMBOLSO_PENDIENTE} si hay otro
     * sin confirmar. Si devuelve {@code pendiente}, hay que confirmar la transacción y seguir con los otros dos pasos.
     */
    Reembolsado iniciarReembolso(String referencia, BigDecimal monto, String motivo, String referenciaDevolucion);

    /**
     * Segundo paso, sin ninguna transacción abierta: lo pide a la pasarela. Lanza 502 {@code REEMBOLSO_RECHAZADO} si lo
     * rechaza y 409 {@code REEMBOLSO_PENDIENTE} si no responde, porque pudo haberlo hecho.
     */
    RespuestaReembolso pedirReembolso(UUID reembolsoId);

    /** Tercer paso, en la transacción de quien llama: guarda lo que respondió la pasarela, sin límite de espera. */
    Reembolsado cerrarReembolso(UUID reembolsoId, RespuestaReembolso respuesta);

    /**
     * 409 {@code REEMBOLSO_PENDIENTE} si el cobro de la referencia tiene un reembolso sin confirmar. Bloquea el cobro
     * hasta el fin de la transacción, para que no empiece otro mientras tanto.
     */
    void exigirSinReembolsoPendiente(String referencia);

    /** Evento: el cobro de la referencia cambió de estado. */
    record CobroCambiado(UUID cobroId, String referencia, String estado, String anterior) {}
}
