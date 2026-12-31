# Proposal

## Why

El equipo de ServiApp Plus todavía no puede entrar a su sitio de trabajo desde la aplicación web. Quien solo es del equipo inicia sesión y lee que no puede entrar a ninguna empresa. Quien además trabaja en una tienda solo ve la tienda. El backend ya distingue al equipo y su rol; falta que la aplicación lo use.

## What Changes

**Aplicación web**
- Quien es del equipo y no tiene empresas entra directo a Gestión de empresas.
- Quien es del equipo y también tiene empresas elige a dónde entrar, aunque tenga una sola.
- Desde "Tu cuenta" pasa de Gestión de empresas a una empresa, y al revés, sin escribir otra vez su contraseña.
- Gestión de empresas tiene su cabecera, su menú según el rol (Administrador, Ventas o Soporte) y su inicio. Las secciones dicen que todavía no están listas, como los módulos de una empresa.
- Quien no es del equipo ve en esa dirección lo mismo que en cualquiera que no existe.

**Backend:** sin cambios. Quién puede hacer qué lo sigue decidiendo en cada solicitud.

Fuera de alcance:
- las pantallas de Hoy, Empresas, Pagos, Planes y Ajustes, que van en la etapa 4 del plan;
- el acceso de soporte a una empresa;
- la calle con un local por empresa: necesita los datos de la pantalla Hoy.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities
- `aplicacion/acceso`: entrada a Gestión de empresas. Cambia el requisito "Elegir empresa".

## Impact

- `frontend/`: `api/sesion`, `Aplicacion`, `ElegirEmpresa`, `ListaEmpresas`, `Perfil`, `Menu` y un marco nuevo para Gestión de empresas.
- Sin rutas, migraciones, permisos ni dependencias nuevas.
- Documentación: `frontend/README.md`, los `DISENO.md` 02 y 03, y `docs/PLAN-FRONTEND.md`. Con esto termina la etapa 1, "Entrar", y se recalculan los tiempos de las demás.
