# Diseño: No redondear las cantidades del inventario sin avisar

## Context

Las columnas de cantidad son `NUMERIC(14,3)` y las de costo `NUMERIC(14,4)`. PostgreSQL redondea al guardar, sin error. `MovimientosServicio` ya tiene `sobranDecimales`, con 3 y 4 decimales, pero solo la usa `ingresarCsv`.

| Operación | Dónde se valida hoy | Qué falta |
|---|---|---|
| Ingreso, salida, transferencia | `validarCantidades` | Decimales |
| Ingreso masivo | `convertir`, y luego `validarCantidades` | Decimales |
| Ajuste | Bucle propio de `ajustar` | Decimales |
| Venta | `registrarSalidaVenta` → `salida` → `validarCantidades` | Decimales |
| Devolución y anulación de venta | `registrarDevolucionVenta` | Decimales |
| Despacho y solicitud de traslado | `TrasladosServicio.validarLineas` | Decimales |
| Recepción de traslado | Bucle propio de la recepción | Decimales |

## Goals / Non-Goals

**Goals:** que ninguna operación de inventario guarde una cantidad distinta de la que recibió, y que la regla esté escrita una sola vez.

**Non-Goals:** cambiar la precisión de las columnas, o prohibir fracciones según la unidad del producto (media botella, por ejemplo).

## Decisions

### D1. Rechazar, no redondear

Es el criterio del archivo desde #23. Quien envía `1.2345` decide si quiso 1.234 o 1.235. Se usa el mismo mensaje, "Máximo 3 decimales", y los ceros finales no cuentan.

Descartado: redondear y avisar en la respuesta. El stock ya habría cambiado.

### D2. Se revisa la cantidad convertida

Lo que se guarda es cantidad × factor de la presentación, y sobre ese resultado se aplica el límite. Sin presentación el factor es 1.

| Cantidad | Factor | Se guardaría | Resultado |
|---|---|---|---|
| 0.5 | 12 | 6 | Entra |
| 1.2345 | 1 | 1.2345 | Error |
| 1.2345 | 1000 | 1234.5 | Entra: no se pierde nada |
| 0.5 | 0.333 | 0.1665 | Error |

Con presentación, el mensaje dice la cantidad convertida, porque la escrita puede tener pocos decimales: "Son 0.1665 unidades del producto: máximo 3 decimales".

Descartado: revisar solo la cantidad escrita. Dejaría pasar el último caso.

### D3. El costo se revisa como se escribe

El costo indicado admite 4 decimales. Con presentación se divide entre el factor y el resultado se sigue redondeando a 4: una caja de 12 a 10.00 son 0.8333 por unidad, y exigir una división exacta impediría registrar la mayoría de las cajas.

El límite solo vale para el costo que alguien escribe, en `ingresar` y en el ingreso masivo. Las devoluciones y anulaciones de venta calculan el suyo con 6 decimales (`costosUnitarios` y `VentasServicio`), así que `registrarDevolucionVenta` revisa la cantidad, no el costo. Con el límite puesto ahí, muchas anulaciones fallarían.

### D4. Una sola regla en el módulo

`sobranDecimales` y sus dos límites pasan a una clase interna del paquete `inventario.servicio`, y la usan los dos servicios y la lectura del archivo. Cada operación la llama donde ya junta sus errores, para que una respuesta traiga todas las líneas con problema, con el `campo` que ya usa: `cantidad`, `costoUnitario`, `cantidadContada` o `cantidadRecibida`.

`MotorInventario` no la repite. También aplica las reversiones, que parten de valores ya guardados, y ahí no se conoce el número de línea.

Descartado: anotaciones `@Digits` en las solicitudes. No conocen el factor, cuentan los ceros finales, y no cubren las ventas.

### D5. Ventas y devoluciones

Toda venta detallada y toda devolución mueven el stock en la misma transacción, así que la regla las cubre sin tocar `ventas`. La venta responde 422 `LINEAS_INVALIDAS` con el número de línea; la devolución, 400 en `lineas`, que es como ya rechaza una cantidad en cero. En los dos casos no queda venta, pago ni movimiento de caja.

La tienda web ya exige hasta 3 decimales en su carrito. Lo que sale de datos guardados, como una recepción de compra aprobada o una anulación, ya viene con 3.

## Correcciones de la implementación y de la revisión de seguridad

- En `registrarDevolucionVenta` la cantidad se revisa al comienzo, antes de cualquier consulta. Una consulta guardaba antes la línea de la devolución que el módulo de ventas deja pendiente, ya redondeada, y la base la rechazaba con un 500. Así no hace falta tocar `ventas`.
- Un mensaje no escribe una cantidad con más de 20 decimales o dígitos y responde el mensaje general "Máximo 3 decimales". Es una defensa extra: el `ObjectMapper` de la aplicación (`NumerosAcotados`) ya rechaza con 400 una escala mayor que 30 y un valor desde 10 000 millones, así que ni una escala enorme ni un desborde de la columna llegan a este código.

## Risks / Trade-offs

- [Una integración que calcula cantidades, como peso entre precio, empieza a recibir errores] → Es el objetivo: el error dice la línea y el máximo. Se anota en `backend/README.md`.
- [Un conteo con balanza de 4 decimales se rechaza] → Hoy se guarda redondeado. La pantalla lo pedirá con 3.
- [Un costo muy bajo por caja puede quedar en 0.0000 por unidad] → Solo si la unidad cuesta menos de 0.00005. No se trata.

## Migration Plan

Sin migración. Los movimientos con cantidad cero que ya existan se quedan en el kárdex, que no se edita.
