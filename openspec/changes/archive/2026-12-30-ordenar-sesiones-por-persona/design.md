# Design

## Context

- Entrar lee la cuenta, compara la contraseña y, si había intentos fallidos, guarda la cuenta entera para reiniciar el contador.
- Aceptar una invitación con contraseña nueva, cambiar el rol de un operador o desactivarlo guarda la cuenta y marca como revocados los tokens de renovación que existen en ese momento.
- Renovar, elegir empresa y salir toman un turno por familia de tokens. Las operaciones que cierran todas las sesiones de una persona no lo toman.
- La base trabaja con lecturas confirmadas: una operación no ve lo que otra todavía no confirmó.

## Goals / Non-Goals

**Goals:** que después de cambiar la contraseña o cerrar las sesiones de una persona no quede ninguna anterior que se pueda renovar, y que nada restaure datos viejos de su cuenta.

**Non-Goals:**
- Acortar los 15 minutos que un token de acceso ya entregado sigue sirviendo.
- Cambiar el bloqueo por intentos o el límite por IP.

## Decisions

### D1. El turno es la fila de la cuenta

Cada operación bloquea la fila de `auth.usuario` antes de tocar sus tokens:

| Operación | Cuándo la bloquea |
|---|---|
| Entrar | Después de comprobar la contraseña (D2) |
| Renovar y elegir empresa | Antes del turno de la familia |
| Aceptar una invitación, cambiar el rol, desactivar, quitar el acceso a una empresa | Antes de leer la cuenta |

El orden es siempre cuenta y después familia. Aceptar una invitación bloquea antes la fila de la invitación: invitación, cuenta y tokens. Al cambiar el rol o desactivar a un operador se bloquean antes las cuentas de los administradores, en orden, porque hay que comprobar que quede uno: así dos administradores que se cambian entre sí no se esperan mutuamente. Salir solo toma la familia, así que no se cruza.

Descartado: un turno por familia en las que cierran todo. Una persona puede tener muchas familias y una nueva puede nacer mientras se recorren.

Descartado: un número de versión en la cuenta y en cada token. Resuelve también los 15 minutos del token de acceso, pero agrega una columna y una consulta en cada solicitud.

### D2. Entrar comprueba dos veces

Comparar la contraseña tarda a propósito. Si se hiciera con la cuenta bloqueada, alguien que solo conoce el correo podría retenerla a fuerza de intentos. Por eso se compara sin bloquear, después se bloquea, se vuelve a leer la cuenta y se comprueba que el hash sea el mismo y que siga activa y sin bloqueo por intentos. Si algo cambió, responde como credenciales inválidas.

### D3. Escribir solo lo que cambia

El contador de intentos se reinicia con una sentencia propia, como ya se hace al contar un fallo. El registro público con una cuenta existente comprueba dos veces igual que al entrar, para no quitar un bloqueo recién puesto. Además, la entidad `Usuario` guarda solo las columnas modificadas (`@DynamicUpdate`). Es la segunda defensa si alguna operación olvida el turno.

### D4. Un solo lugar para cerrar las sesiones

`revocarDeUsuario` y `revocarDeUsuarioEnEmpresa` se llaman solo desde un método que toma el turno primero. Una prueba falla si otro código las llama directo.

Eliminar una empresa entera no toma el turno de cada persona: al renovar se vuelve a mirar el acceso, y ya no existe.

## Risks / Trade-offs

- [Varias pestañas o equipos de la misma persona renuevan a la vez] → se esperan milisegundos y no afectan a nadie más.
- [Una operación que tome familia y después cuenta podría cruzarse] → el orden queda escrito en el código y las pruebas hacen coincidir los pares que abren una sesión con los que las cierran.
- [Conexiones de control ocupadas esperando] → los permisos se siguen leyendo fuera de la transacción y ninguna espera ocurre con una conexión de empresa tomada al revés de como ya se hace. `ConexionesSesionTest` lo vigila.

## Migration Plan

Solo código. Volver atrás es instalar la versión anterior.

## Open Questions

Ninguna.
