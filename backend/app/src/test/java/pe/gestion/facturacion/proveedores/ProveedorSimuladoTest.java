package pe.gestion.facturacion.proveedores;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import pe.gestion.facturacion.proveedores.ProveedorFacturacion.Cliente;
import pe.gestion.facturacion.proveedores.ProveedorFacturacion.Documento;
import pe.gestion.facturacion.proveedores.ProveedorFacturacion.Emisor;
import pe.gestion.facturacion.proveedores.ProveedorFacturacion.ItemResumen;
import pe.gestion.facturacion.proveedores.ProveedorFacturacion.Linea;
import pe.gestion.facturacion.proveedores.ProveedorFacturacion.Referencia;
import pe.gestion.facturacion.proveedores.ProveedorFacturacion.Resultado;

/**
 * Cambio facturacion-electronica-sunat, tarea 3.2: el proveedor {@code SIMULADO} decide por el nombre del cliente,
 * difiere un ciclo los tickets de resúmenes y bajas, devuelve archivos de muestra y solo admite el modo PRUEBA.
 */
class ProveedorSimuladoTest {

    private static final Map<String, String> CREDENCIALES = Map.of("usuario", "empresa-demo",
            "clave", "pse_test_9f8e7d61");
    private static final Emisor EMISOR = new Emisor("20123456789", "Bodega Demo SAC", "Av. Lima 123", "0000");

    private final ProveedorSimulado proveedor = new ProveedorSimulado();

    private static Documento documento(String tipoSunat, String serie, long numero, String cliente, String total,
                                       Referencia referencia) {
        BigDecimal t = new BigDecimal(total);
        BigDecimal valor = t.divide(new BigDecimal("1.18"), 2, java.math.RoundingMode.HALF_UP);
        Linea l = new Linea(1, "P1", "Producto", "NIU", BigDecimal.ONE, t, valor, "10", valor, t.subtract(valor), t);
        return new Documento(tipoSunat, serie, numero, LocalDate.of(2026, 3, 10), EMISOR,
                new Cliente("6", "20601234567", cliente, null), "PEN", new BigDecimal("0.18"), List.of(l), valor,
                BigDecimal.ZERO, BigDecimal.ZERO, t.subtract(valor), t, "CONTADO", null, List.of(), referencia);
    }

    private static Documento factura(String cliente) {
        return documento("01", "F001", 15, cliente, "118.00", null);
    }

    @Test
    void comprobanteAceptadoPorElProveedor() {
        Resultado r = proveedor.enviar(CREDENCIALES, "PRUEBA", factura("Comercial Andina SAC"));
        assertThat(r.estado()).isEqualTo(ProveedorFacturacion.ACEPTADO);
        assertThat(r.codigo()).isEqualTo("0");
        assertThat(r.observaciones()).isEmpty();
        assertThat(r.ticket()).isNull();
        assertThat(r.hash()).hasSize(28).isEqualTo(ProveedorSimulado.hash("F001-15-118.00"));
        assertThat(proveedor.enviar(CREDENCIALES, "PRUEBA", factura("Otro cliente")).hash()).isEqualTo(r.hash());
        String xml = new String(r.archivos().xml(), StandardCharsets.UTF_8);
        assertThat(xml).contains("F001-15").contains("118.00");
        assertThat(new String(r.archivos().cdr(), StandardCharsets.UTF_8)).contains("<ResponseCode>0</ResponseCode>");
        byte[] pdf = r.archivos().pdf();
        String textoPdf = new String(pdf, StandardCharsets.ISO_8859_1);
        assertThat(textoPdf).startsWith("%PDF-1.4").endsWith("%%EOF\n").contains("F001-15").contains("startxref");
        // La tabla de referencias apunta a cada objeto.
        int xref = Integer.parseInt(textoPdf.substring(textoPdf.indexOf("startxref\n") + 10,
                textoPdf.indexOf("\n%%EOF")).trim());
        assertThat(textoPdf.substring(xref)).startsWith("xref");
        assertThat(textoPdf.substring(textoPdf.indexOf("0000000000 65535 f \n") + 20, textoPdf.indexOf("0000000000 65535 f \n") + 30))
                .satisfies(pos -> assertThat(textoPdf.substring(Integer.parseInt(pos))).startsWith("1 0 obj"));
    }

    @Test
    void rechazoSimulado() {
        Resultado r = proveedor.enviar(CREDENCIALES, "PRUEBA", factura("  rechazar sac "));
        assertThat(r.estado()).isEqualTo(ProveedorFacturacion.RECHAZADO);
        assertThat(r.codigo()).isEqualTo("2800");
        assertThat(r.mensaje()).isNotBlank();
        assertThat(r.archivos().pdf()).isNull();
        assertThat(new String(r.archivos().cdr(), StandardCharsets.UTF_8)).contains("2800");
    }

    @Test
    void aceptadoConObservaciones() {
        Resultado r = proveedor.enviar(CREDENCIALES, "PRUEBA", factura("OBSERVAR EIRL"));
        assertThat(r.estado()).isEqualTo(ProveedorFacturacion.ACEPTADO_CON_OBSERVACIONES);
        assertThat(r.observaciones()).hasSize(1);
        assertThat(r.hash()).isNotBlank();
        assertThat(r.archivos().pdf()).isNotNull();
    }

    @Test
    void proveedorQueNoResponde() {
        assertThatThrownBy(() -> proveedor.enviar(CREDENCIALES, "PRUEBA", factura("Sin respuesta SAC")))
                .isInstanceOf(ProveedorNoDisponible.class);
    }

    @Test
    void boletasYNotasDeBoletaTambienSeEnvianUnaPorUna() {
        Documento boleta = documento("03", "B001", 7, "Juan Pérez", "25.50", null);
        assertThat(proveedor.enviar(CREDENCIALES, "PRUEBA", boleta).estado()).isEqualTo(ProveedorFacturacion.ACEPTADO);
        Documento nota = documento("07", "B001", 8, "Juan Pérez", "25.50",
                new Referencia("03", "B001", 7, "01", "Anulación de la operación"));
        assertThat(proveedor.enviar(CREDENCIALES, "PRUEBA", nota).estado()).isEqualTo(ProveedorFacturacion.ACEPTADO);
    }

    @Test
    void resumenACargoDeLaPlataforma() {
        assertThat(proveedor.resumenPorPlataforma()).isTrue();
        assertThat(proveedor.codigo()).isEqualTo("SIMULADO");
        assertThat(proveedor.credenciales()).containsExactly("usuario", "clave");
    }

    @Test
    void resumenConTicketDiferidoUnCiclo() {
        List<ItemResumen> items = List.of(
                new ItemResumen(documento("03", "B001", 1, "Ana", "10.00", null), "ADICIONAR"),
                new ItemResumen(documento("03", "B001", 2, "Luis", "12.00", null), "ANULAR"));
        Resultado enviado = proveedor.enviarResumen(CREDENCIALES, "PRUEBA", "RC-20260310-1", LocalDate.of(2026, 3, 10),
                EMISOR, items);
        assertThat(enviado.estado()).isEqualTo(ProveedorFacturacion.EN_PROCESO);
        assertThat(enviado.ticket()).isNotBlank();
        Resultado primera = proveedor.consultarTicket(CREDENCIALES, "PRUEBA", enviado.ticket());
        assertThat(primera.estado()).isEqualTo(ProveedorFacturacion.EN_PROCESO);
        Resultado segunda = proveedor.consultarTicket(CREDENCIALES, "PRUEBA", enviado.ticket());
        assertThat(segunda.estado()).isEqualTo(ProveedorFacturacion.ACEPTADO);
        assertThat(segunda.archivos().cdr()).isNotNull();
        assertThat(proveedor.consultarTicket(CREDENCIALES, "PRUEBA", enviado.ticket()).estado())
                .isEqualTo(ProveedorFacturacion.ACEPTADO);

        // Un cliente "RECHAZAR" rechaza el resumen entero.
        Resultado otro = proveedor.enviarResumen(CREDENCIALES, "PRUEBA", "RC-20260310-2", LocalDate.of(2026, 3, 10),
                EMISOR, List.of(new ItemResumen(documento("03", "B001", 3, "RECHAZAR Pérez", "8.00", null),
                        "ADICIONAR")));
        assertThat(proveedor.consultarTicket(CREDENCIALES, "PRUEBA", otro.ticket()).estado())
                .isEqualTo(ProveedorFacturacion.EN_PROCESO);
        Resultado rechazo = proveedor.consultarTicket(CREDENCIALES, "PRUEBA", otro.ticket());
        assertThat(rechazo.estado()).isEqualTo(ProveedorFacturacion.RECHAZADO);
        assertThat(rechazo.codigo()).isEqualTo("2800");
    }

    @Test
    void bajaConTicketDiferidoUnCiclo() {
        Documento f = factura("Comercial Andina SAC");
        Resultado baja = proveedor.enviarBaja(CREDENCIALES, "PRUEBA", "RA-20260311-1", EMISOR, f, "Error en el RUC");
        assertThat(baja.estado()).isEqualTo(ProveedorFacturacion.EN_PROCESO);
        assertThat(proveedor.consultarTicket(CREDENCIALES, "PRUEBA", baja.ticket()).estado())
                .isEqualTo(ProveedorFacturacion.EN_PROCESO);
        assertThat(proveedor.consultarTicket(CREDENCIALES, "PRUEBA", baja.ticket()).estado())
                .isEqualTo(ProveedorFacturacion.ACEPTADO);

        Resultado mala = proveedor.enviarBaja(CREDENCIALES, "PRUEBA", "RA-20260311-2", EMISOR, f, "rechazar: prueba");
        proveedor.consultarTicket(CREDENCIALES, "PRUEBA", mala.ticket());
        assertThat(proveedor.consultarTicket(CREDENCIALES, "PRUEBA", mala.ticket()).estado())
                .isEqualTo(ProveedorFacturacion.RECHAZADO);
    }

    @Test
    void ticketInexistente() {
        Resultado r = proveedor.consultarTicket(CREDENCIALES, "PRUEBA", "SIM-no-existe");
        assertThat(r.estado()).isEqualTo(ProveedorFacturacion.RECHAZADO);
        assertThat(r.codigo()).isEqualTo("0127");
        assertThat(r.mensaje()).isEqualTo("Ticket no existe");
    }

    @Test
    void credencialesSoloDePruebaYEnModoPrueba() {
        proveedor.verificarCredenciales(CREDENCIALES, "PRUEBA");
        assertThatThrownBy(() -> proveedor.verificarCredenciales(Map.of("usuario", "x", "clave", "pse_live_1234"),
                "PRUEBA")).isInstanceOf(CredencialesRechazadas.class).hasMessage("Credenciales inválidas");
        assertThatThrownBy(() -> proveedor.verificarCredenciales(Map.of("usuario", " ", "clave", "pse_test_1234"),
                "PRUEBA")).isInstanceOf(CredencialesRechazadas.class);
        assertThatThrownBy(() -> proveedor.verificarCredenciales(CREDENCIALES, "PRODUCCION"))
                .isInstanceOf(CredencialesRechazadas.class).hasMessageContaining("PRUEBA");
    }
}
