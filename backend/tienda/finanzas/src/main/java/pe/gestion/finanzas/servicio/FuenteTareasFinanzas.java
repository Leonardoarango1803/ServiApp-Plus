package pe.gestion.finanzas.servicio;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Component;

import pe.gestion.compartido.api.FuenteTareas;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.finanzas.datos.AlquilerContrato;
import pe.gestion.finanzas.datos.Prestamo;

/**
 * Tarea de finanzas del inicio: pagar los gastos fijos, los alquileres que paga la empresa y las cuotas de los
 * préstamos que recibió, que vencen hoy o ya vencieron. Usa las mismas consultas que la bandeja, porque el saldo de
 * cada cuota se calcula y no está guardado; lo de toda la empresa queda sin sede.
 */
@Component
class FuenteTareasFinanzas implements FuenteTareas {

    private final GastosFijosServicio gastos;
    private final AlquileresServicio alquileres;
    private final PrestamosServicio prestamos;

    FuenteTareasFinanzas(GastosFijosServicio gastos, AlquileresServicio alquileres, PrestamosServicio prestamos) {
        this.gastos = gastos;
        this.alquileres = alquileres;
        this.prestamos = prestamos;
    }

    @Override public String modulo() { return Modulos.FINANZAS; }

    @Override
    public Map<String, Set<String>> codigos() {
        return Map.of(PAGAR_OBLIGACIONES, Set.of("FINANZAS:OPERAR"));
    }

    @Override
    public List<Tarea> tareas(Consulta c) {
        LocalDate hoy = c.hoy();
        Map<UUID, Long> porSede = new HashMap<>();
        gastos.vencimientos(0).stream()
                .filter(v -> v.pendiente().signum() > 0 && !v.vencimiento().isAfter(hoy) && c.incluye(v.sedeId()))
                .forEach(v -> porSede.merge(v.sedeId(), 1L, Long::sum));
        alquileres.vencimientos(0).stream()
                .filter(v -> AlquilerContrato.PAGADO.equals(v.direccion()) && v.saldo().signum() > 0
                        && !v.vencimiento().isAfter(hoy) && c.incluye(v.sedeId()))
                .forEach(v -> porSede.merge(v.sedeId(), 1L, Long::sum));
        prestamos.vencimientos(0).stream()
                .filter(v -> Prestamo.RECIBIDO.equals(v.direccion()) && v.pendiente().signum() > 0
                        && !v.vencimiento().isAfter(hoy) && c.incluye(v.sedeId()))
                .forEach(v -> porSede.merge(v.sedeId(), 1L, Long::sum));
        return FuenteTareas.juntar(PAGAR_OBLIGACIONES, porSede, Map.of());
    }
}
