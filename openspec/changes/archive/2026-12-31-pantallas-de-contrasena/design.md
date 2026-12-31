# Design

## Context

- `POST /api/v1/auth/recuperacion` responde igual exista o no la cuenta. `POST /api/v1/auth/contrasena` recibe el token y la contraseña, no abre sesión y responde 410 si el enlace no sirve. `POST /api/v1/auth/clave-inicial` cambia la clave temporal por la propia y sí abre sesión.
- Con una clave temporal, entrar responde 403 `CLAVE_POR_CAMBIAR` o `CLAVE_TEMPORAL_VENCIDA`.
- El backend agrega `?token=…` a la dirección configurada en `CONTRASENA_URL_ENLACE`, o `&token=…` si ya tiene un `?`.
- `GestorSesion` guarda el token de acceso solo en memoria y ordena las pestañas con un turno.

## Goals / Non-Goals

**Goals:** que un cliente nuevo complete su primer ingreso y que cualquiera recupere su contraseña, sin ayuda y desde el celular.

**Non-Goals:** cambiar el backend o las reglas de los enlaces.

## Decisions

### D1. Una sola página para los dos enlaces

El primer acceso y la recuperación llegan a la misma dirección, y la página no puede saber cuál es sin preguntar al backend. Muestra "Crea tu contraseña" y avisa que se cerrarán las sesiones abiertas de esa cuenta, lo que vale para los dos casos. El prototipo tenía dos títulos distintos.

La página se entera de que el enlace no sirve recién al guardar. Entonces muestra "Este enlace ya no sirve" y el botón para pedir otro.

Descartado: una ruta que consulte el enlace antes. Mejora poco y agrega otra puerta pública.

### D2. El token no queda en la dirección ni en los registros

- `CONTRASENA_URL_ENLACE` se configura terminada en `#`: `https://…/contrasena#`. El enlace queda `https://…/contrasena#?token=…`. Lo que va después de `#` no viaja al servidor, así que no aparece en sus registros. La página también acepta el token sin `#`.
- Antes de cualquier llamada, la página guarda el token en memoria y lo quita de la dirección y del historial.
- La aplicación ya pide al navegador que no diga a otros sitios de qué dirección viene.
- Si la persona recarga, el token se pierde y la pantalla le pide abrir otra vez el enlace del correo, que sigue sirviendo.

### D3. Clave temporal

La entrada recibe `CLAVE_POR_CAMBIAR` y pasa a "Crea tu contraseña" sin cambiar de dirección. El correo y la clave temporal quedan solo en la memoria de esa pantalla. Al recargar se vuelve a la entrada.

`GestorSesion` gana una operación para crear la contraseña y entrar, con el mismo turno entre pestañas que `entrar`.

### D4. Si ya hay una sesión abierta en el navegador

Pasa en la computadora de una tienda: alguien abre su enlace donde otra persona está trabajando. La página lo avisa antes de guardar. Si la persona sigue, primero se guarda la contraseña y después se cierra la sesión de ese navegador. Si el enlace no sirve, la sesión abierta no se toca.

Volver a la entrada con una sesión abierta llevaría a esa cuenta. Por eso, en lugar de "Volver a iniciar sesión" se ofrece cerrarla o seguir en ella. El aviso cuenta también la sesión que se abra en otra pestaña, y lo que haga esa pestaña no descarta la página del enlace.

Descartado: dejar abierta la sesión anterior. Quien acaba de crear su contraseña terminaría trabajando en la cuenta de otra persona.

### D5. Validación

La pantalla comprueba 8 caracteres o más, un máximo de 72 bytes, que las dos coincidan y, con clave temporal, que sea distinta. El backend vuelve a comprobarlo y manda. Los dos campos llevan `autocomplete="new-password"` para que el teléfono ofrezca guardarla.

### D6. Pedir otro enlace

El botón espera 60 segundos entre pedidos. El máximo de 3 por hora lo aplica el backend y no se anuncia, porque responde igual. La pantalla aconseja mirar en correo no deseado. Sin correo saliente (`CORREO_NO_CONFIGURADO`), dice que escriba a ServiApp Plus.

### D7. La hoja se desliza

Hoy la hoja líquida se dibuja fija a la izquierda. Pasa a recibir el lado y a deslizarse al otro al recuperar o abrir un enlace, como en el prototipo. En celular sube, cubre la pantalla y vuelve a bajar. Sin animación si la persona pidió menos movimiento.

### D8. Tienda que todavía se prepara

Apareció al probar. Quien crea su contraseña apenas registrada su empresa entraba y leía "No tienes acceso a ninguna empresa": el backend agrega a la persona recién cuando la empresa está lista, y hasta entonces la lista llega vacía. Con la clave temporal pasa casi siempre.

La pantalla explica ahora los dos casos, porque no puede distinguirlos, y tiene el botón "Ver si ya está lista", que renueva la sesión y trae la lista actual.

## Risks / Trade-offs

- **[La dirección se configura sin `#`]** → Todo funciona, pero el token pasa por los registros del servidor web. El README lo explica y la prueba cubre las dos formas.
- **[Un corte justo al guardar]** → La persona no sabe si se guardó. La pantalla le pide probar a entrar con la contraseña nueva antes de repetir. Si repite y el enlace ya no sirve, le dice que quizá ya se guardó.
- **[Programas de correo que abren los enlaces solos]** → No gastan el enlace: solo se usa al enviar el formulario.
- **[La sesión anterior al entrar con una clave temporal]** → El navegador no envía la cookie a esa ruta, así que el backend reemplaza la sesión anterior sin cerrarla: queda viva hasta vencer, aunque el navegador ya no la tiene. Viene del backend y no se corrige en este cambio.

## Migration Plan

Sin migración. Primero se publica la aplicación y después se configura `CONTRASENA_URL_ENLACE`. Mientras esté vacía, el equipo entrega el primer acceso en pantalla y "Olvidé mi contraseña" muestra el aviso de D6.

## Open Questions

Ninguna.
