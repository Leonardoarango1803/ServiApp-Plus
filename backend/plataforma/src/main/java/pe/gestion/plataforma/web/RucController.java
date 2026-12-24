package pe.gestion.plataforma.web;

import java.util.List;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.plataforma.empresas.RucEmpresas;
import pe.gestion.plataforma.empresas.RucEmpresas.EmpresaRuc;
import pe.gestion.plataforma.empresas.RucEmpresas.RucRepetido;

/** RUC de las empresas: verificación por un operador y revisión de los RUC repetidos. */
@RestController
@RequestMapping("/api/v1/plataforma")
@Tag(name = "Plataforma (operadores)")
class RucController {

    private final RucEmpresas ruc;

    RucController(RucEmpresas ruc) {
        this.ruc = ruc;
    }

    @PostMapping("/empresas/{empresaId}/verificacion-ruc")
    @PreAuthorize(RolesOperador.VENTAS)
    @Operation(summary = "Marca el RUC de la empresa como verificado; 409 RUC_VERIFICADO_EN_OTRA si otra ya lo tiene")
    public EmpresaRuc verificar(@PathVariable("empresaId") UUID id) {
        return ruc.verificar(id);
    }

    @GetMapping("/ruc-repetidos")
    @PreAuthorize(RolesOperador.TODOS)
    @Operation(summary = "RUC que comparten dos o más empresas no eliminadas, para revisarlos")
    public List<RucRepetido> repetidos() {
        return ruc.repetidos();
    }
}
