package pe.gestion.inventario.servicio;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.almacenes.AlmacenesApi;
import pe.gestion.almacenes.AlmacenesApi.AlmacenInfo;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.Cambios;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.numeros.NumeroFueraDeLimite;
import pe.gestion.compartido.numeros.NumerosAcotados;
import pe.gestion.compartido.seguridad.Costos;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.inventario.InventarioApi;
import pe.gestion.inventario.datos.Kardex;
import pe.gestion.inventario.datos.Movimiento;
import pe.gestion.inventario.datos.RepositoriosInventario.KardexRepositorio;
import pe.gestion.inventario.datos.RepositoriosInventario.StockRepositorio;
import pe.gestion.inventario.datos.RepositoriosInventario.MovimientoRepositorio;

/** Ingresos, salidas, transferencias, ajustes, reversiones e ingreso masivo. */
@Service
public class MovimientosServicio implements InventarioApi {

    public static final Set<String> MOTIVOS_INGRESO = Set.of("COMPRA", "DEVOLUCION_CLIENTE", "INVENTARIO_INICIAL", "OTRO");
    public static final Set<String> MOTIVOS_SALIDA = Set.of("MERMA", "CONSUMO_INTERNO", "DEVOLUCION_PROVEEDOR", "OTRO");
    public static final Set<String> MOTIVOS_AJUSTE = Set.of("CONTEO", "DETERIORO", "OTRO");
    public static final String MOTIVO_VENTA = "VENTA";
    public static final String MOTIVO_DEVOLUCION_VENTA = "DEVOLUCION_VENTA";
    /** Prefijo de la clave con la que compras registra el ingreso de una recepción. */
    static final String CLAVE_RECEPCION = "recepcion:";
    private static final int MAX_LINEAS = 10_000;

    public record Linea(UUID productoId, UUID presentacionId, BigDecimal cantidad, BigDecimal costoUnitario,
                        UUID ubicacionId) {}

    public record LineaCodigo(String codigo, BigDecimal cantidad, BigDecimal costoUnitario) {}

    public record Cabecera(UUID almacenId, UUID ubicacionId, String motivo, LocalDate fecha, String documentoRef,
                           String observacion) {}

    public record Transferencia(UUID origenAlmacenId, UUID origenUbicacionId, UUID destinoAlmacenId,
                                UUID destinoUbicacionId, LocalDate fecha, String documentoRef, String observacion,
                                List<Linea> lineas) {}

    public record Conteo(UUID productoId, BigDecimal cantidadContada) {}

    public record ErrorLinea(int linea, String campo, String mensaje) {}

    public record LineaVista(UUID productoId, String productoCodigo, UUID almacenId, UUID ubicacionId,
                             BigDecimal cantidad, BigDecimal costoUnitario, BigDecimal saldo, BigDecimal costoPromedio,
                             BigDecimal cantidadContada, BigDecimal cantidadSistema) {}

    public record MovimientoVista(UUID id, String tipo, String motivo, LocalDate fecha, String documentoRef,
                                  String observacion, UUID revierteA, boolean revertido, UUID creadoPor,
                                  List<LineaVista> lineas) {}

    /** {@code repetido} indica que la clave de idempotencia ya había sido usada. */
    public record Resultado(MovimientoVista movimiento, boolean repetido) {}

    private final MotorInventario motor;
    private final MovimientoRepositorio movimientos;
    private final KardexRepositorio kardex;
    private final CatalogoApi catalogo;
    private final AlmacenesApi almacenes;
    private final ConsultasInventario consultas;
    private final StockRepositorio stock;

    private final ReservasServicio reservas;
    private final RegistroAuditoria auditoria;
    private final SedeConsulta sedes;

    MovimientosServicio(MotorInventario motor, MovimientoRepositorio movimientos, KardexRepositorio kardex,
                        CatalogoApi catalogo, AlmacenesApi almacenes, ConsultasInventario consultas,
                        StockRepositorio stock, ReservasServicio reservas, RegistroAuditoria auditoria,
                        SedeConsulta sedes) {
        this.sedes = sedes;
        this.auditoria = auditoria;
        this.reservas = reservas;
        this.consultas = consultas;
        this.stock = stock;
        this.motor = motor;
        this.movimientos = movimientos;
        this.kardex = kardex;
        this.catalogo = catalogo;
        this.almacenes = almacenes;
    }

    // ---------- Comunes ----------

    private static LocalDate fecha(LocalDate fecha) {
        LocalDate f = fecha == null ? Fechas.hoy() : fecha;
        if (f.isAfter(Fechas.hoy())) {
            throw ErrorNegocio.validacion("fecha", "La fecha no puede ser futura");
        }
        return f;
    }

    private static void motivo(String motivo, Set<String> validos) {
        if (motivo == null || !validos.contains(motivo)) {
            throw ErrorNegocio.validacion("motivo", "Motivo no válido; use uno de " + validos);
        }
    }

    /**
     * Las operaciones que piden las personas exigen la sede del almacén (403) y que esté activa (409), antes de decir
     * nada del almacén. El ingreso de una compra también pasa por aquí. Las ventas y sus anulaciones no.
     */
    private void exigirSede(UUID almacenId) {
        if (almacenId != null) {
            almacenes.almacen(almacenId).ifPresent(a -> sedes.resolverParaEscribir(a.sedeId()));
        }
    }

    /** Resultado de una clave ya usada, con las líneas de las sedes del usuario; si ninguna lo es, 403. */
    private Optional<Resultado> previo(String clave) {
        if (clave == null || clave.isBlank()) {
            return Optional.empty();
        }
        if (clave.length() > 100) {
            throw ErrorNegocio.validacion("Idempotency-Key", "La clave de idempotencia admite hasta 100 caracteres");
        }
        return movimientos.findByIdempotencia(clave).map(m -> new Resultado(
                vista(m, lineasVisibles(m).orElseThrow(() -> ErrorNegocio.accesoDenegado("SEDE_NO_PERMITIDA",
                        "La clave de idempotencia ya se usó en una sede a la que no tiene acceso"))), true));
    }

    private Movimiento nuevo(String tipo, String motivo, LocalDate fecha, String documentoRef, String observacion,
                             String clave) {
        try {
            return movimientos.saveAndFlush(new Movimiento(tipo, motivo, fecha, documentoRef, observacion,
                    clave == null || clave.isBlank() ? null : clave));
        } catch (DataIntegrityViolationException e) {
            throw ErrorNegocio.conflicto("Ya se está procesando una operación con la misma clave de idempotencia");
        }
    }

    private static ErrorNegocio errores(List<ErrorLinea> errores) {
        return ErrorNegocio.regla("LINEAS_INVALIDAS",
                "El movimiento no se registró: " + errores.size() + " línea(s) con errores").con("errores", errores);
    }

    private void validarCantidades(List<Linea> lineas, boolean exigirActivo, List<ErrorLinea> errores,
                                   Map<UUID, ProductoInfo> productos) {
        if (lineas == null || lineas.isEmpty()) {
            throw ErrorNegocio.validacion("lineas", "Indique al menos una línea");
        }
        if (lineas.size() > MAX_LINEAS) {
            throw ErrorNegocio.validacion("lineas", "Máximo " + MAX_LINEAS + " líneas por movimiento");
        }
        for (int i = 0; i < lineas.size(); i++) {
            Linea l = lineas.get(i);
            int n = i + 1;
            ProductoInfo p = l.productoId() == null ? null : productos.get(l.productoId());
            if (p == null) {
                errores.add(new ErrorLinea(n, "productoId", "Producto no encontrado"));
            } else if (exigirActivo && !p.activo()) {
                errores.add(new ErrorLinea(n, "productoId", "El producto " + p.codigo() + " está desactivado"));
            }
            BigDecimal factor = BigDecimal.ONE;
            if (p != null && l.presentacionId() != null) {
                try {
                    factor = catalogo.factorPresentacion(p.id(), l.presentacionId());
                } catch (ErrorNegocio e) {
                    errores.add(new ErrorLinea(n, "presentacionId", e.getMessage()));
                    factor = null;
                }
            }
            if (l.cantidad() == null || l.cantidad().signum() <= 0) {
                errores.add(new ErrorLinea(n, "cantidad", "La cantidad debe ser mayor que cero"));
            } else {
                // Se revisa la cantidad que se guarda: la escrita por el factor de la presentación (D2).
                String decimales = DecimalesInventario.errorCantidad(
                        factor == null ? l.cantidad() : l.cantidad().multiply(factor), l.presentacionId() != null);
                if (decimales != null) {
                    errores.add(new ErrorLinea(n, "cantidad", decimales));
                }
            }
            if (l.costoUnitario() != null && l.costoUnitario().signum() < 0) {
                errores.add(new ErrorLinea(n, "costoUnitario", "El costo no puede ser negativo"));
            } else if (DecimalesInventario.sobran(l.costoUnitario(), DecimalesInventario.COSTO)) {
                // El costo se revisa como se escribe (D3).
                errores.add(new ErrorLinea(n, "costoUnitario", DecimalesInventario.maximo(DecimalesInventario.COSTO)));
            }
        }
    }

    private UUID ubicacion(AlmacenInfo almacen, UUID linea, UUID cabecera, String campo) {
        UUID u = linea != null ? linea : cabecera;
        if (u != null) {
            almacenes.ubicacionRequerida(almacen.id(), u, campo);
        }
        return u;
    }

    // ---------- Ingresos ----------

    @Transactional
    public Resultado ingresar(Cabecera c, List<Linea> lineas, String clave) {
        Optional<Resultado> previo = previo(clave);
        if (previo.isPresent()) {
            return previo.get();
        }
        exigirSede(c.almacenId());
        motivo(c.motivo(), MOTIVOS_INGRESO);
        LocalDate fecha = fecha(c.fecha());
        AlmacenInfo almacen = almacenes.activoRequerido(c.almacenId(), "almacenId");
        Map<UUID, ProductoInfo> productos = catalogo.productos(ids(lineas));
        List<ErrorLinea> errores = new ArrayList<>();
        validarCantidades(lineas, true, errores, productos);
        if (!errores.isEmpty()) {
            throw errores(errores);
        }
        motor.bloquear(productos.keySet(), List.of(almacen));
        Movimiento mov = nuevo(Movimiento.INGRESO, c.motivo(), fecha, c.documentoRef(), c.observacion(), clave);
        for (Linea l : lineas) {
            ProductoInfo p = productos.get(l.productoId());
            BigDecimal factor = catalogo.factorPresentacion(p.id(), l.presentacionId());
            BigDecimal cantidad = l.cantidad().multiply(factor);
            BigDecimal costo = l.costoUnitario() == null ? null
                    : l.costoUnitario().divide(factor, MotorInventario.ESCALA_COSTO, RoundingMode.HALF_UP);
            motor.aplicar(mov, p, almacen, ubicacion(almacen, l.ubicacionId(), c.ubicacionId(), "ubicacionId"),
                    cantidad, costo, null, null);
        }
        return new Resultado(vista(mov), false);
    }

    /** Ingreso masivo identificando productos por código interno o de barras. Todo o nada. */
    @Transactional
    public Resultado ingresarMasivo(Cabecera c, List<LineaCodigo> lineas, String clave) {
        // Se cuenta antes de buscar cada código (cambio limitar-rangos-y-ejecuciones).
        if (lineas != null && lineas.size() > MAX_LINEAS) {
            throw ErrorNegocio.validacion("lineas", "Máximo " + MAX_LINEAS + " líneas por movimiento");
        }
        return ingresarMasivo(c, lineas, null, clave);
    }

    private Resultado ingresarMasivo(Cabecera c, List<LineaCodigo> lineas, List<Integer> numeros, String clave) {
        Optional<Resultado> previo = previo(clave);
        if (previo.isPresent()) {
            return previo.get();
        }
        exigirSede(c.almacenId());
        if (lineas == null || lineas.isEmpty()) {
            throw ErrorNegocio.validacion("lineas", "Indique al menos una línea");
        }
        List<ErrorLinea> errores = new ArrayList<>();
        List<Linea> convertidas = convertir(lineas, numeros, errores);
        if (!errores.isEmpty()) {
            throw errores(errores);
        }
        return ingresar(c, convertidas, clave);
    }

    /** Resuelve los códigos (interno o de barras) y valida cada línea, acumulando errores. */
    private List<Linea> convertir(List<LineaCodigo> lineas, List<Integer> numeros, List<ErrorLinea> errores) {
        List<Linea> convertidas = new ArrayList<>();
        for (int i = 0; i < lineas.size(); i++) {
            LineaCodigo l = lineas.get(i);
            int n = numeros == null ? i + 1 : numeros.get(i);
            Optional<ProductoInfo> p = catalogo.porCodigo(l.codigo());
            if (p.isEmpty()) {
                errores.add(new ErrorLinea(n, "codigo", "Código inexistente: " + recortar(l.codigo())));
            } else if (!p.get().activo()) {
                errores.add(new ErrorLinea(n, "codigo", "El producto " + p.get().codigo() + " está desactivado"));
            }
            if (l.cantidad() == null || l.cantidad().signum() <= 0) {
                errores.add(new ErrorLinea(n, "cantidad", "La cantidad debe ser mayor que cero"));
            } else if (DecimalesInventario.sobran(l.cantidad(), DecimalesInventario.CANTIDAD)) {
                errores.add(new ErrorLinea(n, "cantidad", DecimalesInventario.maximo(DecimalesInventario.CANTIDAD)));
            }
            if (l.costoUnitario() != null && l.costoUnitario().signum() < 0) {
                errores.add(new ErrorLinea(n, "costoUnitario", "El costo no puede ser negativo"));
            } else if (DecimalesInventario.sobran(l.costoUnitario(), DecimalesInventario.COSTO)) {
                errores.add(new ErrorLinea(n, "costoUnitario", DecimalesInventario.maximo(DecimalesInventario.COSTO)));
            }
            p.ifPresent(x -> convertidas.add(new Linea(x.id(), null, l.cantidad(), l.costoUnitario(), null)));
        }
        return convertidas;
    }

    /** El código como se devuelve en un error: el archivo puede traer cualquier texto. */
    private static String recortar(String codigo) {
        return codigo == null || codigo.length() <= 60 ? codigo : codigo.substring(0, 60) + "…";
    }

    /** Un número con coma decimal, y uno cuya coma también podría separar miles. */
    private static final Pattern CON_COMA = Pattern.compile("[+-]?\\d*,\\d+");
    private static final Pattern DUDOSO = Pattern.compile("[+-]?0*[1-9]\\d*,\\d{3}");
    /** Con punto solo es dudoso si el mismo archivo escribe otros decimales con coma. */
    private static final Pattern DUDOSO_CON_PUNTO = Pattern.compile("[+-]?0*[1-9]\\d*\\.\\d{3}");

    /**
     * Un número del archivo. La coma decimal solo se acepta si las columnas se separan con punto y coma, y nunca si
     * también podría separar miles: {@code 1,234} no se adivina.
     */
    private static BigDecimal numeroCsv(String texto, String separador) {
        String t = texto.trim();
        boolean coma = ";".equals(separador) && CON_COMA.matcher(t).matches() && !DUDOSO.matcher(t).matches();
        return NumerosAcotados.leer(coma ? t.replace(',', '.') : t);
    }

    private static String mensajeNumero(String texto) {
        String t = texto.trim();
        return DUDOSO.matcher(t).matches() ? mensajeDudoso(t) : "Número no válido";
    }

    /** El cero final deja claro que son decimales, en cualquier archivo con punto y coma. */
    private static String mensajeDudoso(String t) {
        return "\"" + t + "\" se puede leer de dos formas. Escriba " + t.replaceAll("[.,]", "") + " o "
                + t.replace('.', ',') + "0";
    }

    /** Columnas con datos: las vacías del final no cuentan, porque Excel las agrega. */
    private static int columnas(String[] campos) {
        int n = campos.length;
        while (n > 0 && campos[n - 1].isBlank()) n--;
        return n;
    }

    /**
     * Ingreso desde CSV con columnas {@code codigo,cantidad[,costo]} y cabecera opcional. Todo el archivo usa un
     * separador: punto y coma si está en la primera línea con texto, y coma si no. Los errores se informan con el
     * número de línea del archivo.
     */
    @Transactional
    public Resultado ingresarCsv(Cabecera c, InputStream archivo, String clave) {
        Optional<Resultado> previo = previo(clave);
        if (previo.isPresent()) {
            return previo.get();
        }
        exigirSede(c.almacenId());
        List<LineaCodigo> lineas = new ArrayList<>();
        List<Integer> numeros = new ArrayList<>();
        List<ErrorLinea> errores = new ArrayList<>();
        try (BufferedReader lector = new BufferedReader(new InputStreamReader(archivo, StandardCharsets.UTF_8))) {
            String texto;
            int n = 0;
            String separador = null;
            int maximo = 3;
            boolean decimalesConComa = false;
            List<ErrorLinea> dudososConPunto = new ArrayList<>();
            while ((texto = lector.readLine()) != null) {
                n++;
                if (n == 1 && texto.startsWith("﻿")) {
                    texto = texto.substring(1);
                }
                if (texto.isBlank()) continue;
                boolean primera = separador == null;
                if (primera) separador = texto.contains(";") ? ";" : ",";
                String[] campos = texto.split(separador, -1);
                int columnas = columnas(campos);
                if (primera && campos[0].trim().equalsIgnoreCase("codigo")) {
                    if (columnas < 2 || columnas > 3 || !campos[1].trim().equalsIgnoreCase("cantidad")
                            || columnas > 2 && !campos[2].trim().equalsIgnoreCase("costo")) {
                        // Con otro orden se cruzarían la cantidad y el costo.
                        errores.add(new ErrorLinea(n, null, "La cabecera debe ser codigo" + separador + "cantidad o codigo"
                                + separador + "cantidad" + separador + "costo, en ese orden"));
                        throw errores(errores);
                    }
                    maximo = columnas;
                    continue;
                }
                if (lineas.size() + errores.size() >= MAX_LINEAS) {
                    throw ErrorNegocio.validacion("archivo", "Máximo " + MAX_LINEAS + " líneas por archivo");
                }
                if (campos.length < 2 || columnas > maximo) {
                    errores.add(new ErrorLinea(n, null, "Se esperan las columnas " + (maximo == 2
                            ? "codigo" + separador + "cantidad"
                            : "codigo" + separador + "cantidad[" + separador + "costo]")));
                    continue;
                }
                String campo = "cantidad";
                String valor = campos[1];
                if (";".equals(separador)) {
                    for (int i = 1; i < columnas; i++) {
                        String t = campos[i].trim();
                        decimalesConComa |= CON_COMA.matcher(t).matches();
                        if (DUDOSO_CON_PUNTO.matcher(t).matches() && t.length() <= NumerosAcotados.MAXIMO_TEXTO) {
                            dudososConPunto.add(new ErrorLinea(n, i == 1 ? "cantidad" : "costo", mensajeDudoso(t)));
                        }
                    }
                }
                try {
                    BigDecimal cantidad = numeroCsv(valor, separador);
                    campo = "costo";
                    valor = campos.length > 2 ? campos[2] : "";
                    BigDecimal costo = valor.isBlank() ? null : numeroCsv(valor, separador);
                    if (DecimalesInventario.sobran(cantidad, DecimalesInventario.CANTIDAD)) {
                        errores.add(new ErrorLinea(n, "cantidad", DecimalesInventario.maximo(DecimalesInventario.CANTIDAD)));
                        continue;
                    }
                    if (DecimalesInventario.sobran(costo, DecimalesInventario.COSTO)) {
                        errores.add(new ErrorLinea(n, "costo", DecimalesInventario.maximo(DecimalesInventario.COSTO)));
                        continue;
                    }
                    lineas.add(new LineaCodigo(campos[0].trim(), cantidad, costo));
                    numeros.add(n);
                } catch (NumeroFueraDeLimite e) {
                    errores.add(new ErrorLinea(n, campo, NumeroFueraDeLimite.MENSAJE));
                } catch (NumberFormatException e) {
                    errores.add(new ErrorLinea(n, campo, mensajeNumero(valor)));
                }
            }
            if (decimalesConComa) errores.addAll(dudososConPunto);
        } catch (IOException e) {
            throw ErrorNegocio.validacion("archivo", "No se pudo leer el archivo");
        }
        if (lineas.isEmpty() && errores.isEmpty()) {
            throw ErrorNegocio.validacion("archivo", "El archivo no tiene líneas");
        }
        List<Linea> convertidas = convertir(lineas, numeros, errores);
        if (!errores.isEmpty()) {
            errores.sort(java.util.Comparator.comparingInt(ErrorLinea::linea));
            throw errores(errores);
        }
        return ingresar(c, convertidas, clave);
    }

    // ---------- Salidas ----------

    @Transactional
    public Resultado salir(Cabecera c, List<Linea> lineas, String clave) {
        Optional<Resultado> previo = previo(clave);
        if (previo.isPresent()) {
            return previo.get();
        }
        exigirSede(c.almacenId());
        motivo(c.motivo(), MOTIVOS_SALIDA);
        return new Resultado(vista(salida(c.almacenId(), c.ubicacionId(), c.motivo(), fecha(c.fecha()),
                c.documentoRef(), c.observacion(), lineas, clave, false)), false);
    }

    private Movimiento salida(UUID almacenId, UUID ubicacionId, String motivo, LocalDate fecha, String documentoRef,
                              String observacion, List<Linea> lineas, String clave, boolean exigirActivo) {
        AlmacenInfo almacen = almacenes.activoRequerido(almacenId, "almacenId");
        Map<UUID, ProductoInfo> productos = catalogo.productos(ids(lineas));
        List<ErrorLinea> errores = new ArrayList<>();
        validarCantidades(lineas, exigirActivo, errores, productos);
        if (!errores.isEmpty()) {
            throw errores(errores);
        }
        motor.bloquear(productos.keySet(), List.of(almacen));
        Movimiento mov = nuevo(Movimiento.SALIDA, motivo, fecha, documentoRef, observacion, clave);
        for (Linea l : lineas) {
            ProductoInfo p = productos.get(l.productoId());
            BigDecimal cantidad = l.cantidad().multiply(catalogo.factorPresentacion(p.id(), l.presentacionId()));
            motor.aplicar(mov, p, almacen, ubicacion(almacen, l.ubicacionId(), ubicacionId, "ubicacionId"),
                    cantidad.negate(), null, null, null);
        }
        return mov;
    }

    // ---------- Transferencias ----------

    @Transactional
    public Resultado transferir(Transferencia t, String clave) {
        Optional<Resultado> previo = previo(clave);
        if (previo.isPresent()) {
            return previo.get();
        }
        exigirSede(t.origenAlmacenId());
        exigirSede(t.destinoAlmacenId());
        AlmacenInfo origen = almacenes.activoRequerido(t.origenAlmacenId(), "origenAlmacenId");
        AlmacenInfo destino = almacenes.activoRequerido(t.destinoAlmacenId(), "destinoAlmacenId");
        UUID ubicOrigen = ubicacion(origen, null, t.origenUbicacionId(), "origenUbicacionId");
        UUID ubicDestino = ubicacion(destino, null, t.destinoUbicacionId(), "destinoUbicacionId");
        if (!java.util.Objects.equals(origen.sedeId(), destino.sedeId())) {
            throw new ErrorNegocio(org.springframework.http.HttpStatus.CONFLICT, "TRASLADO_REQUERIDO",
                    "Los almacenes son de sedes distintas: registre un traslado entre sedes");
        }
        if (origen.id().equals(destino.id()) && java.util.Objects.equals(ubicOrigen, ubicDestino)) {
            throw ErrorNegocio.validacion("destinoAlmacenId", "El origen y el destino deben ser distintos");
        }
        Map<UUID, ProductoInfo> productos = catalogo.productos(ids(t.lineas()));
        List<ErrorLinea> errores = new ArrayList<>();
        validarCantidades(t.lineas(), false, errores, productos);
        if (!errores.isEmpty()) {
            throw errores(errores);
        }
        motor.bloquear(productos.keySet(), List.of(origen, destino));
        Movimiento mov = nuevo(Movimiento.TRANSFERENCIA, Movimiento.TRANSFERENCIA, fecha(t.fecha()), t.documentoRef(),
                t.observacion(), clave);
        List<Map<String, Object>> transferidas = new ArrayList<>();
        for (Linea l : t.lineas()) {
            ProductoInfo p = productos.get(l.productoId());
            BigDecimal cantidad = l.cantidad().multiply(catalogo.factorPresentacion(p.id(), l.presentacionId()));
            motor.aplicar(mov, p, origen, ubicOrigen, cantidad.negate(), null, null, null);
            motor.aplicar(mov, p, destino, ubicDestino, cantidad, null, null, null);
            transferidas.add(Map.of("productoId", p.id(), "producto", p.codigo(), "cantidad", cantidad));
        }
        auditoria.accion(Accion.de(Modulos.INVENTARIO, "INVENTARIO.STOCK_TRANSFERIDO", "MOVIMIENTO", mov.getId())
                .sede(origen.sedeId())
                .detalle("origenAlmacenId", origen.id())
                .detalle("origenAlmacen", origen.codigo())
                .detalle("origenUbicacionId", ubicOrigen)
                .detalle("destinoAlmacenId", destino.id())
                .detalle("destinoAlmacen", destino.codigo())
                .detalle("destinoUbicacionId", ubicDestino)
                .detalle("documentoRef", t.documentoRef())
                .detalle("lineas", transferidas));
        return new Resultado(vista(mov), false);
    }

    // ---------- Ajustes ----------

    @Transactional
    public Resultado ajustar(Cabecera c, List<Conteo> conteos, String clave) {
        if (conteos != null && conteos.size() > MAX_LINEAS) {
            throw ErrorNegocio.validacion("conteos", "Máximo " + MAX_LINEAS + " conteos por ajuste");
        }
        Optional<Resultado> previo = previo(clave);
        if (previo.isPresent()) {
            return previo.get();
        }
        exigirSede(c.almacenId());
        motivo(c.motivo(), MOTIVOS_AJUSTE);
        AlmacenInfo almacen = almacenes.activoRequerido(c.almacenId(), "almacenId");
        UUID ubic = ubicacion(almacen, null, c.ubicacionId(), "ubicacionId");
        if (conteos == null || conteos.isEmpty()) {
            throw ErrorNegocio.validacion("conteos", "Indique al menos un conteo");
        }
        Map<UUID, ProductoInfo> productos = catalogo.productos(conteos.stream().map(Conteo::productoId)
                .filter(java.util.Objects::nonNull).collect(Collectors.toSet()));
        List<ErrorLinea> errores = new ArrayList<>();
        for (int i = 0; i < conteos.size(); i++) {
            Conteo x = conteos.get(i);
            if (x.productoId() == null || !productos.containsKey(x.productoId())) {
                errores.add(new ErrorLinea(i + 1, "productoId", "Producto no encontrado"));
            }
            if (x.cantidadContada() == null || x.cantidadContada().signum() < 0) {
                errores.add(new ErrorLinea(i + 1, "cantidadContada", "La cantidad contada no puede ser negativa"));
            } else if (DecimalesInventario.sobran(x.cantidadContada(), DecimalesInventario.CANTIDAD)) {
                errores.add(new ErrorLinea(i + 1, "cantidadContada",
                        DecimalesInventario.maximo(DecimalesInventario.CANTIDAD)));
            }
        }
        if (!errores.isEmpty()) {
            throw errores(errores);
        }
        motor.bloquear(productos.keySet(), List.of(almacen));
        Movimiento mov = nuevo(Movimiento.AJUSTE, c.motivo(), fecha(c.fecha()), c.documentoRef(), c.observacion(), clave);
        for (Conteo x : conteos) {
            ProductoInfo p = productos.get(x.productoId());
            BigDecimal sistema = motor.saldo(p.id(), almacen.id(), ubic);
            BigDecimal diferencia = x.cantidadContada().subtract(sistema);
            // Un ajuste siempre se registra (incluso sin diferencia) y puede dejar el stock en el valor contado.
            motor.aplicar(mov, p, almacen, ubic, diferencia, null, x.cantidadContada(), sistema);
            // En la auditoría solo quedan los productos cuyo stock cambió.
            Cambios cambios = Cambios.nuevos().de("cantidad", sistema, x.cantidadContada());
            if (!cambios.vacio()) {
                auditoria.accion(Accion.de(Modulos.INVENTARIO, "INVENTARIO.STOCK_AJUSTADO", "PRODUCTO", p.id())
                        .sede(almacen.sedeId())
                        .cambios(cambios)
                        .detalle("producto", p.codigo())
                        .detalle("almacenId", almacen.id())
                        .detalle("almacen", almacen.codigo())
                        .detalle("ubicacionId", ubic)
                        .detalle("movimientoId", mov.getId())
                        .detalle("motivo", c.motivo())
                        .detalle("documentoRef", c.documentoRef()));
            }
        }
        return new Resultado(vista(mov), false);
    }

    // ---------- Reversión ----------

    @Override
    @Transactional
    public UUID revertir(UUID movimientoId, String motivo) {
        // API interna: la usan ventas, compras y traslados al anular su documento.
        return revertirSinControl(movimientoId, motivo).id();
    }

    /**
     * Reversión pedida por una persona: exige las sedes de todas las líneas, porque las cambia todas. Después, un
     * movimiento de una venta, una devolución, una recepción de compra o un traslado se anula desde su documento (422
     * MOVIMIENTO_DE_DOCUMENTO), sin tocar el stock (cambio proteger-reversion-chat-y-avisos).
     */
    @Transactional
    public MovimientoVista revertirDeMisSedes(UUID movimientoId, String observacion) {
        List<UUID> ids = kardex.almacenesDe(movimientoId);
        if (ids.isEmpty() && !sedes.accesoTotal() && movimientos.existsById(movimientoId)) {
            // Sin líneas (un traslado del que no llegó nada) no se sabe de qué sede es.
            throw ErrorNegocio.accesoDenegado("SEDE_NO_PERMITIDA", "El movimiento no es de una de sus sedes");
        }
        Map<UUID, AlmacenInfo> autorizados = almacenes.almacenes(ids);
        autorizados.values().forEach(a -> sedes.resolver(a.sedeId()));
        // Al bloqueo van los almacenes que se autorizaron: si cambiaron después, 409 ALMACEN_CAMBIO.
        return aplicarReversion(bloquearParaRevertir(movimientoId, true), observacion, autorizados);
    }

    /**
     * Si el movimiento viene de un documento, el mensaje que dice cómo corregirlo; nulo si se registró a mano en el
     * inventario y se puede revertir.
     */
    private static String deDocumento(Movimiento m) {
        String motivo = m.getMotivo();
        if (MOTIVO_VENTA.equals(motivo)) {
            return "Este movimiento es de una venta: anule la venta o registre una devolución";
        }
        if (MOTIVO_DEVOLUCION_VENTA.equals(motivo)) {
            return "Este movimiento es de una devolución de venta: corrija el stock con un ajuste de inventario";
        }
        if (pe.gestion.inventario.datos.Traslados.MOTIVO_ENVIO.equals(motivo)
                || pe.gestion.inventario.datos.Traslados.MOTIVO_RECEPCION.equals(motivo)
                || pe.gestion.inventario.datos.Traslados.MOTIVO_ANULACION.equals(motivo)) {
            return "Este movimiento es de un traslado: anule el traslado si sigue en camino; si ya se recibió o se"
                    + " anuló, registre otro traslado o un ajuste de inventario";
        }
        // La recepción de compras registra su ingreso con la clave recepcion:<id>; el motivo COMPRA no alcanza,
        // porque también se usa en ingresos a mano. Una recepción aprobada no se anula.
        if (m.getIdempotencia() != null && m.getIdempotencia().startsWith(CLAVE_RECEPCION)) {
            return "Este movimiento es de una recepción de compra aprobada: corrija el stock con un ajuste de"
                    + " inventario";
        }
        return null;
    }

    /**
     * Primera lectura de una reversión: bloquea la fila del movimiento y comprueba en la base que no esté revertido.
     * Una segunda reversión simultánea espera aquí y responde 409 (cambio cuadrar-stock-al-revertir-y-mudar, D1).
     */
    private Movimiento bloquearParaRevertir(UUID movimientoId, boolean manual) {
        boolean revertido = movimientos.revertidoBloqueado(movimientoId)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Movimiento no encontrado"));
        Movimiento original = movimientos.findById(movimientoId)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Movimiento no encontrado"));
        // A mano, un movimiento de documento se rechaza antes que cualquier otra regla (proteger-reversion-chat-y-avisos).
        String deDocumento = manual ? deDocumento(original) : null;
        if (deDocumento != null) {
            throw ErrorNegocio.regla("MOVIMIENTO_DE_DOCUMENTO", deDocumento);
        }
        if (Movimiento.REVERSION.equals(original.getTipo())) {
            throw ErrorNegocio.conflicto("Una reversión no se puede revertir");
        }
        if (revertido) {
            throw ErrorNegocio.conflicto("El movimiento ya fue revertido");
        }
        return original;
    }

    private MovimientoVista revertirSinControl(UUID movimientoId, String observacion) {
        return aplicarReversion(bloquearParaRevertir(movimientoId, false), observacion, null);
    }

    /** @param autorizados almacenes leídos al revisar el acceso; nulo si no hubo revisión (reversión interna) */
    private MovimientoVista aplicarReversion(Movimiento original, String observacion,
                                             Map<UUID, AlmacenInfo> autorizados) {
        List<Kardex> lineas = kardex.findByMovimientoIdOrderByIdAsc(original.getId());
        Map<UUID, AlmacenInfo> almacenesMov = autorizados != null ? autorizados
                : almacenes.almacenes(lineas.stream().map(Kardex::getAlmacenId).toList());
        motor.bloquear(lineas.stream().map(Kardex::getProductoId).toList(), almacenesMov.values());
        Movimiento inverso = nuevo(Movimiento.REVERSION, original.getTipo(), Fechas.hoy(), original.getDocumentoRef(),
                observacion, null);
        inverso.setRevierteA(original.getId());
        Map<UUID, ProductoInfo> productos = catalogo.productos(lineas.stream().map(Kardex::getProductoId).toList());
        boolean ingreso = Movimiento.INGRESO.equals(original.getTipo());
        for (Kardex k : lineas) {
            motor.aplicar(inverso, productos.get(k.getProductoId()), almacenesMov.get(k.getAlmacenId()),
                    k.getUbicacionId(), k.getCantidad().negate(), ingreso ? k.getCostoUnitario() : null, null, null,
                    !entroSinCosto(k));
        }
        original.marcarRevertido();
        movimientos.save(original);
        return vista(inverso);
    }

    /**
     * El producto todavía no tenía costo después de ese movimiento: su 0 significa que faltaba. Restarlo del promedio
     * como si fuera un costo real lo inflaría.
     */
    private static boolean entroSinCosto(Kardex k) {
        return k.getCostoUnitario().signum() == 0 && k.getCostoPromedio().signum() == 0;
    }

    // ---------- InventarioApi ----------

    @Override
    @Transactional
    public UUID registrarSalidaVenta(UUID almacenId, List<LineaSalida> lineas, LocalDate fecha, String documentoRef) {
        List<Linea> convertidas = lineas.stream()
                .map(l -> new Linea(l.productoId(), null, l.cantidad(), null, null)).toList();
        return salida(almacenId, null, MOTIVO_VENTA, fecha, documentoRef, null, convertidas, null, true).getId();
    }

    @Override
    @Transactional
    public UUID registrarDevolucionVenta(UUID almacenId, List<LineaIngreso> lineas, LocalDate fecha,
                                         String documentoRef) {
        if (lineas == null || lineas.isEmpty()) {
            throw ErrorNegocio.validacion("lineas", "Indique al menos una línea");
        }
        // Se revisa la cantidad antes de cualquier consulta: una consulta guardaría antes la línea de la devolución
        // que el módulo de ventas dejó pendiente, ya redondeada. El costo lo calcula el sistema con más decimales y
        // no se rechaza (cambio no-redondear-cantidades-del-inventario, D3).
        for (LineaIngreso l : lineas) {
            if (DecimalesInventario.sobran(l.cantidad(), DecimalesInventario.CANTIDAD)) {
                String valor = DecimalesInventario.legible(l.cantidad());
                throw ErrorNegocio.validacion("lineas", (valor == null ? "Una cantidad" : "La cantidad " + valor)
                        + " tiene más de " + DecimalesInventario.CANTIDAD + " decimales");
            }
        }
        AlmacenInfo almacen = almacenes.activoRequerido(almacenId, "almacenId");
        Map<UUID, ProductoInfo> productos = catalogo.productos(lineas.stream().map(LineaIngreso::productoId)
                .filter(java.util.Objects::nonNull).collect(Collectors.toSet()));
        motor.bloquear(productos.keySet(), List.of(almacen));
        Movimiento mov = nuevo(Movimiento.INGRESO, MOTIVO_DEVOLUCION_VENTA, fecha(fecha), documentoRef, null, null);
        for (LineaIngreso l : lineas) {
            ProductoInfo p = productos.get(l.productoId());
            if (p == null) {
                throw ErrorNegocio.validacion("lineas", "Producto no encontrado: " + l.productoId());
            }
            if (l.cantidad() == null || l.cantidad().signum() <= 0) {
                throw ErrorNegocio.validacion("lineas", "La cantidad debe ser mayor que cero");
            }
            motor.ingresarSinRecalculo(mov, p, almacen, null, l.cantidad(),
                    l.costoUnitario() != null ? l.costoUnitario() : p.costo());
        }
        return mov.getId();
    }

    @Override
    public java.util.Map<UUID, BigDecimal> disponibles(UUID almacenId, java.util.Collection<UUID> productoIds) {
        return reservas.disponibles(almacenId, productoIds);
    }

    @Override
    public List<FaltanteReserva> faltantesReserva(UUID almacenId, List<LineaSalida> lineas) {
        return reservas.faltantes(almacenId, lineas);
    }

    @Override
    public void reservar(String referencia, UUID almacenId, List<LineaSalida> lineas,
                         java.time.OffsetDateTime venceEn) {
        reservas.reservar(referencia, almacenId, lineas, venceEn);
    }

    @Override
    public void extenderReserva(String referencia, java.time.OffsetDateTime venceEn) {
        reservas.extender(referencia, venceEn);
    }

    @Override
    public void liberarReserva(String referencia) {
        reservas.liberar(referencia);
    }

    @Override
    public int borrarReservasVencidas() {
        return reservas.borrarVencidas();
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal stock(UUID productoId, UUID almacenId) {
        return motor.saldo(productoId, almacenId, null);
    }

    @Override
    public List<LugarStock> lugaresConStock(UUID productoId) {
        return consultas.lugaresConStock(productoId).stream()
                .map(d -> new LugarStock(d.almacenId(), d.almacenCodigo(), d.ubicacion(), d.cantidad())).toList();
    }

    @Override
    public List<StockSede> stockEnOtrasSedes(UUID productoId) {
        return consultas.stockEnOtrasSedes(productoId);
    }

    @Override
    @Transactional
    public UUID ingresarCompra(UUID almacenId, List<LineaIngreso> lineas, LocalDate fecha, String documentoRef,
                               String clave) {
        Optional<Resultado> previo = previo(clave);
        if (previo.isPresent()) {
            return previo.get().movimiento().id();
        }
        Map<UUID, ProductoInfo> productos = catalogo.productos(lineas.stream().map(LineaIngreso::productoId)
                .filter(java.util.Objects::nonNull).collect(Collectors.toSet()));
        Map<String, Linea> agrupadas = new java.util.LinkedHashMap<>();
        for (LineaIngreso l : lineas) {
            ProductoInfo p = productos.get(l.productoId());
            BigDecimal costo = l.costoUnitario() != null ? l.costoUnitario() : p == null ? null : p.costo();
            String llave = l.productoId() + "|" + (costo == null ? "" : costo.stripTrailingZeros().toPlainString());
            agrupadas.merge(llave, new Linea(l.productoId(), null, l.cantidad(), costo, null),
                    (a, b) -> new Linea(a.productoId(), null, a.cantidad().add(b.cantidad()), a.costoUnitario(), null));
        }
        return ingresar(new Cabecera(almacenId, null, "COMPRA", fecha, documentoRef, null),
                new ArrayList<>(agrupadas.values()), clave).movimiento().id();
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Map<UUID, BigDecimal> ultimosCostos(java.util.Collection<UUID> productoIds) {
        java.util.Map<UUID, BigDecimal> resultado = new java.util.HashMap<>();
        if (productoIds == null || productoIds.isEmpty()) {
            return resultado;
        }
        for (Object[] fila : kardex.ultimosCostos(productoIds)) {
            resultado.put((UUID) fila[0], (BigDecimal) fila[1]);
        }
        return resultado;
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Map<UUID, java.util.Map<UUID, BigDecimal>> costosDeSalida(java.util.Collection<UUID> movimientoIds) {
        java.util.Map<UUID, java.util.Map<UUID, BigDecimal>> resultado = new java.util.HashMap<>();
        if (movimientoIds == null || movimientoIds.isEmpty()) {
            return resultado;
        }
        List<UUID> ids = List.copyOf(new java.util.LinkedHashSet<>(movimientoIds));
        for (int i = 0; i < ids.size(); i += 1000) {
            for (Object[] f : kardex.costosDeSalida(ids.subList(i, Math.min(ids.size(), i + 1000)))) {
                resultado.computeIfAbsent((UUID) f[0], k -> new java.util.HashMap<>()).put((UUID) f[1], (BigDecimal) f[2]);
            }
        }
        return resultado;
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Map<UUID, BigDecimal> stockTotal(java.util.Collection<UUID> productoIds) {
        java.util.Map<UUID, BigDecimal> resultado = new java.util.HashMap<>();
        if (productoIds == null || productoIds.isEmpty()) {
            return resultado;
        }
        for (Object[] f : stock.totales(productoIds)) {
            resultado.put((UUID) f[0], (BigDecimal) f[1]);
        }
        return resultado;
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Map<UUID, BigDecimal> stockPorProductos(java.util.Collection<UUID> productoIds, UUID almacenId) {
        if (almacenId == null) {
            return stockTotal(productoIds);
        }
        java.util.Map<UUID, BigDecimal> resultado = new java.util.HashMap<>();
        if (productoIds == null || productoIds.isEmpty()) {
            return resultado;
        }
        for (Object[] f : stock.totalesEnAlmacenes(productoIds, List.of(almacenId))) {
            resultado.put((UUID) f[0], (BigDecimal) f[1]);
        }
        return resultado;
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Map<UUID, BigDecimal> vendibles(java.util.Collection<UUID> productoIds, UUID almacenId) {
        java.util.Map<UUID, BigDecimal> resultado = new java.util.HashMap<>();
        if (!productoIds.isEmpty()) {
            stock.sinUbicacionDe(productoIds, almacenId).forEach(f -> resultado.put((UUID) f[0], (BigDecimal) f[1]));
        }
        return resultado;
    }

    @Override
    public java.util.Map<UUID, List<OtroLugar>> otrosLugares(java.util.Collection<UUID> productoIds, UUID sedeId,
                                                             UUID almacenId) {
        return consultas.otrosLugares(productoIds, sedeId, almacenId);
    }

    @Override
    public List<Faltante> bajoMinimoEnSede(UUID sedeId) {
        return consultas.bajoMinimoEnSede(sedeId);
    }

    // ---------- Vistas ----------

    private static Set<UUID> ids(List<Linea> lineas) {
        if (lineas == null) return Set.of();
        return lineas.stream().map(Linea::productoId).filter(java.util.Objects::nonNull).collect(Collectors.toSet());
    }

    @Transactional(readOnly = true)
    public MovimientoVista consultar(UUID id) {
        Movimiento m = movimientos.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Movimiento no encontrado"));
        return vista(m, lineasVisibles(m).orElseThrow(() -> ErrorNegocio.noEncontrado("Movimiento no encontrado")));
    }

    /** Líneas de almacenes de las sedes del usuario; vacío si no hay ninguna, también en un movimiento sin líneas. */
    private Optional<List<Kardex>> lineasVisibles(Movimiento m) {
        List<Kardex> lineas = kardex.findByMovimientoIdOrderByIdAsc(m.getId());
        var visibles = consultas.almacenesVisibles();
        if (visibles.isEmpty()) {
            return Optional.of(lineas);
        }
        List<Kardex> propias = lineas.stream().filter(k -> visibles.get().contains(k.getAlmacenId())).toList();
        return propias.isEmpty() ? Optional.empty() : Optional.of(propias);
    }

    MovimientoVista vista(Movimiento m) {
        return vista(m, kardex.findByMovimientoIdOrderByIdAsc(m.getId()));
    }

    private MovimientoVista vista(Movimiento m, List<Kardex> lineas) {
        boolean conCosto = Costos.visibles();
        Map<UUID, ProductoInfo> productos = catalogo.productos(lineas.stream().map(Kardex::getProductoId).toList());
        return new MovimientoVista(m.getId(), m.getTipo(), m.getMotivo(), m.getFecha(), m.getDocumentoRef(),
                m.getObservacion(), m.getRevierteA(), m.isRevertido(), m.getCreadoPor(),
                lineas.stream().map(k -> new LineaVista(k.getProductoId(),
                        productos.containsKey(k.getProductoId()) ? productos.get(k.getProductoId()).codigo() : null,
                        k.getAlmacenId(), k.getUbicacionId(), k.getCantidad(),
                        conCosto ? k.getCostoUnitario() : null, k.getSaldo(),
                        conCosto ? k.getCostoPromedio() : null, k.getCantidadContada(), k.getCantidadSistema())).toList());
    }
}
