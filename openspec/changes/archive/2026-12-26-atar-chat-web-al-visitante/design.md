# Design

## Context

`ChatAtencionServicio.iniciar` busca la conversación por el hash de la clave de idempotencia y, si existe, llama a `reemitir`. `reemitir` rota el token y lo devuelve con el historial visible, a quien sea. La conversación guarda `ip_hash` y `creado_en`. El nombre y el teléfono quedan en el contacto, que puede ser uno ya existente, y el primer mensaje queda en `mensaje_atencion`. Por eso no se pueden comparar sin guardar algo nuevo.

`ChatPublicoServicio` (tiendaweb) valida el captcha, la cabecera y los límites, y pasa la clave y el hash de la IP. El cliente de la tienda web no está en el repositorio: será un producto aparte.

## Goals / Non-Goals

**Goals:**
- Que la repetición de la clave solo le sirva al visitante que creó el chat, en el plazo de un reintento.
- No guardar datos en claro para comparar.

**Non-Goals:**
- Probar que el teléfono es del visitante (#19).
- Cambiar cómo se reconoce al visitante después del inicio, que sigue siendo su token.

## Decisions

**1. Huella del inicio.** Una columna `huella_inicio VARCHAR(64)` en `conversacion` guarda el hash, con la función `hash` del servicio, de `ipHash`, el nombre recortado, el teléfono normalizado (vacío si no hay) y el texto normalizado, separados por un carácter que no puede aparecer en ellos. Se llena al crear la conversación.
- Alternativa descartada: comparar contra el contacto y el primer mensaje guardados. El nombre de un contacto existente no es el que escribió el visitante, y leer el mensaje agrega una consulta.

**2. Repetición.** En `iniciar`, si la clave ya existe, se calcula la huella de la solicitud. Responde 409 `CONFLICTO` ("La clave ya se usó en otro chat") si se cumple cualquiera de estas condiciones:
- la huella guardada es nula, como en los chats de antes del cambio;
- es distinta;
- `creado_en` tiene más de 10 minutos.

Si no, llama a `reemitir` como hoy, que conserva el 409 `CHAT_TERMINADO`. La comparación se hace antes de `CHAT_TERMINADO`, para no decirle a un tercero si el chat de esa clave terminó.
- Alternativa descartada: no devolver nunca el token al repetir. Un corte de red dejaría al visitante sin su chat y con una conversación abierta de más en la bandeja.

**3. Plazo fijo de 10 minutos**, como constante del servicio. Alcanza para los reintentos del cliente y deja poco tiempo para usar una clave filtrada.

**4. Requisito para el cliente.** El README y la descripción OpenAPI del inicio dicen que la clave debe ser aleatoria, con un generador seguro, y nueva en cada inicio. El servidor queda seguro aunque el cliente no lo cumpla, porque además pide la misma IP y los mismos datos.

## Risks / Trade-offs

- [Un visitante cuya IP cambia entre el intento y el reintento, por ejemplo al pasar de wifi a datos móviles, recibe 409] → Inicia otro chat con otra clave. El primero queda en la bandeja y se cierra solo por inactividad.
- [Quien comparte la IP, el nombre, el teléfono y el texto exacto con el visitante, y conoce su clave, aún puede repetirla en los 10 minutos] → Para eso necesita saber todo lo que el visitante escribió, en la misma red, poco después. El riesgo que queda es bajo.
- [Las conversaciones de antes del cambio pierden la repetición] → Solo afecta a un reintento en curso durante el despliegue.
