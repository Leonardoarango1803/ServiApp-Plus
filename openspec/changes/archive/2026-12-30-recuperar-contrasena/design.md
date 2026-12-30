# Design

## Context

- El cambio `clave-temporal` crea `auth.enlace_contrasena` y `POST /api/v1/auth/contrasena`, que recibe el token y la contraseña nueva, cierra las sesiones y verifica el correo.
- `CorreoPlataforma` envía los correos. El límite por IP ya cubre `/api/v1/auth/`.
- El inicio de sesión no revela qué correos tienen cuenta. La recuperación debe cuidar lo mismo.

## Goals / Non-Goals

**Goals:**
- Que cada persona recupere su cuenta sola, y que un ADMIN pueda ayudarla sin conocer su contraseña.

**Non-Goals:**
- Recuperación sin acceso al correo, segundo factor y cambio de correo.

## Decisions

### D1. Enlace, no contraseña temporal

Las dos opciones llegan al mismo correo, pero el enlace es más seguro: no deja una contraseña escrita, vence en 1 hora y no cambia nada hasta que se usa. Con una contraseña temporal, cualquiera que escriba el correo de otra persona le cambiaría la contraseña y la dejaría fuera.

### D2. Pedir el enlace

`POST /api/v1/auth/recuperacion` recibe el correo y siempre responde 202 con el mismo mensaje. La búsqueda de la cuenta y el envío ocurren después de responder, para que el tiempo tampoco revele si existe.

Solo recibe el correo una cuenta activa. Hay un máximo de 3 enlaces por cuenta en una hora. Los pedidos que lo superan responden igual y no envían nada. Cada enlace enviado anula el de recuperación anterior. Si el correo falla, el enlace nuevo se descarta: no cuenta para el máximo y el anterior sigue sirviendo.

Una cuenta con su primer acceso pendiente o vencido también puede pedirlo. Quien abre el enlace demuestra que el correo es suyo, así que crea su contraseña y la clave temporal deja de servir. Pedir la recuperación, en cambio, no anula el primer acceso: si no, cualquiera que sepa el correo podría dejar sin efecto el enlace que envió el equipo.

Si la plataforma no tiene correo configurado, responde 422 `CORREO_NO_CONFIGURADO` para cualquier correo.

### D3. Envío pedido por un ADMIN

| Ruta | Destino |
|---|---|
| `POST /api/v1/plataforma/empresas/{empresaId}/administrador/recuperacion` | El administrador inicial |
| `POST /api/v1/plataforma/operadores/{operadorId}/recuperacion` | Un operador activo |

Piden un motivo. Responden 202 con el correo de destino, el vencimiento y si el correo salió, nunca con el enlace. Cuentan para el mismo máximo por hora; al superarlo responden 429 `DEMASIADOS_ENVIOS`, porque aquí sí conviene saberlo.

Si la persona aún no creó su contraseña, responden 409 `ACCESO_PENDIENTE`: le corresponde el acceso nuevo de `clave-temporal`. El historial de cada empresa que administra la cuenta registra el tipo `RECUPERACION` con el operador y el motivo. El enlace guarda también quién lo pidió y el motivo, porque los operadores no tienen historial.

### D4. La contraseña anterior sigue sirviendo hasta el cambio

Pedir el enlace no bloquea ni cambia nada. Al usarlo se guarda la contraseña nueva, se quita el bloqueo por intentos, se cierran todas las sesiones, se cierran los accesos de soporte si es un operador, y se anulan los demás enlaces de la cuenta. Después sale un aviso por correo: "Tu contraseña cambió". Si el aviso falla, el cambio se mantiene.

### D5. Vigencia y límites configurables

`app.auth.recuperacion.vigencia` (1 hora) y `app.auth.recuperacion.maximo-por-hora` (3).

## Risks / Trade-offs

- **[Quien entra al correo del cliente entra al sistema]** → Es así en toda recuperación por correo. El plazo corto, el aviso y el cierre de sesiones lo limitan. El segundo factor lo cubriría mejor.
- **[Operadores]** → También recuperan su contraseña por correo. Si no, el único ADMIN podría quedar fuera. Por el poder que tiene esa cuenta, conviene que sea la primera en usar segundo factor.
- **[Alguien pide enlaces para molestar]** → Llegan como máximo 3 por hora y la contraseña vigente no cambia.
- **[Un ADMIN envía enlaces sin motivo]** → No gana acceso, y queda en el historial.

- **[Envíos en espera]** → Lo que ocurre después de responder usa dos hilos y una cola de 200. Si se llena o la aplicación se detiene, algún pedido se pierde y la persona puede repetirlo. Los avisos de contraseña cambiada van en una cola propia y, si se llena, salen antes de responder; solo se pierden si el correo falla o la aplicación se detiene.
- **[Clave vista por el equipo]** → La recuperación también sirve cuando alguien del equipo creó la contraseña con la clave que vio en pantalla: la persona pide el enlace, recupera su cuenta y cierra las demás sesiones.

- **[Token de operador ya entregado]** → Sirve hasta 15 minutos después del cambio y podría abrir otro acceso de soporte. Ante una sesión robada, el ADMIN desactiva al operador, que corta todo al momento.
- **[Nombre escrito por otra persona]** → El correo no saluda por su nombre a una cuenta del registro público sin verificar, porque ese texto lo pudo escribir cualquiera.

## Migration Plan

- Usa la tabla de `clave-temporal`. `V1_31__recuperar_contrasena.sql` agrega el origen del enlace (acceso, recuperación propia o pedida por un operador), quién lo pidió y el motivo. No cambia las cuentas existentes.
- Para volver atrás basta el código anterior.

## Open Questions

Ninguna.
