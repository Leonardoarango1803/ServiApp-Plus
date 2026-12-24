# Propuesta: cuentas por cobrar

## Why

El núcleo ya registra ventas "a cuenta" (fiado), pero el cliente solo tiene un saldo acumulado: no hay documentos por cobrar, cobros, estado de cuenta ni forma de ver qué deudas están vencidas. "¿Quién me debe y desde cuándo?" es una pregunta diaria de una pyme, y sin respuesta la tienda fía de más o cobra tarde.

Este cambio se implementa después de `caja-y-guardado`: los cobros en efectivo entran a la caja con el contrato que ese cambio crea.

## What Changes

- **Cuentas por cobrar (dentro del módulo `VENTAS`)**
  - Cada venta con pago "a cuenta" genera un documento por cobrar con monto, saldo y fecha de vencimiento (`PLAZO_CREDITO_DIAS`, por defecto 30).
  - Cobros parciales o totales con medio de pago. Se aplican a documentos elegidos o, si no se eligen, a los más antiguos primero. No se acepta un cobro mayor que la deuda.
  - Los cobros en efectivo se registran en la caja cuando el módulo `CAJA` está contratado.
  - Anulación de cobros con motivo, que devuelve el saldo a los documentos.
  - Estado de cuenta por cliente y reporte de antigüedad de deuda (por vencer, 1–30, 31–60, 61–90 y más de 90 días vencidos).
  - Límite de crédito opcional por cliente.
- **Cambios en ventas**
  - La venta a cuenta crea el documento por cobrar y respeta el límite de crédito.
  - **BREAKING (regla de negocio):** una venta a cuenta con cobros aplicados ya no puede anularse; primero hay que anular los cobros.
- **Migración de datos:** las ventas a cuenta que ya existen en las bases de las empresas se convierten en documentos por cobrar, y el saldo del cliente se recalcula a partir de ellos.

## Capabilities

### New Capabilities

- `tienda/cuentas-por-cobrar`: documentos por cobrar generados por ventas a cuenta, cobros y su anulación, estado de cuenta, antigüedad de deuda y límite de crédito.

### Modified Capabilities

- `tienda/ventas`:
  - "Ventas a cuenta" ahora genera el documento por cobrar y respeta el límite de crédito.
  - "Anulación de ventas" se bloquea si hay cobros aplicados y anula el documento si no los hay.

## Impact

- **Código:** nuevos paquetes de cuentas por cobrar en `tienda/ventas`. Usa el contrato `RegistroCaja` de `caja-y-guardado` para los cobros en efectivo.
- **Bases de empresa:** migración nueva (documentos por cobrar, cobros y sus aplicaciones, límite de crédito) y el traspaso de las ventas a cuenta existentes.
- **Base de control:**
  - Nuevos permisos de `VENTAS`: `VENTAS:COBRAR` y `VENTAS:CUENTAS`.
  - Parámetro global `PLAZO_CREDITO_DIAS`.
  - Resincronización de permisos del Administrador tras migrar cada empresa, para que reciba los permisos nuevos de un módulo ya contratado.
- **API:** nuevas rutas `/api/v1/cuentas-por-cobrar/**`. Las ventas pueden responder `LIMITE_CREDITO` y `VENTA_CON_COBROS`.
- **Fuera de alcance:**
  - Saldo a favor del cliente (anticipos).
  - Intereses o moras por deuda vencida.
  - Notificaciones de cobranza (irán con el cambio de notificaciones).
  - Cuentas por pagar a proveedores (cambio de Compras).
