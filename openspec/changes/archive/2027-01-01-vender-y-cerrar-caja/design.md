# Design

## Context

- Las rutas que se usan ya existen: `/ventas`, `/ventas/calculo`, `/ventas/productos`, `/ventas/busqueda`, `/ventas/{id}/anulacion`, `/clientes`, `/cajas`, `/cajas/sesiones`, `/sedes` y `/listas/{lista}`.
- `POST /ventas` acepta `Idempotency-Key`. Repetir la clave devuelve la venta ya registrada, sin comparar si los datos son los mismos.
- Los movimientos de caja no aceptan esa clave (#72).
- El backend no entrega al cajero cuánto debe haber en el cajón hasta que cuenta.
- El frontend tiene sesión, menú, errores, temas y diálogos. Los módulos muestran "Esta pantalla todavía no está lista".

## Goals / Non-Goals

**Goals:** que una persona pueda trabajar un día completo en la caja, desde un celular o una computadora, sin duplicar ventas ni movimientos.

**Non-Goals:** vender sin internet; igualar las doce pantallas del prototipo.

## Decisions

### D1. Direcciones y pestañas

`/ventas` abre Vender, `/ventas/lista` las ventas de hoy, `/caja` la caja y `/caja/cierre` el cierre. Las pestañas Vender, Ventas y Caja aparecen arriba, y en el celular en la barra de abajo, según los módulos y permisos de la persona.

La pantalla se descarga al abrirla, como Gestión de empresas.

### D2. El backend calcula la venta

La pantalla no suma precios ni promociones. Tras cada cambio espera 300 ms y pide `/ventas/calculo`. Mientras llega el resultado, el total se ve atenuado y Cobrar espera. Una respuesta vieja nunca reemplaza a una nueva.

Las cantidades, el vuelto y lo que falta pagar sí se calculan en la pantalla, en céntimos enteros, para no arrastrar errores de decimales.

Al confirmar, si los pagos ya no cuadran porque cambió un precio o una promoción, el backend rechaza la venta. La pantalla recalcula, muestra el total nuevo y pide confirmar otra vez.

Descartado: repetir las promociones en la pantalla. Serían dos motores que tarde o temprano darían totales distintos.

### D3. Una venta no se registra dos veces

Cada intento de cobro lleva una clave propia, creada al tocar Confirmar. El botón se bloquea hasta tener respuesta.

Si se corta la conexión no se sabe si la venta entró. La venta queda congelada, con un solo botón: "Comprobar la venta". Repite el mismo pedido con la misma clave, y el backend devuelve la que ya registró o la registra entonces. No se puede cambiar nada hasta resolverlo, porque la clave repetida devolvería la venta anterior con otros productos.

Al comprobar, un rechazo habla de la repetición, no del primer envío. Sin permiso, con la empresa suspendida o con la caja ocupada, la venta sigue en duda. Ante un rechazo del contenido, como el stock, la pantalla espera tres segundos y pregunta otra vez antes de darla por no registrada, porque la primera pudo estar registrándose todavía.

"Descartar y empezar otra" aparece con un error interno o después de tres respuestas con error, y pide confirmar tras mirar en Ventas. Sin esa salida, una venta que siempre falla dejaría trabada la caja. Un corte de conexión no la muestra.

En el primer envío, un rechazo con motivo (sin stock, caja cerrada) sí permite corregir, y el siguiente intento usa otra clave.

La venta a medias y su clave se guardan en `sessionStorage`, por persona, empresa y sede. Así, recargar la página no pierde la venta ni permite duplicarla. Se borra al empezar otra y al salir, y al entrar se borran las de otras personas. La que espera respuesta se conserva al salir, para comprobarla al volver, y Tu cuenta avisa antes de salir. La venta registrada también se guarda hasta empezar otra, para ver su número y el vuelto aunque se haya cambiado de página. Del cliente se guardan solo su identificador y su nombre.

### D4. Un movimiento de caja no se registra dos veces

Sin la clave del #72, tras un corte la pantalla vuelve a leer la sesión y compara los movimientos con los que había antes de enviar. Si aparece uno propio igual, lo da por registrado. Si no, muestra los últimos y pregunta. Al aceptar, vuelve a leer la caja antes de enviarlo, por si entró mientras la persona decidía.

Abrir y cerrar no tienen este riesgo: el backend rechaza la segunda apertura y el segundo cierre. Tras un corte se consulta el estado y se muestra el resultado.

Cuando se resuelva el #72, este paso se reemplaza por la clave.

### D5. Sede

La sede empieza en la que la persona tiene por defecto. Si tiene acceso a más de una, la elige en la cabecera, y el navegador la recuerda por persona y empresa. Con una sola, no hay selector.

Toda llamada lleva la sede elegida. Cambiarla con una venta a medias pide confirmar: esa venta se queda guardada en su sede.

### D6. Qué caja recibe el efectivo

Si la persona tiene una sesión propia, es esa. Si no, y la sede comparte caja, va a la única abierta; con dos o más, la pantalla pide elegir y lo recuerda durante el día. Si la sede exige caja y no hay ninguna, Efectivo aparece deshabilitado con el motivo y un enlace para abrirla.

La pantalla solo adelanta la regla. Decide el backend, y sus códigos `CAJA_NO_ABIERTA` y `CAJA_NO_DETERMINADA` se muestran igual.

### D7. Lector de códigos

Un lector conectado escribe como un teclado y termina con Enter. En Vender, lo que se teclea fuera de un campo va al buscador. Con Enter se busca el texto: si la respuesta dice `exacto`, el producto se agrega y el buscador queda vacío. Los códigos leídos seguidos se atienden en orden, sin perder ninguno.

### D8. El cierre no revela lo que debe haber

Primero se cuenta y se envía el conteo. Recién entonces el backend responde con lo esperado, y la pantalla compara. Corregir registra otro conteo. Si entra un movimiento después de contar, el backend exige otro conteo, salvo a quien supervisa: a esa persona se lo pide la pantalla, que vuelve a leer lo esperado antes de cerrar.

La pantalla no suma los movimientos de efectivo ni muestra un total que el backend no entregó.

Si entra una venta después de contar, el backend responde `CONTEO_REQUERIDO` y la pantalla pide contar de nuevo, sin perder lo demás. Una sede que registra solo el total del día no cuenta antes: declara el efectivo y los otros medios al cerrar.

### D9. Comprobante

Las opciones Boleta, Factura y Sin comprobante solo aparecen con el módulo Facturación. Al empezar no se marca ninguna y el backend usa la que corresponde a la empresa. Si se pidió boleta o factura y la venta queda sin número de comprobante, la pantalla final lo dice: sin cuenta de facturación conectada, el backend registra la venta sin validar ni emitir nada. Sus rechazos (`CLIENTE_SIN_RUC`, `COMPRADOR_REQUERIDO`, `FACTURA_NO_PERMITIDA`) se muestran junto al cliente.

### D10. Personas sin nombre

Las cajas y los movimientos traen el identificador de la persona, no su nombre. La pantalla dice "tú" u "otra persona". Mostrar el nombre necesita un dato más del backend, que se pedirá a la otra sesión como issue.

### D11. Fotos y rendimiento

Las fotos piden la sesión, así que se descargan con `gestor.pedir`, solo al acercarse a la pantalla. Se guardan en memoria hasta un máximo y se liberan. Un producto sin foto muestra su inicial sobre un color. La búsqueda trae 20 tarjetas y pide más al llegar al final.

## Risks / Trade-offs

- [Al comparar movimientos tras un corte puede coincidir uno idéntico y anterior] → se compara con los que ya había antes de enviar. Con una caja compartida se cuentan solo los propios.
- [En una caja compartida, quien no la abrió ni supervisa no puede leer la sesión] → puede vender en ella, pero la pantalla no le muestra ni le deja registrar movimientos.
- [Sin ticket impreso, el cliente se va sin papel] → la pantalla final muestra el número de venta y el del comprobante. Para la prueba en tienda se necesita el tercer cambio o seguir con el talonario.
- [Una prenda con cantidad 0.5 baja el importe (#78)] → la pantalla solo deja escribir decimales en unidades cuyo código de SUNAT es de peso, volumen o longitud. No reemplaza la corrección del backend.
- [Varias pestañas con la misma venta] → `sessionStorage` es de cada pestaña: son dos ventas distintas, cada una con su clave.

## Migration Plan

Sin migración de datos ni cambios en el backend.
