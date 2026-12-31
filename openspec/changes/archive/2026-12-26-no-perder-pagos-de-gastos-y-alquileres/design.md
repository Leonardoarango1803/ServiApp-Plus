# Design

## Context

Gastos fijos y alquileres se cruzan: un gasto genera obligaciones, su recibo se reparte como cargo entre los contratos, y cobrar un contrato cambia esos cargos. Cada operación bloquea solo una parte:

| Operación | Bloquea | Lee o cambia sin esperar |
|---|---|---|
| Editar o consultar un gasto | El gasto | Sus obligaciones y los cargos de los contratos |
| Pagar, omitir o registrar un recibo | La obligación | El gasto y los cargos de los contratos |
| Agregar o quitar un cargo | El contrato, después de leer la cuota o el cargo | |
| Repetir un cobro o un registro con la misma clave | Nada | El contrato y sus cuotas |

Consultar también escribe: genera las obligaciones y cuotas que faltan y actualiza la mora.

## Goals / Non-Goals

**Goals:** que ningún pago de un gasto o alquiler se pierda y que un cobro no entre en una cuenta inactiva.

**Non-Goals:** cambiar cálculos de mora, repartos o generación de períodos.

## Decisions

### D1. Un turno por empresa para gastos fijos y alquileres

Cada método público de `GastosFijosServicio` y `AlquileresServicio`, también los de consulta, empieza con `BloqueoTransaccional.tomar(em, "FINANZAS:GASTOS_Y_ALQUILERES")`, antes de leer nada. El turno termina con la transacción. Cada empresa tiene su base, así que no afecta a las demás.

Los bloqueos por fila que ya existen se conservan. Después del turno se usan caja, fondo y cuentas en el orden de siempre, y ninguna operación de esos módulos pide este turno, así que no hay esperas cruzadas nuevas.

Descartado: bloquear cada obligación, contrato y cargo por separado. Editar un gasto va de gasto a contrato y cambiar los servicios de un contrato va al revés, así que podrían esperarse entre sí. Las listas, que recorren todos los contratos, lo empeoran.

Descartado: corregir solo los casos encontrados. Cada método nuevo podría traer el error otra vez.

### D2. Revisar la cuenta después de esperar

Al registrar una entrada automática, se bloquea la cuenta y se vuelve a mirar si está activa. Si no lo está, el medio se trata como uno sin cuenta. Vale para ventas, cobros y el reporte del día. El reporte solo bloquea las cuentas de los medios cuyo monto cambia, como hasta ahora.

Descartado: rechazar la venta. El cliente ya pagó, y un instante después la misma venta se acepta sin cuenta.

### D3. Los datos ya guardados no se tocan

La guía incluirá dos consultas de solo lectura: obligaciones cuyo pagado no coincide con sus pagos vigentes, y cuotas y cargos de alquiler cuyo pagado no coincide con lo aplicado por sus cobros vigentes. Se revisan a mano.

## Risks / Trade-offs

- [Dos personas de la misma empresa esperan aunque trabajen en contratos distintos] → son operaciones cortas y poco frecuentes. Si la caja está ocupada, la espera se alarga hasta que se libere.
- [Cada empresa tiene 5 conexiones a su base y quien espera ocupa una] → si una operación se queda mucho tiempo con el turno y otras cuatro lo esperan, también esperan las ventas de esa empresa. Se reprodujo con cinco casos: tres ya ocurrían antes (contador de avisos, listas de alquileres y cobros a la misma cuenta) y el turno añade dos (cobros de otros contratos y listas de gastos). Al soltarse la espera, todo termina bien. El dueño aceptó el riesgo; el tiempo máximo de espera se trata en #54.
- [Un método nuevo olvida pedir el turno] → una prueba revisa que lo pidan todos los métodos públicos con transacción de los dos servicios.
- [Las pruebas simultáneas pueden pasar por casualidad] → cada una fuerza el cruce con `aLaVez`.

## Migration Plan

Sin migración. Para volver atrás basta el código anterior.

## Open Questions

Ninguna.
