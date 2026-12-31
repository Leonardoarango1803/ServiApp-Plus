# Proposal

## Why

Una operación que espera a otra no tiene un tiempo máximo y ocupa una de las 5 conexiones de su empresa. Si una se queda detenida y otras cuatro la esperan, nadie más de esa empresa puede trabajar (issue #54).

Se midió dejando ocupada una cuenta de dinero durante 12 segundos, con un cobro y cuatro consultas del contador de avisos esperándola:

| | Hoy | Prototipo con límite de 3 s |
|---|---|---|
| Consultar productos mientras tanto | Sin respuesta en 8 s | Responde en 2 s |
| El cobro | Termina a los 12 s | Se corta a los 3 s, con «error interno» |
| El contador de avisos | Responde a los 12 s | Responde a los 3 s |

El límite resuelve el bloqueo, pero no basta con ponerlo. Falta un aviso claro, y no debe cortar una operación que ya devolvió dinero en la pasarela.

## What Changes

- Una operación de una empresa espera a otra **10 segundos como máximo**. Después se cancela sin guardar nada y responde 409 `OPERACION_OCUPADA`: «Otra operación está usando estos datos. Vuelva a intentarlo en unos segundos».
- La misma respuesta sale cuando la base cancela una de dos operaciones que se esperan entre sí. Hoy sale «error interno».
- Si no hay conexiones libres, responde 503 `EMPRESA_OCUPADA`, con un mensaje parecido.
- El límite **no** se aplica después de hablar con una pasarela de pago o con el proveedor de comprobantes. Ese resultado se tiene que guardar aunque tarde.
- El contador y la bandeja de avisos ocupan a lo sumo una conexión por empresa actualizándose. Mientras tanto, las demás consultas muestran los avisos ya guardados.

Fuera de alcance:
- cambiar el número de conexiones por empresa: con más conexiones el bloqueo tarda más en aparecer, pero aparece igual;
- la base de control, las migraciones, los respaldos y las restauraciones;
- ordenar las cuentas y los préstamos para que no se esperen entre sí (#46);
- las pantallas: el aviso llega en la respuesta y cada pantalla lo mostrará cuando se programe.

## Capabilities

### New Capabilities

- `plataforma/espera-entre-operaciones`: tiempo máximo de espera y respuesta al cumplirse.

### Modified Capabilities

- `tienda/notificaciones`: actualizar los avisos sin frenar a la empresa.
- `tienda/pagos-en-linea`: guardar siempre lo que ya hizo la pasarela.
- `tienda/comprobantes-electronicos`: guardar siempre la respuesta del proveedor.

## Impact

- `compartido`: conexiones por empresa, configuración `app.bd` y manejo de errores.
- `notificaciones`: `AvisosServicio`. `pagos`: `ReembolsosServicio` y `CobrosServicio`. `facturacion`: envío y consulta de comprobantes, resúmenes y bajas.
- Una respuesta 409 y una 503 nuevas, posibles en cualquier ruta de la empresa. Sin migraciones, permisos ni dependencias nuevas.
- Documentación: `backend/README.md` y `docs/seguridad/REGISTRO-AUDITORIA.md`.
