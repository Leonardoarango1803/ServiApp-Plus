package pe.gestion.facturacion;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;

/** Ayudas de las pruebas de consulta, descarga y registro de ventas: emisión manual y una segunda sede con serie. */
abstract class PruebaConsultaComprobantes extends PruebaFacturacion {

    protected static Map<String, Object> clienteDoc(String tipo, String numero, String nombre) {
        return Map.of("tipoDocumento", tipo, "numeroDocumento", numero, "nombre", nombre);
    }

    /** Línea manual sin producto: descripción, cantidad, precio con IGV y afectación. */
    protected static Map<String, Object> lineaLibre(String descripcion, Object cantidad, Object precio,
                                                    String afectacion) {
        return Map.of("descripcion", descripcion, "cantidad", cantidad, "precio", precio, "afectacion", afectacion);
    }

    /** Emite un comprobante manual en la sede (fecha nula: hoy) y devuelve la respuesta (vista breve). */
    protected JsonNode emitirManual(String sedeId, String tipo, LocalDate fecha, Map<String, Object> cliente,
                                    List<Map<String, Object>> lineas) {
        Map<String, Object> m = new HashMap<>(Map.of("sedeId", sedeId, "tipo", tipo, "lineas", lineas));
        if (fecha != null) m.put("fecha", fecha.toString());
        if (cliente != null) m.put("cliente", cliente);
        return exigir(post_(COMPROBANTES, e.token(), m), 201);
    }

    /** Sede con su código de establecimiento y una serie de boletas y otra de facturas; devuelve su id. */
    protected String sedeConSeries(String codigo, String nombre, String establecimiento, String boletas,
                                   String facturas) {
        String sede = nuevaSede(codigo, nombre);
        exigir(put_("/api/v1/facturacion/sedes/" + sede + "/establecimiento", e.token(),
                Map.of("codigoEstablecimiento", establecimiento)), 200);
        crearSerie(sede, "BOLETA", boletas);
        crearSerie(sede, "FACTURA", facturas);
        return sede;
    }

    /**
     * Nota de crédito ACEPTADA (anulación de la operación, motivo 01) de la factura indicada, insertada por SQL con la
     * serie FC01, el cliente de la factura y los importes dados (gravadas e IGV; total = suma); devuelve su id.
     */
    protected String insertarNota(Object facturaId, long numero, LocalDate fecha, String gravadas, String igv,
                                  boolean prueba) {
        Map<String, Object> f = comprobante(facturaId);
        String id = java.util.UUID.randomUUID().toString();
        java.math.BigDecimal total = new java.math.BigDecimal(gravadas).add(new java.math.BigDecimal(igv));
        sql(base(), "INSERT INTO comprobante (id, tipo, tipo_sunat, serie, numero, sede_id, origen, referencia_id, "
                + "motivo_nota_codigo, motivo_nota, fecha_emision, emitido_en, cliente_tipo_documento, "
                + "cliente_numero_documento, cliente_nombre, tasa_igv, gravadas, igv, total, estado, prueba, "
                + "creado_en, actualizado_en) VALUES ('" + id + "', 'NOTA_CREDITO', '07', 'FC01', " + numero + ", '"
                + f.get("sede_id") + "', 'ANULACION', '" + facturaId + "', '01', 'Anulación de la operación', DATE '"
                + fecha + "', now(), '" + f.get("cliente_tipo_documento") + "', '" + f.get("cliente_numero_documento")
                + "', '" + f.get("cliente_nombre") + "', 0.18, " + gravadas + ", " + igv + ", " + total
                + ", 'ACEPTADO', " + prueba + ", now(), now())");
        return id;
    }
}
