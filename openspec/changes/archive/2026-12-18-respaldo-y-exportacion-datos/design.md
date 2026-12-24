# Design

## Context

- Cada empresa tiene una base `emp_<uuid sin guiones>` en el mismo servidor PostgreSQL. La base de control guarda su nombre en `empresa.nombre_bd`.
  - `EstadoEmpresas` lo resuelve como `ResolutorBaseDatos`, con caché Caffeine que se invalida por evento.
  - `FuentesDatosEmpresa` mantiene un pool Hikari por empresa y lo cierra con `cerrar(empresaId)`.
- Las migraciones de empresa están repartidas en los jars de cada módulo, bajo `classpath:db/empresa` (hoy hasta `V1_48`). `MigradorEmpresas` las aplica con Flyway, y `empresa_esquema` guarda la versión y el estado de cada base.
- `FiltroContextoEmpresa` hace dos controles:
  - bloquea las escrituras de empresas VENCIDA o SUSPENDIDA;
  - responde 503 `EMPRESA_EN_MANTENIMIENTO` cuando el esquema de la empresa falló.

  La tienda web pública y los webhooks no pasan por ese filtro: resuelven la empresa en `DirectorioTiendasServicio` y `DirectorioCanalesServicio`.
- Los archivos de cada empresa viven en `AlmacenArchivosDisco`, bajo `<raíz>/<empresaId>/<carpeta>/<uuid>.<ext>`. La raíz es `app.archivos.dir`.
- El PostgreSQL embebido de las pruebas (zonky 17) no trae `pg_dump` ni `pg_restore`. No se agregan dependencias Maven, y el driver de PostgreSQL ya está en compilación en `compartido`.
- `CifradorAesGcm` cifra valores cortos en memoria. Los respaldos pueden pesar cientos de MB.

## Goals / Non-Goals

**Goals:**
- Respaldo y restauración probados de punta a punta en la suite, con la base embebida.
- Memoria acotada: nada se arma completo en memoria; todo va por flujos.
- Restauración sin riesgo: la base vigente nunca se modifica.
- Un solo mecanismo de lectura de tablas para el respaldo y para la exportación.

**Non-Goals:**
- Respaldo incremental o recuperación a un instante exacto (PITR). Queda en la infraestructura.
- Respaldo de la base de control.
- Almacenamiento externo (S3 o similar). Solo se deja la interfaz.
- Restaurar una sola tabla o un solo registro.

## Decisions

### 1. Respaldo lógico con `COPY` por JDBC, no `pg_dump`
Cada tabla se lee con `COPY (SELECT * FROM <tabla>) TO STDOUT WITH (FORMAT csv, HEADER)` usando `CopyManager` del driver. Todo ocurre en una sola conexión con transacción `REPEATABLE READ READ ONLY`, para que la foto sea consistente. Las tablas salen de `pg_catalog`: esquema `public`, tipo `r`, sin `flyway_schema_history`. Las secuencias se leen con `last_value` e `is_called`.

- *Alternativa*: invocar `pg_dump` como proceso. Es más completo (vistas, funciones), pero depende del binario y de su versión, y no se puede probar con zonky.
- *Por qué basta*: el esquema no se respalda, se recrea con las migraciones. Las migraciones del proyecto son la fuente de la estructura, así que el respaldo solo necesita los datos y la versión.

### 2. Formato del paquete
Es un ZIP (`java.util.zip`) que se escribe por flujo y contiene:
- `manifiesto.json`: empresa, RUC, tipo, versión de migraciones, fecha, tablas con filas y columnas, secuencias, archivos con tamaño, e id de la clave;
- `datos/<tabla>.csv`;
- `archivos/<carpeta>/<archivo>`.

El ZIP pasa por un `CipherOutputStream` AES-256-GCM. La cabecera del archivo, en claro, lleva versión de formato, id de clave e IV de 12 bytes, y el tag GCM va al final. La huella SHA-256 se calcula sobre el archivo cifrado completo mientras se escribe, con un `DigestOutputStream`, y se guarda en `respaldo.huella`.

- *Por qué CSV y no `FORMAT binary`*: el binario de `COPY` depende de los tipos y la versión del servidor. CSV se carga igual en otra versión de PostgreSQL y lo reutiliza la exportación.
- *Clave*: viene de `RESPALDOS_CLAVE_CIFRADO` (32 bytes en Base64) con un id corto derivado de su hash. `RESPALDOS_CLAVES_ANTERIORES` es una lista para descifrar respaldos viejos. Sin clave, los respaldos quedan desactivados: el arranque lo registra y `respaldos-fallidos` lo muestra como causa. En `local` y en pruebas se usa una clave fija de prueba.
- *Verificación*: al terminar se relee el archivo, se recalcula la huella y se descifra hasta el final (el tag GCM valida el contenido). Antes de restaurar se repite la verificación. Si el archivo está alterado, truncado o su huella no coincide, el respaldo pasa a `INVALIDO`; si falta la clave o falla la lectura del disco solo falla la restauración, porque puede corregirse.

### 3. Almacén de respaldos separado de `AlmacenArchivos`
Se crea la interfaz `AlmacenRespaldos` en `compartido`, con `escribir(nombre) → OutputStream`, `leer(nombre) → InputStream`, `eliminar` y `tamaño`. La implementación de disco usa `app.respaldos.directorio`, distinto del directorio de archivos. Las rutas son `<empresaId>/<respaldoId>.resp` y `exportaciones/<empresaId>/<exportacionId>.zip`.

- *Por qué separado*: otra retención, otro tamaño y otro destino (después, S3). Si los respaldos estuvieran dentro de la carpeta de archivos de la empresa, se respaldarían a sí mismos.

### 4. Restauración en base nueva con orden topológico
El proceso de restauración sigue estos pasos:
1. Verifica la huella del respaldo.
2. Toma un respaldo PREVIO_RESTAURACION.
3. Marca la empresa en mantenimiento.
4. Crea la base `<nombre_bd>_r<yyyyMMddHHmm>` (valida contra `NOMBRE_VALIDO`, máximo 63 caracteres).
5. Corre Flyway con `target` igual a la versión del manifiesto.
6. Carga las tablas con `COPY ... FROM STDIN WITH (FORMAT csv, HEADER)`, en orden topológico de claves foráneas (leído de `pg_constraint`). Todo va en una sola transacción, con `SET CONSTRAINTS ALL DEFERRED` para las restricciones diferibles.
7. Ajusta las secuencias con `setval`.
8. Migra la base a la versión actual.
9. Compara los conteos con el manifiesto.
10. Restaura los archivos a una carpeta temporal y la intercambia con la de la empresa; la carpeta vieja se renombra a `<empresaId>.anterior-<restauracionId>`.
11. Actualiza `empresa.nombre_bd`, guarda `nombre_bd_anterior` en la restauración, publica el evento de invalidación del estado y llama a `FuentesDatosEmpresa.cerrar(empresaId)`.
12. Quita el mantenimiento.

- *Alternativa*: desactivar las claves foráneas con `session_replication_role = replica` o `DISABLE TRIGGER ALL`. Exige superusuario, y la aplicación no lo es en producción.
- *Ciclos de claves foráneas* (una tabla que se referencia a sí misma, como las categorías con padre): dentro de una misma tabla, `COPY` valida al final de la sentencia solo si la restricción es diferible. Si no lo es, las filas se cargan ordenadas por su columna padre, con los nulos primero. Al implementar se listan las claves foráneas que se referencian a sí mismas y se prueban. Si aparece un ciclo entre tablas distintas, se falla con un error claro y se documenta. Hoy no hay ninguno, y una prueba de arquitectura lo vigila.
- *Rollback*: ante cualquier error se elimina la base nueva (`DROP DATABASE ... WITH (FORCE)`), se borra la carpeta temporal, se devuelven los archivos si el intercambio de carpetas ya empezó (la carpeta `anterior-<id>` lo marca) y se quita el mantenimiento. Nunca se elimina la base que la empresa tiene registrada en `nombre_bd`; si el cambio de base llegó a confirmarse, no se deshace nada. El mantenimiento se quita recién después de cerrar el pool de la base anterior. `nombre_bd` no se toca hasta el paso 11, que es el único que cambia la empresa y se hace en una transacción de control.

### 5. Mantenimiento como bandera en la empresa, no como estado
Se agrega la columna `empresa.en_mantenimiento` y se expone en `EstadoEmpresas.Vista`. Afecta a tres lugares:
- `FiltroContextoEmpresa` responde 503 `EMPRESA_EN_MANTENIMIENTO` si la bandera o `esquemaFallido` están activos.
- `DirectorioTiendasServicio` y `DirectorioCanalesServicio` responden 503 a lo público.
- Los procesos programados de los módulos recorren `EmpresasActivasServicio`, que excluye a las empresas en mantenimiento, DADA_DE_BAJA y ELIMINADA.

Al arrancar, un `ApplicationRunner` marca FALLIDA toda restauración EN_CURSO y apaga la bandera.

- *Por qué no un estado*: la restauración no cambia la situación comercial. Un estado nuevo obligaría a recordar y devolver el anterior, y rompería los cálculos de suscripción.

### 6. Exportación sobre el mismo lector de tablas
`LectorTablas` (en `compartido`) devuelve el flujo CSV de cada tabla. El respaldo y la exportación difieren en tres cosas:
- **Columnas omitidas**: se usa una lista declarativa de columnas secretas por patrón (`%_cifrado`, `%_hash`, `clave%`, `token%`, `secreto%`, `%_iv`) más una lista explícita por tabla para los casos que el patrón no cubra. Para omitirlas, la consulta es `COPY (SELECT <columnas permitidas> FROM <tabla>)`.
- **Codificación**: se escribe el BOM antes de cada CSV.
- **Contenido extra**: `usuarios.csv` (por la API de `auth`), `diccionario.csv` y `LEEME.txt`.

Una prueba recorre todas las columnas de la base de una empresa sembrada y falla si alguna con nombre sospechoso no está clasificada.

- *Alternativa descartada*: una vista legible curada por entidad. Habría que mantenerla en 15 módulos y se desactualiza en cada cambio. Las tablas ya tienen nombres en español, y el diccionario orienta al lector.
- Fechas y decimales: el CSV de `COPY` ya usa ISO 8601 y punto decimal con `DateStyle=ISO`, que se fija en la sesión.

### 7. Trabajos en segundo plano con tabla de estado
Respaldos, exportaciones, restauraciones y eliminaciones siguen el patrón de `TrabajoAprovisionamiento`: una fila con estado y un `@Scheduled` que toma el siguiente trabajo PENDIENTE con `FOR UPDATE SKIP LOCKED`. Los procesos son:
- **`RespaldosProgramados`**:
  - el nocturno a las 02:00 de Lima encola un respaldo por empresa respaldable sin respaldo del día;
  - un ejecutor cada 30 segundos con un solo hilo, configurable con `app.respaldos.hilos`;
  - la limpieza de retención a las 04:00.
- **`ExportacionesProgramadas`**: un ejecutor cada 30 segundos y la limpieza de vencidas.
- **`BajasProgramadas`**: a las 00:20 hace las bajas automáticas y las eliminaciones definitivas, después del cambio a VENCIDA de las 00:10.

Al arrancar, los trabajos EN_CURSO de respaldo y exportación vuelven a PENDIENTE (o pasan a FALLIDO tras 3 intentos), y las restauraciones EN_CURSO pasan a FALLIDA. Todos dependen de `app.respaldos.programado`, que las pruebas apagan para invocar los servicios directamente.

### 8. Baja y eliminación
- `CicloVidaEmpresas` suma las transiciones `darDeBaja`, `revertirBaja` y `eliminar`. La tabla `baja_empresa` guarda origen (EMPRESA, OPERADOR, AUTOMATICA), motivo, autor, `eliminar_desde`, estado de la eliminación y error.
- **Durante el plazo de retiro**, `FiltroContextoEmpresa` hace dos cosas:
  - permite GET y la lista blanca `POST /api/v1/exportaciones-datos` para empresas VENCIDA, SUSPENDIDA y DADA_DE_BAJA;
  - responde 403 `EMPRESA_DADA_DE_BAJA` a las demás escrituras.

  `auth` sigue dejando iniciar sesión mientras la empresa no esté ELIMINADA.
- **La eliminación es idempotente y por pasos**, que se registran:
  1. cerrar el pool;
  2. `DROP DATABASE ... WITH (FORCE)` de la base y de las anteriores de restauraciones;
  3. borrar la carpeta de archivos, los respaldos y las exportaciones;
  4. `auth.quitarEmpresa(empresaId)` para las membresías, roles y tokens de esa empresa;
  5. vaciar correo y teléfono y borrar las notas.

  Si un paso falla, se reintenta la noche siguiente. Solo el último paso marca ELIMINADA.
- **RUC reutilizable**: el índice único de `empresa.ruc` se reemplaza por un índice único parcial `WHERE estado <> 'ELIMINADA'`.
- **Aviso de baja próxima**: es una fuente nueva de vencimientos (`BAJA_EMPRESA`) en `notificaciones`, alimentada por la plataforma igual que `SUSCRIPCION`, con 30 días de anticipación por defecto.

### 9. API y permisos
- Las rutas siguen la convención (`rutas-api`):
  - colecciones `respaldos`, `restauraciones` y `exportaciones-datos`;
  - operaciones de negocio en singular: `/restauracion`, `/baja` y `/baja/reversion`;
  - un recurso calculado: `respaldos-fallidos`.
- Los roles de operador se declaran en `RolesOperador`.
- `CONFIGURACION:EXPORTAR_DATOS` se siembra en la migración de control y entra al rol Administrador por la regla existente de "todos los permisos de los módulos contratados".

## Risks / Trade-offs

- [Respaldos grandes alargan la noche] → Un hilo por defecto, configurable; las métricas de duración y tamaño se guardan por respaldo. `REPEATABLE READ` no bloquea escrituras.
- [Una transacción larga de lectura retiene versiones viejas (vacuum)] → Respaldos por empresa, cortos; se registra si un respaldo pasa de 30 minutos.
- [Perder la clave hace inútiles todos los respaldos] → La clave vive fuera de la aplicación, con soporte de claves anteriores. El README documenta guardarla en el gestor de secretos y la rotación.
- [Respaldo en el mismo disco que la base] → No protege ante la pérdida del servidor. Queda la interfaz `AlmacenRespaldos` para un destino externo, y el README recomienda montar `app.respaldos.directorio` en otro volumen.
- [Una columna secreta nueva se filtra en la exportación] → Prueba que falla ante columnas sin clasificar con nombres sospechosos, y el patrón por nombre.
- [Cambio de `nombre_bd` con conexiones en vuelo] → La empresa está en mantenimiento antes del cambio, el pool se cierra y la caché de estado se invalida por evento.
- [Eliminación definitiva por error] → Exige un plazo de retiro de al menos 7 días, un aviso previo de 30 días, la reversión por ADMIN dentro del plazo y la confirmación del RUC cuando la pide la empresa.
- [Archivos grandes en la exportación] → Se escriben por flujo al ZIP; el límite de tamaño lo da el disco.

## Migration Plan

1. Migración de control `V1_19__respaldos.sql`:
   - tablas `respaldo`, `restauracion`, `exportacion_datos`, `exportacion_descarga` y `baja_empresa`;
   - columna `empresa.en_mantenimiento`;
   - estados nuevos en el `CHECK` de `empresa.estado`;
   - índice parcial del RUC;
   - parámetros globales y el permiso nuevo.
2. Configurar `RESPALDOS_CLAVE_CIFRADO` y `app.respaldos.directorio` antes de desplegar. Sin clave, la aplicación arranca, pero no respalda y lo informa.
3. El primer nocturno respalda a todas las empresas; se puede adelantar con respaldos manuales.
4. **Rollback**: desplegar la versión anterior deja las tablas nuevas sin uso. Las empresas DADA_DE_BAJA tendrían un estado que el código anterior no conoce, así que antes de revertir se revierten sus bajas.
