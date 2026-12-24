# Proposal

## Why

El registro público de empresas solo tiene un tope diario **global** (`REGISTROS_PUBLICOS_POR_DIA`, 50 por defecto). Una sola fuente que resuelva el captcha 50 veces desde pocas IP agota el cupo y deja sin registro a las tiendas legítimas durante 24 horas, cada día (issue #5).

## What Changes

- Nuevo parámetro global protegido `REGISTROS_PUBLICOS_POR_FUENTE_DIA` (ENTERO, por defecto 3, entre 1 y 50): máximo de registros públicos en 24 horas desde una misma IP y para un mismo correo de administrador.
- La IP cuenta por su clave de límite: la IPv4 completa o el prefijo /64 de una IPv6 (`DireccionIp.clave`), tomada después de resolver los proxies confiables.
- El correo cuenta sin distinguir mayúsculas ni espacios al inicio o al final.
- El tope por fuente se comprueba **antes** del tope global y bajo el mismo bloqueo, así que los registros en paralelo tampoco lo superan. Al alcanzarlo, responde 429 `DEMASIADOS_REGISTROS` con `Retry-After`, igual que el tope global, y no crea nada.
- La empresa guarda solo la huella SHA-256 de la IP y del correo de su registro público. Las huellas de más de 24 horas se borran en cada registro público: solo sirven para el tope.
- Las empresas que registra un operador no cuentan ni se limitan, como hoy.

Fuera de alcance: avisar a los operadores cuando se alcanza un tope. El issue lo deja como opcional, y la plataforma no tiene hoy un canal de avisos para operadores.

## Capabilities

### New Capabilities

### Modified Capabilities
- `plataforma/aprovisionamiento-empresas`: se agrega el tope diario por fuente del registro público, que se aplica antes del tope global.

## Impact

- `plataforma/empresas/RegistroEmpresas.registrarPublico` recibe la IP del cliente; `RegistroController` se la pasa.
- `plataforma/control/Empresa` y `Repositorios.EmpresaRepositorio`: dos columnas y dos consultas nuevas.
- Migración de control `V1_28__registro_por_fuente.sql`: columnas `huella_ip_registro` y `huella_correo_registro`, sus índices parciales y el parámetro.
- Pruebas: `RegistroProtegidoTest` y el ajuste de topes de `PruebaIntegracion`, porque todas las pruebas registran desde la misma IP.
- `backend/README.md`, sección del registro público.
