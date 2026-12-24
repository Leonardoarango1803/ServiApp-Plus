# Design

## Context

- **Hallazgos:** ver `proposal.md`. La numeración es la del informe de la auditoría, corrida 1.
- **Estado actual:**
  - Los tokens de acceso duran 15 minutos. Llevan los claims `plataforma` y `rolOperador`, y el convertidor de `ConfiguracionSeguridad` da las autoridades `PLATAFORMA` y `PLATAFORMA:<rol>` sin consultar la base. El `JwtDecoder` es un `NimbusJwtDecoder` sin validadores propios.
  - El cambio `corregir-hallazgos-altos-seguridad` agregó:
    - el evento `OperadorRevocado` y la invalidación de caché tras el commit (`AccesosSoporte.invalidarTrasCommit`);
    - `usuario.correo_verificado`, que se marca al aceptar una invitación;
    - el límite por IP sobre la ruta normalizada.
  - `CuentasApi.crearOperador` y `asegurarOperador` promueven cualquier cuenta que ya existe sin mirar `correoVerificado`.
  - `AccesosSoporte.permisos` reúne todos los permisos de los módulos vigentes. Incluye `CONFIGURACION:USUARIOS`, `CONFIGURACION:ROLES` y `CONFIGURACION:EXPORTAR_DATOS`.
  - El captcha está en `tiendaweb`: `VerificadorCaptcha` y `TurnstileCaptcha`, con las propiedades `app.tienda-web.turnstile-*`. `plataforma` no puede depender de `tiendaweb`.
  - `RegistroEmpresas` atiende tanto `RegistroController` (público) como `PlataformaController` (operadores).
  - Exportación de datos y respaldos:
    - Los dos usan `TablasBase.exportar`, que ejecuta `COPY ... TO STDOUT WITH (FORMAT csv)`.
    - `ExportacionesServicio.campo` arma `usuarios.csv`.
    - `Csv.celda` sirve a los reportes.
    - `Xlsx` ya escribe los textos como `inlineStr`, nunca como fórmula.
  - Toda la IP viene de `request.getRemoteAddr()`. Esto incluye `LimitadorSolicitudesIp`, `TiendaPublicaController`, `ChatPublicoController` y el `remoteip` de Turnstile. `LimitadorPublico` arma la clave con la IP completa.
  - `SedeConsulta` ya ofrece `resolver`, `resolverParaEscribir`, `tieneAcceso` y `paraConsulta`. `ConfiguracionServicio` (recojos y zonas) y `GestionPedidosServicio` (detalle, `ciclo.bloquear` y `cantidadPendientes`) no los usan.
- **Restricciones:** sin dependencias Maven nuevas; `auth` no depende de `plataforma`; los puertos viven en `compartido/api`; migraciones de control desde V1_23.

## Goals / Non-Goals

**Goals:**
- Cerrar los hallazgos medios 5, 7, 8, 9, 10, 11, 12, 13, 14, 17 y 18, y los bajos relacionados 28, 34, 36, 39 y 41, cada uno con una prueba que reproduzca el ataque del informe.
- Que la IP del cliente se resuelva en un solo lugar y la usen todos los límites sin tocar cada llamada.

**Non-Goals:**
- Los demás hallazgos bajos: 19 al 27, 29 al 33, 35, 37, 38 y 40. El 31 y el 38 ya los corrigió el cambio anterior. Los demás quedan para el cambio de los hallazgos bajos.
- Verificar el correo antes de aprovisionar una empresa. Se eligió captcha más tope.
- Revocar los tokens de empresa al desactivar una membresía (hallazgos 21 y 23, bajos).
- Sincronizar cachés entre varios nodos.

## Decisions

### 1. Vigencia del operador: validador del token con caché corta
Se agrega un `OAuth2TokenValidator<Jwt>` al `JwtDecoder`. Cuando el token trae `plataforma=true`, el validador comprueba en el estado del operador que la cuenta esté activa, que `operador` sea verdadero y que `rolOperador` coincida con el claim. Si no cumple, el validador falla y Spring responde 401 `invalid_token`.

El estado se lee con una caché Caffeine por `usuarioId`, de 10 s. `CuentasApi` la invalida tras el commit en `desactivarOperador`, `activarOperador`, `cambiarRol`, `crearOperador` y `asegurarOperador`, con el mismo patrón `TransactionSynchronization.afterCommit` que ya usa `AccesosSoporte`.

- **Alternativa descartada: comprobar en el convertidor.** Quitaría la autoridad y daría 403, no 401. Además mezcla la lectura de la base con el armado de autoridades.
- **Alternativa descartada: un filtro solo para `/api/v1/plataforma/**`.** El token de empresa de un operador también lleva `plataforma`. Validar todos los tokens con ese claim es más simple y no deja huecos. Un operador que también es usuario de una empresa pierde la sesión en las dos hasta volver a entrar, lo que ya ocurre porque se revocan sus tokens de renovación.

### 2. Promoción de cuentas existentes
- **`crearOperador`:** si la cuenta existe y `!isCorreoVerificado()`, responde 409 `CORREO_NO_VERIFICADO`. Si está verificada, la promueve, llama a `tokens.revocarDeUsuario`, publica la invalidación de caché e ignora la `clave` enviada.
- **`asegurarOperador`:** el operador inicial que configura quien despliega. Si la cuenta no es operador y no está verificada, fija la clave configurada, la marca verificada y revoca sus sesiones. Fallar al arrancar dejaría la plataforma sin administrador.

### 3. Soporte sin gestión de usuarios, roles ni exportación
`AccesosSoporte.permisos` resta un conjunto fijo: `CONFIGURACION:USUARIOS`, `CONFIGURACION:ROLES` y `CONFIGURACION:EXPORTAR_DATOS`. Los controladores ya exigen esos permisos con `@PreAuthorize`, así que el token de soporte recibe 403 sin tocar los servicios. Como consecuencia, desde el token de soporte tampoco se pueden ver ni revocar los accesos de soporte de la empresa. Eso lo hace la propia empresa, y el operador cierra su acceso desde la API de plataforma.
- **Alternativa descartada: rechazar `accesoSoporte()` en cada servicio,** como `BajasServicio`. Exige recordar el chequeo en cada ruta nueva. Quitar el permiso protege todas las rutas que lo exigen.

### 4. Captcha compartido y tope del registro
- **Captcha compartido:** `VerificadorCaptcha` pasa a `compartido/api` y `TurnstileCaptcha` a `compartido`. Conservan las propiedades `app.tienda-web.turnstile-*` para no romper la configuración desplegada. `tiendaweb` y `plataforma` usan el mismo bean.
- **Registro público:**
  - `RegistroController.registrar` recibe `captchaToken`. Verifica con la IP resuelta y aplica `CAPTCHA_OBLIGATORIO` igual que la tienda: con el resultado `NO_CONFIGURADO` y el parámetro falso, deja pasar.
  - `GET /api/v1/registro/configuracion` devuelve `{captchaClavePublica}` sin autenticación.
- **Tope diario:**
  - `RegistroEmpresas.registrar` recibe el origen (`REGISTRO` o `PLATAFORMA`). Para `REGISTRO`, dentro de la misma transacción de control, toma `pg_advisory_xact_lock` con una clave fija y cuenta las empresas con `origen = 'REGISTRO'` y `creado_en > now() - 24 h`.
  - Si la cuenta llega a `REGISTROS_PUBLICOS_POR_DIA`, responde 429 `DEMASIADOS_REGISTROS`. `Retry-After` es el tiempo que falta para que el registro más antiguo de la ventana salga de ella.
  - El bloqueo serializa solo los registros públicos, que son pocos.
  - **Alternativa descartada:** un contador en memoria. No sobrevive a un reinicio ni a varios nodos.
- **Migración V1_23 (control):** agrega `empresa.origen VARCHAR(20) NOT NULL DEFAULT 'PLATAFORMA'` con un índice parcial `(creado_en) WHERE origen = 'REGISTRO'`, y el parámetro global `REGISTROS_PUBLICOS_POR_DIA` (entero, 50, protegido).

### 5. Neutralizar fórmulas solo en lo que se abre con una hoja de cálculo
- **Regla:** `Neutralizar.texto(String)` en `compartido/exportacion` antepone `'` si el valor empieza con `=`, `+`, `-`, `@`, `\t` o `\r`.
- **Dónde se usa:**
  - `Csv.celda`, solo cuando el valor es `String`: los `BigDecimal` y las fechas no cambian.
  - `ExportacionesServicio.campo`, para `usuarios.csv`.
  - Las tablas de la exportación de datos, con el método nuevo `TablasBase.exportarParaHoja`. Arma el `SELECT` con `CASE WHEN col ~ '^[-=+@\t\r]' THEN '''' || col ELSE col END AS col` solo para las columnas de tipo texto (`text`, `varchar` y `char`, según `information_schema.columns`).
- **Respaldos:** `PaqueteRespaldo` sigue usando `TablasBase.exportar` sin cambios, porque restaura con `COPY FROM` y necesita el valor exacto.
- **Alternativa descartada:** posprocesar el CSV de `COPY` en Java. Habría que volver a parsear CSV con comillas y saltos de línea, cuando el tipo de columna ya se conoce en SQL.

### 6. Sede en la tienda web
- **`ConfiguracionServicio`:**
  - `almacenDeSede` llama a `sedes.resolverParaEscribir(sedeId)` antes de validar el almacén. Así lo cubren `habilitarRecojo`, `crearZona` y `actualizarZona` con su sede nueva.
  - `quitarRecojo` y `actualizarZona` comprueban además `sedes.tieneAcceso` sobre la sede que tiene hoy el registro y, si falla, responden 403 `SEDE_NO_PERMITIDA`.
- **`GestionPedidosServicio`:**
  - Un ayudante `delUsuario(PedidoWeb)` llama a `sedes.resolver(p.sedeId)`. Se aplica después de `findById` en `detalle` y después de `ciclo.bloquear` en `ajustar`, `confirmar`, `renovarReserva`, `cambiarEstado`, `cancelar` y `entregar`.
  - `cantidadPendientes` usa `paraConsulta(null)` y cuenta con `sedeId IN (...)` cuando el acceso no es total.
  - En `entregar`, el chequeo se adelanta: hasta ahora solo lo hacía `VentasServicio.registrarDePedido`, después de cargar el pedido.
- **Procesos automáticos:** `Ciclo` sigue sin chequear sede, porque el vencimiento de reservas no tiene usuario.

### 7. IP del cliente en un filtro de servlet
- **Filtro nuevo:** `FiltroDireccionCliente` en `compartido`, un `OncePerRequestFilter` con orden `Ordered.HIGHEST_PRECEDENCE + 10`, antes de Spring Security y de `LimitadorSolicitudesIp`.
  - Lee `app.red.proxies-confiables: ${PROXIES_CONFIABLES:}`, una lista separada por comas de IP o CIDR, IPv4 o IPv6, que se interpreta al arrancar. Una entrada inválida detiene el arranque con un mensaje claro.
  - Si `getRemoteAddr()` está en la lista, recorre `X-Forwarded-For` de derecha a izquierda y toma la primera dirección que no es un proxy confiable. Luego envuelve la solicitud con un `HttpServletRequestWrapper` que devuelve esa IP en `getRemoteAddr()`.
  - Así, todas las llamadas que ya existen a `getRemoteAddr()` quedan bien sin cambiarlas.
- **Clave de los límites:** `ClaveIp.de(ip)` en `compartido` devuelve la IPv4 tal cual o el prefijo /64 de una IPv6. La usan `LimitadorPublico.cubeta` y `LimitadorSolicitudesIp`. La huella de IP de los pedidos y el `remoteip` de Turnstile siguen usando la IP completa.
- **Alternativa descartada: `server.forward-headers-strategy=native`.** El `RemoteIpValve` de Tomcat confía por defecto en todas las redes privadas y se configura con una expresión regular.
- **Alternativa descartada: `framework`.** Confía en cualquier cliente.

## Risks / Trade-offs

- **[Riesgo]** Con varios nodos, la caché de operadores de otro nodo puede tardar hasta 10 s en notar el cambio. → Es mucho menos que los 15 minutos de hoy. Se documenta en el README junto con las cachés de sedes y soporte, que tienen el mismo límite.
- **[Riesgo]** Un despliegue detrás de un proxy sin `PROXIES_CONFIABLES` sigue compartiendo un solo bucket. → El README lo marca como obligatorio detrás de un proxy, y al arrancar se registra un aviso si llegan solicitudes con `X-Forwarded-For` y la lista está vacía (solo el primero).
- **[Riesgo]** Una lista de proxies demasiado amplia, como `0.0.0.0/0`, deja que cualquiera elija su IP. → Al arrancar se rechazan los prefijos de menos de /8 en IPv4 y de menos de /32 en IPv6.
- **[Compromiso]** El apóstrofo cambia el texto exportado: `-1 unidad` se ve como `'-1 unidad` en un editor de texto. → Es la mitigación estándar contra la inyección de fórmulas. Excel la oculta, y se documenta en el LEEME de la exportación.
- **[Riesgo]** Un cliente del registro que no envía `captchaToken` deja de funcionar. → Es un cambio **BREAKING** anunciado en el README. En desarrollo, `CAPTCHA_OBLIGATORIO=false` mantiene el comportamiento actual.
- **[Compromiso]** El tope global permite que un atacante gaste los 50 registros del día y bloquee las altas legítimas. → El tope es configurable, y los operadores pueden registrar empresas desde la plataforma sin tope. El captcha encarece agotarlo.

## Migration Plan

1. La migración de control V1_23 agrega la columna `empresa.origen`, con `PLATAFORMA` para las empresas existentes, su índice y el parámetro `REGISTROS_PUBLICOS_POR_DIA`.
2. Desplegar el backend. Variables nuevas:
   - `PROXIES_CONFIABLES`: vacía por defecto.
   - `TURNSTILE_SITE_KEY` y `TURNSTILE_SECRET`: ya existían y ahora también las usa el registro.
3. Actualizar el formulario de registro para que muestre Turnstile y envíe `captchaToken`.
4. **Reversión:**
   - La columna y el parámetro pueden quedar: el código anterior los ignora.
   - Volver a la versión anterior restaura el comportamiento sin captcha.
   - Vaciar `PROXIES_CONFIABLES` vuelve a la exposición directa.
