package pe.gestion.finanzas.servicio;

import static pe.gestion.finanzas.servicio.CalculoPeriodos.mes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.springframework.stereotype.Component;

import pe.gestion.finanzas.datos.AlquilerCargo;
import pe.gestion.finanzas.datos.AlquilerContrato;
import pe.gestion.finanzas.datos.AlquilerCuota;
import pe.gestion.finanzas.datos.AlquilerServicio;
import pe.gestion.finanzas.datos.GastoFijo;
import pe.gestion.finanzas.datos.GastoObligacion;
import pe.gestion.finanzas.datos.RepositoriosGastosAlquileres.CargoRepositorio;
import pe.gestion.finanzas.datos.RepositoriosGastosAlquileres.ContratoRepositorio;
import pe.gestion.finanzas.datos.RepositoriosGastosAlquileres.ServicioRepositorio;

/**
 * Servicios repartidos: cuando una obligación de un gasto fijo tiene su monto real (el recibo, o el monto si es FIJO),
 * cada contrato COBRADO vigente que reparte ese gasto recibe un cargo en la cuota del mes del vencimiento. El cargo se
 * recalcula mientras no tenga pagos aplicados.
 */
@Component
class RepartoServicios {

    private static final DateTimeFormatter PERIODO = DateTimeFormatter.ofPattern("yyyy-MM");

    private final ServicioRepositorio servicios;
    private final ContratoRepositorio contratos;
    private final CargoRepositorio cargos;
    private final CuotasAlquiler cuotas;

    RepartoServicios(ServicioRepositorio servicios, ContratoRepositorio contratos, CargoRepositorio cargos,
                     CuotasAlquiler cuotas) {
        this.servicios = servicios;
        this.contratos = contratos;
        this.cargos = cargos;
        this.cuotas = cuotas;
    }

    static boolean tieneMontoReal(GastoFijo g, GastoObligacion o) {
        return !o.isOmitida() && (!g.porRecibo() || o.isRecibo());
    }

    /** Reparte la obligación a todos los contratos que comparten su gasto. */
    void repartir(GastoFijo g, GastoObligacion o) {
        if (!tieneMontoReal(g, o)) {
            return;
        }
        for (AlquilerServicio s : servicios.findByGastoId(g.getId())) {
            contratos.findById(s.getContratoId()).filter(c -> c.vigente() && c.cobrado())
                    .ifPresent(c -> repartir(c, s, g, o));
        }
    }

    /** Crea o actualiza el cargo de un servicio para una obligación. */
    void repartir(AlquilerContrato c, AlquilerServicio s, GastoFijo g, GastoObligacion o) {
        if (!tieneMontoReal(g, o)) {
            return;
        }
        BigDecimal monto = CalculoPeriodos.parte(s.getTipo(), s.getValor(), o.getMonto());
        List<AlquilerCargo> previos = cargos.findByObligacionIdAndServicioId(o.getId(), s.getId());
        if (!previos.isEmpty()) {
            AlquilerCargo x = previos.get(0);
            if (x.getPagado().signum() == 0) {
                if (monto.signum() > 0) {
                    x.setMonto(monto);
                } else {
                    cargos.delete(x);
                }
            }
            return;
        }
        if (monto.signum() <= 0) {
            return;
        }
        LocalDate mes = mes(o.getVencimiento());
        AlquilerCuota q = cuotas.cuotaDelMes(c, mes);
        if (q == null) {
            return;
        }
        AlquilerCargo x = new AlquilerCargo();
        x.setContratoId(c.getId());
        x.setCuotaId(q.getId());
        x.setConcepto(g.getNombre() + " " + PERIODO.format(o.getPeriodoInicio()));
        x.setMonto(monto);
        x.setServicioId(s.getId());
        x.setObligacionId(o.getId());
        x.setUsuarioId(LibroCuentas.usuario());
        cargos.save(x);
    }
}
