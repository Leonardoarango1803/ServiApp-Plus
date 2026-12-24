package pe.gestion.inventario.web;

import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.RequiereModulo;
import pe.gestion.inventario.servicio.MatrizStockServicio;
import pe.gestion.inventario.servicio.MatrizStockServicio.MatrizModelo;

/** Stock de un modelo de producto por sus atributos (módulo INVENTARIO). */
@RestController
@RequestMapping("/api/v1/modelos-producto")
@RequiereModulo(Modulos.INVENTARIO)
@Tag(name = "Modelos y variantes")
class MatrizStockController {

    private final MatrizStockServicio matriz;

    MatrizStockController(MatrizStockServicio matriz) {
        this.matriz = matriz;
    }

    @GetMapping("/{modeloId}/matriz-stock")
    @PreAuthorize("hasAuthority('INVENTARIO:VER')")
    @Operation(summary = "Matriz de stock del modelo (filas: 1.er atributo, columnas: 2.º, una matriz por valor del 3.º), "
            + "en un almacén o en todos, con totales y combinaciones faltantes o inactivas")
    public MatrizModelo matrizStock(@PathVariable UUID modeloId, @RequestParam(required = false) UUID almacenId) {
        return matriz.matriz(modeloId, almacenId);
    }
}
