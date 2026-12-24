# Tasks

## 1. Prueba de integración primero

- [x] 1.1 Crear `app/src/test/java/pe/gestion/finanzas/ReversionConDevolucionesTest.java` sobre `PruebaFinanzas`, con una cuenta "BCP Tienda" asociada a YAPE, una "BBVA Tienda" asociada a TRANSFERENCIA, una cuenta TARJETA asociada a TARJETA, una caja abierta y un producto con stock. Escribir un caso por escenario del spec:
  - Yape con devolución en efectivo;
  - pago mixto efectivo + Yape;
  - medio sin resto;
  - tarjeta con devolución en efectivo;
  - venta sin devoluciones.

  Cada caso comprueba el saldo de la cuenta, la reversión con su monto, y el egreso de caja de la devolución y de la anulación. Verificar con `mvn -o -q -pl app -Dtest=ReversionConDevolucionesTest -Dsurefire.failIfNoSpecifiedTests=false test`: los cuatro casos con devolución fallan y el de sin devoluciones pasa.

## 2. Contrato y libro de Finanzas

- [x] 2.1 Agregar a `MovimientosCuentas` (en `compartido`) la firma `revertir(origen, referenciaId, origenReversion, motivo, Map<String, BigDecimal> topes)`, con su javadoc: tope por medio y medio ausente sin reversión. Verificar compilando con `mvn -o -q -DskipTests install`.
- [x] 2.2 En `LibroCuentas`, dar a `revertir` un monto a revertir. Con el monto completo se comporta como hoy; con uno menor registra la reversión por ese monto, marca el original `revertido` y en TARJETA baja el grupo solo en ese monto. Verificar con `CuentasDineroTest` y con las pruebas de liquidación de tarjeta, que siguen en verde.
- [x] 2.3 En `CuentasAutomaticasServicio`, implementar la firma con topes: recorrer los vigentes en orden de registro, revertir `min(tope restante, monto)` cuando sea mayor que cero y consumir el tope. Verificar con los casos de 1.1, que todavía fallan hasta 3.1.

## 3. Ventas

- [x] 3.1 En `VentasServicio.anular`, si hubo devoluciones con efectivo mayor que cero, pasar a Finanzas el mapa de `menosReembolsado(pagados, yaReembolsado)`. Si no, seguir llamando a la firma de cuatro argumentos. Verificar con `ReversionConDevolucionesTest` en verde, y con `DevolucionesTest` y `VentasTest`.

## 4. Documentación y verificación

- [x] 4.1 Actualizar `backend/README.md` en la sección de cuentas de dinero: la reversión parcial al anular una venta con devoluciones, el original marcado `revertido` y que las anulaciones anteriores no se corrigen solas. Verificar leyendo la sección.
- [x] 4.2 Correr las pruebas del área sin otro Maven en el árbol: `ReversionConDevolucionesTest`, `CuentasDineroTest`, `DevolucionesTest`, `VentasTest`, `MesFinanzasExtremoAExtremoTest`, `ArquitecturaModulosTest` y `ExtremoAExtremoTest`. Todas en verde.
- [x] 4.3 Correr la suite completa con `mvn -o verify` en segundo plano. Debe terminar con 0 fallos.
- [x] 4.4 Hacer la revisión de seguridad del diff con la skill `security-audit` en modo revisión de un cambio, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Archivar el cambio con sincronización de specs, con aprobación del dueño.
- Commit `fix(finanzas): revertir solo lo no reembolsado al anular una venta con devoluciones` con `Refs` al archivo y `Closes #2`, y luego push.
