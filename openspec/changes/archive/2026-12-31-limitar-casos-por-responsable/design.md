# Design

## Context

`ConversacionesServicio` ya limita la bandeja y las operaciones por id: sin `MESA_AYUDA:SUPERVISAR`, solo se ve lo propio y lo que no tiene responsable. `TicketsServicio` no revisa nada: `listar` lee los últimos 2000 casos y filtra después, y `obtener`, `cambiarEstado`, `actualizar` y `comentar` aceptan cualquier id.

Los casos también salen por otros lados: la ficha del contacto, el detalle de una conversación y los avisos `TICKET_ATENCION`. Los avisos se guardan una vez para toda la empresa y se filtran por usuario al consultarlos.

## Goals / Non-Goals

**Goals:** que la regla sea una sola y se cumpla en todos los lugares donde aparece un caso.

**Non-Goals:** cambiar los estados, los plazos o las métricas, que ya son solo para quien supervisa. Trabajar un caso libre tampoco lo asigna: para eso se toma.

## Decisions

### D1. La misma regla que las conversaciones

Se ve un caso si no tiene responsable, si es propio o si se tiene `MESA_AYUDA:SUPERVISAR`. Haberlo creado no da acceso si el responsable es otra persona.

La regla vive en un solo método, que usan la lista, las operaciones por id, la ficha y la conversación. En la lista va dentro de la consulta: si se aplicara después del tope de 2000, a quien atiende podrían faltarle casos propios.

### D2. 403 para el caso de otra persona

Abrir, comentar o cambiar responde 403 `TICKET_DE_OTRO_USUARIO`, como `CONVERSACION_DE_OTRO_USUARIO`. Se revisa con la fila bloqueada. Si dos personas toman a la vez un caso libre, la primera se lo queda y la segunda recibe ese error.

Pedir la lista con el filtro de otro responsable devuelve una lista vacía, sin error.

### D3. Quien atiende puede pasar su caso

Quien puede cambiar un caso puede ponerle responsable: tomarlo, pasarlo a otra persona o dejarlo libre. La respuesta de ese cambio trae el caso por última vez; después ya no lo ve.

Es distinto de las conversaciones, donde reasignar pide supervisar. Un caso dura días y suele necesitar a otra persona, por ejemplo quien autoriza una garantía. El diseño ya lo muestra así, y el historial guarda quién lo pasó.

Descartado: pedir `MESA_AYUDA:SUPERVISAR` para pasarlo. En una tienda pequeña, el caso quedaría detenido hasta que llegue quien supervisa.

### D4. Crear un caso desde una conversación

Pide poder ver esa conversación. Hoy basta con su id para obtener el nombre y el teléfono del cliente en la respuesta. Al crear, se puede elegir a cualquier responsable que atienda, como hoy.

### D5. Avisos con responsable

`Vencimiento` lleva un responsable opcional, que se guarda en `aviso` y se actualiza en cada sincronización. La fuente indica qué permiso ve todos los avisos aunque tengan responsable: en los casos, `MESA_AYUDA:SUPERVISAR`.

La regla se aplica en `AvisosServicio.visibles`, que ya usan la bandeja, el contador, los totales, marcar como leído y el resumen diario. Descartar un aviso no pasa por ahí, así que responderá 404 si el usuario no puede verlo.

Las otras fuentes no indican responsable y siguen igual.

Descartado: que la fuente reciba al usuario. La sincronización es una sola para toda la empresa y no tiene usuario.

### D6. Minutos de espera

`config_atencion` guarda `minutos_espera`, de 1 a 1440, con 30 de inicio. Se cambia en `PATCH /mesa-ayuda/configuracion`, con `MESA_AYUDA:CONFIGURAR`. Quien solo atiende no puede leer la configuración, así que el valor le llega en la respuesta de la bandeja, como `minutosEspera`.

La pantalla lo compara con la hora del último mensaje del cliente, que la bandeja ya entrega. No genera avisos.

Descartado: abrir la lectura de toda la configuración a quien atiende solo por este dato.

## Risks / Trade-offs

- [El responsable deja de trabajar o pierde el permiso, y nadie que atiende ve su caso] → Quien supervisa lo ve y lo reasigna, igual que una conversación.
- [Una empresa sin nadie con el permiso de supervisar] → El rol Administrador lo tiene siempre.
- [Alguien descarta el aviso de un caso libre y después se lo pasan: no vuelve a ver ese aviso] → El caso sigue primero en su lista como vencido.
- [Quien atiende ve menos casos el día de la actualización] → Es lo que se decidió. Ninguno se borra.

## Migration Plan

Una migración en la base de cada empresa agrega las dos columnas, con el número libre siguiente al programar. Los avisos existentes toman su responsable en la primera sincronización, que corre antes de mostrar la bandeja y antes del resumen diario. Los casos no cambian.
