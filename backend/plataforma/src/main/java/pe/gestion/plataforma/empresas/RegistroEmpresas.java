package pe.gestion.plataforma.empresas;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import pe.gestion.auth.AccesosApi;
import pe.gestion.auth.CuentasApi;
import pe.gestion.auth.RecuperacionApi;
import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.ConfiguracionPersistencia;
import pe.gestion.compartido.persistencia.TransaccionControl;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.red.DireccionIp;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.plataforma.control.Empresa;
import pe.gestion.plataforma.control.EmpresaModulo;
import pe.gestion.plataforma.control.Plan;
import pe.gestion.plataforma.control.Repositorios.EmpresaModuloRepositorio;
import pe.gestion.plataforma.control.Repositorios.EmpresaRepositorio;
import pe.gestion.plataforma.control.Repositorios.PlanRepositorio;
import pe.gestion.plataforma.control.Repositorios.RubroRepositorio;
import pe.gestion.plataforma.control.Repositorios.TrabajoRepositorio;
import pe.gestion.plataforma.control.TrabajoAprovisionamiento;

/** Registro de empresas: valida, contrata los módulos del plan y encola el aprovisionamiento. */
@Service
public class RegistroEmpresas {

    public static final String PLAN_PRUEBA = "PRUEBA";
    /** Parámetro global: empresas que se pueden registrar por el registro público en 24 horas. */
    public static final String REGISTROS_PUBLICOS_POR_DIA = "REGISTROS_PUBLICOS_POR_DIA";
    /** Parámetro global: registros públicos en 24 horas desde una misma IP (o red /64) y para un mismo correo. */
    public static final String REGISTROS_PUBLICOS_POR_FUENTE_DIA = "REGISTROS_PUBLICOS_POR_FUENTE_DIA";
    static final int PRIORIDAD_ALTA = 10;

    public record Solicitud(String ruc, String razonSocial, String rubro, String correoContacto, String telefono,
                            String adminCorreo, String adminNombre, String adminClave) {}

    /** Estados que ve quien consulta su registro: no muestran el estado de vida de la empresa. */
    public static final String EN_PROCESO = "EN_PROCESO";
    public static final String LISTA = "LISTA";
    public static final String FALLIDA = "FALLIDA";
    /** Mensaje fijo de un aprovisionamiento fallido: el error interno solo lo ven los operadores. */
    public static final String MENSAJE_FALLIDA =
            "No pudimos preparar la empresa. El equipo de la plataforma ya fue avisado.";
    /** Tiempo desde la activación durante el que el token del registro sigue sirviendo para consultar el estado. */
    static final Duration CONSULTA_TRAS_ACTIVACION = Duration.ofHours(24);

    /** Respuesta del registro público: {@code tokenEstado} se envía en {@code X-Token-Registro} para consultar. */
    public record RegistroAceptado(UUID empresaId, String estado, OffsetDateTime registradoEn, String tokenEstado) {}

    /** Estado del registro: {@code EN_PROCESO}, {@code LISTA} o {@code FALLIDA}, con un mensaje solo al fallar. */
    public record EstadoRegistro(UUID empresaId, String estado, OffsetDateTime registradoEn, String mensaje) {}

    private static final SecureRandom ALEATORIO = new SecureRandom();

    private final EmpresaRepositorio empresas;
    private final PlanRepositorio planes;
    private final RubroRepositorio rubros;
    private final EmpresaModuloRepositorio contrataciones;
    private final TrabajoRepositorio trabajos;
    private final CuentasApi cuentas;
    private final AccesosApi accesos;
    private final RecuperacionApi recuperacion;
    private final HistorialEmpresas historial;
    private final TransactionTemplate tx;
    private final Parametros parametros;

    RegistroEmpresas(EmpresaRepositorio empresas, PlanRepositorio planes, RubroRepositorio rubros,
                     EmpresaModuloRepositorio contrataciones, TrabajoRepositorio trabajos, CuentasApi cuentas,
                     AccesosApi accesos, RecuperacionApi recuperacion, HistorialEmpresas historial,
                     Parametros parametros,
                     @Qualifier(ConfiguracionPersistencia.TX_CONTROL) PlatformTransactionManager txControl) {
        this.recuperacion = recuperacion;
        this.historial = historial;
        this.parametros = parametros;
        this.tx = new TransactionTemplate(txControl);
        this.empresas = empresas;
        this.planes = planes;
        this.rubros = rubros;
        this.contrataciones = contrataciones;
        this.trabajos = trabajos;
        this.cuentas = cuentas;
        this.accesos = accesos;
    }

    static String tipoContribuyente(String ruc) {
        if (ruc == null || !ruc.matches("\\d{11}")) {
            throw ErrorNegocio.validacion("ruc", "El RUC debe tener exactamente 11 dígitos");
        }
        if (ruc.startsWith("10")) return "PERSONA_NATURAL";
        if (ruc.startsWith("20")) return "PERSONA_JURIDICA";
        throw ErrorNegocio.validacion("ruc", "El RUC debe empezar en 10 (persona natural) o 20 (persona jurídica)");
    }

    /** Empresa registrada por el equipo; {@code acceso} es nulo si su administrador ya tenía cuenta. */
    public record Registrada(UUID empresaId, AccesosApi.Entregado acceso) {}

    /**
     * Registra la empresa desde la plataforma, con el RUC verificado. El equipo no fija la clave del administrador: si
     * su correo no tiene cuenta, recibe un primer acceso, que se entrega cuando el registro ya está confirmado.
     */
    public Registrada registrar(Solicitud s, String planCodigo, boolean prioritaria, AccesosApi.Entrega entrega) {
        String tipo = tipoContribuyente(s.ruc());
        AccesosApi.Emitido[] acceso = new AccesosApi.Emitido[1];
        Empresa empresa = tx.execute(estado -> {
            Empresa nueva = registrarEnTransaccion(s, tipo, planCodigo, prioritaria, Empresa.ORIGEN_PLATAFORMA, true,
                    null, () -> {
                        AccesosApi.Administrador a = accesos.administrador(s.adminCorreo(), s.adminNombre(), entrega);
                        acceso[0] = a.acceso();
                        return a.usuarioId();
                    });
            if (acceso[0] != null) {
                historial.registrar(nueva.getId(), HistorialEmpresas.ACCESO,
                        HistorialEmpresas.detalle("entrega", entrega));
            }
            return nueva;
        });
        return new Registrada(empresa.getId(), accesos.entregar(acceso[0]));
    }

    /** Emite otro acceso para el administrador inicial y lo entrega; el anterior deja de servir. */
    public AccesosApi.Entregado renovarAcceso(UUID empresaId, AccesosApi.Entrega entrega) {
        AccesosApi.Emitido acceso = tx.execute(estado -> {
            AccesosApi.Emitido nuevo = accesos.renovar(administradorInicial(empresaId), entrega);
            anotarAcceso(nuevo);
            return nuevo;
        });
        return accesos.entregar(acceso);
    }

    private UUID administradorInicial(UUID empresaId) {
        Empresa e = empresas.findById(empresaId)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Empresa no encontrada"));
        if (e.getEstado() == Empresa.Estado.DADA_DE_BAJA || e.getEstado() == Empresa.Estado.ELIMINADA) {
            throw ErrorNegocio.conflicto("La empresa está dada de baja o eliminada");
        }
        return trabajos.findFirstByEmpresaIdOrderByCreadoEnDesc(empresaId)
                .map(TrabajoAprovisionamiento::getAdministrador)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("La empresa no tiene un administrador inicial"));
    }

    /** Envía al administrador inicial un enlace para crear otra contraseña, con el motivo de quien lo pide. */
    public RecuperacionApi.Enviado recuperarAdministrador(UUID empresaId, String motivo) {
        return recuperar(() -> administradorInicial(empresaId), motivo);
    }

    /** Envía a un operador activo un enlace para crear otra contraseña, con el motivo de quien lo pide. */
    public RecuperacionApi.Enviado recuperarOperador(UUID operadorId, String motivo) {
        return recuperar(() -> {
            cuentas.exigirOperadorActivo(operadorId);
            return operadorId;
        }, motivo);
    }

    private RecuperacionApi.Enviado recuperar(Supplier<UUID> cuenta, String motivo) {
        RecuperacionApi.Emitido enlace = tx.execute(estado -> {
            UUID usuarioId = cuenta.get();
            RecuperacionApi.Emitido nuevo = recuperacion.emitirPorOperador(usuarioId, UsuarioActual.requerido(),
                    motivo);
            for (UUID empresa : trabajos.empresasDe(usuarioId)) {
                historial.registrar(empresa, HistorialEmpresas.RECUPERACION,
                        HistorialEmpresas.detalle("motivo", motivo.strip()));
            }
            return nuevo;
        });
        return recuperacion.entregar(enlace);
    }

    /** Emite otro acceso para un operador y lo entrega; si además administra empresas, queda en su historial. */
    public AccesosApi.Entregado renovarAccesoOperador(UUID operadorId, AccesosApi.Entrega entrega) {
        AccesosApi.Emitido acceso = tx.execute(estado -> {
            AccesosApi.Emitido nuevo = cuentas.renovarAccesoOperador(operadorId, entrega);
            anotarAcceso(nuevo);
            return nuevo;
        });
        return accesos.entregar(acceso);
    }

    /** La cuenta es una sola: el acceso abre todas las empresas que administra, y cada una dice quién lo generó. */
    private void anotarAcceso(AccesosApi.Emitido acceso) {
        for (UUID empresa : trabajos.empresasDe(acceso.usuarioId())) {
            historial.registrar(empresa, HistorialEmpresas.ACCESO,
                    HistorialEmpresas.detalle("entrega", acceso.entrega()));
        }
    }

    /**
     * Registro público con el plan de prueba: el RUC queda sin verificar y la respuesta lleva el token para consultar
     * el estado. Respeta, en este orden, el tope de 24 horas por IP, el tope por correo del administrador y el tope
     * global. Los tres se cuentan con un bloqueo de transacción, así que registros en paralelo no los superan.
     *
     * @param ip dirección del cliente, ya resuelta a través de los proxies confiables
     */
    public RegistroAceptado registrarPublico(Solicitud s, String ip) {
        String tipo = tipoContribuyente(s.ruc());
        cuentas.comprobarClaveDeRegistro(s.adminCorreo(), s.adminClave());
        String token = tokenAleatorio();
        String huellaIp = huellaIp(ip);
        String huellaCorreo = huellaCorreo(s.adminCorreo());
        Empresa e = tx.execute(estado -> {
            exigirCupoPublico(huellaIp, huellaCorreo);
            Empresa nueva = registrarEnTransaccion(s, tipo, PLAN_PRUEBA, false, Empresa.ORIGEN_REGISTRO, false,
                    huella(token),
                    () -> cuentas.obtenerOCrear(s.adminCorreo(), s.adminNombre(), s.adminClave(), true));
            nueva.setHuellasRegistro(huellaIp, huellaCorreo);
            return nueva;
        });
        return new RegistroAceptado(e.getId(), EN_PROCESO, e.getCreadoEn(), token);
    }

    /** Huella de la clave de límite de la IP: la IPv4 completa o el prefijo /64 de una IPv6. */
    static String huellaIp(String ip) {
        return huella(DireccionIp.clave(ip == null ? "" : ip.strip()));
    }

    /** Huella del correo sin espacios al inicio ni al final y en minúsculas. */
    static String huellaCorreo(String correo) {
        return huella(correo == null ? "" : correo.strip().toLowerCase(Locale.ROOT));
    }

    private void exigirCupoPublico(String huellaIp, String huellaCorreo) {
        empresas.bloquearRegistrosPublicos();
        OffsetDateTime ahora = OffsetDateTime.now();
        OffsetDateTime desde = ahora.minusHours(24);
        // Las huellas solo sirven para el tope de 24 horas: se borran apenas dejan de contar.
        empresas.borrarHuellasDeRegistroHasta(desde);
        int porFuente = parametros.entero(REGISTROS_PUBLICOS_POR_FUENTE_DIA, null, 3);
        if (empresas.registrosPublicosDeIpDesde(huellaIp, desde) >= porFuente) {
            throw demasiados(ahora, empresas.primerRegistroPublicoDeIpDesde(huellaIp, desde));
        }
        if (empresas.registrosPublicosDeCorreoDesde(huellaCorreo, desde) >= porFuente) {
            throw demasiados(ahora, empresas.primerRegistroPublicoDeCorreoDesde(huellaCorreo, desde));
        }
        int tope = parametros.entero(REGISTROS_PUBLICOS_POR_DIA, null, 50);
        if (empresas.registrosPublicosDesde(desde) >= tope) {
            throw demasiados(ahora, empresas.primerRegistroPublicoDesde(desde));
        }
    }

    /** El mismo 429 para los tres topes: no revela cuál se alcanzó ni si un correo ya se usó. */
    private static ErrorNegocio demasiados(OffsetDateTime ahora, OffsetDateTime primero) {
        long segundos = primero == null ? 60
                : Math.max(1, Duration.between(ahora, primero.plusHours(24)).toSeconds() + 1);
        return new ErrorNegocio(HttpStatus.TOO_MANY_REQUESTS, "DEMASIADOS_REGISTROS",
                "Se alcanzó el máximo de registros de empresas por día; intente más tarde")
                .con(ErrorNegocio.REINTENTAR_EN, segundos);
    }

    private Empresa registrarEnTransaccion(Solicitud s, String tipo, String planCodigo, boolean prioritaria,
                                           String origen, boolean rucVerificado, String hashTokenRegistro,
                                           Supplier<UUID> cuentaAdministrador) {
        // Solo un RUC verificado reserva el RUC: uno sin verificar no impide que el dueño legítimo se registre.
        if (empresas.existsByRucAndRucVerificadoTrueAndEstadoNot(s.ruc(), Empresa.Estado.ELIMINADA)) {
            throw ErrorNegocio.conflicto("Ya existe una empresa registrada con ese RUC");
        }
        if (s.rubro() == null || !rubros.existsById(s.rubro())) {
            throw ErrorNegocio.validacion("rubro", "Rubro no válido: " + s.rubro());
        }
        Plan plan = planes.findByCodigo(planCodigo).filter(Plan::isActivo)
                .orElseThrow(() -> ErrorNegocio.validacion("plan", "Plan no válido: " + planCodigo));

        UUID administrador = cuentaAdministrador.get();
        Empresa nueva = new Empresa(s.ruc(), s.razonSocial(), tipo, s.rubro(), s.correoContacto(), s.telefono(),
                plan.getId(), prioritaria);
        nueva.setOrigen(origen);
        nueva.setRucVerificado(rucVerificado);
        nueva.setHashTokenRegistro(hashTokenRegistro);
        Empresa empresa = empresas.save(nueva);
        for (String modulo : plan.getModulos()) {
            contrataciones.save(new EmpresaModulo(empresa.getId(), modulo, EmpresaModulo.ORIGEN_PLAN, Fechas.hoy(), null));
        }
        int prioridad = (!plan.isEsPrueba() || prioritaria) ? PRIORIDAD_ALTA : 0;
        trabajos.save(new TrabajoAprovisionamiento(empresa.getId(), prioridad, administrador));
        historial.registrar(empresa.getId(), HistorialEmpresas.REGISTRO, HistorialEmpresas.detalle(
                "plan", plan.getCodigo(), "rubro", s.rubro(), "prioritaria", prioritaria));
        return empresa;
    }

    /**
     * Estado del registro para quien tiene su token. Responde el mismo 404 si la empresa no existe, si el token falta o
     * no corresponde, si la empresa está ELIMINADA o si pasaron más de 24 horas desde que quedó activa.
     */
    @TransaccionControl(readOnly = true)
    public EstadoRegistro estado(UUID empresaId, String tokenEstado) {
        Empresa e = empresas.findById(empresaId)
                .filter(x -> tokenCorresponde(x, tokenEstado))
                .orElseThrow(RegistroEmpresas::registroNoEncontrado);
        if (e.getEstado() == Empresa.Estado.ELIMINADA) {
            throw registroNoEncontrado();
        }
        if (e.getActivadaEn() != null) {
            if (e.getActivadaEn().plus(CONSULTA_TRAS_ACTIVACION).isBefore(OffsetDateTime.now())) {
                throw registroNoEncontrado();
            }
            return new EstadoRegistro(e.getId(), LISTA, e.getCreadoEn(), null);
        }
        return switch (e.getEstado()) {
            case PENDIENTE -> new EstadoRegistro(e.getId(), EN_PROCESO, e.getCreadoEn(), null);
            case ERROR_APROVISIONAMIENTO -> new EstadoRegistro(e.getId(), FALLIDA, e.getCreadoEn(), MENSAJE_FALLIDA);
            // Sin activación no hay otro estado propio de un registro en curso.
            default -> throw registroNoEncontrado();
        };
    }

    private static ErrorNegocio registroNoEncontrado() {
        return new ErrorNegocio(HttpStatus.NOT_FOUND, "REGISTRO_NO_ENCONTRADO", "Registro no encontrado");
    }

    /** Compara las huellas en tiempo constante; una empresa sin huella (registrada por la plataforma) no coincide. */
    static boolean tokenCorresponde(Empresa e, String token) {
        if (token == null || token.isBlank() || e.getHashTokenRegistro() == null) {
            return false;
        }
        return MessageDigest.isEqual(huella(token).getBytes(StandardCharsets.US_ASCII),
                e.getHashTokenRegistro().getBytes(StandardCharsets.US_ASCII));
    }

    /** Token aleatorio de 32 bytes en base64url, igual que los tokens de {@code auth}. */
    static String tokenAleatorio() {
        byte[] bytes = new byte[32];
        ALEATORIO.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** SHA-256 en hexadecimal; solo se guarda la huella, nunca el token. */
    static String huella(String token) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
