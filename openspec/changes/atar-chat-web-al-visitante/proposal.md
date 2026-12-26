# Proposal

## Why

Al iniciar un chat de la tienda web, repetir la misma `Idempotency-Key` devuelve un token nuevo de esa conversación a quien la presente, sin comprobar que sea el mismo visitante (issue #17, corrida 2 de la auditoría: 1 hallazgo medio). Quien conozca la clave de otro visitante:
- lee toda la conversación, también las respuestas de la tienda;
- deja sin valor el token del visitante, porque se emite uno nuevo;
- sigue escribiéndole a la tienda en su nombre.

Qué tan fácil es conseguir la clave depende del cliente de la tienda web. Ese cliente todavía no existe: será una plantilla aparte, que se venderá por un precio adicional. Por eso el servidor no puede suponer que la clave sea secreta.

La otra parte del issue #17, vincular y cesar empleados, va en el cambio aprobado `proteger-usuarios-y-roles`.

## What Changes

- Repetir la clave de inicio devuelve el token solo al mismo visitante:
  - dentro de los 10 minutos desde que se creó el chat;
  - desde la misma IP;
  - con el mismo nombre, el mismo teléfono y el mismo primer mensaje.

  Si no se cumple, responde 409 `CONFLICTO` sin datos de la conversación. Un reintento por un corte de red sigue funcionando como hoy.
- Al crear el chat se guarda un hash de esos datos, nunca los datos en claro. Las conversaciones creadas antes del cambio no tienen ese hash, así que una repetición de su clave responde 409.
- La documentación del chat público dice que el cliente debe generar la clave con un generador aleatorio seguro en cada inicio, nunca con datos del visitante ni con la fecha.

Fuera de alcance:
- vincular y cesar empleados (cambio `proteger-usuarios-y-roles`);
- usar el teléfono de otra persona al iniciar un chat (issue #19);
- el cliente de la tienda web.

## Capabilities

### New Capabilities

(ninguna)

### Modified Capabilities

- `tienda/chat-web`: el inicio remite a un requisito nuevo, "Repetición del inicio del chat", que ata la repetición de la clave al visitante que creó el chat.

## Impact

- `mesaayuda`: `ChatAtencionServicio.iniciar` y `reemitir`, la entidad `Conversacion` y una migración de la base de la empresa (`V1_65`) con la columna `huella_inicio`.
- `tiendaweb`: sin cambios de código; la documentación de `POST /publico/tiendas/{slug}/chat` explica la clave.
- `backend/README.md`: la regla de repetición y el requisito para el cliente.
- Pruebas: una clase nueva con cada caso del requisito.
