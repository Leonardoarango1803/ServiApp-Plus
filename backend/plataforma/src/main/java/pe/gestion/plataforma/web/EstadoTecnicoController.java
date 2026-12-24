package pe.gestion.plataforma.web;

import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.plataforma.observabilidad.EstadoTecnico;

/** Estado técnico de una empresa, para los operadores ADMIN y SOPORTE. */
@RestController
@RequestMapping("/api/v1/plataforma")
@Tag(name = "Plataforma (operadores)")
class EstadoTecnicoController {

    private final EstadoTecnico estadoTecnico;

    EstadoTecnicoController(EstadoTecnico estadoTecnico) {
        this.estadoTecnico = estadoTecnico;
    }

    @GetMapping("/empresas/{empresaId}/estado-tecnico")
    @PreAuthorize(RolesOperador.SOPORTE)
    @Operation(summary = "Estado técnico de la empresa: base, esquema, pool, solicitudes y último error de esta "
            + "instancia y último respaldo")
    public EstadoTecnico.Vista estadoTecnico(@PathVariable("empresaId") UUID id) {
        return estadoTecnico.de(id);
    }
}
