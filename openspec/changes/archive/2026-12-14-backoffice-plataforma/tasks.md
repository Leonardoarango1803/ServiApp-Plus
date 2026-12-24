## 1. Migraciones y operadores

- [x] 1.1 Escribir la migración de control `V1_13__backoffice.sql` (plataforma): tablas `periodo_suscripcion`, `suscripcion`, `pago_suscripcion`, `empresa_evento`, `empresa_nota`, `implementacion`, `implementacion_paso`, `acceso_soporte` y `acceso_soporte_registro`; `plan.precio_anual` con los semilla (BASICO 499.00, PRO 999.00); límites `SEDES` (PRUEBA 3, BASICO 2, PRO 5); parámetros globales `DIAS_GRACIA` y `SOPORTE_ESCRITURA`; períodos iniciales de las empresas existentes según D2, y su `suscripcion` e `implementacion` en curso. Probar la migración de una empresa en prueba y de una con plan pagado sin vencimiento.
- [x] 1.2 Escribir la migración de control `V1_14__operadores.sql` (auth) con `usuario.rol_operador` (los operadores existentes quedan ADMIN). Agregar el claim `rolOperador`, las autoridades `PLATAFORMA:<ROL>` en `ConfiguracionSeguridad.convertidor()` y que `asegurarOperador` deje la cuenta inicial como ADMIN.
- [x] 1.3 Agregar a `CuentasApi` la gestión de operadores (crear, listar, cambiar rol, desactivar y activar, con la regla de al menos un ADMIN activo y la revocación de sesiones) y las rutas `/api/v1/plataforma/operadores` solo para ADMIN.
- [x] 1.4 Poner `@PreAuthorize` por rol en todas las rutas de `PlataformaController` y `CronogramaTributarioController` según la matriz del spec. Probar que VENTAS no edita planes, SOPORTE no registra pagos, ADMIN puede todo y el último ADMIN no se puede degradar.

## 2. Suscripción, pagos y vencimiento

- [x] 2.1 Crear las entidades y repositorios de período, suscripción y pago, y el servicio `Suscripciones` con `aplicar(empresaId)`: período vigente, `suscripcion`, `empresa.plan_id` y `vence_en`, módulos de origen PLAN con `ContratacionCambiada`, y estado con la gracia de D2. Hacer que el aprovisionamiento cree el período `PRUEBA` al activar la empresa.
- [x] 2.2 Implementar el registro de pagos: validaciones, cálculo de `desde`/`hasta` por ciclo y cantidad, monto esperado con observación obligatoria si difiere, planes desactivados solo para quien ya los tiene, y cambio de plan al empezar el período. Agregar el listado por empresa y el global con el total cobrado.
- [x] 2.3 Implementar la anulación del último pago (solo ADMIN, 409 si no es el último) que restaura el fin, el plan y las condiciones anteriores.
- [x] 2.4 Reescribir la asignación de plan sin pago (período `ASIGNACION` hasta el fin actual, 409 `REQUIERE_PAGO` si está VENCIDA) y la extensión de prueba (1 a 30 días, tope de 60, reactiva una prueba vencida). Actualizar las pruebas existentes que reactivaban con `asignarPlan`.
- [x] 2.5 Cambiar el proceso de las 00:10 para vencer con gracia (la prueba sin gracia), aplicar los períodos que empiezan hoy y registrar los vencimientos en el historial. Probar los escenarios de gracia, fin de gracia, prueba sin gracia y pago estando vencida, con fechas fijas.
- [x] 2.6 Hacer que `LimitesPlan` lea las condiciones de la suscripción y agregar el límite `SEDES` en `SedesServicio`. Probar las condiciones congeladas al editar un plan y un límite bajado por debajo del uso.
- [x] 2.7 Crear `GET /api/v1/suscripcion` para los usuarios de la empresa y la fuente `SUSCRIPCION` de la bandeja (constante en `FuenteVencimientos` y 7 días por defecto en `ConfiguracionAvisos`). Probar el aviso previo, que desaparece al pagar, y la consulta en gracia.

## 3. Planes

- [x] 3.1 Implementar `PUT /planes/{codigo}` (nombre, precios, módulos con dependencias, límites) y la desactivación y reactivación con la regla del último plan de prueba. Probar que editar no cambia el período vigente de las empresas y que el siguiente pago espera el precio nuevo y aplica los módulos nuevos.

## 4. Empresas: listado, ficha, notas e historial

- [x] 4.1 Crear `HistorialEmpresas` y registrar los eventos de registro, activación, estado, plan, pagos, extensión, módulos, notas, implementación y soporte. Exponer `GET /empresas/{id}/historial` con filtro por tipo y paginado.
- [x] 4.2 Implementar el listado `GET /empresas` con búsqueda sin tildes y los filtros de estado, plan, vencimiento, gracia e implementación, paginado.
- [x] 4.3 Crear el contrato `ContadorRecursos` y sus implementaciones en auth, plataforma, almacenes, catálogo, caja y ventas. Ampliar la ficha con suscripción, módulos, uso frente a límites (o no disponible si la base no responde), últimos pagos, implementación y última nota.
- [x] 4.4 Implementar suspensión y reactivación con motivo (alias `/suspender` incluido) y las notas (crear, listar y eliminar por el autor o un ADMIN).

## 5. Implementación

- [x] 5.1 Implementar el checklist: pasos automáticos con los contadores, pasos que no aplican según los módulos contratados, `CAPACITACION` manual, omitir y volver a pendiente, responsable, avance guardado y estado COMPLETA definitivo. Recalcularlo en el proceso nocturno. Probar los escenarios del spec.

## 6. Acceso de soporte

- [x] 6.1 Implementar la apertura del acceso (validaciones, `SOPORTE_ESCRITURA` de la empresa para el modo COMPLETO, un acceso abierto por operador y empresa) y la emisión del token de soporte en auth, sin renovación y con los permisos de los módulos activos.
- [x] 6.2 Controlar en `FiltroContextoEmpresa` el acceso de soporte: rechazo de accesos terminados, modo lectura y registro de cada solicitud. Agregar el cierre por el operador, el listado y el detalle para operadores, y las rutas `/api/v1/soporte/accesos` de la empresa con la revocación.
- [x] 6.3 Probar los escenarios del spec: lectura, escritura en modo lectura, modo completo no permitido, acceso vencido, empresa vencida en modo completo, cambios firmados por el operador, revocación por la empresa y registro de las solicitudes.

## 7. Cierre

- [x] 7.1 Escribir una prueba de extremo a extremo: ventas registra una empresa, la implementa y le cobra el primer mes; el ADMIN sube el precio del plan; la empresa entra en gracia, recibe el aviso, paga el nuevo precio y sigue operando; otra empresa vence tras la gracia; soporte entra en modo lectura con su registro y la empresa lo revoca.
- [x] 7.2 Documentar en `backend/README.md` el backoffice (operadores y roles, empresas, suscripciones y pagos, gracia, planes, implementación, acceso de soporte) y actualizar la sección de plataforma y el párrafo de pruebas.
- [x] 7.3 Correr la suite completa (`mvn -o test`) sin fallos, incluido `ArquitecturaModulosTest`.
