# Design

## Context

Ver proposal.md, Why. Estado actual:

- `ModelosServicio.generar` arma los ejes (valores elegidos de cada atributo, sin repetidos), llama a `cartesiano(ejes)`, filtra las combinaciones que ya existen y recién entonces compara las nuevas con `MAX_GENERACION` (200). Un modelo tiene de 1 a 3 atributos (`MAX_ATRIBUTOS`).
- `AtributosServicio.agregarValor` no cuenta los valores del atributo.
- `MatrizStockServicio.matriz` arma, para cada valor del tercer eje, cada fila y cada columna, una `Celda`, aunque la variante no exista (`NO_EXISTE`). Los ejes tienen solo los valores que usa alguna variante del modelo, y las variantes están acotadas por el límite `PRODUCTOS` del plan, no por el tamaño de la matriz.

## Goals / Non-Goals

**Goals:** que ninguna de las dos operaciones reserve memoria en proporción al producto de los ejes sin haberlo acotado antes.

**Non-Goals:** cambiar el resultado de las solicitudes que hoy pasan; paginar la matriz; acotar la cantidad de variantes de un modelo (eso lo hace el límite `PRODUCTOS` del plan).

## Decisions

- **Rechazar por el producto antes de armar, no armar de forma perezosa.** El producto de los tamaños de los ejes es una cota superior exacta de las combinaciones. Si pasa de `MAX_GENERACION + existentes`, las nuevas son al menos `producto − existentes > MAX_GENERACION`, así que la respuesta hoy también sería 422: el cambio no rechaza nada que hoy se acepte. Recorrer el producto en forma perezosa contando las nuevas también serviría, pero recorrería millones de combinaciones en vano. La respuesta usa el mismo código `DEMASIADAS_VARIANTES` y pone en `cantidad` las combinaciones pedidas, porque las nuevas no se conocen sin armarlas.
- **El producto con `Math.multiplyExact` sobre `long`.** Con los topes de abajo no puede desbordar (100³), pero el cálculo no depende de que esos topes sigan iguales.
- **Tope de 100 códigos por atributo en la solicitud.** Se revisa antes de buscar cada valor, para que una lista larga no genere una consulta por código. Coincide con el tope de valores del atributo: una lista válida nunca necesita más.
- **Tope de 100 valores por atributo, contando los inactivos.** Los inactivos siguen en la matriz de modelos viejos y en las variantes que los usan. 100 cubre tallas numéricas y una paleta de colores amplia; las semillas traen 6 tallas y unos 10 colores. Un atributo que hoy tiene más no se toca, para no romper datos existentes; solo deja de aceptar valores. El conteo y la inserción no van bajo bloqueo: dos altas en paralelo pueden dejar 101 valores, lo que no cambia ninguna cota de memoria (los ejes de la generación quedan acotados por la lista de la solicitud).
- **Tope de 5000 celdas en la matriz.** Un modelo real (por ejemplo, 15 tallas × 30 colores × 10 largos = 4500) cabe. 5000 celdas son una respuesta de unos cientos de KB. Se calcula con los ejes ya filtrados por valores usados, antes del bucle que arma las celdas, con `multiplyExact`. La alternativa de truncar la matriz se descartó: mostraría totales incompletos sin avisar.
- **Códigos de error nuevos** `DEMASIADOS_VALORES` y `MATRIZ_DEMASIADO_GRANDE`, como 422 de regla (`ErrorNegocio.regla`), igual que `DEMASIADAS_VARIANTES`. Llevan el dato en el detalle (`maximo`, `celdas`).

## Risks / Trade-offs

- [Una tienda necesita más de 100 valores en un atributo] → Puede crear otro atributo (por ejemplo, separar colores por familia). Si pasa a menudo, el tope se vuelve un parámetro del plan en otro cambio.
- [Un modelo legítimo pasa de 5000 celdas] → La matriz responde 422 con la cantidad, y el usuario sigue viendo el stock por la lista de variantes y por el kárdex.
- [La matriz sigue cargando todas las variantes del modelo] → Están acotadas por el límite `PRODUCTOS` del plan; no forman parte de este hallazgo.

## Migration Plan

Sin migraciones. Desplegar y listo; para volver atrás, revertir el commit.
