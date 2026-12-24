# Tasks

## 1. IP del cliente (hallazgos 14, 17, 18, 41)

- [x] 1.1 Crear en `compartido` el `FiltroDireccionCliente`, con orden `HIGHEST_PRECEDENCE + 10`:
  - Interpreta `app.red.proxies-confiables` (`${PROXIES_CONFIABLES:}`) como una lista de IP o CIDR, IPv4 o IPv6.
  - Detiene el arranque si una entrada es inválida o si el prefijo es menor de /8 en IPv4 o de /32 en IPv6.
  - Toma de `X-Forwarded-For` la última dirección que no es un proxy confiable, solo si la conexión viene de uno.
  - Envuelve la solicitud para que `getRemoteAddr()` devuelva esa IP.
  - Registra un aviso, una sola vez, si llega `X-Forwarded-For` con la lista vacía.
- [x] 1.2 Crear `ClaveIp.de(ip)` en `compartido`: devuelve la IPv4 tal cual y el prefijo /64 de una IPv6. Usarla en las claves de `LimitadorPublico.cubeta` y de `LimitadorSolicitudesIp`.
- [x] 1.3 Pruebas `DireccionClienteTest` con los escenarios de `plataforma/direccion-cliente`:
  - sin proxies, con un proxy confiable, con la cabecera falsificada y con una conexión directa con cabecera;
  - límites separados detrás del proxy, en el inicio de sesión y en el catálogo público;
  - IPv6 en el mismo /64 y en otro prefijo;
  - pedidos desde el mismo /64.

## 2. Operadores de plataforma (hallazgos 5, 13)

- [x] 2.1 Agregar al `JwtDecoder` de `ConfiguracionSeguridad` un `OAuth2TokenValidator<Jwt>` para los tokens con `plataforma=true`:
  - Consulta el estado del operador (activo, operador y `rolOperador`) con una caché Caffeine de 10 s por `usuarioId`.
  - Falla con `invalid_token` si el estado no coincide con el claim.
- [x] 2.2 Invalidar esa caché tras el commit en `CuentasApi.desactivarOperador`, `activarOperador`, `cambiarRol`, `crearOperador` y `asegurarOperador`.
- [x] 2.3 En `CuentasApi.crearOperador`:
  - Con una cuenta existente sin verificar, responder 409 `CORREO_NO_VERIFICADO` sin cambiarla.
  - Con una cuenta verificada, promoverla, revocar sus sesiones (`tokens.revocarDeUsuario`) e ignorar la `clave` enviada.
- [x] 2.4 En `CuentasApi.asegurarOperador`, si la cuenta existente no es operador y no está verificada, fijar la clave configurada, marcar el correo verificado y revocar sus sesiones.
- [x] 2.5 Pruebas `OperadorVigenteTest` con los escenarios de `plataforma/operadores`:
  - operador desactivado con el token vigente: 401;
  - ADMIN degradado que intenta restaurar: 401, sin restaurar nada;
  - operador reactivado que vuelve a entrar;
  - promoción de una cuenta verificada, con sus sesiones revocadas y conservando su clave;
  - promoción de una cuenta sin verificar: 409;
  - operador inicial sobre una cuenta sin verificar.
- [x] 2.6 Ajustar las pruebas que ya existen y promueven cuentas sin verificar (`OperadoresTest` y similares), usando `invitarYAceptar` cuando haga falta.

## 3. Soporte sin usuarios, roles ni exportación (hallazgos 9, 39)

- [x] 3.1 En `AccesosSoporte.permisos`, quitar `CONFIGURACION:USUARIOS`, `CONFIGURACION:ROLES` y `CONFIGURACION:EXPORTAR_DATOS` del conjunto que va en el token de soporte.
- [x] 3.2 Pruebas en `AccesoSoporteTest` o en una prueba nueva:
  - con un acceso COMPLETO, invitar un usuario, crear un rol y cambiar los roles responden 403, sin crear cuenta ni membresía, y la solicitud queda en el registro del acceso;
  - pedir o descargar la exportación con un acceso LECTURA o COMPLETO responde 403.

## 4. Registro público con captcha y tope (hallazgos 8, 10)

- [x] 4.1 Mover `VerificadorCaptcha` a `compartido/api` y `TurnstileCaptcha` a `compartido`, sin cambiar las propiedades `app.tienda-web.turnstile-*`. Actualizar los usos en `tiendaweb` y los dobles de prueba (`PruebaTiendaWeb`, `CanalesDePrueba`).
- [x] 4.2 Migración de control `V1_23__registro_publico.sql`:
  - `empresa.origen VARCHAR(20) NOT NULL DEFAULT 'PLATAFORMA'` con `CHECK (origen IN ('REGISTRO','PLATAFORMA'))`;
  - el índice parcial `(creado_en) WHERE origen = 'REGISTRO'`;
  - el parámetro global `REGISTROS_PUBLICOS_POR_DIA` (entero, `50`, protegido).
- [x] 4.3 En `RegistroEmpresas.registrar`, recibir el origen. Para `REGISTRO`:
  - tomar `pg_advisory_xact_lock` con una clave fija;
  - contar los registros públicos de las últimas 24 horas;
  - si se llegó al tope, responder 429 `DEMASIADOS_REGISTROS` con `Retry-After` calculado desde el registro más antiguo de la ventana.

  `PlataformaController` pasa `PLATAFORMA`.
- [x] 4.4 En `RegistroController`:
  - exigir `captchaToken` y verificarlo con la IP resuelta antes de llamar a `registrar` (400, 503 o `CAPTCHA_NO_CONFIGURADO`, con `CAPTCHA_OBLIGATORIO`);
  - agregar `GET /api/v1/registro/configuracion` sin autenticación, con `captchaClavePublica`, y permitirlo en `ConfiguracionSeguridad`.
- [x] 4.5 Pruebas `RegistroProtegidoTest` con los escenarios de `plataforma/aprovisionamiento-empresas`:
  - registro sin captcha, verificador caído y entorno sin captcha;
  - clave pública para el formulario;
  - tope alcanzado y 10 registros en paralelo con 2 lugares;
  - registro desde la plataforma con el tope alcanzado.
- [x] 4.6 Ajustar las pruebas y ayudas que ya registran empresas por `POST /api/v1/registro` para que envíen un captcha válido del doble de prueba.

## 5. Fórmulas en los CSV (hallazgos 7, 34, 36)

- [x] 5.1 Crear `Neutralizar.texto(String)` en `compartido/exportacion`: antepone `'` si el valor empieza con `=`, `+`, `-`, `@`, `\t` o `\r`. Usarlo en `Csv.celda`, solo para `String`, y en `ExportacionesServicio.campo`.
- [x] 5.2 Agregar `TablasBase.exportarParaHoja`:
  - consulta los tipos en `information_schema.columns` y aplica en el `SELECT` el `CASE` de neutralización solo a las columnas `text`, `varchar` y `char`;
  - `ExportacionesServicio` la usa para las tablas, y `PaqueteRespaldo` sigue con `exportar`.
- [x] 5.3 Agregar al LEEME de la exportación una línea sobre el apóstrofo en los textos que empiezan con un signo.
- [x] 5.4 Pruebas:
  - en `ExportacionDatosTest`: el nombre de un pedido web con `=HYPERLINK(...)`, un usuario `@SUM(1+1)` y una cantidad `-5` sin cambio;
  - un respaldo y su restauración conservan el valor exacto;
  - en la prueba de exportación de reportes: el CSV con `'+51 PAGAR` y `-120.00` sin cambio, y el Excel con una celda `inlineStr`.

## 6. Sedes en la tienda web (hallazgos 11, 12, 28)

- [x] 6.1 En `ConfiguracionServicio`:
  - `almacenDeSede` llama a `sedes.resolverParaEscribir(sedeId)`;
  - `quitarRecojo` y `actualizarZona` exigen `sedes.tieneAcceso` sobre la sede actual del registro y, si falla, responden 403 `SEDE_NO_PERMITIDA`.
- [x] 6.2 En `GestionPedidosServicio`, crear el ayudante `delUsuario(PedidoWeb)` con `sedes.resolver(p.sedeId)` y aplicarlo en `detalle`, `ajustar`, `confirmar`, `renovarReserva`, `cambiarEstado`, `cancelar` y `entregar`. `cantidadPendientes` filtra con `paraConsulta(null)`.
- [x] 6.3 Pruebas `SedesTiendaWebTest` con los escenarios de `tienda/tienda-web` y `tienda/pedidos-web`:
  - recojo en una sede ajena;
  - zona atendida por una sede ajena, o movida a una;
  - usuario con todas las sedes;
  - cantidad de pendientes, de mis sedes y de todas;
  - detalle y cambios de un pedido de otra sede: 403 sin datos del cliente y con la reserva igual.

## 7. Documentación y verificación

- [x] 7.1 Actualizar `backend/README.md`:
  - `PROXIES_CONFIABLES`, obligatoria detrás de un proxy, y sus límites;
  - el captcha y el tope del registro (**BREAKING**: `captchaToken`);
  - la promoción de operadores solo con correo verificado;
  - lo que soporte ya no puede hacer;
  - las cachés de 10 s con varios nodos.
- [x] 7.2 Correr las pruebas focalizadas de cada grupo y luego la suite completa (`mvn -o verify`), sin otra suite en paralelo.
- [x] 7.3 Hacer una revisión de diferencias de seguridad del cambio (skill security-audit, con un agente y previa aprobación) y corregir lo que confirme.
- [x] 7.4 `openspec validate corregir-hallazgos-medios-seguridad --strict`.
