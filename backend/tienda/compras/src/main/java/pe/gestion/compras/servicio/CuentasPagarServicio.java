package pe.gestion.compras.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;

import com.fasterxml.jackson.annotation.JsonInclude;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.OperacionesCompraCaja;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.compras.datos.AbonoAplicacion;
import pe.gestion.compras.datos.AbonoProveedor;
import pe.gestion.compras.datos.Compra;
import pe.gestion.compras.datos.DocumentoPagar;
import pe.gestion.compras.datos.Proveedor;
import pe.gestion.compras.datos.RepositoriosCompras.AbonoAplicacionRepositorio;
import pe.gestion.compras.datos.RepositoriosCompras.AbonoRepositorio;
import pe.gestion.compras.datos.RepositoriosCompras.DocumentoPagarRepositorio;
import pe.gestion.compras.datos.RepositoriosCompras.ProveedorRepositorio;
import pe.gestion.compras.servicio.SoporteCompras.PagoDatos;
import pe.gestion.compras.servicio.SoporteCompras.Registro;

/**
 * Cuentas por pagar a proveedores: documentos por compras a crédito y deuda inicial, abonos desde la caja, el fondo o
 * un medio externo, anulación de abonos, estado de cuenta, antigüedad y vencimientos. Las operaciones de un proveedor
 * se serializan bloqueando su fila.
 */
@Service
public class CuentasPagarServicio {

    public record DocumentoVista(UUID id, UUID sedeId, UUID proveedorId, String proveedor, UUID compraId,
                                 LocalDate emision, LocalDate vencimiento, BigDecimal monto, BigDecimal saldo,
                                 String estado, String nota, long diasVencidos) {}

    public record DeudaInicialDatos(UUID sedeId, UUID proveedorId, BigDecimal monto, LocalDate emision,
                                    LocalDate vencimiento, String nota) {}

    public record AbonoDatos(UUID proveedorId, UUID sedeId, String origen, BigDecimal monto, String medio,
                             String referencia, UUID cajaId, UUID apartadoId, LocalDate fecha, String nota,
                             List<UUID> documentos, UUID cuentaId) {}

    public record AplicacionVista(UUID documentoId, UUID compraId, BigDecimal monto) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AbonoVista(UUID id, UUID sedeId, UUID proveedorId, String proveedor, LocalDate fecha,
                             BigDecimal monto, String origen, String medio, String referencia, UUID sesionId,
                             UUID apartadoId, UUID movimientoId, UUID cuentaId, String nota, String estado,
                             String motivoAnulacion,
                             UUID anuladoPor, OffsetDateTime anuladoEn, BigDecimal deudaProveedor,
                             List<AplicacionVista> aplicaciones) {}

    public record ResultadoAbono(AbonoVista abono, boolean repetido) {}

    public record MovimientoCuenta(LocalDate fecha, String tipo, UUID id, UUID compraId, String origen,
                                   BigDecimal cargo, BigDecimal abono, String estado, boolean anulado) {}

    public record EstadoCuenta(UUID proveedorId, String proveedor, LocalDate desde, LocalDate hasta,
                               BigDecimal deudaInicial, List<MovimientoCuenta> movimientos, BigDecimal cargos,
                               BigDecimal abonos, BigDecimal deudaFinal, BigDecimal deudaActual,
                               List<DocumentoVista> pendientes) {}

    public record Tramos(BigDecimal porVencer, BigDecimal de1a30, BigDecimal de31a60, BigDecimal de61a90,
                         BigDecimal masDe90, BigDecimal total) {}

    public record AntiguedadProveedor(UUID proveedorId, String proveedor, Tramos tramos) {}

    public record Antiguedad(UUID sedeId, LocalDate corte, Tramos totales, List<AntiguedadProveedor> proveedores) {}

    private static final BigDecimal CERO = SoporteCompras.CERO;

    @PersistenceContext
    private EntityManager em;

    private final DocumentoPagarRepositorio documentos;
    private final AbonoRepositorio abonos;
    private final AbonoAplicacionRepositorio aplicaciones;
    private final ProveedorRepositorio proveedores;
    private final SoporteCompras soporte;
    private final SedeConsulta sedes;

    CuentasPagarServicio(DocumentoPagarRepositorio documentos, AbonoRepositorio abonos,
                         AbonoAplicacionRepositorio aplicaciones, ProveedorRepositorio proveedores,
                         SoporteCompras soporte, SedeConsulta sedes) {
        this.documentos = documentos;
        this.abonos = abonos;
        this.aplicaciones = aplicaciones;
        this.proveedores = proveedores;
        this.soporte = soporte;
        this.sedes = sedes;
    }

    /** Bloquea la fila del proveedor: serializa compras a crédito, abonos y anulaciones del proveedor. */
    private Proveedor bloquear(UUID proveedorId, String campo) {
        if (proveedorId == null) {
            throw ErrorNegocio.validacion(campo, "Indique el proveedor");
        }
        Proveedor p = em.find(Proveedor.class, proveedorId, LockModeType.PESSIMISTIC_WRITE);
        if (p == null) {
            throw ErrorNegocio.validacion(campo, "Proveedor no encontrado");
        }
        return p;
    }

    // ---------- Integración con compras ----------

    /** Para una compra a crédito que además paga una parte: el proveedor se bloquea antes de mover el dinero. */
    void bloquearProveedor(UUID proveedorId) {
        bloquear(proveedorId, "proveedorId");
    }

    DocumentoPagar generarDeCompra(Compra c, Proveedor p) {
        bloquear(p.getId(), "proveedorId");
        DocumentoPagar d = new DocumentoPagar();
        d.setSedeId(c.getSedeId());
        d.setProveedorId(p.getId());
        d.setCompraId(c.getId());
        d.setEmision(c.getFecha());
        d.setVencimiento(c.getFecha().plusDays(p.getPlazoCreditoDias()));
        d.setMonto(c.getCredito());
        d.setSaldo(c.getCredito());
        return documentos.save(d);
    }

    /** Anula el documento de una compra que se anula; rechaza si tiene abonos vigentes. */
    void anularDeCompra(Compra c) {
        Optional<DocumentoPagar> doc = documentos.findByCompraId(c.getId());
        if (doc.isEmpty() || !doc.get().vigente()) {
            return;
        }
        DocumentoPagar d = doc.get();
        bloquear(d.getProveedorId(), "proveedorId");
        List<UUID> vigentes = aplicaciones.findByDocumentoId(d.getId()).stream().map(AbonoAplicacion::getAbonoId)
                .distinct().map(abonos::findById).flatMap(Optional::stream).filter(AbonoProveedor::vigente)
                .map(AbonoProveedor::getId).toList();
        if (!vigentes.isEmpty()) {
            throw ErrorNegocio.regla("COMPRA_CON_ABONOS", "La deuda de la compra tiene " + vigentes.size()
                    + " abono(s) vigente(s); anúlelos primero").con("abonos", vigentes);
        }
        d.setEstado(DocumentoPagar.ANULADO);
    }

    Optional<DocumentoVista> documentoDeCompra(UUID compraId) {
        LocalDate hoy = Fechas.hoy();
        return documentos.findByCompraId(compraId).map(d -> vista(d, hoy, null));
    }

    // ---------- Deuda inicial ----------

    @Transactional
    public DocumentoVista deudaInicial(DeudaInicialDatos d) {
        UUID sede = sedes.resolverParaEscribir(d.sedeId());
        Proveedor p = bloquear(d.proveedorId(), "proveedorId");
        BigDecimal monto = SoporteCompras.positivo(d.monto(), "monto");
        LocalDate emision = SoporteCompras.fechaNoFutura(d.emision(), "emision");
        String nota = SoporteCompras.largo(SoporteCompras.obligatorio(d.nota(), "nota",
                "Indique de dónde viene la deuda"), 300, "nota");
        LocalDate vence = d.vencimiento() == null ? emision.plusDays(p.getPlazoCreditoDias()) : d.vencimiento();
        if (vence.isBefore(emision)) {
            throw ErrorNegocio.validacion("vencimiento", "El vencimiento no puede ser anterior a la emisión");
        }
        DocumentoPagar doc = new DocumentoPagar();
        doc.setSedeId(sede);
        doc.setProveedorId(p.getId());
        doc.setEmision(emision);
        doc.setVencimiento(vence);
        doc.setMonto(monto);
        doc.setSaldo(monto);
        doc.setNota(nota);
        return vista(documentos.saveAndFlush(doc), Fechas.hoy(), p.getNombre());
    }

    // ---------- Abonos ----------

    @Transactional
    public ResultadoAbono abonar(AbonoDatos d, String clave) {
        String idem = SoporteCompras.clave(clave);
        if (idem != null) {
            Optional<AbonoProveedor> previo = abonos.findByIdempotencia(idem);
            if (previo.isPresent()) {
                soporte.exigirClavePropia(previo.get().getSedeId());
                return new ResultadoAbono(vista(previo.get()), true);
            }
        }
        UUID sede = sedes.resolverParaEscribir(d.sedeId());
        PagoDatos pago = new PagoDatos(d.origen(), d.monto(), d.medio(), d.referencia(), d.cajaId(), d.apartadoId(),
                d.cuentaId());
        BigDecimal monto = soporte.validarPago(pago, "abono", true);
        LocalDate fecha = SoporteCompras.fechaNoFutura(d.fecha(), "fecha");
        Proveedor p = bloquear(d.proveedorId(), "proveedorId");

        List<DocumentoPagar> destino;
        if (d.documentos() != null && !d.documentos().isEmpty()) {
            destino = new ArrayList<>();
            for (UUID id : new LinkedHashSet<>(d.documentos())) {
                DocumentoPagar doc = documentos.findById(id)
                        .filter(x -> x.getProveedorId().equals(p.getId()) && x.getSedeId().equals(sede))
                        .orElseThrow(() -> ErrorNegocio.validacion("documentos", "El documento " + id
                                + " no es del proveedor en la sede"));
                if (!doc.pendiente()) {
                    throw ErrorNegocio.validacion("documentos", "El documento " + id + " no está pendiente");
                }
                destino.add(doc);
            }
        } else {
            destino = documentos.findByProveedorIdAndSedeIdAndEstadoOrderByVencimientoAscEmisionAscCreadoEnAsc(
                    p.getId(), sede, DocumentoPagar.PENDIENTE);
        }
        BigDecimal deuda = destino.stream().map(DocumentoPagar::getSaldo).reduce(CERO, BigDecimal::add);
        if (monto.compareTo(deuda) > 0) {
            throw ErrorNegocio.regla("ABONO_EXCEDE_DEUDA", "El abono de " + monto.toPlainString()
                    + " supera la deuda pendiente de " + deuda.toPlainString()).con("deuda", deuda);
        }
        AbonoProveedor a = new AbonoProveedor();
        a.setSedeId(sede);
        a.setProveedorId(p.getId());
        a.setFecha(fecha);
        a.setMonto(monto);
        a.setOrigen(pago.origen());
        a.setMedio(SoporteCompras.EXTERNO.equals(pago.origen()) ? SoporteCompras.texto(d.medio()) : null);
        a.setReferencia(SoporteCompras.texto(d.referencia()));
        a.setNota(SoporteCompras.largo(SoporteCompras.texto(d.nota()), 300, "nota"));
        a.setIdempotencia(idem);
        try {
            a = abonos.saveAndFlush(a);
        } catch (DataIntegrityViolationException e) {
            throw ErrorNegocio.conflicto("Ya se está procesando un abono con la misma clave de idempotencia");
        }
        BigDecimal resto = monto;
        for (DocumentoPagar doc : destino) {
            if (resto.signum() == 0) break;
            BigDecimal parte = resto.min(doc.getSaldo());
            doc.ajustarSaldo(parte.negate());
            AbonoAplicacion ap = new AbonoAplicacion();
            ap.setAbonoId(a.getId());
            ap.setDocumentoId(doc.getId());
            ap.setMonto(parte);
            aplicaciones.save(ap);
            resto = resto.subtract(parte);
        }
        Registro r = soporte.salida(sede, pago, monto, OperacionesCompraCaja.CATEGORIA_PAGO_PROVEEDOR, p.getId(),
                p.getNombre(), null, OperacionesCompraCaja.ORIGEN_ABONO, a.getId(), fecha,
                "Pago a proveedor " + p.getNombre());
        a.setSesionId(r.sesionId());
        a.setApartadoId(r.apartadoId());
        a.setMovimientoId(r.movimientoId());
        a.setCuentaId(SoporteCompras.CUENTA.equals(pago.origen()) ? pago.cuentaId() : null);
        em.flush();
        return new ResultadoAbono(vista(a), false);
    }

    @Transactional
    public AbonoVista anularAbono(UUID id, String motivo, UUID cajaId) {
        String m = SoporteCompras.largo(SoporteCompras.obligatorio(motivo, "motivo",
                "El motivo de anulación es obligatorio"), 300, "motivo");
        AbonoProveedor a = abonos.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Abono no encontrado"));
        sedes.resolver(a.getSedeId());
        Proveedor p = bloquear(a.getProveedorId(), "proveedorId");
        em.refresh(a);
        if (!a.vigente()) {
            throw ErrorNegocio.conflicto("El abono ya está anulado");
        }
        for (AbonoAplicacion ap : aplicaciones.findByAbonoId(a.getId())) {
            documentos.findById(ap.getDocumentoId()).ifPresent(doc -> doc.ajustarSaldo(ap.getMonto()));
        }
        soporte.revertir(a.getSedeId(), a.getOrigen(), cajaId, a.getApartadoId(), a.getMonto(),
                OperacionesCompraCaja.CATEGORIA_PAGO_PROVEEDOR, p.getId(), p.getNombre(),
                OperacionesCompraCaja.ORIGEN_ABONO, OperacionesCompraCaja.ORIGEN_ANULACION_ABONO, a.getId(),
                "Anulación del pago a " + p.getNombre() + ": " + m);
        a.setEstado(AbonoProveedor.ANULADO);
        a.setMotivoAnulacion(m);
        a.setAnuladoPor(UsuarioActual.id().orElse(null));
        a.setAnuladoEn(OffsetDateTime.now());
        em.flush();
        return vista(a);
    }

    @Transactional(readOnly = true)
    public AbonoVista consultarAbono(UUID id) {
        return vista(abonos.findById(id).filter(a -> sedes.visible(a.getSedeId()))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Abono no encontrado")));
    }

    private AbonoVista vista(AbonoProveedor a) {
        List<AplicacionVista> apl = aplicaciones.findByAbonoId(a.getId()).stream().map(x -> new AplicacionVista(
                x.getDocumentoId(), documentos.findById(x.getDocumentoId()).map(DocumentoPagar::getCompraId)
                .orElse(null), x.getMonto())).toList();
        return new AbonoVista(a.getId(), a.getSedeId(), a.getProveedorId(), soporte.nombreProveedor(a.getProveedorId()),
                a.getFecha(), a.getMonto(), a.getOrigen(), a.getMedio(), a.getReferencia(), a.getSesionId(),
                a.getApartadoId(), a.getMovimientoId(), a.getCuentaId(), a.getNota(), a.getEstado(), a.getMotivoAnulacion(),
                a.getAnuladoPor(), a.getAnuladoEn(), soporte.deuda(a.getProveedorId()), apl);
    }

    // ---------- Consultas ----------

    private static long diasVencidos(DocumentoPagar d, LocalDate corte) {
        return ChronoUnit.DAYS.between(d.getVencimiento(), corte);
    }

    private DocumentoVista vista(DocumentoPagar d, LocalDate corte, String proveedor) {
        return new DocumentoVista(d.getId(), d.getSedeId(), d.getProveedorId(),
                proveedor != null ? proveedor : soporte.nombreProveedor(d.getProveedorId()), d.getCompraId(),
                d.getEmision(), d.getVencimiento(), d.getMonto(), d.getSaldo(), d.getEstado(), d.getNota(),
                d.pendiente() ? Math.max(0, diasVencidos(d, corte)) : 0);
    }

    @Transactional(readOnly = true)
    public List<DocumentoVista> documentos(UUID proveedorId, UUID sedeId, String estado) {
        if (proveedorId == null) {
            throw ErrorNegocio.validacion("proveedorId", "Indique el proveedor");
        }
        LocalDate hoy = Fechas.hoy();
        String nombre = soporte.nombreProveedor(proveedorId);
        java.util.Optional<java.util.Set<UUID>> visibles = sedes.paraConsulta(sedeId);
        return documentos.findByProveedorIdOrderByEmisionAscCreadoEnAsc(proveedorId).stream()
                .filter(d -> visibles.map(v -> v.contains(d.getSedeId())).orElse(true))
                .filter(d -> estado == null || d.getEstado().equalsIgnoreCase(estado))
                .map(d -> vista(d, hoy, nombre)).toList();
    }

    @Transactional(readOnly = true)
    public EstadoCuenta estadoCuenta(UUID proveedorId, LocalDate desde, LocalDate hasta) {
        Proveedor p = proveedores.findById(proveedorId)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Proveedor no encontrado"));
        LocalDate hoy = Fechas.hoy();
        LocalDate d = desde == null ? hoy.withDayOfMonth(1) : desde;
        LocalDate h = hasta == null ? hoy : hasta;
        if (h.isBefore(d)) {
            throw ErrorNegocio.validacion("hasta", "El rango de fechas no es válido");
        }
        // Solo las sedes del usuario, también en el saldo inicial.
        List<DocumentoPagar> docs = documentos.findByProveedorIdOrderByEmisionAscCreadoEnAsc(proveedorId).stream()
                .filter(x -> sedes.visible(x.getSedeId())).toList();
        List<AbonoProveedor> abs = abonos.findByProveedorIdOrderByFechaAscCreadoEnAsc(proveedorId).stream()
                .filter(x -> sedes.visible(x.getSedeId())).toList();
        BigDecimal inicial = docs.stream().filter(x -> x.vigente() && x.getEmision().isBefore(d))
                .map(DocumentoPagar::getMonto).reduce(CERO, BigDecimal::add)
                .subtract(abs.stream().filter(x -> x.vigente() && x.getFecha().isBefore(d))
                        .map(AbonoProveedor::getMonto).reduce(CERO, BigDecimal::add));
        List<Object[]> filas = new ArrayList<>();
        for (DocumentoPagar x : docs) {
            if (x.getEmision().isBefore(d) || x.getEmision().isAfter(h)) continue;
            filas.add(new Object[] {x.getCreadoEn(), new MovimientoCuenta(x.getEmision(),
                    x.getCompraId() == null ? "DEUDA_INICIAL" : "COMPRA", x.getId(), x.getCompraId(), null,
                    x.getMonto(), CERO, x.getEstado(), !x.vigente())});
        }
        for (AbonoProveedor x : abs) {
            if (x.getFecha().isBefore(d) || x.getFecha().isAfter(h)) continue;
            filas.add(new Object[] {x.getCreadoEn(), new MovimientoCuenta(x.getFecha(), "ABONO", x.getId(), null,
                    x.getOrigen(), CERO, x.getMonto(), x.getEstado(), !x.vigente())});
        }
        filas.sort(Comparator.<Object[], LocalDate>comparing(o -> ((MovimientoCuenta) o[1]).fecha())
                .thenComparing(o -> (OffsetDateTime) o[0], Comparator.nullsFirst(Comparator.naturalOrder())));
        List<MovimientoCuenta> movimientos = filas.stream().map(o -> (MovimientoCuenta) o[1]).toList();
        BigDecimal cargos = movimientos.stream().filter(m -> !m.anulado()).map(MovimientoCuenta::cargo)
                .reduce(CERO, BigDecimal::add);
        BigDecimal abonado = movimientos.stream().filter(m -> !m.anulado()).map(MovimientoCuenta::abono)
                .reduce(CERO, BigDecimal::add);
        List<DocumentoVista> pendientes = docs.stream().filter(DocumentoPagar::pendiente)
                .map(x -> vista(x, hoy, p.getNombre())).toList();
        return new EstadoCuenta(p.getId(), p.getNombre(), d, h, inicial, movimientos, cargos, abonado,
                inicial.add(cargos).subtract(abonado), soporte.deuda(p.getId()), pendientes);
    }

    private static Tramos tramos(List<DocumentoPagar> docs, LocalDate corte) {
        BigDecimal[] t = {CERO, CERO, CERO, CERO, CERO};
        for (DocumentoPagar d : docs) {
            long dias = diasVencidos(d, corte);
            int i = dias <= 0 ? 0 : dias <= 30 ? 1 : dias <= 60 ? 2 : dias <= 90 ? 3 : 4;
            t[i] = t[i].add(d.getSaldo());
        }
        return new Tramos(t[0], t[1], t[2], t[3], t[4], t[0].add(t[1]).add(t[2]).add(t[3]).add(t[4]));
    }

    @Transactional(readOnly = true)
    public Antiguedad antiguedad(UUID sedeId, LocalDate corte) {
        UUID sede = sedes.resolver(sedeId);
        LocalDate c = corte == null ? Fechas.hoy() : corte;
        Map<UUID, List<DocumentoPagar>> porProveedor = documentos.findBySedeIdAndEstado(sede, DocumentoPagar.PENDIENTE)
                .stream().filter(d -> !d.getEmision().isAfter(c) && d.getSaldo().signum() > 0)
                .collect(Collectors.groupingBy(DocumentoPagar::getProveedorId, LinkedHashMap::new, Collectors.toList()));
        Map<UUID, Proveedor> datos = proveedores.findAllById(porProveedor.keySet()).stream()
                .collect(Collectors.toMap(Proveedor::getId, Function.identity()));
        List<AntiguedadProveedor> lista = porProveedor.entrySet().stream()
                .map(e -> new AntiguedadProveedor(e.getKey(), datos.get(e.getKey()).getNombre(), tramos(e.getValue(), c)))
                .sorted(Comparator.comparing(AntiguedadProveedor::proveedor, String::compareToIgnoreCase)).toList();
        Function<Function<Tramos, BigDecimal>, BigDecimal> s = f -> lista.stream().map(x -> f.apply(x.tramos()))
                .reduce(CERO, BigDecimal::add);
        Tramos totales = new Tramos(s.apply(Tramos::porVencer), s.apply(Tramos::de1a30), s.apply(Tramos::de31a60),
                s.apply(Tramos::de61a90), s.apply(Tramos::masDe90), s.apply(Tramos::total));
        return new Antiguedad(sede, c, totales, lista);
    }

    /** Documentos pendientes de la sede que vencen en los próximos {@code dias} días (incluye los vencidos hoy). */
    @Transactional(readOnly = true)
    public List<DocumentoVista> porVencer(UUID sedeId, int dias) {
        if (dias < 0 || dias > 366) {
            throw ErrorNegocio.validacion("dias", "Indique entre 0 y 366 días");
        }
        UUID sede = sedes.resolver(sedeId);
        LocalDate hoy = Fechas.hoy();
        LocalDate limite = hoy.plusDays(dias);
        return documentos.findBySedeIdAndEstado(sede, DocumentoPagar.PENDIENTE).stream()
                .filter(d -> !d.getVencimiento().isBefore(hoy) && !d.getVencimiento().isAfter(limite))
                .sorted(Comparator.comparing(DocumentoPagar::getVencimiento))
                .map(d -> vista(d, hoy, null)).toList();
    }
}
