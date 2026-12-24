# Proposal

## Why

Algunas rutas de la API no se entienden al leerlas. Tienen verbos (`/auth/login`, `/aprovisionamiento/procesar`), cambian el estado de tres formas distintas, ponen identificadores sin su colección (`/listas/{lista}/{codigo}`) o usan singulares ambiguos (`/simuladores/precio`). `backend/README.md` ya define la convención de rutas, y las rutas de variantes ya la siguen. Este cambio pone el resto de la API al día antes de que haya clientes (el frontend y la tienda web), cuando renombrar todavía no rompe a nadie.

## What Changes

- **BREAKING** Autenticación sin verbos:
  - `POST /auth/login` pasa a `POST /auth/sesiones`.
  - `POST /auth/seleccionar-empresa` pasa a `PUT /auth/sesiones/actual/empresa`.
  - `POST /auth/renovar` pasa a `POST /auth/sesiones/renovacion`.
  - `POST /auth/salir` pasa a `POST /auth/sesiones/cierre`.
  - `GET /auth/yo` pasa a `GET /auth/sesiones/actual`.
- **BREAKING** Operaciones de la plataforma con sustantivos:
  - `aprovisionamiento/procesar` pasa a `aprovisionamiento/ejecucion`.
  - `empresas/{empresaId}/reintentar` pasa a `/reintento-aprovisionamiento`.
  - `empresas/{empresaId}/prueba/extension` pasa a `/extension-prueba`.
  - `POST /plataforma/vencimientos` y `POST /plataforma/migraciones` pasan a `/vencimientos/ejecucion` y `/migraciones/ejecucion`.
  - `notificaciones/prueba` pasa a `notificaciones/envio-prueba`.
- **BREAKING** Un solo modo de cambiar el estado, `PATCH /{recurso}/{id}/estado`, en lugar de:
  - `POST /activacion` y `/desactivacion` de operadores, planes, cuentas de dinero, gastos fijos, proveedores y cupones;
  - `POST /pausa` y `/reanudacion` de promociones.
- **BREAKING** Cada identificador detrás de su colección:
  - `/listas/{lista}/items/{codigo}`;
  - `/asistencia/empleados/{empleadoId}/dias/{fecha}`;
  - `/plataforma/cronograma-tributario/{tipo}/periodos/{periodo}`;
  - `/inventario/productos/{productoId}/kardex`, `/stock` y `/disponibilidad`;
  - `GET /proveedores/costos?productoId=`;
  - adjuntos por tipo de documento: `/compras/pedidos/{pedidoId}/adjuntos`, `/compras/recepciones/{recepcionId}/adjuntos` y `/compras/{compraId}/adjuntos`, en lugar de `/compras/{tipo}/{id}/adjuntos`.
- **BREAKING** Nombres que dicen lo que devuelven:
  - `POST /simuladores/simulacion-precio` y `/simulacion-promocion`;
  - `GET /promociones/uso` en lugar de `/promociones/reporte`;
  - `GET /avisos/cantidad-no-leidos` en lugar de `/avisos/no-leidos`.
- Los parámetros de las rutas anidadas llevan el nombre de su recurso, por ejemplo `{empresaId}` y `{pagoId}`. La URL no cambia; mejora la documentación OpenAPI.
- Las rutas antiguas dejan de existir y responden 404. No hay alias.

## Capabilities

### New Capabilities
- `plataforma/rutas-api`: convención de nombres de las rutas REST de la API y su cumplimiento en todos los módulos.

### Modified Capabilities

Ninguna. Los requisitos de cada módulo no nombran rutas, y su comportamiento no cambia.

## Impact

- Controladores de los módulos auth, plataforma, notificaciones, inventario, compras, finanzas, personal, precios, simuladores y configuración (listas de valores). Los servicios no cambian.
- Las pruebas de integración: el ayudante de inicio de sesión de `PruebaIntegracion`, las pruebas de autenticación y las que usan las rutas renombradas.
- `backend/README.md`: rutas de cada sección y el aviso de la convención.
- No hay migraciones ni dependencias nuevas. Los tokens y las sesiones ya emitidos siguen siendo válidos.
