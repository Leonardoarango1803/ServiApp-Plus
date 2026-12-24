package pe.gestion.mesaayuda.web;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.mesaayuda.servicio.CanalesServicio;
import pe.gestion.mesaayuda.servicio.CanalesServicio.CanalVista;
import pe.gestion.mesaayuda.servicio.CanalesServicio.ConexionSolicitud;
import pe.gestion.mesaayuda.servicio.ConfiguracionAtencion;
import pe.gestion.mesaayuda.servicio.ConfiguracionAtencion.ConfigVista;
import pe.gestion.mesaayuda.servicio.ConfiguracionAtencion.Datos;
import pe.gestion.mesaayuda.servicio.ConfiguracionAtencion.EtiquetaDatos;
import pe.gestion.mesaayuda.servicio.ConfiguracionAtencion.EtiquetaVista;
import pe.gestion.mesaayuda.servicio.ConfiguracionAtencion.PlantillaDatos;
import pe.gestion.mesaayuda.servicio.ConfiguracionAtencion.PlantillaVista;
import pe.gestion.mesaayuda.servicio.ConfiguracionAtencion.RespuestaDatos;
import pe.gestion.mesaayuda.servicio.ConfiguracionAtencion.RespuestaVista;
import pe.gestion.mesaayuda.servicio.ConfiguracionAtencion.Tramo;

/**
 * Configuración de la mesa de ayuda ({@code MESA_AYUDA:CONFIGURAR}): canales, plantillas, horario, mensajes
 * automáticos, chat web, plazos, etiquetas y respuestas rápidas. Las listas de etiquetas, respuestas rápidas y
 * plantillas también las consultan quienes atienden.
 */
@RestController
@RequestMapping("/api/v1/mesa-ayuda")
@RequiereModulo(Modulos.MESA_AYUDA)
@PreAuthorize("hasAuthority('MESA_AYUDA:CONFIGURAR')")
@Tag(name = "Mesa de ayuda")
class ConfiguracionAtencionController {

    static final String USA = "hasAnyAuthority('MESA_AYUDA:CONFIGURAR', 'MESA_AYUDA:ATENDER', 'MESA_AYUDA:SUPERVISAR')";

    record CredencialesSolicitud(Map<String, String> credenciales) {}

    record EstadoSolicitud(Boolean activo) {}

    record HorarioSolicitud(List<Tramo> tramos) {}

    private final CanalesServicio canales;
    private final ConfiguracionAtencion configuracion;

    ConfiguracionAtencionController(CanalesServicio canales, ConfiguracionAtencion configuracion) {
        this.canales = canales;
        this.configuracion = configuracion;
    }

    // ---------- Canales ----------

    @GetMapping("/canales")
    @Operation(summary = "Canales de atención; las credenciales se muestran enmascaradas")
    public List<CanalVista> canales() {
        return canales.listar();
    }

    @PostMapping("/canales")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Conecta el WhatsApp del negocio (queda inactivo); devuelve la URL del webhook y su token "
            + "de verificación")
    public CanalVista conectar(@RequestBody ConexionSolicitud s) {
        return canales.conectar(s);
    }

    @GetMapping("/canales/{canalId}")
    @Operation(summary = "Detalle del canal")
    public CanalVista canal(@PathVariable UUID canalId) {
        return canales.obtener(canalId);
    }

    @PutMapping("/canales/{canalId}/credenciales")
    @Operation(summary = "Reemplaza las credenciales con sus valores completos")
    public CanalVista credenciales(@PathVariable UUID canalId, @RequestBody CredencialesSolicitud s) {
        return canales.reemplazarCredenciales(canalId, s == null ? null : s.credenciales());
    }

    @PostMapping("/canales/{canalId}/verificacion")
    @Operation(summary = "Verifica las credenciales con Meta; 422 CREDENCIALES_INVALIDAS")
    public CanalVista verificar(@PathVariable UUID canalId) {
        return canales.verificar(canalId);
    }

    @PatchMapping("/canales/{canalId}/estado")
    @Operation(summary = "Activa (verificando antes) o desactiva el canal; 409 CANAL_ACTIVO_EXISTENTE")
    public CanalVista estado(@PathVariable UUID canalId, @RequestBody EstadoSolicitud s) {
        if (s == null || s.activo() == null) throw ErrorNegocio.validacion("activo", "Indique si el canal queda activo");
        return canales.cambiarEstado(canalId, s.activo());
    }

    // ---------- Configuración y horario ----------

    @GetMapping("/configuracion")
    @Operation(summary = "Mensajes automáticos, cierre automático, chat web, plazos por prioridad y horario")
    public ConfigVista configuracion() {
        return configuracion.consultar();
    }

    @PatchMapping("/configuracion")
    @Operation(summary = "Cambia los mensajes automáticos, los días de cierre, el chat web o los plazos")
    public ConfigVista actualizar(@RequestBody Datos d) {
        return configuracion.actualizar(d);
    }

    @PutMapping("/horario")
    @Operation(summary = "Reemplaza el horario de atención: uno o dos tramos por día (1 = lunes … 7 = domingo)")
    public ConfigVista horario(@RequestBody HorarioSolicitud s) {
        return configuracion.horario(s == null ? null : s.tramos());
    }

    // ---------- Etiquetas ----------

    @GetMapping("/etiquetas")
    @PreAuthorize(USA)
    @Operation(summary = "Etiquetas de conversaciones")
    public List<EtiquetaVista> etiquetas() {
        return configuracion.etiquetas();
    }

    @PostMapping("/etiquetas")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Crea una etiqueta; 409 ETIQUETA_EXISTENTE")
    public EtiquetaVista crearEtiqueta(@RequestBody EtiquetaDatos d) {
        return configuracion.crearEtiqueta(d);
    }

    @PatchMapping("/etiquetas/{etiquetaId}")
    @Operation(summary = "Cambia el nombre, el color o el estado de una etiqueta")
    public EtiquetaVista actualizarEtiqueta(@PathVariable UUID etiquetaId, @RequestBody EtiquetaDatos d) {
        return configuracion.actualizarEtiqueta(etiquetaId, d);
    }

    // ---------- Respuestas rápidas ----------

    @GetMapping("/respuestas-rapidas")
    @PreAuthorize(USA)
    @Operation(summary = "Respuestas rápidas con sus variables {nombre}, {tienda} y {pedido}")
    public List<RespuestaVista> respuestas() {
        return configuracion.respuestas();
    }

    @PostMapping("/respuestas-rapidas")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Crea una respuesta rápida con atajo único; 409 ATAJO_EXISTENTE")
    public RespuestaVista crearRespuesta(@RequestBody RespuestaDatos d) {
        return configuracion.crearRespuesta(d);
    }

    @PatchMapping("/respuestas-rapidas/{respuestaId}")
    @Operation(summary = "Cambia el atajo, el texto o el estado de una respuesta rápida")
    public RespuestaVista actualizarRespuesta(@PathVariable UUID respuestaId, @RequestBody RespuestaDatos d) {
        return configuracion.actualizarRespuesta(respuestaId, d);
    }

    @DeleteMapping("/respuestas-rapidas/{respuestaId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Elimina una respuesta rápida")
    public void eliminarRespuesta(@PathVariable UUID respuestaId) {
        configuracion.eliminarRespuesta(respuestaId);
    }

    // ---------- Plantillas de WhatsApp ----------

    @GetMapping("/plantillas")
    @PreAuthorize(USA)
    @Operation(summary = "Plantillas de WhatsApp registradas, aprobadas antes por Meta")
    public List<PlantillaVista> plantillas() {
        return configuracion.plantillas();
    }

    @PostMapping("/plantillas")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Registra una plantilla aprobada en Meta con su idioma y cantidad de parámetros")
    public PlantillaVista crearPlantilla(@RequestBody PlantillaDatos d) {
        return configuracion.crearPlantilla(d);
    }

    @PatchMapping("/plantillas/{plantillaId}/estado")
    @Operation(summary = "Activa o desactiva una plantilla")
    public PlantillaVista estadoPlantilla(@PathVariable UUID plantillaId, @RequestBody EstadoSolicitud s) {
        if (s == null || s.activo() == null) {
            throw ErrorNegocio.validacion("activo", "Indique si la plantilla queda activa");
        }
        return configuracion.cambiarPlantilla(plantillaId, s.activo());
    }
}
