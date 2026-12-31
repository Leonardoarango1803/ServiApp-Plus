package pe.gestion.plataforma.empresas;

import java.io.IOException;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.regex.Matcher;

import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.RespuestaProblema;
import pe.gestion.compartido.persistencia.EsperaBloqueos;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.plataforma.control.AccesoSoporte;
import pe.gestion.plataforma.control.Empresa;
import pe.gestion.plataforma.soporte.AccesosSoporte;
import pe.gestion.compartido.api.DirectorioCanales;
import pe.gestion.compartido.api.DirectorioPagos;
import pe.gestion.compartido.api.DirectorioTiendas;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.plataforma.modulos.AccesoModulos;

/**
 * Corre después de Spring Security: toma la empresa del token, valida su estado y fija el
 * contexto que decide qué base de datos usa la petición. Deja además en el MDC de los logs la empresa, el usuario y el
 * acceso de soporte ({@code empresa}, {@code usuario}, {@code acceso}) y los quita al terminar.
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 100)
class FiltroContextoEmpresa extends OncePerRequestFilter {

    /** Claves del MDC de los logs: empresa, usuario y acceso de soporte de la solicitud. */
    static final String MDC_EMPRESA = "empresa";
    static final String MDC_USUARIO = "usuario";
    static final String MDC_ACCESO = "acceso";

    private static final Set<String> LECTURA = Set.of("GET", "HEAD", "OPTIONS");
    /** Escrituras que una empresa que no opera (VENCIDA, SUSPENDIDA o DADA_DE_BAJA) igual puede hacer. */
    private static final Set<String> EXPORTACION = Set.of("/api/v1/exportaciones-datos");
    private static final String BAJA = "/api/v1/baja";

    /** {@code /api/v1/publico/tiendas/{slug}/…}: el slug y lo que sigue. */
    private static final Pattern PUBLICA = Pattern.compile("^/api/v1/publico/tiendas/([^/]+)(/.*)?$");
    /** Seguimiento, cancelación y retorno del pago por el cliente: siguen disponibles con la tienda despublicada. */
    private static final Pattern SEGUIMIENTO = Pattern.compile("^/pedidos/[^/]+(/cancelacion|/pago)?$");
    /** {@code /api/v1/publico/pagos/notificaciones/{token}}: la empresa sale del token de la cuenta de pasarela. */
    private static final Pattern NOTIFICACION = Pattern.compile("^/api/v1/publico/pagos/notificaciones/([^/]+)$");
    /** Páginas de la pasarela simulada: son de la pasarela, no de una empresa. */
    private static final String PASARELA_SIMULADA = "/api/v1/publico/pagos/cobros-simulados/";
    /** {@code /api/v1/publico/mesa-ayuda/whatsapp/{token}}: la empresa sale del token del canal de atención. */
    private static final Pattern WEBHOOK_CANAL = Pattern.compile("^/api/v1/publico/mesa-ayuda/whatsapp/([^/]+)$");

    private final EstadoEmpresas estados;
    private final ObjectMapper mapper;
    private final AccesosSoporte soporte;
    private final DirectorioTiendas directorio;
    private final AccesoModulos modulos;
    private final DirectorioPagos pagos;
    private final DirectorioCanales canales;

    FiltroContextoEmpresa(EstadoEmpresas estados, ObjectMapper mapper, AccesosSoporte soporte,
                          DirectorioTiendas directorio, AccesoModulos modulos, DirectorioPagos pagos,
                          DirectorioCanales canales) {
        this.canales = canales;
        this.estados = estados;
        this.mapper = mapper;
        this.soporte = soporte;
        this.directorio = directorio;
        this.modulos = modulos;
        this.pagos = pagos;
    }

    /**
     * Notificaciones de las pasarelas: la empresa sale del token de la URL. Se procesan aunque la empresa esté
     * suspendida o vencida, para que sus cobros en curso lleguen a su estado final. Token desconocido: 404.
     */
    private void notificacion(HttpServletRequest req, HttpServletResponse res, FilterChain chain, String token)
            throws ServletException, IOException {
        Optional<UUID> empresa = pagos.resolver(token).map(DirectorioPagos.Destino::empresaId).filter(id -> {
            Optional<EstadoEmpresas.Vista> v = estados.de(id);
            return v.isPresent() && !v.get().esquemaFallido() && v.get().estado() != Empresa.Estado.ELIMINADA;
        });
        if (empresa.isPresent() && enMantenimiento(empresa.get())) {
            mantenimiento(res);
            return;
        }
        if (empresa.isEmpty()) {
            RespuestaProblema.escribir(res, mapper, HttpStatus.NOT_FOUND, "CUENTA_NO_ENCONTRADA",
                    "La dirección de notificación no corresponde a ninguna cuenta");
            return;
        }
        enEmpresa(req, res, chain, empresa.get());
    }

    /**
     * Webhooks de los canales de atención: la empresa sale del token de la URL. Exige empresa ACTIVA con su base sana
     * y el módulo MESA_AYUDA; si no, 404 CANAL_NO_ENCONTRADO y el mensaje no se registra.
     */
    private void webhookCanal(HttpServletRequest req, HttpServletResponse res, FilterChain chain, String token)
            throws ServletException, IOException {
        Optional<UUID> destino = canales.resolver(token).map(DirectorioCanales.Destino::empresaId);
        if (destino.isPresent() && enMantenimiento(destino.get())) {
            mantenimiento(res);
            return;
        }
        Optional<UUID> empresa = destino.filter(id -> {
            Optional<EstadoEmpresas.Vista> v = estados.de(id);
            return v.isPresent() && !v.get().esquemaFallido() && v.get().estado() == Empresa.Estado.ACTIVA
                    && modulos.tieneAcceso(id, Modulos.MESA_AYUDA);
        });
        if (empresa.isEmpty()) {
            RespuestaProblema.escribir(res, mapper, HttpStatus.NOT_FOUND, "CANAL_NO_ENCONTRADO",
                    "La dirección no corresponde a ningún canal activo");
            return;
        }
        enEmpresa(req, res, chain, empresa.get());
    }

    /**
     * Rutas públicas de la tienda web: la empresa sale de la dirección y nunca del token. Exige empresa ACTIVA con su
     * base sana, tienda publicada y módulo TIENDA_WEB; el seguimiento solo exige que la empresa sea operable. Si algo
     * falla responde 404 TIENDA_NO_DISPONIBLE, sin decir el motivo.
     */
    private void publica(HttpServletRequest req, HttpServletResponse res, FilterChain chain, String uri)
            throws ServletException, IOException {
        Matcher m = PUBLICA.matcher(uri);
        Optional<UUID> empresa = Optional.empty();
        if (m.matches()) {
            boolean seguimiento = m.group(2) != null && SEGUIMIENTO.matcher(m.group(2)).matches();
            Optional<DirectorioTiendas.Direccion> direccion = directorio.resolver(m.group(1));
            if (direccion.isPresent() && enMantenimiento(direccion.get().empresaId())) {
                mantenimiento(res);
                return;
            }
            empresa = direccion.filter(d -> {
                Optional<EstadoEmpresas.Vista> v = estados.de(d.empresaId());
                // Una empresa dada de baja cierra su tienda, incluido el seguimiento de pedidos.
                if (v.isEmpty() || !v.get().operable() || v.get().esquemaFallido()
                        || v.get().estado() == Empresa.Estado.DADA_DE_BAJA) return false;
                if (seguimiento) return true;
                return d.publicada() && v.get().estado() == Empresa.Estado.ACTIVA
                        && modulos.tieneAcceso(d.empresaId(), Modulos.TIENDA_WEB);
            }).map(DirectorioTiendas.Direccion::empresaId);
        }
        if (empresa.isEmpty()) {
            RespuestaProblema.escribir(res, mapper, HttpStatus.NOT_FOUND, "TIENDA_NO_DISPONIBLE",
                    "La tienda no existe o no está disponible");
            return;
        }
        enEmpresa(req, res, chain, empresa.get());
    }

    /** Sigue la cadena con la empresa fijada en el contexto y en el MDC de los logs. */
    private static void enEmpresa(HttpServletRequest req, HttpServletResponse res, FilterChain chain, UUID empresa)
            throws ServletException, IOException {
        ContextoEmpresa.establecer(empresa);
        MDC.put(MDC_EMPRESA, empresa.toString());
        try {
            chain.doFilter(req, res);
        } finally {
            ContextoEmpresa.limpiar();
            MDC.remove(MDC_EMPRESA);
        }
    }

    private boolean enMantenimiento(UUID empresaId) {
        return estados.de(empresaId).map(EstadoEmpresas.Vista::enMantenimiento).orElse(false);
    }

    private void mantenimiento(HttpServletResponse res) throws IOException {
        RespuestaProblema.escribir(res, mapper, HttpStatus.SERVICE_UNAVAILABLE, "EMPRESA_EN_MANTENIMIENTO",
                "La empresa está en mantenimiento; intente en unos minutos");
    }

    /** Escritura permitida a una empresa que no opera: exportar sus datos y, si aún no está de baja, darse de baja. */
    private static boolean escrituraPermitida(String uri, Empresa.Estado estado) {
        if (EXPORTACION.contains(uri)) return true;
        return BAJA.equals(uri) && estado != Empresa.Estado.DADA_DE_BAJA;
    }

    private static boolean rutaSinEmpresa(String uri) {
        return !uri.startsWith("/api/") || uri.startsWith("/api/v1/auth/") || uri.startsWith("/api/v1/plataforma/")
                || uri.startsWith("/api/v1/mis-empresas/")
                || uri.equals("/api/v1/registro") || uri.startsWith("/api/v1/registro/");
    }

    /** Las rutas públicas consultan aquí los módulos de la empresa: sin conexión libre responden igual que las demás. */
    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        try {
            filtrar(req, res, chain);
        } catch (RuntimeException e) {
            if (!EsperaBloqueos.sinConexionLibre(e) || res.isCommitted()) {
                throw e;
            }
            RespuestaProblema.escribir(res, mapper, HttpStatus.SERVICE_UNAVAILABLE, "EMPRESA_OCUPADA",
                    "Hay muchas operaciones en curso. Vuelva a intentarlo en unos segundos");
        }
    }

    private void filtrar(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String uri = req.getRequestURI();
        if (uri.startsWith(PASARELA_SIMULADA)) {
            chain.doFilter(req, res);
            return;
        }
        Matcher notificacion = NOTIFICACION.matcher(uri);
        if (notificacion.matches()) {
            notificacion(req, res, chain, notificacion.group(1));
            return;
        }
        Matcher webhook = WEBHOOK_CANAL.matcher(uri);
        if (webhook.matches()) {
            webhookCanal(req, res, chain, webhook.group(1));
            return;
        }
        if (uri.startsWith("/api/v1/publico/")) {
            publica(req, res, chain, uri);
            return;
        }
        if (rutaSinEmpresa(uri) || UsuarioActual.id().isEmpty()) {
            // Sin empresa (operadores, autenticación): el usuario, si lo hay, igual va al MDC de los logs.
            Optional<UUID> usuario = UsuarioActual.id();
            usuario.ifPresent(u -> MDC.put(MDC_USUARIO, u.toString()));
            try {
                chain.doFilter(req, res);
            } finally {
                if (usuario.isPresent()) MDC.remove(MDC_USUARIO);
            }
            return;
        }
        Optional<UUID> empresaId = UsuarioActual.empresaId();
        if (empresaId.isEmpty()) {
            RespuestaProblema.escribir(res, mapper, HttpStatus.FORBIDDEN, "EMPRESA_NO_SELECCIONADA",
                    "Seleccione una empresa antes de operar");
            return;
        }
        // Un token de soporte solo vale mientras su acceso siga abierto y para su empresa.
        Optional<UUID> acceso = UsuarioActual.accesoSoporte();
        Optional<AccesosSoporte.Estado> estadoAcceso = acceso.flatMap(soporte::estado);
        if (acceso.isPresent() && (estadoAcceso.isEmpty() || !estadoAcceso.get().abierto()
                || !estadoAcceso.get().empresaId().equals(empresaId.get()))) {
            RespuestaProblema.escribir(res, mapper, HttpStatus.UNAUTHORIZED, "ACCESO_SOPORTE_TERMINADO",
                    "El acceso de soporte venció, se cerró o fue revocado");
            return;
        }
        Optional<EstadoEmpresas.Vista> vista = estados.de(empresaId.get());
        if (vista.isEmpty() || !vista.get().operable()) {
            RespuestaProblema.escribir(res, mapper, HttpStatus.FORBIDDEN, "EMPRESA_NO_ACTIVA",
                    "La empresa no está activa");
            return;
        }
        if (vista.get().noDisponible()) {
            RespuestaProblema.escribir(res, mapper, HttpStatus.SERVICE_UNAVAILABLE, "EMPRESA_EN_MANTENIMIENTO",
                    "La base de datos de la empresa está en mantenimiento");
            return;
        }
        Empresa.Estado estado = vista.get().estado();
        if (estado != Empresa.Estado.ACTIVA && !LECTURA.contains(req.getMethod())
                && !escrituraPermitida(uri, estado)) {
            if (estado == Empresa.Estado.DADA_DE_BAJA) {
                RespuestaProblema.escribir(res, mapper, HttpStatus.FORBIDDEN, "EMPRESA_DADA_DE_BAJA",
                        "La empresa está dada de baja: solo se permite consultar y exportar sus datos");
                return;
            }
            boolean vencida = estado == Empresa.Estado.VENCIDA;
            RespuestaProblema.escribir(res, mapper, HttpStatus.FORBIDDEN,
                    vencida ? "SUSCRIPCION_VENCIDA" : "EMPRESA_SUSPENDIDA",
                    vencida ? "La suscripción de la empresa venció: solo se permite consultar"
                            : "La empresa está suspendida: solo se permite consultar");
            return;
        }
        if (acceso.isPresent() && AccesoSoporte.LECTURA.equals(estadoAcceso.get().modo())
                && !LECTURA.contains(req.getMethod())) {
            RespuestaProblema.escribir(res, mapper, HttpStatus.FORBIDDEN, "ACCESO_SOPORTE_LECTURA",
                    "El acceso de soporte es de solo lectura");
            soporte.registrar(acceso.get(), req.getMethod(), uri, HttpStatus.FORBIDDEN.value());
            return;
        }
        ContextoEmpresa.establecer(empresaId.get());
        MDC.put(MDC_EMPRESA, empresaId.get().toString());
        UsuarioActual.id().ifPresent(u -> MDC.put(MDC_USUARIO, u.toString()));
        acceso.ifPresent(a -> MDC.put(MDC_ACCESO, a.toString()));
        try {
            chain.doFilter(req, res);
        } finally {
            ContextoEmpresa.limpiar();
            MDC.remove(MDC_EMPRESA);
            MDC.remove(MDC_USUARIO);
            MDC.remove(MDC_ACCESO);
            acceso.ifPresent(a -> soporte.registrar(a, req.getMethod(), uri, res.getStatus()));
        }
    }
}
