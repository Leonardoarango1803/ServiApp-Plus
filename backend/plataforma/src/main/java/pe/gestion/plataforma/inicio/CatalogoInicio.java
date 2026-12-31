package pe.gestion.plataforma.inicio;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import pe.gestion.compartido.seguridad.Modulos;

/**
 * Tarjetas y accesos rápidos que puede llevar un inicio. Cada uno pide un módulo activo, si lo indica, y uno de sus
 * permisos, si los indica. Un permiso solo cuenta si su módulo está activo. El catálogo no da datos: cada tarjeta usa
 * las rutas de su módulo, con sus permisos.
 */
public final class CatalogoInicio {

    private CatalogoInicio() {}

    public static final int ANCHO_MAXIMO = 12;
    public static final int MAX_ACCESOS = 6;

    public enum Tarjeta {
        RESUMEN(null, Set.of(), 3, 3),
        TAREAS(null, Set.of(), 5, 4),
        AGENDA(null, Set.of(), 4, 3),
        VENTAS_SEMANA(Modulos.REPORTES, Set.of("VENTAS:REPORTE"), 6, 4),
        MEDIOS_PAGO(Modulos.REPORTES, Set.of("VENTAS:REPORTE"), 4, 3),
        POR_COBRAR(Modulos.VENTAS, Set.of("VENTAS:CUENTAS", "VENTAS:COBRAR"), 4, 3),
        POR_REPONER(Modulos.INVENTARIO, Set.of("INVENTARIO:VER"), 4, 3),
        SEDES(Modulos.VENTAS, Set.of("VENTAS:REPORTE"), 6, 4),
        VISTO_BUENO(null, Set.of("COMPRAS:APROBAR", "PLANILLA:PAGAR"), 6, 4),
        MI_CAJA(Modulos.CAJA, Set.of("CAJA:OPERAR"), 4, 3),
        TE_ESPERAN(null, Set.of("MESA_AYUDA:ATENDER", "TIENDA_WEB:PEDIDOS"), 4, 3),
        LLEGA_Y_SALE(null, Set.of("COMPRAS:RECIBIR", "INVENTARIO:TRASLADAR", "INVENTARIO:RECIBIR"), 7, 4),
        EQUIPO_HOY(Modulos.PERSONAL, Set.of("PERSONAL:VER"), 5, 4),
        PERSONAL_PENDIENTE(Modulos.PERSONAL, Set.of("PERSONAL:ASISTENCIA", "PERSONAL:HORARIOS"), 5, 4),
        COMPROBANTES(Modulos.FACTURACION, Set.of("FACTURACION:EMITIR", "FACTURACION:CONSULTAR"), 7, 4),
        REGISTRO_MES(Modulos.FACTURACION, Set.of("FACTURACION:CONSULTAR"), 5, 3),
        PEDIDOS_WEB(Modulos.TIENDA_WEB, Set.of("TIENDA_WEB:PEDIDOS"), 4, 3);

        private final String modulo;
        private final Set<String> permisos;
        private final int inicial;
        private final int minimo;

        Tarjeta(String modulo, Set<String> permisos, int inicial, int minimo) {
            this.modulo = modulo;
            this.permisos = permisos;
            this.inicial = inicial;
            this.minimo = minimo;
        }

        public String modulo() { return modulo; }
        public Set<String> permisos() { return permisos; }
        public int inicial() { return inicial; }
        public int minimo() { return minimo; }
    }

    public enum Acceso {
        NUEVA_VENTA(Modulos.VENTAS, "VENTAS:CREAR"),
        REGISTRAR_COBRO(Modulos.VENTAS, "VENTAS:COBRAR"),
        CERRAR_CAJA(Modulos.CAJA, "CAJA:OPERAR"),
        RECIBIR_PEDIDO(Modulos.COMPRAS, "COMPRAS:RECIBIR"),
        NUEVO_TRASLADO(Modulos.INVENTARIO, "INVENTARIO:TRASLADAR"),
        AGREGAR_PRODUCTO(Modulos.INVENTARIO, "INVENTARIO:EDITAR"),
        CAMBIAR_PRECIO(Modulos.PRECIOS, "PRECIOS:CAMBIAR"),
        RESPONDER_MENSAJES(Modulos.MESA_AYUDA, "MESA_AYUDA:ATENDER"),
        REGISTRAR_GASTO(Modulos.FINANZAS, "FINANZAS:OPERAR"),
        MARCAR_ASISTENCIA(Modulos.PERSONAL, "PERSONAL:ASISTENCIA"),
        VER_TURNOS(Modulos.PERSONAL, "PERSONAL:VER"),
        INVITAR_PERSONA(Modulos.CONFIGURACION, "CONFIGURACION:USUARIOS"),
        EMITIR_COMPROBANTE(Modulos.FACTURACION, "FACTURACION:EMITIR"),
        VER_COMPROBANTES(Modulos.FACTURACION, "FACTURACION:CONSULTAR"),
        REGISTRO_VENTAS(Modulos.FACTURACION, "FACTURACION:CONSULTAR"),
        VER_REPORTES(Modulos.REPORTES, "REPORTES:VER");

        private final String modulo;
        private final Set<String> permisos;

        Acceso(String modulo, String permiso) {
            this.modulo = modulo;
            this.permisos = Set.of(permiso);
        }

        public String modulo() { return modulo; }
        public Set<String> permisos() { return permisos; }
    }

    /** El original del rol Administrador. */
    static final List<Tarjeta> TARJETAS_ADMINISTRADOR = List.of(Tarjeta.RESUMEN, Tarjeta.TAREAS, Tarjeta.AGENDA,
            Tarjeta.SEDES, Tarjeta.VISTO_BUENO);
    static final List<Acceso> ACCESOS_ADMINISTRADOR = List.of(Acceso.NUEVA_VENTA, Acceso.RECIBIR_PEDIDO,
            Acceso.REGISTRAR_GASTO);
    /** El original de los demás roles; los accesos son los tres primeros del catálogo que permitan sus permisos. */
    static final List<Tarjeta> TARJETAS_OTROS = List.of(Tarjeta.RESUMEN, Tarjeta.TAREAS, Tarjeta.AGENDA);
    static final int ACCESOS_OTROS = 3;

    static Optional<Tarjeta> tarjeta(String codigo) {
        return Arrays.stream(Tarjeta.values()).filter(t -> t.name().equals(codigo)).findFirst();
    }

    static Optional<Acceso> acceso(String codigo) {
        return Arrays.stream(Acceso.values()).filter(a -> a.name().equals(codigo)).findFirst();
    }
}
