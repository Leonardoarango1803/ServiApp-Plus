package pe.gestion.facturacion.servicio;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import pe.gestion.compartido.api.CatalogoProveedoresFacturacion;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.facturacion.datos.ComprobanteEvento;
import pe.gestion.facturacion.datos.ComunicacionBaja;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.ComprobanteRepositorio;
import pe.gestion.facturacion.datos.RepositoriosResumenesBajas.ComprobantesResumenRepositorio;
import pe.gestion.facturacion.datos.RepositoriosResumenesBajas.ComunicacionBajaRepositorio;
import pe.gestion.facturacion.datos.RepositoriosResumenesBajas.ResumenDiarioRepositorio;
import pe.gestion.facturacion.datos.ResumenDiario;

/**
 * Ciclo de facturación de la empresa actual (D4), que {@link ComprobantesProgramados} corre cada minuto y las pruebas
 * llaman con un {@code ahora} dado:
 * <ol>
 *   <li>marca fuera de plazo los comprobantes sin aceptar cuya fecha de emisión más el plazo de envío ya pasó (se
 *   siguen intentando);</li>
 *   <li>envía los PENDIENTE que toca ({@code proximo_intento} nulo o pasado), cada uno en su transacción, salvo las
 *   boletas que esperan el resumen diario y las notas cuyo comprobante no está aceptado;</li>
 *   <li>{@link #consultarTickets}: consulta los tickets de los comprobantes ENVIADO, de los resúmenes diarios y de
 *   las comunicaciones de baja;</li>
 *   <li>{@link #resumenDiario}: reintenta los resúmenes y las comunicaciones de baja PENDIENTE y, desde las 06:00 de
 *   Lima, arma y envía el resumen diario de lo emitido hasta el día anterior (una vez al día).</li>
 * </ol>
 * Un comprobante que falla no detiene a los demás.
 */
@Service
public class ProcesamientoComprobantes {

    private static final Logger LOG = LoggerFactory.getLogger(ProcesamientoComprobantes.class);
    /** Envíos por empresa y ciclo: lo que no alcanza sale en el siguiente minuto. */
    static final int ENVIOS_POR_CICLO = 200;
    /** Hora de Lima desde la que se arma el resumen diario del día anterior. */
    public static final int HORA_RESUMEN = 6;
    private static final LocalDate DESDE_SIEMPRE = LocalDate.of(2000, 1, 1);

    private final ComprobanteRepositorio comprobantes;
    private final EnvioComprobantes envio;
    private final EmisionComprobantes emision;
    private final CatalogoProveedoresFacturacion catalogo;
    // Agente D: resumen diario, bajas y tickets.
    private final ResumenDiarioServicio resumenes;
    private final BajasComprobantesServicio bajas;
    private final TicketsComprobantes tickets;
    private final ResumenDiarioRepositorio resumenesRepo;
    private final ComunicacionBajaRepositorio bajasRepo;
    private final ComprobantesResumenRepositorio consultas;

    ProcesamientoComprobantes(ComprobanteRepositorio comprobantes, EnvioComprobantes envio,
                              EmisionComprobantes emision, CatalogoProveedoresFacturacion catalogo,
                              ResumenDiarioServicio resumenes, BajasComprobantesServicio bajas, TicketsComprobantes tickets,
                              ResumenDiarioRepositorio resumenesRepo, ComunicacionBajaRepositorio bajasRepo,
                              ComprobantesResumenRepositorio consultas) {
        this.comprobantes = comprobantes;
        this.envio = envio;
        this.emision = emision;
        this.catalogo = catalogo;
        this.resumenes = resumenes;
        this.bajas = bajas;
        this.tickets = tickets;
        this.resumenesRepo = resumenesRepo;
        this.bajasRepo = bajasRepo;
        this.consultas = consultas;
    }

    /** Un ciclo completo para la empresa del contexto. */
    public void procesar(OffsetDateTime ahora) {
        marcarFueraDePlazo(ahora);
        enviarPendientes(ahora);
        consultarTickets(ahora);
        resumenDiario(ahora);
    }

    /** Marca fuera de plazo lo emitido hasta hoy menos el plazo menos un día (en Lima). Devuelve cuántos marcó. */
    public int marcarFueraDePlazo(OffsetDateTime ahora) {
        LocalDate hoy = ahora.atZoneSameInstant(Fechas.ZONA).toLocalDate();
        return comprobantes.marcarFueraDePlazo(hoy.minusDays(emision.plazoEnvio() + 1L), ahora);
    }

    /** Envía los PENDIENTE que toca. Devuelve cuántos se enviaron (con o sin respuesta del proveedor). */
    public int enviarPendientes(OffsetDateTime ahora) {
        List<String> conResumen = new ArrayList<>(catalogo.listar().stream()
                .filter(CatalogoProveedoresFacturacion.Proveedor::resumenPorPlataforma)
                .map(CatalogoProveedoresFacturacion.Proveedor::codigo).toList());
        conResumen.add("");
        int enviados = 0;
        for (UUID id : comprobantes.porEnviar(ahora, conResumen, ENVIOS_POR_CICLO)) {
            try {
                if (envio.enviar(id, ahora, ComprobanteEvento.ENVIO).isPresent()) {
                    enviados++;
                }
            } catch (RuntimeException e) {
                LOG.warn("No se pudo enviar el comprobante {}: {}", id, e.getMessage());
            }
        }
        return enviados;
    }

    /**
     * Consulta los tickets cuya consulta ya toca: de los comprobantes ENVIADO por su cuenta ({@link TicketsComprobantes},
     * que aplica el resultado con origen CONSULTA), de los resúmenes diarios y de las comunicaciones de baja. Cada uno
     * en su transacción; uno que falla no detiene a los demás.
     */
    protected void consultarTickets(OffsetDateTime ahora) {
        for (UUID id : consultas.conTicketPorConsultar(ahora)) {
            intentar("consultar el ticket del comprobante", id, () -> tickets.consultar(id, ahora));
        }
        for (UUID id : resumenesRepo.porProcesar(ResumenDiario.ENVIADO, ahora)) {
            intentar("consultar el ticket del resumen", id, () -> resumenes.consultar(id, ahora));
        }
        for (UUID id : bajasRepo.porProcesar(ComunicacionBaja.ENVIADO, ahora)) {
            intentar("consultar el ticket de la baja", id, () -> bajas.consultar(id, ahora));
        }
    }

    /**
     * Reintenta los resúmenes y las comunicaciones de baja PENDIENTE cuyo próximo intento llegó y, desde las 06:00 de
     * Lima ({@link #HORA_RESUMEN}), si hay boletas, notas de boleta o bajas de boletas que no estuvieron en un resumen
     * armado hoy, arma y envía el resumen de lo emitido hasta el día anterior: uno por fecha de emisión y cuenta. Así
     * corre una vez al día aunque el proceso se detenga a esa hora, y lo de un resumen rechazado va en el del día
     * siguiente.
     */
    protected void resumenDiario(OffsetDateTime ahora) {
        for (UUID id : resumenesRepo.porProcesar(ResumenDiario.PENDIENTE, ahora)) {
            intentar("enviar el resumen", id, () -> resumenes.enviar(id, ahora));
        }
        for (UUID id : bajasRepo.porProcesar(ComunicacionBaja.PENDIENTE, ahora)) {
            intentar("enviar la baja", id, () -> bajas.enviar(id, ahora));
        }
        LocalDateTime lima = ahora.atZoneSameInstant(Fechas.ZONA).toLocalDateTime();
        if (lima.getHour() < HORA_RESUMEN) {
            return;
        }
        LocalDate ayer = lima.toLocalDate().minusDays(1);
        if (resumenes.tocaResumen(ayer, ahora)) {
            for (UUID id : resumenes.armar(DESDE_SIEMPRE, ayer, ahora)) {
                intentar("enviar el resumen", id, () -> resumenes.enviar(id, ahora));
            }
        }
    }

    /**
     * Arma y envía ya el resumen de las boletas y notas de boleta emitidas en la fecha (y de las bajas de boletas de
     * esa fecha), sin esperar las 06:00. La fecha no puede ser futura (400 {@code VALIDACION}); sin nada que resumir
     * responde 422 {@code RESUMEN_SIN_COMPROBANTES}. Devuelve los resúmenes armados (uno por cuenta).
     */
    public List<UUID> enviarResumen(LocalDate fecha, OffsetDateTime ahora) {
        if (fecha == null) {
            throw ErrorNegocio.validacion("fecha", "Indique la fecha de emisión de las boletas a resumir");
        }
        if (fecha.isAfter(ahora.atZoneSameInstant(Fechas.ZONA).toLocalDate())) {
            throw ErrorNegocio.validacion("fecha", "La fecha no puede ser futura");
        }
        List<UUID> ids = resumenes.armar(fecha, fecha, ahora);
        if (ids.isEmpty()) {
            throw ErrorNegocio.regla("RESUMEN_SIN_COMPROBANTES", "No hay boletas, notas de boleta ni bajas del "
                    + fecha + " que esperen el resumen diario").con("fecha", fecha.toString());
        }
        for (UUID id : ids) {
            resumenes.enviar(id, ahora);
        }
        return ids;
    }

    private static void intentar(String accion, UUID id, Runnable paso) {
        try {
            paso.run();
        } catch (RuntimeException e) {
            LOG.warn("No se pudo {} {}: {}", accion, id, e.getMessage());
        }
    }
}
