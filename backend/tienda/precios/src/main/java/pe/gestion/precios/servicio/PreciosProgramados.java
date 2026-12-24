package pe.gestion.precios.servicio;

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
import pe.gestion.compartido.tiempo.Fechas;

/** Cada 15 minutos aplica los precios programados de las empresas con PRECIOS activo. Se desactiva en las pruebas. */
@Component
@ConditionalOnProperty(name = "app.precios.programado", havingValue = "true", matchIfMissing = true)
class PreciosProgramados {

    private static final Logger LOG = LoggerFactory.getLogger(PreciosProgramados.class);

    private final ProgramadosServicio programados;
    private final EmpresasActivas empresas;
    private final AccesoModulo modulos;

    PreciosProgramados(ProgramadosServicio programados, EmpresasActivas empresas, AccesoModulo modulos) {
        this.programados = programados;
        this.empresas = empresas;
        this.modulos = modulos;
    }

    @Scheduled(cron = "0 */15 * * * *", zone = "America/Lima")
    void aplicar() {
        for (UUID id : empresas.activas()) {
            try {
                ContextoEmpresa.ejecutarComo(id, () -> modulos.activo(Modulos.PRECIOS)
                        ? programados.aplicarVencidos(Fechas.hoy()) : 0);
            } catch (RuntimeException e) {
                LOG.warn("No se pudieron aplicar los precios programados de la empresa {}: {}", id, e.getMessage());
            }
        }
    }
}
