package pe.gestion.almacenes.servicio;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.almacenes.AlmacenesApi;
import pe.gestion.almacenes.datos.Almacen;
import pe.gestion.almacenes.datos.NivelUbicacion;
import pe.gestion.almacenes.datos.RepositoriosAlmacenes.AlmacenRepositorio;
import pe.gestion.almacenes.datos.RepositoriosAlmacenes.NivelUbicacionRepositorio;
import pe.gestion.almacenes.datos.RepositoriosAlmacenes.UbicacionRepositorio;
import pe.gestion.almacenes.datos.Ubicacion;
import pe.gestion.compartido.api.InicializadorEmpresa;
import pe.gestion.compartido.api.InventarioConsulta;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.api.SedeDesactivada;
import pe.gestion.compartido.api.VerificadorLimites;
import pe.gestion.compartido.error.ErrorNegocio;

/** Almacenes, niveles de ubicación y ubicaciones jerárquicas. */
@Service
public class AlmacenesServicio implements AlmacenesApi, InicializadorEmpresa {

    public static final Set<String> TIPOS = Set.of(TIENDA, "PRINCIPAL", "SECUNDARIO");

    public record AlmacenVista(UUID id, String codigo, String nombre, String tipo, UUID sedeId, String direccion,
                               boolean activo, Medidas medidas) {
        static AlmacenVista de(Almacen a) {
            return new AlmacenVista(a.getId(), a.getCodigo(), a.getNombre(), a.getTipo(), a.getSedeId(),
                    a.getDireccion(), a.isActivo(), medidasDe(a));
        }
    }

    /** Elemento del plano a guardar: la ubicación y su espacio (nulo = sin datos espaciales). */
    public record ElementoPlano(UUID id, Espacio espacio) {}

    /** Máximo de ubicaciones que se guardan en una sola operación del plano. */
    public static final int MAXIMO_PLANO = 500;
    static final BigDecimal LIMITE_POSICION = new BigDecimal("1000");
    static final BigDecimal LIMITE_MEDIDA = new BigDecimal("1000");
    static final BigDecimal GIRO_COMPLETO = new BigDecimal("360");

    public record NivelVista(int nivel, String nombre) {}

    public record UbicacionVista(UUID id, UUID almacenId, UUID padreId, int nivel, String nivelNombre, String codigo,
                                 String nombre, String codigoCompleto, String ruta, Espacio espacio, boolean activo) {}

    private final AlmacenRepositorio almacenes;
    private final NivelUbicacionRepositorio niveles;
    private final UbicacionRepositorio ubicaciones;
    private final SedeConsulta sedes;
    private final VerificadorLimites limites;
    // Inventario depende de almacenes: se resuelve al usarlo para no formar un ciclo de beans.
    private final ObjectProvider<InventarioConsulta> inventario;

    AlmacenesServicio(AlmacenRepositorio almacenes, NivelUbicacionRepositorio niveles, UbicacionRepositorio ubicaciones,
                      SedeConsulta sedes, VerificadorLimites limites, ObjectProvider<InventarioConsulta> inventario) {
        this.inventario = inventario;
        this.almacenes = almacenes;
        this.niveles = niveles;
        this.ubicaciones = ubicaciones;
        this.sedes = sedes;
        this.limites = limites;
    }

    // ---------- Almacenes ----------

    private Almacen almacenEntidad(UUID id) {
        return almacenes.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Almacén no encontrado"));
    }

    /**
     * Almacén cuya fila se va a cambiar, bloqueado desde la primera lectura: la sede que se revisa es la vigente y no se
     * deshace una mudanza simultánea.
     */
    private Almacen almacenPorCambiar(UUID id) {
        Almacen a = almacenes.bloquear(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Almacén no encontrado"));
        sedes.resolver(a.getSedeId());
        return a;
    }

    /** Sede vigente del almacén, sin cargarlo ni bloquearlo; 404 si no existe. */
    private UUID sedeActual(UUID id) {
        return almacenes.sedeDe(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Almacén no encontrado"));
    }

    /** Almacén que el usuario puede consultar: uno de otra sede responde 404, igual que uno inexistente. */
    private Almacen almacenVisible(UUID id) {
        return almacenes.findById(id).filter(a -> sedes.tieneAcceso(a.getSedeId()))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Almacén no encontrado"));
    }

    private static void validarTipo(String tipo) {
        if (!TIPOS.contains(tipo)) {
            throw ErrorNegocio.validacion("tipo", "Tipo de almacén no válido; use uno de " + TIPOS);
        }
    }

    private void validarTiendaUnica(Almacen a) {
        if (TIENDA.equals(a.getTipo()) && a.isActivo()) {
            almacenes.tiendaDeSede(a.getSedeId()).filter(t -> !t.getId().equals(a.getId())).ifPresent(t -> {
                throw ErrorNegocio.conflicto("La sede ya tiene el almacén de tienda activo " + t.getCodigo())
                        .con("almacenTienda", t.getCodigo());
            });
        }
    }

    @Transactional(readOnly = true)
    public List<AlmacenVista> listar(UUID sedeId) {
        List<Almacen> lista = sedes.paraConsulta(sedeId)
                .map(almacenes::findBySedeIdInOrderByCodigoAsc)
                .orElseGet(almacenes::findAllByOrderByCodigoAsc);
        return lista.stream().map(AlmacenVista::de).toList();
    }

    @Transactional(readOnly = true)
    public AlmacenVista consultar(UUID id) {
        return AlmacenVista.de(almacenVisible(id));
    }

    @Transactional
    public AlmacenVista crear(String codigo, String nombre, String tipo, UUID sedeId, String direccion) {
        validarTipo(tipo);
        if (almacenes.existsByCodigo(codigo)) {
            throw ErrorNegocio.conflicto("Ya existe un almacén con el código " + codigo);
        }
        limites.verificar(VerificadorLimites.ALMACENES, () -> almacenes.count());
        // La sede queda fijada hasta el final: no se cierra mientras se crea el almacén en ella.
        Almacen a = new Almacen(codigo, nombre, tipo, sedes.fijarParaEscribir(sedeId), direccion);
        validarTiendaUnica(a);
        return AlmacenVista.de(almacenes.saveAndFlush(a));
    }

    @Transactional
    public AlmacenVista actualizar(UUID id, String nombre, String tipo, UUID sedeId, String direccion) {
        // Orden de bloqueo: primero la sede de destino, luego el almacén (cuadrar-stock-al-revertir-y-mudar, D4). El
        // acceso a la sede actual se revisa antes de fijar nada, para que un almacén ajeno siga dando 403.
        sedes.resolver(sedeActual(id));
        validarTipo(tipo);
        UUID destino = sedeId == null ? null : sedes.fijarParaEscribir(sedeId);
        Almacen a = almacenPorCambiar(id);
        a.setNombre(nombre);
        a.setTipo(tipo);
        UUID nuevaSede = destino == null ? a.getSedeId() : destino;
        if (!nuevaSede.equals(a.getSedeId())) {
            InventarioConsulta inv = inventario.getIfAvailable();
            if (inv != null && inv.stockEnAlmacen(a.getId())) {
                throw ErrorNegocio.conflicto("El almacén " + a.getCodigo()
                        + " tiene stock: traslade primero la mercadería antes de cambiarlo de sede");
            }
            if (inv != null && inv.trasladosEnCaminoDesde(a.getId()) > 0) {
                throw ErrorNegocio.conflicto("El almacén " + a.getCodigo() + " tiene un traslado en camino que salió"
                        + " de él: primero reciba o anule el traslado antes de cambiarlo de sede");
            }
        }
        a.setSedeId(nuevaSede);
        a.setDireccion(direccion);
        validarTiendaUnica(a);
        return AlmacenVista.de(almacenes.saveAndFlush(a));
    }

    @Transactional
    public AlmacenVista cambiarEstado(UUID id, boolean activo) {
        UUID sede = sedes.resolver(sedeActual(id));
        if (activo) {
            // No se reactiva un almacén en una sede cerrada (409 SEDE_INACTIVA): la sede se fija antes que el almacén.
            sedes.fijarParaEscribir(sede);
        }
        Almacen a = almacenPorCambiar(id);
        if (activo && !a.isActivo() && !a.getSedeId().equals(sede)) {
            throw new ErrorNegocio(org.springframework.http.HttpStatus.CONFLICT, "ALMACEN_CAMBIO",
                    "El almacén cambió de sede mientras se reactivaba; vuelva a intentarlo");
        }
        a.setActivo(activo);
        validarTiendaUnica(a);
        return AlmacenVista.de(almacenes.saveAndFlush(a));
    }

    // ---------- Niveles ----------

    @Transactional(readOnly = true)
    public List<NivelVista> niveles() {
        return niveles.findAllByOrderByNivelAsc().stream().map(n -> new NivelVista(n.getNivel(), n.getNombre())).toList();
    }

    /** Redefine la jerarquía de niveles (el primero es el más alto). */
    @Transactional
    public List<NivelVista> definirNiveles(List<String> nombres) {
        if (!sedes.accesoTotal()) {
            throw ErrorNegocio.accesoDenegado("SEDE_NO_PERMITIDA",
                    "Los niveles son de toda la empresa: los cambia quien tiene acceso a todas las sedes");
        }
        if (nombres == null || nombres.isEmpty() || nombres.stream().anyMatch(n -> n == null || n.isBlank())) {
            throw ErrorNegocio.validacion("niveles", "Indique al menos un nivel con nombre");
        }
        Integer usado = ubicaciones.nivelMaximoUsado();
        if (usado != null && nombres.size() < usado) {
            throw ErrorNegocio.conflicto("Existen ubicaciones en el nivel " + usado + "; no se puede reducir la jerarquía a "
                    + nombres.size() + " niveles");
        }
        niveles.deleteAllInBatch();
        List<NivelUbicacion> nuevos = new ArrayList<>();
        for (int i = 0; i < nombres.size(); i++) {
            nuevos.add(new NivelUbicacion(i + 1, nombres.get(i).trim()));
        }
        niveles.saveAll(nuevos);
        return niveles();
    }

    // ---------- Ubicaciones ----------

    @Transactional
    public UbicacionVista crearUbicacion(UUID almacenId, UUID padreId, Integer nivel, String codigo, String nombre,
                                        Espacio espacio) {
        Almacen almacen = almacenEntidad(almacenId);
        sedes.resolverParaEscribir(almacen.getSedeId());
        exigirActivo(almacen);
        validarEspacio("espacio", espacio);
        Map<Integer, String> nombresNivel = nombresNivel();
        Ubicacion padre = null;
        int nivelCalculado = 1;
        if (padreId != null) {
            padre = ubicaciones.findById(padreId).filter(u -> u.getAlmacenId().equals(almacenId))
                    .orElseThrow(() -> ErrorNegocio.validacion("padreId", "La ubicación padre no pertenece al almacén"));
            nivelCalculado = padre.getNivel() + 1;
        }
        if (!nombresNivel.containsKey(nivelCalculado)) {
            throw ErrorNegocio.regla("NIVEL_UBICACION_INVALIDO",
                    "La jerarquía solo tiene " + nombresNivel.size() + " niveles");
        }
        if (nivel != null && nivel != nivelCalculado) {
            String esperado = nombresNivel.getOrDefault(nivel, "nivel " + nivel);
            String mensaje = nivel == 1
                    ? "Un(a) " + esperado + " no puede estar dentro de otra ubicación"
                    : "Un(a) " + esperado + " debe crearse dentro de un(a) " + nombresNivel.getOrDefault(nivel - 1, "nivel " + (nivel - 1));
            throw ErrorNegocio.regla("NIVEL_UBICACION_INVALIDO", mensaje)
                    .con("nivelEsperado", nivelCalculado);
        }
        String completo = padre == null ? codigo : padre.getCodigoCompleto() + "-" + codigo;
        if (ubicaciones.existsByAlmacenIdAndCodigoCompleto(almacenId, completo)) {
            throw ErrorNegocio.conflicto("Ya existe la ubicación " + completo + " en el almacén");
        }
        Ubicacion u = new Ubicacion(almacenId, padreId, nivelCalculado, codigo, nombre, completo);
        aplicarEspacio(u, espacio);
        ubicaciones.saveAndFlush(u);
        return vista(u, nombresNivel);
    }

    /**
     * Cambia el nombre y el espacio de una ubicación. El código, el nivel y el padre no cambian (el stock y el kardex
     * dependen de ellos): si la solicitud trae uno distinto del actual, responde 400 en ese campo.
     */
    @Transactional
    public UbicacionVista editarUbicacion(UUID almacenId, UUID id, String nombre, Espacio espacio, UUID padreId,
                                          String codigo, Integer nivel) {
        Almacen almacen = almacenEntidad(almacenId);
        // La sede primero, para no revelar qué ubicaciones existen en un almacén sin acceso.
        sedes.resolverParaEscribir(almacen.getSedeId());
        Ubicacion u = ubicaciones.findById(id).filter(x -> x.getAlmacenId().equals(almacenId))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Ubicación no encontrada"));
        exigirActivo(almacen);
        if (padreId != null && !padreId.equals(u.getPadreId())) {
            throw ErrorNegocio.validacion("padreId",
                    "La ubicación padre no se puede cambiar: cree otra ubicación y transfiera la mercadería");
        }
        if (codigo != null && !codigo.equals(u.getCodigo())) {
            throw ErrorNegocio.validacion("codigo", "El código de una ubicación no se puede cambiar");
        }
        if (nivel != null && nivel != u.getNivel()) {
            throw ErrorNegocio.validacion("nivel", "El nivel de una ubicación no se puede cambiar");
        }
        validarEspacio("espacio", espacio);
        u.setNombre(nombre);
        aplicarEspacio(u, espacio);
        ubicaciones.saveAndFlush(u);
        return vista(u, nombresNivel());
    }

    /**
     * Guarda la posición, las medidas y el giro de varias ubicaciones del almacén en una sola operación: valida todo
     * antes de cambiar nada, así que se aplica completa o no se aplica.
     */
    @Transactional
    public List<UbicacionVista> guardarPlano(UUID almacenId, List<ElementoPlano> elementos) {
        Almacen almacen = almacenEntidad(almacenId);
        sedes.resolverParaEscribir(almacen.getSedeId());
        exigirActivo(almacen);
        if (elementos == null) {
            throw ErrorNegocio.validacion("ubicaciones", "Indique las ubicaciones del plano");
        }
        if (elementos.size() > MAXIMO_PLANO) {
            throw ErrorNegocio.validacion("ubicaciones",
                    "Se guardan hasta " + MAXIMO_PLANO + " ubicaciones por operación");
        }
        Set<UUID> vistos = new java.util.HashSet<>();
        for (int i = 0; i < elementos.size(); i++) {
            ElementoPlano e = elementos.get(i);
            if (e == null || e.id() == null) {
                throw ErrorNegocio.validacion("ubicaciones[" + i + "].id", "Indique la ubicación");
            }
            if (!vistos.add(e.id())) {
                throw ErrorNegocio.validacion("ubicaciones[" + i + "].id", "La ubicación está repetida");
            }
        }
        Map<UUID, Ubicacion> porId = ubicaciones.findAllById(vistos).stream()
                .filter(u -> u.getAlmacenId().equals(almacenId))
                .collect(Collectors.toMap(Ubicacion::getId, Function.identity()));
        for (int i = 0; i < elementos.size(); i++) {
            ElementoPlano e = elementos.get(i);
            if (!porId.containsKey(e.id())) {
                throw ErrorNegocio.validacion("ubicaciones[" + i + "].id", "La ubicación no pertenece al almacén");
            }
            validarEspacio("ubicaciones[" + i + "].espacio", e.espacio());
        }
        Map<Integer, String> nombresNivel = nombresNivel();
        List<UbicacionVista> r = new ArrayList<>();
        for (ElementoPlano e : elementos) {
            Ubicacion u = porId.get(e.id());
            aplicarEspacio(u, e.espacio());
            r.add(vista(u, nombresNivel));
        }
        ubicaciones.flush();
        return r;
    }

    /** Registra las medidas del almacén: las tres son obligatorias (se quitan con {@link #quitarMedidas}). */
    @Transactional
    public AlmacenVista definirMedidas(UUID almacenId, BigDecimal ancho, BigDecimal alto, BigDecimal profundidad) {
        Almacen a = almacenPorCambiar(almacenId);
        sedes.resolverParaEscribir(a.getSedeId());
        exigirActivo(a);
        String[] campos = {"ancho", "alto", "profundidad"};
        BigDecimal[] valores = {ancho, alto, profundidad};
        for (int i = 0; i < campos.length; i++) {
            if (valores[i] == null) {
                throw ErrorNegocio.validacion(campos[i], "Indique el ancho, el alto y la profundidad juntos");
            }
            medida(campos[i], valores[i]);
        }
        a.medidas(ancho, alto, profundidad);
        return AlmacenVista.de(almacenes.saveAndFlush(a));
    }

    /** Quita las medidas del almacén. */
    @Transactional
    public AlmacenVista quitarMedidas(UUID almacenId) {
        Almacen a = almacenPorCambiar(almacenId);
        sedes.resolverParaEscribir(a.getSedeId());
        exigirActivo(a);
        a.medidas(null, null, null);
        return AlmacenVista.de(almacenes.saveAndFlush(a));
    }

    private static void exigirActivo(Almacen a) {
        if (!a.isActivo()) {
            throw ErrorNegocio.regla("ALMACEN_INACTIVO", "El almacén está desactivado");
        }
    }

    private static Medidas medidasDe(Almacen a) {
        return a.getAncho() == null && a.getAlto() == null && a.getProfundidad() == null ? null
                : new Medidas(a.getAncho(), a.getAlto(), a.getProfundidad());
    }

    private static void aplicarEspacio(Ubicacion u, Espacio e) {
        if (e == null) {
            u.espacio(null, null, null, null, null, null, BigDecimal.ZERO);
        } else {
            u.espacio(e.x(), e.y(), e.z(), e.ancho(), e.alto(), e.profundidad(), e.giro());
        }
    }

    /**
     * Valida el espacio de una ubicación antes de operar con sus números: posición entre −1000 y 1000, medidas
     * mayores que cero y hasta 1000 (ambas con hasta 3 decimales), giro de 0 a menos de 360 con hasta un decimal, y
     * posición y medidas completas o vacías. El rango se compara antes que la escala, sin aritmética, para que un
     * número con un exponente enorme no cueste nada.
     */
    static void validarEspacio(String prefijo, Espacio e) {
        if (e == null) {
            return;
        }
        String p = prefijo + ".";
        completos(p, new String[] {"x", "y", "z"}, e.x(), e.y(), e.z());
        completos(p, new String[] {"ancho", "alto", "profundidad"}, e.ancho(), e.alto(), e.profundidad());
        if (e.x() != null) {
            posicion(p + "x", e.x());
            posicion(p + "y", e.y());
            posicion(p + "z", e.z());
        }
        if (e.ancho() != null) {
            medida(p + "ancho", e.ancho());
            medida(p + "alto", e.alto());
            medida(p + "profundidad", e.profundidad());
        }
        BigDecimal g = e.giro();
        if (g != null && (g.signum() < 0 || g.compareTo(GIRO_COMPLETO) >= 0 || escala(g) > 1)) {
            throw ErrorNegocio.validacion(p + "giro", "El giro va de 0 a menos de 360 grados, con hasta un decimal");
        }
    }

    private static void completos(String prefijo, String[] campos, BigDecimal... valores) {
        boolean alguno = false;
        for (BigDecimal v : valores) {
            alguno |= v != null;
        }
        if (!alguno) {
            return;
        }
        for (int i = 0; i < valores.length; i++) {
            if (valores[i] == null) {
                throw ErrorNegocio.validacion(prefijo + campos[i], "Indique " + String.join(", ", campos)
                        + " juntos, o ninguno");
            }
        }
    }

    private static void posicion(String campo, BigDecimal v) {
        if (v.abs().compareTo(LIMITE_POSICION) > 0 || escala(v) > 3) {
            throw ErrorNegocio.validacion(campo, "La posición va de -1000 a 1000 metros, con hasta 3 decimales");
        }
    }

    private static void medida(String campo, BigDecimal v) {
        if (v.signum() <= 0 || v.compareTo(LIMITE_MEDIDA) > 0 || escala(v) > 3) {
            throw ErrorNegocio.validacion(campo,
                    "La medida debe ser mayor que cero y de hasta 1000 metros, con hasta 3 decimales");
        }
    }

    /** Decimales significativos; se llama después de acotar el rango, así que el valor ya es pequeño. */
    private static int escala(BigDecimal v) {
        return v.scale() <= 0 ? 0 : v.stripTrailingZeros().scale();
    }

    @Transactional(readOnly = true)
    public List<UbicacionVista> ubicacionesDe(UUID almacenId) {
        almacenVisible(almacenId);
        Map<Integer, String> nombresNivel = nombresNivel();
        return ubicaciones.findByAlmacenIdOrderByCodigoCompletoAsc(almacenId).stream()
                .map(u -> vista(u, nombresNivel)).toList();
    }

    @Transactional(readOnly = true)
    public UbicacionVista ubicacion(UUID almacenId, UUID id) {
        almacenVisible(almacenId);
        Ubicacion u = ubicaciones.findById(id).filter(x -> x.getAlmacenId().equals(almacenId))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Ubicación no encontrada"));
        return vista(u, nombresNivel());
    }

    @Transactional
    public UbicacionVista cambiarEstadoUbicacion(UUID almacenId, UUID id, boolean activo) {
        Almacen almacen = almacenEntidad(almacenId);
        if (activo) {
            sedes.resolverParaEscribir(almacen.getSedeId());
        } else if (!sedes.tieneAcceso(almacen.getSedeId())) {
            // Desactivar se permite aunque la sede esté cerrada, pero no en una sede sin acceso.
            throw ErrorNegocio.accesoDenegado("SEDE_NO_PERMITIDA", "No tiene acceso a la sede del almacén");
        }
        Ubicacion u = ubicaciones.findById(id).filter(x -> x.getAlmacenId().equals(almacenId))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Ubicación no encontrada"));
        u.setActivo(activo);
        return vista(u, nombresNivel());
    }

    private Map<Integer, String> nombresNivel() {
        return niveles.findAllByOrderByNivelAsc().stream()
                .collect(Collectors.toMap(NivelUbicacion::getNivel, NivelUbicacion::getNombre));
    }

    private String ruta(Ubicacion u) {
        List<String> partes = new ArrayList<>();
        Ubicacion actual = u;
        int guarda = 0;
        while (actual != null && guarda++ < 20) {
            partes.addFirst(actual.getNombre());
            actual = actual.getPadreId() == null ? null : ubicaciones.findById(actual.getPadreId()).orElse(null);
        }
        return String.join(", ", partes);
    }

    private UbicacionVista vista(Ubicacion u, Map<Integer, String> nombresNivel) {
        Espacio e = espacioDe(u);
        return new UbicacionVista(u.getId(), u.getAlmacenId(), u.getPadreId(), u.getNivel(),
                nombresNivel.get(u.getNivel()), u.getCodigo(), u.getNombre(), u.getCodigoCompleto(), ruta(u), e,
                u.isActivo());
    }

    private static Espacio espacioDe(Ubicacion u) {
        boolean giro = u.getGiro() != null && u.getGiro().signum() != 0;
        return u.getPosX() == null && u.getAncho() == null && u.getPosY() == null && u.getPosZ() == null
                && u.getAlto() == null && u.getProfundidad() == null && !giro ? null
                : new Espacio(u.getPosX(), u.getPosY(), u.getPosZ(), u.getAncho(), u.getAlto(), u.getProfundidad(),
                        u.getGiro());
    }

    // ---------- Plano ----------

    /** Posición y giro absolutos de una ubicación (desde la esquina del almacén). */
    private record Absoluto(double x, double y, double z, BigDecimal giro) {}

    @Override
    @Transactional(readOnly = true)
    public Optional<PlanoBase> plano(UUID almacenId) {
        Optional<Almacen> encontrado = almacenes.findById(almacenId).filter(a -> sedes.tieneAcceso(a.getSedeId()));
        if (encontrado.isEmpty()) {
            return Optional.empty();
        }
        Almacen a = encontrado.get();
        List<Ubicacion> todas = ubicaciones.findByAlmacenIdOrderByCodigoCompletoAsc(almacenId);
        Map<UUID, Ubicacion> porId = todas.stream().collect(Collectors.toMap(Ubicacion::getId, Function.identity()));
        Map<UUID, Optional<Absoluto>> absolutos = new HashMap<>();
        Map<UUID, String> rutas = new HashMap<>();
        List<UbicacionPlano> lista = todas.stream().map(u -> {
            Optional<Absoluto> abs = absoluto(u, porId, absolutos, 0);
            return new UbicacionPlano(u.getId(), u.getPadreId(), u.getNivel(), u.getCodigo(), u.getNombre(),
                    u.getCodigoCompleto(), rutaEnMemoria(u, porId, rutas, 0), u.isActivo(), espacioDe(u),
                    abs.map(p -> new Punto(redondear(p.x()), redondear(p.y()), redondear(p.z()))).orElse(null),
                    abs.map(Absoluto::giro).orElse(null));
        }).toList();
        List<NivelInfo> niveles = this.niveles.findAllByOrderByNivelAsc().stream()
                .map(n -> new NivelInfo(n.getNivel(), n.getNombre())).toList();
        return Optional.of(new PlanoBase(info(a), medidasDe(a), niveles, lista));
    }

    private static boolean posicionCompleta(Ubicacion u) {
        return u.getPosX() != null && u.getPosY() != null && u.getPosZ() != null;
    }

    /**
     * Posición absoluta: la del padre más la relativa girada por el giro absoluto del padre (θ), en un sistema diestro
     * con y hacia arriba: x' = x·cos θ + z·sin θ, z' = −x·sin θ + z·cos θ. El giro absoluto es la suma de giros,
     * módulo 360. Vacío si la ubicación o un antecesor no tiene posición completa.
     */
    private static Optional<Absoluto> absoluto(Ubicacion u, Map<UUID, Ubicacion> porId,
                                               Map<UUID, Optional<Absoluto>> memo, int profundidad) {
        Optional<Absoluto> conocido = memo.get(u.getId());
        if (conocido != null) {
            return conocido;
        }
        Optional<Absoluto> r;
        Ubicacion padre = u.getPadreId() == null ? null : porId.get(u.getPadreId());
        if (!posicionCompleta(u) || profundidad > 50 || (u.getPadreId() != null && padre == null)) {
            r = Optional.empty();
        } else if (padre == null) {
            r = Optional.of(new Absoluto(u.getPosX().doubleValue(), u.getPosY().doubleValue(),
                    u.getPosZ().doubleValue(), giro(u)));
        } else {
            r = absoluto(padre, porId, memo, profundidad + 1).map(p -> {
                double t = Math.toRadians(p.giro().doubleValue());
                double x = u.getPosX().doubleValue();
                double z = u.getPosZ().doubleValue();
                return new Absoluto(p.x() + x * Math.cos(t) + z * Math.sin(t), p.y() + u.getPosY().doubleValue(),
                        p.z() - x * Math.sin(t) + z * Math.cos(t), p.giro().add(giro(u)).remainder(GIRO_COMPLETO));
            });
        }
        memo.put(u.getId(), r);
        return r;
    }

    private static BigDecimal giro(Ubicacion u) {
        return u.getGiro() == null ? BigDecimal.ZERO : u.getGiro();
    }

    private static BigDecimal redondear(double v) {
        return BigDecimal.valueOf(v).setScale(3, java.math.RoundingMode.HALF_UP);
    }

    private static String rutaEnMemoria(Ubicacion u, Map<UUID, Ubicacion> porId, Map<UUID, String> memo,
                                        int profundidad) {
        String conocida = memo.get(u.getId());
        if (conocida != null) {
            return conocida;
        }
        Ubicacion padre = u.getPadreId() == null ? null : porId.get(u.getPadreId());
        String r = padre == null || profundidad > 50 ? u.getNombre()
                : rutaEnMemoria(padre, porId, memo, profundidad + 1) + ", " + u.getNombre();
        memo.put(u.getId(), r);
        return r;
    }

    // ---------- AlmacenesApi ----------

    private static AlmacenInfo info(Almacen a) {
        return new AlmacenInfo(a.getId(), a.getCodigo(), a.getNombre(), a.getTipo(), a.getSedeId(), a.isActivo());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AlmacenInfo> almacen(UUID id) {
        return almacenes.findById(id).map(AlmacenesServicio::info);
    }

    @Override
    @Transactional(readOnly = true)
    public AlmacenInfo activoRequerido(UUID id, String campo) {
        if (id == null) {
            throw ErrorNegocio.validacion(campo, "El almacén es obligatorio");
        }
        Almacen a = almacenes.findById(id).orElseThrow(() -> ErrorNegocio.validacion(campo, "Almacén no encontrado"));
        if (!a.isActivo()) {
            throw ErrorNegocio.regla("ALMACEN_INACTIVO", "El almacén " + a.getCodigo() + " está desactivado");
        }
        return info(a);
    }

    @Override
    @Transactional(readOnly = true)
    public UbicacionInfo ubicacionRequerida(UUID almacenId, UUID ubicacionId, String campo) {
        Ubicacion u = ubicaciones.findById(ubicacionId).filter(x -> x.getAlmacenId().equals(almacenId))
                .orElseThrow(() -> ErrorNegocio.validacion(campo, "La ubicación no pertenece al almacén"));
        if (!u.isActivo()) {
            throw ErrorNegocio.regla("UBICACION_INACTIVA", "La ubicación " + u.getCodigoCompleto() + " está desactivada");
        }
        return new UbicacionInfo(u.getId(), u.getAlmacenId(), u.getCodigoCompleto(), ruta(u), u.isActivo());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AlmacenInfo> tiendaDeSede(UUID sedeId) {
        return almacenes.tiendaDeSede(sedeId).map(AlmacenesServicio::info);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AlmacenInfo> tiendas() {
        return almacenes.tiendas().stream().map(AlmacenesServicio::info).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AlmacenInfo> deSede(UUID sedeId) {
        return almacenes.findBySedeIdAndActivoTrueOrderByCodigoAsc(sedeId).stream().map(AlmacenesServicio::info).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<UUID> todosDeSede(UUID sedeId) {
        return almacenes.findBySedeId(sedeId).stream().map(Almacen::getId).toList();
    }

    /**
     * Antes de buscar los pendientes de una sede que se cierra, bloquea sus almacenes: una mudanza en curso termina antes
     * y el cierre ve su resultado (cuadrar-stock-al-revertir-y-mudar, D4).
     */
    @EventListener
    void alPrepararCierreDeSede(pe.gestion.compartido.api.SedePorDesactivarse evento) {
        almacenes.bloquearDeSede(evento.sedeId());
    }

    /** Al cerrar una sede, sus almacenes quedan inactivos en la misma transacción. */
    @EventListener
    void alDesactivarSede(SedeDesactivada evento) {
        almacenes.findBySedeId(evento.sedeId()).forEach(a -> a.setActivo(false));
        almacenes.flush();
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, AlmacenInfo> almacenes(Collection<UUID> ids) {
        return almacenes.findAllById(ids).stream().map(AlmacenesServicio::info)
                .collect(Collectors.toMap(AlmacenInfo::id, Function.identity()));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, UbicacionInfo> ubicaciones(Collection<UUID> ids) {
        Map<UUID, UbicacionInfo> r = new HashMap<>();
        ubicaciones.findAllById(ids).forEach(u ->
                r.put(u.getId(), new UbicacionInfo(u.getId(), u.getAlmacenId(), u.getCodigoCompleto(), ruta(u), u.isActivo())));
        return r;
    }

    // ---------- Inicialización ----------

    /** Crea el almacén TIENDA de la sede principal en una empresa recién aprovisionada. */
    @Override
    @Transactional
    public void inicializar(UUID sedePrincipal, String rubro) {
        if (almacenes.tiendaDeSede(sedePrincipal).isEmpty() && !almacenes.existsByCodigo("TIENDA")) {
            almacenes.save(new Almacen("TIENDA", "Tienda", TIENDA, sedePrincipal, null));
        }
    }
}
