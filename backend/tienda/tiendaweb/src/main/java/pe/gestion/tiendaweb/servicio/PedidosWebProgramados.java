package pe.gestion.tiendaweb.servicio;

import java.time.OffsetDateTime;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import pe.gestion.compartido.api.AccesoModulo;
import pe.gestion.compartido.api.EmpresasActivas;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.seguridad.Modulos;

/**
 * Cada 5 minutos, para cada empresa activa con el módulo: vence los pedidos sin confirmar, marca las reservas
 * vencidas de los confirmados y borra las reservas vencidas. Cada noche borra los rechazos de más de 30 días.
 */
@Component
@ConditionalOnProperty(name = "app.tienda-web.programado", havingValue = "true", matchIfMissing = true)
class PedidosWebProgramados {

    private static final Logger LOG = LoggerFactory.getLogger(PedidosWebProgramados.class);

    private final VencimientosPedidos vencimientos;
    private final EmpresasActivas empresas;
    private final AccesoModulo modulos;

    PedidosWebProgramados(VencimientosPedidos vencimientos, EmpresasActivas empresas, AccesoModulo modulos) {
        this.vencimientos = vencimientos;
        this.empresas = empresas;
        this.modulos = modulos;
    }

    @Scheduled(cron = "0 */5 * * * *", zone = "America/Lima")
    void vencer() {
        for (UUID id : empresas.activas()) {
            try {
                ContextoEmpresa.ejecutarComo(id, () -> {
                    if (modulos.activo(Modulos.TIENDA_WEB)) vencimientos.procesar(OffsetDateTime.now());
                });
            } catch (RuntimeException e) {
                LOG.warn("No se pudieron vencer los pedidos web de la empresa {}: {}", id, e.getMessage());
            }
        }
    }

    @Scheduled(cron = "0 30 3 * * *", zone = "America/Lima")
    void limpiar() {
        for (UUID id : empresas.activas()) {
            try {
                ContextoEmpresa.ejecutarComo(id, () -> {
                    if (modulos.activo(Modulos.TIENDA_WEB)) vencimientos.limpiarRechazos(OffsetDateTime.now());
                });
            } catch (RuntimeException e) {
                LOG.warn("No se pudieron limpiar los rechazos de la empresa {}: {}", id, e.getMessage());
            }
        }
    }
}
