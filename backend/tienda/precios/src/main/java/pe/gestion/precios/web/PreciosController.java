package pe.gestion.precios.web;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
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

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.catalogo.CatalogoApi.CambioPrecio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.precios.servicio.LotesServicio;
import pe.gestion.precios.servicio.LotesServicio.LoteDatos;
import pe.gestion.precios.servicio.LotesServicio.ResultadoLote;
import pe.gestion.precios.servicio.MargenesServicio;
import pe.gestion.precios.servicio.MargenesServicio.Configuracion;
import pe.gestion.precios.servicio.MargenesServicio.ConfiguracionDatos;
import pe.gestion.precios.servicio.MargenesServicio.MargenDatos;
import pe.gestion.precios.servicio.MargenesServicio.MargenVista;
import pe.gestion.precios.servicio.PreciosServicio;
import pe.gestion.precios.servicio.PreciosServicio.CambioDatos;
import pe.gestion.precios.servicio.PreciosServicio.MargenBajo;
import pe.gestion.precios.servicio.PreciosServicio.ProductoPrecio;

/** Precio base, historial, cambios programados y en lote, márgenes objetivo y productos con margen bajo. */
@RestController
@RequestMapping("/api/v1/precios")
@RequiereModulo(Modulos.PRECIOS)
@Tag(name = "Precios")
class PreciosController {

    private final PreciosServicio precios;
    private final MargenesServicio margenes;
    private final LotesServicio lotes;

    PreciosController(PreciosServicio precios, MargenesServicio margenes, LotesServicio lotes) {
        this.precios = precios;
        this.margenes = margenes;
        this.lotes = lotes;
    }

    @GetMapping("/productos/{id}")
    @PreAuthorize("hasAuthority('PRECIOS:VER')")
    @Operation(summary = "Precio, costos, margen real y objetivo, precio sugerido y cambios programados")
    public ProductoPrecio producto(@PathVariable UUID id) {
        return precios.consultar(id);
    }

    @GetMapping("/productos/{id}/historial")
    @PreAuthorize("hasAuthority('PRECIOS:VER')")
    @Operation(summary = "Cambios del precio, del más reciente al más antiguo; con sedeId, solo los de esa sede")
    public List<CambioPrecio> historial(@PathVariable UUID id, @RequestParam(required = false) UUID sedeId) {
        return precios.historial(id, sedeId);
    }

    @PutMapping("/productos/{id}")
    @PreAuthorize("hasAuthority('PRECIOS:CAMBIAR')")
    @Operation(summary = "Cambia el precio base ya (sin fecha o con la de hoy) o lo programa para una fecha futura")
    public ProductoPrecio cambiar(@PathVariable UUID id, @RequestBody CambioDatos datos) {
        return precios.cambiar(id, datos);
    }

    @DeleteMapping("/programados/{id}")
    @PreAuthorize("hasAuthority('PRECIOS:CAMBIAR')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Cancela un cambio de precio programado pendiente")
    public void cancelar(@PathVariable UUID id) {
        precios.cancelar(id);
    }

    @PostMapping("/lotes/simulacion")
    @PreAuthorize("hasAuthority('PRECIOS:CAMBIAR')")
    @Operation(summary = "Simula un cambio en lote por categoría o lista, con porcentaje o precio sugerido")
    public ResultadoLote simular(@RequestBody LoteDatos datos) {
        return lotes.simular(datos);
    }

    @PostMapping("/lotes")
    @PreAuthorize("hasAuthority('PRECIOS:CAMBIAR')")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Aplica un cambio en lote, inmediato o programado")
    public ResultadoLote aplicar(@RequestBody LoteDatos datos) {
        return lotes.aplicar(datos);
    }

    @GetMapping("/margenes")
    @PreAuthorize("hasAuthority('PRECIOS:VER')")
    @Operation(summary = "Margen de la empresa, base de costo, redondeo y márgenes por categoría y producto")
    public Configuracion margenes() {
        return margenes.consultar();
    }

    @PutMapping("/margenes")
    @PreAuthorize("hasAuthority('PRECIOS:CAMBIAR')")
    @Operation(summary = "Cambia el margen de la empresa, la base de costo (PROMEDIO o ULTIMA_COMPRA) o el redondeo")
    public Configuracion actualizarMargenes(@RequestBody ConfiguracionDatos datos) {
        return margenes.actualizar(datos);
    }

    @PutMapping("/margenes/categorias/{id}")
    @PreAuthorize("hasAuthority('PRECIOS:CAMBIAR')")
    @Operation(summary = "Fija el margen objetivo de una categoría (sus subcategorías lo heredan)")
    public MargenVista margenCategoria(@PathVariable UUID id, @RequestBody MargenDatos datos) {
        return margenes.fijarCategoria(id, datos);
    }

    @DeleteMapping("/margenes/categorias/{id}")
    @PreAuthorize("hasAuthority('PRECIOS:CAMBIAR')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void quitarMargenCategoria(@PathVariable UUID id) {
        margenes.quitarCategoria(id);
    }

    @PutMapping("/margenes/productos/{id}")
    @PreAuthorize("hasAuthority('PRECIOS:CAMBIAR')")
    @Operation(summary = "Fija el margen objetivo de un producto")
    public MargenVista margenProducto(@PathVariable UUID id, @RequestBody MargenDatos datos) {
        return margenes.fijarProducto(id, datos);
    }

    @DeleteMapping("/margenes/productos/{id}")
    @PreAuthorize("hasAuthority('PRECIOS:CAMBIAR')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void quitarMargenProducto(@PathVariable UUID id) {
        margenes.quitarProducto(id);
    }

    @GetMapping("/margen-bajo")
    @PreAuthorize("hasAuthority('PRECIOS:VER')")
    @Operation(summary = "Productos activos con margen real menor que su objetivo, de mayor a menor brecha")
    public List<MargenBajo> margenBajo(@RequestParam(required = false) UUID categoriaId,
                                       @RequestParam(required = false) UUID sedeId) {
        return precios.margenBajo(categoriaId, sedeId);
    }
}
