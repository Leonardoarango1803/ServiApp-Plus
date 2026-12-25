# Tasks

## 1. Pruebas primero

- [ ] 1.1 Crear `TicketsPorResponsableTest` en `app/src/test/java/pe/gestion/mesaayuda`, con los escenarios nuevos de `tienda/tickets-atencion` y `tienda/conversaciones`. Incluir dos personas que toman a la vez el mismo caso y más de 2000 casos ajenos antes que uno propio. Verificar que fallan antes de implementar.
- [ ] 1.2 En la misma clase, los avisos: bandeja, contador, descartar y resumen diario, para el responsable, otra persona y quien supervisa. Verificar que fallan.
- [ ] 1.3 Ajustar `TicketsAtencionTest`, que hoy espera que quien atiende vea y siga cambiando los casos de Carmen.

## 2. Casos

- [ ] 2.1 Regla única de acceso, dentro de la consulta de la lista y en las operaciones por id (D1 y D2).
- [ ] 2.2 Aplicarla en la ficha del contacto y en el detalle de la conversación.
- [ ] 2.3 Tomar y pasar un caso (D3), y revisar la conversación al crear uno (D4).

## 3. Avisos y configuración

- [ ] 3.1 Migración en la base de cada empresa con las dos columnas. Verificar que una empresa nueva y una con avisos migran.
- [ ] 3.2 Responsable en `Vencimiento`, en el aviso y en su visibilidad, también al descartar (D5).
- [ ] 3.3 `minutosEspera` en la configuración, con su rango, y en la bandeja (D6). Verificar con `TicketsPorResponsableTest` en verde.

## 4. Documentación y verificación

- [ ] 4.1 Actualizar en `backend/README.md` la mesa de ayuda y los avisos. Quitar lo resuelto de "Falta en el backend" en el `DISENO.md` de `07-clientes-y-mesa-de-ayuda`.
- [ ] 4.2 Correr las pruebas del área: la de 1.1, `TicketsAtencionTest`, `ConversacionesTest`, `CanalesAtencionTest`, `MetricasAtencionTest`, `MesaAyudaExtremoAExtremoTest`, `AvisosBandejaTest`, `AvisosSedeTest`, `ResumenesTest`, `NotificacionesExtremoAExtremoTest`, `RutasApiTest` y `ArquitecturaModulosTest`. Todas en verde.
- [ ] 4.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos.
- [ ] 4.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-25, sin cambios. Falta programarlo.
- Archivar con sincronización de specs y hacer el commit con `Closes #28`, cuando el dueño lo pida.
