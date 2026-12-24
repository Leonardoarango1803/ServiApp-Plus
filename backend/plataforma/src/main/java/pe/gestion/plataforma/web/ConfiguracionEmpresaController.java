package pe.gestion.plataforma.web;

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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.plataforma.modulos.ModulosEmpresa;
import pe.gestion.plataforma.modulos.ModulosEmpresa.EstadoModulo;
import pe.gestion.plataforma.modulos.ModulosEmpresa.ModuloDisponible;
import pe.gestion.plataforma.parametros.ListasServicio;
import pe.gestion.plataforma.parametros.ListasServicio.ItemVista;
import pe.gestion.plataforma.parametros.ParametrosServicio;
import pe.gestion.plataforma.sedes.SedesServicio;
import pe.gestion.plataforma.sedes.SedesServicio.SedeVista;
import pe.gestion.plataforma.sedes.SedesServicio.SedesUsuario;
import pe.gestion.compartido.error.ErrorNegocio;

/** Configuración de la empresa: módulos, parámetros, listas de valores y sedes. */
@RestController
@RequestMapping("/api/v1")
@RequiereModulo(Modulos.CONFIGURACION)
@Tag(name = "Configuración de la empresa")
class ConfiguracionEmpresaController {

    record EstadoSolicitud(@NotNull Boolean activo) {}

    record ValorSolicitud(@NotNull String valor, UUID sedeId) {}

    record ParametroSolicitud(@NotBlank String codigo, @NotBlank String tipoDato, @NotNull String valor,
                              String descripcion) {}

    record ItemSolicitud(@NotBlank String codigo, @NotBlank String nombre, Integer orden,
                         Map<String, Object> atributos) {}

    record ItemEdicion(String nombre, Integer orden, Map<String, Object> atributos) {}

    record SedeSolicitud(@NotBlank String codigo, @NotBlank String nombre, String direccion, String telefono) {}

    record AsignacionSedes(List<UUID> sedeIds, UUID sedePorDefectoId) {}

    record EdicionSede(@NotBlank String nombre, String direccion, String telefono, Boolean principal) {}

    record EstadoSede(@NotNull Boolean activo) {}

    private final ModulosEmpresa modulos;
    private final ParametrosServicio parametros;
    private final ListasServicio listas;
    private final SedesServicio sedes;

    ConfiguracionEmpresaController(ModulosEmpresa modulos, ParametrosServicio parametros, ListasServicio listas,
                                   SedesServicio sedes) {
        this.modulos = modulos;
        this.parametros = parametros;
        this.listas = listas;
        this.sedes = sedes;
    }

    // ---- Módulos ----

    @GetMapping("/modulos/disponibles")
    @Operation(summary = "Menú: módulos con acceso efectivo según los permisos del usuario")
    public List<ModuloDisponible> disponibles() {
        return modulos.disponibles(UsuarioActual.permisos());
    }

    @GetMapping("/modulos")
    @PreAuthorize("hasAuthority('CONFIGURACION:MODULOS')")
    public List<EstadoModulo> listarModulos() {
        return modulos.listar();
    }

    @PatchMapping("/modulos/{codigo}")
    @PreAuthorize("hasAuthority('CONFIGURACION:MODULOS')")
    @Operation(summary = "Activa o desactiva un módulo contratado")
    public EstadoModulo cambiarModulo(@PathVariable String codigo, @Valid @RequestBody EstadoSolicitud s) {
        return modulos.cambiarEstado(codigo, s.activo());
    }

    // ---- Parámetros ----

    @GetMapping("/parametros/{codigo}")
    public ParametrosServicio.Valor parametro(@PathVariable String codigo, @RequestParam(required = false) UUID sedeId) {
        return parametros.consultar(codigo, sedeId);
    }

    @PutMapping("/parametros/{codigo}")
    @PreAuthorize("hasAuthority('CONFIGURACION:PARAMETROS')")
    public ParametrosServicio.Valor establecer(@PathVariable String codigo, @Valid @RequestBody ValorSolicitud s) {
        parametros.establecer(codigo, s.valor(), s.sedeId());
        return parametros.consultar(codigo, s.sedeId());
    }

    @PostMapping("/parametros")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CONFIGURACION:PARAMETROS')")
    public ParametrosServicio.Valor crear(@Valid @RequestBody ParametroSolicitud s) {
        return parametros.crear(s.codigo(), s.tipoDato(), s.valor(), s.descripcion());
    }

    @GetMapping("/parametros/{codigo}/historial")
    @PreAuthorize("hasAuthority('CONFIGURACION:PARAMETROS')")
    public List<ParametrosServicio.Cambio> historial(@PathVariable String codigo) {
        return parametros.historial(codigo);
    }

    // ---- Listas de valores ----

    @GetMapping("/listas/{lista}")
    public List<ItemVista> lista(@PathVariable String lista,
                                 @RequestParam(defaultValue = "false") boolean incluirInactivos) {
        return listas.listar(lista, incluirInactivos);
    }

    @PostMapping("/listas/{lista}")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CONFIGURACION:PARAMETROS')")
    public ItemVista agregar(@PathVariable String lista, @Valid @RequestBody ItemSolicitud s) {
        return listas.agregar(lista, s.codigo(), s.nombre(), s.orden(), s.atributos());
    }

    @PatchMapping("/listas/{lista}/items/{codigo}")
    @PreAuthorize("hasAuthority('CONFIGURACION:PARAMETROS')")
    public ItemVista cambiarItem(@PathVariable String lista, @PathVariable String codigo,
                                 @Valid @RequestBody EstadoSolicitud s) {
        return listas.cambiarEstado(lista, codigo, s.activo());
    }

    @PutMapping("/listas/{lista}/items/{codigo}")
    @PreAuthorize("hasAuthority('CONFIGURACION:PARAMETROS')")
    @Operation(summary = "Edita nombre, orden o atributos de un elemento propio de la empresa")
    public ItemVista editarItem(@PathVariable String lista, @PathVariable String codigo, @RequestBody ItemEdicion s) {
        return listas.editar(lista, codigo, s.nombre(), s.orden(), s.atributos());
    }

    @DeleteMapping("/listas/{lista}/items/{codigo}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('CONFIGURACION:PARAMETROS')")
    public void eliminarItem(@PathVariable String lista, @PathVariable String codigo) {
        listas.eliminar(lista, codigo);
    }

    // ---- Sedes ----

    @GetMapping("/sedes")
    @Operation(summary = "Sedes activas a las que el usuario tiene acceso, con su sede por defecto; con todas=true, "
            + "todas las sedes de la empresa (requiere CONFIGURACION:SEDES)")
    public List<SedeVista> sedes(@RequestParam(defaultValue = "false") boolean todas) {
        if (!todas) {
            return sedes.mias();
        }
        if (!UsuarioActual.permisos().contains("CONFIGURACION:SEDES")) {
            throw ErrorNegocio.accesoDenegado("PERMISO_REQUERIDO", "Listar todas las sedes requiere CONFIGURACION:SEDES");
        }
        return sedes.listar();
    }

    @PostMapping("/sedes")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CONFIGURACION:SEDES')")
    public SedeVista crearSede(@Valid @RequestBody SedeSolicitud s) {
        return sedes.crear(s.codigo(), s.nombre(), s.direccion(), s.telefono());
    }

    @PutMapping("/sedes/{sedeId}")
    @PreAuthorize("hasAuthority('CONFIGURACION:SEDES')")
    @Operation(summary = "Edita nombre, dirección y teléfono de la sede (el código no cambia); principal=true la vuelve "
            + "la sede principal")
    public SedeVista editarSede(@PathVariable UUID sedeId, @Valid @RequestBody EdicionSede s) {
        return sedes.editar(sedeId, s.nombre(), s.direccion(), s.telefono(), s.principal());
    }

    @PatchMapping("/sedes/{sedeId}/estado")
    @PreAuthorize("hasAuthority('CONFIGURACION:SEDES')")
    @Operation(summary = "Activa o desactiva la sede; 409 SEDE_CON_PENDIENTES con los motivos si no puede cerrarse")
    public SedeVista estadoSede(@PathVariable UUID sedeId, @Valid @RequestBody EstadoSede s) {
        return sedes.cambiarEstado(sedeId, s.activo());
    }

    @GetMapping("/usuarios/{usuarioId}/sedes")
    @PreAuthorize("hasAuthority('CONFIGURACION:USUARIOS')")
    @Operation(summary = "Sedes asignadas a un usuario y su sede por defecto")
    public SedesUsuario sedesDeUsuario(@PathVariable UUID usuarioId) {
        return sedes.sedesDe(usuarioId);
    }

    @PutMapping("/usuarios/{usuarioId}/sedes")
    @PreAuthorize("hasAuthority('CONFIGURACION:USUARIOS')")
    @Operation(summary = "Cambia las sedes asignadas a un usuario y su sede por defecto")
    public SedesUsuario asignarSedes(@PathVariable UUID usuarioId, @RequestBody AsignacionSedes s) {
        return sedes.asignar(usuarioId, s.sedeIds(), s.sedePorDefectoId());
    }
}
