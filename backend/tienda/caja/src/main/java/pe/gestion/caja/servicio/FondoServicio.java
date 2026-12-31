package pe.gestion.caja.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import pe.gestion.caja.datos.FondoApartado;
import pe.gestion.caja.datos.FondoGuardado;
import pe.gestion.caja.datos.FondoMovimiento;
import pe.gestion.caja.datos.FondoMovimiento.Detalle;
import pe.gestion.caja.datos.RepositoriosCaja.ApartadoRepositorio;
import pe.gestion.caja.datos.RepositoriosCaja.FondoMovimientoRepositorio;
import pe.gestion.caja.datos.RepositoriosCaja.FondoRepositorio;
import pe.gestion.caja.servicio.CategoriasCaja.Categoria;
import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.MovimientosCuentas;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;

/**
 * Fondo de guardado por sede: dinero separado de las ventas que se queda en el negocio hasta depositarse, pagar
 * mercadería o gastos, o llevárselo el dueño. Su saldo es siempre la suma de sus movimientos.
 */
@Service
public class FondoServicio {

    public record Reparto(UUID apartadoId, BigDecimal monto) {}

    public record ApartadoVista(UUID id, String nombre, BigDecimal meta, LocalDate fechaObjetivo, BigDecimal saldo,
                                String estado, BigDecimal avance, BigDecimal aporteSugerido, boolean cumplida,
                                OffsetDateTime cumplidoEn) {}

    public record FondoVista(UUID sedeId, BigDecimal saldoGeneral, BigDecimal saldoApartados, BigDecimal saldoTotal,
                             List<ApartadoVista> apartados) {}

    public record MovimientoVista(UUID id, UUID apartadoId, String apartado, String tipo, String origen,
                                  String categoria, String naturaleza, BigDecimal monto, LocalDate fecha,
                                  String responsable, String banco, String numeroOperacion, String proveedor,
                                  String motivo, UUID sesionId, UUID traspasoId, UUID usuarioId,
                                  OffsetDateTime registradoEn, boolean reversion, UUID referenciaId, UUID cuentaId) {}

    public record Consulta(UUID sedeId, LocalDate desde, LocalDate hasta, BigDecimal entradas, BigDecimal salidas,
                           Map<String, BigDecimal> salidasPorNaturaleza, List<MovimientoVista> movimientos) {}

    public record EntradaDatos(UUID sedeId, UUID apartadoId, String categoria, BigDecimal monto, LocalDate fecha,
                               String motivo) {}

    public record SalidaDatos(UUID sedeId, UUID apartadoId, String categoria, BigDecimal monto, LocalDate fecha,
                              String responsable, String banco, String numeroOperacion, String proveedor,
                              String motivo, UUID cuentaId) {}

    public record TraspasoDatos(UUID sedeId, UUID desdeApartadoId, UUID haciaApartadoId, BigDecimal monto,
                                String motivo) {}

    public static final String ORIGEN_PLANILLA = "PAGO_PLANILLA";
    public static final String ORIGEN_ANULACION_PLANILLA = "ANULACION_PAGO_PLANILLA";
    public static final String ORIGEN_DEPOSITO = "DEPOSITO_FONDO";

    /** Lo que se saca del fondo solo con CAJA:OPERAR; el resto pide también CAJA:SUPERVISAR. */
    private static final Set<Naturaleza> SALIDAS_DE_QUIEN_OPERA = EnumSet.of(Naturaleza.GASTO,
            Naturaleza.COMPRA_MERCADERIA);

    @PersistenceContext
    private EntityManager em;

    private final FondoRepositorio fondos;
    private final ApartadoRepositorio apartados;
    private final FondoMovimientoRepositorio movimientos;
    private final CategoriasCaja categorias;
    private final SedeConsulta sedes;
    private final ObjectProvider<MovimientosCuentas> cuentas;

    FondoServicio(FondoRepositorio fondos, ApartadoRepositorio apartados, FondoMovimientoRepositorio movimientos,
                  CategoriasCaja categorias, SedeConsulta sedes, ObjectProvider<MovimientosCuentas> cuentas) {
        this.cuentas = cuentas;
        this.fondos = fondos;
        this.apartados = apartados;
        this.movimientos = movimientos;
        this.categorias = categorias;
        this.sedes = sedes;
    }

    private static BigDecimal dinero(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    static BigDecimal positivo(BigDecimal monto, String campo) {
        if (monto == null || dinero(monto).signum() <= 0) {
            throw ErrorNegocio.validacion(campo, "El monto debe ser mayor que cero");
        }
        return dinero(monto);
    }

    static String hasta(String valor, int largo, String campo) {
        if (valor != null && valor.length() > largo) {
            throw ErrorNegocio.validacion(campo, "Escriba " + largo + " caracteres como máximo");
        }
        return valor;
    }

    private static String obligatorio(String valor, String campo, String mensaje) {
        if (valor == null || valor.isBlank()) {
            throw ErrorNegocio.validacion(campo, mensaje);
        }
        return valor.trim();
    }

    /** Bloquea el fondo de la sede (creándolo si no existe); serializa toda operación del fondo de esa sede. */
    private FondoGuardado bloquear(UUID sede) {
        em.createNativeQuery("""
                        INSERT INTO fondo_guardado (id, sede_id, saldo_general) VALUES (gen_random_uuid(), :sede, 0)
                        ON CONFLICT (sede_id) DO NOTHING""")
                .setParameter("sede", sede).executeUpdate();
        return fondos.bloquear(sede).orElseThrow();
    }

    private FondoApartado apartadoAbierto(UUID id, UUID sede, String campo) {
        FondoApartado a = apartados.findById(id).filter(x -> x.getSedeId().equals(sede))
                .orElseThrow(() -> ErrorNegocio.validacion(campo, "Apartado no encontrado en la sede"));
        if (!a.abierto()) {
            throw ErrorNegocio.regla("APARTADO_CERRADO", "El apartado " + a.getNombre() + " está cerrado");
        }
        return a;
    }

    private FondoMovimiento guardar(UUID sede, UUID apartado, String tipo, String origen, String categoria,
                                    String naturaleza, BigDecimal monto, LocalDate fecha, Detalle d) {
        return movimientos.save(new FondoMovimiento(sede, apartado, tipo, origen, categoria, naturaleza, monto, fecha, d,
                UsuarioActual.id().orElse(null)));
    }

    private static LocalDate fecha(LocalDate fecha) {
        LocalDate f = fecha == null ? Fechas.hoy() : fecha;
        if (f.isAfter(Fechas.hoy())) {
            throw ErrorNegocio.validacion("fecha", "La fecha no puede ser futura");
        }
        return f;
    }

    // ---------- Entradas desde la caja ----------

    /**
     * Entrada de efectivo que sale de una sesión de caja (separación durante el día o guardado al cierre), repartida
     * entre apartados; lo no repartido va al saldo general.
     */
    @Transactional
    public void ingresarDesdeCaja(UUID sede, String origen, BigDecimal monto, List<Reparto> reparto, LocalDate fecha,
                                  UUID sesionId, String motivo) {
        FondoGuardado fondo = bloquear(sede);
        BigDecimal resto = monto;
        Detalle d = new Detalle(null, null, null, null, motivo, sesionId, null);
        for (Reparto r : reparto == null ? List.<Reparto>of() : reparto) {
            if (r.apartadoId() == null) continue;
            BigDecimal parte = positivo(r.monto(), "apartados.monto");
            FondoApartado a = apartadoAbierto(r.apartadoId(), sede, "apartados.apartadoId");
            a.sumar(parte);
            guardar(sede, a.getId(), FondoMovimiento.ENTRADA, origen, CategoriasCaja.GUARDADO,
                    Naturaleza.TRASLADO.name(), parte, fecha, d);
            resto = resto.subtract(parte);
        }
        if (resto.signum() < 0) {
            throw ErrorNegocio.validacion("apartados", "Lo repartido entre apartados supera el monto guardado");
        }
        if (resto.signum() > 0) {
            fondo.sumar(resto);
            guardar(sede, null, FondoMovimiento.ENTRADA, origen, CategoriasCaja.GUARDADO, Naturaleza.TRASLADO.name(),
                    resto, fecha, d);
        }
    }

    // ---------- Operaciones del fondo ----------

    @Transactional
    public MovimientoVista entrada(EntradaDatos e) {
        UUID sede = sedes.resolverParaEscribir(e.sedeId());
        BigDecimal monto = positivo(e.monto(), "monto");
        Categoria c = categorias.requerida(ListasValores.CATEGORIA_INGRESO_CAJA, e.categoria(), "categoria");
        String motivo = obligatorio(e.motivo(), "motivo", "El motivo es obligatorio");
        FondoGuardado fondo = bloquear(sede);
        UUID apartado = null;
        if (e.apartadoId() != null) {
            FondoApartado a = apartadoAbierto(e.apartadoId(), sede, "apartadoId");
            a.sumar(monto);
            apartado = a.getId();
        } else {
            fondo.sumar(monto);
        }
        return vista(guardar(sede, apartado, FondoMovimiento.ENTRADA, FondoMovimiento.MANUAL, c.codigo(),
                c.naturaleza().name(), monto, fecha(e.fecha()), Detalle.de(motivo)), Map.of());
    }

    @Transactional
    public MovimientoVista salida(SalidaDatos s) {
        UUID sede = sedes.resolverParaEscribir(s.sedeId());
        BigDecimal monto = positivo(s.monto(), "monto");
        Categoria c = categorias.requerida(ListasValores.CATEGORIA_EGRESO_CAJA, s.categoria(), "categoria");
        if (c.sistema()) {
            throw ErrorNegocio.validacion("categoria", "La categoría " + c.codigo() + " la usa el sistema al guardar desde la caja");
        }
        if (c.naturaleza() == Naturaleza.ADELANTO_PERSONAL) {
            throw ErrorNegocio.validacion("categoria", "Los adelantos al personal se entregan desde la caja");
        }
        if (!SALIDAS_DE_QUIEN_OPERA.contains(c.naturaleza()) && !SesionesServicio.supervisor()) {
            throw ErrorNegocio.accesoDenegado("ACCESO_DENEGADO",
                    "Sin supervisar la caja, del fondo solo se saca para gastos y mercadería");
        }
        String responsable = obligatorio(s.responsable(), "responsable", "Indique quién retira o lleva el dinero");
        String motivo = obligatorio(s.motivo(), "motivo", "El motivo es obligatorio");
        String banco = s.banco();
        String operacion = s.numeroOperacion();
        MovimientosCuentas finanzas = cuentasDisponibles();
        UUID cuenta = null;
        if (c.deposito()) {
            if (finanzas != null) {
                if (s.cuentaId() == null) {
                    throw ErrorNegocio.validacion("cuentaId", "Indique la cuenta a la que se deposita");
                }
                banco = finanzas.validarCuentaDeposito(s.cuentaId(), "cuentaId");
                cuenta = s.cuentaId();
            }
            banco = obligatorio(banco, "banco", "El depósito requiere el banco");
            operacion = obligatorio(operacion, "numeroOperacion", "El depósito requiere el número de operación");
        }
        FondoGuardado fondo = bloquear(sede);
        UUID apartado = null;
        BigDecimal disponible;
        if (s.apartadoId() != null) {
            FondoApartado a = apartadoAbierto(s.apartadoId(), sede, "apartadoId");
            disponible = a.getSaldo();
            exigirSaldo(disponible, monto);
            a.sumar(monto.negate());
            apartado = a.getId();
        } else {
            disponible = fondo.getSaldoGeneral();
            exigirSaldo(disponible, monto);
            fondo.sumar(monto.negate());
        }
        FondoMovimiento m = guardar(sede, apartado, FondoMovimiento.SALIDA, FondoMovimiento.MANUAL, c.codigo(),
                c.naturaleza().name(), monto, fecha(s.fecha()),
                new Detalle(responsable, banco, operacion, s.proveedor(), motivo, null, null));
        if (cuenta != null) {
            m.setCuentaId(cuenta);
            finanzas.ingreso(cuenta, m.getFecha(), monto, MovimientosCuentas.NATURALEZA_TRASLADO, c.codigo(),
                    ORIGEN_DEPOSITO, m.getId(), "Depósito desde el fondo: " + motivo);
        }
        return vista(m, Map.of());
    }

    /** Salida hacia una sesión de caja de la misma sede, que registra el ingreso en la misma transacción. */
    @Transactional
    public MovimientoVista salidaACaja(UUID sede, UUID apartadoId, BigDecimal importe, LocalDate fecha,
                                       String responsable, String motivo, UUID sesionId) {
        BigDecimal monto = positivo(importe, "monto");
        Detalle d = new Detalle(hasta(obligatorio(responsable, "responsable", "Indique quién lleva el dinero"), 120,
                "responsable"), null, null, null, hasta(obligatorio(motivo, "motivo", "El motivo es obligatorio"), 300,
                "motivo"), sesionId, null);
        FondoGuardado fondo = bloquear(sede);
        if (apartadoId != null) {
            FondoApartado a = apartadoAbierto(apartadoId, sede, "apartadoId");
            exigirSaldo(a.getSaldo(), monto);
            a.sumar(monto.negate());
        } else {
            exigirSaldo(fondo.getSaldoGeneral(), monto);
            fondo.sumar(monto.negate());
        }
        return vista(guardar(sede, apartadoId, FondoMovimiento.SALIDA, FondoMovimiento.PASE_A_CAJA, CategoriasCaja.GUARDADO,
                Naturaleza.TRASLADO.name(), monto, fecha, d), Map.of());
    }

    /** Contrato de cuentas si el módulo FINANZAS está activo; nulo si no. */
    private MovimientosCuentas cuentasDisponibles() {
        MovimientosCuentas c = cuentas.getIfAvailable();
        return c != null && c.disponible() ? c : null;
    }

    // ---------- Operaciones de la planilla ----------

    /** Salida PAGO_PERSONAL del saldo general o de un apartado, sin exigir permisos de caja (los exige la planilla). */
    @Transactional
    public FondoMovimiento salidaPlanilla(UUID sede, UUID apartadoId, String responsable, BigDecimal monto,
                                          LocalDate fecha, UUID referencia, String motivo) {
        FondoGuardado fondo = bloquear(sede);
        if (apartadoId != null) {
            FondoApartado a = apartadoAbierto(apartadoId, sede, "apartadoId");
            exigirSaldo(a.getSaldo(), monto);
            a.sumar(monto.negate());
        } else {
            exigirSaldo(fondo.getSaldoGeneral(), monto);
            fondo.sumar(monto.negate());
        }
        FondoMovimiento m = guardar(sede, apartadoId, FondoMovimiento.SALIDA, ORIGEN_PLANILLA,
                CategoriasCaja.PAGO_PLANILLA, Naturaleza.PAGO_PERSONAL.name(), monto, fecha,
                new Detalle(responsable, null, null, null, motivo, null, null));
        m.referencia(referencia, false);
        return m;
    }

    /** Entrada de reversión de un pago de planilla al apartado de origen, o al saldo general si está cerrado. */
    @Transactional
    public FondoMovimiento reversionPlanilla(UUID sede, UUID apartadoId, BigDecimal monto, LocalDate fecha,
                                             UUID referencia, String motivo) {
        FondoGuardado fondo = bloquear(sede);
        UUID destino = apartadoId == null ? null
                : apartados.findById(apartadoId).filter(a -> a.getSedeId().equals(sede) && a.abierto())
                        .map(FondoApartado::getId).orElse(null);
        if (destino != null) {
            apartados.findById(destino).orElseThrow().sumar(monto);
        } else {
            fondo.sumar(monto);
        }
        FondoMovimiento m = guardar(sede, destino, FondoMovimiento.ENTRADA, ORIGEN_ANULACION_PLANILLA,
                CategoriasCaja.PAGO_PLANILLA, Naturaleza.PAGO_PERSONAL.name(), monto, fecha, Detalle.de(motivo));
        m.referencia(referencia, true);
        return m;
    }

    // ---------- Operaciones de las compras ----------

    /** Salida COMPRA_MERCADERIA de un pago de compra o abono a proveedor, con el proveedor del catálogo. */
    @Transactional
    public FondoMovimiento salidaCompra(UUID sede, UUID apartadoId, UUID proveedorId, String proveedor,
                                        BigDecimal monto, LocalDate fecha, String origen, String categoria,
                                        UUID referencia, String motivo) {
        FondoGuardado fondo = bloquear(sede);
        if (apartadoId != null) {
            FondoApartado a = apartadoAbierto(apartadoId, sede, "apartadoId");
            exigirSaldo(a.getSaldo(), monto);
            a.sumar(monto.negate());
        } else {
            exigirSaldo(fondo.getSaldoGeneral(), monto);
            fondo.sumar(monto.negate());
        }
        FondoMovimiento m = guardar(sede, apartadoId, FondoMovimiento.SALIDA, origen, categoria,
                Naturaleza.COMPRA_MERCADERIA.name(), monto, fecha,
                new Detalle(null, null, null, proveedor, motivo, null, null));
        m.setProveedorId(proveedorId);
        m.referencia(referencia, false);
        return m;
    }

    /** Entrada de reversión de un pago de compra o abono al apartado de origen, o al saldo general si está cerrado. */
    @Transactional
    public FondoMovimiento reversionCompra(UUID sede, UUID apartadoId, UUID proveedorId, String proveedor,
                                           BigDecimal monto, LocalDate fecha, String origen, String categoria,
                                           UUID referencia, String motivo) {
        FondoGuardado fondo = bloquear(sede);
        UUID destino = apartadoId == null ? null
                : apartados.findById(apartadoId).filter(a -> a.getSedeId().equals(sede) && a.abierto())
                        .map(FondoApartado::getId).orElse(null);
        if (destino != null) {
            apartados.findById(destino).orElseThrow().sumar(monto);
        } else {
            fondo.sumar(monto);
        }
        FondoMovimiento m = guardar(sede, destino, FondoMovimiento.ENTRADA, origen, categoria,
                Naturaleza.COMPRA_MERCADERIA.name(), monto, fecha,
                new Detalle(null, null, null, proveedor, motivo, null, null));
        m.setProveedorId(proveedorId);
        m.referencia(referencia, true);
        return m;
    }

    // ---------- Operaciones de las finanzas ----------

    /**
     * Entrada o salida de sistema (préstamos, sus pagos y cobros) en el saldo general o en un apartado, con una
     * categoría de caja y su naturaleza. Las salidas siguen el control de saldo.
     */
    @Transactional
    public FondoMovimiento moverSistema(UUID sede, UUID apartadoId, boolean entra, Categoria c, BigDecimal monto,
                                        LocalDate fecha, String origen, UUID referencia, String motivo) {
        FondoGuardado fondo = bloquear(sede);
        UUID apartado = null;
        if (apartadoId != null) {
            FondoApartado a = apartadoAbierto(apartadoId, sede, "apartadoId");
            if (!entra) exigirSaldo(a.getSaldo(), monto);
            a.sumar(entra ? monto : monto.negate());
            apartado = a.getId();
        } else {
            if (!entra) exigirSaldo(fondo.getSaldoGeneral(), monto);
            fondo.sumar(entra ? monto : monto.negate());
        }
        FondoMovimiento m = guardar(sede, apartado, entra ? FondoMovimiento.ENTRADA : FondoMovimiento.SALIDA, origen,
                c.codigo(), c.naturaleza().name(), monto, fecha, Detalle.de(motivo));
        m.referencia(referencia, false);
        return m;
    }

    /**
     * Revierte un movimiento: una salida vuelve a su apartado (o al saldo general si está cerrado) y una entrada sale
     * de donde entró, con el control de saldo. La reversión lleva la categoría y la naturaleza del original.
     */
    @Transactional
    public FondoMovimiento revertirMovimiento(UUID sede, UUID movimientoId, LocalDate fecha, String origen,
                                              String motivo) {
        FondoMovimiento o = movimientos.findById(movimientoId)
                .filter(x -> x.getSedeId().equals(sede))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Movimiento del fondo no encontrado"));
        FondoGuardado fondo = bloquear(sede);
        UUID destino = o.getApartadoId() == null ? null
                : apartados.findById(o.getApartadoId()).filter(FondoApartado::abierto).map(FondoApartado::getId)
                        .orElse(null);
        boolean entra = !o.entra();
        if (destino != null) {
            FondoApartado a = apartados.findById(destino).orElseThrow();
            if (!entra) exigirSaldo(a.getSaldo(), o.getMonto());
            a.sumar(entra ? o.getMonto() : o.getMonto().negate());
        } else {
            if (!entra) exigirSaldo(fondo.getSaldoGeneral(), o.getMonto());
            fondo.sumar(entra ? o.getMonto() : o.getMonto().negate());
        }
        FondoMovimiento m = guardar(sede, destino, entra ? FondoMovimiento.ENTRADA : FondoMovimiento.SALIDA, origen,
                o.getCategoria(), o.getNaturaleza(), o.getMonto(), fecha, Detalle.de(motivo));
        m.setProveedorId(o.getProveedorId());
        m.referencia(o.getReferenciaId(), true);
        return m;
    }

    /** Saldo general y en apartados de la sede, o de todas las sedes si es nula. */
    @Transactional(readOnly = true)
    public BigDecimal[] saldo(UUID sede) {
        BigDecimal general = (sede == null ? fondos.findAll().stream()
                : fondos.findBySedeId(sede).stream()).map(FondoGuardado::getSaldoGeneral)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal enApartados = apartados.findAll().stream()
                .filter(a -> sede == null || a.getSedeId().equals(sede)).map(FondoApartado::getSaldo)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new BigDecimal[] {general, enApartados};
    }

    private static void exigirSaldo(BigDecimal disponible, BigDecimal monto) {
        if (disponible.compareTo(monto) < 0) {
            throw ErrorNegocio.regla("SALDO_INSUFICIENTE", "El fondo solo tiene " + disponible.toPlainString()
                    + " disponibles").con("disponible", disponible);
        }
    }

    @Transactional
    public List<MovimientoVista> traspasar(TraspasoDatos t) {
        UUID sede = sedes.resolverParaEscribir(t.sedeId());
        BigDecimal monto = positivo(t.monto(), "monto");
        if (t.desdeApartadoId() == null && t.haciaApartadoId() == null
                || t.desdeApartadoId() != null && t.desdeApartadoId().equals(t.haciaApartadoId())) {
            throw ErrorNegocio.validacion("haciaApartadoId", "Indique un origen y un destino distintos");
        }
        FondoGuardado fondo = bloquear(sede);
        if (t.desdeApartadoId() != null) {
            FondoApartado desde = apartadoAbierto(t.desdeApartadoId(), sede, "desdeApartadoId");
            exigirSaldo(desde.getSaldo(), monto);
            desde.sumar(monto.negate());
        } else {
            exigirSaldo(fondo.getSaldoGeneral(), monto);
            fondo.sumar(monto.negate());
        }
        if (t.haciaApartadoId() != null) {
            apartadoAbierto(t.haciaApartadoId(), sede, "haciaApartadoId").sumar(monto);
        } else {
            fondo.sumar(monto);
        }
        UUID traspaso = UUID.randomUUID();
        Detalle d = new Detalle(null, null, null, null, t.motivo(), null, traspaso);
        LocalDate hoy = Fechas.hoy();
        FondoMovimiento sale = guardar(sede, t.desdeApartadoId(), FondoMovimiento.TRASPASO_SALIDA,
                FondoMovimiento.TRASPASO, null, null, monto, hoy, d);
        FondoMovimiento entra = guardar(sede, t.haciaApartadoId(), FondoMovimiento.TRASPASO_ENTRADA,
                FondoMovimiento.TRASPASO, null, null, monto, hoy, d);
        Map<UUID, String> nombres = nombres(sede);
        return List.of(vista(sale, nombres), vista(entra, nombres));
    }

    // ---------- Apartados ----------

    @Transactional
    public ApartadoVista crearApartado(UUID sedeId, String nombre, BigDecimal meta, LocalDate fechaObjetivo) {
        UUID sede = sedes.resolverParaEscribir(sedeId);
        String n = obligatorio(nombre, "nombre", "El nombre es obligatorio");
        if (meta != null && meta.signum() <= 0) {
            throw ErrorNegocio.validacion("meta", "La meta debe ser mayor que cero");
        }
        if (fechaObjetivo != null && fechaObjetivo.isBefore(Fechas.hoy())) {
            throw ErrorNegocio.validacion("fechaObjetivo", "La fecha objetivo no puede ser pasada");
        }
        return vista(apartados.save(new FondoApartado(sede, n, meta == null ? null : dinero(meta), fechaObjetivo)));
    }

    @Transactional
    public ApartadoVista cerrarApartado(UUID id) {
        FondoApartado a = apartados.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Apartado no encontrado"));
        sedes.resolver(a.getSedeId());
        bloquear(a.getSedeId());
        // Se vuelve a leer con el fondo bloqueado: el saldo pudo cambiar mientras se esperaba.
        em.refresh(a);
        if (a.getSaldo().signum() != 0) {
            throw ErrorNegocio.regla("APARTADO_CON_SALDO", "El apartado aún tiene " + a.getSaldo().toPlainString()
                    + "; retírelo o trasládelo antes de cerrarlo").con("saldo", a.getSaldo());
        }
        a.cerrar();
        return vista(a);
    }

    // ---------- Consultas ----------

    @Transactional(readOnly = true)
    public FondoVista consultar(UUID sedeId) {
        UUID sede = sedes.resolver(sedeId);
        BigDecimal general = fondos.findBySedeId(sede).map(FondoGuardado::getSaldoGeneral).orElse(BigDecimal.ZERO);
        List<ApartadoVista> lista = apartados.findBySedeIdOrderByCreadoEnAsc(sede).stream().map(this::vista).toList();
        BigDecimal enApartados = lista.stream().map(ApartadoVista::saldo).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new FondoVista(sede, general, enApartados, general.add(enApartados), lista);
    }

    @Transactional(readOnly = true)
    public Consulta movimientos(UUID sedeId, LocalDate desde, LocalDate hasta) {
        UUID sede = sedes.resolver(sedeId);
        LocalDate d = desde == null ? Fechas.hoy().withDayOfMonth(1) : desde;
        LocalDate h = hasta == null ? Fechas.hoy() : hasta;
        if (h.isBefore(d)) {
            throw ErrorNegocio.validacion("hasta", "El rango de fechas no es válido");
        }
        Map<UUID, String> nombres = nombres(sede);
        List<FondoMovimiento> ms = movimientos.findBySedeIdAndFechaBetweenOrderByRegistradoEnAsc(sede, d, h);
        // Una salida de reversión resta de la entrada que deshace.
        BigDecimal entradas = ms.stream().filter(m -> FondoMovimiento.ENTRADA.equals(m.getTipo()) != m.isReversion()
                        && (FondoMovimiento.ENTRADA.equals(m.getTipo()) || FondoMovimiento.SALIDA.equals(m.getTipo())))
                .map(m -> m.isReversion() ? m.getMonto().negate() : m.getMonto()).reduce(BigDecimal.ZERO, BigDecimal::add);
        // Una entrada de reversión resta de la naturaleza de la salida que deshace.
        Map<String, BigDecimal> porNaturaleza = ms.stream()
                .filter(m -> FondoMovimiento.SALIDA.equals(m.getTipo()) && !m.isReversion()
                        || FondoMovimiento.ENTRADA.equals(m.getTipo()) && m.isReversion())
                .collect(Collectors.groupingBy(FondoMovimiento::getNaturaleza, TreeMap::new,
                        Collectors.reducing(BigDecimal.ZERO, m -> m.isReversion() ? m.getMonto().negate() : m.getMonto(),
                                BigDecimal::add)));
        BigDecimal salidas = porNaturaleza.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Consulta(sede, d, h, entradas, salidas, porNaturaleza,
                ms.stream().map(m -> vista(m, nombres)).toList());
    }

    private Map<UUID, String> nombres(UUID sede) {
        return apartados.findBySedeIdOrderByCreadoEnAsc(sede).stream()
                .collect(Collectors.toMap(FondoApartado::getId, FondoApartado::getNombre));
    }

    private MovimientoVista vista(FondoMovimiento m, Map<UUID, String> nombres) {
        Function<UUID, String> nombre = id -> id == null ? null
                : nombres.containsKey(id) ? nombres.get(id)
                : apartados.findById(id).map(FondoApartado::getNombre).orElse(null);
        return new MovimientoVista(m.getId(), m.getApartadoId(), nombre.apply(m.getApartadoId()), m.getTipo(),
                m.getOrigen(), m.getCategoria(), m.getNaturaleza(), m.getMonto(), m.getFecha(), m.getResponsable(),
                m.getBanco(), m.getNumeroOperacion(), m.getProveedor(), m.getMotivo(), m.getSesionId(),
                m.getTraspasoId(), m.getUsuarioId(), m.getRegistradoEn(), m.isReversion(), m.getReferenciaId(),
                m.getCuentaId());
    }

    ApartadoVista vista(FondoApartado a) {
        BigDecimal avance = a.getMeta() == null ? null
                : a.getSaldo().multiply(BigDecimal.valueOf(100)).divide(a.getMeta(), 2, RoundingMode.HALF_UP)
                        .min(BigDecimal.valueOf(100).setScale(2));
        return new ApartadoVista(a.getId(), a.getNombre(), a.getMeta(), a.getFechaObjetivo(), a.getSaldo(),
                a.getEstado(), avance, aporteSugerido(a), a.cumplido(), a.getCumplidoEn());
    }

    /**
     * Lo que falta dividido entre los días que quedan hasta la fecha objetivo (ambos incluidos). Si hoy ya hubo un
     * aporte, se cuenta desde mañana. Vencida la fecha, se sugiere todo lo que falta.
     */
    private BigDecimal aporteSugerido(FondoApartado a) {
        if (a.getMeta() == null || a.getFechaObjetivo() == null || !a.abierto()) {
            return null;
        }
        BigDecimal falta = a.getMeta().subtract(a.getSaldo());
        if (falta.signum() <= 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        LocalDate hoy = Fechas.hoy();
        boolean aportoHoy = a.getId() != null && movimientos.existsByApartadoIdAndFechaAndTipoIn(a.getId(), hoy,
                List.of(FondoMovimiento.ENTRADA, FondoMovimiento.TRASPASO_ENTRADA));
        LocalDate inicio = aportoHoy ? hoy.plusDays(1) : hoy;
        long dias = ChronoUnit.DAYS.between(inicio, a.getFechaObjetivo()) + 1;
        if (dias <= 0) {
            return falta;
        }
        return falta.divide(BigDecimal.valueOf(dias), 2, RoundingMode.HALF_UP);
    }

    List<ApartadoVista> vistas(List<FondoApartado> lista) {
        return new ArrayList<>(lista.stream().map(this::vista).toList());
    }
}
