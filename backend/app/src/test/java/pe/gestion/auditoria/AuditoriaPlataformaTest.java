package pe.gestion.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import pe.gestion.plataforma.respaldos.ExportacionesServicio;

/**
 * Cambio auditoria-y-observabilidad, tarea 3.2: parámetros, listas, módulos, sedes y exportaciones de datos
 * (módulo {@code plataforma}).
 */
class AuditoriaPlataformaTest extends PruebaAuditoria {

    @Autowired ExportacionesServicio exportaciones;

    @Test
    void cambioDeModoVentasConValorAnteriorYNuevo() {
        planPro();
        String centro = nuevaSede("CENTRO", "Centro");
        String inicial = exigir(get_("/api/v1/parametros/MODO_VENTAS", e.token()), 200).path("valor").asText();

        // En la empresa, desde la configuración de ventas.
        exigir(put_("/api/v1/ventas/configuracion", e.token(), Map.of("modo", "REPORTE_DIARIO")), 200);
        Map<String, Object> empresa = accion("CONFIGURACION.PARAMETRO_CAMBIADO");
        assertThat(empresa.get("modulo")).isEqualTo("CONFIGURACION");
        assertThat(empresa.get("recurso_tipo")).isEqualTo("PARAMETRO");
        assertThat(empresa.get("recurso_id")).isEqualTo("MODO_VENTAS");
        assertThat(empresa.get("sede_id")).isNull();
        assertThat(empresa.get("usuario_id")).isNotNull();
        assertThat(cambio(empresa, "valor").path("antes").asText()).isEqualTo(inicial);
        assertThat(cambio(empresa, "valor").path("despues").asText()).isEqualTo("REPORTE_DIARIO");
        assertThat(detalle(empresa).path("nivel").asText()).isEqualTo("EMPRESA");
        assertThat(solicitudes("/api/v1/ventas/configuracion")).isEmpty();

        // Por sede, desde los parámetros: el anterior es el que heredaba la sede.
        exigir(put_("/api/v1/parametros/MODO_VENTAS", e.token(), Map.of("valor", "AMBOS", "sedeId", centro)), 200);
        Map<String, Object> deSede = ultima("CONFIGURACION.PARAMETRO_CAMBIADO");
        assertThat(String.valueOf(deSede.get("sede_id"))).isEqualTo(centro);
        assertThat(cambio(deSede, "valor").path("antes").asText()).isEqualTo("REPORTE_DIARIO");
        assertThat(cambio(deSede, "valor").path("despues").asText()).isEqualTo("AMBOS");
        assertThat(detalle(deSede).path("nivel").asText()).isEqualTo("SEDE");
        assertThat(solicitudes("/api/v1/parametros/MODO_VENTAS")).isEmpty();
    }

    @Test
    void sedesModulosListasYExportacionesQuedanAuditados() {
        planPro();
        // Sedes: alta, edición con cambio de principal, desactivación y reactivación.
        String centro = nuevaSede("CENTRO", "Centro");
        Map<String, Object> creada = accion("SEDES.SEDE_CREADA");
        assertThat(String.valueOf(creada.get("sede_id"))).isEqualTo(centro);
        assertThat(cambio(creada, "codigo").path("despues").asText()).isEqualTo("CENTRO");

        exigir(put_("/api/v1/sedes/" + centro, e.token(), Map.of("nombre", "Centro Histórico", "principal", true)), 200);
        Map<String, Object> editada = accion("SEDES.SEDE_EDITADA");
        assertThat(cambio(editada, "nombre").path("antes").asText()).isEqualTo("Centro");
        assertThat(cambio(editada, "nombre").path("despues").asText()).isEqualTo("Centro Histórico");
        assertThat(cambio(editada, "principal").path("despues").asBoolean()).isTrue();
        Map<String, Object> principal = accion("SEDES.SEDE_PRINCIPAL_CAMBIADA");
        assertThat(cambio(principal, "sedePrincipal").path("antes").asText()).isEqualTo(sede);
        assertThat(cambio(principal, "sedePrincipal").path("despues").asText()).isEqualTo(centro);

        exigir(put_("/api/v1/sedes/" + sede, e.token(), Map.of("nombre", "Sede principal", "principal", true)), 200);
        String estado = "/api/v1/sedes/" + centro + "/estado";
        exigir(patch_(estado, e.token(), Map.of("activo", false)), 200);
        exigir(patch_(estado, e.token(), Map.of("activo", true)), 200);
        Map<String, Object> desactivada = accion("SEDES.SEDE_DESACTIVADA");
        assertThat(String.valueOf(desactivada.get("sede_id"))).isEqualTo(centro);
        assertThat(cambio(desactivada, "activo").path("antes").asBoolean()).isTrue();
        assertThat(cambio(desactivada, "activo").path("despues").asBoolean()).isFalse();
        assertThat(String.valueOf(accion("SEDES.SEDE_REACTIVADA").get("sede_id"))).isEqualTo(centro);
        assertThat(solicitudes(estado)).isEmpty();

        // Módulos de la empresa.
        exigir(patch_("/api/v1/modulos/FINANZAS", e.token(), Map.of("activo", false)), 200);
        Map<String, Object> modulo = accion("CONFIGURACION.MODULO_DESACTIVADO");
        assertThat(modulo.get("recurso_id")).isEqualTo("FINANZAS");
        assertThat(cambio(modulo, "estado").path("antes").asText()).isEqualTo("ACTIVO");
        assertThat(cambio(modulo, "estado").path("despues").asText()).isEqualTo("INACTIVO");

        // Listas de valores.
        exigir(post_("/api/v1/listas/MEDIO_PAGO", e.token(), Map.of("codigo", "PLIN", "nombre", "Plin")), 201);
        exigir(put_("/api/v1/listas/MEDIO_PAGO/items/PLIN", e.token(), Map.of("nombre", "Plin QR")), 200);
        exigir(patch_("/api/v1/listas/MEDIO_PAGO/items/TARJETA", e.token(), Map.of("activo", false)), 200);
        assertThat(delete_("/api/v1/listas/MEDIO_PAGO/items/PLIN", e.token()).estado()).isEqualTo(204);
        assertThat(accion("CONFIGURACION.LISTA_ELEMENTO_AGREGADO").get("recurso_id")).isEqualTo("MEDIO_PAGO/PLIN");
        Map<String, Object> item = accion("CONFIGURACION.LISTA_ELEMENTO_EDITADO");
        assertThat(cambio(item, "nombre").path("antes").asText()).isEqualTo("Plin");
        assertThat(cambio(item, "nombre").path("despues").asText()).isEqualTo("Plin QR");
        assertThat(accion("CONFIGURACION.LISTA_ELEMENTO_DESACTIVADO").get("recurso_id"))
                .isEqualTo("MEDIO_PAGO/TARJETA");
        assertThat(accion("CONFIGURACION.LISTA_ELEMENTO_ELIMINADO").get("recurso_id")).isEqualTo("MEDIO_PAGO/PLIN");

        // Exportación de datos: pedido y descarga.
        String exportacion = exigir(post_("/api/v1/exportaciones-datos", e.token(), null), 202).path("id").asText();
        exportaciones.ejecutarPendientes();
        Respuesta descarga = get_("/api/v1/exportaciones-datos/" + exportacion + "/archivo", e.token());
        assertThat(descarga.estado()).isEqualTo(200);
        assertThat(accion("EXPORTACIONES.EXPORTACION_SOLICITADA").get("recurso_id")).isEqualTo(exportacion);
        List<Map<String, Object>> descargas = acciones("EXPORTACIONES.EXPORTACION_DESCARGADA");
        assertThat(descargas).hasSize(1);
        assertThat(descargas.get(0).get("recurso_id")).isEqualTo(exportacion);
        assertThat(descargas.get(0).get("metodo")).isEqualTo("GET");
    }
}
