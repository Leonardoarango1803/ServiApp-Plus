# Design

## Context

- El token de acceso ya dice si la persona es del equipo (`plataforma`) y con qué rol (`rolOperador`). La página ya lee de ahí el correo.
- Una sesión con empresa elegida conserva esos datos, y las rutas `/api/v1/plataforma/` no miran la empresa. No hace falta "salir" de una empresa para usar Gestión de empresas.
- El backend comprueba en cada solicitud que la persona siga en el equipo con el mismo rol. Al cambiarle el rol o desactivarla cierra sus sesiones.
- El token de un acceso de soporte dice que no es del equipo.

## Decisions

**D1. Gestión de empresas vive en `/gestion`, dentro de la misma aplicación.**
- La sesión, la entrada y las piezas son las mismas. Su código se carga aparte, solo al abrirla.
- Descartado: otra aplicación o dominio. Obligaría a repetir la entrada y a compartir la sesión entre dos sitios.

**D2. El rol sale del token y solo ordena la pantalla.**
- La sesión de la página guarda `equipo`: `ADMIN`, `VENTAS`, `SOPORTE` o nada. Un rol que la aplicación no conoce cuenta como nada.
- Quien altere ese dato en su navegador ve el menú, pero ningún dato: el backend responde 403 o 401.
- Descartado: una ruta nueva que devuelva el rol. Repetiría lo que el token ya trae firmado.

**D3. A dónde entra cada persona.**

| Persona | Al entrar |
|---|---|
| Solo del equipo | Gestión de empresas |
| Del equipo, con una o más empresas | Elige; Gestión de empresas va primero |
| Sin equipo | Como hoy |

- Si la sesión terminó estando en `/gestion`, al entrar otra vez regresa ahí sin elegir. Si estaba en una pantalla de una empresa, elige.
- Si todas sus empresas todavía se preparan, también elige: las ve con su aviso y puede entrar a Gestión de empresas.

**D4. Ir a Gestión de empresas no cambia la empresa elegida.**
- Volver a la empresa donde estaba es inmediato. Las otras pestañas no se mueven.
- Si en otra pestaña cambia de empresa, la que está en Gestión de empresas se recarga en la misma dirección, porque el token cambió. Si entró otra persona que no es del equipo, no ve nada de Gestión.
- Al pedir "Tu cuenta" en Gestión de empresas, "Estás aquí" queda en esa fila y ninguna empresa aparece como la actual.

**D5. Menú según la tabla de roles del prototipo 02.**

| Sección | Administrador | Ventas | Soporte |
|---|---|---|---|
| Hoy, Empresas, Pagos y Planes | Sí | Sí | Sí |
| Ajustes | Sí | No | No |
| Respaldos | Dentro de Ajustes | No | Sí |

- Hoy es el inicio: saluda y muestra las secciones. Lo que hay que atender llega con su pantalla, en la etapa 4. El nombre de la cabecera es "Gestión de empresas" con la marca de ServiApp Plus.
- Una sección que su rol no usa dice que no tiene acceso, aunque escriba la dirección.

## Risks / Trade-offs

- El sitio interno se sirve en la misma dirección que el de los clientes. Su código no tiene secretos y toda la información la protege el backend.
- Una persona del equipo que elige una empresa lleva las dos autoridades en el mismo token. Ya es así hoy; este cambio no lo amplía.
- Mientras las secciones no tengan datos no piden nada al backend. A quien retiran del equipo con la página abierta se le cierra al recargar, al abrir "Tu cuenta" si tiene empresas o al elegir una, no al pasar de una sección a otra. Cuando tengan datos, será en su siguiente acción.
- Renovar la sesión lee los permisos en la base de la empresa elegida. Si esa base no responde, tampoco se puede abrir Gestión de empresas: la pantalla de error ofrece salir, y al entrar otra vez ya no hay empresa elegida.
- Si le quitan el acceso a la empresa que había elegido, su sesión termina aunque esté en Gestión de empresas. Vuelve a entrar y sigue.
- Quien vuelve a ser activado en el equipo con una sesión abierta en su empresa ve Gestión de empresas cuando la página renueva la sesión, en unos minutos.
