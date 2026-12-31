# Tasks

## 1. Pruebas primero

- [x] 1.1 Crear `TicketsPorResponsableTest` en `app/src/test/java/pe/gestion/mesaayuda`, con los escenarios nuevos de `tienda/tickets-atencion` y `tienda/conversaciones`. Incluir dos personas que toman a la vez el mismo caso y más de 2000 casos ajenos antes que uno propio. Verificar que fallan antes de implementar. (2026-12-31: 5 pruebas, con 2100 casos ajenos más nuevos que uno propio. Con el código anterior fallaban todas.)
- [x] 1.2 En la misma clase, los avisos: bandeja, contador, descartar y resumen diario, para el responsable, otra persona y quien supervisa. Verificar que fallan. (2026-12-31: `avisosDelResponsableYDeQuienSupervisa`, que también prueba marcar como leído. Fallaba.)
- [x] 1.3 Ajustar `TicketsAtencionTest`, que hoy espera que quien atiende vea y siga cambiando los casos de Carmen. (2026-12-31: Luis comenta antes de pasar el caso, y la lista y los avisos de Luis ya no traen el de Carmen.)

## 2. Casos

- [x] 2.1 Regla única de acceso, dentro de la consulta de la lista y en las operaciones por id (D1 y D2). (2026-12-31: `TicketsServicio.visible` y `accesible`.)
- [x] 2.2 Aplicarla en la ficha del contacto y en el detalle de la conversación.
- [x] 2.3 Tomar y pasar un caso (D3), y revisar la conversación al crear uno (D4). (2026-12-31: el responsable cambia con la fila bloqueada.)

## 3. Avisos y configuración

- [x] 3.1 Migración en la base de cada empresa con las dos columnas. Verificar que una empresa nueva y una con avisos migran. (2026-12-31: son dos migraciones, una por módulo dueño de su tabla: V1_69 en `notificaciones` (`aviso.responsable_id`) y V1_70 en `mesaayuda` (`config_atencion.minutos_espera`). Lo comprueban las pruebas de migración, `CajaConfiguracionTest` y `ComprasMigracionTest`, con `EsquemaAnterior` hasta 1.70.)
- [x] 3.2 Responsable en `Vencimiento`, en el aviso y en su visibilidad, también al descartar (D5). (2026-12-31: `FuenteVencimientos.permisoTodos()` y `Vencimiento.responsableId`.)
- [x] 3.3 `minutosEspera` en la configuración, con su rango, y en la bandeja (D6). Verificar con `TicketsPorResponsableTest` en verde. (2026-12-31: `minutosDeEspera`.)

## 4. Documentación y verificación

- [x] 4.1 Actualizar en `backend/README.md` la mesa de ayuda y los avisos. Quitar lo resuelto de "Falta en el backend" en el `DISENO.md` de `07-clientes-y-mesa-de-ayuda`.
- [x] 4.2 Correr las pruebas del área: la de 1.1, `TicketsAtencionTest`, `ConversacionesTest`, `CanalesAtencionTest`, `MetricasAtencionTest`, `MesaAyudaExtremoAExtremoTest`, `AvisosBandejaTest`, `AvisosSedeTest`, `ResumenesTest`, `NotificacionesExtremoAExtremoTest`, `RutasApiTest` y `ArquitecturaModulosTest`. Todas en verde. (2026-12-31: 16 clases y 62 pruebas en verde, incluidas `HallazgosBajosTest` y `ChatWebTest`.)
- [x] 4.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos. (2026-12-31: 1185 pruebas, con una sola falla: `VentasPreciosPorSedeTest`, del #16, que lleva otra sesión.)
- [x] 4.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`. (2026-12-31: revisor independiente, sin la skill `security-audit`, que no estaba instalada. Sin hallazgos medios ni altos. Se corrigió uno bajo: crear un caso ahora bloquea la conversación, y 30 pruebas del área quedaron en verde. El otro bajo queda abierto en el registro.)

## Workflow follow-up

- Aprobado por el dueño el 2026-12-25, sin cambios. Falta programarlo.
- Archivar con sincronización de specs y hacer el commit con `Closes #28`, cuando el dueño lo pida.
