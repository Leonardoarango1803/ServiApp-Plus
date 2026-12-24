# Tasks

## 1. Datos

- [x] 1.1 Migración de empresa `V1_58__plano_almacenes.sql` en `tienda/almacenes`, con el siguiente número libre si otro cambio ya tomó el 58 (D2): medidas del almacén y `giro` de la ubicación, con su check. Agregar `ancho`, `alto` y `profundidad` a `Almacen` y `giro` a `Ubicacion`. Actualizar `EsquemaAnterior`: `ULTIMA` y la sentencia que deshace la versión, en la constante más reciente. Verificar con las pruebas de migración de empresas existentes, `AlmacenesRespaldoTest` y `ExportacionDatosTest`.

## 2. Almacenes: validación, edición y sede

- [x] 2.1 Validación compartida del `espacio` con `giro` (D3), antes de cualquier operación con los números:
  - límites de posición, medidas y giro;
  - escala;
  - posición y medidas completas o vacías, con el campo del primero que falta.

  Usarla en la creación de ubicaciones. `UbicacionVista.espacio` devuelve `giro`. Verificar en `AlmacenesTest` (o en una clase nueva `PlanoAlmacenesTest`):
  - posición incompleta da 400 en `espacio.y`;
  - x = 1500, giro 360, medida 0 y escala 4 dan 400 en su campo;
  - `1E+999999999` en `x` da 400 sin demora;
  - el escenario "Ubicación con coordenadas" sigue pasando.
- [x] 2.2 `PUT /api/v1/almacenes/{id}/medidas` y `medidas` en `AlmacenVista` (D4). Verificar:
  - el escenario "Almacén de 20 por 12";
  - "Medidas incompletas" da 400 y no cambia nada;
  - `DELETE …/medidas` las quita, y un `PUT` sin ellas da 400;
  - un almacén inactivo da 422 `ALMACEN_INACTIVO`.
- [x] 2.3 `PUT /api/v1/almacenes/{almacenId}/ubicaciones/{ubicacionId}`: reemplaza nombre y espacio. `padreId`, `codigo` o `nivel` distintos de los actuales dan 400 en su campo (D4). Verificar:
  - "Girar una góndola": las repisas conservan su posición relativa;
  - "Cambiar el padre" da 400 en `padreId` y la ubicación queda igual;
  - una ubicación de otro almacén da 404.
- [x] 2.4 `PUT /api/v1/almacenes/{id}/plano` (D4): hasta 500 elementos, sin ids repetidos, todo validado antes de guardar y en una transacción. Verificar:
  - "Guardar lo que se movió en el editor";
  - "Un valor inválido no guarda nada" da 400 en `ubicaciones[2].espacio.giro` y ninguna cambia;
  - "Ubicación de otro almacén";
  - 501 elementos y un id repetido dan 400;
  - un almacén inactivo da 422.
- [x] 2.5 Sede en la escritura (D7). Medidas, plano, y crear, editar, activar o desactivar una ubicación exigen la sede del almacén. Desactivar solo exige `tieneAcceso`, aunque la sede esté inactiva. Verificar con un usuario de "NORTE" sobre un almacén de "CENTRO":
  - los escenarios "Editar el plano de otra sede" y "Ubicación en un almacén de otra sede" dan 403 `SEDE_NO_PERMITIDA` y no cambian nada;
  - un usuario con acceso total sigue pudiendo hacerlo.
- [x] 2.6 `AlmacenesApi.plano(almacenId)` con `PlanoBase` y `UbicacionPlano` (D5). Calcula rutas, posición y giro absolutos en memoria, con una lectura de las ubicaciones (D1), y devuelve vacío para un almacén de otra sede. Verificar con una prueba de la fórmula:
  - "Repisa dentro de una góndola girada" da (4, 0.4, 1) y giro 90;
  - la suma de giros pasa de 360 (270 + 180 = 90);
  - "Ubicación dentro de otra sin posición" no tiene absoluta;
  - un dato viejo con posición a medias no tiene absoluta.

## 3. Inventario: plano con stock

- [x] 3.1 Proyección de las filas de stock del almacén `(ubicacionId, productoId, cantidad)` con cantidad ≠ 0, y el armado por subárbol con productos distintos por conjunto (D6). Verificar con una prueba de servicio:
  - "Plano con stock por góndola" da 0 propias y, con hijas, 20 unidades de 2 productos;
  - "Stock sin ubicación";
  - un producto en dos repisas cuenta una vez en la góndola.
- [x] 3.2 `PlanoAlmacenController` con `GET /api/v1/inventario/almacenes/{id}/plano` (`@RequiereModulo(ALMACENES)`, `ALMACENES:VER` e `INVENTARIO:VER`), que trae medidas, niveles, ubicaciones activas e inactivas y stock. Verificar con prueba de integración:
  - el plano completo;
  - "Usuario sin permiso de inventario" da 403;
  - "Almacén de otra sede" da 404, igual que uno inexistente;
  - un almacén sin ubicaciones devuelve la lista vacía y su stock sin ubicación.
- [x] 3.3 `productoId` en el plano (D6): total, sin ubicación y cantidad por ubicación. Verificar:
  - "Dónde están los polos" da 16, con 10 en R1 y 6 en R2;
  - un producto sin stock da total 0 y lista vacía;
  - un producto inexistente da 400 en `productoId`.
- [x] 3.4 `GET /api/v1/inventario/almacenes/{id}/ubicaciones/{ubicacionId}/productos`, paginado (`tamano` ≤ 100), ordenado por la ruta y luego por el nombre del producto (D6). Verificar:
  - "Qué hay en la góndola G3" da 4 gorras y 10 polos en R1, y 6 polos en R2 (por ruta y luego por nombre);
  - la segunda página;
  - una ubicación de otro almacén da 404;
  - un almacén de otra sede da 404.

## 4. Documentación y cierre

- [x] 4.1 Documentar las rutas nuevas en OpenAPI y verificar con la prueba de OpenAPI existente. En el `README.md`, sección de almacenes:
  - el sistema de coordenadas (metros, y arriba, origen en la esquina, giro antihorario visto desde arriba, relativo al padre);
  - el aviso de que las coordenadas existentes de segundo nivel en adelante pasan a leerse como relativas;
  - las rutas del plano;
  - los límites;
  - la regla de sede.
- [x] 4.2 Correr las pruebas de almacenes, inventario, traslados, respaldos, OpenAPI y arquitectura de módulos, y luego la suite completa (`mvn -o verify`). Hacerlo solo cuando ninguna otra sesión esté corriendo Maven en este árbol. Verificar 0 fallos.
- [x] 4.3 Revisión de seguridad del diff con la skill (modo revisión de un cambio). Foco: el límite de los números en `espacio`, el 404 y el 403 por sede, y el tamaño del plano en lote. Corregir lo que salga y volver a correr las pruebas afectadas.

## Workflow follow-up

- Sincronizar las specs (`tienda/plano-almacenes` nueva; `tienda/almacenes-ubicaciones` con "Ubicaciones" modificada y tres requisitos agregados) y archivar el cambio cuando el usuario lo apruebe.
- Cambio posterior sugerido: filtrar por sede el listado de almacenes y la consulta de stock de un producto (riesgo anotado en design.md).
