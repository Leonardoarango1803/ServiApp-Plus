package pe.gestion.finanzas.servicio;

import static pe.gestion.finanzas.servicio.CalculoPeriodos.mes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.finanzas.datos.AlquilerCargo;
import pe.gestion.finanzas.datos.AlquilerContrato;
import pe.gestion.finanzas.datos.AlquilerCuota;
import pe.gestion.finanzas.datos.AlquilerRenta;
import pe.gestion.finanzas.datos.RepositoriosGastosAlquileres.CargoRepositorio;
import pe.gestion.finanzas.datos.RepositoriosGastosAlquileres.CuotaAlquilerRepositorio;
import pe.gestion.finanzas.datos.RepositoriosGastosAlquileres.RentaRepositorio;

/**
 * Cuotas mensuales de los contratos de alquiler: se generan al consultar u operar (sin proceso en segundo plano), con la
 * renta vigente en su mes; la mora se calcula a la fecha mientras la cuota no esté saldada o condonada.
 */
@Component
class CuotasAlquiler {

    static final String PENDIENTE = "PENDIENTE";
    static final String PARCIAL = "PARCIAL";
    static final String PAGADA = "PAGADA";
    static final String VENCIDA = "VENCIDA";

    /** Cuota con sus cargos y lo que falta por concepto. */
    record Estado(AlquilerCuota cuota, List<AlquilerCargo> cargos) {
        BigDecimal totalCargos() {
            return cargos.stream().map(AlquilerCargo::getMonto).reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        BigDecimal pagadoCargos() {
            return cargos.stream().map(AlquilerCargo::getPagado).reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        BigDecimal saldoRenta() {
            return cuota.getRenta().subtract(cuota.getPagadoRenta());
        }

        BigDecimal saldoCargos() {
            return totalCargos().subtract(pagadoCargos());
        }

        BigDecimal saldoMora() {
            return cuota.getMora().subtract(cuota.getMoraCondonada()).subtract(cuota.getPagadoMora()).max(BigDecimal.ZERO);
        }

        BigDecimal saldo() {
            return saldoRenta().add(saldoCargos()).add(saldoMora());
        }

        BigDecimal pagado() {
            return cuota.getPagadoRenta().add(pagadoCargos()).add(cuota.getPagadoMora());
        }

        String estado(LocalDate hoy) {
            if (saldo().signum() <= 0) return PAGADA;
            if (cuota.getVencimiento().isBefore(hoy)) return VENCIDA;
            return pagado().signum() > 0 ? PARCIAL : PENDIENTE;
        }
    }

    private final CuotaAlquilerRepositorio cuotas;
    private final RentaRepositorio rentas;
    private final CargoRepositorio cargos;

    CuotasAlquiler(CuotaAlquilerRepositorio cuotas, RentaRepositorio rentas, CargoRepositorio cargos) {
        this.cuotas = cuotas;
        this.rentas = rentas;
        this.cargos = cargos;
    }

    /** Renta vigente en un mes: la del último ajuste que empieza en ese mes o antes. */
    static BigDecimal renta(List<AlquilerRenta> historial, LocalDate mes) {
        BigDecimal r = null;
        for (AlquilerRenta x : historial) {
            if (!x.getDesde().isAfter(mes)) {
                r = x.getRenta();
            }
        }
        return r != null ? r : historial.get(0).getRenta();
    }

    List<AlquilerRenta> historial(UUID contratoId) {
        return rentas.findByContratoIdOrderByDesdeAscRegistradoEnAsc(contratoId);
    }

    /** Genera las cuotas que faltan hasta la primera que vence después de hoy (sin pasar del fin) y las devuelve todas. */
    List<AlquilerCuota> generar(AlquilerContrato c) {
        List<AlquilerCuota> existentes = cuotas.findByContratoIdOrderByMesAsc(c.getId());
        if (c.anulado()) {
            return existentes;
        }
        Map<LocalDate, AlquilerCuota> porMes = existentes.stream()
                .collect(Collectors.toMap(AlquilerCuota::getMes, q -> q, (a, b) -> a, HashMap::new));
        List<AlquilerRenta> historial = null;
        boolean nuevas = false;
        for (LocalDate m : CalculoPeriodos.mesesContrato(c.getInicio(), c.getFin(), c.getDiaPago(), Fechas.hoy())) {
            if (!porMes.containsKey(m)) {
                if (historial == null) historial = historial(c.getId());
                porMes.put(m, cuotas.save(nueva(c, m, historial)));
                nuevas = true;
            }
        }
        if (!nuevas) {
            return existentes;
        }
        List<AlquilerCuota> r = new ArrayList<>(porMes.values());
        r.sort(Comparator.comparing(AlquilerCuota::getMes));
        return r;
    }

    private static AlquilerCuota nueva(AlquilerContrato c, LocalDate mes, List<AlquilerRenta> historial) {
        AlquilerCuota q = new AlquilerCuota();
        q.setContratoId(c.getId());
        q.setMes(mes);
        q.setVencimiento(CalculoPeriodos.vencimientoCuota(c.getInicio(), mes, c.getDiaPago()));
        q.setRenta(renta(historial, mes));
        return q;
    }

    /** Cuota de un mes del contrato, creándola si todavía no existe; nula si el mes está fuera del contrato. */
    AlquilerCuota cuotaDelMes(AlquilerContrato c, LocalDate mes) {
        LocalDate m = mes(mes);
        if (m.isBefore(mes(c.getInicio())) || (c.getFin() != null && m.isAfter(mes(c.getFin())))) {
            return null;
        }
        return cuotas.findByContratoIdAndMes(c.getId(), m)
                .orElseGet(() -> cuotas.save(nueva(c, m, historial(c.getId()))));
    }

    /** Cuotas del contrato con sus cargos, en orden de mes. */
    List<Estado> estados(List<AlquilerCuota> lista, UUID contratoId) {
        Map<UUID, List<AlquilerCargo>> porCuota = cargos.findByContratoIdOrderByRegistradoEnAsc(contratoId).stream()
                .collect(Collectors.groupingBy(AlquilerCargo::getCuotaId));
        return lista.stream().map(q -> new Estado(q, porCuota.getOrDefault(q.getId(), List.of()))).toList();
    }

    /**
     * Actualiza la mora calculada a la fecha de una cuota cuya mora no está fijada. No baja de lo ya pagado o
     * condonado; si la cuota ya no debe renta ni cargos, la mora queda en eso.
     */
    static void actualizarMora(AlquilerContrato c, Estado e, LocalDate fecha) {
        AlquilerCuota q = e.cuota();
        if (q.isMoraFijada()) {
            return;
        }
        BigDecimal piso = q.getPagadoMora().add(q.getMoraCondonada());
        BigDecimal base = e.saldoRenta().add(e.saldoCargos());
        BigDecimal mora = base.signum() > 0
                ? CalculoPeriodos.mora(c.getMoraTipo(), c.getMoraMonto(), c.getMoraGracia(), q.getVencimiento(), fecha)
                : BigDecimal.ZERO;
        q.setMora(mora.max(piso));
    }
}
