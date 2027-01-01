package pe.gestion.inventario.web;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.inventario.servicio.ConsultasInventario;
import pe.gestion.inventario.servicio.ConsultasInventario.BajoMinimo;
import pe.gestion.inventario.servicio.ConsultasInventario.Disponibilidad;
import pe.gestion.inventario.servicio.ConsultasInventario.LineaKardex;
import pe.gestion.inventario.servicio.ConsultasInventario.StockProducto;
import pe.gestion.inventario.servicio.ExistenciasServicio;
import pe.gestion.inventario.servicio.ExistenciasServicio.Existencias;
import pe.gestion.inventario.servicio.MovimientosServicio;
import pe.gestion.inventario.servicio.MovimientosServicio.Cabecera;
import pe.gestion.inventario.servicio.MovimientosServicio.Conteo;
import pe.gestion.inventario.servicio.MovimientosServicio.Linea;
import pe.gestion.inventario.servicio.MovimientosServicio.LineaCodigo;
import pe.gestion.inventario.servicio.MovimientosServicio.MovimientoVista;
import pe.gestion.inventario.servicio.MovimientosServicio.Resultado;
import pe.gestion.inventario.servicio.MovimientosServicio.Transferencia;

/** Movimientos de inventario, stock y kárdex (módulo INVENTARIO). */
@RestController
@RequestMapping("/api/v1/inventario")
@RequiereModulo(Modulos.INVENTARIO)
@Tag(name = "Inventario")
class InventarioController {

    private static final String IDEMPOTENCIA = "Idempotency-Key";

    record MovimientoSolicitud(@NotNull UUID almacenId, UUID ubicacionId, @NotNull String motivo, LocalDate fecha,
                               String documentoRef, String observacion, @NotEmpty List<Linea> lineas) {
        Cabecera cabecera() {
            return new Cabecera(almacenId, ubicacionId, motivo, fecha, documentoRef, observacion);
        }
    }

    record MasivoSolicitud(@NotNull UUID almacenId, UUID ubicacionId, @NotNull String motivo, LocalDate fecha,
                           String documentoRef, String observacion, @NotEmpty List<LineaCodigo> lineas) {}

    record AjusteSolicitud(@NotNull UUID almacenId, UUID ubicacionId, @NotNull String motivo, LocalDate fecha,
                           String observacion, @NotEmpty List<Conteo> conteos) {}

    record ReversionSolicitud(String observacion) {}

    private final MovimientosServicio movimientos;
    private final ConsultasInventario consultas;
    private final ExistenciasServicio existencias;

    InventarioController(MovimientosServicio movimientos, ConsultasInventario consultas,
                         ExistenciasServicio existencias) {
        this.movimientos = movimientos;
        this.consultas = consultas;
        this.existencias = existencias;
    }

    private static ResponseEntity<MovimientoVista> respuesta(Resultado r) {
        return ResponseEntity.status(r.repetido() ? HttpStatus.OK : HttpStatus.CREATED).body(r.movimiento());
    }

    @PostMapping("/ingresos")
    @PreAuthorize("hasAuthority('INVENTARIO:INGRESAR')")
    @Operation(summary = "Ingreso de mercadería (acepta Idempotency-Key)")
    public ResponseEntity<MovimientoVista> ingresar(@Valid @RequestBody MovimientoSolicitud s,
                                                    @RequestHeader(name = IDEMPOTENCIA, required = false) String clave) {
        return respuesta(movimientos.ingresar(s.cabecera(), s.lineas(), clave));
    }

    @PostMapping("/ingresos/masivo")
    @PreAuthorize("hasAuthority('INVENTARIO:INGRESAR')")
    @Operation(summary = "Ingreso masivo por código interno o de barras; todo o nada (acepta Idempotency-Key)")
    public ResponseEntity<MovimientoVista> ingresarMasivo(@Valid @RequestBody MasivoSolicitud s,
                                                          @RequestHeader(name = IDEMPOTENCIA, required = false) String clave) {
        return respuesta(movimientos.ingresarMasivo(new Cabecera(s.almacenId(), s.ubicacionId(), s.motivo(), s.fecha(),
                s.documentoRef(), s.observacion()), s.lineas(), clave));
    }

    @PostMapping(path = "/ingresos/csv", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('INVENTARIO:INGRESAR')")
    @Operation(summary = "Ingreso masivo desde CSV con columnas codigo,cantidad[,costo] (acepta Idempotency-Key)")
    public ResponseEntity<MovimientoVista> ingresarCsv(@RequestParam("archivo") MultipartFile archivo,
                                                       @RequestParam UUID almacenId,
                                                       @RequestParam(required = false) UUID ubicacionId,
                                                       @RequestParam(defaultValue = "COMPRA") String motivo,
                                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
                                                       @RequestParam(required = false) String documentoRef,
                                                       @RequestHeader(name = IDEMPOTENCIA, required = false) String clave) {
        try {
            return respuesta(movimientos.ingresarCsv(new Cabecera(almacenId, ubicacionId, motivo, fecha, documentoRef,
                    null), archivo.getInputStream(), clave));
        } catch (IOException e) {
            throw ErrorNegocio.validacion("archivo", "No se pudo leer el archivo");
        }
    }

    @PostMapping("/salidas")
    @PreAuthorize("hasAuthority('INVENTARIO:SALIDA')")
    public ResponseEntity<MovimientoVista> salir(@Valid @RequestBody MovimientoSolicitud s,
                                                 @RequestHeader(name = IDEMPOTENCIA, required = false) String clave) {
        return respuesta(movimientos.salir(s.cabecera(), s.lineas(), clave));
    }

    @PostMapping("/transferencias")
    @PreAuthorize("hasAuthority('INVENTARIO:TRANSFERIR')")
    public ResponseEntity<MovimientoVista> transferir(@Valid @RequestBody Transferencia t,
                                                      @RequestHeader(name = IDEMPOTENCIA, required = false) String clave) {
        return respuesta(movimientos.transferir(t, clave));
    }

    @PostMapping("/ajustes")
    @PreAuthorize("hasAuthority('INVENTARIO:AJUSTAR')")
    public ResponseEntity<MovimientoVista> ajustar(@Valid @RequestBody AjusteSolicitud s,
                                                   @RequestHeader(name = IDEMPOTENCIA, required = false) String clave) {
        return respuesta(movimientos.ajustar(new Cabecera(s.almacenId(), s.ubicacionId(), s.motivo(), s.fecha(), null,
                s.observacion()), s.conteos(), clave));
    }

    @PostMapping("/movimientos/{id}/reversion")
    @PreAuthorize("hasAuthority('INVENTARIO:REVERTIR')")
    @Operation(summary = "Revierte un movimiento confirmado con un movimiento inverso")
    public ResponseEntity<MovimientoVista> revertir(@PathVariable UUID id,
                                                    @RequestBody(required = false) ReversionSolicitud s) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(movimientos.revertirDeMisSedes(id, s == null ? null : s.observacion()));
    }

    @GetMapping("/movimientos/{id}")
    @PreAuthorize("hasAuthority('INVENTARIO:VER')")
    public MovimientoVista movimiento(@PathVariable UUID id) {
        return movimientos.consultar(id);
    }

    @GetMapping("/productos/{productoId}/stock")
    @PreAuthorize("hasAuthority('INVENTARIO:VER')")
    @Operation(summary = "Stock del producto en los almacenes de las sedes del usuario; con sedeId, solo en esa sede "
            + "(403 si no tiene acceso)")
    public StockProducto stock(@PathVariable UUID productoId, @RequestParam(required = false) UUID sedeId) {
        return consultas.stockDe(productoId, sedeId);
    }

    @GetMapping("/productos/{productoId}/disponibilidad")
    @PreAuthorize("hasAuthority('INVENTARIO:VER')")
    @Operation(summary = "Disponibilidad en tienda y, si no hay, dónde encontrarlo")
    public Disponibilidad disponibilidad(@PathVariable UUID productoId, @RequestParam(required = false) UUID sedeId) {
        return consultas.disponibilidad(productoId, sedeId);
    }

    @GetMapping("/existencias")
    @PreAuthorize("hasAuthority('INVENTARIO:VER')")
    @Operation(summary = "Productos y modelos con su stock en la tienda y en la sede, precio y foto, sin costos; "
            + "sin sedeId, en la sede del usuario (403 si no tiene acceso)")
    public Existencias existencias(@RequestParam(required = false) UUID sedeId,
                                   @RequestParam(required = false) String q,
                                   @RequestParam(required = false) UUID categoriaId,
                                   @RequestParam(defaultValue = ExistenciasServicio.ACTIVOS) String estado,
                                   @RequestParam(defaultValue = "false") boolean porReponer,
                                   @RequestParam(required = false) Boolean sinPrecio,
                                   @RequestParam(defaultValue = "0") int pagina,
                                   @RequestParam(defaultValue = "20") int tamano) {
        return existencias.listar(sedeId, q, categoriaId, estado, porReponer, sinPrecio, pagina, tamano);
    }

    @GetMapping("/bajo-minimo")
    @PreAuthorize("hasAuthority('INVENTARIO:VER')")
    @Operation(summary = "Productos bajo su stock mínimo; con sedeId, en esa sede; sin él, en las sedes del usuario")
    public List<BajoMinimo> bajoMinimo(@RequestParam(required = false) UUID sedeId) {
        return consultas.bajoMinimo(sedeId);
    }

    @GetMapping("/productos/{productoId}/kardex")
    @PreAuthorize("hasAuthority('INVENTARIO:VER')")
    public List<LineaKardex> kardex(@PathVariable UUID productoId, @RequestParam(required = false) UUID almacenId,
                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return consultas.kardex(productoId, almacenId, desde, hasta);
    }
}
