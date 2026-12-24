# Design

## Context

Lo que existe hoy (ver proposal.md, Why):

- `tienda/almacenes` (módulo `ALMACENES`) guarda `almacen` y `ubicacion`. La ubicación ya tiene `pos_x`, `pos_y`, `pos_z`, `ancho`, `alto` y `profundidad` (`NUMERIC(10,3)`, opcionales). Se crea con `POST /api/v1/almacenes/{id}/ubicaciones` (`espacio` opcional, sin más validación que medidas > 0) y no se puede editar.
- `tienda/inventario` (módulo `INVENTARIO`) guarda el stock por `(producto, almacén, ubicación)`. Depende de `almacenes` por `AlmacenesApi`, y `almacenes` consulta inventario de forma perezosa (`ObjectProvider<InventarioConsulta>`) para no formar un ciclo.
- El módulo `ALMACENES` depende de `INVENTARIO` en el catálogo de módulos, así que un almacén con ubicaciones siempre tiene inventario activo.
- Las rutas de ubicaciones solo piden `ALMACENES:EDITAR`. No comprueban la sede del almacén, a diferencia de crear, editar o activar el almacén (`resolverParaEscribir`).
- La ruta de una ubicación (`"Zona B, Estante 4"`) se arma subiendo por los padres con una consulta por nivel.
- Un registro de otra sede responde 404, como en facturación (`ComprobantesServicio.visible`).

## Goals / Non-Goals

**Goals:**
- El plano completo de un almacén sale en una sola respuesta, con todo lo que un visor necesita para dibujarlo sin más cálculos: posición y giro absolutos, y stock por ubicación.
- El editor guarda en una sola operación todo lo que se movió, sin dejar un plano a medias.
- Los límites de los valores se comprueban antes de cualquier cálculo con ellos.

**Non-Goals:**
- No se guarda ni se valida la geometría como un todo: el backend no detecta choques ni ubicaciones fuera del almacén. Eso es del editor.
- No se cuentan las reservas de stock: el plano muestra el stock físico registrado.
- No se agrega auditoría: los cambios de almacenes y ubicaciones no se auditan hoy, y el plano sigue esa regla.
- No se filtra por sede el listado de almacenes (`GET /api/v1/almacenes`) ni la consulta de stock de un producto. Se anota como riesgo.

## Decisions

### D1. Coordenadas en metros, y = arriba, giro a derechas

Un sistema diestro con y hacia arriba, el mismo de Three.js y glTF: x es el ancho, z es la profundidad y el origen es la esquina del almacén. El giro está en grados sobre el eje y. Un giro positivo es antihorario visto desde arriba, así que un giro de 90° lleva el eje x local hacia −z.

- Posición absoluta de una ubicación: la absoluta del padre más el giro del padre aplicado a su posición relativa. Con θ como el giro absoluto del padre:
  - x' = x·cos θ + z·sin θ
  - z' = −x·sin θ + z·cos θ
- El giro absoluto es la suma de los giros, módulo 360.
- El escenario de "R1" en "G3" sale de esta fórmula.
- Se calcula en `double` y se redondea a 3 decimales (posición) y 1 decimal (giro), con HALF_UP.
- Si la ubicación o alguno de sus antecesores no tiene posición completa, no hay absoluta. Igual se devuelve la relativa.

Alternativa descartada: guardar absolutas. Mover una góndola obligaría a reescribir todas sus hijas, y el usuario eligió coordenadas relativas.

### D2. Giro y medidas: columnas nuevas, sin tocar datos existentes

La migración `V1_58__plano_almacenes.sql` (o el siguiente número libre al implementar) vive en `tienda/almacenes`:

```sql
ALTER TABLE almacen ADD COLUMN ancho NUMERIC(10,3), ADD COLUMN alto NUMERIC(10,3),
                    ADD COLUMN profundidad NUMERIC(10,3);
ALTER TABLE ubicacion ADD COLUMN giro NUMERIC(4,1) NOT NULL DEFAULT 0
    CHECK (giro >= 0 AND giro < 360);
```

- Las coordenadas existentes no cambian. En las de primer nivel, relativa y absoluta coinciden. En las demás, la relativa es la regla nueva.
- Los datos guardados antes con posición a medias o fuera de límites se devuelven tal cual. No tienen absoluta hasta que se corrijan.
- `EsquemaAnterior` gana la sentencia que deshace esta versión, y `ULTIMA` sube.

### D3. `giro` dentro de `espacio`

El objeto `espacio` que ya acepta la creación pasa a ser `{x, y, z, ancho, alto, profundidad, giro}`, y es el mismo en la creación, la edición y el plano. Los errores usan esa ruta: `espacio.giro`, y en el plano `ubicaciones[2].espacio.giro`.

- `espacio` nulo quita los datos espaciales (giro 0).
- `giro` nulo vale 0.

Validación compartida (un solo método en `AlmacenesServicio`), antes de cualquier cálculo:

| Valor | Regla |
|---|---|
| x, y, z | entre −1000 y 1000, escala ≤ 3 |
| ancho, alto, profundidad | > 0, ≤ 1000, escala ≤ 3 |
| giro | 0 ≤ giro < 360, escala ≤ 1 |

- La posición (x, y, z) y las medidas (ancho, alto, profundidad) van completas o vacías. Si falta un valor, el error lleva el campo del primero que falta.
- Se comprueban la escala y el rango con `compareTo`, sin operar el número. Así un `1E+999999999` no cuesta nada, como en el arreglo de `ComprobantesServicio`. El límite global de `acotar-numeros-en-solicitudes` es una defensa más, no un requisito.

### D4. Rutas

En `tienda/almacenes` (`AlmacenesController`, `@RequiereModulo(ALMACENES)`):

| Ruta | Permiso | Qué hace |
|---|---|---|
| `PUT /api/v1/almacenes/{id}/medidas` `{ancho, alto, profundidad}` | `ALMACENES:EDITAR` | Exige las tres. |
| `DELETE /api/v1/almacenes/{id}/medidas` | `ALMACENES:EDITAR` | Quita las medidas: un dato opcional se quita con `DELETE` sobre su sub-recurso, no con `null` (regla 9 de la convención de rutas). |
| `PUT /api/v1/almacenes/{almacenId}/ubicaciones/{ubicacionId}` `{nombre, espacio, padreId?, codigo?, nivel?}` | `ALMACENES:EDITAR` | Reemplaza nombre y espacio. `padreId`, `codigo` o `nivel` distintos de los actuales dan 400 en ese campo; iguales u omitidos se ignoran. |
| `PUT /api/v1/almacenes/{id}/plano` `{ubicaciones: [{id, espacio}]}` | `ALMACENES:EDITAR` | Hasta 500 elementos, sin ids repetidos (400 en `ubicaciones[i].id`). Valida todo primero y luego guarda en la misma transacción. |

`AlmacenVista` gana `medidas` (nulo si no tiene). `UbicacionVista` gana `espacio.giro`.

En `tienda/inventario`, un controlador nuevo `PlanoAlmacenController` (`@RequiereModulo(ALMACENES)`, `@PreAuthorize` con `ALMACENES:VER` e `INVENTARIO:VER`):

| Ruta | Qué devuelve |
|---|---|
| `GET /api/v1/inventario/almacenes/{id}/plano?productoId=` | El plano con stock y, si se pide, el producto resaltado. |
| `GET /api/v1/inventario/almacenes/{almacenId}/ubicaciones/{ubicacionId}/productos?pagina&tamano` | Una `Pagina` con los productos de la ubicación y sus hijas (los nombres de parámetro de las demás rutas paginadas). |

Alternativa descartada: poner el plano en `tienda/almacenes`. Necesita el stock, y almacenes solo llega a inventario de forma perezosa. El plano vive donde vive el stock, como `disponibilidad`.

### D5. Contrato entre módulos

`AlmacenesApi` gana `Optional<PlanoBase> plano(UUID almacenId)`. Devuelve vacío si no existe o si es de una sede sin acceso. Sus registros:

- `PlanoBase(AlmacenInfo almacen, Medidas medidas, List<NivelInfo> niveles, List<UbicacionPlano> ubicaciones)`;
- `UbicacionPlano(id, padreId, nivel, codigo, nombre, codigoCompleto, ruta, activo, Espacio relativo, Punto absoluto, BigDecimal giroAbsoluto)`.

Almacenes calcula las rutas y las absolutas en memoria, con una sola lectura de las ubicaciones del almacén (D1), sin la consulta por nivel de `ruta(u)`. Inventario no conoce la geometría. Solo agrega el stock.

### D6. Stock del plano en una consulta

`StockRepositorio` gana una proyección `(ubicacionId, productoId, cantidad)` de las filas del almacén con cantidad ≠ 0.

- Inventario arma en memoria, por ubicación, sus unidades propias y el conjunto de productos de su subárbol: cada fila se suma a su ubicación y a sus antecesores, con un mapa padre por id.
- Los productos distintos se cuentan por conjunto, porque un producto en dos repisas cuenta una vez en la góndola.
- Las filas sin ubicación van a `sinUbicacion {unidades, productos}`.
- Costo: filas × profundidad de la jerarquía (≤ los niveles definidos, 4 por defecto).

Para `productoId`, se filtran esas mismas filas. Se devuelve `producto {id, codigo, nombre, total, sinUbicacion, ubicaciones: [{ubicacionId, cantidad}]}`. Un producto inexistente da 400 en `productoId`.

Los productos de una ubicación salen de las mismas filas del almacén, filtradas por el subárbol en memoria:

- un `IN` con el subárbol podría pasar el límite de parámetros de PostgreSQL;
- la tabla de ubicaciones es de otro módulo, así que no se une en la consulta;
- los nombres vienen de `CatalogoApi`;
- se ordena por la ruta y luego por el nombre del producto, sin distinguir mayúsculas, y se pagina en memoria;
- `tamano` va de 1 a 100.

El costo es el de las filas del almacén, igual que el plano.

### D7. Sede

- **Lectura (plano, productos, búsqueda):** si el almacén no existe o su sede no es visible (`sedes.tieneAcceso`), responde 404. Lo resuelve `AlmacenesApi.plano`.
- **Escritura (medidas, plano, crear, editar, activar o desactivar una ubicación):** `sedes.resolverParaEscribir(almacen.getSedeId())`, igual que el almacén, que da 403 `SEDE_NO_PERMITIDA`. Desactivar también pasa por esa comprobación de sede. No pasa por la de sede activa, porque desactivar en una sede cerrada debe seguir siendo posible, así que solo se exige `tieneAcceso`.
- Un almacén inactivo rechaza la edición del plano, de medidas y de ubicaciones con 422 `ALMACEN_INACTIVO`, como la creación de ubicaciones.

## Risks / Trade-offs

- **[Coordenadas viejas leídas como relativas]** Una empresa que ya guardó posiciones absolutas en ubicaciones de segundo nivel las verá desplazadas por la posición del padre. → Hasta hoy nada dibujaba ni definía el origen, y no hay frontend que lo usara. El README avisa del cambio de lectura.
- **[Validación más estricta al crear]** Crear una ubicación con posición a medias o fuera de ±1000 pasa a dar 400. → Está marcado como BREAKING menor en la propuesta. Un plano real no necesita más de 1 km.
- **[Almacenes muy grandes]** El plano trae todas las ubicaciones en una respuesta. → Con 4 niveles, miles de ubicaciones pesan cientos de KB. Es aceptable para un visor que las dibuja todas. Si hace falta, se agrega luego un filtro por zona sin cambiar el contrato.
- **[Listado de almacenes sin filtro de sede]** El plano da 404 para otra sede, pero `GET /api/v1/almacenes` y el stock de un producto aún muestran almacenes de todas las sedes. → Es anterior a este cambio y queda fuera. Se anota para un cambio posterior.
- **[Brecha de sede en ubicaciones]** Hoy un usuario de una sede crea ubicaciones en almacenes de otra. → Se corrige aquí (D7), con prueba.

## Migration Plan

1. Desplegar la migración. Solo agrega columnas con valores por defecto, así que es compatible con la versión anterior del código.
2. Desplegar el código.
3. Rollback: el código anterior ignora las columnas nuevas. No hay que deshacer la migración.
