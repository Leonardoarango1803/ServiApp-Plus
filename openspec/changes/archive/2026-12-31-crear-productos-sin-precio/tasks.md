# Tasks

## 1. Pruebas primero

- [x] 1.1 Crear `ProductosSinPrecioTest` en `app/src/test/java/pe/gestion/catalogo`, con los escenarios nuevos de `tienda/catalogo-productos` y `tienda/ventas`. Incluir que un rechazo no registra venta, pago ni salida de stock. Verificar que fallan antes de implementar.
- [x] 1.2 Agregar a `TiendaWebTest`, `PreciosTest` e `InventarioTest` los escenarios nuevos de sus especificaciones. Verificar que fallan.
- [x] 1.3 Crear `ProductosSinPrecioMigracionTest` en el mismo paquete, con los casos de D10: producto en 0 vendido y sin vender, y modelo en 0 con y sin variantes vendidas.

## 2. Datos

- [x] 2.1 Migración en la base de control con `INVENTARIO:PRECIOS`. Verificar que el rol Administrador de una empresa nueva y de una existente lo recibe.
- [x] 2.2 Migración en la base de cada empresa con las columnas `sin_precio` y la regla de D10. Verificar con `ProductosSinPrecioMigracionTest` en verde.

## 3. Catálogo

- [x] 3.1 Crear y editar productos según D1 y D5, y quitar la marca al fijar un precio desde cualquier origen, también si es 0.
- [x] 3.2 Pedir `INVENTARIO:PRECIOS` en productos, modelos y precio propio de una variante (D4).
- [x] 3.3 Modelos y variantes según D6.
- [x] 3.4 Filtro `sinPrecio`, con quién creó cada producto y cuándo (D7).

## 4. Resto de módulos

- [x] 4.1 Rechazar la venta y el cálculo previo sin precio vigente (D2). Verificar con `ProductosSinPrecioTest` en verde.
- [x] 4.2 Dejar fuera de la tienda web los productos sin precio base (D3).
- [x] 4.3 Cambios en lote, programados y margen bajo (D8).
- [x] 4.4 Costo promedio según D9, también al revertir un ingreso.

## 5. Documentación y verificación

- [x] 5.1 Actualizar en `backend/README.md` los permisos, la ficha, el filtro y los códigos de error. Quitar lo resuelto de "Falta en el backend" en los `DISENO.md` de `05-productos-y-almacen` y `12-ajustes`, y mostrar el permiso nuevo en los roles de Ajustes.
- [x] 5.2 Correr las pruebas del área: las de 1.1 a 1.3, `CatalogoTest`, `VariantesTest`, `AfectacionIgvTest`, `InventarioTest`, `VentasTest`, `PreciosTest`, `PreciosSedeTest`, `PreciosExtremoAExtremoTest`, `TiendaWebTest`, `TiendaCanalesTest`, `SimuladoresTest`, `RutasApiTest` y `ArquitecturaModulosTest`. Todas en verde.
- [x] 5.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos.
- [x] 5.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-25, sin cambios. Programado y revisado el 2026-12-31.
- Programarlo después de guardar `limitar-combinaciones-variantes`, que toca los mismos archivos de modelos.
- Archivar con sincronización de specs y hacer el commit con `Closes #27`, cuando el dueño lo pida.
