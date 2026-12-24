package pe.gestion.finanzas.servicio;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import pe.gestion.compartido.api.FuenteVencimientos;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.finanzas.datos.AlquilerContrato;
import pe.gestion.finanzas.datos.Prestamo;

/** Fuentes de la bandeja de avisos de finanzas: gastos fijos, alquileres y préstamos. */
final class FuentesVencimientosFinanzas {

    private FuentesVencimientosFinanzas() {}

    static final Set<String> VER = Set.of("FINANZAS:VER");

    /** Días desde hoy hasta la fecha tope, dentro del rango que aceptan las consultas de vencimientos. */
    static int dias(LocalDate hasta) {
        long d = ChronoUnit.DAYS.between(Fechas.hoy(), hasta);
        return (int) Math.max(0, Math.min(366, d));
    }

    @Component
    @Order(10)
    static class GastosFijos implements FuenteVencimientos {

        private final GastosFijosServicio gastos;

        GastosFijos(GastosFijosServicio gastos) {
            this.gastos = gastos;
        }

        @Override public String fuente() { return GASTO_FIJO; }
        @Override public String modulo() { return Modulos.FINANZAS; }
        @Override public Set<String> permisos() { return VER; }

        @Override
        public List<Vencimiento> pendientes(LocalDate hasta) {
            return gastos.vencimientos(dias(hasta)).stream()
                    .map(v -> new Vencimiento(v.obligacionId(), v.gasto(), null, v.pendiente(), v.vencimiento(),
                            v.sedeId()))
                    .toList();
        }
    }

    @Component
    @Order(20)
    static class Alquileres implements FuenteVencimientos {

        private final AlquileresServicio alquileres;

        Alquileres(AlquileresServicio alquileres) {
            this.alquileres = alquileres;
        }

        @Override public String fuente() { return ALQUILER; }
        @Override public String modulo() { return Modulos.FINANZAS; }
        @Override public Set<String> permisos() { return VER; }

        @Override
        public List<Vencimiento> pendientes(LocalDate hasta) {
            return alquileres.vencimientos(dias(hasta)).stream()
                    .map(v -> new Vencimiento(v.cuotaId(),
                            (AlquilerContrato.COBRADO.equals(v.direccion()) ? "Cobro de alquiler " : "Pago de alquiler ")
                                    + v.mes() + " (" + v.numero() + ")",
                            v.contraparte(), v.saldo(), v.vencimiento(), v.sedeId()))
                    .toList();
        }
    }

    @Component
    @Order(30)
    static class Prestamos implements FuenteVencimientos {

        private final PrestamosServicio prestamos;

        Prestamos(PrestamosServicio prestamos) {
            this.prestamos = prestamos;
        }

        @Override public String fuente() { return PRESTAMO; }
        @Override public String modulo() { return Modulos.FINANZAS; }
        @Override public Set<String> permisos() { return VER; }

        @Override
        public List<Vencimiento> pendientes(LocalDate hasta) {
            return prestamos.vencimientos(dias(hasta)).stream()
                    .map(v -> new Vencimiento(v.cuotaId(),
                            (Prestamo.RECIBIDO.equals(v.direccion()) ? "Pago de cuota " : "Cobro de cuota ")
                                    + v.cuota() + " (" + v.numero() + ")",
                            v.contraparte(), v.pendiente(), v.vencimiento(), v.sedeId()))
                    .toList();
        }
    }
}
