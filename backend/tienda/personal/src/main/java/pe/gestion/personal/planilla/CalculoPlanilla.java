package pe.gestion.personal.planilla;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import pe.gestion.compartido.api.PagosPersonalCaja;
import pe.gestion.personal.datos.Asistencia;
import pe.gestion.personal.datos.Cargo;
import pe.gestion.personal.datos.CondicionPago;
import pe.gestion.personal.datos.DetallePeriodo;
import pe.gestion.personal.datos.Empleado;
import pe.gestion.personal.datos.PeriodoPago;
import pe.gestion.personal.datos.RepositoriosPersonal.AsistenciaRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.CargoRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.ConceptoRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.CondicionPagoRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.DiaPeriodoRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.PagoCuentaRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.PeriodoRepositorio;
import pe.gestion.personal.servicio.CondicionesPagoServicio;

/** Periodos de pago y cálculo del pago: días trabajados, sueldo fijo, pagos a cuenta, conceptos, cargos y neto. */
@Component
class CalculoPlanilla {

    static final BigDecimal CERO = BigDecimal.ZERO.setScale(2);
    private static final int ESCALA = 6;

    /** Rango de un periodo (desde y hasta incluidos). */
    record Rango(LocalDate desde, LocalDate hasta) {}

    private final PeriodoRepositorio periodos;
    private final CondicionPagoRepositorio condiciones;
    private final AsistenciaRepositorio asistencias;
    private final DiaPeriodoRepositorio dias;
    private final ConceptoRepositorio conceptos;
    private final PagoCuentaRepositorio pagosCuenta;
    private final CargoRepositorio cargos;
    private final ObjectProvider<PagosPersonalCaja> caja;

    CalculoPlanilla(PeriodoRepositorio periodos, CondicionPagoRepositorio condiciones, AsistenciaRepositorio asistencias,
                    DiaPeriodoRepositorio dias, ConceptoRepositorio conceptos, PagoCuentaRepositorio pagosCuenta,
                    CargoRepositorio cargos, ObjectProvider<PagosPersonalCaja> caja) {
        this.periodos = periodos;
        this.condiciones = condiciones;
        this.asistencias = asistencias;
        this.dias = dias;
        this.conceptos = conceptos;
        this.pagosCuenta = pagosCuenta;
        this.cargos = cargos;
        this.caja = caja;
    }

    static BigDecimal dinero(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    // ---------- Periodos ----------

    /** Inicio del siguiente periodo: el día después del último no anulado, o el inicio de pagos. */
    LocalDate inicioSiguiente(Empleado e) {
        return periodos.vigentesDe(e.getId()).stream().map(PeriodoPago::getHasta).max(LocalDate::compareTo)
                .map(h -> h.plusDays(1))
                .map(d -> d.isBefore(e.getInicioPagos()) ? e.getInicioPagos() : d)
                .orElse(e.getInicioPagos());
    }

    /** Fin del periodo que empieza en la fecha, según la frecuencia; vacío para AL_TERMINO. */
    static Optional<LocalDate> fin(Empleado e, LocalDate desde) {
        return switch (e.getFrecuenciaPago()) {
            case CondicionesPagoServicio.DIARIA -> Optional.of(desde);
            case CondicionesPagoServicio.SEMANAL -> {
                int dia = e.getDiaPago() == null ? 7 : e.getDiaPago();
                LocalDate f = desde;
                while (f.getDayOfWeek().getValue() != dia) f = f.plusDays(1);
                yield Optional.of(f);
            }
            case CondicionesPagoServicio.QUINCENAL -> Optional.of(desde.getDayOfMonth() <= 15
                    ? desde.withDayOfMonth(15) : desde.with(TemporalAdjusters.lastDayOfMonth()));
            case CondicionesPagoServicio.MENSUAL -> Optional.of(desde.with(TemporalAdjusters.lastDayOfMonth()));
            default -> Optional.empty();
        };
    }

    /** Periodos regulares aún no generados que terminan hasta la fecha indicada. */
    List<Rango> pendientes(Empleado e, LocalDate corte) {
        List<Rango> r = new ArrayList<>();
        LocalDate desde = inicioSiguiente(e);
        for (int i = 0; i < 400; i++) {
            Optional<LocalDate> hasta = fin(e, desde);
            if (hasta.isEmpty() || hasta.get().isAfter(corte)) break;
            r.add(new Rango(desde, hasta.get()));
            desde = hasta.get().plusDays(1);
        }
        return r;
    }

    // ---------- Cálculo ----------

    /** Fecha y marca de cada día del vínculo dentro del periodo, tal como está ahora la asistencia. */
    List<DetallePeriodo.Dia> fotografia(PeriodoPago p, Empleado e) {
        List<DetallePeriodo.Dia> r = new ArrayList<>();
        if (p.getHasta().isBefore(p.getDesde())) {
            return r;
        }
        List<CondicionPago> historial = condiciones.findByEmpleadoIdOrderByVigenteDesdeAsc(e.getId());
        Map<LocalDate, Asistencia> marcas = new java.util.HashMap<>();
        asistencias.findByEmpleadoIdAndFechaBetweenOrderByFechaAsc(e.getId(), p.getDesde(), p.getHasta())
                .forEach(a -> marcas.put(a.getFecha(), a));
        LocalDate ultimo = ultimoDia(p, e);
        CondicionPago fija = CondicionesPagoServicio.vigente(historial, ultimo).orElse(null);
        boolean porDia = fija == null || fija.porDia();
        BigDecimal valorDia = porDia ? null : valorDia(p, fija);
        for (LocalDate f = p.getDesde(); !f.isAfter(p.getHasta()); f = f.plusDays(1)) {
            if (!e.enVinculo(f)) continue;
            Asistencia a = marcas.get(f);
            CondicionPago c = CondicionesPagoServicio.vigente(historial, f).orElse(null);
            String marca = a == null ? null : a.getMarca();
            BigDecimal extra = a == null ? CERO : a.getHorasExtra();
            BigDecimal tarifaExtra = c == null ? BigDecimal.ZERO : c.getTarifaHoraExtra();
            BigDecimal tarifa = null;
            BigDecimal importe = BigDecimal.ZERO;
            if (porDia) {
                if (Asistencia.COMPLETO.equals(marca)) tarifa = c == null ? BigDecimal.ZERO : c.getTarifaCompleto();
                if (Asistencia.MEDIO_DIA.equals(marca)) tarifa = c == null ? BigDecimal.ZERO : c.getTarifaMedio();
                if (tarifa != null) importe = tarifa;
            } else {
                tarifa = valorDia;
                if (Asistencia.COMPLETO.equals(marca)) importe = valorDia;
                if (Asistencia.MEDIO_DIA.equals(marca)) importe = valorDia.divide(BigDecimal.valueOf(2), ESCALA, RoundingMode.HALF_UP);
            }
            importe = importe.add(extra.multiply(tarifaExtra));
            r.add(new DetallePeriodo.Dia(p.getId(), f, marca, extra, tarifa == null ? null : dinero(tarifa),
                    dinero(importe)));
        }
        return r;
    }

    private static LocalDate ultimoDia(PeriodoPago p, Empleado e) {
        LocalDate h = p.getHasta();
        if (e.getFechaCese() != null && e.getFechaCese().isBefore(h)) h = e.getFechaCese();
        return h.isBefore(p.getDesde()) ? p.getDesde() : h;
    }

    private static int divisor(String frecuencia) {
        return switch (frecuencia) {
            case CondicionesPagoServicio.QUINCENAL -> 15;
            case CondicionesPagoServicio.SEMANAL -> 7;
            default -> 30;
        };
    }

    private static BigDecimal valorDia(PeriodoPago p, CondicionPago c) {
        return c.getSueldo().divide(BigDecimal.valueOf(divisor(p.getFrecuencia())), ESCALA, RoundingMode.HALF_UP);
    }

    /** Verdadero si el rango cubre un ciclo completo de la frecuencia (mes, quincena o semana). */
    private static boolean cicloCompleto(String frecuencia, LocalDate desde, LocalDate hasta) {
        LocalDate finMes = desde.with(TemporalAdjusters.lastDayOfMonth());
        return switch (frecuencia) {
            case CondicionesPagoServicio.MENSUAL -> desde.getDayOfMonth() == 1 && hasta.equals(finMes);
            case CondicionesPagoServicio.QUINCENAL -> desde.getDayOfMonth() == 1 && hasta.equals(desde.withDayOfMonth(15))
                    || desde.getDayOfMonth() == 16 && hasta.equals(finMes);
            case CondicionesPagoServicio.SEMANAL -> ChronoUnit.DAYS.between(desde, hasta) == 6;
            default -> false;
        };
    }

    /** Recalcula el periodo desde la asistencia, las tarifas y los pagos a cuenta; conserva los conceptos manuales. */
    void calcular(PeriodoPago p, Empleado e) {
        dias.eliminarDe(p.getId());
        dias.flush();
        List<DetallePeriodo.Dia> foto = fotografia(p, e);
        dias.saveAll(foto);
        int completos = 0, medios = 0, descansos = 0, faltas = 0, sinMarcar = 0;
        BigDecimal horas = BigDecimal.ZERO;
        BigDecimal importeDias = BigDecimal.ZERO;
        BigDecimal importeExtra = BigDecimal.ZERO;
        List<CondicionPago> historial = condiciones.findByEmpleadoIdOrderByVigenteDesdeAsc(e.getId());
        for (DetallePeriodo.Dia d : foto) {
            String m = d.getMarca();
            if (m == null) sinMarcar++;
            else if (Asistencia.COMPLETO.equals(m)) completos++;
            else if (Asistencia.MEDIO_DIA.equals(m)) medios++;
            else if (Asistencia.DESCANSO.equals(m)) descansos++;
            else faltas++;
            horas = horas.add(d.getHorasExtra());
            BigDecimal tarifaExtra = CondicionesPagoServicio.vigente(historial, d.getFecha())
                    .map(CondicionPago::getTarifaHoraExtra).orElse(BigDecimal.ZERO);
            BigDecimal extra = d.getHorasExtra().multiply(tarifaExtra);
            importeExtra = importeExtra.add(extra);
            importeDias = importeDias.add(d.getImporte().subtract(extra));
        }
        p.contar(completos, medios, descansos, faltas, sinMarcar, horas.setScale(2, RoundingMode.HALF_UP));
        CondicionPago fija = CondicionesPagoServicio.vigente(historial, ultimoDia(p, e)).orElse(null);
        if (fija == null || fija.porDia() || foto.isEmpty()) {
            p.importes(fija == null ? CondicionPago.POR_DIA : fija.getModalidad(), dinero(importeDias), CERO, CERO,
                    dinero(importeExtra));
        } else {
            BigDecimal valorDia = valorDia(p, fija);
            LocalDate vd = foto.get(0).getFecha();
            LocalDate vh = foto.get(foto.size() - 1).getFecha();
            BigDecimal base = cicloCompleto(p.getFrecuencia(), vd, vh) ? fija.getSueldo()
                    : fija.getSueldo().min(valorDia.multiply(BigDecimal.valueOf(foto.size())));
            BigDecimal descFaltas = valorDia.multiply(BigDecimal.valueOf(faltas));
            BigDecimal descMedios = valorDia.divide(BigDecimal.valueOf(2), ESCALA, RoundingMode.HALF_UP)
                    .multiply(BigDecimal.valueOf(medios));
            p.importes(fija.getModalidad(), dinero(base), dinero(descFaltas), dinero(descMedios), dinero(importeExtra));
        }
        pagosACuenta(p);
        totales(p);
    }

    /** Toma los egresos PAGO_PERSONAL de la caja que no usa otro periodo; conserva las exclusiones previas. */
    private void pagosACuenta(PeriodoPago p) {
        List<DetallePeriodo.PagoCuenta> previos = pagosCuenta.findByPeriodoIdAndVigenteTrue(p.getId());
        Set<UUID> excluidos = new HashSet<>();
        previos.stream().filter(DetallePeriodo.PagoCuenta::isExcluido)
                .forEach(x -> excluidos.add(x.getMovimientoCajaId()));
        pagosCuenta.eliminarDe(p.getId());
        pagosCuenta.flush();
        PagosPersonalCaja c = caja.getIfAvailable();
        if (c == null || !c.disponible() || p.getHasta().isBefore(p.getDesde())) {
            return;
        }
        Set<UUID> usados = new HashSet<>(pagosCuenta.usadosPorOtros(p.getId()));
        for (PagosPersonalCaja.PagoCaja pc : c.pagosPersonal(p.getSedeId(), p.getEmpleadoId(), p.getDesde(), p.getHasta())) {
            if (usados.contains(pc.movimientoId())) continue;
            pagosCuenta.save(new DetallePeriodo.PagoCuenta(p.getId(), pc.movimientoId(), pc.fecha(), pc.monto(),
                    excluidos.contains(pc.movimientoId())));
        }
        pagosCuenta.flush();
    }

    /** Verdadero si los pagos a cuenta disponibles en la caja ya no son los que tomó el cálculo. */
    boolean pagosACuentaCambiaron(PeriodoPago p) {
        Set<UUID> tomados = new HashSet<>();
        pagosCuenta.findByPeriodoIdAndVigenteTrue(p.getId()).forEach(x -> tomados.add(x.getMovimientoCajaId()));
        PagosPersonalCaja c = caja.getIfAvailable();
        Set<UUID> actuales = new HashSet<>();
        if (c != null && c.disponible() && !p.getHasta().isBefore(p.getDesde())) {
            Set<UUID> usados = new HashSet<>(pagosCuenta.usadosPorOtros(p.getId()));
            c.pagosPersonal(p.getSedeId(), p.getEmpleadoId(), p.getDesde(), p.getHasta()).stream()
                    .map(PagosPersonalCaja.PagoCaja::movimientoId).filter(id -> !usados.contains(id))
                    .forEach(actuales::add);
        }
        return !tomados.equals(actuales);
    }

    /** Máximo descontable por cargos: los ingresos menos los demás descuentos, con piso 0. */
    static BigDecimal maximoCargos(PeriodoPago p) {
        return p.ingresos().subtract(p.descuentosSinCargos()).max(BigDecimal.ZERO);
    }

    /** Recalcula pagos a cuenta, conceptos, cargos y neto sin volver a leer la asistencia. */
    void totales(PeriodoPago p) {
        BigDecimal aCuenta = pagosCuenta.findByPeriodoIdAndVigenteTrue(p.getId()).stream()
                .filter(x -> !x.isExcluido()).map(DetallePeriodo.PagoCuenta::getMonto)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        p.setPagosACuenta(dinero(aCuenta));
        List<DetallePeriodo.Concepto> cs = conceptos.findByPeriodoId(p.getId());
        p.setBonos(dinero(cs.stream().filter(x -> DetallePeriodo.Concepto.BONO.equals(x.getTipo()))
                .map(DetallePeriodo.Concepto::getMonto).reduce(BigDecimal.ZERO, BigDecimal::add)));
        p.setOtrosDescuentos(dinero(cs.stream().filter(x -> DetallePeriodo.Concepto.DESCUENTO.equals(x.getTipo()))
                .map(DetallePeriodo.Concepto::getMonto).reduce(BigDecimal.ZERO, BigDecimal::add)));
        BigDecimal pendientes = cargos.pendientes(p.getEmpleadoId()).stream().map(Cargo::getSaldo)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        p.setCargosPendientes(dinero(pendientes));
        BigDecimal maximo = maximoCargos(p);
        BigDecimal descuento = p.isDescuentoCargosFijado() ? p.getDescuentoCargos().min(maximo).min(pendientes)
                : pendientes.min(maximo);
        p.setDescuentoCargos(dinero(descuento));
        p.setNeto(dinero(p.ingresos().subtract(p.descuentosSinCargos()).subtract(descuento)));
    }
}
