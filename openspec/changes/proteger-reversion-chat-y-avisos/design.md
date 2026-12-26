# Design

## Context

Los cuatro hallazgos son independientes:
- **Reversión.** `MovimientosServicio` tiene dos caminos para revertir: `revertir` de la API interna, que usan ventas, compras y traslados al anular su documento, y `revertirMovimiento`, la ruta del usuario. El movimiento no guarda de qué documento viene, pero se reconoce sin migración:
  - una venta tiene el motivo `VENTA`, y una devolución de venta, `DEVOLUCION_VENTA`;
  - un traslado tiene `TRASLADO_ENVIO` o `TRASLADO_RECEPCION`;
  - una recepción de compra tiene la clave de idempotencia `recepcion:<id>`, que pone `RecepcionesServicio`. El motivo `COMPRA` no alcanza, porque un usuario también lo usa en un ingreso a mano.
- **Chat web.** `ChatAtencionServicio.iniciar` busca el contacto por teléfono, crea uno nuevo con ese teléfono si no existe, y cierra la conversación viva de ese contacto. `contacto_atencion.telefono` tiene un índice único. `Atencion.entrante`, que atiende WhatsApp, busca por ese mismo teléfono, y `Atencion.nuevoContacto` liga el contacto al cliente de VENTAS con ese teléfono.
- **Avisos.** Hay dos caminos de plantilla: `CanalWhatsApp.cuerpo` en notificaciones, que usan los avisos de pedidos y de tributos, y `WhatsAppCloud.enviarPlantilla` en la mesa de ayuda. `PedidosPublicosServicio` valida el nombre por largo, pero no por caracteres.
- **Fotos.** `FotosServicio.subir` cuenta las fotos y después inserta, sin bloqueo.

## Goals / Non-Goals

**Goals:**
- Cerrar los cuatro hallazgos sin cambiar lo que hacen los documentos al anularse.
- Que un teléfono escrito en el chat no dé acceso a nada de otro contacto.

**Non-Goals:**
- Verificar teléfonos con un código.
- Unir contactos.

## Decisions

**1. Reversión: rechazar los movimientos de documentos en la ruta del usuario.** `revertirMovimiento` revisa el movimiento antes de revertirlo. Uno de documento responde 422 `MOVIMIENTO_DE_DOCUMENTO`, con un mensaje que dice cómo corregir cada caso. El método privado `deDocumento(Movimiento)` reúne las reglas del contexto; los traslados cuentan sus tres motivos: envío, recepción y anulación (`Traslados.MOTIVO_ANULACION`).
- **Al juntar con GitHub:** `origin/main` ya tiene `revertirDeMisSedes`, que revisa las sedes del movimiento. La regla va ahí, después de la revisión de sede, para que un movimiento de otra sede siga respondiendo 403 sin decir de qué documento es.
- Una recepción de compra aprobada no se anula (`tienda/recepcion-mercaderia`), así que su mensaje y el de la devolución de venta piden un ajuste de inventario.
- Este cambio cubre también el issue #38, que pedía la misma regla; la propuesta `cuadrar-stock-al-revertir-y-mudar` la retiró (decisión del dueño, 2026-12-25).
- Se incluyen los traslados por decisión del dueño (2026-12-25): su anulación deja el traslado y los dos almacenes en orden; revertir a mano una de sus mitades no.
- Una reversión no se puede revertir, como hoy.
- Alternativa descartada: una columna `origen` en `movimiento`. Pide migración y llenar los datos viejos, y las cuatro reglas ya distinguen bien.

**2. Chat web: contacto propio con teléfono sin verificar** (decisión del dueño, 2026-12-25).
- **Columna nueva** `contacto_atencion.telefono_declarado`, sin índice único.
- **Al iniciar,** el chat siempre crea un contacto con `telefono = NULL` y `telefono_declarado` = el teléfono normalizado. No busca por teléfono, no liga al cliente y no toca conversaciones de otros contactos. Como cada chat tiene su contacto, el bloque que cerraba la conversación viva del mismo contacto ya no aplica y se quita.
- **`Atencion.nuevoContacto`** recibe si el teléfono está verificado. Solo con teléfono verificado (WhatsApp) guarda `telefono` y liga al cliente.
- **Ficha y resumen de la conversación:** agregan `telefonoSinVerificar` y `mismoTelefono`, el id y nombre del contacto con ese teléfono verificado, si hay. Los clientes sugeridos se buscan también por el teléfono sin verificar, porque solo se sugieren y un usuario decide. Los pedidos web siguen saliendo solo de `telefono`.
- **Migración `V1_66`:** los contactos que tienen conversaciones y todas son del canal `CHAT_WEB` pasan su `telefono` a `telefono_declarado`. El vínculo con el cliente se deja como está, porque no se sabe si lo puso un usuario; se anota en el README.
- **Pruebas que esperaban el mismo contacto por teléfono:** pasan a esperar contactos distintos, por la decisión del dueño. Se anotan en tasks.

**3. Avisos: validar al entrar y limpiar al salir.**
- `PedidosPublicosServicio` rechaza caracteres de control en nombre, dirección y referencia (el teléfono ya tiene formato fijo): el patrón es `\p{Cntrl}`, que incluye `\n`, `\r` y `\t`.
- Al enviar, una función compartida `ParametrosPlantilla.limpiar(String)` pasa caracteres de control y espacios a un solo espacio y recorta. Se aplica en los dos caminos de plantilla, para los datos ya guardados y los que vengan de otros módulos. Cada módulo tiene su copia de la función, porque notificaciones y mesa de ayuda no dependen entre sí; son tres líneas.

**4. Fotos: bloquear el producto.** El repositorio de productos agrega `bloquear(UUID)` con `PESSIMISTIC_WRITE`. `FotosServicio.subir` lo llama antes de contar, y dos subidas del mismo producto se ordenan. Mientras tanto se guarda el archivo y después la fila, dentro de la misma transacción, como hoy.

## Risks / Trade-offs

- [Un cliente real que usa el chat ya no ve juntas sus conversaciones de WhatsApp y del chat] → La ficha sugiere el contacto de WhatsApp. Unir contactos queda como issue nuevo.
- [Contactos de chat viejos ligados a un cliente por un teléfono ajeno] → La migración quita su teléfono, pero deja el vínculo. Un usuario puede desvincularlo a mano; se anota en el README.
- [Un pedido con un nombre de dos líneas que antes se aceptaba ahora da 400] → La tienda web manda una línea; es un cambio menor y queda en el README.
