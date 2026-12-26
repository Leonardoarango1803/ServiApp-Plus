# Diseño: Exigir el permiso de finanzas al pagar desde una cuenta

## Context

Leído en `main` de GitHub (`a4ae74f`); no se ha reproducido.

`ComprasServicio.registrar` y `CuentasPagarServicio.abonar` validan cada pago con `SoporteCompras.validarPago`. Con origen `FONDO` ese método exige `CAJA:OPERAR`. Con origen `CUENTA` solo revisa que el módulo de finanzas esté activo y que se indique la cuenta. La sede de la cuenta se revisa después, justo antes de sacar el dinero.

Ver la lista de cuentas ya exige `FINANZAS:VER`, pero quien conoce el identificador de una cuenta puede pagar con ella.

## Goals / Non-Goals

**Goals:** la misma protección para la cuenta que para el fondo, con una sola comprobación para compras y abonos.

**Non-Goals:** un permiso nuevo, o cambiar las reglas de anulación.

## Decisions

### D1. La comprobación va junto a la del fondo

En `validarPago`, con origen `CUENTA`, se exige `FINANZAS:OPERAR` y se responde 403 `PERMISO_REQUERIDO`, igual que con el fondo. Ocurre antes de guardar la compra y de mover dinero. Si una compra tiene varios pagos y uno sale de una cuenta, se rechaza toda.

El orden queda así: módulo apagado (`FINANZAS_NO_DISPONIBLE`), cuenta sin indicar o monto inválido (400), permiso (403) y, al sacar el dinero, la sede, el estado y el saldo de la cuenta. Sin el permiso no se consulta la cuenta, así que la respuesta no dice nada de ella.

Descartado: ponerla en los controladores con `@PreAuthorize`. El permiso depende del origen de cada pago, no de la ruta.

Descartado: ponerla en `MovimientosCuentas.egreso`. Compras ya decide ahí su regla del fondo, y las dos quedan juntas.

### D2. Anular no pide el permiso

La anulación devuelve dinero a la cuenta; no lo saca. Compras ya hace lo mismo con el fondo: pagar pide `CAJA:OPERAR` y anular no.

### D3. Repetir una solicitud ya registrada

Repetir una `Idempotency-Key` devuelve la compra o el abono ya guardado, como hoy, sin volver a pagar. No se pide el permiso para eso.

### D4. Sin tocar los roles

No se agrega el permiso a ningún rol existente: darlo solo ampliaría lo que esas personas pueden hacer con el dinero. El error nombra el permiso que falta.

## Risks / Trade-offs

- [Alguien no puede pagar una compra el día del cambio] → El error dice qué permiso falta, y se anota en `backend/README.md`. Mientras tanto puede registrar la compra a crédito y pagarla otra persona.
- [`FINANZAS:OPERAR` da más que pagar compras] → Es lo que decidió el dueño. Un permiso solo para esto se puede separar después sin deshacer nada.

## Migration Plan

Sin migraciones. Para volver atrás basta revertir el commit.
