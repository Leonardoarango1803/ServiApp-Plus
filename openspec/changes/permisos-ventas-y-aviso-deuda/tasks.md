# Tasks

## 1. Pruebas primero

- [ ] 1.1 Crear `PermisosVentasTest` en `app/src/test/java/pe/gestion/ventas`, con los escenarios de "Permiso para el descuento a mano" y de "Anulación de cobros". Incluir que un rechazo no registra nada. Verificar que fallan antes de implementar.
- [ ] 1.2 Crear `AvisoDeudaPersonalTest` en `app/src/test/java/pe/gestion/planilla`, con los escenarios de "Aviso de deuda del personal" y "Próximo pago estimado". Revisar que la respuesta no contenga el sueldo ni la deuda. Verificar que fallan.

## 2. Permisos

- [ ] 2.1 Migración en la base de control con `VENTAS:DESCONTAR`. Verificar que el rol Administrador de una empresa nueva y de una existente lo recibe.
- [ ] 2.2 Pedir el permiso al calcular las líneas, según D1.
- [ ] 2.3 Pedir `VENTAS:ANULAR` para anular un cobro y sacar el efectivo de la sesión donde entró, según D4. Verificar con `PermisosVentasTest` en verde.

## 3. Aviso de deuda

- [ ] 3.1 Consulta en `CargosPersonal` que responda sí o no, implementada en `personal` según D5.
- [ ] 3.2 `superaProximoPago` en el cálculo previo, la venta y el consumo del personal. Verificar con `AvisoDeudaPersonalTest` en verde.

## 4. Documentación y verificación

- [ ] 4.1 Actualizar en `backend/README.md` los permisos y las respuestas de ventas. Quitar de "Falta en el backend" lo resuelto en los `DISENO.md` de `04-ventas-y-caja` y `12-ajustes`.
- [ ] 4.2 Correr las pruebas del área: las de 1.1 y 1.2, `VentasTest`, `CuentasPorCobrarTest`, `VentasPromocionesTest`, `ConsumoPersonalTest`, `PlanillaTest`, `CajaOperacionTest`, `CuentasDineroTest`, `AutenticacionTest`, `RutasApiTest` y `ArquitecturaModulosTest`. Todas en verde.
- [ ] 4.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos.
- [ ] 4.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-25, sin cambios. Falta programarlo.
- Antes de programar, revisar si el issue #16 (consultas y anulaciones sin revisión de sede) ya se corrigió: anular un cobro está entre ellas.
- Archivar con sincronización de specs y hacer el commit con `Refs: #26`, cuando el dueño lo pida. El issue se cierra con el cambio de productos.
