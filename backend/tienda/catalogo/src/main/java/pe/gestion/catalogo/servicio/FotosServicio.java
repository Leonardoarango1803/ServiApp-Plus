package pe.gestion.catalogo.servicio;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import pe.gestion.catalogo.FotosApi;
import pe.gestion.catalogo.datos.ProductoFoto;
import pe.gestion.catalogo.datos.RepositoriosCatalogo.ProductoFotoRepositorio;
import pe.gestion.catalogo.datos.RepositoriosCatalogo.ProductoRepositorio;
import pe.gestion.compartido.archivos.AlmacenArchivos;
import pe.gestion.compartido.archivos.Imagenes;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.contexto.ContextoEmpresa;

/**
 * Fotos de productos: hasta 5 por producto, JPEG, PNG o WebP de hasta 2 MB y de 200 a 4000 píxeles por lado. El
 * tipo se detecta por el contenido y la ruta la arma el servidor.
 */
@Service
public class FotosServicio implements FotosApi {

    public static final int MAX_FOTOS = 5;
    public static final long MAX_BYTES = 2L * 1024 * 1024;
    public static final int MIN_LADO = 200;
    public static final int MAX_LADO = 4000;

    public record FotoVista(UUID id, UUID productoId, int orden, String tipo, int tamano, int ancho, int alto) {
        static FotoVista de(ProductoFoto f) {
            return new FotoVista(f.getId(), f.getProductoId(), f.getOrden(), f.getTipo(), f.getTamano(),
                    f.getAncho(), f.getAlto());
        }
    }

    private final ProductoFotoRepositorio fotos;
    private final ProductoRepositorio productos;
    private final AlmacenArchivos archivos;

    FotosServicio(ProductoFotoRepositorio fotos, ProductoRepositorio productos, AlmacenArchivos archivos) {
        this.fotos = fotos;
        this.productos = productos;
        this.archivos = archivos;
    }

    private void exigirProducto(UUID productoId) {
        if (!productos.existsById(productoId)) {
            throw ErrorNegocio.noEncontrado("Producto no encontrado");
        }
    }

    @Transactional(readOnly = true)
    public List<FotoVista> listar(UUID productoId) {
        exigirProducto(productoId);
        return fotos.findByProductoIdOrderByOrdenAsc(productoId).stream().map(FotoVista::de).toList();
    }

    @Transactional
    public FotoVista subir(UUID productoId, byte[] contenido) {
        exigirProducto(productoId);
        Imagenes.Imagen img = Imagenes.validar(contenido, MAX_BYTES, MIN_LADO, MAX_LADO, "archivo");
        // Dos subidas a la vez al mismo producto se esperan antes de contar (cambio proteger-reversion-chat-y-avisos).
        productos.bloquear(productoId);
        List<ProductoFoto> actuales = fotos.findByProductoIdOrderByOrdenAsc(productoId);
        if (actuales.size() >= MAX_FOTOS) {
            throw ErrorNegocio.regla("LIMITE_FOTOS", "Un producto admite hasta " + MAX_FOTOS + " fotos");
        }
        String ruta = archivos.guardar(ContextoEmpresa.requerida(), "productos", img.extension(), contenido);
        alRevertir(() -> archivos.eliminar(ruta));
        ProductoFoto f = fotos.save(new ProductoFoto(productoId, actuales.size() + 1, img.tipo(), img.tamano(),
                img.ancho(), img.alto(), ruta, img.sha256()));
        return FotoVista.de(f);
    }

    /** Reordena las fotos: la lista debe tener exactamente las fotos del producto; la primera queda como principal. */
    @Transactional
    public List<FotoVista> ordenar(UUID productoId, List<UUID> orden) {
        exigirProducto(productoId);
        List<ProductoFoto> actuales = fotos.findByProductoIdOrderByOrdenAsc(productoId);
        Map<UUID, ProductoFoto> porId = new LinkedHashMap<>();
        actuales.forEach(f -> porId.put(f.getId(), f));
        if (orden == null || orden.size() != actuales.size() || !porId.keySet().containsAll(orden)
                || orden.stream().distinct().count() != orden.size()) {
            throw ErrorNegocio.validacion("orden", "Indica todas las fotos del producto, una vez cada una");
        }
        List<FotoVista> r = new ArrayList<>();
        for (int i = 0; i < orden.size(); i++) {
            ProductoFoto f = porId.get(orden.get(i));
            f.setOrden(i + 1);
            r.add(FotoVista.de(f));
        }
        return r;
    }

    @Transactional
    public void eliminar(UUID productoId, UUID fotoId) {
        ProductoFoto f = fotos.findById(fotoId).filter(x -> x.getProductoId().equals(productoId))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Foto no encontrada"));
        fotos.delete(f);
        fotos.flush();
        int i = 1;
        for (ProductoFoto otra : fotos.findByProductoIdOrderByOrdenAsc(productoId)) {
            otra.setOrden(i++);
        }
        String ruta = f.getRuta();
        alConfirmar(() -> archivos.eliminar(ruta));
    }

    /** Foto del producto con su contenido; 404 si no es del producto. */
    @Transactional(readOnly = true)
    public FotoArchivo descargar(UUID productoId, UUID fotoId) {
        return archivo(fotoId).filter(a -> a.info().productoId().equals(productoId))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Foto no encontrada"));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, List<FotoInfo>> fotos(Collection<UUID> productoIds) {
        Map<UUID, List<FotoInfo>> r = new LinkedHashMap<>();
        if (productoIds.isEmpty()) return r;
        for (ProductoFoto f : fotos.findByProductoIdInOrderByOrdenAsc(productoIds)) {
            r.computeIfAbsent(f.getProductoId(), k -> new ArrayList<>()).add(info(f));
        }
        return r;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<FotoArchivo> archivo(UUID fotoId) {
        return fotos.findById(fotoId).flatMap(f -> archivos.abrir(f.getRuta()).map(c -> new FotoArchivo(info(f), c)));
    }

    private static FotoInfo info(ProductoFoto f) {
        return new FotoInfo(f.getId(), f.getProductoId(), f.getOrden(), f.getTipo(), f.getSha256());
    }

    private static void alConfirmar(Runnable r) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    r.run();
                }
            });
        } else {
            r.run();
        }
    }

    private static void alRevertir(Runnable r) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) r.run();
                }
            });
        }
    }
}
