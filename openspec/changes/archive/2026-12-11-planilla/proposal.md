# Propuesta: planilla

## Why

El sistema ya registra empleados, puestos, horarios y los adelantos que salen de la caja, pero no sabe pagar. En la tienda real el pago se lleva en una libreta de asistencia:

- **Marcas de cada día:** `•` es día completo, `M` medio día, `D` descanso acordado y `/` falta. Una línea ondulada cubre los días en que la persona todavía no trabajaba o ya no trabaja.
- **Descuentos:** se anotan en rojo el día en que ocurren (adelantos y prendas que el empleado se lleva "a descontar de mi semana").
- **Día de pago:** cada persona tiene el suyo (Leonardo los viernes, la Sra. Lucy los sábados, Brígida los martes). Ese día se le paga lo trabajado en los 7 días que terminan ahí, menos los descuentos, y el pago sale de la caja como gasto del día.
- **Personal de apoyo:** a veces llega alguien por unos días, y se le paga a diario o al terminar.

Sin esto, el cálculo es manual, los adelantos quedan pendientes para siempre y dos faltas seguidas pueden pasar desapercibidas.

`caja-y-guardado` dejó para este cambio el descuento de adelantos y la liquidación por cese.

## What Changes

- **Asistencia diaria (módulo `PERSONAL`, permiso nuevo `PERSONAL:ASISTENCIA`):**
  - Marca por empleado y día: COMPLETO, MEDIO_DIA, DESCANSO (acordado, no se paga), FALTA_JUSTIFICADA o FALTA_INJUSTIFICADA. Ninguna falta se paga.
  - Si alguien de medio día se queda pasado el cambio de turno, el sistema pide decidir: se cuenta como día completo o se pagan horas extra.
  - Las marcas se pueden proponer desde los horarios programados (fijos o rotativos).
  - Grilla por sede y rango igual a la libreta: marcas, descuentos del día, día de pago y días fuera del vínculo laboral.
  - Alerta cuando un empleado acumula dos días seguidos de falta o sin marcar, sin contar los descansos.
  - Los días de un periodo ya confirmado quedan cerrados.
- **Condiciones de pago por empleado (`PERSONAL`):**
  - Pago por día, con tarifa de día completo, de medio día y de hora extra; o sueldo fijo semanal, quincenal o mensual.
  - Frecuencia de pago: DIARIA, SEMANAL con su día de pago (la semana termina ese día), QUINCENAL, MENSUAL o AL_TERMINO (para personal de apoyo).
  - Tipo de empleado PERMANENTE o EVENTUAL, con fecha de fin prevista opcional.
  - Fecha de inicio de pagos en el sistema. Las tarifas guardan historial por vigencia, y por defecto se toman del puesto.
- **Cargos al personal:** los adelantos se generalizan como cargos. Hay dos tipos: ADELANTO, que se entrega desde la caja, y CONSUMO, una prenda que se lleva a descontar del pago.
- **Consumo del personal en ventas:**
  - Medio de pago nuevo "Descuento por planilla", que exige indicar el empleado y crea el cargo.
  - Precio preferencial opcional con el porcentaje `DESCUENTO_PERSONAL` de la sede, más el descuento manual que ya existe.
  - En modo reporte diario, el consumo se registra con monto y descripción y suma al reporte del día.
- **Planilla (módulo nuevo `PLANILLA`, depende de `PERSONAL`):**
  - Periodos de pago por empleado según su frecuencia.
  - Vista de pagos por hacer por sede y fecha (los periodos que vencen ese día y los atrasados) y generación individual o en lote.
  - **Cálculo del periodo:**
    - Días completos, medios días y horas extra a la tarifa de cada día, o sueldo fijo menos faltas y medios días.
    - Prorrateo por ingreso o cese.
    - Menos los cargos pendientes: por defecto todos, sin dejar el neto negativo, y ajustable.
    - Menos los pagos a cuenta que se hicieron desde la caja.
    - Más bonos y otros descuentos manuales.
  - **Ciclo del periodo:**
    - Estados: borrador → confirmado → pagado. Se puede confirmar y pagar en un solo paso.
    - El pago sale de la caja (gasto del día, egreso `PAGO_PERSONAL`), del fondo de guardado o de un medio externo.
    - Los periodos y los pagos se anulan con motivo.
  - Boleta interna e historial por empleado.
  - **Liquidación por cese:** cubre el periodo pendiente hasta la fecha de cese, también para el personal de apoyo. Los cargos no cubiertos se condonan o quedan pendientes.
- **Régimen laboral preparado:** cada empleado registra régimen laboral y sistema de pensión. Se muestran en la boleta, pero todavía no se calculan aportes.
- **Caja y fondo:**
  - Las operaciones de otros módulos pueden llevar naturaleza.
  - El pago de planilla cuenta como gasto `PAGO_PERSONAL` y su anulación se resta.
  - El fondo admite las salidas que registra la planilla.

## Capabilities

### New Capabilities

- `tienda/asistencia`: marcas diarias, extensión pasado el cambio de turno, propuesta desde horarios, grilla, alertas de ausencia y cierre por periodo.
- `tienda/planilla`: periodos de pago por empleado, cálculo, descuento de cargos y pagos a cuenta, confirmación, pago y anulación, boleta y liquidación por cese.

### Modified Capabilities

- `tienda/personal`:
  - Nuevos requisitos: régimen y pensión; condiciones de pago por empleado; jornada completa o media del turno; cargos al personal; descuento y condonación de cargos.
  - "Adelantos pendientes al cesar" pasa a informar todos los cargos pendientes y la liquidación por generar.
- `tienda/ventas`: nuevos requisitos de precio preferencial para el personal, consumo con descuento por planilla y consumo del personal en el reporte diario.
- `tienda/caja`: nuevos requisitos "Operaciones de otros módulos con naturaleza" y "Reversiones en el resumen de la sesión".
- `tienda/fondo-guardado`: nuevo requisito "Salidas registradas por la planilla".

## Impact

- **Código:**
  - Asistencia, condiciones de pago, cargos y planilla en `tienda/personal`; la planilla va protegida por el módulo `PLANILLA`.
  - Venta con empleado, medio "Descuento por planilla" y precio de personal en `tienda/ventas`.
- **Contratos en `compartido.api`:**
  - `PagosPersonalCaja`, implementado por caja, para pagar y revertir en caja y fondo y para consultar los pagos a cuenta.
  - `CargosPersonal`, implementado por personal; reemplaza a `AdelantosPersonal` para registrar y anular adelantos y consumos.
- **Bases de empresa:** migración con asistencia, condiciones de pago, la tabla de adelantos renombrada a cargos con su tipo, y las tablas de periodos, conceptos, descuentos, pagos a cuenta y pagos. Agrega además la jornada del turno, el régimen del empleado, la marca de reversión en caja y fondo, y el empleado en la venta.
- **Base de control:**
  - Módulo `PLANILLA` con los permisos `PLANILLA:VER`, `PLANILLA:GESTIONAR` y `PLANILLA:PAGAR`, y el permiso `PERSONAL:ASISTENCIA`.
  - Parámetros `DESCUENTO_PERSONAL` y `HORA_CAMBIO_TURNO`.
  - El medio de pago `PLANILLA` y la categoría de sistema `PAGO_PLANILLA`.
  - Las empresas existentes reciben `PLANILLA` cuando el operador lo contrata, igual que `CAJA`.
- **API:**
  - Nuevas rutas `/api/v1/asistencia/**` y `/api/v1/planillas/**`.
  - En personal: condiciones de pago, régimen y cargos.
  - En ventas: `empleadoId` y `aplicarDescuentoPersonal`, y el registro de consumos en reporte diario.
- **Fuera de alcance:**
  - Cálculo legal: AFP/ONP, EsSalud, renta de quinta, gratificaciones, CTS, vacaciones e indemnización.
  - PLAME, T-Registro y boletas firmadas.
  - Marcación con reloj o biométrico; la hora de salida se ingresa a mano.
  - Notificaciones por WhatsApp o correo de las alertas: irán con el cambio de notificaciones.
  - Devolución de cargos no cubiertos por un ex empleado.
