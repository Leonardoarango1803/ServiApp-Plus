# Design

## Context

`SesionesServicio` calcula el efectivo esperado sumando el fondo inicial y los movimientos en efectivo, y lo entrega en toda vista de una sesión. El mismo cálculo sale por otros tres caminos:

| Camino | Qué revela hoy |
|---|---|
| `resumen.porMedioPago` | El total neto de ventas en efectivo. Con el fondo y los demás movimientos da el esperado |
| Error `EFECTIVO_INSUFICIENTE` | El efectivo exacto, en el mensaje y en `disponible` |
| Error `JUSTIFICACION_REQUERIDA` al cerrar | El faltante y el esperado. Como el cierre se rechaza, el intento no queda guardado |

El error de `ventaSinRegistro` también dice el sobrante. La diferencia entre quien opera y quien supervisa ya existe: `CAJA:OPERAR` y `CAJA:SUPERVISAR`.

## Goals / Non-Goals

**Goals:** que el cajero cuente sin saber el resultado, que quede rastro de cada conteo, y que el dinero guardado salga del negocio solo con quien dirige la sede.

**Non-Goals:** hacer imposible que el cajero lo calcule. Ve sus ventas y sus movimientos porque los necesita para trabajar.

## Decisions

### D1. El esperado de una sesión abierta es de quien supervisa

Sin `CAJA:SUPERVISAR`, una sesión abierta se devuelve sin `esperado` y sin el efectivo en `resumen.porMedioPago`. Los otros medios, los egresos y los movimientos siguen, porque la pantalla los muestra. Una sesión cerrada se ve completa, como hoy.

Se decide en un solo lugar, donde se arma la vista, para que valga en todas las rutas que la devuelven.

En modo REPORTE_DIARIO no se oculta nada: el esperado ahí no incluye las ventas.

Descartado: ocultar también los movimientos. El cajero no podría revisar un egreso mal anotado.

### D2. Los errores no dicen el monto

`EFECTIVO_INSUFICIENTE` conserva su código, pero sin `disponible` ni la cifra en el mensaje para quien no supervisa. Se cambia en `exigirEfectivo`, que usan también compras, planilla y finanzas.

El efectivo se compara al final, con lo demás ya validado. Si otro error saliera después, una operación que siempre falla permitiría averiguar el monto sin dejar rastro.

Alguien podría probar montos hasta que uno pase. Cada intento que pasa registra un egreso con su nombre, que no se puede borrar.

### D3. Contar es una operación propia y siempre deja rastro

`POST /api/v1/cajas/sesiones/{id}/conteos` recibe `contado`, `desglose` o los dos, con la misma validación del cierre. Guarda el conteo y recién entonces responde con lo que debía haber y la diferencia. Puede hacerlo quien puede cerrar: el titular o quien supervisa.

La tabla `caja_conteo` guarda sesión, número de orden, contado, desglose, esperado de ese momento, usuario y fecha. No se edita ni se borra. La vista de la sesión agrega `conteos`, en orden. El primero es el que importa para el arqueo.

Se permite volver a contar, porque equivocarse es normal. Contar un monto cualquiera para ver el resultado también se puede, pero queda como primer conteo a la vista de quien supervisa.

El esperado que se muestra es el del momento del conteo. Si la sesión sigue recibiendo ventas, el valor al día sigue oculto.

La operación bloquea la sesión, como el cierre, para que no entre una venta entre el cálculo y el guardado. Se registra en la auditoría como `CAJA.CONTEO_REGISTRADO`.

Descartado: dos columnas en la sesión, con el primer conteo y el último. Pierde los intermedios y no sirve si se cuenta a mitad del turno.

Descartado: guardar el conteo dentro de un cierre rechazado. Obliga a confirmar datos en una operación que falla.

### D4. Sin supervisar, se cierra con un conteo vigente

En modo DETALLADO o AMBOS, el conteo es vigente si es el último, si lo hizo quien cierra, si su monto es el que se declara y si el esperado no cambió desde entonces. Si falta algo de eso, responde 422 `CONTEO_REQUERIDO` antes de comparar, sin decir ningún monto. Así, `JUSTIFICACION_REQUERIDA` y el error del sobrante solo llegan a quien ya contó.

Que el esperado cambie después de contar pasa en una caja compartida, cuando otra persona vende. Hay que contar otra vez.

Si quien supervisa cuenta en la caja del cajero, ese conteo no le sirve para cerrar ni se le muestra mientras la sesión sigue abierta: diría cuánto debía haber.

Quien supervisa cierra como hoy, sin conteo previo: ya ve el monto. Si cierra una sesión con conteos, estos se conservan.

En REPORTE_DIARIO no se pide conteo. Registrar uno responde 422 `CONTEO_NO_APLICA`.

### D5. Las salidas del fondo se separan por naturaleza

| Naturaleza de la categoría | Permiso |
|---|---|
| `GASTO`, `COMPRA_MERCADERIA` | `CAJA:OPERAR` |
| Las demás: retiro del dueño, depósito, pago de préstamo, intereses, pago de personal | `CAJA:OPERAR` y `CAJA:SUPERVISAR` |

Se usa la naturaleza y no el código, porque cada empresa agrega sus categorías. Es una lista de lo permitido: una naturaleza nueva queda reservada.

En la caja, un egreso manual `RETIRO_DUENO` pide también `CAJA:SUPERVISAR`. Los demás egresos de la caja no cambian, tampoco el depósito, que el cajero puede hacer hoy según la especificación.

Las salidas que registran planilla, compras y finanzas no pasan por esta regla: ya exigen sus propios permisos.

Si falta el permiso, responde 403 `ACCESO_DENEGADO` y no se mueve nada. Las rutas que piden un permiso fijo (D6 y D7) responden 403 `PERMISO_DENEGADO`, como las demás del sistema.

### D6. Los apartados los mueve quien los configura

Traspasar pide `CAJA:CONFIGURAR`, el permiso que ya se usa para crearlos y cerrarlos. El cajero puede seguir guardando dinero en un apartado desde la caja y sacar de él para mercadería o gastos.

Descartado: `CAJA:SUPERVISAR`. La decisión del dueño reserva los apartados a quien administra.

### D7. El paso a la caja es una sola operación

`POST /api/v1/fondo-guardado/pases-a-caja` recibe `sesionId`, `apartadoId` opcional, `monto`, `motivo` y `responsable`. En la misma transacción registra la salida del fondo y el ingreso en la sesión, los dos con naturaleza TRASLADO. Usa el fondo de la sede de la sesión.

Bloquea primero la sesión y después el fondo, en el mismo orden que la separación, para que dos operaciones cruzadas no se traben.

Cada registro apunta al otro: la salida lleva la sesión y el ingreso lleva el identificador de la salida. Los códigos de categoría son fijos, `GUARDADO` en el fondo y `REPOSICION_FONDO` en la caja, y se escriben aunque la empresa haya apagado la segunda en sus listas.

Se registra en la auditoría como `CAJA.FONDO_A_CAJA`. Para deshacerlo se separa el mismo monto al fondo.

## Risks / Trade-offs

- [El cajero suma sus ventas y calcula el monto] → Se acepta. Contar primero y dejar rastro es la protección principal.
- [En una caja compartida con ventas seguidas, el conteo caduca a cada rato] → Se cuenta con la venta detenida, como en cualquier arqueo. Quien supervisa puede cerrar sin ese paso.
- [Una empresa cuyo cajero hace los depósitos del fondo deja de poder hacerlo] → Le da `CAJA:SUPERVISAR` a esa persona, o los hace quien dirige la sede.
- [Una categoría propia "Para la casa" con naturaleza GASTO permite un retiro disfrazado] → La naturaleza la elige quien configura las listas, y la salida queda con responsable y motivo.
- [`CAJA:SUPERVISAR` también da acceso a las cajas de otros] → Es el mismo rol en la práctica: quien dirige la sede.

## Migration Plan

La migración solo crea la tabla `caja_conteo`, con el número libre siguiente al momento de programar. Las sesiones cerradas quedan sin conteos. Una sesión abierta durante la actualización se cierra con el flujo nuevo.
