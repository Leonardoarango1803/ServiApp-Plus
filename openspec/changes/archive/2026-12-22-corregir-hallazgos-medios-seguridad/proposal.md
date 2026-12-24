# Proposal

## Why

La auditoría de seguridad (corrida 1) dejó 14 hallazgos medios. El cambio `corregir-hallazgos-altos-seguridad` ya resolvió tres: el 6, el 15 y el 16. Los otros once siguen abiertos. Algunos dejan a un operador con poder sobre todas las empresas después de quitárselo o permiten que un acceso de soporte se convierta en una cuenta permanente. Otros dejan que un usuario actúe sobre sedes que no tiene asignadas, que un visitante anónimo cree bases de datos sin límite, o que un solo cliente detrás del proxy bloquee los límites de todos. Conviene cerrarlos ahora, mientras el código de autenticación, soporte e invitaciones está fresco, y antes de exponer la plataforma detrás de un proxy en producción.

## What Changes

- **Operadores de plataforma (5, 13):**
  - Cada solicitud a la API de plataforma vuelve a comprobar que la cuenta siga siendo un operador activo con el rol que dice su token. Si no lo es, responde 401, aunque el token no haya vencido.
  - Crear un operador con un correo que ya tiene cuenta solo promueve esa cuenta si su correo está verificado, y cierra sus sesiones. Si no está verificado, responde 409 `CORREO_NO_VERIFICADO`.
  - **BREAKING:** dejan de promoverse cuentas sin verificar.
- **Soporte (9, 39):** el token de un acceso de soporte deja de llevar `CONFIGURACION:USUARIOS`, `CONFIGURACION:ROLES` y `CONFIGURACION:EXPORTAR_DATOS`. Soporte ya no puede invitar usuarios, cambiar roles ni pedir o descargar la exportación de datos.
- **Registro público (8, 10):** `POST /api/v1/registro` exige un captcha de Turnstile, el mismo de la tienda web, y respeta un tope global de registros públicos por día, configurable. Al superarlo responde 429.
  - **BREAKING:** los clientes del registro deben enviar el token del captcha.
- **Exportaciones CSV (7, 34, 36):** las celdas de texto que empiezan con `=`, `+`, `-`, `@`, tabulación o retorno de carro se escriben con un apóstrofo delante. Aplica a la exportación de datos de la empresa y a los reportes en CSV. Los respaldos no cambian: siguen siendo copias exactas.
- **Sedes en la tienda web (11, 12, 28):** el sistema comprueba la sede del usuario en:
  - la configuración de recojo y de zonas de delivery;
  - el detalle y los cambios de un pedido web por su identificador;
  - el conteo de pedidos pendientes.

  Una sede sin acceso responde 403 `SEDE_NO_PERMITIDA`. El conteo solo incluye las sedes del usuario.
- **IP del cliente detrás de un proxy (14, 17, 18, 41):**
  - La nueva variable `PROXIES_CONFIABLES` lista las IP o redes del proxy. Solo cuando la conexión llega desde una de ellas se usa la IP de `X-Forwarded-For`. Vacía, se mantiene la exposición directa de hoy.
  - Los límites públicos agrupan las direcciones IPv6 por su prefijo /64.

## Capabilities

### New Capabilities
- `plataforma/direccion-cliente`: cómo determina la plataforma la dirección IP del cliente cuando hay un proxy confiable, y cómo la agrupa para los límites por IP.

### Modified Capabilities
- `plataforma/operadores`: los operadores nuevos solo se pueden promover desde cuentas verificadas, y la autoridad de operador se vuelve a comprobar en cada solicitud.
- `plataforma/acceso-soporte`: el token de soporte deja fuera la gestión de usuarios y roles y la exportación de datos.
- `plataforma/aprovisionamiento-empresas`: el registro público exige captcha y respeta un tope diario.
- `plataforma/exportacion-datos`: el CSV neutraliza las fórmulas en las celdas de texto.
- `tienda/exportacion-reportes`: el CSV de los reportes neutraliza las fórmulas en las celdas de texto.
- `tienda/tienda-web`: la configuración de recojo y de zonas respeta las sedes del usuario.
- `tienda/pedidos-web`: el detalle, los cambios y el conteo de pedidos respetan las sedes del usuario.
- `tienda/proteccion-tienda-web`: los límites por IP usan la IP resuelta del cliente y agrupan IPv6 por /64.

## Impact

- **auth:**
  - `CuentasApi` (`crearOperador`, `asegurarOperador`).
  - Un filtro nuevo que comprueba la autoridad del operador en `/api/v1/plataforma/**`, con caché que se invalida con `OperadorRevocado` y con los cambios de rol o estado.
  - `LimitadorSolicitudesIp` (IP resuelta).
- **compartido:**
  - Filtro nuevo `FiltroDireccionCliente`, con la variable `PROXIES_CONFIABLES`.
  - Neutralización de fórmulas en `Csv`.
  - Puerto `VerificadorCaptcha`, que pasa de `tiendaweb` a `compartido/api`, con su implementación Turnstile.
- **plataforma:**
  - `AccesosSoporte.permisos`, `ExportacionesServicio` (CSV de las tablas y `usuarios.csv`).
  - `RegistroController`/`RegistroEmpresas`: captcha y tope diario, con el parámetro global `REGISTROS_PUBLICOS_POR_DIA` y la migración de control V1_23 para marcar el origen de la empresa.
- **tienda/tiendaweb:**
  - `ConfiguracionServicio` (recojos y zonas), `GestionPedidosServicio` (detalle, cambios y conteo).
  - `LimitadorPublico` (clave IPv6 /64).
- **API:** `POST /api/v1/registro` exige `captchaToken`, y crear un operador puede responder 409 `CORREO_NO_VERIFICADO`. Nuevos 403 `SEDE_NO_PERMITIDA` en la tienda web, y 403 para los tokens de soporte en usuarios, roles y exportación.
- **Configuración:** las variables `PROXIES_CONFIABLES` (vacía por defecto) y `TURNSTILE_*`, que ahora también usa el registro. README actualizado.
- Sin dependencias Maven nuevas.
