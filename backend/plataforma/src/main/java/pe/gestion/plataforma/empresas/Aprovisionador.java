package pe.gestion.plataforma.empresas;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import pe.gestion.auth.CuentasApi;
import pe.gestion.auth.RolesApi;
import pe.gestion.compartido.api.InicializadorEmpresa;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.persistencia.AdministradorBasesDatos;
import pe.gestion.compartido.persistencia.ConfiguracionPersistencia;
import pe.gestion.plataforma.control.Empresa;
import pe.gestion.plataforma.control.Plan;
import pe.gestion.plataforma.control.Repositorios.EmpresaRepositorio;
import pe.gestion.plataforma.control.Repositorios.ListaValorGlobalRepositorio;
import pe.gestion.plataforma.control.Repositorios.PlanRepositorio;
import pe.gestion.plataforma.control.Repositorios.TrabajoRepositorio;
import pe.gestion.plataforma.control.TrabajoAprovisionamiento;
import pe.gestion.plataforma.modulos.SincronizadorModulos;
import pe.gestion.plataforma.parametros.ListasServicio;
import pe.gestion.plataforma.sedes.SedesServicio;
import pe.gestion.plataforma.suscripciones.Suscripciones;

/**
 * Procesa la cola de aprovisionamiento: crea la base de la empresa, la migra, carga las
 * semillas, proyecta los módulos, crea el administrador y activa la empresa. Cada paso es
 * idempotente, por lo que un trabajo fallido puede reintentarse sin duplicar datos.
 */
@Component
public class Aprovisionador {

    private static final Logger log = LoggerFactory.getLogger(Aprovisionador.class);

    private final TrabajoRepositorio trabajos;
    private final EmpresaRepositorio empresas;
    private final PlanRepositorio planes;
    private final ListaValorGlobalRepositorio listasGlobales;
    private final AdministradorBasesDatos administradorBd;
    private final MigradorEmpresas migrador;
    private final SincronizadorModulos sincronizador;
    private final SedesServicio sedes;
    private final ListasServicio listas;
    private final RolesApi roles;
    private final CuentasApi cuentas;
    private final List<InicializadorEmpresa> inicializadores;
    private final EstadoEmpresas estados;
    private final Suscripciones suscripciones;
    private final HistorialEmpresas historial;
    private final TransactionTemplate txControl;
    private final TransactionTemplate txEmpresa;

    Aprovisionador(TrabajoRepositorio trabajos, EmpresaRepositorio empresas, PlanRepositorio planes,
                   ListaValorGlobalRepositorio listasGlobales, AdministradorBasesDatos administradorBd,
                   MigradorEmpresas migrador, SincronizadorModulos sincronizador,
                   SedesServicio sedes, ListasServicio listas, RolesApi roles,
                   CuentasApi cuentas, List<InicializadorEmpresa> inicializadores, EstadoEmpresas estados,
                   Suscripciones suscripciones, HistorialEmpresas historial,
                   @Qualifier(ConfiguracionPersistencia.TX_CONTROL) PlatformTransactionManager txControl,
                   PlatformTransactionManager transactionManager) {
        this.trabajos = trabajos;
        this.empresas = empresas;
        this.planes = planes;
        this.listasGlobales = listasGlobales;
        this.administradorBd = administradorBd;
        this.migrador = migrador;
        this.sincronizador = sincronizador;
        this.sedes = sedes;
        this.listas = listas;
        this.roles = roles;
        this.cuentas = cuentas;
        this.inicializadores = inicializadores;
        this.estados = estados;
        this.suscripciones = suscripciones;
        this.historial = historial;
        this.txControl = new TransactionTemplate(txControl);
        this.txEmpresa = new TransactionTemplate(transactionManager);
    }

    /** Toma el siguiente trabajo pendiente (mayor prioridad primero) y lo procesa. */
    public Optional<UUID> procesarSiguiente() {
        TrabajoAprovisionamiento trabajo = txControl.execute(s -> trabajos.siguientePendiente()
                .flatMap(trabajos::findById)
                .map(t -> {
                    t.iniciar();
                    return t;
                })
                .orElse(null));
        if (trabajo == null) {
            return Optional.empty();
        }
        UUID empresaId = trabajo.getEmpresaId();
        try {
            ejecutar(trabajo);
            log.info("Empresa {} aprovisionada", empresaId);
        } catch (RuntimeException e) {
            log.error("Falló el aprovisionamiento de la empresa {}", empresaId, e);
            String mensaje = MigradorEmpresas.mensaje(e);
            txControl.executeWithoutResult(s -> {
                trabajos.findById(trabajo.getId()).ifPresent(t -> t.fallar(mensaje));
                empresas.findById(empresaId).ifPresent(emp -> {
                    emp.setEstado(Empresa.Estado.ERROR_APROVISIONAMIENTO);
                    emp.setError(mensaje);
                });
            });
        } finally {
            estados.invalidar(empresaId);
        }
        return Optional.of(empresaId);
    }

    /** Procesa la cola hasta vaciarla; devuelve las empresas procesadas en orden. */
    public List<UUID> procesarPendientes() {
        List<UUID> procesadas = new java.util.ArrayList<>();
        Optional<UUID> siguiente;
        while ((siguiente = procesarSiguiente()).isPresent()) {
            procesadas.add(siguiente.get());
        }
        return procesadas;
    }

    private void ejecutar(TrabajoAprovisionamiento trabajo) {
        UUID empresaId = trabajo.getEmpresaId();
        Empresa empresa = empresas.findById(empresaId).orElseThrow();
        Plan plan = planes.findById(empresa.getPlanId()).orElseThrow();

        administradorBd.crearSiNoExiste(empresa.getNombreBd());
        migrador.migrar(empresaId, empresa.getNombreBd());

        List<ListasServicio.ItemGlobal> globales = listasGlobales.paraRubro(empresa.getRubro()).stream()
                .map(g -> new ListasServicio.ItemGlobal(g.getLista(), g.getCodigo(), g.getNombre(), g.getOrden(),
                        g.getAtributos()))
                .toList();
        ContextoEmpresa.ejecutarComo(empresaId, () -> txEmpresa.executeWithoutResult(s -> {
            UUID sedePrincipal = sedes.asegurarPrincipal();
            listas.copiarGlobales(globales);
            inicializadores.forEach(i -> i.inicializar(sedePrincipal, empresa.getRubro()));
        }));

        Set<String> permisos = sincronizador.sincronizar(empresaId);
        ContextoEmpresa.ejecutarComo(empresaId,
                () -> roles.asegurarRolAdministrador(permisos, trabajo.getAdministrador()));
        cuentas.vincular(trabajo.getAdministrador(), empresaId);

        txControl.executeWithoutResult(s -> {
            Empresa e = empresas.findById(empresaId).orElseThrow();
            e.setEstado(Empresa.Estado.ACTIVA);
            e.setError(null);
            e.setActivadaEn(OffsetDateTime.now());
            historial.registrar(empresaId, HistorialEmpresas.ACTIVACION,
                    HistorialEmpresas.detalle("plan", plan.getCodigo()));
            suscripciones.activar(empresaId);
            trabajos.findById(trabajo.getId()).ifPresent(TrabajoAprovisionamiento::completar);
        });
    }
}
