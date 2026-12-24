# Tasks

Requiere `caja-y-guardado` y `cuentas-por-cobrar` implementados.

## 1. Catálogo y migraciones

- [x] 1.1 Crear `db/control/V1_5__planilla.sql`:
  - módulo `PLANILLA` y sus permisos;
  - `PERSONAL:ASISTENCIA`;
  - planes;
  - `DESCUENTO_PERSONAL` y `HORA_CAMBIO_TURNO`;
  - medio de pago `PLANILLA`;
  - categoría `PAGO_PLANILLA`.

  Agregar las constantes a `Modulos` y `Parametros` (design D4). Verificar con una prueba que una empresa nueva tiene `PLANILLA` y que su Administrador tiene los permisos nuevos.
- [x] 1.2 Crear las migraciones de empresa (design D5 y D6):
  - `V1_12__asistencia_planilla` en personal, que renombra `adelanto` a `cargo_personal`;
  - `V1_13__consumo_personal` en ventas;
  - `V1_14__reversiones` en caja.

  Actualizar la simulación de empresa existente en `CajaConfiguracionTest` para que deshaga hasta 1.14. Verificar que una empresa con adelantos y empleados previos migra con sus cargos y condiciones por defecto.

## 2. Personal: régimen, condiciones, turnos y cargos

- [x] 2.1 Agregar el régimen y la pensión al empleado. Verificar los escenarios "Valores por defecto" y "AFP sin administradora", y que "Alta de empleado" sigue pasando.
- [x] 2.2 Implementar las condiciones de pago con historial, los valores por defecto desde el puesto y la ruta `condiciones-pago`. Verificar los escenarios "Tarifas propias de una vendedora", "Personal de apoyo", "Sueldo fijo diario" y "Aumento desde una fecha".
- [x] 2.3 Agregar la jornada al turno. Verificar el escenario "Turno de medio día".
- [x] 2.4 Generalizar los adelantos como cargos: reemplazar `AdelantosPersonal` por `CargosPersonal`, actualizar la caja, agregar la consulta de cargos y conservar `/adelantos` (design D2). Verificar el escenario "Cargos de Melany" y que las pruebas de adelantos y caja siguen pasando.

## 3. Asistencia

- [x] 3.1 Implementar las marcas: reemplazo, descanso futuro, FUERA_DE_VINCULO y ASISTENCIA_CERRADA. Verificar los escenarios "Día completo", "Descanso acordado por adelantado", "Trabajo en fecha futura" y "Antes del ingreso".
- [x] 3.2 Implementar la extensión pasado el cambio de turno (design D9). Verificar los escenarios "Apoyo contado como día completo", "Apoyo pagado como horas extra" y "Sin decisión".
- [x] 3.3 Implementar la propuesta desde horarios. Verificar los escenarios "Semana rotativa propuesta" y "Marca existente".
- [x] 3.4 Implementar la grilla y las alertas con su atención (design D10). Verificar:
  - de la grilla: "Personal que ya no labora";
  - de las alertas: "Dos faltas seguidas", "Descanso entre faltas" y "Una sola falta".

  "Semana de Brígida" se verifica en 6.1, cuando ya existen los pagos.

## 4. Ventas: consumo del personal

- [x] 4.1 Implementar el precio preferencial (`empleadoId`, `aplicarDescuentoPersonal`) y el medio "Descuento por planilla", que crea el cargo CONSUMO. Al anular la venta, aplicar CONSUMO_DESCONTADO. Rechazar el medio `PLANILLA` en los cobros y en el reporte declarado. Verificar los escenarios "Prenda con descuento de personal", "Sin aplicar el descuento", "Prenda a descontar de la semana", "Sin empleado" y "Anulación de un consumo ya descontado".
- [x] 4.2 Implementar el registro y la anulación de consumos en modo reporte diario, con su aporte al reporte del día. Verificar el escenario "Consumo anotado en el día".

## 5. Caja, fondo y planilla

- [x] 5.1 Crear `PagosPersonalCaja` en caja y las reversiones en los resúmenes (design D2 y D3). Verificar los escenarios "Pago de planilla en la caja", "Pago de planilla mayor que el efectivo", "Reversión de un pago de planilla", "Pago de planilla desde el fondo" y "Anulación de un pago de planilla desde el fondo".
- [x] 5.2 Implementar los periodos y los pagos por hacer, con generación individual y en lote (design D7). Verificar los escenarios:
  - de periodos: "Semana que termina el día de pago", "Primer periodo incompleto" y "Personal de apoyo pagado a diario";
  - de pagos por hacer: "Martes en la tienda", "Pago atrasado" y "Periodo en curso".
- [x] 5.3 Implementar el cálculo por día y con sueldo fijo (design D8). Verificar los escenarios "Semana de Brígida" (cálculo), "Horas extra", "Días sin marcar", "Mes con faltas" e "Ingreso a mitad de mes".
- [x] 5.4 Implementar el descuento de cargos, los pagos a cuenta, los conceptos manuales, NETO_NEGATIVO y el recálculo. Verificar los escenarios:
  - de cargos: "Adelanto descontado completo", "Prenda y adelanto", "Cargos mayores que el pago" y "Descuento reducido por el encargado";
  - de pagos a cuenta: "Pago adelantado en la caja" y "Pago a cuenta ya usado";
  - de conceptos y recálculo: "Bono", "Descuento que deja el neto negativo" y "Recálculo tras corregir la asistencia".
- [x] 5.5 Implementar la confirmación, que cierra la asistencia, y la anulación de periodos (design D11). Verificar los escenarios "Confirmación", "Asistencia incompleta", "Cargos cambiados", "Anulación de un periodo confirmado", "Anulación con pagos", "Descuento parcial" y "Corregir una semana ya pagada".
- [x] 5.6 Implementar el pago desde la caja, el fondo o un medio externo, con confirmación implícita e idempotencia, y la anulación de pagos. Verificar los escenarios:
  - de pago: "Confirmar y pagar en un paso", "Pago repetido", "Pago por transferencia", "Pago desde la caja", "Caja sin sesión abierta", "Varios periodos desde el fondo" y "Fondo insuficiente";
  - de anulación: "Anulación de un pago desde la caja" y "Anulación sin motivo".
- [x] 5.7 Implementar el resumen por fecha, la boleta interna y el historial. Verificar los escenarios "Resumen del martes" y "Boleta de Brígida".
- [x] 5.8 Implementar la liquidación y los cargos no cubiertos, y agregar los datos de cargos y liquidación al cese (design D12). Verificar los escenarios:
  - de liquidación: "Liquidación con adelanto", "Personal de apoyo al terminar", "Empleado activo" y "Liquidación duplicada";
  - de cargos no cubiertos y cese: "Cargos no cubiertos condonados" y "Cese con adelanto pendiente".
- [x] 5.9 Proteger las rutas con los módulos y los permisos. Verificar los escenarios "Módulo no contratado", "Sin permiso para pagar" y "Periodo de otra empresa", y que `ArquitecturaModulosTest` sigue pasando.

## 6. Cierre

- [x] 6.1 Escribir una prueba de extremo a extremo que reproduzca la libreta:
  1. Cinco empleados con distintos días de pago, marcas `•`, `M`, `D` y `/`, un adelanto de 41.00 desde la caja y una prenda a descontar.
  2. Un apoyo de medio día que se queda hasta tarde.
  3. Pagos del martes desde la caja y una alerta por dos faltas.
  4. Una liquidación de personal de apoyo.

  Comprobar el cuadre de la sesión, el escenario "Semana de Brígida" de la grilla y el aislamiento con otra empresa. Actualizar el README con los módulos, permisos y parámetros, la nota de "boleta interna" y la ejecución de la suite completa.
