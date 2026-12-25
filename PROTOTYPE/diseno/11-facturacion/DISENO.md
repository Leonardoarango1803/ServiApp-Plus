# Facturación

Prototipo navegable: abrir [index.html](index.html) en el navegador, o entrar desde [Inicio y menú](../01-inicio-y-menu/index.html) con Vender > Facturación. El botón "Prototipo" no es parte del producto: cambia el rol, el estado de la cuenta y la hora, y muestra la vista de celular. Los datos son de ejemplo y vuelven al inicio al recargar la página.

## Idea

Los comprobantes son hojas de papel apiladas en cuatro montones: por enviar, en camino, aceptados y rechazados. Al enviar, las hojas pasan de un montón al otro. Cuando SUNAT acepta un comprobante, su hoja recibe un sello.

Casi todo ocurre solo, así que la pantalla empieza por lo que sí necesita a una persona, con el día en que vence.

## Pantallas

| Pantalla | Qué se hace |
|---|---|
| Comprobantes | Ver los cuatro montones, resolver lo pendiente y buscar por cliente, documento o número |
| Un comprobante | Verlo como sale impreso, saber qué pasó con él, imprimirlo, descargarlo o darlo de baja |
| Emitir | Hacer una boleta o factura que no viene de una venta, viendo cómo queda |
| Registro del mes | Ver el total, el IGV y los resúmenes de boletas, y descargar el registro para el contador |
| Configurar | Conectar la cuenta del proveedor, crear las series de cada sede y elegir cuándo se emite |

Sin una cuenta conectada, una sola pantalla explica los tres pasos para empezar.

## Contraste con lo ya decidido

| Decidido antes | En el diseño |
|---|---|
| El comprobante sale con la venta y el envío va después | No hay un paso extra al vender. Aquí se ve el envío |
| La factura exige RUC, y una boleta de más de S/ 700 exige datos del cliente | Se avisa antes de emitir |
| Las boletas se envían en el resumen del día, a las 6:00 del día siguiente | Se dice cuántas salen mañana. Se pueden enviar antes con acceso a todas las sedes |
| Un rechazado gasta su número | La hoja queda sin valor y se ofrece emitir otro |
| La baja no anula la venta | Se explica al dar de baja, y la venta pasa a "Por resolver" |
| Las notas de crédito salen al anular o devolver | No se crean aquí. Se explica y se enlaza a Ventas |
| La emisión manual no mueve stock, caja ni reportes | Lo dice la pantalla |
| Se prueba antes de emitir de verdad | El modo de prueba se avisa en cada pantalla y marca cada hoja |
| La clave no se vuelve a mostrar | Solo se ven sus últimos cuatro caracteres |

## Quién ve qué

| Permiso | Rol de ejemplo | Qué puede hacer |
|---|---|---|
| `FACTURACION:CONSULTAR` | Contadora | Ver, descargar y sacar el registro del mes |
| `FACTURACION:EMITIR` | Cajero y encargada de sede | Además emitir, enviar y dar de baja, solo en su sede |
| `FACTURACION:CONFIGURAR` | Administrador | Además la cuenta y las series |

Cambiar cuándo se emite usa los parámetros de la empresa y de la sede, no los permisos de Facturación.

## Reglas

- Un comprobante debe quedar aceptado dentro de 3 días. Se puede dar de baja hasta 7 días después de emitirlo, si no tiene notas de crédito.
- Si la baja llega después del plazo de 3 días, la venta queda sin comprobante. Se avisa antes de confirmar.
- Si el proveedor no responde, el sistema insiste solo. También se puede enviar a mano.
- Otro comprobante para la misma venta lleva un número nuevo y la fecha de la venta.
- La fecha de una emisión manual no puede ser futura ni tener más de 3 días.
- Los precios ya incluyen IGV.
- Cada sede tiene una serie activa por tipo, y ninguna serie se repite en la empresa. Una serie usada solo se desactiva.
- Para emitir de verdad hace falta una prueba aceptada y el RUC verificado.
- La cuenta no se elimina mientras haya comprobantes sin respuesta.
- En el registro del mes, los rechazados y los de baja van en cero, las notas de crédito restan y las pruebas no entran.
- Sin animación, si la persona pidió menos movimiento.

## Falta en el backend

- **Un proveedor real:** solo existe el proveedor simulado, que no envía nada a SUNAT y solo trabaja en modo de prueba. Para emitir de verdad hay que elegir un proveedor y programar su conexión.
- **Factura para una venta sin cliente:** al emitir otro comprobante se usa el cliente que ya tiene la venta. Si no tenía, solo puede salir con boleta. En el prototipo se explica y no se ofrece elegir uno.

Corregir el nombre del cliente al emitir otro comprobante cambia su ficha: son dos pasos en el backend, y el primero pide el permiso de clientes.

## Sin diseñar

- El comprobante impreso y su PDF, que entrega el proveedor.
- El envío por correo o WhatsApp al cliente, que el backend no tiene.
- Los avisos de empresa del NRUS, que no emite facturas, y de RUC sin verificar.
- El QR del prototipo es un dibujo y no se puede leer.
