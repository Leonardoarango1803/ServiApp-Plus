# Ajustes

Prototipo navegable: abrir [index.html](index.html) en el navegador, o entrar desde [Inicio y menú](../01-inicio-y-menu/index.html) con Ajustes. El botón "Prototipo" no es parte del producto: cambia el rol, el plan y la hora, y muestra la vista de celular. Los datos son de ejemplo y vuelven al inicio al recargar la página.

## Idea

Cada persona es un fotocheck colgado de su cinta, y el color de la cinta es el de su rol. Quien todavía no acepta la invitación tiene el fotocheck en blanco.

Un rol es un juego de llaves. Cada módulo es una puerta: con al menos una llave se abre y se ve la luz de adentro. Al lado se muestra el menú tal como lo verá esa persona, para no tener que imaginarlo.

## Pantallas

| Pantalla | Qué se hace |
|---|---|
| Personas | Ver quién usa el sistema e invitar, viendo qué puertas abre el rol que se elige |
| Una persona | Cambiar sus roles, sus sedes y la sede con la que empieza, y quitarle o devolverle el acceso |
| Roles | Ver qué abre cada rol y quién lo tiene |
| Un rol | Dar y quitar llaves viendo su menú, copiarlo para hacer otro o borrarlo |
| Sedes | Abrir, editar y cerrar sedes, y elegir la principal |
| Reglas | Cambiar cómo funcionan ventas, caja, precios y compras, para la empresa o una sede, las listas y los módulos encendidos |
| Historial | Saber quién hizo qué, con el antes y el después, y descargarlo |
| Plan y datos | Ver lo que se usa del plan, los últimos pagos, descargar todos los datos y decidir si soporte puede hacer cambios |

El paisaje, los temas y las tarjetas del inicio son de cada persona y siguen en Inicio, al tocar el círculo del perfil.

## Contraste con lo ya decidido

| Decidido antes | En el diseño |
|---|---|
| Se invita por correo, con un enlace de un solo uso que vence en 72 horas | Nadie escribe la contraseña de otra persona. Se puede enviar otro enlace, que anula el anterior |
| Una invitación pendiente se cancela, no se desactiva | Tiene su propio botón y no muestra "Quitar el acceso" |
| Los cambios de rol y de acceso rigen en la siguiente solicitud | Se avisa que ya rigen, sin pedir que la persona vuelva a entrar |
| El rol Administrador es del sistema | Se ve con todas las llaves, no se edita y se puede copiar |
| Un rol que alguien tiene no se borra | El botón se apaga y aparecen esas personas, para entrar a cada una y darle otro. Cuentan también las invitadas y las que están sin acceso |
| Solo un Administrador nombra a otro | A quien invita sin serlo no se le ofrece ese rol, y se le dice a quién pedírselo |
| Una persona nueva empieza en la sede principal | Lo dice la invitación |
| El código de la sede no cambia | Solo se pide al crearla |
| Una sede con caja abierta, stock o traslados no se cierra | Se listan los pendientes en lugar del botón |
| Al reabrir una sede, sus almacenes siguen apagados y no tiene personas | Se avisa al reabrirla |
| Los módulos dependen unos de otros | Al apagar uno se dice cuáles dejan de funcionar |
| Lo que no trae el plan no se enciende | No tiene interruptor |
| La marca la cambia el equipo de ServiApp Plus | Lo dice la pantalla |

## Quién ve qué

| Permiso | Qué abre |
|---|---|
| `CONFIGURACION:USUARIOS` | Personas |
| `CONFIGURACION:ROLES` | Roles |
| `CONFIGURACION:SEDES` | Sedes |
| `CONFIGURACION:PARAMETROS` | Reglas y listas |
| `CONFIGURACION:MODULOS` | Partes del sistema, dentro de Reglas |
| `CONFIGURACION:AUDITORIA` | Historial, solo de sus sedes si no tiene acceso a todas |
| `CONFIGURACION:EXPORTAR_DATOS` | Descargar todos los datos |

El prototipo muestra tres casos: quien administra ve todo, la encargada de personal ve solo Personas y la encargada de una sede ve solo el historial de la suya. El plan Básico no tiene encargada de personal, porque sus 3 lugares ya están ocupados.

## Reglas

- Una persona tiene al menos un rol y una sede. Con varios roles, suma lo que permite cada uno.
- La sede con la que empieza está entre las suyas.
- Dar una llave de un módulo da también la de ver. Quitar la de ver cierra la puerta entera.
- Nadie se quita el acceso a sí mismo, y la única persona administradora no pierde su rol.
- Quien no es Administrador no puede dar ni quitar ese rol. Tampoco quitar o devolver el acceso a quien lo tiene, ni reenviar o cancelar su invitación.
- Al borrar un rol se cierran sus puertas, su nombre queda libre y el historial guarda qué permitía. El de Administrador no se borra.
- Una regla de sede manda sobre la de la empresa.
- Lo que trae el sistema en las listas se apaga. Lo que agregó la empresa también se borra.
- El historial muestra 7 días al entrar y no se puede editar.
- Sin animación, si la persona pidió menos movimiento.

## Falta en el backend

Proteger a la última persona administradora, borrar un rol, elegirlo sin poder editarlos y pedir al menos uno ya están propuestos en [proteger-usuarios-y-roles](../../../openspec/changes/proteger-usuarios-y-roles/proposal.md). Falta aprobarlos.

- **Proteger a la última persona administradora:** hoy nada impide quitarle el rol o el acceso, y la empresa quedaría sin nadie que administre. Es lo más importante de esta lista.
- **Borrar un rol:** no existe. El prototipo ya lo muestra.
- **Elegir un rol sin poder editarlos:** ver los roles pide `CONFIGURACION:ROLES`. Quien solo invita personas no puede ver la lista para elegir uno.
- **Lista de permisos:** ninguna ruta entrega a la empresa todos los permisos que existen. Los nombres de esta pantalla están escritos en el prototipo.
- **Dar la llave de ver junto con las demás:** el servidor acepta un rol que puede vender y no puede ver las ventas. Aquí lo resuelve la pantalla.
- **Pedir al menos un rol:** el servidor acepta dejar a una persona sin ninguno. La pantalla lo impide.

## Sin diseñar

- Quién configura el inicio de cada rol, que sigue por definir en [Inicio y menú](../01-inicio-y-menu/DISENO.md).
- El historial de cambios de una sola regla.
