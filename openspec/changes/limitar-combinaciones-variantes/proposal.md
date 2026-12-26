# Proposal

## Why

Dos operaciones de variantes arman en memoria todas las combinaciones antes de revisar un tope (issue #11, corrida 2 de la auditoría, 2 hallazgos altos):

- La generación de variantes arma el producto cartesiano completo de los valores elegidos y recién después revisa el tope de 200 variantes nuevas. Como un atributo puede tener cualquier cantidad de valores, un usuario con `INVENTARIO:EDITAR` puede hacer que una sola solicitud agote la memoria del servidor, que comparten todas las empresas.
- La matriz de stock de un modelo arma una celda por cada combinación de los valores usados en cada eje, sin tope. Con variantes que usen valores distintos en cada eje, la matriz crece al cubo del número de variantes, y basta `INVENTARIO:VER` para pedirla.

## What Changes

- Tope de **100 valores por atributo** de variante. Agregar un valor más responde 422 `DEMASIADOS_VALORES` y no crea nada. Los atributos que ya tienen más se quedan como están, pero no aceptan valores nuevos.
- La generación de variantes rechaza una lista con más de 100 códigos para un atributo, con 400 en `valores`, antes de buscar los valores.
- La generación calcula el número de combinaciones (el producto de los valores elegidos en cada atributo) **antes** de armarlas, sin desborde. Si pasa de 200 más las variantes que ya tiene el modelo, responde 422 `DEMASIADAS_VARIANTES` con la cantidad de combinaciones pedidas, sin armar ninguna. Las solicitudes dentro del tope se comportan igual que hoy.
- La matriz de stock calcula el número de celdas (filas × columnas × matrices) **antes** de armarlas. Si pasa de **5000**, responde 422 `MATRIZ_DEMASIADO_GRANDE` con la cantidad de celdas, sin armar ninguna.

Fuera de alcance: paginar la matriz o mostrarla por partes cuando pasa el tope; el usuario puede elegir otra vista, como la lista de variantes. Los demás límites de recursos de la corrida 2 van en el issue #18.

## Capabilities

### New Capabilities

### Modified Capabilities
- `tienda/catalogo-productos`: tope de valores por atributo, tope de la generación antes de armar las combinaciones y tope de códigos por atributo en la solicitud.
- `tienda/movimientos-inventario`: tope de celdas de la matriz de stock antes de armarla.

## Impact

- `catalogo/servicio/AtributosServicio.agregarValor`: cuenta los valores del atributo antes de crear uno; `AtributoValorRepositorio` gana un conteo por atributo.
- `catalogo/servicio/ModelosServicio.generar`: tope de códigos por atributo y cálculo previo del producto; constantes `MAX_VALORES_ATRIBUTO` y el código `DEMASIADOS_VALORES`.
- `inventario/servicio/MatrizStockServicio.matriz`: cálculo previo de celdas; constante `MAX_CELDAS_MATRIZ` y código `MATRIZ_DEMASIADO_GRANDE`.
- Sin migraciones ni cambios de API más allá de las respuestas de error nuevas.
- Pruebas: `VariantesTest` (catálogo) y una prueba de la matriz.
- `backend/README.md`, en la sección de variantes.
- `docs/seguridad/REGISTRO-AUDITORIA.md`: el grupo de límites de recursos de la corrida 2.
