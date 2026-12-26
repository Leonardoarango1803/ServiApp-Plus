# Proposal

## Why

La corrida 2 de la auditoría dejó cuatro hallazgos bajos sueltos (issue #19). La reversión cubre también el issue #38:
- **Reversión de movimientos ajenos.** La reversión a mano de inventario acepta movimientos que pertenecen a una venta, una devolución, una compra o un traslado, incluida la anulación de un traslado. El stock vuelve atrás, pero el documento sigue vigente: la venta sigue cobrada y la recepción sigue aprobada.
- **Teléfono sin verificar en el chat web.** El visitante escribe cualquier teléfono, y el chat queda en el contacto que ya tenía ese teléfono. Así un tercero escribe en la ficha de un cliente, ve que hay un cliente con ese teléfono, cierra el chat abierto de ese cliente y, si su chat creó el contacto primero, recibe en él los mensajes de WhatsApp que el cliente real escriba después.
- **Saltos de línea en los avisos de WhatsApp.** El nombre del cliente de la tienda web llega al aviso de pedido con saltos de línea. La API de WhatsApp rechaza los parámetros de plantilla con saltos de línea, tabulaciones o más de cuatro espacios seguidos, así que el aviso se pierde. Además, el texto puede imitar líneas del mensaje.
- **Tope de fotos con carrera.** Dos subidas al mismo tiempo pasan el tope de 5 fotos por producto.

## What Changes

- **Inventario:** revertir a mano un movimiento de una venta, una devolución de venta, una recepción de compra o un traslado responde 422 `MOVIMIENTO_DE_DOCUMENTO`, sin cambiar el stock. Se anulan desde su documento, como hoy. La API interna, que usan esos documentos al anularse, sigue igual.
- **Chat web** (decisión del dueño, 2026-12-25):
  - siempre crea su propio contacto;
  - el teléfono que escribe el visitante se guarda como "sin verificar" y no identifica al contacto;
  - nunca se liga a un cliente ni a otro contacto, ni cierra el chat de otro;
  - la ficha muestra ese teléfono marcado y, si hay un contacto o un cliente con ese teléfono, lo sugiere para que quien atiende decida;
  - los pedidos web de la ficha salen solo del teléfono verificado.
- **Contactos del chat web ya guardados:** los que solo tienen conversaciones del chat web pasan su teléfono a "sin verificar". Así un mensaje de WhatsApp de ese número crea o usa el contacto verdadero.
- **Tienda web:** el nombre, la dirección y la referencia del pedido rechazan saltos de línea y caracteres de control con 400 en su campo. El teléfono ya tiene un formato fijo, y la nota puede seguir teniendo varias líneas porque no va en el aviso.
- **Avisos de WhatsApp:** cada parámetro de plantilla se limpia antes de enviarse. Los saltos de línea, tabulaciones y caracteres de control pasan a espacio, y los espacios seguidos se juntan en uno. Vale para los avisos de pedidos y tributos, y para las plantillas que envía la mesa de ayuda.
- **Fotos:** subir una foto bloquea el producto antes de contar sus fotos, para que dos subidas a la vez no pasen de 5.

Fuera de alcance:
- verificar el teléfono del chat con un código por WhatsApp;
- unir dos contactos en uno, que queda como issue nuevo;
- la respuesta que se dé a una clave de idempotencia de otra sede, que se decide al juntar con GitHub.

## Capabilities

### New Capabilities

(ninguna)

### Modified Capabilities

- `tienda/movimientos-inventario`: la reversión a mano no acepta movimientos de documentos.
- `tienda/chat-web`: el teléfono del visitante queda sin verificar.
- `tienda/conversaciones`: un mismo teléfono verificado es un solo contacto; el del chat web no identifica, y la ficha lo muestra marcado.
- `tienda/pedidos-web`: datos del cliente sin saltos de línea.
- `tienda/notificaciones`: parámetros de plantilla limpios en los avisos.
- `tienda/canales-atencion`: parámetros de plantilla limpios en las plantillas de la mesa de ayuda.
- `tienda/catalogo-productos`: el tope de fotos se cumple con subidas a la vez.

## Impact

- **Código:**
  - `MovimientosServicio.revertirMovimiento`;
  - `ChatAtencionServicio.iniciar`, `Atencion` y `ContactosServicio.ficha`;
  - la validación de `PedidosPublicosServicio`;
  - `CanalWhatsApp.cuerpo` (notificaciones) y `WhatsAppCloud.enviarPlantilla` (mesa de ayuda);
  - `FotosServicio.subir`, con una consulta con bloqueo en el repositorio de productos.
- **Migración `V1_66`:** agrega `contacto_atencion.telefono_declarado` y pasa a esa columna el teléfono de los contactos que solo tienen conversaciones del chat web.
- **API:** la ficha del contacto y el resumen de la conversación agregan `telefonoSinVerificar` y `mismoTelefono`, el contacto sugerido. Revertir un movimiento de documento pasa a 422.
- **Pruebas:** una clase nueva con un caso por hallazgo, y se revisan las pruebas del chat web que esperaban el mismo contacto por teléfono. `backend/README.md` documenta los cambios.
