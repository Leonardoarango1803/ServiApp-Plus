# Tasks

## 1. Pruebas que fallan antes de corregir

- [x] 1.1 Crear `ChatWebRepeticionTest` con los escenarios de "Repetición del inicio del chat": reintento del mismo visitante, otra IP, otro nombre, otro teléfono, otro primer mensaje y repetición tardía (moviendo `creado_en`). En cada rechazo, comprobar que no vuelve historial ni token y que el token del visitante sigue sirviendo. Correr la clase y verificar que falla antes de implementar.

## 2. Repetición atada al visitante

- [x] 2.1 Agregar la migración `V1_65__chat_huella_inicio.sql` en `mesaayuda` con la columna `huella_inicio VARCHAR(64)` en `conversacion`, y el campo `huellaInicio` en la entidad.
- [x] 2.2 En `ChatAtencionServicio.iniciar`: calcular la huella, guardarla al crear y, al repetir la clave, responder 409 `CONFLICTO` si falta, no coincide o el chat tiene más de 10 minutos, antes de `reemitir`.
- [x] 2.3 Actualizar la descripción OpenAPI de `POST /publico/tiendas/{slug}/chat` con la regla de repetición y el requisito de la clave.

## 3. Documentación y verificación

- [x] 3.1 Actualizar `backend/README.md`: la regla de repetición, el requisito de la clave para el cliente de la tienda web y el cambio en la lista de cambios cubiertos.
- [x] 3.2 Correr las pruebas del área sin otro Maven en el árbol: `ChatWebRepeticionTest`, las clases de `pe.gestion.mesaayuda` y `pe.gestion.tiendaweb`, y `ArquitecturaModulosTest`. Todas en verde. (2026-12-26, suite completa en la nube: `ChatWebRepeticionTest` 4/4, `ChatWebTest` 4/4, `pe.gestion.tiendaweb` y `ArquitecturaModulosTest` en verde.)
- [x] 3.3 Hacer la revisión de seguridad del diff con la skill `security-audit` en modo revisión de un cambio, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`, marcar el hallazgo del chat como corregido y dejar el dato del dueño: el cliente de la tienda web aún no existe y será un producto aparte. (2026-12-26: revisor independiente, sin la skill. Sin hallazgos; 4 observaciones anotadas en el registro.)
- [x] 3.4 Correr la suite completa antes de las 22:30 y anotar el resultado. (2026-12-26, en la nube con `LC_ALL=C.UTF-8`: 997 pruebas, 1 falla y 1 omitida. La falla es `VentasPreciosPorSedeTest.anularCobroOConsumoYCorregirReporteDeOtraSedeResponden403`, del cambio `filtrar-ventas-precios-por-sede`: el consumo del personal ya crea el reporte del día y la prueba intenta registrarlo después, así que recibe 409. Antes se corrigió `EsquemaAnterior`, que no deshacía V1_65 ni V1_66 y hacía fallar 7 pruebas de migración y la de restauración.)
