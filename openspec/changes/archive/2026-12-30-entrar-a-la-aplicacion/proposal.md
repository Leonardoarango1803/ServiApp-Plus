## Why

El backend y los prototipos están listos, pero no existe una aplicación que una persona pueda usar. Este cambio construye la primera parte: entrar, elegir empresa y llegar a un inicio con su menú. También deja la base sobre la que se hará cada módulo, empezando por Ventas y caja.

Para entrar desde un navegador hay que corregir dos cosas del backend:

- El token de renovación viaja en la respuesta. Guardado en el navegador, un script malicioso podría robarlo y mantener la sesión de otra persona.
- Dos renovaciones a la vez pueden aceptarse las dos (issue #22). Con varias pestañas abiertas pasará a menudo.

## What Changes

**Backend**
- **BREAKING**: el token de renovación viaja en una cookie que la página no puede leer. Ya no sale en la respuesta ni se recibe en el cuerpo al renovar o cerrar sesión.
- Un token de renovación sirve una sola vez aunque se use dos veces a la vez.

**Aplicación nueva, en `frontend/`**
- Inicio de sesión con el diseño aprobado: paisaje, hoja líquida y los cuatro momentos del día.
- Elección de empresa si la persona tiene varias. Con una sola, entra directo.
- Marco de la aplicación: cabecera con el nombre de la empresa, menú por áreas, barra inferior en celular y cierre de sesión. El menú muestra solo los módulos contratados que la persona puede usar.
- Inicio sencillo, con el saludo y los accesos a sus módulos. Los módulos sin pantalla dicen que todavía no están disponibles.
- Un solo modo de mostrar lo que falla: sin internet, demasiados intentos, sin permiso, y operación o empresa ocupada.
- Conexión con el backend generada desde su descripción, para que una ruta que cambia se note al compilar.

Fuera de alcance:
- recuperar la contraseña y la clave temporal: van con `clave-temporal` y `recuperar-contrasena`. Mientras tanto, "Olvidé mi contraseña" no aparece;
- aceptar invitaciones: falta la ruta para ver la invitación antes de aceptarla;
- la entrada del equipo de ServiApp Plus a Gestión de empresas: verá que su pantalla aún no está disponible;
- las tarjetas, las tareas, la agenda, la campana y personalizar el inicio;
- el logo y el nombre comercial en la lista de empresas: se muestra la razón social;
- instalarla en el teléfono y publicarla en un servidor, que todavía no existe;
- la tienda web y la web pública.

## Capabilities

### New Capabilities
- `aplicacion/acceso`: entrar, elegir empresa, mantener la sesión y salir.
- `aplicacion/marco`: menú según módulos y permisos, tema según la hora, avisos de error y uso en celular y con teclado.

### Modified Capabilities
- `plataforma/autenticacion`: entrega y uso único del token de renovación.

## Impact

- Módulo `auth`: `AuthController`, `AutenticacionServicio` y el repositorio de tokens. Sin migraciones ni permisos nuevos. Cambian las pruebas que leen el token de la respuesta (28 usos en 9 clases).
- Carpeta nueva `frontend/`, con sus propias dependencias. La lista está en `design.md` y se aprueba con esta propuesta.
- Documentación: `backend/README.md`, `frontend/README.md` y `docs/PLAN-FRONTEND.md`.
- Issues: cierra el #22.
