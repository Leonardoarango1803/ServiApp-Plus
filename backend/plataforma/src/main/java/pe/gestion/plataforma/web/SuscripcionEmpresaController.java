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
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.plataforma.soporte.AccesosSoporte;
import pe.gestion.plataforma.suscripciones.Suscripciones;

/** Lo que la empresa ve de su suscripción y de los accesos de soporte a sus datos. */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Suscripción y soporte (empresa)")
class SuscripcionEmpresaController {

    private final Suscripciones suscripciones;
    private final AccesosSoporte soporte;

    SuscripcionEmpresaController(Suscripciones suscripciones, AccesosSoporte soporte) {
        this.suscripciones = suscripciones;
        this.soporte = soporte;
    }

    @GetMapping("/suscripcion")
    @Operation(summary = "Plan, vencimiento, gracia y últimos pagos de la empresa")
    public Suscripciones.SuscripcionEmpresa suscripcion() {
        return suscripciones.deEmpresa(ContextoEmpresa.requerida());
    }

    @GetMapping("/soporte/accesos")
    @PreAuthorize("hasAuthority('CONFIGURACION:USUARIOS')")
    public List<AccesosSoporte.AccesoVista> accesos() {
        return soporte.deEmpresaActual();
    }

    @GetMapping("/soporte/accesos/{id}")
    @PreAuthorize("hasAuthority('CONFIGURACION:USUARIOS')")
    public AccesosSoporte.Detalle acceso(@PathVariable UUID id) {
        return soporte.consultarDeEmpresa(id);
    }

    @PostMapping("/soporte/accesos/{id}/revocacion")
    @PreAuthorize("hasAuthority('CONFIGURACION:USUARIOS')")
    @Operation(summary = "Revoca un acceso de soporte abierto; el token deja de servir de inmediato")
    public AccesosSoporte.AccesoVista revocar(@PathVariable UUID id) {
        return soporte.revocar(id);
    }
}
