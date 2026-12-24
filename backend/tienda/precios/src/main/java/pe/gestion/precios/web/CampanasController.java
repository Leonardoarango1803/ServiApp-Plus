package pe.gestion.precios.web;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.compartido.archivos.RespuestaImagen;
import pe.gestion.precios.campanas.CampanasServicio;
import pe.gestion.precios.campanas.CampanasServicio.CampanaDatos;
import pe.gestion.precios.campanas.CampanasServicio.CampanaVista;
import pe.gestion.precios.campanas.FechasEspecialesServicio;
import pe.gestion.precios.campanas.FechasEspecialesServicio.FechaCalendario;
import pe.gestion.precios.campanas.FechasEspecialesServicio.FechaDatos;
import pe.gestion.precios.campanas.FechasEspecialesServicio.FechaVista;
import pe.gestion.precios.campanas.FechasEspecialesServicio.VisibilidadDatos;
import pe.gestion.precios.campanas.ResultadosCampanaServicio;
import pe.gestion.precios.campanas.ResultadosCampanaServicio.Resultados;

/** Campañas de fechas especiales, su calendario, sus resultados y las fechas especiales de la empresa. */
@RestController
@RequestMapping("/api/v1")
@RequiereModulo(Modulos.PRECIOS)
@Tag(name = "Campañas")
class CampanasController {

    private static final String VER = "hasAuthority('PRECIOS:VER')";
    private static final String GESTIONAR = "hasAuthority('PRECIOS:PROMOCIONES')";

    private final CampanasServicio campanas;
    private final FechasEspecialesServicio fechas;
    private final ResultadosCampanaServicio resultados;

    CampanasController(CampanasServicio campanas, FechasEspecialesServicio fechas,
                       ResultadosCampanaServicio resultados) {
        this.campanas = campanas;
        this.fechas = fechas;
        this.resultados = resultados;
    }

    @GetMapping("/campanas")
    @PreAuthorize(VER)
    @Operation(summary = "Campañas, filtrables por estado (BORRADOR, PROGRAMADA, ACTIVA, FINALIZADA, CANCELADA)")
    public List<CampanaVista> listar(@RequestParam(required = false) String estado) {
        return campanas.listar(estado);
    }

    @GetMapping("/campanas/calendario")
    @PreAuthorize(VER)
    @Operation(summary = "Fechas especiales entre dos fechas (por defecto, un año desde hoy) con las campañas que las cubren")
    public List<FechaCalendario> calendario(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @RequestParam(defaultValue = "false") boolean incluirOcultas) {
        return fechas.calendario(desde, hasta, incluirOcultas);
    }

    @GetMapping("/campanas/{campanaId}")
    @PreAuthorize(VER)
    public CampanaVista consultar(@PathVariable UUID campanaId) {
        return campanas.consultar(campanaId);
    }

    @PostMapping("/campanas")
    @PreAuthorize(GESTIONAR)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Crea una campaña con sus canales, destacados, promociones y cupones")
    public CampanaVista crear(@RequestBody CampanaDatos datos) {
        return campanas.crear(datos);
    }

    @PutMapping("/campanas/{campanaId}")
    @PreAuthorize(GESTIONAR)
    @Operation(summary = "Edita una campaña; las promociones y cupones que ya no estén quedan sin campaña")
    public CampanaVista actualizar(@PathVariable UUID campanaId, @RequestBody CampanaDatos datos) {
        return campanas.actualizar(campanaId, datos);
    }

    @PostMapping("/campanas/{campanaId}/cancelacion")
    @PreAuthorize(GESTIONAR)
    @Operation(summary = "Cancela la campaña: pausa sus promociones y desactiva sus cupones")
    public CampanaVista cancelar(@PathVariable UUID campanaId) {
        return campanas.cancelar(campanaId);
    }

    @GetMapping("/campanas/{campanaId}/resultados")
    @PreAuthorize(VER)
    @Operation(summary = "Unidades, venta, descuento y margen de la campaña por canal, frente al período base")
    public Resultados resultados(@PathVariable UUID campanaId, @RequestParam(required = false) String canal) {
        return resultados.resultados(campanaId, canal);
    }

    @PutMapping(path = "/campanas/{campanaId}/banner", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(GESTIONAR)
    @Operation(summary = "Sube el banner de la campaña: JPEG, PNG o WebP de hasta 2 MB")
    public CampanaVista subirBanner(@PathVariable UUID campanaId, @RequestParam("archivo") MultipartFile archivo)
            throws IOException {
        return campanas.subirBanner(campanaId, archivo.getBytes());
    }

    @DeleteMapping("/campanas/{campanaId}/banner")
    @PreAuthorize(GESTIONAR)
    public CampanaVista quitarBanner(@PathVariable UUID campanaId) {
        return campanas.quitarBanner(campanaId);
    }

    @GetMapping("/campanas/{campanaId}/banner")
    @PreAuthorize(VER)
    public ResponseEntity<byte[]> banner(@PathVariable UUID campanaId) {
        CampanasServicio.Banner b = campanas.banner(campanaId);
        return RespuestaImagen.de(b.tipo(), b.sha256(), b.contenido(), false);
    }

    // ---------- Fechas especiales ----------

    @GetMapping("/fechas-especiales")
    @PreAuthorize(VER)
    @Operation(summary = "Fechas especiales sugeridas y propias, con su próxima ocurrencia")
    public List<FechaVista> fechas() {
        return fechas.listar();
    }

    @PostMapping("/fechas-especiales")
    @PreAuthorize(GESTIONAR)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Agrega una fecha propia: anual sin año, única con año")
    public FechaVista crearFecha(@RequestBody FechaDatos datos) {
        return fechas.crear(datos);
    }

    @PutMapping("/fechas-especiales/{fechaId}")
    @PreAuthorize(GESTIONAR)
    public FechaVista actualizarFecha(@PathVariable UUID fechaId, @RequestBody FechaDatos datos) {
        return fechas.actualizar(fechaId, datos);
    }

    @PatchMapping("/fechas-especiales/{fechaId}")
    @PreAuthorize(GESTIONAR)
    @Operation(summary = "Oculta o vuelve a mostrar una fecha en el calendario y en los avisos")
    public FechaVista visibilidad(@PathVariable UUID fechaId, @RequestBody VisibilidadDatos datos) {
        return fechas.visibilidad(fechaId, datos);
    }

    @DeleteMapping("/fechas-especiales/{fechaId}")
    @PreAuthorize(GESTIONAR)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminarFecha(@PathVariable UUID fechaId) {
        fechas.eliminar(fechaId);
    }
}
