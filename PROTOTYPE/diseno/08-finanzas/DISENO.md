# Finanzas

Prototipo navegable: abrir [index.html](index.html) en el navegador, o entrar desde [Inicio y menú](../01-inicio-y-menu/index.html) con Dinero o "Disponible". El botón "Prototipo" no es parte del producto: cambia el rol y la hora, y muestra la vista de celular. Los datos vuelven al inicio al recargar la página.

## Idea

Cada lugar donde hay dinero es un objeto sobre una repisa: la caja, el fondo de guardado, el banco, el Yape y el POS. Al pasar dinero de uno a otro, las monedas viajan entre los dos.

De tus referencias de [finanzas](../../escritorio/finanzas/REFERENCIAS.md) salen cuatro cosas: el gasto contra lo estimado, la búsqueda y el detalle de cada prestamista, el calendario con el avance de los pagos, y la proyección que muestra qué pasa si un cliente paga tarde.

## Pantallas

| Pantalla | Qué se hace |
|---|---|
| Dinero | Ver cuánto hay y dónde, pasar dinero, registrar un gasto o ingreso y confirmar lo que abona el POS |
| Cuenta | Ver sus movimientos entre dos fechas, retirar para la caja y cuadrar el saldo con el banco |
| Fondo | Ver cuánto se guardó y adónde fue, y juntar de a poco en apartados con meta y fecha |
| Pagos | Ver en un calendario lo que se paga y se cobra, y cuánto dinero queda en los próximos 30 días |
| Impuestos | Ver qué declaración vence y cuándo, y marcar las que ya se presentaron |
| Préstamos | Ver lo que se debe y lo que te deben, y registrar un préstamo |
| Préstamo | Seguir cada cuota, pagar, perdonar interés e indicar qué se compró con ese dinero. Si el banco cambia las cuotas, reprogramarlas |
| Intereses | Ver cuánto interés se pagó y se cobró por cada préstamo, entre dos fechas |
| Gastos | Ver los gastos fijos contra lo estimado, y los alquileres que se pagan y se cobran |
| Contrato | Registrar un alquiler, recibir o entregar la garantía, cambiar el monto, perdonar la mora y terminarlo |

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
- Del banco o del Yape se puede retirar para la caja abierta. Es un traslado: no cuenta como venta.
- La sede elegida arriba vale para Dinero y Gastos. Las cuentas sin sede se muestran aparte, para no sumarlas dos veces. Pagos, préstamos e impuestos son de toda la empresa.
- Un apartado tiene nombre, y si quieres, meta y fecha. Lo que hay que guardar cada día es lo que falta entre los días que quedan, contando hoy.
- Mover dinero entre el fondo y los apartados no cambia el total del fondo.
- Al retirar todo un apartado, se cierra. Queda como retiro de la dueña.
- Reprogramar reemplaza solo las cuotas sin pagos. Las nuevas deben sumar el mismo capital, y antes de guardar se ve cuánto interés más o menos se paga. Las de antes quedan a la vista.
- La garantía de un alquiler no es venta ni gasto.
- La mora se cuenta pasados los días de espera y hasta el día del pago. Un pago cubre primero la mora, después los cargos y al final el alquiler. Se perdona con una nota.
- El alquiler cambia desde un mes que todavía no tenga pagos, con una nota.
- Al terminar un contrato, la garantía cubre primero la deuda y después los daños. Lo que sobra se devuelve. Si no alcanza, la deuda queda por cobrar.
- Al terminar un contrato se elige cómo se cobra el último mes: completo o por los días usados. Si ya se había pagado de más, esa parte se devuelve junto con la garantía.
- Un contrato se anula solo si no tiene pagos ni garantía. Si ya los tiene, se termina.
- En Impuestos se ven las fechas, no los montos. Una declaración se marca desde que termina su mes, y si pasó la fecha queda fuera de plazo.
- El régimen cambia desde el primer mes sin presentar. Una empresa con RUC 20 no puede estar en el Nuevo RUS.
- Sin animación, si la persona pidió menos movimiento.

| Rol | Alcance |
|---|---|
| Administrador | Todo |
| Contadora | Solo ve. Lo único que puede marcar son las declaraciones presentadas, porque su rol de ejemplo ya lleva ese permiso |

## Por definir

Falta en el backend:

- **Cuánto dinero te queda:** no existe una consulta que junte todos los vencimientos con el saldo. Hoy habría que unir las de préstamos, gastos, alquileres, compras y ventas.
- **Editar un apartado:** se puede crear y cerrar, pero no cambiar su nombre, meta ni fecha.
- **Editar un contrato:** no se puede corregir el teléfono, la mora ni la fecha de fin después de registrarlo.
- **Dinero por sede:** la consulta suma las cuentas de toda la empresa en cada sede. La pantalla las separa.
- **Interés antes de reprogramar:** el servidor recibe las cuotas ya armadas. La comparación con las de antes la hace la pantalla.
- **Alquiler por días:** el sistema cobra el último mes completo. Falta calcularlo por días y devolver lo pagado de más.

Necesita tu decisión:

- **Pagar un impuesto:** al marcar una declaración no se registra el pago, porque el sistema no calcula montos. Se puede ofrecer anotar el gasto en ese momento.

Ya decidido, el 25 de diciembre de 2026:

- **Último mes de un alquiler:** se elige al terminar, completo o por días.
- **Finanzas para la contadora:** entra solo a ver.
- **Apartados:** los mueve solo quien administra. El sistema hoy también se lo permite a la caja.
- **Proyección:** suma lo que ya tiene fecha y supone que lo vencido se paga y se cobra hoy. No incluye ventas nuevas, sueldos ni impuestos.

De antes: también se paga desde la caja, como gasto del día. Con la caja compartida de la sede, la administradora usa la que esté abierta. La caja solo acepta la fecha de hoy y no puede quedar en negativo. Al anular, el dinero vuelve a la caja. Los préstamos y los cobros de alquiler también pueden entrar a ella.

Fuera de alcance, según las propuestas aprobadas:

- Calcular impuestos, llenar formularios de SUNAT y llevar libros electrónicos.
- Préstamos en dólares, mora automática de los préstamos y cambiar un préstamo por otro nuevo.
- Leer el estado de cuenta del banco para cuadrar solo.
- El impuesto y el recibo de arrendamiento de quien alquila.

Las fechas de SUNAT son de ejemplo, para un RUC que termina en 8. En el sistema las carga quien administra la plataforma. Las cuentas, los préstamos y los contratos son de ejemplo.
