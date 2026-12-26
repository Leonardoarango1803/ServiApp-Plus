package pe.gestion.inventario.servicio;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.almacenes.AlmacenesApi;
import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.CatalogoApi.AtributoInfo;
import pe.gestion.catalogo.CatalogoApi.ModeloInfo;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;
import pe.gestion.catalogo.CatalogoApi.ValorVariante;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.inventario.InventarioApi;

/**
 * Stock de un modelo como matriz: el primer atributo en filas, el segundo en columnas y, si hay un tercero, una matriz
 * por cada uno de sus valores. Solo entran los valores que usa alguna variante del modelo.
 */
@Service
public class MatrizStockServicio {

    public static final String ACTIVA = "ACTIVA";
    public static final String INACTIVA = "INACTIVA";
    public static final String NO_EXISTE = "NO_EXISTE";
    public static final String MATRIZ_DEMASIADO_GRANDE = "MATRIZ_DEMASIADO_GRANDE";
    /** Celdas de todas las matrices de un modelo, contando las combinaciones que no existen. */
    public static final int MAX_CELDAS_MATRIZ = 5000;

    /** Valor de un atributo en el encabezado de filas, columnas o matrices. */
    public record Encabezado(String codigo, String nombre) {}

    /** Celda: la variante (si existe), su estado y su stock. */
    public record Celda(String columna, UUID productoId, String codigo, String estado, BigDecimal stock) {}

    public record Fila(Encabezado valor, List<Celda> celdas, BigDecimal total) {}

    /** Una matriz; {@code valor} es el del tercer atributo, o nulo si el modelo tiene menos de tres. */
    public record Matriz(Encabezado valor, List<Encabezado> columnas, List<Fila> filas,
                         List<BigDecimal> totalesColumna, BigDecimal total) {}

    public record MatrizModelo(UUID modeloId, String codigo, String nombre, UUID almacenId, String atributoFilas,
                               String atributoColumnas, String atributoMatrices, List<Matriz> matrices,
                               BigDecimal total) {}

    private final CatalogoApi catalogo;
    private final InventarioApi inventario;
    private final AlmacenesApi almacenes;

    private final SedeConsulta sedes;
    private final ConsultasInventario consultas;

    MatrizStockServicio(CatalogoApi catalogo, InventarioApi inventario, AlmacenesApi almacenes, SedeConsulta sedes,
                        ConsultasInventario consultas) {
        this.sedes = sedes;
        this.consultas = consultas;
        this.catalogo = catalogo;
        this.inventario = inventario;
        this.almacenes = almacenes;
    }

    @Transactional(readOnly = true)
    public MatrizModelo matriz(UUID modeloId, UUID almacenId) {
        ModeloInfo m = catalogo.modelo(modeloId).orElseThrow(() -> ErrorNegocio.noEncontrado("Modelo no encontrado"));
        if (almacenId != null && almacenes.almacen(almacenId).filter(a -> sedes.tieneAcceso(a.sedeId())).isEmpty()) {
            throw ErrorNegocio.validacion("almacenId", "Almacén no encontrado");
        }
        List<ProductoInfo> variantes = m.variantes();
        List<UUID> ids = variantes.stream().map(ProductoInfo::id).toList();
        // Sin almacén, solo suman los almacenes de las sedes del usuario.
        var visibles = almacenId == null ? consultas.almacenesVisibles() : java.util.Optional.<java.util.Set<UUID>>empty();
        Map<UUID, BigDecimal> stock;
        if (visibles.isEmpty()) {
            stock = inventario.stockPorProductos(ids, almacenId);
        } else {
            stock = new java.util.HashMap<>();
            for (UUID alm : visibles.get()) {
                inventario.stockPorProductos(ids, alm).forEach((p, c) -> stock.merge(p, c, BigDecimal::add));
            }
        }

        // Variante por clave de códigos ("M|NEG|…") y valores usados por cada atributo
        List<AtributoInfo> attrs = m.atributos();
        Map<String, ProductoInfo> porClave = new HashMap<>();
        List<Set<String>> usados = new ArrayList<>();
        attrs.forEach(a -> usados.add(new HashSet<>()));
        for (ProductoInfo v : variantes) {
            List<String> codigos = new ArrayList<>();
            for (int i = 0; i < attrs.size(); i++) {
                String atributo = attrs.get(i).codigo();
                String codigo = v.atributos().stream().filter(x -> x.atributo().equals(atributo))
                        .map(ValorVariante::codigo).findFirst().orElse(null);
                codigos.add(codigo);
                usados.get(i).add(codigo);
            }
            porClave.put(String.join("|", codigos), v);
        }
        List<List<Encabezado>> ejes = new ArrayList<>();
        for (int i = 0; i < attrs.size(); i++) {
            Set<String> u = usados.get(i);
            ejes.add(attrs.get(i).valores().stream().filter(x -> u.contains(x.codigo()))
                    .map(x -> new Encabezado(x.codigo(), x.nombre())).toList());
        }
        List<Encabezado> filas = ejes.get(0);
        List<Encabezado> columnas = attrs.size() > 1 ? ejes.get(1) : List.of(new Encabezado(null, null));
        List<Encabezado> matrices = attrs.size() > 2 ? ejes.get(2) : java.util.Collections.singletonList(null);
        long totalCeldas = Math.multiplyExact(Math.multiplyExact((long) filas.size(), (long) columnas.size()),
                (long) matrices.size());
        if (totalCeldas > MAX_CELDAS_MATRIZ) {
            throw ErrorNegocio.regla(MATRIZ_DEMASIADO_GRANDE, "La matriz tendría " + totalCeldas
                    + " celdas; el máximo es " + MAX_CELDAS_MATRIZ).con("celdas", totalCeldas);
        }

        List<Matriz> resultado = new ArrayList<>();
        BigDecimal totalModelo = BigDecimal.ZERO;
        for (Encabezado tercero : matrices) {
            List<Fila> lista = new ArrayList<>();
            BigDecimal[] totalesColumna = new BigDecimal[columnas.size()];
            java.util.Arrays.fill(totalesColumna, BigDecimal.ZERO);
            BigDecimal totalMatriz = BigDecimal.ZERO;
            for (Encabezado fila : filas) {
                List<Celda> celdas = new ArrayList<>();
                BigDecimal totalFila = BigDecimal.ZERO;
                for (int c = 0; c < columnas.size(); c++) {
                    Encabezado col = columnas.get(c);
                    List<String> clave = new ArrayList<>();
                    clave.add(fila.codigo());
                    if (attrs.size() > 1) clave.add(col.codigo());
                    if (tercero != null) clave.add(tercero.codigo());
                    ProductoInfo v = porClave.get(String.join("|", clave));
                    if (v == null) {
                        celdas.add(new Celda(col.codigo(), null, null, NO_EXISTE, BigDecimal.ZERO));
                        continue;
                    }
                    BigDecimal s = stock.getOrDefault(v.id(), BigDecimal.ZERO);
                    celdas.add(new Celda(col.codigo(), v.id(), v.codigo(), v.activo() ? ACTIVA : INACTIVA, s));
                    totalFila = totalFila.add(s);
                    totalesColumna[c] = totalesColumna[c].add(s);
                }
                lista.add(new Fila(fila, celdas, totalFila));
                totalMatriz = totalMatriz.add(totalFila);
            }
            resultado.add(new Matriz(tercero, columnas, lista, List.of(totalesColumna), totalMatriz));
            totalModelo = totalModelo.add(totalMatriz);
        }
        return new MatrizModelo(m.id(), m.codigo(), m.nombre(), almacenId, attrs.get(0).codigo(),
                attrs.size() > 1 ? attrs.get(1).codigo() : null, attrs.size() > 2 ? attrs.get(2).codigo() : null,
                resultado, totalModelo);
    }
}
