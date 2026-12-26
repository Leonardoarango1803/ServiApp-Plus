# Design

## Context

Ventas ya resuelve la sede al registrar (`resolverParaEscribir`) y filtra sus listados con `paraConsulta` (#9). Quedan sin control:

- `ConsumosPersonalServicio.anular`, `CuentasCobrarServicio.anularCobro` y `ReportesDiariosServicio.corregir`: cargan por id con `findById` y cambian el registro.
- `CuentasCobrarServicio.consultarCobro` (lectura por id) y `estadoCuenta` (todos los documentos y cobros del cliente).
- `VentasServicio.registrar` y `CuentasCobrarServicio.cobrar`: la repetición por `Idempotency-Key` devuelve el registro antes de resolver la sede.
- `ModoVentas.establecer`: sin sede escribe el valor de toda la empresa.
- `VentasApiServicio.resumenCliente` (ficha del contacto en mesa de ayuda): las últimas 5 ventas del cliente sin filtro de sede.
- `PreciosServicio.cancelar`: carga el cambio programado por id sin mirar su sede.
- `PromocionesServicio`: `validar` revisa las sedes que vienen en el cuerpo, pero una lista vacía significa todas las sedes; `actualizar`, `pausar` y `reanudar` no miran las sedes guardadas.
- `ResultadosCampanaServicio`, `SimulacionServicio` y `EscenariosServicio` (por `HistorialVentas`): piden las líneas vendidas con sede nula, que trae todas las sedes. `RentabilidadServicio` ya filtra con `paraConsulta`.

Sin usuario de empresa, `SedeConsulta.accesibles()` no limita nada: las tareas programadas y el bot de mesa de ayuda siguen viendo todo.

## Goals / Non-Goals

**Goals:**
- Cerrar los 6 hallazgos medios y 6 bajos de ventas, precios, simuladores y mesa de ayuda de la corrida 2 (#16).
- Mismas respuestas que #9 y #12 a #15: 404 al leer por id, sumas y listas solo de las sedes del usuario, 403 `SEDE_NO_PERMITIDA` al cambiar, 409 al repetir una clave de otra sede.
- Aplicar la decisión del dueño en #13 al modo de ventas y a las promociones de toda la empresa.

**Non-Goals:**
- El chat web (#17, #19), los topes de días (#18) y los adjuntos de Meta (#19).
- Los cambios de precio de toda la empresa: programarlos y cancelarlos sigue igual, porque el precio base del producto se edita en el catálogo sin límite de sede.
- Leer o listar promociones.

## Decisions

**1. Revisar con `SedeConsulta` en cada servicio, sin un componente nuevo.** Son pocos puntos y cada servicio ya tiene `SedeConsulta` o puede recibirlo. Un cambio usa `tieneAcceso` y no `resolverParaEscribir`, para que una sede desactivada no impida anular o corregir lo pendiente, como en #12.

**2. Ventas y cobros.**
- `ConsumosPersonalServicio.anular`, `CuentasCobrarServicio.anularCobro` (antes de bloquear al cliente) y `ReportesDiariosServicio.corregir` (antes de validar): 403 si la sede del registro no es del usuario.
- `consultarCobro`: 404 si no es visible.
- `estadoCuenta`: los documentos y cobros se filtran con `paraConsulta(null)` antes de calcular el saldo inicial, los movimientos, los totales y los pendientes. El saldo del cliente (`saldoActual`) es el de su ficha y no cambia.
- Repetición en `VentasServicio.registrar` y `CuentasCobrarServicio.cobrar`: si el registro anterior no es visible, 409 `CONFLICTO`, como en #12.
- `ModoVentas.establecer`: sin sede exige `accesoTotal`.
- `VentasApiServicio.resumenCliente`: con usuario limitado, la consulta agrega `v.sedeId in (:sedes)`.

**3. Precios y promociones.**
- `PreciosServicio.cancelar`: con sede, 403 si no es del usuario; sin sede, como hoy.
- `PromocionesServicio`: un método `exigirSedes(Set<UUID>)` que con un conjunto vacío exige `accesoTotal` y con sedes exige `tieneAcceso` en cada una. Se llama en `crear` y `actualizar` con las sedes nuevas, y en `actualizar`, `pausar` y `reanudar` con las sedes guardadas, antes de cambiar nada. La validación actual de cada sede (400 si no existe) se mantiene.

**4. Resultados y simuladores.** Las líneas vendidas se filtran por `paraConsulta(null)` donde se piden con sede nula: en `ResultadosCampanaServicio` (periodo y base), en `SimulacionServicio` (las cuatro consultas) y en `HistorialVentas.lineas`, que usan `EscenariosServicio` y `RentabilidadServicio`. Así la simulación de una promoción de toda la empresa, para un usuario limitado, parte solo de sus sedes.

## Risks / Trade-offs

- [Un encargado de sede que hoy crea promociones para todas las sedes o cambia el modo de toda la empresa deja de poder hacerlo] → Lo hace para sus sedes; lo de toda la empresa, quien tiene acceso a todas. Se anota en el README.
- [El estado de cuenta filtrado no cuadra con el saldo del cliente si compra en otras sedes] → Se deja el saldo total a la vista, como en la ficha del cliente, y los movimientos solo de sus sedes; el saldo calculado del periodo es el de esas sedes.
- [Los simuladores de un usuario limitado dan cifras menores que antes] → Son las de sus sedes, que es lo que puede ver.
