# Design

## Context

Las listas de estos módulos ya filtran por sede, y también lo hacen los traslados, las ubicaciones, el kárdex y el detalle de un movimiento. Lo que falta son las operaciones que reciben un identificador.

El informe completo de la auditoría está fuera del repositorio. La tabla sale de leer el código; al implementar hay que contrastarla con los 11 hallazgos del informe.

| Servicio | Qué falta revisar |
|---|---|
| `CajasServicio` | `editar` |
| `SesionesServicio` | `consultar`, `registrarMovimiento`, `separar`, `cerrar`; `abrir` dice que la caja está desactivada antes de revisar la sede |
| `SesionesServicio`, `FondoServicio` | la sede de la cuenta de un depósito; el empleado de un adelanto o pago |
| `ConfiguracionCaja`, `ParametrosServicio` | `establecer` sin sede |
| `FondoServicio` | `cerrarApartado` |
| `AlmacenesServicio` | `actualizar` (solo revisa la sede nueva), `cambiarEstado` al desactivar, `definirNiveles` |
| `MovimientosServicio` | `ingresar` (también masivo y por archivo), `salir`, `transferir`, `ajustar`, `revertirMovimiento` y la repetición por `Idempotency-Key` |
| `TrasladosServicio` | ya la revisa, pero `recibir` y `despachar` informan el estado del traslado, la solicitud o el almacén antes que la sede |

## Goals / Non-Goals

**Goals:** la misma regla de `completar-filtros-por-sede` y `limitar-personal-por-sede`, con una prueba por cada operación de la tabla.

**Non-Goals:** cambiar permisos o roles.

## Decisions

### D1. Leer da 404 y escribir da 403

La revisión va justo después de buscar el registro, antes de validar su estado o lo enviado, para no contar nada de otra sede. Se usa `SedeConsulta.resolver`, salvo donde ya se usa `resolverParaEscribir` o donde se crea algo nuevo en la sede, que además exige que esté activa.

Ingresos, salidas, transferencias y ajustes pasan a usar `resolverParaEscribir`: una sede cerrada ya no recibe ni entrega mercadería por estas rutas. Revertir y desactivar se siguen permitiendo en una sede cerrada a quien tiene todas las sedes.

### D2. La revisión de inventario va en las rutas, no en el motor

Ventas y tienda web usan métodos internos (`registrarSalidaVenta`, `revertir`) y también hay procesos sin usuario. Por eso la revisión se pone en los métodos que atienden las rutas de inventario y no en `AlmacenesApi.activoRequerido` ni en `revertir`.

El ingreso de una compra (`ingresarCompra`) sí pasa por la revisión, porque reutiliza `ingresar`. Se deja así: aprobar una recepción todavía no revisa su sede (issue #12), y con esto no entra mercadería a un almacén ajeno.

### D3. Un movimiento con líneas de varias sedes

Para revertirlo hace falta acceso a las sedes de todas sus líneas, porque la reversión las cambia todas. Al repetir una `Idempotency-Key` se responde como en el detalle: solo si alguna línea es de las sedes de la persona, y mostrando solo esas. Si ninguna lo es, 403 `SEDE_NO_PERMITIDA`, sin registrar nada.

Un movimiento sin líneas (un traslado del que no llegó nada) no tiene sede que revisar: solo lo ve y lo revierte quien tiene todas las sedes.

### D4. La cuenta y el empleado se revisan en su módulo

`MovimientosCuentas.validarCuentaDeposito` solo la usan la caja y el fondo: ahí se rechaza con 403 la cuenta de otra sede. Una cuenta sin sede es de toda la empresa y se acepta.

`CargosPersonal.verificarActivo` también lo usa ventas, que es del #16. Para no cambiar ventas aquí, se agrega un método que además revisa la sede y lo llama solo la caja.

### D5. Lo que es de toda la empresa

Antes, con `CAJA:CONFIGURAR`, una persona de una sola sede podía cambiar sin sede el modo de caja, si es obligatoria y la tolerancia de toda la empresa. Con `ALMACENES:EDITAR` podía cambiar los niveles de ubicación (pasillo, estante…), que también son de todas.

El dueño decidió el 25 de diciembre de 2026 (hora de Perú) que los dos casos exijan `CONFIGURACION:TODAS_LAS_SEDES`, como los puestos y los turnos. Configurar la caja de la propia sede sigue igual.

Los tres parámetros de caja también se cambian por la ruta general de parámetros, así que la regla está en `ParametrosServicio.establecer`. Los demás parámetros de empresa no cambian.

### D6. Lecturas con bloqueo

Editar un almacén, sus medidas o su estado lo lee ya bloqueado, para que una mudanza simultánea no se deshaga. La sede de una sesión de caja no cambia nunca, así que se consulta aparte antes de bloquearla. Al cerrar un apartado, su saldo se vuelve a leer con el fondo bloqueado.

### D7. El cajero que pierde la sede

Si a alguien le quitan la sede con su caja abierta, ya no puede verla ni cerrarla. La cierra un supervisor de esa sede. No pasa al cerrar una sede, porque el sistema exige antes cerrar sus cajas.

## Risks / Trade-offs

- [Alguien que hoy opera una sede sin tenerla asignada deja de poder hacerlo] → Se le asigna la sede en Usuarios.
- [Un 403 al escribir confirma que el registro existe] → Es la regla ya aceptada en el sistema. Los identificadores no se pueden adivinar.

## Migration Plan

Sin migración.
