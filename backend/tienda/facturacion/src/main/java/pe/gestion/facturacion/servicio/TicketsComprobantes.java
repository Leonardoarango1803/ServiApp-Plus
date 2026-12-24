package pe.gestion.facturacion.servicio;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.facturacion.datos.Comprobante;
import pe.gestion.facturacion.datos.ComprobanteEvento;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.ComprobanteEventoRepositorio;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.ComprobanteRepositorio;
import pe.gestion.facturacion.datos.RepositoriosResumenesBajas.ComprobantesResumenRepositorio;
import pe.gestion.facturacion.proveedores.CredencialesRechazadas;
import pe.gestion.facturacion.proveedores.ProveedorFacturacion;
import pe.gestion.facturacion.proveedores.ProveedorFacturacion.Resultado;
import pe.gestion.facturacion.proveedores.ProveedorNoDisponible;

/**
 * Consulta del ticket de un comprobante ENVIADO por su cuenta (el proveedor lo recibió y respondió con un ticket, no
 * el de un resumen), en su propia transacción y con el comprobante bloqueado ({@code FOR UPDATE SKIP LOCKED}). El
 * resultado final se aplica como el de un envío ({@link EnvioComprobantes#aplicarResultado}, origen CONSULTA); sin
 * resultado todavía o sin respuesta, sigue ENVIADO y se vuelve a consultar con espera creciente.
 */
@Service
public class TicketsComprobantes {

    private final ComprobantesResumenRepositorio consultas;
    private final ComprobanteRepositorio comprobantes;
    private final ComprobanteEventoRepositorio eventos;
    private final CuentasDeEnvio envios;
    private final LlamadasProveedor llamadas;
    private final EnvioComprobantes envio;

    TicketsComprobantes(ComprobantesResumenRepositorio consultas, ComprobanteRepositorio comprobantes,
                        ComprobanteEventoRepositorio eventos, CuentasDeEnvio envios, LlamadasProveedor llamadas,
                        EnvioComprobantes envio) {
        this.consultas = consultas;
        this.comprobantes = comprobantes;
        this.eventos = eventos;
        this.envios = envios;
        this.llamadas = llamadas;
        this.envio = envio;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void consultar(UUID comprobanteId, OffsetDateTime ahora) {
        Optional<Comprobante> bloqueado = consultas.enviadoBloqueado(comprobanteId);
        if (bloqueado.isEmpty()) {
            return;
        }
        Comprobante c = bloqueado.get();
        Optional<CuentasDeEnvio.Envio> cuenta = envios.paraConsultar(c.cuentaId, c.prueba);
        if (cuenta.isEmpty()) {
            return;
        }
        Map<String, String> credenciales = cuenta.get().cuenta().credenciales();
        try {
            Resultado r = llamadas.ejecutar(() -> cuenta.get().proveedor().consultarTicket(credenciales,
                    cuenta.get().cuenta().modo(), c.ticket));
            if (r != null && ProveedorFacturacion.EN_PROCESO.equals(r.estado())) {
                c.intentos++;
                c.proximoIntento = ahora.plus(EnvioComprobantes.espera(c.intentos));
                c.actualizadoEn = ahora;
                comprobantes.save(c);
                return;
            }
            envio.aplicarResultado(c, r, ComprobanteEvento.CONSULTA, ahora, credenciales);
        } catch (ProveedorNoDisponible | CredencialesRechazadas | ErrorNegocio e) {
            c.intentos++;
            c.proximoIntento = ahora.plus(EnvioComprobantes.espera(c.intentos));
            c.ultimoError = EmisionComprobantes.recortar(CredencialesFacturacion.limpiar(
                    "El proveedor no respondió: " + e.getMessage(), credenciales), 500);
            c.actualizadoEn = ahora;
            comprobantes.save(c);
            eventos.save(ComprobanteEvento.de(c, ComprobanteEvento.CONSULTA, c.estado, null, "Consulta "
                    + c.intentos + " sin respuesta: " + c.ultimoError, null));
        }
    }
}
