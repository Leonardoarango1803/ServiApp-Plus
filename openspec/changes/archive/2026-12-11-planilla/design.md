# Design: planilla

## Context

La motivación está en proposal.md. El comportamiento está en los specs nuevos `tienda/asistencia` y `tienda/planilla`, y en los deltas de `tienda/personal`, `tienda/ventas`, `tienda/caja` y `tienda/fondo-guardado`. Los deltas agregan requisitos; solo cambia "Adelantos pendientes al cesar".

Estado del código que condiciona el diseño:

- **Personal (`tienda/personal`):**
  - `Puesto` guarda `tipoRemuneracion` (MENSUAL, QUINCENAL, SEMANAL, DIARIA o POR_HORA) y su historial en `puesto_remuneracion`.
  - `Horario` asigna un `Turno` (`hora_inicio`, `hora_fin`, `descanso_minutos`) a un empleado en una `fecha`. La asignación puede ser por fechas sueltas o por patrón semanal, así que ya admite horarios rotativos.
  - `Adelanto` (tabla `adelanto`) tiene `saldo` y estado PENDIENTE o DESCONTADO. `AdelantosServicio` implementa `compartido.api.AdelantosPersonal`, que usa la caja.
- **Ventas:**
  - Las líneas de la venta detallada ya tienen descuento manual.
  - El medio de pago se reconoce por atributos de la lista `MEDIO_PAGO` (`aCuenta`, `efectivo`).
  - El reporte diario acepta aportes con historial de origen; hoy los usan los cierres de caja.
- **Caja:**
  - `RegistroCaja` crea movimientos sin naturaleza.
  - Los egresos manuales validan EFECTIVO_INSUFICIENTE en DETALLADO/AMBOS.
  - `FondoServicio.salida` exige CAJA:OPERAR y una categoría que no sea `sistema`.
  - Los resúmenes agrupan por naturaleza los egresos y salidas por un lado, y los ingresos y entradas por otro.
- **Persistencia:** la última migración de empresa es `V1_11__cuentas_cobrar` y la de control `V1_4__cobranzas`. Las versiones de empresa son únicas entre módulos.
- **Módulos:** las contrataciones son por empresa. `MigradorEmpresas` resincroniza los permisos del Administrador después de migrar, así que `PERSONAL:ASISTENCIA` llega solo a las empresas que ya tienen `PERSONAL`.

## Goals / Non-Goals

**Goals:**
- Que la grilla de asistencia reemplace a la libreta, y que el pago de cada empleado salga de ella sin cálculo manual.
- Que cada cargo (adelanto o consumo) se descuente una sola vez y se pueda restituir al anular.
- Que el dinero del pago salga de la caja o del fondo en la misma transacción que el pago.
- Que el modelo quede listo para agregar después el cálculo legal sin rehacer las tablas.

**Non-Goals:**
- Aportes y beneficios legales, PLAME y boletas firmadas.
- Marcación con reloj; las horas se escriben a mano.
- Pagar un periodo en varias partes o con varios orígenes.
- Notificaciones activas de las alertas: por ahora solo se consultan.

## Decisions

### D1. Todo en `tienda/personal`, con la planilla protegida por `PLANILLA`

La asistencia, las condiciones de pago y los cargos son datos del personal y se protegen con el módulo `PERSONAL`. La asistencia usa los permisos `PERSONAL:ASISTENCIA` y `PERSONAL:VER`.

La planilla va en `pe.gestion.personal.planilla`, con `@RequiereModulo(Modulos.PLANILLA)`. Tiene que escribir sobre cargos y cerrar la asistencia en la misma transacción. Un módulo Maven aparte obligaría a abrir casi todo personal en `compartido.api`.

### D2. Contratos entre módulos

- **`compartido.api.CargosPersonal`** reemplaza a `AdelantosPersonal`. Lo implementa personal; la caja actualiza su uso.

  ```java
  public interface CargosPersonal {
      void verificarActivo(UUID empleadoId, String campo);           // EMPLEADO_CESADO
      UUID registrarCargo(String tipo, UUID empleadoId, LocalDate fecha, BigDecimal monto, String descripcion,
                          String origen, UUID referenciaId);
      void anularCargo(UUID cargoId);                                 // CONSUMO_DESCONTADO si tiene descuentos
  }
  ```

- **`compartido.api.PagosPersonalCaja`** lo implementa caja; la planilla lo resuelve con `ObjectProvider`.

  ```java
  public interface PagosPersonalCaja {
      record PagoCaja(UUID movimientoId, LocalDate fecha, BigDecimal monto) {}
      record Salida(UUID movimientoId, UUID sesionId, UUID apartadoId) {}
      boolean disponible();
      Salida pagarDesdeCaja(UUID sedeId, UUID cajaId, UUID empleadoId, BigDecimal monto, UUID pagoId, String motivo);
      Salida revertirEnCaja(UUID sedeId, UUID cajaId, UUID empleadoId, BigDecimal monto, UUID pagoId, String motivo);
      Salida pagarDesdeFondo(UUID sedeId, UUID apartadoId, String responsable, BigDecimal monto, LocalDate fecha,
                             UUID pagoId, String motivo);
      Salida revertirEnFondo(UUID sedeId, UUID apartadoId, BigDecimal monto, LocalDate fecha, UUID pagoId, String motivo);
      List<PagoCaja> pagosPersonal(UUID sedeId, UUID empleadoId, LocalDate desde, LocalDate hasta);
  }
  ```

  Comportamiento de los métodos:
  - **`pagarDesdeCaja`:**
    - Resuelve la sesión como `RegistroCajaServicio`, pero exige siempre una sesión abierta (CAJA_NO_ABIERTA).
    - Bloquea la sesión y valida EFECTIVO_INSUFICIENTE en DETALLADO/AMBOS.
    - Crea un egreso de efectivo con origen `PAGO_PLANILLA`, categoría `PAGO_PLANILLA` y naturaleza PAGO_PERSONAL.
  - **`revertirEnCaja`:** crea el ingreso con origen `ANULACION_PAGO_PLANILLA` y `reversion = true`.
  - **`pagarDesdeFondo` y `revertirEnFondo`:** reutilizan el bloqueo y el control de saldo de `FondoServicio`, pero no exigen CAJA:OPERAR.
  - **`pagosPersonal`:** devuelve los egresos PAGO_PERSONAL a nombre del empleado cuyo origen no es `PAGO_PLANILLA`.

**Datos de la empresa para la boleta:**
- `EmpresaActual.datos()` en `compartido.api` devuelve el RUC y la razón social. Lo implementa plataforma leyendo la base de control.
- `SedeConsulta.nombre(sedeId)` devuelve el nombre de la sede.

### D3. Reversiones explícitas en caja y fondo

Se agrega `reversion BOOLEAN NOT NULL DEFAULT FALSE` a `caja_movimiento` y a `fondo_movimiento`. Un ingreso o entrada con `reversion` resta de `egresosPorNaturaleza` / `salidasPorNaturaleza` y del gasto del negocio, en lugar de sumarse a los ingresos. El efectivo esperado y los saldos no cambian de lógica.

### D4. Listas, parámetros y catálogo (control `V1_5__planilla`)

- **Módulo:** `PLANILLA`, con su dependencia de `PERSONAL` y los permisos `PLANILLA:VER`, `PLANILLA:GESTIONAR` y `PLANILLA:PAGAR`. Se agrega a los planes `...0001` y `...0003`.
- **Permiso:** `PERSONAL:ASISTENCIA` en el módulo `PERSONAL`.
- **Parámetros:**
  - `DESCUENTO_PERSONAL` (DECIMAL, `0`).
  - `HORA_CAMBIO_TURNO` (TEXTO, `14:00`).
- **Listas globales:**
  - `MEDIO_PAGO` `PLANILLA` "Descuento por planilla", con `{"planilla": true}`. No es efectivo, así que la caja lo trata como información.
  - `CATEGORIA_EGRESO_CAJA` `PAGO_PLANILLA`, con `{"naturaleza": "PAGO_PERSONAL", "sistema": true}`.
- **Validaciones nuevas:** un cobro de cuentas por cobrar y un reporte diario declarado a mano no aceptan el medio `PLANILLA`. Los consumos solo entran al reporte por la ruta de consumos.

### D5. Modelo de datos

**Personal (`V1_12__asistencia_planilla`)**

Cambios en tablas existentes:
- **`empleado`:**
  - Régimen: `regimen_laboral`, `sistema_pension`, `afp`, `cuspp`.
  - Condiciones de pago: `tipo_empleado` (PERMANENTE o EVENTUAL), `fin_previsto`, `frecuencia_pago`, `dia_pago` (1–7, ISO; solo SEMANAL) e `inicio_pagos`.
  - Todas con CHECK y valores por defecto. Los empleados existentes reciben condiciones desde su puesto (D6) e `inicio_pagos` igual a la fecha de la migración (o a su ingreso, si es posterior), para no reclamar pagos anteriores al sistema.
- **`condicion_pago`:** tabla nueva con el historial de tarifas: `empleado_id`, `vigente_desde`, `modalidad`, `tarifa_completo`, `tarifa_medio`, `tarifa_hora_extra` y `sueldo`. Es única por (`empleado_id`, `vigente_desde`).
- **`turno.jornada`:** COMPLETA por defecto, o MEDIA.
- **`adelanto` → `cargo_personal`:**
  - `ALTER TABLE ... RENAME` y se agregan `tipo` (default ADELANTO), `descripcion`, `origen` y `motivo_condonacion`.
  - `movimiento_caja_id` se renombra a `referencia_id`.
  - Los estados admiten CONDONADO y ANULADO.

Tablas nuevas de asistencia:
- **`asistencia`:** `empleado_id`, `fecha`, `marca`, `hora_salida`, `decision`, `horas_extra` (NUMERIC 5,2), `observacion` y `periodo_id`. El `periodo_id` se llena al confirmar y es el cierre. Es única por (`empleado_id`, `fecha`).
- **`alerta_atendida`:** `empleado_id`, `desde`, `nota` y la auditoría.

Tablas nuevas de planilla:
- **`periodo_pago`:**
  - Identificación: `empleado_id`, `sede_id`, `tipo` (REGULAR o LIQUIDACION), `frecuencia`, `modalidad`, `desde`, `hasta` y `estado` (BORRADOR, CONFIRMADO, PAGADO o ANULADO).
  - Conteos: `dias_completos`, `medios_dias`, `descansos`, `faltas`, `sin_marcar` y `horas_extra`.
  - Importes: `base`, `descuento_faltas`, `descuento_medios`, `importe_horas_extra`, `bonos`, `otros_descuentos`, `pagos_a_cuenta`, `cargos_pendientes`, `descuento_cargos`, `descuento_cargos_fijado` y `neto`.
  - Cierre y anulación: `condonar_no_cubierto`, `motivo_condonacion`, `motivo_anulacion`, `confirmado_por` y `confirmado_en`.
  - Índice único parcial por (`empleado_id`, `desde`) WHERE `estado <> 'ANULADO'`.
- **`periodo_dia`:** foto de cada día al calcular, para la boleta: `fecha`, `marca`, `horas_extra`, `tarifa` e `importe`.
- **`periodo_concepto`:** BONO o DESCUENTO, con descripción y monto.
- **`periodo_pago_cuenta`:** `movimiento_caja_id`, `fecha`, `monto`, `excluido` y `vigente`, con un índice único parcial sobre `movimiento_caja_id` WHERE `vigente AND NOT excluido`.
- **`periodo_descuento_cargo`:** `cargo_id`, `monto` y `vigente`.
- **`pago_planilla`:**
  - Origen y monto: `periodo_id`, `origen`, `monto`, `fecha`, `medio` y `numero_operacion`.
  - Referencias en caja y fondo: `caja_id`, `sesion_caja_id`, `movimiento_id` y `apartado_id`.
  - Estado y anulación: `estado`, `motivo_anulacion` y `movimiento_reversion_id`.
  - `idempotencia` UNIQUE.

**Ventas (`V1_13__consumo_personal`)**
- `venta`: `empleado_id`, `descuento_personal` y `cargo_id` (el cargo CONSUMO que creó, para anularlo con la venta).
- Las empresas existentes reciben el ítem `PLANILLA` ("Descuento por planilla") en `MEDIO_PAGO`.
- `consumo_personal`, para el modo reporte diario: `sede_id`, `fecha`, `empleado_id`, `monto`, `descripcion`, `cargo_id` y `estado`.

**Caja (`V1_14__reversiones`):**
- La columna `reversion` en `caja_movimiento` y en `fondo_movimiento`.
- `fondo_movimiento.referencia_id`, que apunta al pago de planilla.
- `fondo_movimiento.origen` pasa a VARCHAR(30), porque ANULACION_PAGO_PLANILLA no cabe en 20 caracteres.
- Las empresas existentes reciben la categoría de sistema `PAGO_PLANILLA` en `CATEGORIA_EGRESO_CAJA`.

### D6. Condiciones por defecto desde el puesto

| Puesto | Condiciones propuestas |
| --- | --- |
| DIARIA | POR_DIA: `tarifa_completo = monto`, `tarifa_medio = monto / 2`, hora extra 0, frecuencia SEMANAL con `dia_pago` = día de la semana anterior al de la fecha de ingreso, para que el primer periodo sea una semana completa (quien entra un miércoles cobra los martes) |
| MENSUAL, QUINCENAL, SEMANAL | SUELDO_FIJO con esa frecuencia (SEMANAL usa el mismo `dia_pago`) |
| POR_HORA | Ninguna: el alta exige las condiciones |

La migración aplica la misma regla a los empleados existentes. Para los de puesto POR_HORA crea condiciones POR_DIA con tarifas en 0, y la planilla los marca para que se completen.

### D7. Periodos

Inicio del siguiente periodo: `ultimo.hasta + 1`, o `inicio_pagos` si no hay periodos no anulados. El fin depende de la frecuencia:
- **DIARIA:** el mismo día.
- **SEMANAL:** la primera fecha mayor o igual al inicio cuyo `getDayOfWeek()` es `dia_pago`. Para Brígida, que cobra los martes, la semana va de miércoles a martes.
- **QUINCENAL:** el 15 o el último día del mes.
- **MENSUAL:** el último día del mes.
- **AL_TERMINO:** no genera periodos regulares.

Pagos por hacer de una sede y una fecha:
- Para cada empleado activo, se recorren los periodos desde el siguiente mientras `hasta <= fecha`.
- Se agregan los periodos BORRADOR o CONFIRMADO de la sede.
- Los cesados sin liquidación aparecen como "liquidación pendiente".
- Un periodo cuyo `hasta` supera la fecha de cese no se genera: corresponde la liquidación.

### D8. Cálculo

Vínculo dentro del periodo: desde `max(desde, ingreso)` hasta `min(hasta, cese)`.

**POR_DIA:** para cada día del vínculo se toma la `condicion_pago` vigente ese día:
- COMPLETO suma `tarifa_completo` y MEDIO_DIA suma `tarifa_medio`.
- Las horas extra suman `horas × tarifa_hora_extra`.
- Los días sin fila de asistencia cuentan en `sin_marcar`.

**SUELDO_FIJO:**
- `valorDia = sueldo / 30, 15 o 7`, con el sueldo vigente al último día del vínculo.
- Base: el sueldo completo si el vínculo cubre todo un ciclo de la frecuencia; si no, `min(sueldo, valorDia × días del vínculo)`.
- Descuentos: `descuento_faltas = valorDia × faltas` y `descuento_medios = valorDia / 2 × medios`.
- Los DESCANSO no descuentan. Los días sin marcar no descuentan, pero impiden confirmar.

**Cargos y neto:**
- `cargos_pendientes` es la suma del saldo de los cargos PENDIENTE del empleado.
- El descuento propuesto es `min(pendientes, ingresos − otros descuentos)`, con piso 0.
- El valor fijado se respeta, recortado a ese máximo; recalcular apaga `descuento_cargos_fijado`.

**Redondeo:** escala 6 en los intermedios y HALF_UP a 2 decimales en los importes guardados.

### D9. Extensión pasado el cambio de turno

Al registrar MEDIO_DIA con `horaSalida`:
1. El fin de referencia es la `hora_fin` del horario del empleado en esa fecha; si no tiene horario, es `HORA_CAMBIO_TURNO`.
2. Si `horaSalida` es mayor, se exige `decision`:
   - CONTAR_COMPLETO guarda la marca como COMPLETO.
   - HORAS_EXTRA guarda MEDIO_DIA con `horas_extra = (salida − fin)` en horas con dos decimales, o con el valor enviado.
3. Sin `decision`, responde 422 DECISION_REQUERIDA con `horasCalculadas`.

### D10. Alertas calculadas al consultar

No hay tareas programadas. Al consultar la grilla o las alertas, para cada empleado activo se recorren los días desde `max(ingreso, hoy − 30)` hasta ayer:
- Se saltan los DESCANSO.
- Se acumulan rachas de faltas o días sin marcar.
- Una racha de dos o más genera una alerta con `desde` y `hasta`.

Si existe `alerta_atendida` con el mismo empleado y `desde`, la alerta se muestra como atendida.

### D11. Concurrencia e idempotencia

- **Generar:** se bloquea la fila del empleado y el índice parcial de `periodo_pago` evita duplicados. Un conflicto se responde como 409.
- **Confirmar:**
  - Se bloquean los cargos pendientes y el descuento se reparte en orden FIFO por (`fecha`, `creado_en`).
  - Si el saldo no alcanza, se lanza PERIODO_DESACTUALIZADO.
  - Los pagos a cuenta se reservan con el índice parcial; una violación también se traduce a PERIODO_DESACTUALIZADO.
  - Se marcan `asistencia.periodo_id` y se comprueba que `sin_marcar = 0` (ASISTENCIA_INCOMPLETA).
- **Pagar:** se bloquean los periodos. Si alguno está en BORRADOR, se confirma en la misma transacción. Un pago de varios periodos es todo o nada.
- **Idempotencia:** se guarda `clave + ":" + periodoId`.
- **Editar la asistencia:** se rechaza con ASISTENCIA_CERRADA si `periodo_id` no es nulo.

### D12. Liquidación

Es un `periodo_pago` con `tipo = LIQUIDACION`:
- `desde` es el día siguiente al último periodo no anulado, o `inicio_pagos` si no hay ninguno; `hasta` es la fecha de cese.
- Si `desde > hasta`, la base es 0.00.
- Para confirmar hay que indicar `condonarNoCubierto` cuando queda saldo no cubierto. Si es verdadero, los cargos con saldo pasan a CONDONADO con su motivo.
- Anular la liquidación revierte también la condonación.
- `PersonalServicio.cesar` agrega `cargosPendientes` y, si `PLANILLA` está activo, `liquidacionPendiente: true`.

### D13. API

**Asistencia (`/api/v1/asistencia`):**

| Método | Ruta | Permiso |
| --- | --- | --- |
| PUT | `/empleados/{empleadoId}/{fecha}` `{marca, horaSalida?, decision?, horasExtra?, observacion?}` | PERSONAL:ASISTENCIA |
| DELETE | `/empleados/{empleadoId}/{fecha}` | PERSONAL:ASISTENCIA |
| POST | `/propuesta` `{sedeId, empleadoId?, desde, hasta}` | PERSONAL:ASISTENCIA |
| GET | `/grilla?sedeId&desde&hasta` | PERSONAL:VER |
| GET | `/alertas?sedeId` | PERSONAL:VER |
| POST | `/alertas/atencion` `{empleadoId, desde, nota}` | PERSONAL:ASISTENCIA |

**Planilla (`/api/v1/planillas`):**

| Método | Ruta | Permiso |
| --- | --- | --- |
| GET | `/por-hacer?sedeId&fecha` | VER |
| POST | `/periodos` `{empleadoId}` o `{sedeId, fecha}` en lote → 201 | GESTIONAR |
| GET | `/periodos?sedeId&empleadoId&estado&tipo&desde&hasta` y `/periodos/{id}` | VER |
| POST | `/periodos/{id}/recalculo`, y DELETE `/periodos/{id}` en BORRADOR | GESTIONAR |
| PATCH | `/periodos/{id}` `{descuentoCargos, pagosACuentaExcluidos[]}` | GESTIONAR |
| POST/PUT/DELETE | `/periodos/{id}/conceptos[/{conceptoId}]` | GESTIONAR |
| POST | `/periodos/{id}/confirmacion` `{condonarNoCubierto?, motivoCondonacion?}` | GESTIONAR |
| POST | `/periodos/{id}/anulacion` `{motivo}` | GESTIONAR |
| POST | `/pagos` `{periodos[], origen, cajaId?, apartadoId?, medio?, numeroOperacion?, fecha?}` + `Idempotency-Key` → 201 o 200 | PAGAR |
| POST | `/pagos/{pagoId}/anulacion` `{motivo, cajaId?}` | PAGAR |
| GET | `/resumen?sedeId&fecha`, `/periodos/{id}/boleta` y `/empleados/{empleadoId}/pagos` | VER |
| POST | `/liquidaciones` `{empleadoId}` → 201 | GESTIONAR |

**Personal:**
- El empleado agrega el régimen y las condiciones de pago.
- `PUT /api/v1/personal/empleados/{id}/condiciones-pago` crea una nueva vigencia.
- `GET /api/v1/personal/empleados/{id}/cargos?tipo&estado` lista los cargos; `/adelantos` sigue funcionando y filtra el tipo ADELANTO.
- El turno agrega `jornada`.

**Ventas:**
- La venta acepta `empleadoId` y `aplicarDescuentoPersonal`.
- `POST /api/v1/ventas/consumos-personal` registra un consumo, y `POST /api/v1/ventas/consumos-personal/{id}/anulacion` lo anula.

## Risks / Trade-offs

- **[Días sin marcar bloquean la confirmación]** Si la cajera no marca, no puede pagar. → La propuesta desde horarios y el detalle de los días faltantes en el error lo resuelven en un paso; es preferible a pagar mal.
- **[Renombrar `adelanto` a `cargo_personal`]** Toca código de caja y personal. → Lo cubren las pruebas existentes de adelantos y caja; la ruta `/adelantos` se conserva.
- **[Alertas calculadas en cada consulta]** Pueden ser costosas con muchos empleados. → La ventana es de 30 días por sede y las pymes tienen pocos empleados; se puede materializar después.
- **[Divisores fijos 30/15/7 para sueldo fijo]** → Es la convención usual; se corrige con conceptos manuales.
- **[Inicio de pagos en la migración]** Los empleados existentes empiezan a pagarse desde el día de la migración. → El encargado puede cambiar `inicio_pagos` mientras el empleado no tenga periodos.

## Migration Plan

1. La migración de control `V1_5__planilla` crea el módulo, los permisos, los parámetros y los valores de lista. `MigradorEmpresas` resincroniza `PERSONAL:ASISTENCIA` para los Administradores.
2. Las migraciones de empresa `V1_12`, `V1_13` y `V1_14` renombran adelantos a cargos, crean las condiciones de pago desde el puesto y agregan las tablas nuevas. No pierden datos.
3. `PLANILLA` se contrata por empresa; la asistencia y los cargos funcionan con solo `PERSONAL`.
4. Reversión: deshabilitar `PLANILLA`. Las demás columnas tienen valores por defecto compatibles.

## Open Questions

- ¿Las alertas de ausencia deben enviarse al dueño (WhatsApp o correo)? Queda para el cambio de notificaciones.
