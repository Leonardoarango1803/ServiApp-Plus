package pe.gestion.notificaciones.tributos;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import pe.gestion.compartido.api.FuenteVencimientos;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.tiempo.Fechas;

/** Fuente de la bandeja de avisos: obligaciones tributarias PENDIENTES o VENCIDAS con vencimiento conocido. */
@Component
@Order(60)
class FuenteTributos implements FuenteVencimientos {

    private final TributosServicio tributos;

    FuenteTributos(TributosServicio tributos) {
        this.tributos = tributos;
    }

    @Override public String fuente() { return TRIBUTO; }
    @Override public String modulo() { return Modulos.NOTIFICACIONES; }
    @Override public Set<String> permisos() { return Set.of("NOTIFICACIONES:TRIBUTOS"); }

    @Override
    public List<Vencimiento> pendientes(LocalDate hasta) {
        return tributos.obligaciones(Fechas.hoy()).stream()
                .filter(o -> o.vencimiento() != null && !o.vencimiento().isAfter(hasta))
                .filter(o -> CalendarioTributario.PENDIENTE.equals(o.estado())
                        || CalendarioTributario.VENCIDA.equals(o.estado()))
                .map(o -> new Vencimiento(referencia(o.obligacion(), o.periodo()), o.titulo(), "SUNAT", null,
                        o.vencimiento()))
                .toList();
    }

    /** Identificador estable de una obligación, que no tiene fila propia. */
    static UUID referencia(String obligacion, String periodo) {
        return UUID.nameUUIDFromBytes((TRIBUTO + "|" + obligacion + "|" + periodo).getBytes(StandardCharsets.UTF_8));
    }
}
