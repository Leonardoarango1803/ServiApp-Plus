# Tasks

## 1. Pruebas primero

- [x] 1.1 Crear `TareasInicioTest`: cada tarea de la tabla con su pendiente y su hecha, permisos, módulo inactivo, otra sede, varios roles, caja de otra persona, mensajes de otra persona, plan Básico y una fuente que falla. Verificar que falla antes de implementar.
- [x] 1.2 Crear `AgendaInicioTest`: semana de lunes a domingo, vencido en el día de hoy, recepción por llegar, turnos propios y de la sede, comprobante en su último día, límite por día y 403 de sede.
- [x] 1.3 Agregar a `RecepcionesTest` la fecha esperada: registrar, cambiar, quitar, fecha anterior, recepción ya recibida y sede sin acceso.

## 2. Base común

- [x] 2.1 Crear `FuenteTareas` y `FuenteAgenda` en `compartido` (D1).
- [x] 2.2 Crear el paquete `inicio` en `plataforma`: servicio con los filtros, el orden y las fallas (D2 a D6, D10), y las rutas `GET /api/v1/inicio/tareas` y `GET /api/v1/inicio/agenda`. Verificar que responden 403 sin empresa seleccionada.

## 3. Recepción

- [x] 3.1 Migración de empresa con `llegada_esperada`, el dato al registrar, en el detalle y en la ruta para cambiarlo, con auditoría (D9). Verificar con `RecepcionesTest` en verde.

## 4. Fuentes de los módulos

- [x] 4.1 Tareas de `caja` e `inventario`.
- [x] 4.2 Tareas de `compras`, `ventas` y `finanzas`.
- [x] 4.3 Tareas de `personal`, `tiendaweb`, `mesaayuda` y `facturacion`. Verificar con `TareasInicioTest` en verde.
- [x] 4.4 Agenda: vencimientos (D7) y las fuentes de `compras`, `personal` y `facturacion` (D8). Verificar con `AgendaInicioTest` en verde.
- [x] 4.5 Comprobar que el número de consultas a la base no crece con la cantidad de datos (D10).

## 5. Documentación y verificación

- [x] 5.1 Actualizar `backend/README.md` con las rutas, las tareas y la fecha esperada. En `PROTOTYPE/diseno/01-inicio-y-menu`, tocar una tarea abre su pantalla en vez de marcarla. En `06-compras`, agregar la fecha esperada.
- [x] 5.2 Correr las pruebas del área: las de 1.1 a 1.3, `AvisosBandejaTest`, `AvisosSedeTest`, `AvisosComprobantesTest`, `TrasladosTest`, `CajaOperacionTest`, `PersonalTest`, `SedeEnConsultasTest`, `PlanesModulosTest`, `RutasApiTest` y `ArquitecturaModulosTest`. Todas en verde.
- [x] 5.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos.
- [x] 5.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Notas de la implementación

- Pruebas: `TareasInicioTest` (8), `AgendaInicioTest` (2) y `RecepcionesTest` (6, con la fecha esperada). Con el código anterior fallan 10 de las 11 nuevas; la del 403 sin empresa ya se cumplía antes.
- Sin prueba propia: pagar gastos, alquileres y préstamos, y atender pedidos web. Las dos reutilizan las consultas de la bandeja.
- Decisiones tomadas al programar:
  - La migración es V1_83, y `EsquemaAnterior` llega hasta ella.
  - Cambiar la fecha de una recepción que ya llegó responde 409, como pide la spec, aunque el resto del módulo responde 422 en los errores de estado.
  - Una entrega directa con fecha esperada responde 400.
  - Finanzas usa los vencimientos de sus servicios, porque el saldo de una cuota no está guardado.
  - Reponer productos usa `bajoMinimoEnSede` sede por sede.
  - La asistencia compara con la hora de Lima en la base.
  - La agenda acepta fechas hasta 5 años antes o después de hoy (400 fuera de ese rango).
- Suite completa: 1385 pruebas, 0 fallos y 1 omitida. Maven falla después, al empaquetar sin red.
- 5.4 lo hizo un revisor independiente, porque la skill `security-audit` no está en este entorno. El resultado está en el registro.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-25, sin cambios. Falta programarlo.
- Archivar con sincronización de specs y hacer el commit con `Refs #31` (o `Closes #31` si el otro cambio del issue ya está hecho), cuando el dueño lo pida.
