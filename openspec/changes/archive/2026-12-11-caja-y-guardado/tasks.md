# Tasks

## 1. Catálogo y contratos

- [x] 1.1 Crear `db/control/V1_3__caja_guardado.sql` con lo siguiente (design D10):
  - Módulo `CAJA` y sus permisos, en los planes PRUEBA y PRO.
  - Parámetros `CAJA_OBLIGATORIA`, `MODO_CAJA` y `TOLERANCIA_CAJA`.
  - Atributo `efectivo` en EFECTIVO.
  - Listas globales `CATEGORIA_EGRESO_CAJA` y `CATEGORIA_INGRESO_CAJA` con las semillas y su naturaleza (design D4).

  Verificar con una prueba que la base de control migra limpia y que una empresa nueva recibe las categorías con su naturaleza.
- [x] 1.2 Agregar `Modulos.CAJA` y los contratos `RegistroCaja`, `AdelantosPersonal` y `ValidadorLista` en `compartido.api`. Hacer que `ListasServicio` consulte los `ValidadorLista` registrados al agregar o editar ítems. Verificar con pruebas que una lista sin validador se comporta igual que antes y que `ArquitecturaModulosTest` pasa.

## 2. Ventas y personal

- [x] 2.1 Crear `V1_8__ventas_cierres.sql` y agregar a `VentasApi` (design D5 y D11):
  - `aportarCierre`, que crea el reporte del día o le suma montos, con historial, `sesion_id` y origen CIERRE.
  - `registrarVentaSinRegistro`.

  Incluir las ventas sin registro en `ResumenVentas`. Verificar los escenarios "Reporte alimentado por el cierre de caja" y "Resumen con ventas sin registro", y que "Reporte cuadrado", "Reporte descuadrado", "Reporte duplicado" y "Resumen en modo AMBOS" siguen pasando.
- [x] 2.2 Crear `V1_10__adelantos.sql` e implementar `AdelantosPersonal` en personal, la consulta `GET /api/v1/personal/empleados/{id}/adelantos` y el aviso de adelantos pendientes en el cese (design D9). Verificar los escenarios "Adelanto registrado desde la caja", "Adelanto a un empleado cesado", "Total pendiente" y "Cese con adelanto pendiente".

## 3. Caja

- [x] 3.1 Crear el módulo Maven `tienda/caja` con `V1_9__caja.sql` (design D3, D7 y D11) y registrarlo en la app y en la configuración de persistencia. Verificar que la suite arranca, que una empresa existente recibe las categorías y el atributo `efectivo`, y que `ArquitecturaModulosTest` pasa.
- [x] 3.2 Implementar el alta, edición y desactivación de cajas con `CAJA:CONFIGURAR`. Verificar los escenarios "Alta de caja", "Código repetido en la sede" y "Desactivar caja con sesión abierta".
- [x] 3.3 Implementar el `ValidadorLista` de las categorías de caja y el enum `Naturaleza` con `esGasto()` (design D4). Verificar los escenarios "Categoría propia", "Categoría sin naturaleza" y "Cambio de naturaleza con movimientos".
- [x] 3.4 Implementar la apertura con fondo propuesto y diferencia de apertura. Verificar los escenarios "Apertura con el fondo que quedó", "Fondo distinto al que quedó", "Primera apertura de la caja", "Caja ya abierta" y "Usuario con otra sesión abierta", más una prueba de dos aperturas simultáneas de la misma caja.
- [x] 3.5 Implementar `RegistroCaja` (resolución de sesión según `MODO_CAJA` y `CAJA_OBLIGATORIA`) e invocarlo desde el registro y la anulación de ventas (design D6). Verificar:
  - Los escenarios "Venta de un vendedor en caja compartida", "Caja compartida sin caja determinable", "Caja por usuario", "Venta en efectivo con sesión abierta", "Anulación de una venta en efectivo", "Anulación con efectivo y caja abierta", "Venta en efectivo sin caja abierta", "Venta solo con Yape sin caja abierta" y "Caja no obligatoria".
  - Que "Anulación" sigue pasando y que sin el módulo `CAJA` las ventas funcionan igual que antes.
- [x] 3.6 Implementar los movimientos manuales con categoría, naturaleza copiada, empleado opcional en pagos y obligatorio en adelantos (vía `AdelantosPersonal`), bloqueando la fila de la sesión. Verificar los escenarios "Pago a personal", "Adelanto sin empleado", "Préstamo recibido en efectivo", "Egreso mayor al efectivo" y "Gastos del cuaderno por naturaleza", y que un adelanto se rechaza con `PERSONAL_NO_DISPONIBLE` si `PERSONAL` no está contratado.
- [x] 3.7 Implementar el cierre en DETALLADO o AMBOS: arqueo, tolerancia, justificación, desglose, declarados, observaciones y clasificación del sobrante como venta sin registro vía `VentasApi`. Verificar los escenarios "Caja cuadrada", "Faltante dentro de la tolerancia", "Faltante fuera de la tolerancia", "Conteo por denominación", "Movimiento en sesión cerrada", "Ventas sin guía" y "Sobrante no clasificado".
- [x] 3.8 Implementar el cierre en REPORTE_DIARIO: ventas en efectivo calculadas, rechazo si dan negativo y aporte al reporte diario con la fecha de apertura. Verificar los escenarios "Cuadre del cuaderno", "Segundo cierre del mismo día" y "Préstamo no cuenta como venta".
- [x] 3.9 Implementar la consulta de sesiones con resumen por medio y por naturaleza, gasto del negocio, filtros y visibilidad según `CAJA:VER` o `CAJA:SUPERVISAR`. Verificar los escenarios "Resumen por naturaleza", "Cajero consulta sesión ajena" y "Supervisor revisa los cierres del día".

## 4. Fondo de guardado

- [x] 4.1 Implementar el fondo por sede con entradas, salidas y bloqueo de su fila (design D7). Verificar los escenarios "Guardado de varios días", "Salida mayor al saldo", "Depósitos por partes", "Pago de mercadería a crédito" y "Depósito sin número de operación", y que los saldos coinciden con la suma de movimientos.
- [x] 4.2 Implementar la separación durante el día y el guardado al cierre, repartido entre apartados, con el monto que queda y el fondo propuesto para la siguiente apertura. Verificar los escenarios "Aporte diario a la meta", "Guardado y queda", "Guardado repartido entre apartados" y "Guardado mayor al contado".
- [x] 4.3 Implementar los apartados con meta: avance, aporte sugerido, meta cumplida y cierre (design D8), y los traspasos. Verificar los escenarios "Aporte sugerido", "Meta cumplida", "Retiro del dueño al cumplir la meta" y "Completar una meta con el saldo general", y que el lunes, después de aportar 100, la sugerencia sigue en 100.
- [x] 4.4 Implementar la consulta del fondo con resumen de salidas por naturaleza. Verificar el escenario "Adónde fue lo guardado".

## 5. Integración final

- [x] 5.1 Prueba de extremo a extremo con PostgreSQL embebido que reproduzca la hoja del 01/09 en modo REPORTE_DIARIO:
  - Fondo 40.90.
  - Egresos: pago a Leonardo 280.00, adelanto a Ángel 50.00, gastos 69.00, interés 100.00 y 100.00 separados al apartado "Casa semana 1".
  - Cierre con 1141.90 contados, Visa 115.00 y 1100.00 guardados.

  Verificar que el reporte del día queda con efectivo 1700.00, que el gasto del negocio es 449.00, que Ángel tiene 50.00 pendientes, que la siguiente apertura propone 41.90 y que el fondo tiene 1100.00 en general y 100.00 en el apartado.
- [x] 5.2 Prueba de extremo a extremo del fondo: guardados de 2050.00 y 650.00 en dos días, depósitos de 2000.00 y 700.00 con responsable y número de operación, y saldo final 0.00. Verificar que otra empresa no ve nada de esto.
- [x] 5.3 Verificar:
  - La cobertura de OpenAPI de las rutas nuevas (`ExtremoAExtremoTest`).
  - La actualización del README (módulo `CAJA`, parámetros, categorías, naturalezas y permisos).
  - Que la suite completa pase.
  - Que `openspec validate caja-y-guardado --strict` no dé errores.

## Workflow follow-up

- Archivar el cambio cuando la implementación esté revisada, antes de archivar `cuentas-por-cobrar`.
