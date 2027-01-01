package pe.gestion.compras.web;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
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
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import pe.gestion.compartido.api.Pagina;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.compras.servicio.RecepcionesServicio;
import pe.gestion.compras.servicio.RecepcionesServicio.RecepcionVista;

/** Recepción de mercadería: encomienda o entrega directa, llegada, gastos, conteo, visto bueno e ingreso al stock. */
@RestController
@RequestMapping("/api/v1/compras/recepciones")
@RequiereModulo(Modulos.COMPRAS)
@Tag(name = "Recepción de mercadería")
class RecepcionesController {

    record Nota(String nota) {}

    record NotaObligatoria(@NotBlank String nota) {}

    record Anulacion(@NotBlank String motivo, UUID cajaId) {}

    record LlegadaEsperada(LocalDate llegadaEsperada) {}

    record Vinculos(List<RecepcionesServicio.Vinculo> vinculos) {}

    private final RecepcionesServicio recepciones;

    RecepcionesController(RecepcionesServicio recepciones) {
        this.recepciones = recepciones;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyAuthority('COMPRAS:GESTIONAR', 'COMPRAS:RECIBIR')")
    @Operation(summary = "Registra una encomienda (agencia, guía, bultos, tienda o terminal) o una entrega directa, "
            + "con lo que se espera recibir: compras, un pedido o líneas a mano")
    public RecepcionVista registrar(@RequestBody RecepcionesServicio.RecepcionDatos d) {
        return recepciones.registrar(d);
    }

    @PutMapping("/{id}/llegada-esperada")
    @PreAuthorize("hasAnyAuthority('COMPRAS:GESTIONAR', 'COMPRAS:RECIBIR')")
    @Operation(summary = "Cambia o quita la fecha esperada de llegada de una recepción en camino o en el terminal")
    public RecepcionVista cambiarLlegadaEsperada(@PathVariable UUID id,
                                                 @RequestBody(required = false) LlegadaEsperada d) {
        return recepciones.cambiarLlegadaEsperada(id, d == null ? null : d.llegadaEsperada());
    }

    @PostMapping("/{id}/contenido")
    @PreAuthorize("hasAnyAuthority('COMPRAS:GESTIONAR', 'COMPRAS:RECIBIR')")
    public RecepcionVista agregarContenido(@PathVariable UUID id, @RequestBody RecepcionesServicio.ContenidoDatos d) {
        return recepciones.agregarContenido(id, d);
    }

    @PostMapping("/{id}/llegada-terminal")
    @PreAuthorize("hasAuthority('COMPRAS:RECIBIR')")
    public RecepcionVista llegadaTerminal(@PathVariable UUID id, @RequestBody(required = false) Nota n) {
        return recepciones.llegadaTerminal(id, n == null ? null : n.nota());
    }

    @PostMapping("/{id}/llegada-tienda")
    @PreAuthorize("hasAuthority('COMPRAS:RECIBIR')")
    @Operation(summary = "Registra la llegada a la tienda con los bultos recibidos")
    public RecepcionVista llegadaTienda(@PathVariable UUID id,
                                        @RequestBody(required = false) RecepcionesServicio.LlegadaDatos d) {
        return recepciones.llegadaTienda(id, d);
    }

    @PostMapping("/{id}/gastos")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('COMPRAS:RECIBIR')")
    @Operation(summary = "Registra un gasto de la recepción (flete, pasajes) pagado desde la caja o por fuera")
    public RecepcionVista registrarGasto(@PathVariable UUID id, @RequestBody RecepcionesServicio.GastoDatos d) {
        return recepciones.registrarGasto(id, d);
    }

    @PostMapping("/gastos/{gastoId}/anulacion")
    @PreAuthorize("hasAuthority('COMPRAS:RECIBIR')")
    public RecepcionVista anularGasto(@PathVariable UUID gastoId, @Valid @RequestBody Anulacion a) {
        return recepciones.anularGasto(gastoId, a.motivo(), a.cajaId());
    }

    @PutMapping("/{id}/conteo")
    @PreAuthorize("hasAuthority('COMPRAS:RECIBIR')")
    @Operation(summary = "Guarda el conteo por partes (\"12+14\"), agrega lo que llegó sin esperarse o lo quita")
    public RecepcionVista guardarConteo(@PathVariable UUID id, @RequestBody RecepcionesServicio.ConteoDatos d) {
        return recepciones.guardarConteo(id, d);
    }

    @PostMapping("/{id}/conteo/fin")
    @PreAuthorize("hasAuthority('COMPRAS:RECIBIR')")
    @Operation(summary = "Termina el conteo; la recepción queda por aprobar (o se aprueba sola si "
            + "APROBACION_RECEPCION es falso)")
    public RecepcionVista terminarConteo(@PathVariable UUID id) {
        return recepciones.terminarConteo(id);
    }

    @PostMapping("/{id}/observacion")
    @PreAuthorize("hasAuthority('COMPRAS:APROBAR')")
    @Operation(summary = "Devuelve el conteo para revisarlo, con una nota")
    public RecepcionVista observar(@PathVariable UUID id, @Valid @RequestBody NotaObligatoria n) {
        return recepciones.observar(id, n.nota());
    }

    @PostMapping("/{id}/vinculos")
    @PreAuthorize("hasAuthority('COMPRAS:APROBAR')")
    @Operation(summary = "Vincula líneas sin producto a productos del catálogo antes de aprobar")
    public RecepcionVista vincular(@PathVariable UUID id, @RequestBody Vinculos v) {
        return recepciones.vincular(id, v.vinculos());
    }

    @PostMapping("/{id}/aprobacion")
    @PreAuthorize("hasAuthority('COMPRAS:APROBAR')")
    @Operation(summary = "Da el visto bueno: lo contado entra al stock y los faltantes elegidos pasan a la lista")
    public RecepcionVista aprobar(@PathVariable UUID id,
                                  @RequestBody(required = false) RecepcionesServicio.AprobacionDatos d) {
        return recepciones.aprobar(id, d);
    }

    @PostMapping("/{id}/anulacion")
    @PreAuthorize("hasAuthority('COMPRAS:GESTIONAR')")
    public RecepcionVista anular(@PathVariable UUID id, @Valid @RequestBody Anulacion a) {
        return recepciones.anular(id, a.motivo());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('COMPRAS:VER', 'COMPRAS:RECIBIR', 'COMPRAS:GESTIONAR', 'COMPRAS:APROBAR')")
    @Operation(summary = "Detalle de la recepción; quien solo recibe no ve las cantidades esperadas hasta terminar el conteo")
    public RecepcionVista detalle(@PathVariable UUID id) {
        return recepciones.detalle(id);
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('COMPRAS:VER', 'COMPRAS:RECIBIR', 'COMPRAS:GESTIONAR', 'COMPRAS:APROBAR')")
    @Operation(summary = "Recepciones de la sede por estado y fechas; porLlegar=true muestra las EN_CAMINO y EN_TERMINAL")
    public Pagina<RecepcionVista> consultar(@RequestParam(required = false) UUID sedeId,
            @RequestParam(required = false) String estado, @RequestParam(defaultValue = "false") boolean porLlegar,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(defaultValue = "0") int pagina, @RequestParam(defaultValue = "50") int tamano) {
        return recepciones.consultar(sedeId, estado, porLlegar, desde, hasta, pagina, tamano);
    }
}
