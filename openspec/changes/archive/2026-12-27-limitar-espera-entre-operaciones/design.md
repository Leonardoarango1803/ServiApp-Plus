# Design

## Context

Cada empresa tiene su base y un grupo de 5 conexiones (`FuentesDatosEmpresa`). Los bloqueos de filas y los turnos (`pg_advisory_xact_lock`) esperan sin límite. El único límite que existe es el de los reportes, sobre la duración de la consulta. El límite de PostgreSQL `lock_timeout` cubre los dos tipos de espera; se comprobó con ambos.

Al cumplirse, Spring entrega `PessimisticLockingFailureException`, que hoy nadie trata y termina en 500 `ERROR_INTERNO`.

## Goals / Non-Goals

**Goals:** que una operación detenida no frene a toda la empresa, que quien espera reciba un aviso útil y que nunca se pierda lo que ya hizo un servicio externo.

**Non-Goals:** evitar que dos operaciones se esperen, y cortar operaciones que tardan por sí mismas.

## Decisions

### D1. Límite de 10 segundos en las conexiones de la empresa

Las conexiones que entrega `FuentesDatosEmpresa.de` se abren con `lock_timeout`. El valor sale de `app.bd.espera-bloqueo` (`BD_ESPERA_BLOQUEO`), 10 s por defecto; 0 lo desactiva. Las conexiones de control, migración y restauración no lo llevan.

Diez segundos es mucho más de lo que dura una operación normal, y un tiempo que una persona todavía espera. El límite cuenta para cada espera: una operación que espera a dos distintas puede tardar más.

Descartado: ponerlo servicio por servicio, porque uno nuevo lo olvidaría. Descartado: limitar la duración total, porque cortaría cargas masivas legítimas.

### D2. Respuesta clara

`ManejadorErroresGenerales`, que recibe los errores inesperados, reconoce por el código de PostgreSQL:

| Causa | Respuesta |
|---|---|
| Espera cumplida, o la base canceló una de dos operaciones que se esperaban | 409 `OPERACION_OCUPADA` |
| No hubo conexión libre | 503 `EMPRESA_OCUPADA` |

Las dos llevan `Retry-After` y quedan en el log como advertencia, sin datos de la consulta. La transacción se deshace entera, así que reintentar es seguro, también con la misma `Idempotency-Key`. La espera por una conexión libre sigue en 30 segundos.

Descartado: reintentar solo desde el servidor, porque alarga la espera y mantiene ocupada la conexión.

### D3. Sin límite después de hablar con un servicio externo

El reembolso llama a la pasarela y luego bloquea el cobro. Si se cortara ahí, el dinero estaría devuelto sin registro, y el aviso invitaría a devolverlo otra vez. Una ayuda, `EsperaBloqueos.sinLimite(em)`, ejecuta `SET LOCAL lock_timeout = 0` y vale hasta el fin de la transacción. Se usa:

- en `ReembolsosServicio.reembolsar`, justo antes de llamar a la pasarela;
- en `CobrosServicio`, al empezar la transacción que aplica un pago aprobado que llegó por notificación. Un pago aprobado después de vencer solo llega por notificación, y el proceso de cada minuto no lo vuelve a consultar;
- en el envío de comprobantes, resúmenes y bajas, antes de llamar al proveedor.

Las consultas a la pasarela y al proveedor sí llevan el límite: se repiten solas y sin pérdida. Los procesos programados comparten un hilo entre todas las empresas, y una espera sin fin los detendría a todos.

Estas operaciones pueden seguir esperando a otra que quedó detenida: el límite acota a quien espera, no a quien ocupa los datos.

Se revisaron las demás llamadas externas. Crear un cobro no mueve dinero: si se corta, el enlace de pago no llega a nadie. Los mensajes de WhatsApp y los correos guardan su resultado en una transacción corta aparte. Usarán también la ayuda, para no enviar dos veces.

### D4. Un solo refresco de avisos por empresa

Cada consulta del contador actualiza antes los avisos, y para eso recorre gastos, alquileres y préstamos. Si otra consulta de la misma empresa ya está en eso, se muestran los avisos guardados sin esperar. Si una fuente se corta por el límite, no se consultan las siguientes y sus avisos se conservan.

El resumen diario no se envía con avisos incompletos: si una fuente está ocupada, lo intenta en su próxima vuelta, 15 minutos después.

El control es por instancia del servidor: con varias, cada una puede ocupar una conexión. El resumen diario sigue actualizando siempre.

Descartado: que el contador no actualice nunca. Un vencimiento ya pagado seguiría contando hasta abrir la bandeja.

## Risks / Trade-offs

- [Una operación larga y legítima hace fallar a quien la espera más de 10 s] → recibe el aviso y reintenta. El valor se puede subir sin programar.
- [Un proceso automático se corta] → ya registran el fallo por empresa y siguen con la siguiente; vuelven a intentarlo en su próxima vuelta. Los vencimientos de pedidos y el cierre de conversaciones guardan cada uno por separado, para que uno ocupado no deshaga los demás.
- [Un envío programado de comprobantes espera sin límite] → sigue como antes. Se acepta, porque cortarlo perdería la respuesta del proveedor.
- [Una operación hecha en varias transacciones se corta a la mitad] → el resumen de boletas ya creado se envía solo; repetir la solicitud responde que no hay boletas pendientes.
- [Una llamada externa nueva olvida la ayuda] → la guía lo explica y una prueba revisa los métodos que llaman a pasarelas y proveedores.
- [El contador puede ir unos segundos atrasado] → solo mientras otra consulta lo está actualizando.
- [Las pruebas simultáneas mantienen bloqueos a propósito] → las que esperan más de 10 s usarán un valor mayor en su configuración.

## Migration Plan

Sin migración. Para volver atrás sin desplegar código, `BD_ESPERA_BLOQUEO=0s` y reiniciar.

## Open Questions

Ninguna.
