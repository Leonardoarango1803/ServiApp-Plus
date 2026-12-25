# Facturación

Prototipo navegable: abrir [index.html](index.html) en el navegador, o entrar desde [Inicio y menú](../01-inicio-y-menu/index.html) con Vender > Facturación. El botón "Prototipo" no es parte del producto: cambia el rol, el estado de la cuenta, el negocio (RUC verificado, Nuevo RUS o RUC sin verificar) y la hora, y muestra la vista de celular. Los datos son de ejemplo y vuelven al inicio al recargar la página.

## Idea

Los comprobantes son hojas de papel apiladas en cuatro montones: por enviar, en camino, aceptados y rechazados. Al enviar, las hojas pasan de un montón al otro. Cuando SUNAT acepta un comprobante, su hoja recibe un sello.

Casi todo ocurre solo, así que la pantalla empieza por lo que sí necesita a una persona, con el día en que vence.

## Pantallas

| Pantalla | Qué se hace |
|---|---|
| Comprobantes | Ver los cuatro montones, resolver lo pendiente y buscar por cliente, documento o número |
| Un comprobante | Verlo como sale impreso, saber qué pasó con él, imprimirlo, enviarlo al cliente, descargarlo o darlo de baja |
| Imprimir | Ver la hoja tal como sale, en ticket de 80 mm o en A4, y mandarla a la impresora |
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
| Solo se trabaja con un proveedor que entregue el QR al vender | La boleta sale con su QR aunque viaje a SUNAT al día siguiente. Solo falta si el proveedor no respondió, y la pantalla lo dice |
| El QR lleva los datos que pide SUNAT | Es un QR de verdad, con el mismo texto que arma el backend |
| Quien está en el Nuevo RUS no emite facturas | Se avisa, y Factura no aparece al emitir ni en las series |
| Para emitir de verdad, ServiApp Plus verifica el RUC | El paso dice qué falta y permite pedir la revisión |
| La clave no se vuelve a mostrar | Solo se ven sus últimos cuatro caracteres |

## Quién ve qué

| Permiso | Rol de ejemplo | Qué puede hacer |
|---|---|---|
| `FACTURACION:CONSULTAR` | Contadora | Ver, imprimir, descargar y sacar el registro del mes |
| `FACTURACION:EMITIR` | Cajero y encargada de sede | Además emitir, enviar a SUNAT o al cliente y dar de baja, solo en su sede |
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
- La hoja impresa la hace ServiApp Plus con los datos del comprobante. El proveedor entrega el XML, la constancia y, a veces, un PDF. Si no lo entregó, se dice y queda la hoja propia.
- Se imprime todo menos lo rechazado y lo dado de baja. Una prueba sale con la marca "PRUEBA".
- Al cliente no se le envían las pruebas, lo rechazado ni lo dado de baja. El envío queda en "Qué pasó".
- Una empresa del Nuevo RUS tiene RUC de persona, que empieza con 10. Cuenta el régimen de la fecha de la venta. Si no hay régimen configurado, se permite emitir facturas.
- Sin animación, si la persona pidió menos movimiento.

## Falta en el backend

- **El QR al vender:** hoy el resumen del comprobante y su QR existen recién cuando se envía y responde el proveedor. Como las boletas viajan a las 6:00 del día siguiente, saldrían sin QR. Hay que pedírselos al proveedor al emitir, aparte del envío a SUNAT.
- **La hoja impresa:** el backend entrega los datos y el PDF del proveedor, pero no tiene un formato propio de ticket ni de A4.
- **Enviar al cliente:** no hay envío, enlace público ni registro del envío.
- **Pedir la revisión del RUC:** el equipo de ServiApp Plus puede verificarlo, pero la empresa no tiene cómo pedirlo.
- **Un proveedor real:** debe entregar el QR en el momento de la venta. Solo existe el proveedor simulado, que no envía nada a SUNAT y solo trabaja en modo de prueba. Para emitir de verdad hay que elegir un proveedor y programar su conexión.
- **Factura para una venta sin cliente:** al emitir otro comprobante se usa el cliente que ya tiene la venta. Si no tenía, solo puede salir con boleta. En el prototipo se explica y no se ofrece elegir uno.

Corregir el nombre del cliente al emitir otro comprobante cambia su ficha: son dos pasos en el backend, y el primero pide el permiso de clientes.

## Por decidir

- **Cómo se envía al cliente:** el prototipo abre WhatsApp con el mensaje escrito, como en Compras, y envía el correo desde ServiApp Plus.
- **Cuánto dura el enlace del cliente:** cualquiera que lo tenga ve el comprobante, con el nombre y el documento.

## Fuera de alcance

La propuesta original lo dejó fuera, así que no se diseñó:

- El envío directo a SUNAT, sin proveedor.
- Guías de remisión y notas de débito.
- Retenciones, percepciones, detracciones e impuesto a las bolsas.
- Otras monedas.
- El logo y el nombre comercial en el comprobante. Sale la razón social.
