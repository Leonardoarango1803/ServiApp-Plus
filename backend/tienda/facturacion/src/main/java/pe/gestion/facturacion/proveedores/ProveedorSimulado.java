package pe.gestion.facturacion.proveedores;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.stereotype.Component;

/**
 * Proveedor {@code SIMULADO}: se comporta como un PSE sin conectarse a nadie, para pruebas y demostraciones. Sus
 * comprobantes no tienen validez ante SUNAT. Solo admite el modo PRUEBA y espera que la plataforma arme el resumen
 * diario de boletas.
 * <ul>
 *   <li>Credenciales: un {@code usuario} cualquiera y una {@code clave} que empieza por {@value #PREFIJO_CLAVE}.</li>
 *   <li>Resultado por el nombre del cliente (sin distinguir mayúsculas): empieza por "RECHAZAR", rechazado con el
 *   código 2800; por "OBSERVAR", aceptado con una observación; por "SIN RESPUESTA", no responde
 *   ({@link ProveedorNoDisponible}); en otro caso, aceptado.</li>
 *   <li>Resúmenes y bajas responden EN_PROCESO con un ticket guardado en memoria; su resultado se entrega desde la
 *   segunda consulta del ticket (diferido un ciclo). Un resumen se rechaza (2800) si algún cliente empieza por
 *   "RECHAZAR"; una baja, si su motivo empieza por "RECHAZAR".</li>
 * </ul>
 */
@Component
public class ProveedorSimulado implements ProveedorFacturacion {

    public static final String CODIGO = "SIMULADO";
    public static final String PREFIJO_CLAVE = "pse_test_";
    public static final String CODIGO_RECHAZO = "2800";
    public static final String CODIGO_TICKET_INEXISTENTE = "0127";
    static final String RECHAZAR = "RECHAZAR";
    static final String OBSERVAR = "OBSERVAR";
    static final String SIN_RESPUESTA = "SIN RESPUESTA";

    /** Resultado planeado de un ticket y si ya se consultó una vez. */
    private record Ticket(Resultado resultado, AtomicBoolean consultado) {}

    /** Tickets que se recuerdan; al pasar este número se descartan los más antiguos (cambio limitar-rangos-y-ejecuciones). */
    static final int MAX_TICKETS = 10_000;

    private final Map<String, Ticket> tickets = java.util.Collections.synchronizedMap(
            new java.util.LinkedHashMap<String, Ticket>() {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Ticket> mayor) {
                    return size() > MAX_TICKETS;
                }
            });

    public ProveedorSimulado() {
        // Sin dependencias: también se usa en pruebas unitarias.
    }

    @Override
    public String codigo() {
        return CODIGO;
    }

    @Override
    public List<String> credenciales() {
        return List.of("usuario", "clave");
    }

    @Override
    public boolean resumenPorPlataforma() {
        return true;
    }

    @Override
    public void verificarCredenciales(Map<String, String> credenciales, String modo) {
        if (!"PRUEBA".equals(modo)) {
            throw new CredencialesRechazadas("El proveedor simulado solo admite el modo PRUEBA");
        }
        String usuario = credenciales == null ? null : credenciales.get("usuario");
        String clave = credenciales == null ? null : credenciales.get("clave");
        if (usuario == null || usuario.isBlank() || clave == null || !clave.startsWith(PREFIJO_CLAVE)) {
            throw new CredencialesRechazadas("Credenciales inválidas");
        }
    }

    // ---------- Envío ----------

    @Override
    public Resultado enviar(Map<String, String> credenciales, String modo, Documento documento) {
        String cliente = nombre(documento);
        String numero = documento.serie() + "-" + documento.numero();
        String hash = hash(numero + "-" + texto(documento.total()));
        byte[] xml = xml(documento);
        if (cliente.startsWith(SIN_RESPUESTA)) {
            throw new ProveedorNoDisponible("El proveedor simulado no respondió");
        }
        if (cliente.startsWith(RECHAZAR)) {
            String mensaje = "El comprobante " + numero + " fue rechazado: el cliente no es válido (simulado)";
            return new Resultado(RECHAZADO, CODIGO_RECHAZO, mensaje, List.of(), hash, null,
                    new Archivos(xml, cdr(numero, CODIGO_RECHAZO, mensaje), null));
        }
        List<String> observaciones = cliente.startsWith(OBSERVAR)
                ? List.of("4287 - El precio unitario de la operación no coincide con el valor de venta (simulado)")
                : List.of();
        String estado = observaciones.isEmpty() ? ACEPTADO : ACEPTADO_CON_OBSERVACIONES;
        String mensaje = "El comprobante " + numero + " ha sido aceptado"
                + (observaciones.isEmpty() ? "" : " con observaciones");
        return new Resultado(estado, "0", mensaje, observaciones, hash, null,
                new Archivos(xml, cdr(numero, "0", mensaje), pdf(documento)));
    }

    // ---------- Resumen, baja y tickets ----------

    @Override
    public Resultado enviarResumen(Map<String, String> credenciales, String modo, String identificador,
                                   LocalDate fechaReferencia, Emisor emisor, List<ItemResumen> items) {
        boolean rechazo = items != null && items.stream()
                .anyMatch(i -> i.documento() != null && nombre(i.documento()).startsWith(RECHAZAR));
        Resultado fin = rechazo
                ? new Resultado(RECHAZADO, CODIGO_RECHAZO, "El resumen " + identificador
                        + " fue rechazado: un comprobante tiene un cliente no válido (simulado)", List.of(), null, null,
                        new Archivos(null, cdr(identificador, CODIGO_RECHAZO, "Rechazado"), null))
                : new Resultado(ACEPTADO, "0", "El resumen " + identificador + " ha sido aceptado", List.of(), null,
                        null, new Archivos(null, cdr(identificador, "0", "Aceptado"), null));
        return recibido(fin, "Resumen " + identificador + " recibido");
    }

    @Override
    public Resultado enviarBaja(Map<String, String> credenciales, String modo, String identificador, Emisor emisor,
                                Documento documento, String motivo) {
        boolean rechazo = motivo != null && motivo.trim().toUpperCase(Locale.ROOT).startsWith(RECHAZAR);
        Resultado fin = rechazo
                ? new Resultado(RECHAZADO, CODIGO_RECHAZO, "La comunicación de baja " + identificador
                        + " fue rechazada (simulado)", List.of(), null, null,
                        new Archivos(null, cdr(identificador, CODIGO_RECHAZO, "Rechazada"), null))
                : new Resultado(ACEPTADO, "0", "La comunicación de baja " + identificador + " ha sido aceptada",
                        List.of(), null, null, new Archivos(null, cdr(identificador, "0", "Aceptada"), null));
        return recibido(fin, "Comunicación de baja " + identificador + " recibida");
    }

    @Override
    public Resultado consultarTicket(Map<String, String> credenciales, String modo, String ticket) {
        Ticket t = ticket == null ? null : tickets.get(ticket);
        if (t == null) {
            return new Resultado(RECHAZADO, CODIGO_TICKET_INEXISTENTE, "Ticket no existe", List.of(), null, null,
                    Archivos.ninguno());
        }
        if (t.consultado().compareAndSet(false, true)) {
            return new Resultado(EN_PROCESO, null, "En proceso", List.of(), null, ticket, Archivos.ninguno());
        }
        return t.resultado();
    }

    private Resultado recibido(Resultado fin, String mensaje) {
        String ticket = "SIM-" + UUID.randomUUID();
        tickets.put(ticket, new Ticket(fin, new AtomicBoolean()));
        return new Resultado(EN_PROCESO, null, mensaje, List.of(), null, ticket, Archivos.ninguno());
    }

    // ---------- Archivos de muestra ----------

    private static String nombre(Documento d) {
        String n = d.cliente() == null ? null : d.cliente().nombre();
        return n == null ? "" : n.trim().toUpperCase(Locale.ROOT);
    }

    private static String texto(BigDecimal valor) {
        return valor == null ? "0.00" : valor.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }

    /** Base64 de los primeros 20 bytes del SHA-256 (28 caracteres). */
    static String hash(String texto) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(Arrays.copyOf(h, 20));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String xmlTexto(String valor) {
        return valor == null ? "" : valor.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static byte[] xml(Documento d) {
        String s = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<ComprobanteSimulado tipo=\"" + xmlTexto(d.tipoSunat()) + "\">\n"
                + "  <ID>" + xmlTexto(d.serie()) + "-" + d.numero() + "</ID>\n"
                + "  <FechaEmision>" + d.fechaEmision() + "</FechaEmision>\n"
                + "  <Total moneda=\"" + xmlTexto(d.moneda()) + "\">" + texto(d.total()) + "</Total>\n"
                + "  <Nota>Generado por el proveedor simulado: sin validez ante SUNAT</Nota>\n"
                + "</ComprobanteSimulado>\n";
        return s.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] cdr(String referencia, String codigo, String mensaje) {
        String s = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<ConstanciaSimulada>\n"
                + "  <Referencia>" + xmlTexto(referencia) + "</Referencia>\n"
                + "  <ResponseCode>" + xmlTexto(codigo) + "</ResponseCode>\n"
                + "  <Description>" + xmlTexto(mensaje) + "</Description>\n"
                + "</ConstanciaSimulada>\n";
        return s.getBytes(StandardCharsets.UTF_8);
    }

    /** PDF mínimo de una página con el número y el total. */
    static byte[] pdf(Documento d) {
        String linea = ("Comprobante simulado " + d.serie() + "-" + d.numero() + " - Total " + texto(d.total())
                + " - sin validez ante SUNAT").replaceAll("[^ -~]", "?").replace("\\", "\\\\").replace("(", "\\(")
                .replace(")", "\\)");
        String contenido = "BT /F1 11 Tf 40 780 Td (" + linea + ") Tj ET";
        List<String> objetos = new ArrayList<>(List.of(
                "<< /Type /Catalog /Pages 2 0 R >>",
                "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 4 0 R >> >> "
                        + "/Contents 5 0 R >>",
                "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
                "<< /Length " + contenido.length() + " >>\nstream\n" + contenido + "\nendstream"));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        List<Integer> posiciones = new ArrayList<>();
        escribir(out, "%PDF-1.4\n");
        for (int i = 0; i < objetos.size(); i++) {
            posiciones.add(out.size());
            escribir(out, (i + 1) + " 0 obj\n" + objetos.get(i) + "\nendobj\n");
        }
        int xref = out.size();
        StringBuilder sb = new StringBuilder("xref\n0 " + (objetos.size() + 1) + "\n0000000000 65535 f \n");
        posiciones.forEach(p -> sb.append(String.format("%010d 00000 n \n", p)));
        sb.append("trailer\n<< /Size ").append(objetos.size() + 1).append(" /Root 1 0 R >>\nstartxref\n")
                .append(xref).append("\n%%EOF\n");
        escribir(out, sb.toString());
        return out.toByteArray();
    }

    private static void escribir(ByteArrayOutputStream out, String texto) {
        out.writeBytes(texto.getBytes(StandardCharsets.ISO_8859_1));
    }
}
