package pe.gestion.tiendaweb.servicio;

import java.util.Optional;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import pe.gestion.compartido.api.CobrosEnLinea;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.tiendaweb.datos.Tienda.TiendaWeb;

/** El pago en línea de la tienda: lo ofrece si la tienda lo activó y hay una cuenta de pasarela activa. */
@Component
public class PagosTienda {

    /** Medio de pago de los pedidos pagados en línea. */
    public static final String PAGO_EN_LINEA = "PAGO_EN_LINEA";

    /** Cómo lo ve el visitante: si se puede pagar en línea y si los pagos son de prueba. */
    public record PagoPublico(boolean disponible, boolean prueba) {}

    private final ObjectProvider<CobrosEnLinea> cobros;

    PagosTienda(ObjectProvider<CobrosEnLinea> cobros) {
        this.cobros = cobros;
    }

    public Optional<CobrosEnLinea.Disponibilidad> disponibilidad(TiendaWeb t) {
        CobrosEnLinea c = cobros.getIfAvailable();
        if (!t.pagoEnLinea || c == null) {
            return Optional.empty();
        }
        CobrosEnLinea.Disponibilidad d = c.disponibilidad();
        return d.disponible() ? Optional.of(d) : Optional.empty();
    }

    public PagoPublico publico(TiendaWeb t) {
        return disponibilidad(t).map(d -> new PagoPublico(true, d.prueba())).orElse(new PagoPublico(false, false));
    }

    /** El servicio de cobros; 503 {@code PASARELA_NO_DISPONIBLE} si el módulo no está instalado. */
    public CobrosEnLinea cobros() {
        CobrosEnLinea c = cobros.getIfAvailable();
        if (c == null) {
            throw ErrorNegocio.noDisponible("PASARELA_NO_DISPONIBLE", "Los pagos en línea no están disponibles");
        }
        return c;
    }

    public Optional<CobrosEnLinea> opcional() {
        return Optional.ofNullable(cobros.getIfAvailable());
    }
}
