# Proposal

## Why

Quien trabaja en varias empresas las elige por su razón social, por ejemplo "INVERSIONES DON JULIO SAC", aunque la conoce como "Mercado Don Julio" y así la ve al entrar. El nombre comercial y el logo ya se guardan, pero el sistema solo los entrega después de elegir la empresa.

## What Changes

**Backend**
- Una persona puede consultar el nombre y el logo de cada una de sus empresas sin haber elegido ninguna. De una empresa que no es suya no recibe nada.

**Aplicación web**
- La lista para elegir empresa muestra el logo y el nombre comercial. También la que está en "Tu cuenta" para cambiar de empresa.
- Sin logo salen las iniciales, y sin nombre comercial, la razón social, como hoy.
- Si dos empresas tienen el mismo nombre comercial, debajo se ve la razón social de cada una.

Fuera de alcance:
- el nombre comercial y el logo en la invitación y en los correos: hoy usan la razón social, que identifica a quien invita;
- la entrada del equipo a Gestión de empresas, que va en su propio cambio;
- "Acabas de unirte", que ya quedó fuera de la invitación;
- que la empresa cambie su propia marca: la sigue cambiando el equipo de ServiApp Plus.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities
- `plataforma/marca-empresas`: marca de las empresas de una persona. Cambia el requisito "Logo de la empresa".
- `aplicacion/acceso`: elegir empresa por su nombre comercial y su logo.

## Impact

- Módulo `plataforma`: `MarcaController`, `MarcaEmpresas` y `FiltroContextoEmpresa`. La pertenencia se consulta con `CuentasApi`, que ya existe. Sin migraciones, permisos ni dependencias nuevas.
- `frontend/`: `ListaEmpresas` y el contrato regenerado.
- Documentación: los README, el `DISENO.md` 03 y `docs/PLAN-FRONTEND.md`.
