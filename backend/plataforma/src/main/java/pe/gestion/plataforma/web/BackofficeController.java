package pe.gestion.plataforma.web;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PatchMapping;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import pe.gestion.auth.AccesosApi;
import pe.gestion.auth.CuentasApi;
import pe.gestion.auth.RecuperacionApi;
import pe.gestion.compartido.api.Pagina;
import pe.gestion.plataforma.empresas.AdministracionEmpresas;
import pe.gestion.plataforma.empresas.CicloVidaEmpresas;
import pe.gestion.plataforma.empresas.CicloVidaEmpresas.EmpresaVista;
import pe.gestion.plataforma.empresas.HistorialEmpresas;
import pe.gestion.plataforma.empresas.RegistroEmpresas;
import pe.gestion.plataforma.implementacion.ImplementacionEmpresas;
import pe.gestion.plataforma.soporte.AccesosSoporte;
import pe.gestion.plataforma.suscripciones.Suscripciones;

/** Backoffice de operadores: cobros, historial, notas, implementación, soporte y operadores. */
@RestController
@RequestMapping("/api/v1/plataforma")
@Tag(name = "Plataforma (backoffice)")
class BackofficeController {

    record Motivo(String motivo) {}

    record Extension(Integer dias, String motivo) {}

    record Nota(String texto) {}

    record MarcaPaso(String estado, String nota) {}

    record Responsable(UUID operadorId) {}

    record AperturaSoporte(String motivo, Integer minutos, String modo) {}

    record OperadorSolicitud(@NotBlank @Email String correo, @NotBlank String nombre, @NotBlank String rol,
                             AccesosApi.Entrega entrega) {}

    /** El operador y su acceso, nulo si la cuenta ya existía. */
    record OperadorRegistrado(UUID id, String correo, String nombre, String rol, boolean activo,
                              AccesosApi.Entregado accesoNuevo) {}

    record MotivoRecuperacion(@Schema(maxLength = 300) String motivo) {}

    record CambioRol(@NotBlank String rol) {}

    private final Suscripciones suscripciones;
    private final CicloVidaEmpresas cicloVida;
    private final HistorialEmpresas historial;
    private final AdministracionEmpresas administracion;
    private final ImplementacionEmpresas implementacion;
    private final AccesosSoporte soporte;
    private final CuentasApi cuentas;
    private final AccesosApi accesos;
    private final RegistroEmpresas registro;

    BackofficeController(Suscripciones suscripciones, CicloVidaEmpresas cicloVida, HistorialEmpresas historial,
                         AdministracionEmpresas administracion, ImplementacionEmpresas implementacion,
                         AccesosSoporte soporte, CuentasApi cuentas, AccesosApi accesos,
                         RegistroEmpresas registro) {
        this.registro = registro;
        this.accesos = accesos;
        this.suscripciones = suscripciones;
        this.cicloVida = cicloVida;
        this.historial = historial;
        this.administracion = administracion;
        this.implementacion = implementacion;
        this.soporte = soporte;
        this.cuentas = cuentas;
    }

    // ---- Pagos y prueba ----

    @PostMapping("/empresas/{empresaId}/pagos")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(RolesOperador.VENTAS)
    @Operation(summary = "Registra un pago y crea el período que cubre (renovación, cambio de plan o reactivación)")
    public Suscripciones.PagoVista registrarPago(@PathVariable("empresaId") UUID id, @RequestBody Suscripciones.SolicitudPago s) {
        return suscripciones.registrarPago(id, s);
    }

    @GetMapping("/empresas/{empresaId}/pagos")
    @PreAuthorize(RolesOperador.TODOS)
    public List<Suscripciones.PagoVista> pagos(@PathVariable("empresaId") UUID id) {
        cicloVida.consultar(id);
        return suscripciones.pagos(id);
    }

    @PostMapping("/empresas/{empresaId}/pagos/{pagoId}/anulacion")
    @PreAuthorize(RolesOperador.ADMIN)
    @Operation(summary = "Anula el último pago de la empresa y su período")
    public Suscripciones.PagoVista anularPago(@PathVariable("empresaId") UUID id, @PathVariable UUID pagoId,
                                              @RequestBody(required = false) Motivo s) {
        return suscripciones.anularPago(id, pagoId, s == null ? null : s.motivo());
    }

    @GetMapping("/pagos")
    @PreAuthorize(RolesOperador.VENTAS)
    @Operation(summary = "Pagos registrados en un rango y total cobrado")
    public Suscripciones.Cobrado cobrado(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(required = false) String medio, @RequestParam(required = false) String plan) {
        return suscripciones.cobrado(desde, hasta, medio, plan);
    }

    @PostMapping("/empresas/{empresaId}/extension-prueba")
    @PreAuthorize(RolesOperador.VENTAS)
    public EmpresaVista extenderPrueba(@PathVariable("empresaId") UUID id, @RequestBody Extension s) {
        suscripciones.extenderPrueba(id, s.dias(), s.motivo());
        return cicloVida.consultar(id);
    }

    // ---- Historial y notas ----

    @GetMapping("/empresas/{empresaId}/historial")
    @PreAuthorize(RolesOperador.TODOS)
    public Pagina<HistorialEmpresas.EventoVista> historial(@PathVariable("empresaId") UUID id,
                                                         @RequestParam(required = false) String tipo,
                                                         @RequestParam(defaultValue = "0") int pagina,
                                                         @RequestParam(defaultValue = "20") int tamano) {
        cicloVida.consultar(id);
        return historial.listar(id, tipo, pagina, tamano);
    }

    @GetMapping("/empresas/{empresaId}/notas")
    @PreAuthorize(RolesOperador.TODOS)
    public List<AdministracionEmpresas.NotaVista> notas(@PathVariable("empresaId") UUID id) {
        return administracion.notas(id);
    }

    @PostMapping("/empresas/{empresaId}/notas")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(RolesOperador.TODOS)
    public AdministracionEmpresas.NotaVista crearNota(@PathVariable("empresaId") UUID id, @RequestBody Nota s) {
        return administracion.crearNota(id, s.texto());
    }

    @DeleteMapping("/empresas/{empresaId}/notas/{notaId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(RolesOperador.TODOS)
    public void eliminarNota(@PathVariable("empresaId") UUID id, @PathVariable UUID notaId) {
        administracion.eliminarNota(id, notaId);
    }

    // ---- Implementación ----

    @GetMapping("/empresas/{empresaId}/implementacion")
    @PreAuthorize(RolesOperador.TODOS)
    public ImplementacionEmpresas.Checklist implementacion(@PathVariable("empresaId") UUID id) {
        return implementacion.consultar(id);
    }

    @PostMapping("/empresas/{empresaId}/implementacion/{paso}")
    @PreAuthorize(RolesOperador.TODOS)
    @Operation(summary = "Marca un paso: COMPLETO (solo CAPACITACION), OMITIDO con motivo o PENDIENTE")
    public ImplementacionEmpresas.Checklist marcarPaso(@PathVariable("empresaId") UUID id, @PathVariable String paso,
                                                       @RequestBody MarcaPaso s) {
        return implementacion.marcar(id, paso, s.estado(), s.nota());
    }

    @PutMapping("/empresas/{empresaId}/implementacion/responsable")
    @PreAuthorize(RolesOperador.VENTAS)
    public ImplementacionEmpresas.Checklist responsable(@PathVariable("empresaId") UUID id, @RequestBody Responsable s) {
        implementacion.responsable(id, s.operadorId());
        return implementacion.consultar(id);
    }

    // ---- Acceso de soporte ----

    @PostMapping("/empresas/{empresaId}/soporte")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(RolesOperador.SOPORTE)
    @Operation(summary = "Abre un acceso temporal y auditado a la empresa y devuelve su token")
    public AccesosSoporte.Apertura abrirSoporte(@PathVariable("empresaId") UUID id, @RequestBody AperturaSoporte s) {
        return soporte.abrir(id, s.motivo(), s.minutos(), s.modo());
    }

    @GetMapping("/empresas/{empresaId}/soporte")
    @PreAuthorize(RolesOperador.TODOS)
    public List<AccesosSoporte.AccesoVista> accesos(@PathVariable("empresaId") UUID id) {
        cicloVida.consultar(id);
        return soporte.deEmpresa(id);
    }

    @GetMapping("/soporte/{accesoId}")
    @PreAuthorize(RolesOperador.TODOS)
    public AccesosSoporte.Detalle acceso(@PathVariable UUID accesoId) {
        return soporte.consultar(accesoId);
    }

    @PostMapping("/soporte/{accesoId}/cierre")
    @PreAuthorize(RolesOperador.SOPORTE)
    public AccesosSoporte.AccesoVista cerrarSoporte(@PathVariable UUID accesoId) {
        return soporte.cerrar(accesoId);
    }

    // ---- Operadores ----

    @GetMapping("/operadores")
    @PreAuthorize(RolesOperador.ADMIN)
    public List<CuentasApi.Operador> operadores() {
        return cuentas.operadores();
    }

    @PostMapping("/operadores")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(RolesOperador.ADMIN)
    @Operation(summary = "Crea un operador y entrega su primer acceso: un enlace por CORREO (por defecto) o una clave "
            + "temporal en PANTALLA, que solo aparece en esta respuesta")
    public ResponseEntity<OperadorRegistrado> crearOperador(@Valid @RequestBody OperadorSolicitud s) {
        CuentasApi.OperadorCreado r = cuentas.crearOperador(s.correo(), s.nombre(), s.rol(),
                AccesosApi.Entrega.oPorDefecto(s.entrega()));
        CuentasApi.Operador o = r.operador();
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(
                new OperadorRegistrado(o.id(), o.correo(), o.nombre(), o.rol(), o.activo(),
                        accesos.entregar(r.acceso())));
    }

    @PostMapping("/operadores/{operadorId}/acceso")
    @PreAuthorize(RolesOperador.ADMIN)
    @Operation(summary = "Genera otro acceso para un operador que aún no creó su contraseña; anula el anterior")
    public ResponseEntity<AccesosApi.Entregado> renovarAcceso(@PathVariable UUID operadorId,
                                                              @RequestBody(required = false) NuevoAcceso s) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
                registro.renovarAccesoOperador(operadorId, NuevoAcceso.entrega(s)));
    }

    @PostMapping("/empresas/{empresaId}/administrador/recuperacion")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize(RolesOperador.ADMIN)
    @Operation(summary = "Envía al administrador un enlace para crear otra contraseña; pide un motivo")
    public RecuperacionApi.Enviado recuperarAdministrador(@PathVariable("empresaId") UUID id,
                                                              @RequestBody MotivoRecuperacion s) {
        return registro.recuperarAdministrador(id, s.motivo());
    }

    @PostMapping("/operadores/{operadorId}/recuperacion")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize(RolesOperador.ADMIN)
    @Operation(summary = "Envía a un operador un enlace para crear otra contraseña; pide un motivo")
    public RecuperacionApi.Enviado recuperarOperador(@PathVariable("operadorId") UUID id,
                                                         @RequestBody MotivoRecuperacion s) {
        return registro.recuperarOperador(id, s.motivo());
    }

    @PutMapping("/operadores/{id}/rol")
    @PreAuthorize(RolesOperador.ADMIN)
    public CuentasApi.Operador cambiarRol(@PathVariable UUID id, @Valid @RequestBody CambioRol s) {
        return cuentas.cambiarRol(id, s.rol());
    }

    record EstadoOperador(@NotNull Boolean activo) {}

    @PatchMapping("/operadores/{operadorId}/estado")
    @PreAuthorize(RolesOperador.ADMIN)
    @Operation(summary = "Activa o desactiva un operador")
    public CuentasApi.Operador estadoOperador(@PathVariable UUID operadorId, @Valid @RequestBody EstadoOperador s) {
        return s.activo() ? cuentas.activarOperador(operadorId) : cuentas.desactivarOperador(operadorId);
    }
}
