# Clientes y mesa de ayuda

Prototipo navegable: abrir [index.html](index.html) en el navegador, o entrar desde [Inicio y menú](../01-inicio-y-menu/index.html) con Clientes o "Mensajes". El botón "Prototipo" no es parte del producto: cambia el rol y la hora, y muestra la vista de celular. También cambia cómo está WhatsApp: conectado, sin conectar o con claves que Meta rechaza. Los datos vuelven al inicio al recargar la página.

## Idea

Quien espera una respuesta hace fila de pie, como en el mostrador. Primero está quien lleva más tiempo esperando, con los minutos a la vista. Al responderle, sale de la fila y pasa a "Esperamos al cliente".

De tus referencias de [CRM y mesa de ayuda](../../escritorio/crm-mesa-de-ayuda/REFERENCIAS.md) salen tres cosas: la bandeja con los canales juntos, el detalle con su recorrido y lo que falta antes de cerrar, y la lista de clientes con sus cifras.

En la pantalla, un "caso" es lo que el sistema llama ticket.

## Pantallas

| Pantalla | Qué se hace |
|---|---|
| Mensajes | Responder WhatsApp y el chat de la tienda web, dejar notas internas y crear casos |
| Ficha del contacto | Ver quién es, cuánto debe, qué compró, sus pedidos web y sus casos |
| Casos | Ver primero lo que pasó su plazo, y filtrar por responsable |
| Caso | Seguir el recorrido, comentar, poner en espera, resolver y reabrir |
| Clientes | Ver quién debe y desde cuándo, crear y editar clientes, e ir a cobrar |
| Estado de cuenta | Ver en un cuaderno de fiado lo que debía, compró, pagó y debe entre dos fechas. Se imprime o se le manda al cliente |
| Atención | Ver tiempos de respuesta y de solución por fechas, canal y persona, a qué hora escriben y los casos por categoría y prioridad. Debajo, configurar canales, horario, etiquetas, categorías, respuestas, plazos y mensajes automáticos |
| WhatsApp | Conectar el número paso a paso, comprobarlo, cambiar sus claves, apagarlo o cambiar de número, y registrar las plantillas aprobadas |

En celular, el menú de abajo cambia a estas pantallas y la conversación ocupa toda la pantalla.

## Reglas

- Quien atiende ve sus conversaciones y las que no tiene nadie. El administrador ve todas y las reasigna.
- Con los casos es igual: cada quien ve los suyos y los que nadie tomó. Al pasar un caso a otra persona, sale de su lista.
- Responder una conversación sin asignar la deja a cargo de quien respondió.
- En WhatsApp se puede escribir libremente hasta 24 horas después del último mensaje del cliente. Después solo se envía una plantilla aprobada.
- Las notas internas y los comentarios de un caso nunca llegan al cliente.
- Una conversación resuelta no se reabre. Si el cliente vuelve a escribir, empieza otra.
- El contacto se vincula solo a un cliente cuando el teléfono coincide con uno. Si no, se vincula a mano.
- Una respuesta rápida completa el nombre, la tienda y el pedido. Si falta un dato, avisa y no se usa.
- El plazo de un caso depende de su prioridad y se cuenta desde que se creó. En espera, el plazo para resolver se pausa.
- Un plazo incumplido queda incumplido, aunque después cambie la prioridad.
- Resolver un caso exige escribir la solución. Se cierra solo a los 7 días, y cerrado ya no cambia.
- Borrar los datos de un contacto pide confirmación escrita y no se puede deshacer.
- El estado de cuenta empieza con lo que ya debía. Un cobro o una venta anulados se ven tachados, con su motivo, y no cuentan.
- "Mandárselo" deja el resumen escrito en su conversación. No se envía hasta que la persona lo revisa.
- Los tiempos se muestran como promedio y como el valor del medio, para que un caso raro no engañe.
- Las etiquetas y las categorías se apagan, no se borran: lo que ya las usa las conserva.
- Solo hay un número de WhatsApp encendido a la vez. Al encender otro, el anterior se apaga.
- Las claves de Meta nunca se muestran enteras, solo sus 4 últimos signos. Para cambiarlas se escriben las cuatro otra vez, y se comprueban antes de guardar.
- Con WhatsApp apagado no se puede responder. Al cajero le dice que avise, y al administrador lo lleva a encenderlo.
- Una plantilla se aprueba en Meta. Aquí solo se registra con el mismo nombre.
- Sin animación, si la persona pidió menos movimiento.

| Rol | Alcance |
|---|---|
| Cajero | Sus mensajes y casos y los que no tiene nadie, los clientes y sus estados de cuenta. No cambia límites de crédito |
| Administrador | Todos los mensajes y casos, reasignar, borrar datos personales, límites de crédito, tiempos de atención, WhatsApp y configuración |

## Por definir

Falta en el backend:

- **Límite de crédito:** el mismo permiso sirve para crear clientes y para cambiar cuánto se les fía. El prototipo separa las dos cosas: el cajero crea clientes y solo el administrador cambia el límite.
- **Texto de las plantillas:** el servidor guarda el nombre, el idioma, una descripción y cuántos datos lleva, pero no el texto ni qué va en cada dato. Sin eso no se puede mostrar cómo le llega al cliente.
- **Estado de cuenta:** entrega identificadores internos. Faltan el número de la venta y del cobro, y el motivo de la anulación.
- **Comparar personas y categorías:** los tiempos se piden de una en una. Hace falta una consulta que los traiga juntos.
- **Errores de Meta:** llegan en inglés, tal como los manda Meta.
- **Quitar un número apagado:** no se puede, así que queda en la lista.
- **El número a la vista:** el servidor no lo guarda aparte; se usa el nombre que se le puso al canal.

Ya decidido, el 25 de diciembre de 2026:

- **Minutos de espera en rojo:** desde los 30. Lo configura la empresa y llega en la bandeja como `minutosEspera` ([limitar-casos-por-responsable](../../../openspec/changes/archive/2026-12-31-limitar-casos-por-responsable/proposal.md)).
- **Quién ve los casos:** cada quien los suyos y los que nadie tomó. Quien supervisa, todos. Ya lo cumple el servidor, también en los avisos.

## Fuera de alcance

- **Seguimiento de ventas por etapas:** la propuesta del CRM no lo contempla.
- **Campañas masivas por WhatsApp:** la propuesta del CRM las deja para más adelante.

El chat que ve el visitante está en [Tienda web](../13-tienda-web/DISENO.md) y el cobro en [Ventas y caja](../04-ventas-y-caja/DISENO.md). Las cifras de Atención son de ejemplo. No queda nada más por diseñar en este módulo.
