# Design

## Context

- `RegistroEmpresas.registrarPublico` comprueba hoy el tope global dentro de una transacción de control:
  - `empresas.bloquearRegistrosPublicos()` toma un bloqueo de transacción, así que dos registros no cuentan a la vez;
  - después cuenta las empresas con `origen = 'REGISTRO'` de las últimas 24 horas.
- `RegistroController` ya verifica el captcha con `req.getRemoteAddr()`. Esa dirección ya pasó por `FiltroDireccionCliente`, que solo acepta `X-Forwarded-For` de los proxies confiables.
- `DireccionIp.clave(ip)` es la clave que usan los otros límites por IP: la IPv4 completa o el prefijo /64 de una IPv6.
- El límite por IP de `LimitadorSolicitudesIp` es por minuto y en memoria. No sirve para un cupo de 24 horas, ni sobrevive a un reinicio o a varias instancias.

## Goals / Non-Goals

**Goals:**
- Que una sola fuente, ya sea IP o correo, no pueda usar más que una parte chica del cupo diario.
- Que el tope por fuente sea exacto con registros en paralelo y entre instancias.
- Guardar lo mínimo sobre quien se registra.

**Non-Goals:**
- Avisar a los operadores cuando se alcanza un tope. No hay canal de avisos para operadores; queda para otro cambio.
- Cambiar el tope global, el captcha o el límite por minuto.
- Limitar por RUC. Un RUC sin verificar no reserva nada, y ya se puede repetir.

## Decisions

### D1. Contar en la base, bajo el bloqueo que ya existe

Las huellas van en la tabla `plataforma.empresa`, en dos columnas nuevas, y se cuentan dentro de la misma transacción y del mismo bloqueo que el tope global:
- el bloqueo serializa los registros públicos, así que no hace falta otro;
- el conteo vale entre instancias y después de un reinicio.

Orden dentro de la transacción:
1. bloquear;
2. borrar las huellas viejas;
3. tope por IP;
4. tope por correo;
5. tope global;
6. crear.

*Alternativa descartada:* un contador en memoria como `LimitadorSolicitudesIp`. Se pierde al reiniciar y cada instancia tendría su propio cupo.

### D2. Huellas SHA-256, no los datos en claro

- `huella_ip_registro` = SHA-256 hexadecimal de `DireccionIp.clave(ip)`.
- `huella_correo_registro` = SHA-256 hexadecimal del correo en minúsculas y sin espacios al inicio ni al final.
- El registro ya guarda el correo del administrador como usuario. La huella aparte evita depender de esa tabla de `auth`, que es de otro módulo.
- Una huella de una IPv4 se puede revertir probando las 2³² direcciones. Por eso las huellas se borran pasadas 24 horas (D3): son una medida de minimización, no un anonimato.

*Alternativa descartada:* un HMAC con una clave del servidor. Agrega una clave más que guardar y rotar, para datos que duran 24 horas.

### D3. Borrado de las huellas viejas en cada registro público

Dentro del bloqueo, antes de contar:
```sql
UPDATE plataforma.empresa SET huella_ip_registro = NULL, huella_correo_registro = NULL
WHERE origen = 'REGISTRO' AND creado_en <= :desde AND (huella_ip_registro IS NOT NULL OR huella_correo_registro IS NOT NULL)
```
- Es barato: el índice parcial cubre solo las filas con huella.
- Si no llegan registros, las huellas viejas esperan al siguiente. Ninguna se usa después de 24 horas, porque los conteos filtran `creado_en > :desde`.

*Alternativa descartada:* una tarea programada. Es otra pieza que mantener para el mismo resultado.

### D4. Mismo error que el tope global

Al alcanzar un tope por fuente, se responde 429 `DEMASIADOS_REGISTROS` con el mismo mensaje del tope global.
- `Retry-After` se calcula desde el registro más antiguo de esa fuente en las últimas 24 horas.
- No dice cuál tope se alcanzó, así que no confirma a un tercero si un correo ya se usó para registrar.

### D5. Parámetro con rango

`REGISTROS_PUBLICOS_POR_FUENTE_DIA` es un parámetro global protegido, ENTERO, por defecto 3, con `minimo` 1 y `maximo` 50. Solo lo cambian los operadores, como `REGISTROS_PUBLICOS_POR_DIA`.

## Risks / Trade-offs

- **[Varias tiendas detrás de una misma IP]** Por ejemplo, la red de un centro comercial o el NAT de un operador móvil. Más de 3 registros desde ahí en un día recibirán 429. → Es configurable, y un operador puede registrar la empresa desde la plataforma, donde no hay tope.
- **[Un atacante con muchas IP y correos]** El tope por fuente no lo detiene. Sigue el tope global, y el captcha encarece cada intento. → Es el mismo límite que hoy. Este cambio solo impide que una fuente sola agote el cupo.
- **[Huella reversible de una IPv4]** → Se borra a las 24 horas (D3).
- **[Las pruebas registran todas desde 127.0.0.1]** → `PruebaIntegracion` sube también este tope para la suite, como ya hace con el global.
