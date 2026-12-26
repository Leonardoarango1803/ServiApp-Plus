package pe.gestion.finanzas.servicio;

import static pe.gestion.finanzas.servicio.SoporteFinanzas.cero;
import static pe.gestion.finanzas.servicio.SoporteFinanzas.dinero;
import static pe.gestion.finanzas.servicio.SoporteFinanzas.largo;
import static pe.gestion.finanzas.servicio.SoporteFinanzas.obligatorio;
import static pe.gestion.finanzas.servicio.SoporteFinanzas.positivo;
import static pe.gestion.finanzas.servicio.SoporteFinanzas.texto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.ComprasConsulta;
import pe.gestion.compartido.api.FinanciamientoCompras;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.finanzas.datos.Prestamo;
import pe.gestion.finanzas.datos.PrestamoCuota;
import pe.gestion.finanzas.datos.PrestamoDetalle.Aplicacion;
import pe.gestion.finanzas.datos.PrestamoDetalle.Compra;
import pe.gestion.finanzas.datos.PrestamoDetalle.CompraClave;
import pe.gestion.finanzas.datos.PrestamoDetalle.Evento;
import pe.gestion.finanzas.datos.PrestamoDetalle.Interes;
import pe.gestion.finanzas.datos.PrestamoPago;
import pe.gestion.finanzas.datos.RepositoriosFinanzas.AplicacionRepositorio;
import pe.gestion.finanzas.datos.RepositoriosFinanzas.CompraRepositorio;
import pe.gestion.finanzas.datos.RepositoriosFinanzas.CuotaRepositorio;
import pe.gestion.finanzas.datos.RepositoriosFinanzas.EventoRepositorio;
import pe.gestion.finanzas.datos.RepositoriosFinanzas.InteresRepositorio;
import pe.gestion.finanzas.datos.RepositoriosFinanzas.PagoRepositorio;
import pe.gestion.finanzas.datos.RepositoriosFinanzas.PrestamoRepositorio;
import pe.gestion.finanzas.servicio.CalculoPrestamos.Cuota;
import pe.gestion.finanzas.servicio.DineroFinanzas.Concepto;
import pe.gestion.finanzas.servicio.DineroFinanzas.Lugar;
import pe.gestion.finanzas.servicio.DineroFinanzas.Registro;

/**
 * Préstamos recibidos y otorgados: registro con desembolso, períodos de interés mensual, cuotas (monto fijo,
 * cronograma del banco, cuota fija), pagos y cobros con el origen del dinero, condonaciones, reprogramaciones,
 * anulaciones, vínculo con compras y consultas.
 */
@Service
public class PrestamosServicio implements FinanciamientoCompras {

    public record CuotaDatos(LocalDate vencimiento, BigDecimal capital, BigDecimal interes, BigDecimal cargos) {}

    public record PrestamoDatos(String direccion, String contraparte, String documento, String telefono, UUID sedeId,
                                LocalDate fechaDesembolso, BigDecimal capital, String modalidad, String interesTipo,
                                BigDecimal interes, BigDecimal totalDevolver, Integer numeroCuotas,
                                String frecuencia, Boolean saltaDomingos, LocalDate primerVencimiento,
                                String tasaTipo, BigDecimal tasa, BigDecimal cargosCuota, List<CuotaDatos> cuotas,
                                String destino, UUID cajaId, UUID apartadoId, UUID cuentaId, String medio,
                                String referencia, String nota) {}

    public record PagoDatos(LocalDate fecha, BigDecimal monto, BigDecimal interes, BigDecimal capital,
                            String eleccion, String origen, UUID cajaId, UUID apartadoId, UUID cuentaId,
                            String medio, String referencia) {}

    public record CondonacionDatos(UUID cuotaId, BigDecimal monto, String nota) {}

    public record ReprogramacionDatos(List<CuotaDatos> cuotas, String nota) {}

    public record InteresDatos(String tipo, BigDecimal valor, String nota) {}

    public record CompraDatos(UUID compraId, BigDecimal monto) {}

    public record CuotaVista(UUID id, int numero, LocalDate inicio, LocalDate vencimiento, BigDecimal capital,
                             BigDecimal interes, BigDecimal cargos, BigDecimal total, BigDecimal pagadoCapital,
                             BigDecimal pagadoInteres, BigDecimal pagadoCargos, BigDecimal condonado,
                             BigDecimal pendiente, String estado, boolean fijado) {}

    public record AplicacionVista(UUID cuotaId, int numero, BigDecimal cargos, BigDecimal interes,
                                  BigDecimal capital) {}

    public record PagoVista(UUID id, UUID prestamoId, LocalDate fecha, BigDecimal monto, BigDecimal cargos,
                            BigDecimal interes, BigDecimal capital, String eleccion, String origen, UUID cajaId,
                            UUID apartadoId, UUID cuentaId, String medio, String referencia, String estado,
                            String motivoAnulacion, UUID creadoPor, OffsetDateTime creadoEn,
                            List<AplicacionVista> aplicaciones) {}

    public record EventoVista(UUID id, String tipo, UUID cuotaId, BigDecimal monto, String detalle, UUID usuarioId,
                              OffsetDateTime registradoEn) {}

    public record InteresVista(LocalDate desde, String tipo, BigDecimal valor) {}

    public record CompraVista(UUID compraId, BigDecimal monto, LocalDate fecha, BigDecimal total, String proveedor,
                              boolean anulada) {}

    public record PrestamoVista(UUID id, String numero, String direccion, String contraparte, String documento,
                                String telefono, UUID sedeId, LocalDate fechaDesembolso, BigDecimal capital,
                                BigDecimal capitalPendiente, String modalidad, BigDecimal totalDevolver,
                                String frecuencia, boolean saltaDomingos, String tasaTipo, BigDecimal tasa,
                                BigDecimal tem, BigDecimal cargosCuota, Integer numeroCuotas,
                                LocalDate primerVencimiento, String destino, UUID cajaId, UUID apartadoId,
                                UUID cuentaId, String medio, String referencia, String estado, String nota,
                                String motivoAnulacion, BigDecimal interesPendiente, BigDecimal cargosPendientes,
                                BigDecimal totalPendiente, LocalDate proximoVencimiento, BigDecimal asignado,
                                BigDecimal sinAsignar, List<CuotaVista> cuotas, List<CuotaVista> cuotasReemplazadas,
                                List<PagoVista> pagos, List<EventoVista> historial, List<InteresVista> interesPactado,
                                List<CompraVista> compras) {}

    public record ResumenPrestamo(UUID id, String numero, String direccion, String contraparte, String modalidad,
                                  String estado, LocalDate fechaDesembolso, BigDecimal capital,
                                  BigDecimal capitalPendiente, BigDecimal interesPendiente, BigDecimal totalPendiente,
                                  LocalDate proximoVencimiento) {}

    public record ListaPrestamos(List<ResumenPrestamo> prestamos, BigDecimal capitalPendiente,
                                 BigDecimal interesPendiente, BigDecimal totalPendiente) {}

    public record Simulacion(BigDecimal tem, BigDecimal cuota, BigDecimal totalCapital, BigDecimal totalInteres,
                             BigDecimal totalCargos, BigDecimal totalPagar, List<Cuota> cuotas) {}

    public record Vencimiento(UUID prestamoId, String numero, String contraparte, String direccion, UUID cuotaId,
                              int cuota, LocalDate vencimiento, BigDecimal pendiente, boolean vencida,
                              UUID sedeId) {}

    public record InteresPrestamo(UUID prestamoId, String numero, String contraparte, String direccion,
                                  BigDecimal interes, BigDecimal cargos) {}

    public record ResumenIntereses(LocalDate desde, LocalDate hasta, BigDecimal interesPagado,
                                   BigDecimal cargosPagados, BigDecimal interesCobrado,
                                   List<InteresPrestamo> prestamos) {}

    public record ResultadoPrestamo(PrestamoVista prestamo, boolean repetido) {}

    public record ResultadoPago(PagoVista pago, PrestamoVista prestamo, boolean repetido) {}

    /** Tasa máxima, TEA o TEM, en porcentaje. */
    static final BigDecimal MAXIMA_TASA = BigDecimal.valueOf(1000);

    static final String COMPLETO = "COMPLETO";
    static final String PROPORCIONAL = "PROPORCIONAL";
    static final String SIN_INTERES = "SIN_INTERES";
    private static final Set<String> MODALIDADES = Set.of(Prestamo.INTERES_MENSUAL, Prestamo.MONTO_FIJO,
            Prestamo.CRONOGRAMA, Prestamo.CUOTA_FIJA);
    private static final String ORIGEN_DESEMBOLSO = "PRESTAMO";
    private static final String ORIGEN_ANULACION = "ANULACION_PRESTAMO";
    private static final String ORIGEN_PAGO = "PRESTAMO_PAGO";
    private static final String ORIGEN_ANULACION_PAGO = "ANULACION_PAGO_PRESTAMO";

    @PersistenceContext
    private EntityManager em;

    private final PrestamoRepositorio prestamos;
    private final CuotaRepositorio cuotas;
    private final PagoRepositorio pagos;
    private final AplicacionRepositorio aplicaciones;
    private final InteresRepositorio intereses;
    private final EventoRepositorio eventos;
    private final CompraRepositorio compras;
    private final DineroFinanzas dinero;
    private final SedeConsulta sedes;
    private final ObjectProvider<ComprasConsulta> comprasConsulta;

    PrestamosServicio(PrestamoRepositorio prestamos, CuotaRepositorio cuotas, PagoRepositorio pagos,
                      AplicacionRepositorio aplicaciones, InteresRepositorio intereses, EventoRepositorio eventos,
                      CompraRepositorio compras, DineroFinanzas dinero, SedeConsulta sedes,
                      ObjectProvider<ComprasConsulta> comprasConsulta) {
        this.prestamos = prestamos;
        this.cuotas = cuotas;
        this.pagos = pagos;
        this.aplicaciones = aplicaciones;
        this.intereses = intereses;
        this.eventos = eventos;
        this.compras = compras;
        this.dinero = dinero;
        this.sedes = sedes;
        this.comprasConsulta = comprasConsulta;
    }

    // =====================================================================
    // Registro y simulación
    // =====================================================================

    /** Cuotas que resultan de los datos de una modalidad con cronograma, sin guardar nada. */
    private List<Cuota> programar(String modalidad, BigDecimal capital, PrestamoDatos d) {
        return switch (modalidad) {
            case Prestamo.MONTO_FIJO -> {
                BigDecimal total = positivo(d.totalDevolver(), "totalDevolver");
                if (total.compareTo(capital) < 0) {
                    throw ErrorNegocio.validacion("totalDevolver",
                            "El total a devolver no puede ser menor que el capital");
                }
                yield CalculoPrestamos.montoFijo(capital, total, numeroCuotas(d), obligatorio(d.frecuencia(),
                        "frecuencia", "Indique la frecuencia"), primera(d), Boolean.TRUE.equals(d.saltaDomingos()));
            }
            case Prestamo.CUOTA_FIJA -> CalculoPrestamos.cuotaFija(capital, tem(d), numeroCuotas(d), primera(d),
                    SoporteFinanzas.noNegativo(d.cargosCuota(), "cargosCuota"));
            case Prestamo.CRONOGRAMA -> CalculoPrestamos.cronograma(capital, filas(d.cuotas()));
            default -> List.of();
        };
    }

    private static List<Cuota> filas(List<CuotaDatos> datos) {
        return datos == null ? null : datos.stream().map(c -> new Cuota(0, c.vencimiento(), c.capital(), c.interes(),
                c.cargos(), null, null)).toList();
    }

    private static int numeroCuotas(PrestamoDatos d) {
        if (d.numeroCuotas() == null || d.numeroCuotas() < 1 || d.numeroCuotas() > 600) {
            throw ErrorNegocio.validacion("numeroCuotas", "Indique el número de cuotas (1 a 600)");
        }
        return d.numeroCuotas();
    }

    private static LocalDate primera(PrestamoDatos d) {
        if (d.primerVencimiento() == null) {
            throw ErrorNegocio.validacion("primerVencimiento", "Indique la fecha de la primera cuota");
        }
        return d.primerVencimiento();
    }

    private static BigDecimal tem(PrestamoDatos d) {
        if (d.tasa() == null || d.tasa().signum() < 0 || d.tasa().compareTo(MAXIMA_TASA) > 0) {
            throw ErrorNegocio.validacion("tasa", "Indique la tasa en porcentaje, de 0 a 1000");
        }
        return CalculoPrestamos.tem(obligatorio(d.tasaTipo(), "tasaTipo", "Indique si la tasa es TEA o TEM"), d.tasa());
    }

    @Transactional(readOnly = true)
    public Simulacion simular(PrestamoDatos d) {
        String modalidad = obligatorio(d.modalidad(), "modalidad", "Indique la modalidad");
        if (Prestamo.INTERES_MENSUAL.equals(modalidad) || !MODALIDADES.contains(modalidad)) {
            throw ErrorNegocio.validacion("modalidad", "Se simulan las modalidades MONTO_FIJO, CRONOGRAMA y CUOTA_FIJA");
        }
        BigDecimal capital = positivo(d.capital(), "capital");
        List<Cuota> lista = programar(modalidad, capital, d);
        BigDecimal tem = Prestamo.CUOTA_FIJA.equals(modalidad)
                ? tem(d).multiply(BigDecimal.valueOf(100)).setScale(4, RoundingMode.HALF_UP) : null;
        BigDecimal cuota = Prestamo.CUOTA_FIJA.equals(modalidad)
                ? CalculoPrestamos.cuotaFija(capital, tem(d), numeroCuotas(d)) : lista.get(0).total();
        return new Simulacion(tem, cuota, suma(lista, Cuota::capital), suma(lista, Cuota::interes),
                suma(lista, Cuota::cargos), suma(lista, Cuota::total), lista);
    }

    private static BigDecimal suma(List<Cuota> l, java.util.function.Function<Cuota, BigDecimal> f) {
        return l.stream().map(f).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Transactional
    public ResultadoPrestamo registrar(PrestamoDatos d, String clave) {
        String idem = SoporteFinanzas.clave(clave);
        if (idem != null) {
            Optional<Prestamo> previo = prestamos.findByIdempotencia(idem);
            if (previo.isPresent()) {
                SoporteFinanzas.exigirSede(sedes, previo.get().getSedeId());
                return new ResultadoPrestamo(vista(previo.get()), true);
            }
        }
        String direccion = obligatorio(d.direccion(), "direccion", "Indique si el préstamo es RECIBIDO u OTORGADO");
        if (!Prestamo.RECIBIDO.equals(direccion) && !Prestamo.OTORGADO.equals(direccion)) {
            throw ErrorNegocio.validacion("direccion", "La dirección debe ser RECIBIDO u OTORGADO");
        }
        String contraparte = largo(obligatorio(d.contraparte(), "contraparte", "Indique la contraparte"), 200,
                "contraparte");
        BigDecimal capital = positivo(d.capital(), "capital");
        String modalidad = obligatorio(d.modalidad(), "modalidad", "Indique la modalidad");
        if (!MODALIDADES.contains(modalidad)) {
            throw ErrorNegocio.validacion("modalidad",
                    "La modalidad debe ser INTERES_MENSUAL, MONTO_FIJO, CRONOGRAMA o CUOTA_FIJA");
        }
        LocalDate desembolso = SoporteFinanzas.fecha(d.fechaDesembolso(), "fechaDesembolso");
        UUID sede = sedes.resolverParaEscribir(d.sedeId());
        String destino = obligatorio(d.destino(), "destino", "Indique el destino del desembolso");
        Lugar lugar = new Lugar(destino, sede, d.cajaId(), d.apartadoId(), d.cuentaId());
        dinero.validar(lugar, "destino");
        Interes pacto = null;
        if (Prestamo.INTERES_MENSUAL.equals(modalidad)) {
            pacto = pacto(d.interesTipo(), d.interes(), "interes");
        }
        List<Cuota> programadas = programar(modalidad, capital, d);

        Prestamo p = new Prestamo();
        p.setNumero(String.format("PR-%04d", siguienteNumero()));
        p.setDireccion(direccion);
        p.setContraparte(contraparte);
        p.setDocumento(largo(texto(d.documento()), 20, "documento"));
        p.setTelefono(largo(texto(d.telefono()), 30, "telefono"));
        p.setSedeId(sede);
        p.setFechaDesembolso(desembolso);
        p.setCapital(capital);
        p.setCapitalPendiente(capital);
        p.setModalidad(modalidad);
        if (Prestamo.MONTO_FIJO.equals(modalidad)) {
            p.setTotalDevolver(dinero(d.totalDevolver()));
            p.setFrecuencia(d.frecuencia());
            p.setSaltaDomingos(Boolean.TRUE.equals(d.saltaDomingos()));
        }
        if (Prestamo.CUOTA_FIJA.equals(modalidad)) {
            p.setTasaTipo(d.tasaTipo());
            p.setTasa(d.tasa());
            p.setCargosCuota(SoporteFinanzas.noNegativo(d.cargosCuota(), "cargosCuota"));
        }
        if (!programadas.isEmpty()) {
            p.setNumeroCuotas(programadas.size());
            p.setPrimerVencimiento(programadas.get(0).vencimiento());
        }
        p.setDestino(destino);
        p.setCajaId(d.cajaId());
        p.setApartadoId(d.apartadoId());
        p.setCuentaId(SoporteFinanzas.CUENTA.equals(destino) ? d.cuentaId() : null);
        p.setMedio(largo(texto(d.medio()), 60, "medio"));
        p.setReferencia(largo(texto(d.referencia()), 100, "referencia"));
        p.setNota(largo(texto(d.nota()), 300, "nota"));
        p.setIdempotencia(idem);
        try {
            p = prestamos.saveAndFlush(p);
        } catch (DataIntegrityViolationException e) {
            throw ErrorNegocio.conflicto("Ya se está procesando un préstamo con la misma clave de idempotencia");
        }
        for (Cuota c : programadas) {
            cuotas.save(new PrestamoCuota(p.getId(), c.numero(), null, c.vencimiento(), c.capital(), c.interes(),
                    c.cargos()));
        }
        if (pacto != null) {
            intereses.save(new Interes(p.getId(), desembolso, pacto.getTipo(), pacto.getValor(), LibroCuentas.usuario()));
        }
        Concepto concepto = p.recibido() ? Concepto.PRESTAMO_RECIBIDO : Concepto.PRESTAMO_OTORGADO;
        Registro r = dinero.mover(lugar, concepto, capital, desembolso, ORIGEN_DESEMBOLSO, p.getId(), p.getId(),
                contraparte, (p.recibido() ? "Préstamo recibido " : "Préstamo otorgado ") + p.getNumero() + " — "
                        + contraparte);
        if (r != null) {
            p.setMovimientoId(r.movimientoId());
            p.setSesionId(r.sesionId());
        }
        em.flush();
        if (p.interesMensual()) {
            recalcular(p);
        }
        return new ResultadoPrestamo(vista(p), false);
    }

    private static Interes pacto(String tipo, BigDecimal valor, String campo) {
        String t = obligatorio(tipo, "interesTipo", "Indique si el interés es MONTO o PORCENTAJE");
        if (!Interes.MONTO.equals(t) && !Interes.PORCENTAJE.equals(t)) {
            throw ErrorNegocio.validacion("interesTipo", "El interés debe ser MONTO o PORCENTAJE");
        }
        if (valor == null || valor.signum() < 0) {
            throw ErrorNegocio.validacion(campo, "Indique el interés mensual");
        }
        return new Interes(null, null, t, Interes.MONTO.equals(t) ? dinero(valor) : valor, null);
    }

    private long siguienteNumero() {
        Object valor = em.createNativeQuery("""
                        INSERT INTO secuencia (clave, valor) VALUES ('PRESTAMO', 1)
                        ON CONFLICT (clave) DO UPDATE SET valor = secuencia.valor + 1
                        RETURNING valor""").getSingleResult();
        return ((Number) valor).longValue();
    }

    /** Bloquea el préstamo y lo vuelve a leer: quien llama pudo cargarlo antes de que otro lo cambiara. */
    private Prestamo bloquear(UUID id) {
        Prestamo p = prestamos.bloquear(id)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Préstamo no encontrado"));
        em.refresh(p);
        return p;
    }

    /** Préstamo bloqueado de una sede del usuario, antes de mirar su estado. */
    private Prestamo propio(UUID id) {
        Prestamo p = bloquear(id);
        SoporteFinanzas.exigirSede(sedes, p.getSedeId());
        return p;
    }

    private static void exigirVigente(Prestamo p) {
        if (!p.vigente()) {
            throw ErrorNegocio.regla("PRESTAMO_NO_VIGENTE", "El préstamo " + p.getNumero() + " está "
                    + p.getEstado().toLowerCase());
        }
    }

    // =====================================================================
    // Períodos de interés mensual
    // =====================================================================

    /**
     * Materializa y recalcula los períodos hasta hoy: cada período toma el interés pactado vigente a su inicio
     * (monto fijo, o porcentaje del capital pendiente a su inicio). No hay período si a su inicio ya no se debe
     * capital. Un período con interés fijado por una cancelación lo conserva; uno que sobra se borra si no tiene
     * pagos ni condonaciones.
     */
    private void recalcular(Prestamo p) {
        if (!p.interesMensual() || Prestamo.ANULADO.equals(p.getEstado())) {
            return;
        }
        em.flush();
        LocalDate hasta = Fechas.hoy();
        Map<Integer, PrestamoCuota> existentes = new HashMap<>();
        cuotas.findByPrestamoIdAndReemplazadaFalseOrderByNumeroAsc(p.getId())
                .forEach(c -> existentes.put(c.getNumero(), c));
        List<PrestamoPago> vigentes = pagos.findByPrestamoIdOrderByFechaAscCreadoEnAsc(p.getId()).stream()
                .filter(PrestamoPago::vigente).toList();
        List<Interes> pactos = intereses.findByPrestamoIdOrderByDesdeAscRegistradoEnAsc(p.getId());
        int i = 0;
        for (; ; i++) {
            CalculoPrestamos.Periodo per = CalculoPrestamos.periodo(p.getFechaDesembolso(), i);
            if (per.inicio().isAfter(hasta)) {
                break;
            }
            // Capital pendiente al inicio del período: lo devuelto el mismo día de inicio cuenta en ese período
            BigDecimal devuelto = vigentes.stream().filter(x -> x.getFecha().isBefore(per.inicio()))
                    .map(PrestamoPago::getCapital).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal base = p.getCapital().subtract(devuelto);
            if (base.signum() <= 0) {
                break;
            }
            PrestamoCuota c = existentes.remove(i + 1);
            if (c == null) {
                c = cuotas.save(new PrestamoCuota(p.getId(), i + 1, per.inicio(), per.fin(), BigDecimal.ZERO,
                        BigDecimal.ZERO, BigDecimal.ZERO));
            }
            if (!c.isFijado()) {
                Interes vigente = vigenteEn(pactos, per.inicio());
                BigDecimal calculado = vigente == null ? BigDecimal.ZERO : vigente.porcentaje()
                        ? CalculoPrestamos.porcentaje(base, vigente.getValor()) : dinero(vigente.getValor());
                BigDecimal cubierto = c.getPagadoInteres().add(c.getCondonado());
                c.setInteres(calculado.max(cubierto));
            }
        }
        for (PrestamoCuota sobra : existentes.values()) {
            if (sobra.intacta() && !aplicaciones.existsByCuotaId(sobra.getId())) {
                cuotas.delete(sobra);
            } else {
                sobra.setInteres(sobra.getPagadoInteres().add(sobra.getCondonado()));
                sobra.setFijado(true);
            }
        }
        em.flush();
    }

    private static Interes vigenteEn(List<Interes> pactos, LocalDate fecha) {
        Interes r = null;
        for (Interes x : pactos) {
            if (!x.getDesde().isAfter(fecha)) {
                r = x;
            }
        }
        return r;
    }

    private List<PrestamoCuota> cuotasDe(Prestamo p) {
        return cuotas.findByPrestamoIdAndReemplazadaFalseOrderByNumeroAsc(p.getId());
    }

    // =====================================================================
    // Pagos y cobros
    // =====================================================================

    @Transactional
    public ResultadoPago pagar(UUID prestamoId, PagoDatos d, String clave) {
        String idem = SoporteFinanzas.clave(clave);
        if (idem != null) {
            Optional<PrestamoPago> previo = pagos.findByIdempotencia(idem);
            if (previo.isPresent()) {
                Prestamo p = prestamos.findById(previo.get().getPrestamoId()).orElseThrow();
                SoporteFinanzas.exigirSede(sedes, p.getSedeId());
                return new ResultadoPago(vista(previo.get()), vista(p), true);
            }
        }
        Prestamo p = propio(prestamoId);
        LocalDate fecha = SoporteFinanzas.fecha(d.fecha(), "fecha");
        exigirVigente(p);
        if (fecha.isBefore(p.getFechaDesembolso())) {
            throw ErrorNegocio.validacion("fecha", "La fecha del pago no puede ser anterior al desembolso");
        }
        String origen = obligatorio(d.origen(), "origen", "Indique el origen del dinero");
        Lugar lugar = new Lugar(origen, p.getSedeId(), d.cajaId(), d.apartadoId(), d.cuentaId());
        dinero.validar(lugar, "origen");

        PrestamoPago pago = new PrestamoPago();
        pago.setPrestamoId(p.getId());
        pago.setFecha(fecha);
        pago.setOrigen(origen);
        pago.setSedeId(p.getSedeId());
        pago.setCajaId(d.cajaId());
        pago.setApartadoId(SoporteFinanzas.FONDO.equals(origen) ? d.apartadoId() : null);
        pago.setCuentaId(SoporteFinanzas.CUENTA.equals(origen) ? d.cuentaId() : null);
        pago.setMedio(largo(texto(d.medio()), 60, "medio"));
        pago.setReferencia(largo(texto(d.referencia()), 100, "referencia"));
        pago.setIdempotencia(idem);
        if (p.interesMensual()) {
            pagarInteresMensual(p, pago, d);
        } else {
            pagarCuotas(p, pago, d);
        }
        // Dinero: interés y cargos por un lado, capital por otro
        BigDecimal interesYCargos = pago.getInteres().add(pago.getCargos());
        String etiqueta = (p.recibido() ? "Pago " : "Cobro ") + "de " + p.getNumero() + " — " + p.getContraparte();
        Registro ri = dinero.mover(lugar, p.recibido() ? Concepto.INTERES_PRESTAMO : Concepto.INTERES_COBRADO,
                interesYCargos, fecha, ORIGEN_PAGO, pago.getId(), pago.getId(), p.getContraparte(), etiqueta + " (interés)");
        Registro rc = dinero.mover(lugar, p.recibido() ? Concepto.PAGO_PRESTAMO : Concepto.COBRO_PRESTAMO,
                pago.getCapital(), fecha, ORIGEN_PAGO, pago.getId(), pago.getId(), p.getContraparte(),
                etiqueta + " (capital)");
        pago.setMovInteresId(ri == null ? null : ri.movimientoId());
        pago.setMovCapitalId(rc == null ? null : rc.movimientoId());
        em.flush();
        actualizarEstado(p);
        return new ResultadoPago(vista(pago), vista(p), false);
    }

    private PrestamoPago guardar(PrestamoPago pago) {
        try {
            return pagos.saveAndFlush(pago);
        } catch (DataIntegrityViolationException e) {
            throw ErrorNegocio.conflicto("Ya se está procesando un pago con la misma clave de idempotencia");
        }
    }

    private void pagarInteresMensual(Prestamo p, PrestamoPago pago, PagoDatos d) {
        LocalDate fecha = pago.getFecha();
        BigDecimal capital = SoporteFinanzas.noNegativo(d.capital(), "capital");
        recalcular(p);
        if (capital.compareTo(p.getCapitalPendiente()) > 0) {
            throw ErrorNegocio.regla("PAGO_EXCEDE_DEUDA", "El capital de " + capital + " supera el capital pendiente de "
                    + p.getCapitalPendiente()).con("pendiente", p.getCapitalPendiente());
        }
        List<PrestamoCuota> periodos = cuotasDe(p);
        PrestamoCuota actual = periodos.stream()
                .filter(c -> !c.getInicio().isAfter(fecha) && c.getVencimiento().isAfter(fecha)).findFirst()
                .orElse(null);
        boolean cancela = capital.signum() > 0 && capital.compareTo(p.getCapitalPendiente()) == 0;
        BigDecimal interes = d.interes() == null ? null : SoporteFinanzas.noNegativo(d.interes(), "interes");
        String eleccion = texto(d.eleccion());
        PrestamoCuota fijada = null;
        if (cancela && actual != null) {
            if (eleccion == null) {
                throw ErrorNegocio.validacion("eleccion", "Al devolver todo el capital indique cómo se cobra el "
                        + "interés del período en curso: COMPLETO, PROPORCIONAL o SIN_INTERES");
            }
            BigDecimal normal = actual.getInteres();
            BigDecimal nuevo = switch (eleccion) {
                case COMPLETO -> normal;
                case PROPORCIONAL -> CalculoPrestamos.proporcional(normal, actual.getInicio(), actual.getVencimiento(),
                        fecha);
                case SIN_INTERES -> BigDecimal.ZERO.setScale(2);
                default -> throw ErrorNegocio.validacion("eleccion",
                        "La elección debe ser COMPLETO, PROPORCIONAL o SIN_INTERES");
            };
            actual.setInteres(nuevo.max(actual.getPagadoInteres().add(actual.getCondonado())));
            actual.setFijado(true);
            fijada = actual;
            if (interes == null) {
                interes = actual.pendienteInteres();
            }
            pago.setEleccion(eleccion);
        } else if (eleccion != null && !cancela) {
            throw ErrorNegocio.validacion("eleccion", "La elección solo aplica al devolver todo el capital");
        }
        if (interes == null) {
            interes = BigDecimal.ZERO.setScale(2);
        }
        if (d.monto() != null && dinero(d.monto()).compareTo(interes.add(capital)) != 0) {
            throw ErrorNegocio.validacion("monto", "El monto debe ser la suma del interés y el capital");
        }
        if (interes.add(capital).signum() <= 0) {
            throw ErrorNegocio.validacion("monto", "Indique el interés o el capital que se paga");
        }
        List<PrestamoCuota> alcanzables = periodos.stream().filter(c -> !c.getInicio().isAfter(fecha)).toList();
        BigDecimal permitido = alcanzables.stream().map(PrestamoCuota::pendienteInteres)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (interes.compareTo(permitido) > 0) {
            throw ErrorNegocio.regla("PAGO_EXCEDE_DEUDA", "El interés de " + interes + " supera el interés pendiente "
                    + "hasta el período en curso (" + permitido + ")").con("pendiente", permitido);
        }
        pago.setMonto(interes.add(capital));
        pago.setInteres(interes);
        pago.setCapital(capital);
        guardar(pago);
        BigDecimal resto = interes;
        boolean fijadaAplicada = false;
        for (PrestamoCuota c : alcanzables) {
            BigDecimal parte = resto.min(c.pendienteInteres());
            boolean fija = c == fijada;
            if (parte.signum() > 0 || fija) {
                c.aplicar(BigDecimal.ZERO, parte.max(BigDecimal.ZERO), BigDecimal.ZERO);
                aplicaciones.save(new Aplicacion(pago.getId(), c.getId(), BigDecimal.ZERO, parte.max(BigDecimal.ZERO),
                        BigDecimal.ZERO, fija));
                fijadaAplicada |= fija;
                resto = resto.subtract(parte.max(BigDecimal.ZERO));
            }
        }
        if (fijada != null && !fijadaAplicada) {
            aplicaciones.save(new Aplicacion(pago.getId(), fijada.getId(), BigDecimal.ZERO, BigDecimal.ZERO,
                    BigDecimal.ZERO, true));
        }
        p.setCapitalPendiente(p.getCapitalPendiente().subtract(capital));
        recalcular(p);
        if (cancela) {
            BigDecimal pendiente = cuotasDe(p).stream().map(PrestamoCuota::pendienteInteres)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            if (pendiente.signum() > 0) {
                throw ErrorNegocio.regla("INTERES_PENDIENTE", "Para cancelar el préstamo falta pagar o condonar "
                        + pendiente + " de interés de períodos anteriores").con("monto", pendiente);
            }
        }
    }

    private void pagarCuotas(Prestamo p, PrestamoPago pago, PagoDatos d) {
        BigDecimal monto = positivo(d.monto(), "monto");
        List<PrestamoCuota> lista = cuotasDe(p);
        BigDecimal pendiente = lista.stream().map(PrestamoCuota::pendiente).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (monto.compareTo(pendiente) > 0) {
            throw ErrorNegocio.regla("PAGO_EXCEDE_DEUDA", "El pago de " + monto + " supera lo pendiente ("
                    + pendiente + ")").con("pendiente", pendiente);
        }
        if (texto(d.eleccion()) != null) {
            throw ErrorNegocio.validacion("eleccion", "La elección solo aplica a préstamos con interés mensual");
        }
        pago.setMonto(monto);
        guardar(pago);
        BigDecimal resto = monto;
        BigDecimal cargos = BigDecimal.ZERO;
        BigDecimal interes = BigDecimal.ZERO;
        BigDecimal capital = BigDecimal.ZERO;
        for (PrestamoCuota c : lista) {
            if (resto.signum() == 0) {
                break;
            }
            if (c.pendiente().signum() <= 0) {
                continue;
            }
            BigDecimal pc = resto.min(c.pendienteCargos().max(BigDecimal.ZERO));
            resto = resto.subtract(pc);
            BigDecimal pi = resto.min(c.pendienteInteres().max(BigDecimal.ZERO));
            resto = resto.subtract(pi);
            BigDecimal pk = resto.min(c.pendienteCapital().max(BigDecimal.ZERO));
            resto = resto.subtract(pk);
            c.aplicar(pc, pi, pk);
            aplicaciones.save(new Aplicacion(pago.getId(), c.getId(), pc, pi, pk, false));
            cargos = cargos.add(pc);
            interes = interes.add(pi);
            capital = capital.add(pk);
        }
        pago.setCargos(cargos);
        pago.setInteres(interes);
        pago.setCapital(capital);
        p.setCapitalPendiente(p.getCapitalPendiente().subtract(capital));
    }

    /** CANCELADO si no queda capital ni interés ni cargos pendientes; VIGENTE si vuelve a deberse algo. */
    private void actualizarEstado(Prestamo p) {
        if (Prestamo.ANULADO.equals(p.getEstado())) {
            return;
        }
        BigDecimal pendiente = cuotasDe(p).stream().map(PrestamoCuota::pendiente)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        boolean saldado = p.getCapitalPendiente().signum() <= 0 && pendiente.signum() <= 0;
        p.setEstado(saldado ? Prestamo.CANCELADO : Prestamo.VIGENTE);
    }

    @Transactional
    public PagoVista anularPago(UUID pagoId, String motivo, UUID cajaId) {
        PrestamoPago encontrado = pagos.findById(pagoId).orElseThrow(() -> ErrorNegocio.noEncontrado("Pago no encontrado"));
        Prestamo p = propio(encontrado.getPrestamoId());
        String razon = largo(obligatorio(motivo, "motivo", "El motivo de anulación es obligatorio"), 300, "motivo");
        PrestamoPago pago = pagos.bloquear(pagoId).orElseThrow();
        // Se leyó antes de bloquear el préstamo: otra persona pudo anularlo mientras tanto.
        em.refresh(pago);
        if (!pago.vigente()) {
            throw ErrorNegocio.conflicto("El pago ya está anulado");
        }
        if (Prestamo.ANULADO.equals(p.getEstado())) {
            throw ErrorNegocio.regla("PRESTAMO_NO_VIGENTE", "El préstamo está anulado");
        }
        dinero.exigirDisponible(pago.getOrigen());
        for (Aplicacion a : aplicaciones.findByPagoId(pago.getId())) {
            cuotas.findById(a.getCuotaId()).ifPresent(c -> {
                c.aplicar(a.getCargos().negate(), a.getInteres().negate(), a.getCapital().negate());
                if (a.isFijo()) {
                    c.setFijado(false);
                }
            });
        }
        p.setCapitalPendiente(p.getCapitalPendiente().add(pago.getCapital()));
        pago.anular(razon, LibroCuentas.usuario());
        Lugar lugar = new Lugar(pago.getOrigen(), pago.getSedeId(), pago.getCajaId(), pago.getApartadoId(),
                pago.getCuentaId());
        String texto = "Anulación del " + ((p.recibido() ? "pago" : "cobro") + " de " + p.getNumero() + ": " + razon);
        dinero.revertir(lugar, pago.getMovInteresId(), cajaId, ORIGEN_ANULACION_PAGO, texto);
        dinero.revertir(lugar, pago.getMovCapitalId(), cajaId, ORIGEN_ANULACION_PAGO, texto);
        em.flush();
        recalcular(p);
        p.setEstado(Prestamo.VIGENTE);
        actualizarEstado(p);
        return vista(pago);
    }

    // =====================================================================
    // Condonación, reprogramación, cambio de interés y anulación
    // =====================================================================

    @Transactional
    public PrestamoVista condonar(UUID prestamoId, CondonacionDatos d) {
        Prestamo p = propio(prestamoId);
        String nota = largo(obligatorio(d.nota(), "nota", "La nota de la condonación es obligatoria"), 300, "nota");
        exigirVigente(p);
        recalcular(p);
        if (d.cuotaId() == null) {
            throw ErrorNegocio.validacion("cuotaId", "Indique la cuota o el período");
        }
        PrestamoCuota c = cuotasDe(p).stream().filter(x -> x.getId().equals(d.cuotaId())).findFirst()
                .orElseThrow(() -> ErrorNegocio.validacion("cuotaId", "La cuota no es de este préstamo"));
        BigDecimal pendiente = c.pendienteInteres();
        BigDecimal monto = d.monto() == null ? pendiente : positivo(d.monto(), "monto");
        if (monto.signum() <= 0 || monto.compareTo(pendiente) > 0) {
            throw ErrorNegocio.validacion("monto", "Se puede condonar hasta " + pendiente + " de interés");
        }
        c.condonar(monto);
        eventos.save(new Evento(p.getId(), "CONDONACION", c.getId(), monto, "Cuota " + c.getNumero() + ": " + nota,
                LibroCuentas.usuario()));
        em.flush();
        actualizarEstado(p);
        return vista(p);
    }

    @Transactional
    public PrestamoVista reprogramar(UUID prestamoId, ReprogramacionDatos d) {
        Prestamo p = propio(prestamoId);
        exigirVigente(p);
        if (p.interesMensual()) {
            throw ErrorNegocio.regla("REPROGRAMACION_NO_APLICA",
                    "Un préstamo con interés mensual no tiene cuotas: cambie su interés pactado");
        }
        List<PrestamoCuota> actuales = cuotasDe(p);
        List<PrestamoCuota> reemplazar = actuales.stream().filter(PrestamoCuota::intacta).toList();
        if (reemplazar.isEmpty()) {
            throw ErrorNegocio.regla("SIN_CUOTAS_REPROGRAMABLES", "Todas las cuotas tienen pagos");
        }
        BigDecimal capital = reemplazar.stream().map(PrestamoCuota::getCapital).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<Cuota> nuevas = CalculoPrestamos.cronograma(capital, filas(d.cuotas()));
        String detalle = reemplazar.stream().map(c -> c.getNumero() + ": " + c.getVencimiento() + " capital "
                + c.getCapital() + " interés " + c.getInteres() + " cargos " + c.getCargos())
                .collect(Collectors.joining("; "));
        reemplazar.forEach(c -> c.setReemplazada(true));
        em.flush();
        int base = actuales.stream().filter(c -> !c.isReemplazada()).mapToInt(PrestamoCuota::getNumero).max()
                .orElse(0);
        for (Cuota c : nuevas) {
            cuotas.save(new PrestamoCuota(p.getId(), base + c.numero(), null, c.vencimiento(), c.capital(),
                    c.interes(), c.cargos()));
        }
        String nota = texto(d.nota());
        eventos.save(new Evento(p.getId(), "REPROGRAMACION", null, capital, largo("Cuotas reemplazadas: " + detalle
                + (nota == null ? "" : ". " + nota), 1000, "nota"), LibroCuentas.usuario()));
        em.flush();
        actualizarEstado(p);
        return vista(p);
    }

    @Transactional
    public PrestamoVista cambiarInteres(UUID prestamoId, InteresDatos d) {
        Prestamo p = propio(prestamoId);
        exigirVigente(p);
        if (!p.interesMensual()) {
            throw ErrorNegocio.regla("CAMBIO_INTERES_NO_APLICA",
                    "Solo se cambia el interés pactado de los préstamos con interés mensual; reprograme las cuotas");
        }
        Interes nuevo = pacto(d.tipo(), d.valor(), "valor");
        LocalDate hoy = Fechas.hoy();
        LocalDate desde = CalculoPrestamos.periodosHasta(p.getFechaDesembolso(), hoy).stream()
                .reduce((a, b) -> b).map(CalculoPrestamos.Periodo::fin).orElse(p.getFechaDesembolso());
        List<Interes> pactos = intereses.findByPrestamoIdOrderByDesdeAscRegistradoEnAsc(p.getId());
        Interes anterior = vigenteEn(pactos, desde);
        intereses.save(new Interes(p.getId(), desde, nuevo.getTipo(), nuevo.getValor(), LibroCuentas.usuario()));
        String nota = texto(d.nota());
        eventos.save(new Evento(p.getId(), "CAMBIO_INTERES", null, nuevo.getValor(), largo("Interés "
                + (anterior == null ? "-" : anterior.getValor() + " " + anterior.getTipo()) + " → " + nuevo.getValor()
                + " " + nuevo.getTipo() + " desde el período que empieza el " + desde
                + (nota == null ? "" : ". " + nota), 1000, "nota"), LibroCuentas.usuario()));
        em.flush();
        recalcular(p);
        return vista(p);
    }

    @Transactional
    public PrestamoVista anular(UUID prestamoId, String motivo, UUID cajaId) {
        Prestamo p = propio(prestamoId);
        String razon = largo(obligatorio(motivo, "motivo", "El motivo de anulación es obligatorio"), 300, "motivo");
        if (Prestamo.ANULADO.equals(p.getEstado())) {
            throw ErrorNegocio.conflicto("El préstamo ya está anulado");
        }
        if (pagos.findByPrestamoIdOrderByFechaAscCreadoEnAsc(p.getId()).stream().anyMatch(PrestamoPago::vigente)) {
            throw ErrorNegocio.regla("PRESTAMO_CON_PAGOS", "El préstamo " + p.getNumero()
                    + " tiene pagos vigentes: anúlelos primero");
        }
        dinero.exigirDisponible(p.getDestino());
        Lugar lugar = new Lugar(p.getDestino(), p.getSedeId(), p.getCajaId(), p.getApartadoId(), p.getCuentaId());
        dinero.revertir(lugar, p.getMovimientoId(), cajaId, ORIGEN_ANULACION,
                "Anulación del préstamo " + p.getNumero() + ": " + razon);
        p.anular(razon, LibroCuentas.usuario());
        eventos.save(new Evento(p.getId(), "ANULACION", null, p.getCapital(), razon, LibroCuentas.usuario()));
        em.flush();
        return vista(p);
    }

    // =====================================================================
    // Compras financiadas
    // =====================================================================

    private ComprasConsulta comprasConsulta() {
        ComprasConsulta c = comprasConsulta.getIfAvailable();
        if (c == null) {
            throw ErrorNegocio.regla("COMPRAS_NO_DISPONIBLE", "Vincular compras requiere el módulo de compras");
        }
        return c;
    }

    @Transactional
    public PrestamoVista vincularCompra(UUID prestamoId, CompraDatos d) {
        Prestamo p = propio(prestamoId);
        if (!p.recibido()) {
            throw ErrorNegocio.regla("PRESTAMO_NO_RECIBIDO", "Solo los préstamos recibidos financian compras");
        }
        if (Prestamo.ANULADO.equals(p.getEstado())) {
            throw ErrorNegocio.regla("PRESTAMO_NO_VIGENTE", "El préstamo está anulado");
        }
        if (d.compraId() == null) {
            throw ErrorNegocio.validacion("compraId", "Indique la compra");
        }
        BigDecimal monto = positivo(d.monto(), "monto");
        ComprasConsulta consulta = comprasConsulta();
        ComprasConsulta.Compra compra = consulta.compra(d.compraId()).filter(x -> sedes.visible(x.sedeId()))
                .orElseThrow(() -> ErrorNegocio.validacion("compraId", "Compra no encontrada"));
        if (compra.anulada()) {
            throw ErrorNegocio.validacion("compraId", "La compra está anulada");
        }
        BigDecimal asignado = asignado(p, consulta, d.compraId());
        BigDecimal disponible = p.getCapital().subtract(asignado);
        if (monto.compareTo(disponible) > 0) {
            throw ErrorNegocio.regla("ASIGNACION_EXCEDE_CAPITAL", "Del préstamo quedan " + disponible
                    + " sin asignar").con("disponible", disponible);
        }
        Compra vinculo = compras.findById(new CompraClave(p.getId(), d.compraId())).orElse(null);
        if (vinculo == null) {
            compras.save(new Compra(p.getId(), d.compraId(), monto));
        } else {
            vinculo.setMonto(monto);
        }
        em.flush();
        return vista(p);
    }

    /** Lo asignado a compras no anuladas, sin contar la compra indicada. */
    private BigDecimal asignado(Prestamo p, ComprasConsulta consulta, UUID excepto) {
        return compras.findByPrestamoId(p.getId()).stream().filter(c -> !c.getCompraId().equals(excepto))
                .filter(c -> consulta.compra(c.getCompraId()).map(x -> !x.anulada()).orElse(false))
                .map(Compra::getMonto).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Transactional
    public PrestamoVista desvincularCompra(UUID prestamoId, UUID compraId) {
        Prestamo p = propio(prestamoId);
        Compra vinculo = compras.findById(new CompraClave(p.getId(), compraId))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("La compra no está vinculada al préstamo"));
        compras.delete(vinculo);
        em.flush();
        return vista(p);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Financiamiento> prestamosDe(UUID compraId) {
        return compras.findByCompraId(compraId).stream()
                .map(c -> prestamos.findById(c.getPrestamoId())
                        .filter(p -> sedes.visible(p.getSedeId())).filter(p -> !Prestamo.ANULADO.equals(p.getEstado()))
                        .map(p -> new Financiamiento(p.getId(), p.getNumero(), p.getContraparte(), c.getMonto()))
                        .orElse(null))
                .filter(java.util.Objects::nonNull).toList();
    }

    // =====================================================================
    // Consultas
    // =====================================================================

    @Transactional
    public PrestamoVista consultar(UUID id) {
        Prestamo p = prestamos.findById(id).filter(x -> sedes.visible(x.getSedeId()))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Préstamo no encontrado"));
        if (p.interesMensual() && p.vigente()) {
            p = bloquear(id);
            recalcular(p);
        }
        return vista(p);
    }

    @Transactional
    public ListaPrestamos listar(String direccion, String estado, String contraparte) {
        String t = texto(contraparte);
        List<ResumenPrestamo> lista = new ArrayList<>();
        for (Prestamo p : prestamos.buscar(texto(direccion), texto(estado), t == null ? null
                : "%" + t.toLowerCase() + "%")) {
            if (!sedes.visible(p.getSedeId())) {
                continue;
            }
            if (p.interesMensual() && p.vigente()) {
                recalcular(bloquear(p.getId()));
            }
            Totales tot = totales(p, cuotasDe(p));
            lista.add(new ResumenPrestamo(p.getId(), p.getNumero(), p.getDireccion(), p.getContraparte(),
                    p.getModalidad(), p.getEstado(), p.getFechaDesembolso(), p.getCapital(), tot.capital(),
                    tot.interes(), tot.total(), tot.proximo()));
        }
        return new ListaPrestamos(lista,
                lista.stream().map(ResumenPrestamo::capitalPendiente).reduce(BigDecimal.ZERO, BigDecimal::add),
                lista.stream().map(ResumenPrestamo::interesPendiente).reduce(BigDecimal.ZERO, BigDecimal::add),
                lista.stream().map(ResumenPrestamo::totalPendiente).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    /** Vencimientos de las sedes del usuario. */
    @Transactional
    public List<Vencimiento> vencimientosVisibles(Integer dias) {
        return vencimientos(dias).stream().filter(v -> sedes.visible(v.sedeId())).toList();
    }

    /** Vencimientos de todas las sedes, para los avisos. */
    @Transactional
    public List<Vencimiento> vencimientos(Integer dias) {
        int d = dias == null ? 7 : Math.max(0, dias);
        LocalDate hoy = Fechas.hoy();
        LocalDate limite = hoy.plusDays(d);
        List<Vencimiento> r = new ArrayList<>();
        for (Prestamo p : prestamos.findByEstado(Prestamo.VIGENTE)) {
            if (p.interesMensual()) {
                recalcular(bloquear(p.getId()));
            }
            for (PrestamoCuota c : cuotasDe(p)) {
                if (c.pendiente().signum() > 0 && !c.getVencimiento().isAfter(limite)) {
                    r.add(new Vencimiento(p.getId(), p.getNumero(), p.getContraparte(), p.getDireccion(), c.getId(),
                            c.getNumero(), c.getVencimiento(), c.pendiente(), c.getVencimiento().isBefore(hoy),
                            p.getSedeId()));
                }
            }
        }
        r.sort(Comparator.comparing(Vencimiento::vencimiento).thenComparing(Vencimiento::numero));
        return r;
    }

    @Transactional(readOnly = true)
    public ResumenIntereses intereses(LocalDate desde, LocalDate hasta) {
        LocalDate h = hasta == null ? Fechas.hoy() : hasta;
        LocalDate d = desde == null ? h.withDayOfMonth(1) : desde;
        if (h.isBefore(d)) {
            throw ErrorNegocio.validacion("hasta", "El rango de fechas no es válido");
        }
        Map<UUID, BigDecimal[]> porPrestamo = new java.util.LinkedHashMap<>();
        for (PrestamoPago pago : pagos.vigentesEntre(d, h)) {
            porPrestamo.computeIfAbsent(pago.getPrestamoId(), k -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
            BigDecimal[] v = porPrestamo.get(pago.getPrestamoId());
            v[0] = v[0].add(pago.getInteres());
            v[1] = v[1].add(pago.getCargos());
        }
        BigDecimal pagado = BigDecimal.ZERO;
        BigDecimal cargos = BigDecimal.ZERO;
        BigDecimal cobrado = BigDecimal.ZERO;
        List<InteresPrestamo> detalle = new ArrayList<>();
        for (Map.Entry<UUID, BigDecimal[]> e : porPrestamo.entrySet()) {
            Prestamo p = prestamos.findById(e.getKey()).orElseThrow();
            if (Prestamo.ANULADO.equals(p.getEstado()) || !sedes.visible(p.getSedeId())) {
                continue;
            }
            BigDecimal[] v = e.getValue();
            if (p.recibido()) {
                pagado = pagado.add(v[0]);
                cargos = cargos.add(v[1]);
            } else {
                cobrado = cobrado.add(v[0]).add(v[1]);
            }
            detalle.add(new InteresPrestamo(p.getId(), p.getNumero(), p.getContraparte(), p.getDireccion(), v[0], v[1]));
        }
        return new ResumenIntereses(d, h, cero(pagado), cero(cargos), cero(cobrado), detalle);
    }

    // =====================================================================
    // Vistas
    // =====================================================================

    private record Totales(BigDecimal capital, BigDecimal interes, BigDecimal cargos, BigDecimal total,
                           LocalDate proximo) {}

    private Totales totales(Prestamo p, List<PrestamoCuota> lista) {
        if (Prestamo.ANULADO.equals(p.getEstado())) {
            BigDecimal z = BigDecimal.ZERO.setScale(2);
            return new Totales(z, z, z, z, null);
        }
        BigDecimal interes = lista.stream().map(PrestamoCuota::pendienteInteres).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal cargos = lista.stream().map(PrestamoCuota::pendienteCargos).reduce(BigDecimal.ZERO, BigDecimal::add);
        LocalDate proximo = lista.stream().filter(c -> c.pendiente().signum() > 0).map(PrestamoCuota::getVencimiento)
                .min(Comparator.naturalOrder()).orElse(null);
        BigDecimal capital = p.getCapitalPendiente();
        return new Totales(capital, interes, cargos, capital.add(interes).add(cargos), proximo);
    }

    private PrestamoVista vista(Prestamo p) {
        LocalDate hoy = Fechas.hoy();
        List<PrestamoCuota> todas = cuotas.findByPrestamoIdOrderByNumeroAsc(p.getId());
        List<PrestamoCuota> vigentes = todas.stream().filter(c -> !c.isReemplazada()).toList();
        Map<UUID, Integer> numeros = todas.stream().collect(Collectors.toMap(PrestamoCuota::getId,
                PrestamoCuota::getNumero));
        Totales tot = totales(p, vigentes);
        List<CompraVista> vinculadas = new ArrayList<>();
        ComprasConsulta consulta = comprasConsulta.getIfAvailable();
        BigDecimal asignado = BigDecimal.ZERO;
        for (Compra c : compras.findByPrestamoId(p.getId())) {
            Optional<ComprasConsulta.Compra> x = consulta == null ? Optional.empty() : consulta.compra(c.getCompraId());
            boolean anulada = x.map(ComprasConsulta.Compra::anulada).orElse(false);
            if (!anulada) {
                asignado = asignado.add(c.getMonto());
            }
            // De una compra de otra sede solo se cuenta lo asignado, para que cuadre lo disponible del préstamo
            x = x.filter(v -> sedes.visible(v.sedeId()));
            vinculadas.add(new CompraVista(c.getCompraId(), c.getMonto(), x.map(ComprasConsulta.Compra::fecha)
                    .orElse(null), x.map(ComprasConsulta.Compra::total).orElse(null),
                    x.map(ComprasConsulta.Compra::proveedor).orElse(null), anulada));
        }
        BigDecimal tem = p.getTasa() == null ? null : CalculoPrestamos.tem(p.getTasaTipo(), p.getTasa())
                .multiply(BigDecimal.valueOf(100)).setScale(4, RoundingMode.HALF_UP);
        return new PrestamoVista(p.getId(), p.getNumero(), p.getDireccion(), p.getContraparte(), p.getDocumento(),
                p.getTelefono(), p.getSedeId(), p.getFechaDesembolso(), p.getCapital(), p.getCapitalPendiente(),
                p.getModalidad(), p.getTotalDevolver(), p.getFrecuencia(), p.isSaltaDomingos(), p.getTasaTipo(),
                p.getTasa(), tem, p.getCargosCuota(), p.getNumeroCuotas(), p.getPrimerVencimiento(), p.getDestino(),
                p.getCajaId(), p.getApartadoId(), p.getCuentaId(), p.getMedio(), p.getReferencia(), p.getEstado(),
                p.getNota(), p.getMotivoAnulacion(), tot.interes(), tot.cargos(), tot.total(), tot.proximo(),
                p.recibido() ? asignado : null, p.recibido() ? p.getCapital().subtract(asignado) : null,
                vigentes.stream().map(c -> vista(c, hoy)).toList(),
                todas.stream().filter(PrestamoCuota::isReemplazada).map(c -> vista(c, hoy)).toList(),
                pagos.findByPrestamoIdOrderByFechaAscCreadoEnAsc(p.getId()).stream().map(x -> vista(x, numeros))
                        .toList(),
                eventos.findByPrestamoIdOrderByRegistradoEnAsc(p.getId()).stream().map(e -> new EventoVista(e.getId(),
                        e.getTipo(), e.getCuotaId(), e.getMonto(), e.getDetalle(), e.getUsuarioId(),
                        e.getRegistradoEn())).toList(),
                intereses.findByPrestamoIdOrderByDesdeAscRegistradoEnAsc(p.getId()).stream()
                        .map(i -> new InteresVista(i.getDesde(), i.getTipo(), i.getValor())).toList(),
                vinculadas);
    }

    private static CuotaVista vista(PrestamoCuota c, LocalDate hoy) {
        return new CuotaVista(c.getId(), c.getNumero(), c.getInicio(), c.getVencimiento(), c.getCapital(),
                c.getInteres(), c.getCargos(), c.total(), c.getPagadoCapital(), c.getPagadoInteres(),
                c.getPagadoCargos(), c.getCondonado(), c.pendiente(), c.estado(hoy), c.isFijado());
    }

    private PagoVista vista(PrestamoPago x) {
        Map<UUID, Integer> numeros = cuotas.findByPrestamoIdOrderByNumeroAsc(x.getPrestamoId()).stream()
                .collect(Collectors.toMap(PrestamoCuota::getId, PrestamoCuota::getNumero));
        return vista(x, numeros);
    }

    private PagoVista vista(PrestamoPago x, Map<UUID, Integer> numeros) {
        List<AplicacionVista> apl = aplicaciones.findByPagoId(x.getId()).stream()
                .map(a -> new AplicacionVista(a.getCuotaId(), numeros.getOrDefault(a.getCuotaId(), 0), a.getCargos(),
                        a.getInteres(), a.getCapital())).toList();
        return new PagoVista(x.getId(), x.getPrestamoId(), x.getFecha(), x.getMonto(), x.getCargos(), x.getInteres(),
                x.getCapital(), x.getEleccion(), x.getOrigen(), x.getCajaId(), x.getApartadoId(), x.getCuentaId(),
                x.getMedio(), x.getReferencia(), x.getEstado(), x.getMotivoAnulacion(), x.getCreadoPor(),
                x.getCreadoEn(), apl);
    }
}
