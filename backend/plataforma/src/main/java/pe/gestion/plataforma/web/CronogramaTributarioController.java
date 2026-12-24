package pe.gestion.plataforma.web;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.plataforma.tributos.CronogramaServicio;
import pe.gestion.plataforma.tributos.CronogramaServicio.Importacion;
import pe.gestion.plataforma.tributos.CronogramaServicio.Pendiente;
import pe.gestion.plataforma.tributos.CronogramaServicio.PeriodoDatos;
import pe.gestion.plataforma.tributos.CronogramaServicio.PeriodoVista;

/** Cronograma de vencimientos de SUNAT, cargado por los operadores de la plataforma. */
@RestController
@RequestMapping("/api/v1/plataforma/cronograma-tributario")
@PreAuthorize(RolesOperador.ADMIN)
@Tag(name = "Plataforma (operadores)")
class CronogramaTributarioController {

    private final CronogramaServicio cronograma;

    CronogramaTributarioController(CronogramaServicio cronograma) {
        this.cronograma = cronograma;
    }

    @PutMapping("/{tipo}/periodos/{periodo}")
    @Operation(summary = "Registra o reemplaza las fechas de un período (grupos 0 a 9 y BC)")
    public PeriodoVista registrar(@PathVariable String tipo, @PathVariable String periodo,
                                  @RequestBody PeriodoDatos datos) {
        return cronograma.registrar(tipo, periodo, datos);
    }

    @PostMapping(path = "/importacion", consumes = {"text/csv", MediaType.TEXT_PLAIN_VALUE})
    @Operation(summary = "Importa un CSV tipo,periodo,d0..d9,bc: todo o nada")
    public Importacion importar(@RequestBody String csv) {
        return cronograma.importar(csv);
    }

    @GetMapping
    @Operation(summary = "Períodos MENSUALES y el ANUAL de un año con sus fechas y cambios")
    public List<PeriodoVista> anio(@RequestParam int anio) {
        return cronograma.anio(anio);
    }

    @GetMapping("/pendientes")
    @Operation(summary = "Períodos sin cronograma hasta dos meses después de la fecha (por defecto hoy)")
    public List<Pendiente> pendientes(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {
        return cronograma.pendientes(fecha);
    }
}
