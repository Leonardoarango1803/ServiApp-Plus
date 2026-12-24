# Proposal

## Why

Un usuario asignado a una sola sede ve hoy los almacenes, ubicaciones, stock, kárdex y movimientos de **todas** las sedes de la empresa. La regla de `plataforma/acceso-sedes` dice que las consultas de datos con sede devuelven solo las sedes del usuario, y el plano de almacenes ya la cumple, pero las demás lecturas de almacenes e inventario no. El riesgo quedó anotado en `visor-3d-ubicaciones` y es el issue #1.

## What Changes

- **Listado y detalle de almacenes.**
  - `GET /api/v1/almacenes` devuelve solo los almacenes de las sedes del usuario y acepta `sedeId` para filtrar por una (403 `SEDE_NO_PERMITIDA` si no tiene acceso).
  - El detalle de un almacén, sus ubicaciones y el detalle de una ubicación responden 404 si el almacén es de una sede sin acceso, como el plano.
- **Stock de un producto.** `GET /api/v1/inventario/productos/{productoId}/stock` suma y detalla solo los almacenes de las sedes del usuario, y acepta `sedeId`.
- **Disponibilidad de un producto.**
  - El detalle por almacén y ubicación (`otrosLugares`) muestra solo las sedes del usuario.
  - Un campo nuevo, `otrasSedes`, da el total por sede del stock en las demás sedes, sin almacén ni ubicación, para poder pedir un traslado.
  - El mensaje usa la misma regla.
  - Lo que está en tránsito solo muestra los traslados con origen o destino en una sede del usuario, como la consulta de traslados.
- **Venta sin stock.** El error 422 `STOCK_INSUFICIENTE` de una venta indica dónde hay stock con la misma regla que la disponibilidad: detalle en las sedes del usuario y total por sede en las demás.
- **Kárdex.**
  - Sin `almacenId`, solo trae las líneas de los almacenes de las sedes del usuario.
  - Con un `almacenId` de una sede sin acceso, responde 404.
- **Matriz de stock de un modelo.**
  - Sin `almacenId`, suma solo los almacenes de las sedes del usuario.
  - Con un `almacenId` de una sede sin acceso, responde 400 en `almacenId`, como un almacén inexistente.
- **Detalle de un movimiento.**
  - Responde 404 si ninguna de sus líneas es de un almacén de las sedes del usuario.
  - Si solo algunas lo son, muestra solo esas.
- Un usuario con acceso a todas las sedes, un acceso de soporte y los procesos sin usuario de empresa siguen viendo todo, sin cambios.
- **Contrato de la API.** No es **BREAKING**: las respuestas mantienen su forma. Solo se agregan el parámetro `sedeId` y el campo `otrasSedes`.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/almacenes-ubicaciones`:
  - nuevos requisitos "Almacenes visibles por sede", "Stock de un producto por sede" y "Localización en otras sedes";
  - "Ubicaciones y sedes" agrega las lecturas de ubicaciones.
- `tienda/movimientos-inventario`: nuevos requisitos "Kárdex por sede", "Matriz de stock por sede" y "Detalle de un movimiento por sede".
- `tienda/traslados-sedes`: "Stock en tránsito". La disponibilidad solo muestra los traslados que el usuario puede consultar.
- `plataforma/acceso-sedes`: nuevo requisito "Consultas de almacenes e inventario por sede".

## Impact

- **Código:**
  - `tienda/almacenes`: `AlmacenesServicio` y `AlmacenesController`, en listar, consultar, `ubicacionesDe` y ubicación.
  - `tienda/inventario`:
    - `ConsultasInventario`: `stockDe`, disponibilidad, `lugaresConStock` y kárdex;
    - `MatrizStockServicio`;
    - `MovimientosServicio.consultar`;
    - `InventarioController`.
  - `tienda/ventas`: el mensaje de `STOCK_INSUFICIENTE`, a través de `InventarioApi.lugaresConStock`.
- **API:** el parámetro opcional `sedeId` en `GET /api/v1/almacenes` y en el stock de un producto, y el campo `otrasSedes` en la disponibilidad. La documentación OpenAPI se actualiza.
- **Sin cambios:**
  - las APIs internas entre módulos (`AlmacenesApi`, `InventarioApi`), salvo `lugaresConStock`: las usan procesos que deben ver todo;
  - las migraciones de base de datos y las dependencias.
- **Pruebas:** una clase de integración nueva con un usuario limitado a una sede en una empresa con dos sedes, más el ajuste de las pruebas existentes que lo necesiten.
- **Fuera de alcance:**
  - los reportes personalizados (issue #6);
  - la tienda web pública, que no tiene usuario de empresa.
