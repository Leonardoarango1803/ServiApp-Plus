package pe.gestion.precios.campanas;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import pe.gestion.compartido.api.FuenteVencimientos;
import pe.gestion.compartido.seguridad.Modulos;

/**
 * Fechas especiales visibles que llegan dentro de los días de anticipación ({@code DIAS_AVISO_FECHA_ESPECIAL}, 21 por
 * defecto) sin una campaña que las cubra. El aviso se resuelve solo al crear la campaña.
 */
@Component
@Order(90)
class FuenteFechasEspeciales implements FuenteVencimientos {

    private final FechasEspecialesServicio fechas;

    FuenteFechasEspeciales(FechasEspecialesServicio fechas) {
        this.fechas = fechas;
    }

    @Override public String fuente() { return FECHA_ESPECIAL; }
    @Override public String modulo() { return Modulos.PRECIOS; }
    @Override public Set<String> permisos() { return Set.of("PRECIOS:PROMOCIONES"); }

    @Override
    public List<Vencimiento> pendientes(LocalDate hasta) {
        return fechas.sinCampana(hasta).stream()
                .map(f -> new Vencimiento(f.fechaId(), f.nombre() + " sin campaña", null, null, f.fecha()))
                .toList();
    }
}
