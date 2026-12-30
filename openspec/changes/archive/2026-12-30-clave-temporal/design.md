# Design

## Context

- `RegistroEmpresas.registrar` recibe `adminClave`. Si el correo ya tiene cuenta, exige la clave de esa cuenta, así que el equipo tendría que conocer la contraseña del cliente.
- `CuentasApi.crearOperador` recibe la clave inicial.
- `AutenticacionServicio.iniciarSesion` entrega los tokens apenas la clave coincide.
- El correo de una cuenta solo queda verificado al aceptar una invitación. Una cuenta del registro público no está verificada: pudo crearla alguien con un correo ajeno.
- `trabajo_aprovisionamiento` guarda quién es el administrador inicial de cada empresa.
- `CorreoPlataforma` ya envía las invitaciones, con un enlace de un solo uso del que solo se guarda la huella.
- El límite por IP cubre todo `/api/v1/auth/`.

## Goals / Non-Goals

**Goals:**
- Que nadie del equipo conozca la contraseña que usa un cliente u otro operador.
- Que la clave temporal sirva solo para crear la contraseña.

**Non-Goals:**
- Recuperación de contraseñas (cambio `recuperar-contrasena`) y segundo factor.

## Decisions

### D1. La clave temporal nunca entrega tokens

Con una clave temporal correcta, `POST /api/v1/auth/sesiones` responde 403 `CLAVE_POR_CAMBIAR`. La interfaz muestra entonces la pantalla "Crea tu contraseña" y llama a la ruta de D2.

*Alternativa descartada:* entregar un token limitado. Cada ruta tendría que rechazarlo, y un olvido dejaría trabajar con la clave temporal.

### D2. Una sola llamada crea la contraseña y abre la sesión

`POST /api/v1/auth/clave-inicial`, pública, recibe correo, clave temporal y clave nueva. Comprueba la temporal con las mismas reglas del inicio de sesión: respuesta genérica, tiempo parejo y bloqueo por intentos. Si todo es válido, guarda la clave nueva, borra la marca de temporal y devuelve la misma sesión que el inicio de sesión.

La cuenta se bloquea en la base durante el cambio. Dos solicitudes a la vez con la misma clave temporal dejan pasar solo a la primera.

### D3. Datos nuevos

En `auth.usuario`:
- `acceso_pendiente_hasta`: si tiene fecha, la persona todavía no crea su contraseña y su acceso vence entonces. Es nula cuando la contraseña es propia.
- `creada_por_plataforma`: la cuenta nació con una clave que entregó el equipo (D5).

La tabla `auth.enlace_contrasena` guarda los enlaces: cuenta, huella del token, vencimiento, y si se usó o se anuló.

La clave temporal ocupa `hash_clave`, con el mismo hash que cualquier contraseña. Con la entrega por correo, `hash_clave` queda con un valor al azar que nadie conoce, como en las invitaciones. Generar otro acceso anula la clave y los enlaces anteriores.

### D4. Forma de la clave

Doce caracteres al azar, en tres grupos de cuatro, como `xxxx-xxxx-xxxx`. Usa 31 letras minúsculas y números que no se confunden entre sí, sin `i`, `l`, `o`, `0` ni `1`. Son unos 59 bits, suficientes con el bloqueo por intentos y el vencimiento. Se genera con `SecureRandom` en el servidor.

Solo aparece en la respuesta que la crea, con `Cache-Control: no-store`. No se escribe en el log, el historial ni la auditoría.

### D5. Correo que ya tiene cuenta

| Cuenta existente | Resultado al registrar la empresa |
|---|---|
| Activa, con correo verificado o creada por la plataforma | Queda como administradora, sin clave nueva |
| Activa, del registro público y sin verificar | 409 `CORREO_NO_VERIFICADO` |
| Desactivada | 409 `CUENTA_INACTIVA` |

Una cuenta que solo nació de una invitación sin aceptar cuenta como sin verificar.

El segundo caso evita que alguien cree una cuenta con el correo de otra persona, espere a que el equipo registre su empresa y entre con su propia clave. Es la misma regla que ya protege a los operadores. Esa persona puede registrar su segunda empresa desde el formulario público, con su contraseña.

### D6. Generar otro acceso

| Ruta | Quién |
|---|---|
| `POST /api/v1/plataforma/empresas/{empresaId}/administrador/acceso` | ADMIN |
| `POST /api/v1/plataforma/operadores/{operadorId}/acceso` | ADMIN |

Reciben la entrega, `CORREO` o `PANTALLA`. Las dos responden 409 `CLAVE_YA_CREADA` si la persona ya tiene su contraseña. Sin esa regla, alguien del equipo podría tomar la cuenta de un cliente. La comprobación y el cambio se hacen con la cuenta bloqueada.

### D7. Los otros usos de una clave

- El registro público acepta la clave de una cuenta existente. Con una temporal responde 409 `CLAVE_POR_CAMBIAR`.
- Aceptar una invitación fija una contraseña propia, así que también borra la marca de temporal.
- El operador inicial recupera su clave configurada como hoy, y también borra la marca.

### D8. Datos que ve la interfaz

El registro de la empresa y las rutas de D6 devuelven la entrega, el vencimiento, `claveTemporal` solo con `PANTALLA` y `correoEnviado` solo con `CORREO`. La ficha devuelve `accesoAdministrador` con estado `PENDIENTE`, `VENCIDO` o `CREADO`, y la lista de operadores, `acceso` con los mismos valores. Ninguna consulta devuelve la clave ni el enlace.

El historial de la empresa registra el tipo `ACCESO` cuando un operador entrega o genera un acceso, con la forma de entrega. Así se sabe quién vio una clave. El momento en que la persona crea su contraseña no va al historial: se ve en el estado de la ficha.

En las respuestas que crean la empresa o el operador, el acceso viene en `accesoNuevo`, que falta si la cuenta ya existía. La forma de entrega que se ve en la ficha y en la lista se deduce de si hay un enlace abierto.

### D9. Por correo va un enlace, no la clave

El correo lleva un enlace de un solo uso y `POST /api/v1/auth/contrasena` recibe el token y la contraseña nueva. Es mejor que escribir la clave en el correo:
- no queda una clave en el buzón ni hay que copiarla;
- abrir el enlace demuestra que el correo es de esa persona, así que queda verificado.

El turno es el de `ordenar-sesiones-por-persona`: primero la cuenta y después su enlace. La ruta guarda la contraseña y cierra las sesiones anteriores, pero no abre una nueva: la persona inicia sesión después. Un enlace vencido, usado, anulado o desconocido responde siempre 410 `ENLACE_NO_VIGENTE`.

### D10. Orden y fallos del envío

Si la plataforma no tiene correo o falta `app.auth.contrasena.url-enlace`, la entrega `CORREO` responde 422 `CORREO_NO_CONFIGURADO` y no crea nada. El equipo puede elegir `PANTALLA`.

El correo sale después de confirmar en la base. Si falla, la empresa queda registrada, la respuesta trae `correoEnviado` en falso y un ADMIN genera otro acceso.

La entrega por defecto es `CORREO`: ver la clave tiene que ser una decisión.

## Risks / Trade-offs

- **[Correo mal escrito]** → El enlace llegaría a otra persona, que podría entrar a una empresa vacía o, si es un operador, a la plataforma con su rol. La pantalla muestra el correo antes de enviar, y generar otro acceso anula el enlace. Corregir el correo de una cuenta queda fuera.
- **[El equipo ve la clave temporal]** → Solo pasa con la entrega en pantalla. Quien la tenga podría crear la contraseña antes que el cliente. El cliente no podría entrar y avisaría. El vencimiento acorta ese tiempo, y el historial dice quién generó cada clave.
- **[Quien vio la clave conserva el acceso a las empresas siguientes]** → Si alguien del equipo creó la contraseña con la clave que vio en pantalla, la misma cuenta sirve para otra empresa que se registre después con ese correo, aunque se pida la entrega por correo. No es peor que antes, cuando el equipo fijaba la clave. Lo encontró la revisión de seguridad; cerrarlo cambia la regla de D5 y queda por decidir.
- **[Un cliente con cuenta anterior sin verificar]** → El equipo no puede registrarle otra empresa. Tiene la salida del formulario público.
- **[Cambio de contrato]** → No hay interfaz publicada que use estas rutas. Si llega una clave en la solicitud, se ignora.

## Ajustes de la revisión

- El acceso generado queda en el historial de todas las empresas que administra la cuenta, también si se generó desde la lista de operadores. El log anota quién lo generó, para qué cuenta y con qué entrega.
- El correo de un operador nuevo debe tener forma de correo.
- El envío por SMTP espera como máximo 10 segundos en cada paso.

## Migration Plan

- `V1_30__clave_temporal.sql` agrega las dos columnas y la tabla de enlaces. Las cuentas existentes quedan con contraseña propia y `creada_por_plataforma` en falso.
- Si se vuelve al código anterior, una clave temporal pendiente funcionaría como una contraseña común. Antes de volver, conviene revisar las cuentas con `acceso_pendiente_hasta`.

## Open Questions

Ninguna. El plazo de 72 horas es configurable.
