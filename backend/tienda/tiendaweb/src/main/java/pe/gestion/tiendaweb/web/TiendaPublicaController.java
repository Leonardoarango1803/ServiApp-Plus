package pe.gestion.tiendaweb.web;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import pe.gestion.compartido.api.Pagina;
import pe.gestion.compartido.archivos.RespuestaImagen;
import pe.gestion.tiendaweb.proteccion.LimitadorPublico;
import pe.gestion.tiendaweb.servicio.CalculoServicio.Calculo;
import pe.gestion.tiendaweb.servicio.CatalogoPublicoServicio;
import pe.gestion.tiendaweb.servicio.CatalogoPublicoServicio.ArticuloPublico;
import pe.gestion.tiendaweb.servicio.CatalogoPublicoServicio.CategoriaPublica;
import pe.gestion.tiendaweb.servicio.CatalogoPublicoServicio.DetalleModelo;
import pe.gestion.tiendaweb.servicio.CatalogoPublicoServicio.DetalleProducto;
import pe.gestion.tiendaweb.servicio.CatalogoPublicoServicio.Imagen;
import pe.gestion.tiendaweb.servicio.CatalogoPublicoServicio.TiendaPublica;
import pe.gestion.tiendaweb.servicio.Ciclo.PedidoPublico;
import pe.gestion.tiendaweb.servicio.PedidosPublicosServicio;
import pe.gestion.tiendaweb.servicio.PedidosPublicosServicio.Carrito;
import pe.gestion.tiendaweb.servicio.PedidosPublicosServicio.Registro;
import pe.gestion.tiendaweb.servicio.PedidosPublicosServicio.Respuesta;

/**
 * Tienda web pública, sin cuenta. La empresa sale de la dirección ({@code slug}), que resuelve el filtro de empresa:
 * si la tienda no está disponible responde 404 TIENDA_NO_DISPONIBLE antes de llegar aquí. Cualquier token se ignora.
 */
@RestController
@RequestMapping("/api/v1/publico/tiendas/{slug}")
@Tag(name = "Tienda web pública")
class TiendaPublicaController {

    record CodigoSolicitud(String codigo) {}

    private final CatalogoPublicoServicio catalogo;
    private final PedidosPublicosServicio pedidos;
    private final LimitadorPublico limitador;

    TiendaPublicaController(CatalogoPublicoServicio catalogo, PedidosPublicosServicio pedidos, LimitadorPublico limitador) {
        this.catalogo = catalogo;
        this.pedidos = pedidos;
        this.limitador = limitador;
    }

    private static ResponseEntity<byte[]> imagen(Imagen i) {
        return RespuestaImagen.de(i.tipo(), i.sha256(), i.contenido(), true);
    }

    @GetMapping
    @Operation(summary = "Datos de la tienda: nombre, horario, canales, apariencia, entregas, medios de pago, banners vigentes y clave del captcha")
    public TiendaPublica tienda(@PathVariable String slug, HttpServletRequest req) {
        limitador.consulta(req.getRemoteAddr());
        return catalogo.tienda();
    }

    @GetMapping("/categorias")
    @Operation(summary = "Categorías con productos publicados")
    public List<CategoriaPublica> categorias(@PathVariable String slug, HttpServletRequest req) {
        limitador.consulta(req.getRemoteAddr());
        return catalogo.categorias();
    }

    @GetMapping("/productos")
    @Operation(summary = "Productos publicados, paginados; cada modelo es un solo artículo. Busca sin tildes; la disponibilidad es la de la entrega (sedeId o zonaId)")
    public Pagina<ArticuloPublico> productos(@PathVariable String slug,
                                             @RequestParam(required = false) UUID categoriaId,
                                             @RequestParam(required = false) String q,
                                             @RequestParam(required = false) Boolean destacados,
                                             @RequestParam(required = false) UUID sedeId,
                                             @RequestParam(required = false) UUID zonaId,
                                             @RequestParam(defaultValue = "0") int pagina,
                                             @RequestParam(defaultValue = "24") int tamano,
                                             HttpServletRequest req) {
        limitador.consulta(req.getRemoteAddr());
        return catalogo.articulos(categoriaId, q, destacados, sedeId, zonaId, pagina, tamano);
    }

    @GetMapping("/productos/{productoId}")
    @Operation(summary = "Producto publicado con fotos, precio vigente y disponibilidad")
    public DetalleProducto producto(@PathVariable String slug, @PathVariable UUID productoId,
                                    @RequestParam(required = false) UUID sedeId,
                                    @RequestParam(required = false) UUID zonaId, HttpServletRequest req) {
        limitador.consulta(req.getRemoteAddr());
        return catalogo.producto(productoId, sedeId, zonaId);
    }

    @GetMapping("/modelos/{modeloId}")
    @Operation(summary = "Modelo publicado con sus atributos y el precio y la disponibilidad de cada combinación")
    public DetalleModelo modelo(@PathVariable String slug, @PathVariable UUID modeloId,
                                @RequestParam(required = false) UUID sedeId,
                                @RequestParam(required = false) UUID zonaId, HttpServletRequest req) {
        limitador.consulta(req.getRemoteAddr());
        return catalogo.modelo(modeloId, sedeId, zonaId);
    }

    @GetMapping("/campanas/{codigo}")
    @Operation(summary = "Campaña activa: nombre, descripción, banner, destacados con sus precios vigentes y promociones vigentes; 404 fuera de su vigencia")
    public CatalogoPublicoServicio.CampanaPagina campana(@PathVariable String slug, @PathVariable String codigo,
                                                         @RequestParam(required = false) UUID sedeId,
                                                         @RequestParam(required = false) UUID zonaId,
                                                         HttpServletRequest req) {
        limitador.consulta(req.getRemoteAddr());
        return catalogo.campana(codigo, sedeId, zonaId);
    }

    @GetMapping("/campanas/{codigo}/banner")
    public ResponseEntity<byte[]> bannerCampana(@PathVariable String slug, @PathVariable String codigo,
                                                HttpServletRequest req) {
        limitador.imagen(req.getRemoteAddr());
        return imagen(catalogo.bannerCampana(codigo));
    }

    @GetMapping("/fotos/{fotoId}")
    @Operation(summary = "Foto de un producto publicado")
    public ResponseEntity<byte[]> foto(@PathVariable String slug, @PathVariable UUID fotoId, HttpServletRequest req) {
        limitador.imagen(req.getRemoteAddr());
        return imagen(catalogo.foto(fotoId));
    }

    @GetMapping("/logo")
    @Operation(summary = "Logo de la tienda")
    public ResponseEntity<byte[]> logo(@PathVariable String slug, HttpServletRequest req) {
        limitador.imagen(req.getRemoteAddr());
        return imagen(catalogo.logo());
    }

    @GetMapping("/banners/{bannerId}/imagen")
    @Operation(summary = "Imagen de un banner vigente")
    public ResponseEntity<byte[]> banner(@PathVariable String slug, @PathVariable UUID bannerId,
                                         HttpServletRequest req) {
        limitador.imagen(req.getRemoteAddr());
        return imagen(catalogo.banner(bannerId));
    }

    @PostMapping("/calculo-carrito")
    @Operation(summary = "Calcula el carrito sin guardarlo: precios, promociones, disponibilidad, cupón, envío, total y pedido mínimo")
    public Calculo calcular(@PathVariable String slug, @RequestBody Carrito c, HttpServletRequest req) {
        limitador.consulta(req.getRemoteAddr());
        return pedidos.calcularCarrito(c);
    }

    @PostMapping("/pedidos")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Registra un pedido por WHATSAPP o WEB; exige Idempotency-Key y el token del captcha")
    public Respuesta registrar(@PathVariable String slug, @RequestBody Registro r,
                               @RequestHeader(value = "Idempotency-Key", required = false) String clave,
                               HttpServletRequest req) {
        return pedidos.registrar(r, clave, req.getRemoteAddr());
    }

    @GetMapping("/pedidos/{numero}")
    @Operation(summary = "Seguimiento del pedido con su código; 404 si el número o el código no coinciden")
    public PedidoPublico seguimiento(@PathVariable String slug, @PathVariable String numero,
                                     @RequestParam(required = false) String codigo, HttpServletRequest req) {
        limitador.consulta(req.getRemoteAddr());
        return pedidos.seguimiento(numero, codigo, req.getRemoteAddr());
    }

    @GetMapping("/pedidos/{numero}/pago")
    @Operation(summary = "Retorno del cliente desde la pasarela: consulta el cobro y muestra el pedido con su pago")
    public PedidoPublico retornoPago(@PathVariable String slug, @PathVariable String numero,
                                     @RequestParam(required = false) String codigo, HttpServletRequest req) {
        limitador.consulta(req.getRemoteAddr());
        return pedidos.retornoPago(numero, codigo, req.getRemoteAddr());
    }

    @PostMapping("/pedidos/{numero}/cancelacion")
    @Operation(summary = "El cliente cancela su pedido mientras está PENDIENTE (409 PEDIDO_NO_CANCELABLE en otro estado)")
    public PedidoPublico cancelar(@PathVariable String slug, @PathVariable String numero,
                                  @RequestBody CodigoSolicitud s, HttpServletRequest req) {
        limitador.consulta(req.getRemoteAddr());
        return pedidos.cancelarPorCliente(numero, s == null ? null : s.codigo(), req.getRemoteAddr());
    }
}
