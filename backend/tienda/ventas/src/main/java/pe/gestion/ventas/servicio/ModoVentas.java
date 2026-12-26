package pe.gestion.ventas.servicio;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Component;

import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;

/** Modo de ventas por empresa/sede y validaciones comunes de medios de pago. */
@Component
public class ModoVentas {

    public static final String REPORTE_DIARIO = "REPORTE_DIARIO";
    public static final String DETALLADO = "DETALLADO";
    public static final String AMBOS = "AMBOS";
    public static final Set<String> MODOS = Set.of(REPORTE_DIARIO, DETALLADO, AMBOS);

    private final Parametros parametros;
    private final SedeConsulta sedes;
    private final ListasValores listas;

    ModoVentas(Parametros parametros, SedeConsulta sedes, ListasValores listas) {
        this.parametros = parametros;
        this.sedes = sedes;
        this.listas = listas;
    }

    public String modo(UUID sedeId) {
        return parametros.valor(Parametros.MODO_VENTAS, sedes.resolver(sedeId)).orElse(DETALLADO);
    }

    public void establecer(String modo, UUID sedeId) {
        if (!MODOS.contains(modo)) {
            throw ErrorNegocio.validacion("modo", "Modo de ventas no válido; use uno de " + MODOS);
        }
        // Sin sede vale para toda la empresa: lo configura solo quien tiene acceso a todas las sedes.
        if (sedeId == null && !sedes.accesoTotal()) {
            throw ErrorNegocio.accesoDenegado("SEDE_NO_PERMITIDA",
                    "Configurar el modo de ventas de toda la empresa requiere acceso a todas las sedes");
        }
        parametros.establecer(Parametros.MODO_VENTAS, modo, sedeId == null ? null : sedes.resolverParaEscribir(sedeId));
    }

    void exigirDetallado(UUID sedeId) {
        String modo = modo(sedeId);
        if (REPORTE_DIARIO.equals(modo)) {
            throw ErrorNegocio.regla("MODO_VENTAS_NO_PERMITE",
                    "La sede está configurada en modo " + modo + ": no se registran ventas detalladas").con("modo", modo);
        }
    }

    void exigirReporte(UUID sedeId) {
        String modo = modo(sedeId);
        if (DETALLADO.equals(modo)) {
            throw ErrorNegocio.regla("MODO_VENTAS_NO_PERMITE",
                    "La sede está configurada en modo " + modo + ": no se registran reportes diarios").con("modo", modo);
        }
    }

    /** Valida medios de pago activos y montos positivos. */
    void validarPagos(Map<String, BigDecimal> pagos) {
        if (pagos == null || pagos.isEmpty()) {
            throw ErrorNegocio.validacion("pagos", "Indique al menos un medio de pago");
        }
        pagos.forEach((medio, monto) -> {
            listas.activoRequerido(ListasValores.MEDIO_PAGO, medio, "pagos");
            if (monto == null || monto.signum() < 0) {
                throw ErrorNegocio.validacion("pagos", "Monto no válido para " + medio);
            }
        });
    }

    /** Medio "Descuento por planilla": el monto se carga al empleado y no mueve dinero. */
    boolean esPlanilla(String medio) {
        return listas.item(ListasValores.MEDIO_PAGO, medio).map(i -> i.atributoVerdadero("planilla")).orElse(false);
    }

    /** Un reporte declarado (a mano o en el cierre de caja) no acepta el medio de planilla: entra por los consumos. */
    void rechazarPlanilla(Map<String, BigDecimal> pagos) {
        pagos.forEach((medio, monto) -> {
            if (esPlanilla(medio)) {
                throw ErrorNegocio.validacion("pagos", "El medio " + medio
                        + " no se declara: registre los consumos del personal en /consumos-personal");
            }
        });
    }

    /** Medio "Pago en línea": lo cobra la pasarela y solo entra por la entrega de un pedido pagado en línea. */
    boolean esEnLinea(String medio) {
        return listas.item(ListasValores.MEDIO_PAGO, medio).map(i -> i.atributoVerdadero("enLinea")).orElse(false);
    }

    /** Una venta, un reporte o un cobro registrados a mano no aceptan el medio de pago en línea. */
    void rechazarEnLinea(Map<String, BigDecimal> pagos, String campo) {
        pagos.keySet().forEach(medio -> {
            if (esEnLinea(medio)) {
                throw ErrorNegocio.validacion(campo, "El medio " + medio
                        + " solo entra al entregar un pedido pagado en línea");
            }
        });
    }

    boolean esACuenta(String medio) {
        return listas.item(ListasValores.MEDIO_PAGO, medio).map(i -> i.atributoVerdadero("aCuenta")).orElse(false);
    }

    /** Medio de pago en efectivo: el primero activo marcado con el atributo {@code efectivo}, o EFECTIVO. */
    String medioEfectivo() {
        return listas.items(ListasValores.MEDIO_PAGO).stream()
                .filter(i -> i.activo() && i.atributoVerdadero("efectivo"))
                .map(ListasValores.Item::codigo).findFirst().orElse("EFECTIVO");
    }

    /** Verdadero si el medio es efectivo. */
    boolean esEfectivo(String medio) {
        return listas.item(ListasValores.MEDIO_PAGO, medio).map(i -> i.atributoVerdadero("efectivo")).orElse(false);
    }
}
