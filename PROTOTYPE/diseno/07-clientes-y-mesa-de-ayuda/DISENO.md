# Clientes y mesa de ayuda

Prototipo navegable: abrir [index.html](index.html) en el navegador, o entrar desde [Inicio y menú](../01-inicio-y-menu/index.html) con Clientes o "Mensajes". El botón "Prototipo" no es parte del producto: cambia el rol y la hora, y muestra la vista de celular. Los datos vuelven al inicio al recargar la página.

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
| Atención | Ver tiempos de respuesta y a qué hora escriben, y configurar horario, plazos y respuestas |

En celular, el menú de abajo cambia a estas pantallas y la conversación ocupa toda la pantalla.

## Reglas

- Quien atiende ve sus conversaciones y las que no tiene nadie. El administrador ve todas y las reasigna.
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
- Sin animación, si la persona pidió menos movimiento.

| Rol | Alcance |
|---|---|
| Cajero | Sus mensajes y los que no tiene nadie, todos los casos y los clientes. No cambia límites de crédito |
| Administrador | Todos los mensajes, reasignar, borrar datos personales, límites de crédito, tiempos de atención y configuración |

## Por definir

Falta en el backend:

- **Límite de crédito:** el mismo permiso sirve para crear clientes y para cambiar cuánto se les fía. El prototipo separa las dos cosas: el cajero crea clientes y solo el administrador cambia el límite.

Necesita tu decisión:

- **Minutos de espera en rojo:** el prototipo marca la espera desde los 30 minutos. El sistema todavía no tiene ese valor para las conversaciones, solo para los casos.
- **Quién ve los casos:** hoy, quien atiende ve los casos de todo el equipo, aunque no vea las conversaciones ajenas.

Sin diseñar: conectar el número de WhatsApp y registrar plantillas, crear etiquetas y categorías, el chat que ve el visitante en la tienda web, tiempos de atención por persona, canal y fechas, estado de cuenta entre fechas, seguimiento de ventas por etapas y campañas. El cobro se hace en [Ventas y caja](../04-ventas-y-caja/DISENO.md). Las cifras de Atención son de ejemplo, salvo los casos a tiempo y los mensajes fuera de horario, que se calculan.
