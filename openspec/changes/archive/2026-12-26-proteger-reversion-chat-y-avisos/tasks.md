# Tasks

## 1. Pruebas que fallan antes de corregir

- [x] 1.1 Crear `HallazgosBajosTest` con un caso por hallazgo:
  - revertir a mano la salida de una venta, el ingreso de una devolución, el de una recepción de compra y el envío de un traslado responde 422 y no cambia el stock; una merma sí se revierte;
  - un chat con el teléfono de un contacto de WhatsApp queda en un contacto propio, no cierra la conversación del otro y su ficha lo sugiere sin mostrar los pedidos web de ese teléfono;
  - un WhatsApp de un número usado antes en el chat crea su propio contacto;
  - un pedido web con salto de línea en el nombre, la dirección o la referencia responde 400.
- [x] 1.2 Agregar pruebas unitarias para:
  - la limpieza de parámetros en `CanalWhatsApp.cuerpo` y en `WhatsAppCloud.enviarPlantilla`;
  - el tope de fotos con dos subidas a la vez sobre un producto con 4 fotos.

  Correr las pruebas y verificar que fallan antes de implementar.

## 2. Inventario y fotos

- [x] 2.1 `MovimientosServicio.revertirMovimiento`: rechazar con 422 `MOVIMIENTO_DE_DOCUMENTO` los movimientos de venta, devolución de venta, recepción de compra y traslado (envío, recepción y anulación), con un mensaje por caso. Cubre también el issue #38.
- [x] 2.3 Al juntar con GitHub: mover la regla a `revertirDeMisSedes`, después de la revisión de sede. (2026-12-26: al juntar con `main`, `revertirDeMisSedes` revisa las sedes y después llama a `revertirMovimiento`, que aplica la regla.)
- [x] 2.2 `FotosServicio.subir`: bloquear el producto antes de contar las fotos.

## 3. Chat web y contactos

- [x] 3.1 Migración `V1_66`: columna `telefono_declarado` y paso del teléfono de los contactos que solo tienen chats web.
- [x] 3.2 `ChatAtencionServicio.iniciar` y `Atencion.nuevoContacto`: contacto propio con teléfono sin verificar, sin vínculo y sin cerrar otras conversaciones.
- [x] 3.3 Ficha y resumen de la conversación: `telefonoSinVerificar`, `mismoTelefono` y clientes sugeridos; pedidos web solo del teléfono verificado. Actualizar las pruebas del chat que esperaban el mismo contacto y anotarlas aquí. (`ChatWebTest.mismoContactoPorWhatsAppYPorElChat` pasa a `elChatConElTelefonoDeWhatsAppQuedaEnOtroContactoQueLoSugiere`.)

## 4. Avisos

- [x] 4.1 `PedidosPublicosServicio`: rechazar caracteres de control en nombre, dirección y referencia.
- [x] 4.2 Limpiar los parámetros de plantilla en `CanalWhatsApp.cuerpo` y `WhatsAppCloud.enviarPlantilla`.

## 5. Documentación y verificación

- [x] 5.1 Actualizar `backend/README.md`: la reversión de movimientos de documentos, el teléfono sin verificar del chat, la migración y su límite, los datos del pedido en una línea, la limpieza de plantillas y el tope de fotos. Agregar el cambio a la lista de cambios cubiertos.
- [x] 5.2 Abrir el issue para unir contactos, con aprobación del dueño. ([#48](https://github.com/Leonardoarango1803/ServiApp-Plus/issues/48), 2026-12-26.)
- [x] 5.3 Correr las pruebas del área sin otro Maven en el árbol: la clase nueva, `pe.gestion.inventario`, `pe.gestion.mesaayuda`, `pe.gestion.tiendaweb`, `pe.gestion.notificaciones`, `pe.gestion.catalogo` y `ArquitecturaModulosTest`. Todas en verde. (2026-12-26: 16 clases del área, 109 pruebas, todas en verde salvo dos errores de la propia prueba; corregidos, `HallazgosBajosTest` pasa 5 de 5.)
- [x] 5.4 Hacer la revisión de seguridad del diff con la skill `security-audit` en modo revisión de un cambio, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md` y marcar los 4 hallazgos como corregidos. (2026-12-26: revisor independiente, sin la skill `security-audit`, que no está instalada en la nube. 1 hallazgo bajo, corregido: separadores Unicode U+2028, U+2029, NEL y controles de dirección en los parámetros de WhatsApp y el pedido web; pruebas agregadas en `ParametrosPlantillaTest`, `ParametrosPlantillaMesaTest` y `HallazgosBajosTest`. Anotado en el registro; los hallazgos de la corrida 2 se marcan como corregidos al archivar.)
- [x] 5.5 Correr la suite completa antes de las 22:30 y anotar el resultado. (2026-12-26, en la nube con `LC_ALL=C.UTF-8`: 997 pruebas, 1 falla y 1 omitida. La falla es `VentasPreciosPorSedeTest.anularCobroOConsumoYCorregirReporteDeOtraSedeResponden403`, del cambio `filtrar-ventas-precios-por-sede`: el consumo del personal ya crea el reporte del día y la prueba intenta registrarlo después, así que recibe 409. Antes se corrigió `EsquemaAnterior`, que no deshacía V1_65 ni V1_66 y hacía fallar 7 pruebas de migración y la de restauración.)
