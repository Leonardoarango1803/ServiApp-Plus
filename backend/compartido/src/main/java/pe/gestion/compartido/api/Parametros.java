package pe.gestion.compartido.api;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import pe.gestion.compartido.numeros.NumerosAcotados;

/** Consulta de parámetros con herencia sede → empresa → global. Lo implementa plataforma. */
public interface Parametros {

    String STOCK_NEGATIVO = "PERMITIR_STOCK_NEGATIVO";
    String MODO_VENTAS = "MODO_VENTAS";
    String TASA_IGV = "TASA_IGV";
    String MONEDA = "MONEDA";
    String CAJA_OBLIGATORIA = "CAJA_OBLIGATORIA";
    String MODO_CAJA = "MODO_CAJA";
    String TOLERANCIA_CAJA = "TOLERANCIA_CAJA";
    String PLAZO_CREDITO_DIAS = "PLAZO_CREDITO_DIAS";
    String DESCUENTO_PERSONAL = "DESCUENTO_PERSONAL";
    String HORA_CAMBIO_TURNO = "HORA_CAMBIO_TURNO";
    String WHATSAPP_PEDIDOS = "WHATSAPP_PEDIDOS";
    String ENCABEZADO_PEDIDO = "ENCABEZADO_PEDIDO";
    String PLAZO_CREDITO_PROVEEDOR = "PLAZO_CREDITO_PROVEEDOR";
    String APROBACION_RECEPCION = "APROBACION_RECEPCION";
    String AVISOS_HORA_RESUMEN = "AVISOS_HORA_RESUMEN";
    String AVISOS_ANTICIPACION = "AVISOS_ANTICIPACION";
    String MARGEN_OBJETIVO = "MARGEN_OBJETIVO";
    String BASE_COSTO_PRECIO = "BASE_COSTO_PRECIO";
    String REDONDEO_PRECIO = "REDONDEO_PRECIO";
    String ESTIMACION_PROMOCIONES = "ESTIMACION_PROMOCIONES";
    String PERIODO_BASE_DIAS = "PERIODO_BASE_DIAS";
    String PLAZO_ENVIO_COMPROBANTES_DIAS = "PLAZO_ENVIO_COMPROBANTES_DIAS";
    String PLAZO_BAJA_COMPROBANTES_DIAS = "PLAZO_BAJA_COMPROBANTES_DIAS";
    /** CADA_VENTA o A_PEDIDO. */
    String EMISION_COMPROBANTES = "EMISION_COMPROBANTES";

    Optional<String> valor(String codigo, UUID sedeId);

    default boolean booleano(String codigo, UUID sedeId, boolean defecto) {
        return valor(codigo, sedeId).map(Boolean::parseBoolean).orElse(defecto);
    }

    default int entero(String codigo, UUID sedeId, int defecto) {
        return valor(codigo, sedeId).map(v -> Integer.parseInt(v.trim())).orElse(defecto);
    }

    /** Valor decimal, con el límite común de los números: un valor fuera de él falla rápido, sin calcular. */
    default BigDecimal decimal(String codigo, UUID sedeId, BigDecimal defecto) {
        return valor(codigo, sedeId).map(NumerosAcotados::leer).orElse(defecto);
    }

    /** Establece el valor a nivel de empresa (sedeId nulo) o de sede. */
    void establecer(String codigo, String valor, UUID sedeId);
}
