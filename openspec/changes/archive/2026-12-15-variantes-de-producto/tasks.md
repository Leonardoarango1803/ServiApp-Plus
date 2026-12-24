## 1. Datos

- [x] 1.1 Escribir la migración de empresa de catálogo:
  - tablas `atributo`, `atributo_valor`, `modelo`, `modelo_atributo` y `producto_atributo`;
  - columnas `modelo_id`, `precio_propio`, `combinacion` y `busqueda` en `producto`, con su índice único por modelo y combinación;
  - semilla de TALLA y COLOR.

  Escribir la migración de precios con `promocion_modelo`.

## 2. Catálogo

- [x] 2.1 Implementar los atributos y sus valores: crear, ordenar, desactivar, y 409 al eliminar un valor en uso.
- [x] 2.2 Implementar los modelos: crear, editar, desactivar en cascada y atributos fijos mientras tenga variantes.
- [x] 2.3 Implementar la generación de variantes:
  - combinaciones nuevas, con códigos y nombres sugeridos;
  - conflictos de código informados por combinación;
  - tope de 200 con 422 `DEMASIADAS_VARIANTES`;
  - límite PRODUCTOS del plan.
- [x] 2.4 Implementar la herencia del modelo al guardar (categoría, unidad, descripción, y precio sin `precio_propio` con su historial) y el precio propio por variante.
- [x] 2.5 Mantener la columna `busqueda` y hacer la búsqueda por palabras con el filtro por modelo. Agregar el modelo y los atributos a `ProductoInfo` y a las vistas de producto.

## 3. Inventario y promociones

- [x] 3.1 Agregar `InventarioApi.stockPorProductos` y la matriz `GET /api/v1/modelos-producto/{modeloId}/matriz-stock`, con totales y combinaciones faltantes o inactivas.
- [x] 3.2 Agregar el alcance de modelo a las promociones y al simulador. Probar que una variante generada después entra en la promoción.

## 4. Cierre

- [x] 4.1 Probar los escenarios de las specs. Agregar una prueba de punta a punta: crear el modelo, generar variantes, darle precio propio a la XXL, ingresar stock por variante, vender una, consultar la matriz y aplicar una promoción por modelo.
- [x] 4.2 Documentar en `backend/README.md` los modelos y las variantes, y correr la suite completa (`mvn -o test`) sin fallos.
