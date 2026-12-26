package pe.gestion.compras.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.MovimientosCuentas;
import pe.gestion.compartido.api.OperacionesCompraCaja;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.compras.datos.Proveedor;
import pe.gestion.compras.datos.RepositoriosCompras.DocumentoPagarRepositorio;
import pe.gestion.compras.datos.RepositoriosCompras.ProveedorRepositorio;

/** Validaciones, numeración y movimientos de dinero comunes a pedidos, compras, recepciones y cuentas por pagar. */
@Component
public class SoporteCompras {

    public static final String CAJA = "CAJA";
    public static final String FONDO = "FONDO";
    public static final String EXTERNO = "EXTERNO";
    public static final String CUENTA = "CUENTA";
    public static final Set<String> ORIGENES = Set.of(CAJA, FONDO, EXTERNO);
    public static final Set<String> ORIGENES_CON_CUENTA = Set.of(CAJA, FONDO, EXTERNO, CUENTA);
    private static final String NATURALEZA_COMPRA = "COMPRA_MERCADERIA";

    public static final String PEDIDO = "PEDIDO";
    public static final String RECEPCION = "RECEPCION";

    /** Pago o abono pedido por el usuario. */
    public record PagoDatos(String origen, BigDecimal monto, String medio, String referencia, UUID cajaId,
                            UUID apartadoId, UUID cuentaId) {}

    /** Dónde quedó registrado el dinero: sesión de caja o apartado del fondo, y su movimiento. */
    public record Registro(UUID sesionId, UUID apartadoId, UUID movimientoId) {
        static final Registro EXTERNO = new Registro(null, null, null);
    }

    @PersistenceContext
    private EntityManager em;

    private final ListasValores listas;
    private final ProveedorRepositorio proveedores;
    private final ObjectProvider<OperacionesCompraCaja> caja;
    private final ObjectProvider<MovimientosCuentas> cuentasDinero;
    private final DocumentoPagarRepositorio documentos;
    private final SedeConsulta sedes;

    SoporteCompras(ListasValores listas, ProveedorRepositorio proveedores, ObjectProvider<OperacionesCompraCaja> caja,
                   ObjectProvider<MovimientosCuentas> cuentasDinero, DocumentoPagarRepositorio documentos,
                   SedeConsulta sedes) {
        this.documentos = documentos;
        this.sedes = sedes;
        this.cuentasDinero = cuentasDinero;
        this.listas = listas;
        this.proveedores = proveedores;
        this.caja = caja;
    }

    // ---------- Valores ----------

    static final BigDecimal CERO = BigDecimal.ZERO.setScale(2);

    static BigDecimal dinero(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    static String texto(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    static String obligatorio(String valor, String campo, String mensaje) {
        String t = texto(valor);
        if (t == null) {
            throw ErrorNegocio.validacion(campo, mensaje);
        }
        return t;
    }

    static String largo(String valor, int maximo, String campo) {
        if (valor != null && valor.length() > maximo) {
            throw ErrorNegocio.validacion(campo, "Admite hasta " + maximo + " caracteres");
        }
        return valor;
    }

    static BigDecimal positivo(BigDecimal monto, String campo) {
        if (monto == null || monto.signum() <= 0) {
            throw ErrorNegocio.validacion(campo, "El monto debe ser mayor que cero");
        }
        return dinero(monto);
    }

    static LocalDate fechaNoFutura(LocalDate fecha, String campo) {
        LocalDate f = fecha == null ? Fechas.hoy() : fecha;
        if (f.isAfter(Fechas.hoy())) {
            throw ErrorNegocio.validacion(campo, "La fecha no puede ser futura");
        }
        return f;
    }

    static String clave(String clave) {
        String c = texto(clave);
        if (c != null && c.length() > 100) {
            throw ErrorNegocio.validacion("Idempotency-Key", "La clave de idempotencia admite hasta 100 caracteres");
        }
        return c;
    }

    static boolean tiene(String... permisos) {
        Set<String> p = UsuarioActual.permisos();
        for (String x : permisos) {
            if (p.contains(x)) return true;
        }
        return false;
    }

    /** Códigos de una lista (tallas, colores) validados contra los activos de la empresa; nulo si no hay. */
    List<String> codigos(String lista, List<String> valores, String campo) {
        if (valores == null || valores.isEmpty()) {
            return null;
        }
        LinkedHashSet<String> r = new LinkedHashSet<>();
        for (String v : valores) {
            String c = obligatorio(v, campo, "Indique un valor de la lista " + lista).toUpperCase(Locale.ROOT);
            listas.activoRequerido(lista, c, campo);
            r.add(c);
        }
        return new ArrayList<>(r);
    }

    /** Nombres para mostrar de los códigos de una lista. */
    List<String> nombres(String lista, List<String> codigos) {
        if (codigos == null) return List.of();
        return codigos.stream().map(c -> listas.item(lista, c).map(ListasValores.Item::nombre).orElse(c)).toList();
    }

    String itemActivo(String lista, String codigo, String campo) {
        String c = obligatorio(codigo, campo, "Indique un valor de la lista " + lista).toUpperCase(Locale.ROOT);
        listas.activoRequerido(lista, c, campo);
        return c;
    }

    String nombreItem(String lista, String codigo) {
        return codigo == null ? null : listas.item(lista, codigo).map(ListasValores.Item::nombre).orElse(codigo);
    }

    /** Siguiente número de pedido (P-0001) o recepción (R-0001) de la sede, sin huecos por concurrencia. */
    String siguienteNumero(UUID sede, String tipo) {
        Number n = (Number) em.createNativeQuery("""
                        INSERT INTO correlativo_compras (sede_id, tipo, ultimo) VALUES (:sede, :tipo, 1)
                        ON CONFLICT (sede_id, tipo) DO UPDATE SET ultimo = correlativo_compras.ultimo + 1
                        RETURNING ultimo""")
                .setParameter("sede", sede).setParameter("tipo", tipo).getSingleResult();
        return (PEDIDO.equals(tipo) ? "P-" : "R-") + String.format("%04d", n.intValue());
    }

    // ---------- Proveedores ----------

    Proveedor proveedorActivo(UUID id, String campo) {
        Proveedor p = proveedores.findById(id).orElseThrow(() -> ErrorNegocio.validacion(campo, "Proveedor no encontrado"));
        if (!p.isActivo()) {
            throw ErrorNegocio.validacion(campo, "El proveedor " + p.getNombre() + " está desactivado");
        }
        return p;
    }

    Optional<Proveedor> proveedor(UUID id) {
        return id == null ? Optional.empty() : proveedores.findById(id);
    }

    String nombreProveedor(UUID id) {
        return proveedor(id).map(Proveedor::getNombre).orElse(null);
    }

    /** Deuda pendiente con el proveedor en las sedes del usuario. */
    BigDecimal deuda(UUID proveedorId) {
        Optional<Set<UUID>> propias = sedes.accesibles();
        return dinero(documentos.deuda(proveedorId, propias.isEmpty(), enConsulta(propias)));
    }

    // ---------- Sedes ----------

    /** Sedes para un filtro {@code in}, que no admite un conjunto vacío. */
    static Set<UUID> enConsulta(Optional<Set<UUID>> sedes) {
        return sedes.filter(s -> !s.isEmpty()).orElse(Set.of(ComprasServicio.SIN_SEDE));
    }

    /** El documento guardado con una clave ya usada solo se devuelve a quien tiene su sede. */
    void exigirClavePropia(UUID sedeId) {
        if (!sedes.visible(sedeId)) {
            throw ErrorNegocio.accesoDenegado("SEDE_NO_PERMITIDA",
                    "La clave de idempotencia ya se usó en una sede a la que no tiene acceso");
        }
    }

    // ---------- Dinero ----------

    private OperacionesCompraCaja cajaDisponible() {
        OperacionesCompraCaja c = caja.getIfAvailable();
        if (c == null || !c.disponible()) {
            throw ErrorNegocio.regla("CAJA_NO_DISPONIBLE",
                    "El módulo de caja no está activo; registre el pago con origen EXTERNO");
        }
        return c;
    }

    private MovimientosCuentas finanzasDisponible() {
        MovimientosCuentas c = cuentasDinero.getIfAvailable();
        if (c == null || !c.disponible()) {
            throw ErrorNegocio.regla("FINANZAS_NO_DISPONIBLE",
                    "El módulo de finanzas no está activo: no se puede pagar desde una cuenta de dinero");
        }
        return c;
    }

    /** Valida un pago (origen, monto y medio) y devuelve su monto redondeado; sin origen CUENTA. */
    BigDecimal validarPago(PagoDatos p, String campo) {
        return validarPago(p, campo, false);
    }

    /** Valida un pago; con {@code admiteCuenta} acepta el origen CUENTA (módulo FINANZAS). */
    BigDecimal validarPago(PagoDatos p, String campo, boolean admiteCuenta) {
        Set<String> origenes = admiteCuenta ? ORIGENES_CON_CUENTA : ORIGENES;
        if (p == null || p.origen() == null || !origenes.contains(p.origen())) {
            throw ErrorNegocio.validacion(campo + ".origen", "Indique el origen: " + origenes);
        }
        if (CUENTA.equals(p.origen())) {
            finanzasDisponible();
            if (p.cuentaId() == null) {
                throw ErrorNegocio.validacion(campo + ".cuentaId", "Indique la cuenta de dinero");
            }
        }
        BigDecimal monto = positivo(p.monto(), campo + ".monto");
        if (EXTERNO.equals(p.origen())) {
            largo(obligatorio(p.medio(), campo + ".medio",
                    "Indique el medio externo (dinero del dueño, transferencia, Yape u otro)"), 60, campo + ".medio");
        }
        largo(texto(p.referencia()), 100, campo + ".referencia");
        if (FONDO.equals(p.origen()) && !tiene("CAJA:OPERAR")) {
            throw ErrorNegocio.accesoDenegado("PERMISO_REQUERIDO", "Pagar desde el fondo requiere el permiso CAJA:OPERAR");
        }
        // Sacar dinero de una cuenta es una operación de finanzas, antes de consultar la cuenta (cambio
        // exigir-finanzas-al-pagar-desde-cuenta).
        if (CUENTA.equals(p.origen()) && !tiene("FINANZAS:OPERAR")) {
            throw ErrorNegocio.accesoDenegado("PERMISO_REQUERIDO",
                    "Pagar desde una cuenta de dinero requiere el permiso FINANZAS:OPERAR");
        }
        if (CAJA.equals(p.origen()) || FONDO.equals(p.origen())) {
            cajaDisponible();
        }
        return monto;
    }

    /** Registra la salida de dinero según el origen del pago. */
    Registro salida(UUID sede, PagoDatos p, BigDecimal monto, String categoriaCaja, UUID proveedorId,
                    String proveedor, UUID empleadoId, String origenOperacion, UUID referencia, LocalDate fecha,
                    String motivo) {
        return switch (p.origen()) {
            case CAJA -> {
                var s = cajaDisponible().egresoCaja(sede, p.cajaId(), categoriaCaja, monto, proveedorId, proveedor,
                        empleadoId, origenOperacion, referencia, motivo);
                yield new Registro(s.sesionId(), null, s.movimientoId());
            }
            case FONDO -> {
                var s = cajaDisponible().salidaFondo(sede, p.apartadoId(), proveedorId, proveedor, monto, fecha,
                        origenOperacion, referencia, motivo);
                yield new Registro(null, s.apartadoId(), s.movimientoId());
            }
            case CUENTA -> {
                MovimientosCuentas finanzas = finanzasDisponible();
                finanzas.exigirSede(p.cuentaId(), "cuentaId");
                UUID m = finanzas.egreso(p.cuentaId(), fecha, monto, NATURALEZA_COMPRA, categoriaCaja,
                        proveedorId, proveedor, origenOperacion, referencia, motivo);
                yield new Registro(null, null, m);
            }
            default -> Registro.EXTERNO;
        };
    }

    /**
     * Revierte una salida de dinero anterior: ingreso de reversión en la caja, entrada al fondo o reversión en la
     * cuenta de dinero de los movimientos registrados con el origen de la operación y su referencia.
     */
    void revertir(UUID sede, String origen, UUID cajaId, UUID apartadoId, BigDecimal monto, String categoriaCaja,
                  UUID proveedorId, String proveedor, String origenOperacion, String origenAnulacion, UUID referencia,
                  String motivo) {
        switch (origen) {
            case CUENTA -> {
                MovimientosCuentas c = cuentasDinero.getIfAvailable();
                if (c != null) {
                    c.revertir(origenOperacion, referencia, origenAnulacion, motivo);
                }
            }
            case CAJA -> cajaDisponible().revertirEnCaja(sede, cajaId, categoriaCaja, monto, proveedorId, proveedor,
                    origenAnulacion, referencia, motivo);
            case FONDO -> cajaDisponible().revertirEnFondo(sede, apartadoId, proveedorId, proveedor, monto,
                    Fechas.hoy(), origenAnulacion, referencia, motivo);
            default -> { }
        }
    }

    /** Naturaleza de una categoría de egreso de caja (para validar gastos de recepción). */
    String naturalezaEgreso(String categoria, String campo) {
        String c = obligatorio(categoria, campo, "Indique la categoría del gasto");
        return listas.activoRequerido(ListasValores.CATEGORIA_EGRESO_CAJA, c, campo).atributoTexto("naturaleza");
    }
}
