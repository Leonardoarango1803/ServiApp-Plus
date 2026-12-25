# Proposal

## Why

En Mensajes cada quien ve sus conversaciones y las que nadie tomó. Con los casos no: cualquiera que atiende recibe los de todo el equipo, con los datos del cliente y los comentarios internos. También puede cambiarlos.

El dueño decidió el 25 de diciembre de 2026 que los casos sigan la misma regla que las conversaciones, y que quien supervisa los vea todos. Corresponde al issue #28.

En la pantalla, un "caso" es lo que el sistema llama ticket.

## What Changes

- **BREAKING**: con solo `MESA_AYUDA:ATENDER`, la lista de casos trae los propios y los que no tienen responsable. Con `MESA_AYUDA:SUPERVISAR` siguen saliendo todos.
- **BREAKING**: abrir, comentar o cambiar por su id un caso de otra persona responde 403 `TICKET_DE_OTRO_USUARIO`.
- La misma regla vale para los casos que aparecen en la ficha del contacto y dentro de una conversación.
- Quien atiende puede tomar un caso libre y pasar el suyo a otra persona. Desde ese momento sale de su lista.
- **BREAKING**: no se puede crear un caso desde la conversación de otra persona.
- Los avisos de casos vencidos, en la bandeja y en el resumen diario, llegan al responsable y a quien supervisa. Los de casos libres, a todos los que atienden.
- La empresa configura desde cuántos minutos de espera se marca en rojo una conversación. Empieza en 30.

Fuera de alcance:
- las ventas de todas las sedes en la ficha del contacto, que están en el issue #16;
- avisar a una persona en el momento en que le pasan un caso;
- la pantalla, que se construye con el frontend.

## Capabilities

### New Capabilities

Ninguna.

### Modified Capabilities

- `tienda/tickets-atencion`: quién ve y cambia cada caso, cómo se pasa y a quién llegan sus avisos.
- `tienda/conversaciones`: casos en la ficha del contacto y en la conversación, y minutos de espera.
- `tienda/canales-atencion`: alcance del permiso de supervisar.
- `tienda/notificaciones`: avisos con responsable.

## Impact

- Módulos `mesaayuda` y `notificaciones`, y el contrato `FuenteVencimientos` de `compartido`. Las demás fuentes de avisos no cambian.
- Una migración en la base de cada empresa: una columna en `aviso` y otra en `config_atencion`. Sin permisos, rutas ni dependencias nuevas.
- Documentación: `backend/README.md` y el diseño de Clientes y mesa de ayuda.
