package pe.gestion.plataforma.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import pe.gestion.compartido.api.Pagina;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.plataforma.auditoria.ConsultaAuditoria;
import pe.gestion.plataforma.auditoria.ConsultaAuditoria.Filtros;
import pe.gestion.plataforma.auditoria.ConsultaAuditoria.RegistroDetalle;
import pe.gestion.plataforma.auditoria.ConsultaAuditoria.RegistroVista;

/**
 * Registro de auditoría de la empresa, de solo lectura: listado, detalle y descarga en CSV. Las fechas son días
 * completos en la hora de Lima; el rango máximo es de 92 días y, sin fechas, se muestran los últimos 7 días.
 */
@RestController
@RequestMapping("/api/v1/registros-auditoria")
@RequiereModulo(Modulos.CONFIGURACION)
@PreAuthorize("hasAuthority('CONFIGURACION:AUDITORIA')")
@Tag(name = "Auditoría")
class AuditoriaController {

    private final ConsultaAuditoria consulta;

    AuditoriaController(ConsultaAuditoria consulta) {
        this.consulta = consulta;
    }

    @GetMapping
    @Operation(summary = "Registros de auditoría del más reciente al más antiguo, paginados y filtrados")
    public Pagina<RegistroVista> listar(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) UUID usuarioId,
            @RequestParam(required = false) String modulo,
            @RequestParam(required = false) String accion,
            @RequestParam(required = false) String recursoTipo,
            @RequestParam(required = false) String recursoId,
            @RequestParam(required = false) UUID sedeId,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "50") int tamano) {
        return consulta.listar(new Filtros(desde, hasta, usuarioId, modulo, accion, recursoTipo, recursoId, sedeId),
                pagina, tamano);
    }

    @GetMapping("/archivo")
    @Operation(summary = "Descarga en CSV los registros con los mismos filtros del listado (hasta 50 000)")
    public void archivo(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) UUID usuarioId,
            @RequestParam(required = false) String modulo,
            @RequestParam(required = false) String accion,
            @RequestParam(required = false) String recursoTipo,
            @RequestParam(required = false) String recursoId,
            @RequestParam(required = false) UUID sedeId,
            HttpServletResponse respuesta) throws IOException {
        ConsultaAuditoria.Descarga d = consulta.prepararDescarga(
                new Filtros(desde, hasta, usuarioId, modulo, accion, recursoTipo, recursoId, sedeId));
        respuesta.setStatus(HttpServletResponse.SC_OK);
        respuesta.setContentType("text/csv;charset=UTF-8");
        respuesta.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(d.archivo(), StandardCharsets.UTF_8).build().toString());
        consulta.escribir(d, respuesta.getOutputStream());
    }

    @GetMapping("/{registroId}")
    @Operation(summary = "Un registro con los campos que cambiaron y el nombre del usuario o del operador")
    public RegistroDetalle detalle(@PathVariable UUID registroId) {
        return consulta.detalle(registroId);
    }
}
