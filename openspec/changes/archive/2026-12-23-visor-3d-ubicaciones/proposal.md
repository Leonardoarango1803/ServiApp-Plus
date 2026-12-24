# Proposal

## Why

Desde el primer cambio, cada ubicación de un almacén guarda una posición y unas medidas opcionales "para su representación visual futura", pero nada las usa: una ubicación no se puede editar después de creada, el almacén no tiene medidas y no está definido desde dónde se miden las coordenadas. Quien busca mercadería en un almacén grande solo tiene la ruta en texto ("Zona B, Estante 4, Nivel 2"). Este cambio entrega la API para que un frontend dibuje cada almacén en 3D con su stock, y para que el dueño arme ese plano. Es la última pieza de la hoja de ruta original.

## What Changes

- **Medidas del almacén.** Cada almacén guarda su ancho, alto y profundidad en metros: el piso y la altura del plano.
- **Coordenadas relativas al padre y giro.** La posición de una ubicación se mide desde la esquina de su ubicación padre (o del almacén, si es de primer nivel), y cada ubicación tiene un giro en grados sobre el eje vertical. Mover o girar una góndola mueve sus repisas.
- **Armar el plano.** Se puede cambiar el nombre, la posición, las medidas y el giro de una ubicación, una por una o varias a la vez en una sola operación (lo que guarda un editor de arrastrar y soltar). El código y el padre siguen sin cambiar, porque el stock y el kardex los referencian.
- **BREAKING (menor):** crear o editar una ubicación con la posición o las medidas a medias (por ejemplo x y z sin y) o fuera de los límites del plano (±1000 m) responde 400 `VALIDACION`. Hoy se acepta, pero una ubicación así no se puede dibujar.
- **Plano con stock.** Una consulta devuelve el almacén con sus medidas, los niveles y todas sus ubicaciones con la posición relativa, la posición y el giro absolutos ya calculados, y el stock de cada una (unidades y productos distintos, propios y con sus hijas). El stock sin ubicación aparece aparte.
- **Detalle y búsqueda.** El detalle de una ubicación lista sus productos con la cantidad y la ubicación exacta dentro de ella. Con un producto, el plano marca las ubicaciones donde está y cuánto hay en cada una.
- **Acceso por sede.** El plano de un almacén de otra sede responde 404. Armar el plano, y también crear, editar, activar o desactivar ubicaciones (hoy no lo comprueban), exige acceso a la sede del almacén. Esto último corrige una brecha anterior a este cambio.

## Capabilities

### New Capabilities
- `tienda/plano-almacenes`: el plano de un almacén para un visor 3D (medidas, ubicaciones con posición y giro, stock por ubicación, detalle y búsqueda de un producto) y su edición.

### Modified Capabilities
- `tienda/almacenes-ubicaciones`: las coordenadas de una ubicación pasan a medirse desde su padre, se agrega el giro, una ubicación se puede editar, y crear o activar una ubicación exige acceso de escritura a la sede del almacén.

## Impact

- **Base de datos de cada empresa:** una migración agrega las medidas del almacén y el giro de la ubicación. Las coordenadas existentes no cambian de valor; pasan a leerse como relativas a su padre (en las de primer nivel, es lo mismo que absolutas).
- **Módulo `tienda/almacenes`:** edición de ubicaciones, edición en bloque del plano, medidas del almacén y comprobación de sede en las rutas de ubicaciones.
- **Módulo `tienda/inventario`:** consultas del plano con stock, detalle de una ubicación y búsqueda de un producto, con el módulo `ALMACENES` y los permisos `ALMACENES:VER` e `INVENTARIO:VER`.
- **API:** rutas nuevas bajo `/api/v1/almacenes/{id}` y `/api/v1/inventario/almacenes/{id}/plano`, documentadas en OpenAPI. Las rutas existentes de almacenes siguen igual, salvo el 403 por sede en las ubicaciones y la validación más estricta del `espacio`, que gana `giro`.
- **Fuera de alcance:** el frontend 3D, la capacidad o el porcentaje de ocupación de una ubicación, la detección de choques entre ubicaciones, mover una ubicación a otro padre y la importación de planos desde archivos.
