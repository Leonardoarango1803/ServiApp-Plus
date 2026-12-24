# Proposal

## Why

La auditoría de seguridad del 2026-12-21 (unit review con la skill de Cloudflare, informe privado fuera del repositorio) confirmó cuatro hallazgos de severidad alta. Cada uno permite cruzar el límite entre empresas o entre roles de la plataforma:

1. **Toma de cuenta previa por invitación.** Una invitación crea la cuenta global con la clave que elige quien invita. Si otra empresa invita después ese mismo correo, la cuenta se une a ella sin que nadie demuestre ser dueño del correo. Quien invitó primero entra a la segunda empresa con su propia clave.
2. **Adivinar claves desde el registro público.** `POST /api/v1/registro` comprueba la clave de una cuenta existente y responde distinto si acierta. No aplica el bloqueo por intentos ni el límite por IP, y alcanza también a los operadores de la plataforma.
3. **Permisos de plataforma en roles de empresa.** Un rol de empresa acepta `PLATAFORMA:ADMIN`. Un operador de menor rango que administra alguna empresa puede asignárselo y obtener todos los poderes de ADMIN de la plataforma.
4. **Soporte que sigue entrando tras ser desactivado.** Desactivar o cambiar el rol de un operador no cierra sus accesos de soporte abiertos. Sus tokens siguen entrando a la base de la empresa hasta 240 minutos, y ningún ADMIN puede cortarlos.

Se corrigen ahora porque todos afectan a otras empresas, que es la propiedad central del SaaS (W1 del modelo de amenazas). Además, la corrección del primero cambia la API de invitación y conviene hacerla antes de que existan clientes que la usen.

## What Changes

- **BREAKING. Invitación con verificación del correo.**
  - Invitar ya no recibe `claveTemporal`. La invitación crea una membresía `PENDIENTE` y envía al correo invitado un enlace de un solo uso, válido 72 horas por defecto.
  - **Cuenta nueva.** Se crea sin clave utilizable, y la persona elige su clave al aceptar.
  - **Cuenta existente.** No se une a la empresa hasta que se acepte desde el enlace. Si su correo nunca se verificó, aceptar exige una clave nueva, cierra todas sus sesiones y marca el correo como verificado.
  - **Sin correo de la plataforma.** Si no hay correo configurado, invitar responde 422 `CORREO_NO_CONFIGURADO`.
  - Activar una membresía `PENDIENTE` sin aceptación no está permitido. El administrador puede reenviar la invitación o cancelarla.
- **Bloqueo y límite por IP en el registro público.**
  - Registrar una empresa con el correo de una cuenta existente sigue exigiendo su clave. Ahora cada fallo cuenta para el mismo bloqueo por intentos del inicio de sesión. Con la cuenta bloqueada, responde 423 `CUENTA_BLOQUEADA` aunque la clave sea correcta.
  - `POST /api/v1/registro` entra al límite por IP. El limitador decide sobre la ruta normalizada, no sobre la URI cruda, así que una ruta codificada con `%xx` ya no lo salta.
  - El contador de intentos fallidos se actualiza de forma atómica.
- **Espacio de permisos reservado de la plataforma.**
  - Un rol de empresa rechaza cualquier permiso del módulo `PLATAFORMA` y cualquier permiso que no esté en el catálogo de módulos.
  - El emisor de tokens y el convertidor de autoridades descartan los permisos `PLATAFORMA*` que lleguen en la lista de permisos de la empresa. Las autoridades de la plataforma salen solo de la cuenta del operador.
  - El catálogo no admite un módulo con código `PLATAFORMA`.
  - Una migración de las bases de empresa elimina esos permisos de los roles existentes.
- **Fin de los accesos de soporte al revocar al operador.**
  - Desactivar un operador o cambiar su rol cierra en la misma transacción todos sus accesos de soporte abiertos y lo deja en el historial de cada empresa.
  - El filtro de cada solicitud también rechaza un token de soporte cuyo operador ya no está activo.
  - La caché del estado del acceso se invalida después del commit.

## Capabilities

### New Capabilities
<!-- Ninguna: el cambio corrige capacidades existentes. -->

### Modified Capabilities
- `plataforma/autenticacion`:
  - la gestión de usuarios de la empresa pasa a invitación con aceptación por enlace al correo, y se añade un requisito de aceptación de invitaciones;
  - la protección contra fuerza bruta cubre el registro público y la ruta normalizada;
  - los roles de empresa no pueden contener permisos de la plataforma ni permisos fuera del catálogo.
- `plataforma/acceso-soporte`: un acceso de soporte termina cuando su operador es desactivado o cambia de rol, y el token deja de servir aunque no haya vencido.

## Impact

- **Código**
  - `auth`:
    - `CuentasApi` (`obtenerOCrear`, `cambiarRol`, `desactivarOperador`, nueva lógica de invitación y aceptación);
    - `UsuariosEmpresaServicio`, `RolesApi.validarPermisos`, `EmisorTokens`;
    - `ConfiguracionSeguridad.convertidor`, `LimitadorSolicitudesIp`, `AutenticacionServicio`;
    - el controlador de usuarios de la empresa y un controlador público nuevo de aceptación.
  - `plataforma`:
    - `CatalogoPlataforma.crearModulo`, `AccesosSoporte` (cierre por operador, estado con operador vigente, invalidación tras el commit);
    - `FiltroContextoEmpresa`, `RegistroEmpresas`;
    - el oyente del evento nuevo de operador revocado;
    - `SedesServicio.alIncorporarMiembro`, que pasa a dispararse al aceptar.
  - `compartido/api`:
    - puerto nuevo de correo saliente de la plataforma, implementado con el remitente que ya usa `notificaciones`;
    - puerto nuevo del catálogo de permisos, implementado por `plataforma`.
- **Base de datos**
  - Migración de control `V1_21`:
    - `auth.usuario.correo_verificado`;
    - `auth.membresia.pendiente`;
    - tabla `auth.invitacion` con el hash del token, la expiración y el uso.
  - Migración de control `V1_22`: `plataforma.acceso_soporte.motivo_cierre`.
  - Migración de empresa `V1_53`: borra de `rol_permiso` los permisos que empiezan con `PLATAFORMA`.
- **API**
  - **BREAKING.** `POST /api/v1/usuarios` ignora `claveTemporal` y responde el usuario con estado `PENDIENTE`.
  - Nuevas:
    - `POST /api/v1/usuarios/{id}/invitacion` (reenviar);
    - `DELETE /api/v1/usuarios/{id}/invitacion` (cancelar);
    - `POST /api/v1/auth/invitaciones/aceptacion` (pública, dentro del límite por IP).
  - `POST /api/v1/registro` puede responder 423 y 429.
- **Configuración**
  - `app.auth.invitaciones.vigencia` (72h);
  - `app.auth.invitaciones.url-aceptacion`, la URL del frontend a la que se añade el token.
  - Sin dependencias Maven nuevas: `spring-boot-starter-mail` ya está en el proyecto.
- **Fuera de alcance**
  - Los demás hallazgos, medios y bajos. Algunos se acercan a este cambio:
    - el operador que conserva la autoridad `PLATAFORMA` hasta 15 minutos (hallazgo 5);
    - la promoción a operador de una cuenta creada por otro (hallazgo 13);
    - la IP real detrás del proxy (hallazgos 14, 17 y 18);
    - la enumeración de cuentas (hallazgos 19 y 20).
  - Las cuentas que ya se unieron a otra empresa por el camino vulnerable no se pueden detectar. La migración las deja sin verificar, así que su próxima invitación a otra empresa exigirá una clave nueva.
- **Hallazgos medios que se corrigen de paso.** Arreglar el hallazgo 2 exige que el limitador y el bloqueo funcionen, así que el cambio también corrige:
  - el limitador que decide sobre la URI cruda (hallazgo 15);
  - el contador de bloqueo sin atomicidad (hallazgos 16 y 31).
