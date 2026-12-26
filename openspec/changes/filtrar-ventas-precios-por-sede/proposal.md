# Proposal

## Why

En ventas, precios, simuladores y mesa de ayuda quedan operaciones que no miran la sede del usuario (issue #16, corrida 2 de la auditoría: 6 hallazgos medios y 6 bajos). Un usuario limitado a algunas sedes puede:
- anular un consumo del personal o un cobro de otra sede, lo que reabre la deuda del cliente, mueve la caja de esa sede y cambia sus reportes diarios;
- corregir el reporte diario de otra sede, con los movimientos de cuentas que arrastra;
- leer un cobro de otra sede, el estado de cuenta completo de un cliente y, en la ficha de un contacto de mesa de ayuda, sus últimas ventas en todas las sedes;
- repetir la `Idempotency-Key` de una venta o un cobro de otra sede y recibir ese registro;
- cambiar el modo de ventas de toda la empresa, que heredan las sedes sin modo propio;
- crear una promoción para todas las sedes, o editar, pausar o reanudar la de otra sede;
- cancelar el cambio de precio programado para otra sede;
- ver las ventas, el costo y el margen de todas las sedes en los resultados de una campaña y en los simuladores.

## What Changes

Se aplica a ventas, precios, simuladores y mesa de ayuda la regla de `completar-filtros-por-sede` (#9) y de #12 a #15. Un usuario con acceso a todas las sedes no nota ningún cambio. Un proceso sin usuario (tareas programadas, el bot de mesa de ayuda) tampoco: no tiene límite de sedes.

- **Lectura por id de otra sede: 404**, como un id inexistente: un cobro.
- **Lecturas que suman o listan: solo las sedes del usuario**:
  - el estado de cuenta de un cliente cuenta solo los documentos y cobros de las sedes del usuario (el saldo total del cliente, que ya muestra su ficha, no cambia);
  - las últimas ventas de un cliente en la ficha de un contacto de mesa de ayuda;
  - los resultados de una campaña (periodo y base) y los simuladores de promoción, campaña y precio, y la comparación de un escenario con lo vendido.
- **Cambios en registros de otra sede: 403 `SEDE_NO_PERMITIDA`** antes de cualquier efecto:
  - anular un consumo del personal o un cobro;
  - corregir un reporte diario;
  - cancelar un cambio de precio programado para una sede;
  - editar, pausar o reanudar una promoción que incluye una sede del usuario y otra que no.

  Una sede desactivada no impide estos cambios, para poder cerrar lo pendiente, como en #12.
- **Configuración de toda la empresa exige acceso a todas las sedes** (403 `SEDE_NO_PERMITIDA`): el modo de ventas sin sede, y crear, editar, pausar o reanudar una promoción para todas las sedes (sin sedes). Usar lo que existe sigue igual: una promoción de toda la empresa sigue aplicándose en todas las sedes.
- **Repetición por `Idempotency-Key`** de una venta o un cobro de otra sede: 409 `CONFLICTO` sin devolver el registro.

Decisión del dueño (2026-12-25, en #13): configurar algo de toda la empresa exige acceso a todas las sedes y usar lo que ya existe sigue permitido. Es la decisión que el issue dejaba pendiente para el modo de ventas y las promociones.

Fuera de alcance:
- el chat web: atar el token y el contacto al visitante (#17 y #19);
- los topes de días de los simuladores y del listado de reportes diarios (#18);
- el tamaño de los adjuntos de Meta (#19);
- los cambios de precio de toda la empresa (sin sede): programarlos y cancelarlos sigue igual;
- listar y consultar promociones, que no tienen hallazgo.

## Capabilities

### New Capabilities

### Modified Capabilities
- `plataforma/acceso-sedes`: lectura por id y repetición por clave de idempotencia de cobros y ventas; estado de cuenta del cliente, ficha del contacto, resultados de campaña y simuladores por sede; cambios en consumos del personal, cobros, reportes diarios, precios programados y promociones de otra sede; modo de ventas y promociones de toda la empresa.

## Impact

- `ventas/servicio`: `ConsumosPersonalServicio`, `CuentasCobrarServicio`, `ReportesDiariosServicio`, `ModoVentas`, `VentasServicio` y `VentasApiServicio`.
- `precios`: `PreciosServicio`, `promociones/PromocionesServicio` y `campanas/ResultadosCampanaServicio`.
- `simuladores/servicio`: `SimulacionServicio` y `HistorialVentas`.
- Sin migraciones ni cambios en la API, salvo nuevas respuestas de error.
- Pruebas: una clase nueva `VentasPreciosPorSedeTest`.
- `backend/README.md`, en la sección de sedes.
- `docs/seguridad/REGISTRO-AUDITORIA.md`: el grupo de sedes de la corrida 2.
