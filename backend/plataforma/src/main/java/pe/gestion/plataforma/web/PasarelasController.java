package pe.gestion.plataforma.web;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import pe.gestion.compartido.api.CatalogoPasarelas.Pasarela;
import pe.gestion.plataforma.pagos.CatalogoPasarelasServicio;

/** Catálogo de pasarelas de pago de la plataforma: lo consultan los operadores y lo activa un ADMIN. */
@RestController
@RequestMapping("/api/v1/plataforma/pasarelas")
@Tag(name = "Plataforma (backoffice)")
class PasarelasController {

    record EstadoPasarela(@NotNull Boolean activa) {}

    private final CatalogoPasarelasServicio catalogo;

    PasarelasController(CatalogoPasarelasServicio catalogo) {
        this.catalogo = catalogo;
    }

    @GetMapping
    @PreAuthorize(RolesOperador.TODOS)
    @Operation(summary = "Lista las pasarelas con sus medios, modelos de cobro y estado")
    public List<Pasarela> listar() {
        return catalogo.listar();
    }

    @PatchMapping("/{codigo}/estado")
    @PreAuthorize(RolesOperador.ADMIN)
    @Operation(summary = "Activa o desactiva una pasarela; sus cobros en curso se siguen actualizando")
    public Pasarela cambiarEstado(@PathVariable String codigo, @Valid @RequestBody EstadoPasarela s) {
        return catalogo.cambiarEstado(codigo, s.activa());
    }
}
