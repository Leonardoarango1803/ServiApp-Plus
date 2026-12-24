# Proposal

## Why

Cada empresa tiene su propia base de datos, pero hoy nada la respalda. Si un error, un borrado o una migración fallida daña la base de una empresa, no hay cómo volver atrás. La empresa tampoco puede llevarse sus datos, y cuando una empresa se va, su base y sus archivos quedan para siempre. Para vender el SaaS con confianza y cumplir la Ley de Protección de Datos Personales (Ley 29733) hacen falta tres cosas: respaldos propios por empresa que se puedan restaurar, una exportación completa que la empresa pueda descargar, y un cierre ordenado con plazo y borrado definitivo.

## What Changes

- **Respaldos por empresa.** Un proceso nocturno respalda la base de cada empresa ACTIVA, VENCIDA o SUSPENDIDA. Lo hace desde la propia aplicación, copiando cada tabla por JDBC con `COPY` dentro de una sola transacción de lectura consistente. El paquete incluye la versión de migraciones, los valores de las secuencias y los archivos de la empresa (fotos, logos, adjuntos). Se guarda cifrado con AES-GCM, con su huella SHA-256, y se verifica al terminar. Los respaldos automáticos se conservan según un parámetro global (`RESPALDOS_RETENCION_DIAS`, 14 por defecto). Un operador `ADMIN` o `SOPORTE` puede pedir un respaldo manual, que no vence solo y que un `ADMIN` puede eliminar. Los respaldos fallidos se ven en la ficha de la empresa y en un listado de fallos de la plataforma.
- **Restauración.** Solo un operador `ADMIN` restaura, y debe indicar un motivo. Antes de empezar, el sistema toma un respaldo del estado actual. La empresa queda en mantenimiento mientras dura la restauración: sus rutas responden 503 `EMPRESA_EN_MANTENIMIENTO`. El respaldo se carga en una base nueva, migrada a la versión del respaldo y luego a la actual. Se verifican los conteos de filas y recién entonces la empresa pasa a la base nueva. La base anterior se conserva `RESTAURACION_RETENCION_DIAS` días (7 por defecto) y después se elimina. Si algo falla, la empresa sigue en su base original.
- **Exportación de datos de la empresa.** Un usuario con el nuevo permiso `CONFIGURACION:EXPORTAR_DATOS` pide la exportación. El sistema genera en segundo plano un ZIP con:
  - un CSV por tabla de negocio, en UTF-8 con BOM para que Excel lo abra bien;
  - los usuarios de la empresa con sus roles;
  - sus archivos;
  - un `LEEME.txt` y un `diccionario.csv`.

  El ZIP nunca incluye credenciales, claves, tokens ni hashes. Se puede exportar también con la empresa VENCIDA, SUSPENDIDA o DADA_DE_BAJA dentro del plazo de retiro. Solo puede haber una exportación en curso por empresa, y el archivo se puede descargar durante 7 días.
- **Baja de la empresa.** El estado nuevo `DADA_DE_BAJA` se alcanza de tres formas:
  - el administrador de la empresa la pide, confirmando el RUC;
  - un operador `ADMIN` la registra con motivo;
  - el proceso nocturno la aplica a una empresa que lleva `DIAS_VENCIDA_PARA_BAJA` días VENCIDA (180 por defecto; 0 desactiva la baja automática).

  La empresa recibe un aviso 30 y 7 días antes de la baja automática. Durante `DIAS_RETIRO_DATOS` días (30 por defecto) la empresa puede entrar solo para consultar y exportar, y un `ADMIN` puede revertir la baja. Al terminar el plazo se eliminan la base, los archivos, los respaldos y las exportaciones. La empresa queda `ELIMINADA` con un registro mínimo: RUC, razón social, fechas, motivo e historial. Los pagos de suscripción se conservan por obligación contable.
- **BREAKING — ciclo de vida.** La empresa suma los estados `DADA_DE_BAJA` y `ELIMINADA`. Una empresa en esos estados no puede registrar pagos ni cambiar de plan.

## Capabilities

### New Capabilities
- `plataforma/respaldos-empresas`: respaldo automático y manual de la base y los archivos de cada empresa, con consistencia, cifrado, integridad, retención, listado y fallos.
- `plataforma/restauracion-empresas`: restauración de un respaldo por un operador ADMIN en una base nueva, con mantenimiento, verificación, cambio de base, conservación de la base anterior y vuelta atrás ante fallos.
- `plataforma/exportacion-datos`: exportación completa de los datos de la empresa en un ZIP de CSV, pedida por la propia empresa, en segundo plano, sin secretos y con vigencia de descarga.
- `plataforma/baja-empresas`: baja pedida por la empresa, registrada por un operador o automática por vencimiento prolongado, con plazo de retiro de datos, reversión y eliminación definitiva.

### Modified Capabilities
- `plataforma/aprovisionamiento-empresas`: el ciclo de vida suma `DADA_DE_BAJA` y `ELIMINADA` y deja la empresa en mantenimiento durante una restauración; el RUC de una empresa ELIMINADA puede registrarse de nuevo.
- `plataforma/operadores`: el rol `SOPORTE` puede ver respaldos y pedir respaldos manuales. Restaurar, eliminar respaldos, registrar y revertir bajas quedan reservados a `ADMIN`.

## Impact

- **Base de control**: migración `V1_19` en `plataforma` con:
  - tablas `respaldo`, `restauracion`, `exportacion_datos` y `baja_empresa`;
  - estados nuevos de `empresa`;
  - parámetros globales `RESPALDOS_RETENCION_DIAS`, `RESTAURACION_RETENCION_DIAS`, `DIAS_RETIRO_DATOS` y `DIAS_VENCIDA_PARA_BAJA`;
  - permiso `CONFIGURACION:EXPORTAR_DATOS`.
- **Bases de empresa**: sin migraciones. El respaldo y la exportación leen el catálogo de PostgreSQL.
- **Código**:
  - `compartido`: copia por `COPY` con el `CopyManager` del driver de PostgreSQL, cifrado por flujo con AES-GCM, `AdministradorBasesDatos` (renombrar y eliminar bases) y `AlmacenArchivos` (listar y eliminar la carpeta de una empresa).
  - `plataforma`: servicios y procesos programados de respaldos, restauración, exportación y baja; `FiltroContextoEmpresa` (mantenimiento, rutas permitidas a empresas VENCIDA/SUSPENDIDA/DADA_DE_BAJA); `CicloVidaEmpresas`; controladores.
  - `auth`: inicio de sesión de usuarios de empresas DADA_DE_BAJA dentro del plazo y quitar a los usuarios de una empresa eliminada.
  - `tienda/notificaciones`: aviso de baja próxima.
- **API**:
  - `/api/v1/plataforma/empresas/{empresaId}/respaldos`, `/respaldos/{respaldoId}/restauracion`, `/restauraciones`, `/baja`, `/baja/reversion` y `/api/v1/plataforma/respaldos-fallidos`;
  - para la empresa, `/api/v1/exportaciones-datos` y `/api/v1/baja`.
- **Configuración**: `RESPALDOS_CLAVE_CIFRADO` (obligatoria cuando los respaldos están activos), `RESPALDOS_CLAVES_ANTERIORES` y `app.respaldos.directorio`.
- **Fuera de alcance**:
  - el respaldo de la base de control, que queda en la infraestructura;
  - el envío de respaldos a almacenamiento externo (S3 o similar), que el diseño deja preparado tras una interfaz;
  - la entrega del respaldo técnico a la empresa.
- Sin dependencias Maven nuevas.
