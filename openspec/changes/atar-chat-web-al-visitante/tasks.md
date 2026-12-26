# Tasks

## 1. Pruebas que fallan antes de corregir

- [ ] 1.1 Crear `ChatWebRepeticionTest` con los escenarios de "Repetición del inicio del chat": reintento del mismo visitante, otra IP, otro nombre, otro teléfono, otro primer mensaje y repetición tardía (moviendo `creado_en`). En cada rechazo, comprobar que no vuelve historial ni token y que el token del visitante sigue sirviendo. Correr la clase y verificar que falla antes de implementar.

## 2. Repetición atada al visitante

- [ ] 2.1 Agregar la migración `V1_65__chat_huella_inicio.sql` en `mesaayuda` con la columna `huella_inicio VARCHAR(64)` en `conversacion`, y el campo `huellaInicio` en la entidad.
- [ ] 2.2 En `ChatAtencionServicio.iniciar`: calcular la huella, guardarla al crear y, al repetir la clave, responder 409 `CONFLICTO` si falta, no coincide o el chat tiene más de 10 minutos, antes de `reemitir`.
- [ ] 2.3 Actualizar la descripción OpenAPI de `POST /publico/tiendas/{slug}/chat` con la regla de repetición y el requisito de la clave.

## 3. Documentación y verificación

- [ ] 3.1 Actualizar `backend/README.md`: la regla de repetición, el requisito de la clave para el cliente de la tienda web y el cambio en la lista de cambios cubiertos.
- [ ] 3.2 Correr las pruebas del área sin otro Maven en el árbol: `ChatWebRepeticionTest`, las clases de `pe.gestion.mesaayuda` y `pe.gestion.tiendaweb`, y `ArquitecturaModulosTest`. Todas en verde.
- [ ] 3.3 Hacer la revisión de seguridad del diff con la skill `security-audit` en modo revisión de un cambio, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`, marcar el hallazgo del chat como corregido y dejar el dato del dueño: el cliente de la tienda web aún no existe y será un producto aparte.
- [ ] 3.4 Correr la suite completa antes de las 22:30 y anotar el resultado.
