package pe.gestion.tiendaweb.web;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.tiendaweb.servicio.ConfiguracionServicio;
import pe.gestion.tiendaweb.servicio.ConfiguracionServicio.BannerDatos;
import pe.gestion.tiendaweb.servicio.ConfiguracionServicio.BannerVista;
import pe.gestion.tiendaweb.servicio.ConfiguracionServicio.Datos;
import pe.gestion.tiendaweb.servicio.ConfiguracionServicio.PublicacionDatos;
import pe.gestion.tiendaweb.servicio.ConfiguracionServicio.PublicadoVista;
import pe.gestion.tiendaweb.servicio.ConfiguracionServicio.RecojoVista;
import pe.gestion.tiendaweb.servicio.ConfiguracionServicio.Vista;
import pe.gestion.tiendaweb.servicio.ConfiguracionServicio.ZonaDatos;
import pe.gestion.tiendaweb.servicio.ConfiguracionServicio.ZonaVista;
import pe.gestion.tiendaweb.servicio.GestionPedidosServicio;
import pe.gestion.tiendaweb.servicio.GestionPedidosServicio.RechazoResumen;
import pe.gestion.tiendaweb.servicio.GestionPedidosServicio.TelefonoVista;

/** Configuración de la tienda web (módulo TIENDA_WEB). */
@RestController
@RequestMapping("/api/v1/tienda-web")
@RequiereModulo(Modulos.TIENDA_WEB)
@Tag(name = "Tienda web")
class ConfiguracionTiendaController {

    private static final String CONFIGURAR = "hasAuthority('TIENDA_WEB:CONFIGURAR')";
    private static final String PEDIDOS = "hasAuthority('TIENDA_WEB:PEDIDOS')";

    record EstadoSolicitud(@NotNull Boolean publicada) {}

    record RecojoSolicitud(@NotNull UUID almacenId) {}

    record BloqueoSolicitud(String telefono, String motivo) {}

    private final ConfiguracionServicio configuracion;
    private final GestionPedidosServicio pedidos;

    ConfiguracionTiendaController(ConfiguracionServicio configuracion, GestionPedidosServicio pedidos) {
        this.configuracion = configuracion;
        this.pedidos = pedidos;
    }

    @GetMapping
    @PreAuthorize(CONFIGURAR)
    @Operation(summary = "Configuración de la tienda web: datos, canales, apariencia, entregas y estado")
    public Vista consultar() {
        return configuracion.consultar();
    }

    @PutMapping
    @PreAuthorize(CONFIGURAR)
    @Operation(summary = "Configura la dirección, los datos, los canales, los medios de pago, la reserva, la disponibilidad y los topes")
    public Vista configurar(@RequestBody Datos d) {
        return configuracion.configurar(d);
    }

    @PatchMapping("/estado")
    @PreAuthorize(CONFIGURAR)
    @Operation(summary = "Publica o despublica la tienda; publicar exige dirección, nombre, canal, medio de pago, entrega y productos (422 TIENDA_INCOMPLETA)")
    public Vista cambiarEstado(@Valid @RequestBody EstadoSolicitud s) {
        return configuracion.cambiarEstado(s.publicada());
    }

    // ---------- Apariencia ----------

    @PutMapping(path = "/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(CONFIGURAR)
    @Operation(summary = "Sube el logo: JPEG, PNG o WebP de hasta 1 MB")
    public Vista cambiarLogo(@RequestParam("archivo") MultipartFile archivo) throws IOException {
        return configuracion.cambiarLogo(archivo.getBytes());
    }

    @DeleteMapping("/logo")
    @PreAuthorize(CONFIGURAR)
    @Operation(summary = "Quita el logo")
    public Vista quitarLogo() {
        return configuracion.quitarLogo();
    }

    @PostMapping(path = "/banners", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(CONFIGURAR)
    @Operation(summary = "Crea un banner con imagen (hasta 5), título, enlace a una categoría o modelo, orden y vigencia")
    public BannerVista crearBanner(@RequestParam("archivo") MultipartFile archivo,
                                   @RequestParam(required = false) String titulo,
                                   @RequestParam(required = false) UUID categoriaId,
                                   @RequestParam(required = false) UUID modeloId,
                                   @RequestParam(required = false) Integer orden,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) throws IOException {
        return configuracion.crearBanner(archivo.getBytes(),
                new BannerDatos(titulo, categoriaId, modeloId, orden, desde, hasta));
    }

    @PutMapping("/banners/{bannerId}")
    @PreAuthorize(CONFIGURAR)
    @Operation(summary = "Cambia el título, el enlace, el orden o la vigencia de un banner")
    public BannerVista actualizarBanner(@PathVariable UUID bannerId, @RequestBody BannerDatos d) {
        return configuracion.actualizarBanner(bannerId, d);
    }

    @DeleteMapping("/banners/{bannerId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(CONFIGURAR)
    @Operation(summary = "Elimina un banner")
    public void eliminarBanner(@PathVariable UUID bannerId) {
        configuracion.eliminarBanner(bannerId);
    }

    // ---------- Entregas ----------

    @PutMapping("/recojos/{sedeId}")
    @PreAuthorize(CONFIGURAR)
    @Operation(summary = "Habilita el recojo en la sede, con el almacén del que salen sus pedidos")
    public RecojoVista habilitarRecojo(@PathVariable UUID sedeId, @Valid @RequestBody RecojoSolicitud s) {
        return configuracion.habilitarRecojo(sedeId, s.almacenId());
    }

    @DeleteMapping("/recojos/{sedeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(CONFIGURAR)
    @Operation(summary = "Quita el recojo en la sede")
    public void quitarRecojo(@PathVariable UUID sedeId) {
        configuracion.quitarRecojo(sedeId);
    }

    @PostMapping("/zonas")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(CONFIGURAR)
    @Operation(summary = "Crea una zona de delivery con costo de envío, pedido mínimo opcional, sede y almacén")
    public ZonaVista crearZona(@RequestBody ZonaDatos d) {
        return configuracion.crearZona(d);
    }

    @PutMapping("/zonas/{zonaId}")
    @PreAuthorize(CONFIGURAR)
    @Operation(summary = "Cambia una zona de delivery; activo=false la deja fuera de la tienda")
    public ZonaVista actualizarZona(@PathVariable UUID zonaId, @RequestBody ZonaDatos d) {
        return configuracion.actualizarZona(zonaId, d);
    }

    // ---------- Productos publicados ----------

    @GetMapping("/publicaciones")
    @PreAuthorize(CONFIGURAR)
    @Operation(summary = "Productos y modelos publicados, con sus variantes excluidas")
    public List<PublicadoVista> publicados() {
        return configuracion.publicados();
    }

    @PutMapping("/productos/{productoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(CONFIGURAR)
    @Operation(summary = "Publica un producto suelto con su descripción web, orden y destacado")
    public void publicarProducto(@PathVariable UUID productoId, @RequestBody(required = false) PublicacionDatos d) {
        configuracion.publicarProducto(productoId, d);
    }

    @DeleteMapping("/productos/{productoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(CONFIGURAR)
    @Operation(summary = "Despublica un producto")
    public void despublicarProducto(@PathVariable UUID productoId) {
        configuracion.despublicarProducto(productoId);
    }

    @PostMapping("/categorias/{categoriaId}/publicacion")
    @PreAuthorize(CONFIGURAR)
    @Operation(summary = "Publica los productos activos de la categoría y sus subcategorías; devuelve cuántos")
    public Map<String, Integer> publicarCategoria(@PathVariable UUID categoriaId) {
        return Map.of("publicados", configuracion.publicarCategoria(categoriaId));
    }

    @PutMapping("/modelos/{modeloId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(CONFIGURAR)
    @Operation(summary = "Publica un modelo: sus variantes activas, también las que se generen después")
    public void publicarModelo(@PathVariable UUID modeloId, @RequestBody(required = false) PublicacionDatos d) {
        configuracion.publicarModelo(modeloId, d);
    }

    @DeleteMapping("/modelos/{modeloId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(CONFIGURAR)
    @Operation(summary = "Despublica un modelo")
    public void despublicarModelo(@PathVariable UUID modeloId) {
        configuracion.despublicarModelo(modeloId);
    }

    @PutMapping("/modelos/{modeloId}/exclusiones/{productoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(CONFIGURAR)
    @Operation(summary = "Excluye una variante del modelo publicado")
    public void excluirVariante(@PathVariable UUID modeloId, @PathVariable UUID productoId) {
        configuracion.excluirVariante(modeloId, productoId);
    }

    @DeleteMapping("/modelos/{modeloId}/exclusiones/{productoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(CONFIGURAR)
    @Operation(summary = "Vuelve a incluir una variante excluida")
    public void incluirVariante(@PathVariable UUID modeloId, @PathVariable UUID productoId) {
        configuracion.incluirVariante(modeloId, productoId);
    }

    // ---------- Antiabuso ----------

    @GetMapping("/telefonos-bloqueados")
    @PreAuthorize(PEDIDOS)
    @Operation(summary = "Teléfonos que no pueden registrar pedidos en la tienda")
    public List<TelefonoVista> bloqueados() {
        return pedidos.bloqueados();
    }

    @PostMapping("/telefonos-bloqueados")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(PEDIDOS)
    @Operation(summary = "Bloquea un teléfono con un motivo")
    public TelefonoVista bloquear(@RequestBody BloqueoSolicitud s) {
        return pedidos.bloquear(s.telefono(), s.motivo());
    }

    @DeleteMapping("/telefonos-bloqueados/{telefono}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(PEDIDOS)
    @Operation(summary = "Desbloquea un teléfono")
    public void desbloquear(@PathVariable String telefono) {
        pedidos.desbloquear(telefono);
    }

    @GetMapping("/rechazos")
    @PreAuthorize(PEDIDOS)
    @Operation(summary = "Rechazos por abuso de las últimas 24 horas, por motivo y sin IPs")
    public List<RechazoResumen> rechazos() {
        return pedidos.rechazos();
    }
}
