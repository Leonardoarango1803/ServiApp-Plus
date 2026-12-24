# Finanzas

Prototipo navegable: abrir [index.html](index.html) en el navegador, o entrar desde [Inicio y menú](../01-inicio-y-menu/index.html) con Dinero o "Disponible". El botón "Prototipo" no es parte del producto: cambia la hora y muestra la vista de celular. Los datos vuelven al inicio al recargar la página.

## Idea

Cada lugar donde hay dinero es un objeto sobre una repisa: la caja, el fondo de guardado, el banco, el Yape y el POS. Al pasar dinero de uno a otro, las monedas viajan entre los dos.

De tus referencias de [finanzas](../../escritorio/finanzas/REFERENCIAS.md) salen cuatro cosas: el gasto contra lo estimado, la búsqueda y el detalle de cada prestamista, el calendario con el avance de los pagos, y la proyección que muestra qué pasa si un cliente paga tarde.

## Pantallas

| Pantalla | Qué se hace |
|---|---|
| Dinero | Ver cuánto hay y dónde, pasar dinero, registrar un gasto o ingreso y confirmar lo que abona el POS |
| Cuenta | Ver sus movimientos, y cuadrar el saldo con el banco |
| Pagos | Ver en un calendario lo que se paga y se cobra, y cuánto dinero queda en los próximos 30 días |
| Préstamos | Ver lo que se debe y lo que te deben, y registrar un préstamo |
| Préstamo | Seguir cada cuota, pagar, perdonar interés e indicar qué se compró con ese dinero |
| Gastos | Ver los gastos fijos contra lo estimado, y los alquileres que se pagan y se cobran |

En celular, el menú de abajo cambia a estas pantallas y el calendario muestra marcas en lugar de montos.

## Reglas

- Nada puede quedar en negativo. Lo apartado en el fondo no se puede usar para pagar.
- Pasar dinero de un lugar a otro no cuenta como gasto ni como venta.
- Un depósito del fondo al banco pide su número de operación.
- Lo cobrado con tarjeta queda por abonar hasta confirmar cuánto llegó. La diferencia es la comisión.
- Una cuenta solo se desactiva cuando queda en cero.
- Cuadrar con el banco exige escribir de dónde sale la diferencia.
- Un préstamo se devuelve de cuatro formas: interés cada mes, cuotas iguales, tasa del banco o el cronograma que entrega el banco.
- Un pago cubre primero la cuota más antigua: cargos, interés y capital. Lo que sobra pasa a la siguiente.
- Al devolver todo el capital de un préstamo con interés mensual, se elige si el mes en curso se paga completo, por días o sin interés.
- El capital de un cronograma debe sumar lo prestado.
- Un gasto por recibo no se paga hasta anotar el recibo.
- Editar un gasto fijo no cambia los meses pagados ni los que ya tienen recibo.
- El inquilino que comparte la luz recibe su parte al anotar el recibo.
- Anular un pago devuelve el dinero a su lugar y la deuda a como estaba.
- Los proveedores se pagan en [Compras](../06-compras/DISENO.md) y los clientes se cobran en [Ventas y caja](../04-ventas-y-caja/DISENO.md). El calendario lleva a cada uno.
- Sin animación, si la persona pidió menos movimiento.

Solo el administrador entra a Finanzas.

## Por definir

Falta en el backend:

- **Cuánto dinero te queda:** no existe una consulta que junte todos los vencimientos con el saldo. Hoy habría que unir las de préstamos, gastos, alquileres, compras y ventas.

Necesita tu decisión:

- **Qué cuenta la proyección:** suma lo que ya tiene fecha y supone que lo vencido se paga y se cobra hoy. No incluye ventas nuevas, sueldos ni impuestos. La alternativa es sumar un promedio de ventas, que se acerca más a la realidad pero no es seguro.
- **Ver Finanzas sin ser administrador:** el sistema separa ver, pagar y configurar. Un contador, por ejemplo, podría entrar solo a ver.

Ya decidido: también se paga desde la caja, como gasto del día. Con la caja compartida de la sede, la administradora usa la que esté abierta. La caja solo acepta la fecha de hoy y no puede quedar en negativo. Al anular, el dinero vuelve a la caja. Los préstamos y los cobros de alquiler también pueden entrar a ella.

Sin diseñar: retirar del banco para la caja, crear apartados con meta y fecha, reprogramar un préstamo con el banco, registrar o terminar un contrato de alquiler, mora y cambio de renta, garantías, filtros por sede y por fecha, calendario de impuestos y resumen de intereses por préstamo. Las cuentas, los préstamos y los contratos son de ejemplo.
