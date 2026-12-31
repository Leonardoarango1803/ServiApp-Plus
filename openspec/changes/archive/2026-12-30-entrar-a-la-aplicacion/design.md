# Design

## Context

- El inicio de sesión devuelve el token de acceso, el de renovación, los permisos y las empresas. Elegir empresa emite otros dos tokens. Renovar usa el anterior una sola vez; si llega uno ya usado, se cierran todas las sesiones de su familia.
- `renovar` lee el token y lo marca sin bloquearlo: dos solicitudes simultáneas pasan las dos (#22).
- El backend no acepta llamadas desde otro dominio.
- `GET /api/v1/modulos/disponibles` da los módulos con acceso efectivo y la sesión trae los permisos. Con eso se arma el menú.
- Los prototipos son páginas sueltas de un solo archivo. Se toman como referencia visual y se reescriben por piezas.

## Goals / Non-Goals

**Goals:** entrar y salir de verdad, y tener una base que los siguientes módulos solo amplíen.

**Non-Goals:** igualar todas las tarjetas del prototipo de Inicio; funcionar sin internet.

## Decisions

### D1. Cookie para el token de renovación

`HttpOnly`, `Secure`, `SameSite=Strict` y limitada a `/api/v1/auth/sesiones`. Dura lo mismo que el token. Cerrar sesión la borra, y un token rechazado también.

El token de acceso queda solo en la memoria de la página. Al recargar, la aplicación renueva con la cookie.

`SameSite=Strict` y no aceptar otros dominios impiden que otra página renueve o cierre la sesión. `Secure` se puede apagar solo en desarrollo, y arranca encendido.

Descartado: guardar los dos tokens en el navegador. Es más simple, pero cualquier script que se cuele se los lleva.

### D2. Uso único atómico

Renovar y cerrar sesión toman primero un turno por familia de tokens, con el bloqueo de transacción que ya usa el sistema, y recién después leen el token. Así la segunda operación ve lo que hizo la primera: una renovación repetida recibe `TOKEN_REUTILIZADO`, y un cierre revoca también el token que acaba de emitirse.

Descartado al programar: un `UPDATE … WHERE usado = false` sin el turno. Resuelve las dos renovaciones, pero no el cierre: el token nuevo se guarda después de que el cierre revisó la familia.

Elegir empresa sigue la misma regla: pide también la cookie de la persona, la gasta y continúa la misma familia. Antes bastaba el token de acceso, y con uno copiado se podía abrir una sesión de siete días que no se cerraba al salir ni al cambiar la clave. Lo encontró la revisión de seguridad.

Renovar y cerrar rechazan los pedidos que el navegador marca como de otra página (`Sec-Fetch-Site`), porque `SameSite` no distingue subdominios.

### D3. Varias pestañas

La cookie es una por navegador, así que:

- las pestañas se turnan para renovar con un candado del navegador (`navigator.locks`). Sin eso, dos a la vez cerrarían la sesión;
- hay una sola empresa abierta por navegador. Si otra pestaña cambia de empresa o de persona, esta lo detecta y se recarga antes de guardar nada, para no registrar una venta en la empresa equivocada;
- cerrar sesión en una la cierra en todas.

### D4. Una sola renovación y ningún reenvío peligroso

Si varias llamadas reciben 401, la sesión se renueva una vez y cada una se repite una vez. Un 401 significa que el backend no llegó a hacer nada, así que repetir es seguro.

Tras un corte de conexión solo se repiten solas las consultas. Lo que registra algo no se reenvía sin que la persona lo pida, y cuando exista llevará `Idempotency-Key`.

### D5. Dependencias

| Para usar | Para construir y probar |
|---|---|
| `react`, `react-dom`, `react-router` | `vite`, `@vitejs/plugin-react`, `typescript` |
| `openapi-fetch` | `openapi-typescript`, `vitest` |
| `@fontsource-variable/figtree` | `@playwright/test` |

También `@types/node`, `@types/react` y `@types/react-dom`: solo describen esas piezas para la revisión de tipos y no llegan a la aplicación.

Versiones fijas en `package-lock.json`. TypeScript queda en la serie 5, porque el generador todavía no admite la 7.

Sin librería de componentes: el diseño es propio y habría que pelear con ella. La letra se sirve desde la aplicación, para no pedirla a Google en cada visita.

### D6. Contrato con el backend

`npm run contrato` lee `/v3/api-docs` y genera `src/api/esquema.d.ts`, que se guarda en el repositorio. La prueba de navegador lo genera otra vez y falla si es distinto.

Los nombres del contrato llevan el paquete y la clase completos (`springdoc.use-fqn`). Con el nombre corto se pisaban 83 nombres que comparten 238 clases: registrar una compra documentaba los campos de vincular una compra a un préstamo, y las pantallas habrían salido con datos equivocados. Una prueba del backend lo vigila.

### D7. Orden de las carpetas

```
frontend/src/
├── api/        cliente, sesión y errores
├── base/       colores, paisaje y piezas compartidas
├── marco/      cabecera, menú y avisos
└── modulos/    una carpeta por módulo, que se descarga al abrirla
```

### D8. El menú no es la seguridad

Ocultar un módulo solo ordena la pantalla. Quien decide sigue siendo el backend en cada solicitud, y un 403 se muestra como falta de permiso.

## Risks / Trade-offs

- [La respuesta de una renovación se pierde por un corte] → el siguiente intento usa un token ya gastado y la persona vuelve a entrar. Se prefiere eso a aceptar un token dos veces.
- [No se puede trabajar en dos empresas a la vez en el mismo navegador] → se usa otro perfil del navegador. Se avisa al cambiar.
- [El vidrio y el paisaje pesan en celulares modestos] → se mide en la prueba, y se simplifica si la persona pidió menos movimiento o transparencia.
- [El plazo es un supuesto] → es la primera pantalla real. Se anota lo que tomó en `docs/PLAN-FRONTEND.md` y se recalcula el resto.

## Migration Plan

Sin migración de datos. No hay clientes que usen el formato anterior. Al publicarlo, las sesiones abiertas vuelven a entrar.
