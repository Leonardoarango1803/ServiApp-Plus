package pe.gestion.plataforma.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.ObjectProvider;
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
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import pe.gestion.auth.AccesosApi;
import pe.gestion.compartido.api.Pagina;
import pe.gestion.compartido.api.SaldosClientes;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.plataforma.control.InconsistenciaModulo;
import pe.gestion.plataforma.control.Repositorios.InconsistenciaRepositorio;
import pe.gestion.plataforma.empresas.AdministracionEmpresas;
import pe.gestion.plataforma.empresas.Aprovisionador;
import pe.gestion.plataforma.empresas.CicloVidaEmpresas;
import pe.gestion.plataforma.empresas.CicloVidaEmpresas.EmpresaVista;
import pe.gestion.plataforma.empresas.MigradorEmpresas;
import pe.gestion.plataforma.empresas.RegistroEmpresas;
import pe.gestion.plataforma.modulos.CatalogoPlataforma;
import pe.gestion.plataforma.modulos.CatalogoPlataforma.ModuloVista;
import pe.gestion.plataforma.modulos.CatalogoPlataforma.PlanVista;
import pe.gestion.plataforma.modulos.Contrataciones;
import pe.gestion.plataforma.modulos.Contrataciones.ContratacionVista;
import pe.gestion.plataforma.parametros.ParametrosServicio;

/** Operación de la plataforma: catálogo, empresas y procesos (cada ruta exige un rol de operador). */
@RestController
@RequestMapping("/api/v1/plataforma")
@Tag(name = "Plataforma (operadores)")
class PlataformaController {

    record ModuloSolicitud(@NotBlank String codigo, @NotBlank String nombre, String descripcion,
                           Set<String> dependencias, Set<String> permisos) {}

    record PlanSolicitud(@NotBlank String codigo, @NotBlank String nombre, @NotNull BigDecimal precio,
                         BigDecimal precioAnual, Integer duracionDias, boolean esPrueba,
                         @NotNull Set<String> modulos, Map<String, Integer> limites) {}

    record PlanEdicion(@NotBlank String nombre, @NotNull BigDecimal precio, BigDecimal precioAnual,
                       @NotNull Set<String> modulos, Map<String, Integer> limites) {}

    record AdministradorNuevo(@NotBlank @Email String correo, @NotBlank String nombre) {}

    record EmpresaNueva(@NotBlank String ruc, @NotBlank String razonSocial, @NotBlank String rubro,
                        @NotBlank @Email String correoContacto, String telefono,
                        @NotNull @Valid AdministradorNuevo administrador) {
        /** Sin clave: la persona crea la suya con el acceso que recibe. */
        RegistroEmpresas.Solicitud aSolicitud() {
            return new RegistroEmpresas.Solicitud(ruc, razonSocial, rubro, correoContacto, telefono,
                    administrador.correo(), administrador.nombre(), null);
        }
    }

    record EmpresaSolicitud(@NotNull @Valid EmpresaNueva empresa, @NotBlank String plan, boolean prioritaria,
                            AccesosApi.Entrega entrega) {}

    /** La empresa registrada y el acceso de su administrador, nulo si ya tenía cuenta. */
    record EmpresaRegistrada(UUID id, String ruc, String razonSocial, String tipoContribuyente, String rubro,
                             String estado, String plan, LocalDate venceEn, AccesosApi.Entregado accesoNuevo) {}

    record ContratoSolicitud(@NotBlank String modulo, LocalDate inicio, LocalDate fin) {}

    record VigenciaSolicitud(LocalDate inicio, LocalDate fin) {}

    record PlanAsignacion(@NotBlank String plan) {}

    record Motivo(String motivo) {}

    record ValorSolicitud(@NotNull String valor) {}

    private final CatalogoPlataforma catalogo;
    private final Contrataciones contrataciones;
    private final RegistroEmpresas registro;
    private final CicloVidaEmpresas cicloVida;
    private final AdministracionEmpresas administracion;
    private final Aprovisionador aprovisionador;
    private final MigradorEmpresas migrador;
    private final ParametrosServicio parametros;
    private final InconsistenciaRepositorio inconsistencias;
    private final ObjectProvider<SaldosClientes> saldos;

    PlataformaController(CatalogoPlataforma catalogo, Contrataciones contrataciones, RegistroEmpresas registro,
                         CicloVidaEmpresas cicloVida, AdministracionEmpresas administracion,
                         Aprovisionador aprovisionador, MigradorEmpresas migrador, ParametrosServicio parametros,
                         InconsistenciaRepositorio inconsistencias, ObjectProvider<SaldosClientes> saldos) {
        this.catalogo = catalogo;
        this.contrataciones = contrataciones;
        this.registro = registro;
        this.cicloVida = cicloVida;
        this.administracion = administracion;
        this.aprovisionador = aprovisionador;
        this.migrador = migrador;
        this.parametros = parametros;
        this.inconsistencias = inconsistencias;
        this.saldos = saldos;
    }

    // ---- Catálogo ----

    @GetMapping("/modulos")
    @PreAuthorize(RolesOperador.TODOS)
    public List<ModuloVista> modulos() {
        return catalogo.modulos();
    }

    @GetMapping("/modulos/{codigo}")
    @PreAuthorize(RolesOperador.TODOS)
    public ModuloVista modulo(@PathVariable String codigo) {
        return catalogo.modulo(codigo);
    }

    @PostMapping("/modulos")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(RolesOperador.ADMIN)
    public ModuloVista crearModulo(@Valid @RequestBody ModuloSolicitud s) {
        return catalogo.crearModulo(s.codigo(), s.nombre(), s.descripcion(),
                s.dependencias() == null ? Set.of() : s.dependencias(), s.permisos() == null ? Set.of() : s.permisos());
    }

    @GetMapping("/planes")
    @PreAuthorize(RolesOperador.TODOS)
    public List<PlanVista> planes() {
        return catalogo.planes();
    }

    @PostMapping("/planes")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(RolesOperador.ADMIN)
    public PlanVista crearPlan(@Valid @RequestBody PlanSolicitud s) {
        return catalogo.crearPlan(s.codigo(), s.nombre(), s.precio(), s.precioAnual(), s.duracionDias(),
                s.esPrueba(), s.modulos(), s.limites() == null ? Map.of() : s.limites());
    }

    @PutMapping("/planes/{codigo}")
    @PreAuthorize(RolesOperador.ADMIN)
    @Operation(summary = "Edita el plan; las empresas que lo tienen conservan sus condiciones hasta renovar")
    public PlanVista editarPlan(@PathVariable String codigo, @Valid @RequestBody PlanEdicion s) {
        return catalogo.actualizarPlan(codigo, s.nombre(), s.precio(), s.precioAnual(), s.modulos(), s.limites());
    }

    record EstadoPlan(@NotNull Boolean activo) {}

    @PatchMapping("/planes/{codigo}/estado")
    @PreAuthorize(RolesOperador.ADMIN)
    @Operation(summary = "Activa o desactiva un plan")
    public PlanVista estadoPlan(@PathVariable String codigo, @Valid @RequestBody EstadoPlan s) {
        return catalogo.cambiarActivo(codigo, s.activo());
    }

    // ---- Empresas ----

    @GetMapping("/empresas")
    @PreAuthorize(RolesOperador.TODOS)
    @Operation(summary = "Lista y busca empresas (texto sin distinguir mayúsculas ni tildes)")
    public Pagina<AdministracionEmpresas.EmpresaFila> empresas(
            @RequestParam(required = false) String texto, @RequestParam(required = false) String estado,
            @RequestParam(required = false) String plan,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate venceHasta,
            @RequestParam(required = false) Boolean enGracia, @RequestParam(required = false) String implementacion,
            @RequestParam(required = false) Integer pagina, @RequestParam(required = false) Integer tamano) {
        return administracion.listar(new AdministracionEmpresas.Filtro(texto, estado, plan, venceHasta, enGracia,
                implementacion, pagina, tamano));
    }

    @PostMapping("/empresas")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize(RolesOperador.VENTAS)
    @Operation(summary = "Registra una empresa y entrega el primer acceso de su administrador: un enlace por CORREO "
            + "(por defecto) o una clave temporal en PANTALLA, que solo aparece en esta respuesta")
    public ResponseEntity<EmpresaRegistrada> registrarEmpresa(@Valid @RequestBody EmpresaSolicitud s) {
        RegistroEmpresas.Registrada r = registro.registrar(s.empresa().aSolicitud(), s.plan(), s.prioritaria(),
                AccesosApi.Entrega.oPorDefecto(s.entrega()));
        EmpresaVista e = cicloVida.consultar(r.empresaId());
        return ResponseEntity.accepted().cacheControl(CacheControl.noStore()).body(new EmpresaRegistrada(e.id(),
                e.ruc(), e.razonSocial(), e.tipoContribuyente(), e.rubro(), e.estado(), e.plan(), e.venceEn(),
                r.acceso()));
    }

    @PostMapping("/empresas/{empresaId}/administrador/acceso")
    @PreAuthorize(RolesOperador.ADMIN)
    @Operation(summary = "Genera otro acceso para el administrador que aún no creó su contraseña; anula el anterior")
    public ResponseEntity<AccesosApi.Entregado> renovarAcceso(@PathVariable("empresaId") UUID id,
                                                              @RequestBody(required = false) NuevoAcceso s) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(registro.renovarAcceso(id,
                NuevoAcceso.entrega(s)));
    }

    @GetMapping("/empresas/{empresaId}")
    @PreAuthorize(RolesOperador.TODOS)
    @Operation(summary = "Ficha de la empresa: suscripción, módulos, uso frente a límites, pagos e implementación")
    public AdministracionEmpresas.Ficha empresa(@PathVariable("empresaId") UUID id) {
        return administracion.ficha(id);
    }

    @PostMapping("/empresas/{empresaId}/plan")
    @PreAuthorize(RolesOperador.VENTAS)
    public EmpresaVista asignarPlan(@PathVariable("empresaId") UUID id, @Valid @RequestBody PlanAsignacion s) {
        return cicloVida.asignarPlan(id, s.plan());
    }

    @PostMapping("/empresas/{empresaId}/suspension")
    @PreAuthorize(RolesOperador.VENTAS)
    public EmpresaVista suspender(@PathVariable("empresaId") UUID id, @RequestBody(required = false) Motivo s) {
        return cicloVida.suspender(id, s == null ? null : s.motivo());
    }

    @PostMapping("/empresas/{empresaId}/reactivacion")
    @PreAuthorize(RolesOperador.VENTAS)
    public EmpresaVista reactivar(@PathVariable("empresaId") UUID id, @RequestBody(required = false) Motivo s) {
        return cicloVida.reactivar(id, s == null ? null : s.motivo());
    }

    @PostMapping("/empresas/{empresaId}/reintento-aprovisionamiento")
    @PreAuthorize(RolesOperador.SOPORTE)
    public EmpresaVista reintentar(@PathVariable("empresaId") UUID id) {
        return cicloVida.reintentar(id);
    }

    @GetMapping("/empresas/{empresaId}/modulos")
    @PreAuthorize(RolesOperador.TODOS)
    public List<ContratacionVista> contrataciones(@PathVariable("empresaId") UUID id) {
        return contrataciones.listar(id);
    }

    @PostMapping("/empresas/{empresaId}/modulos")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(RolesOperador.ADMIN)
    public ContratacionVista contratar(@PathVariable("empresaId") UUID id, @Valid @RequestBody ContratoSolicitud s) {
        return contrataciones.contratar(id, s.modulo(), s.inicio(), s.fin());
    }

    @PutMapping("/empresas/{empresaId}/modulos/{modulo}")
    @PreAuthorize(RolesOperador.ADMIN)
    public ContratacionVista vigencia(@PathVariable("empresaId") UUID id, @PathVariable String modulo,
                                      @RequestBody VigenciaSolicitud s) {
        return contrataciones.cambiarVigencia(id, modulo, s.inicio(), s.fin());
    }

    @DeleteMapping("/empresas/{empresaId}/modulos/{modulo}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(RolesOperador.ADMIN)
    public void retirar(@PathVariable("empresaId") UUID id, @PathVariable String modulo) {
        contrataciones.retirar(id, modulo);
    }

    @GetMapping("/empresas/{empresaId}/inconsistencias")
    @PreAuthorize(RolesOperador.SOPORTE)
    public List<InconsistenciaModulo> inconsistencias(@PathVariable("empresaId") UUID id) {
        return inconsistencias.findByEmpresaId(id);
    }

    // ---- Operación ----

    @PostMapping("/aprovisionamiento/ejecucion")
    @PreAuthorize(RolesOperador.ADMIN)
    public List<UUID> procesarCola() {
        return aprovisionador.procesarPendientes();
    }

    @PostMapping("/migraciones/ejecucion")
    @PreAuthorize(RolesOperador.ADMIN)
    public List<MigradorEmpresas.Resultado> migrar() {
        return migrador.migrarTodas();
    }

    @PostMapping("/empresas/{empresaId}/recalculo-saldos")
    @PreAuthorize(RolesOperador.SOPORTE)
    @Operation(summary = "Recalcula el saldo de cada cliente de la empresa desde sus documentos por cobrar")
    public Map<String, Integer> recalcularSaldos(@PathVariable("empresaId") UUID id) {
        cicloVida.consultar(id);
        SaldosClientes s = saldos.getIfAvailable();
        if (s == null) {
            throw ErrorNegocio.regla("SIN_CUENTAS_POR_COBRAR",
                    "Las cuentas por cobrar no están disponibles");
        }
        int corregidos = ContextoEmpresa.ejecutarComo(id, s::recalcular);
        return Map.of("clientesCorregidos", corregidos);
    }

    @PostMapping("/vencimientos/ejecucion")
    @PreAuthorize(RolesOperador.ADMIN)
    @Operation(summary = "Ejecuta el proceso de vencimientos de las 00:10")
    public Map<String, Integer> vencer() {
        return Map.of("vencidas", cicloVida.vencer());
    }

    // ---- Parámetros globales ----

    @GetMapping("/parametros")
    @PreAuthorize(RolesOperador.ADMIN)
    public List<ParametrosServicio.Valor> parametros() {
        return parametros.globales();
    }

    @PutMapping("/parametros/{codigo}")
    @PreAuthorize(RolesOperador.ADMIN)
    public ParametrosServicio.Valor parametro(@PathVariable String codigo, @Valid @RequestBody ValorSolicitud s) {
        return parametros.establecerGlobal(codigo, s.valor());
    }
}
