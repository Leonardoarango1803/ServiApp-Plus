# Proposal

## Why

El diseño del inicio (`PROTOTYPE/diseno/01-inicio-y-menu/DISENO.md`) muestra la marca de cada empresa: su logo al cargar y su nombre en la cabecera. En el plan de prueba se ve la marca del producto, ServiApp Plus. El backend solo guarda la razón social y el logo de la tienda web, así que la interfaz no tiene de dónde leer esa marca.

## What Changes

- Cada empresa tiene una marca: un nombre comercial y un logo, ambos opcionales.
- Los operadores ADMIN y VENTAS la configuran desde la plataforma, que es lo que usará el sitio de gestión de empresas.
- Solo se configura con un plan pagado. En el plan de prueba, los cambios responden 409 `PLAN_SIN_MARCA`.
- Cualquier usuario de la empresa consulta la marca que debe ver:

| | Plan pagado | Plan de prueba |
|---|---|---|
| Nombre | El comercial o, si falta, la razón social | ServiApp Plus |
| Logo | El de la empresa, si lo tiene | El del producto, que pone la interfaz |
| Pie "Hecho para usted por ServiApp Plus" | No | Sí |

- Si una empresa vuelve a la prueba, su marca se conserva guardada y deja de mostrarse. Al pagar de nuevo, vuelve a verse.
- Los cambios de marca quedan en el historial de la empresa.

Fuera de alcance:
- que la propia empresa cambie su marca;
- mostrar el logo antes de iniciar sesión, porque ahí todavía no se sabe de qué empresa es el usuario;
- usar el nombre comercial o el logo en comprobantes, boletas o correos, que siguen con la razón social;
- cambiar el logo de la tienda web, que sigue aparte.

## Capabilities

### New Capabilities
- `plataforma/marca-empresas`: nombre comercial y logo de cada empresa, quién los configura y qué marca se muestra según el plan.

### Modified Capabilities
- `plataforma/administracion-empresas`: el historial de la empresa incluye los cambios de marca.
- `plataforma/operadores`: el rol VENTAS puede configurar la marca.

## Impact

- Módulo `plataforma`: servicio de marca, rutas nuevas para la empresa y para los operadores, y el tipo `MARCA` en `HistorialEmpresas`.
- Migración de empresa `V1_64__marca.sql`: tabla `marca_empresa`. No hay migración de control.
- Los archivos usan `AlmacenArchivos` e `Imagenes`, que ya existen. No se agregan dependencias.
- La marca entra sola en los respaldos, las restauraciones, la exportación de datos y la baja de la empresa.
- Documentación: `backend/README.md`.
