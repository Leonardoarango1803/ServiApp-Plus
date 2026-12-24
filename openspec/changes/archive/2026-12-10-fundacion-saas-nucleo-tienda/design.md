# Design

## Context

Proyecto nuevo: no hay código. Ver proposal.md (Why) para la motivación. Restricciones decididas con el equipo:

- Backend **Spring Boot + PostgreSQL**, expuesto como servicio web REST.
- **Una base de datos por empresa**, creada automáticamente al registrarla.
- **Autenticación en subcarpeta propia** dentro del mismo build y despliegue, preparada para extraerse como servicio.
- **Acceso a módulos híbrido**: la base de control valida y la base de cada empresa guarda el estado ACTIVO de sus módulos.
- Visión a futuro: separar componentes en servicios consumidos por API sin reescribir el dominio.

## Goals / Non-Goals

**Goals:**
- Un único desplegable con límites internos estrictos entre módulos, para poder extraer `auth` y otros componentes más adelante.
- Aprovisionar una empresa nueva sin pasos manuales y migrar todas las bases de empresa de forma controlada.
- Una sola regla de acceso a módulos aplicada en todas las rutas.
- Parámetros y listas reutilizables en un único mecanismo.

**Non-Goals:**
- Frontend, aplicación móvil o visor 3D.
- Alta disponibilidad multirregión, sharding de bases por servidor o facturación de suscripciones con pasarela de pago.
- Portal de implementación / backoffice gráfico de planes (se opera vía API de plataforma por ahora).

## Decisions

### D1. Monolito modular con Maven multi-módulo
Estructura:
```
backend/
  pom.xml                      (padre, Java 21, Spring Boot 3.x)
  compartido/                  (tipos comunes, errores, auditoría, contexto de empresa)
  auth/                        (identidad, tokens, usuarios, roles/permisos)
  plataforma/                  (empresas, aprovisionamiento, planes/módulos, parámetros)
  tienda/
    catalogo/  almacenes/  inventario/  ventas/  personal/
  app/                         (arranque Spring Boot; ensambla todos los módulos)
```
Cada módulo expone una API pública (interfaces de servicio + eventos) y oculta sus repositorios; Spring Modulith verifica en pruebas que no haya dependencias prohibidas ni acceso a paquetes internos. Comunicación entre módulos por llamadas a la API pública o eventos de aplicación.
*Alternativas*: microservicios desde el día uno (demasiado costo operativo para la etapa actual); un solo módulo Maven con paquetes (no impide el acoplamiento accidental).

### D2. Base de control + base por empresa
- **Base de control** (`plataforma_control`): esquemas `auth` (usuarios, credenciales, membresías usuario↔empresa, tokens de renovación), `plataforma` (empresas, planes, módulos, contrataciones, parámetros globales, cola de aprovisionamiento, versión de esquema por empresa).
- **Base por empresa** (`emp_<uuid corto>`): datos de negocio, roles y permisos, registro de módulos con estado, parámetros propios, auditoría.
- Hibernate multi-tenancy por **DATABASE**: `CurrentTenantIdentifierResolver` lee la empresa del contexto de la petición (poblado desde el claim `emp` del JWT) y `MultiTenantConnectionProvider` entrega un `DataSource` por empresa. Las entidades de control usan un `DataSource` aparte, no multi-tenant.
- Pools Hikari por empresa creados de forma perezosa, tamaño pequeño (máx. 5) y desalojados tras inactividad (caché Caffeine con expiración); límite global de pools abiertos.
*Alternativas*: esquema por empresa en una sola base (menos aislamiento y respaldo individual más difícil, contradice el requisito); columna `empresa_id` compartida (riesgo de fugas entre empresas).

### D3. Migraciones con Flyway en dos ubicaciones
`db/control` para la base de control y `db/empresa` para las bases de empresa. Al arrancar, se migra la base de control y luego cada empresa ACTIVA en lotes con concurrencia limitada; la versión aplicada se registra en `plataforma.empresa_esquema`. Una empresa cuya migración falla queda marcada y no recibe tráfico hasta corregirse, sin bloquear al resto. El aprovisionamiento reutiliza el mismo migrador.

### D4. Aprovisionamiento asíncrono con cola en base de datos
Tabla `plataforma.trabajo_aprovisionamiento` con prioridad y estado; un worker programado toma trabajos con `SELECT ... FOR UPDATE SKIP LOCKED` ordenando por prioridad y fecha. Pasos idempotentes: crear base si no existe → migrar → semillas del rubro (scripts/JSON versionados por rubro) → sincronizar módulos del plan → crear rol administrador y membresía → marcar ACTIVA. El usuario de base de datos de la aplicación tiene `CREATEDB` pero no es superusuario.
*Alternativa*: broker de mensajes (RabbitMQ/Kafka) — innecesario con el volumen actual; la tabla-cola se migra después sin cambiar el contrato.

### D5. Acceso a módulos híbrido
- Control es la **fuente de verdad** de lo contratado (`plataforma.empresa_modulo` con vigencia y origen).
- Cada base de empresa tiene `modulo_empresa(codigo, estado ACTIVO/INACTIVO, contratado, actualizado_en)`, que el administrador de la empresa puede alternar solo si `contratado = true`.
- Al cambiar una contratación se publica un evento que sincroniza la tabla de la empresa (y se reconcilia también en cada arranque/migración).
- **Acceso efectivo** = empresa ACTIVA ∧ contratado y vigente en control ∧ ACTIVO en empresa. Se evalúa con la anotación `@RequiereModulo("VENTAS")` en controladores mediante un interceptor; el resultado se cachea por empresa (Caffeine, TTL corto + invalidación por evento). Un ACTIVO sin contratación en control se ignora y se registra como inconsistencia.
- Esto integra ambas visiones del debate: los operadores controlan qué se vende desde control y cada empresa decide qué ve y usa dentro de eso.

### D6. Autenticación como módulo extraíble
JWT firmado (RS256) con claims `sub`, `emp`, `roles`, expiración ~15 min; tokens de renovación opacos, rotativos, guardados con hash. El resto del backend solo depende de la interfaz `compartido` de "usuario actual" y valida JWT con la clave pública, igual que lo haría contra un servicio externo. Contraseñas con BCrypt/Argon2. Bloqueo por intentos en `auth` y rate limiting por IP (Bucket4j) en `/auth/**`. Los permisos `MODULO:ACCION` viven en la base de empresa y se resuelven al emitir el token.

### D7. Parámetros: valores únicos + listas de valores
- `parametro(codigo, tipo_dato, valor, nivel, sede_id, protegido, descripcion)` con niveles GLOBAL (en control), EMPRESA y SEDE (en la base de empresa). Resolución SEDE → EMPRESA → GLOBAL con caché por empresa.
- Listas: `lista_valor(codigo)` y `lista_valor_item(lista, codigo, nombre, orden, activo, atributos JSONB, origen GLOBAL/EMPRESA)`. Los ítems globales se copian a la empresa en el aprovisionamiento y se actualizan por migración; la empresa agrega los suyos o desactiva los globales.
- Regla de diseño: tabla genérica solo para catálogos simples sin comportamiento (medios de pago, unidades, tipos de documento); entidades con reglas propias (productos, almacenes, puestos) tienen tablas dedicadas.
*Alternativa*: una tabla por cada catálogo (más código CRUD repetido) o todo en JSON (sin integridad referencial).

### D8. Inventario consistente
Saldos en `stock(producto, almacen, ubicacion)` actualizados en la misma transacción que el movimiento con bloqueo pesimista de la fila; kárdex append-only; reversión por movimiento inverso. Cantidades en `NUMERIC(14,3)`, montos en `NUMERIC(14,2)`. Correlativos de venta con tabla de secuencias por sede bloqueada en la transacción. Ingresos masivos y ventas aceptan cabecera `Idempotency-Key`.

### D9. Convenciones transversales
Rutas `/api/v1/...`; errores RFC 7807; auditoría (`creado_por`, `creado_en`, `modificado_por`, `modificado_en`) en todas las tablas de empresa; borrado lógico para maestros; OpenAPI con springdoc; zona horaria America/Lima; pruebas de integración con PostgreSQL embebido (zonky embedded-postgres: binario real de PostgreSQL descargado como dependencia Maven, sin Docker), creando varias bases de empresa reales. *Alternativas*: Testcontainers (requiere Docker, no disponible en el entorno de desarrollo); Supabase vía pooler (un proyecto expone una sola base `postgres` y el pooler no enruta a bases adicionales, incompatible con D2).

## Risks / Trade-offs

- [Muchas empresas → muchas conexiones] → pools perezosos pequeños con desalojo, límite global; a futuro PgBouncer o repartir bases en varios servidores.
- [Migración falla en una empresa] → migración por empresa aislada, empresa marcada fuera de servicio y alerta; las demás siguen operando.
- [Tiempo de arranque con cientos de bases] → migración de empresas en segundo plano con concurrencia limitada; la app atiende a las empresas ya migradas.
- [Desincronización control ↔ tabla de módulos de empresa] → control siempre manda en la evaluación; reconciliación periódica y en arranque.
- [Costo de una base por empresa en pruebas gratuitas] → limpieza programada de pruebas vencidas sin conversión tras un periodo de gracia (a definir en un cambio posterior, conservando respaldo).
- [JWT con permisos desactualizados] → vida corta del token y revalidación de módulo en cada petición contra caché invalidable.

## Migration Plan

Proyecto nuevo, sin datos previos. Despliegue: crear base de control y usuario con `CREATEDB`, configurar claves JWT y arrancar; las semillas de control (módulos, plan de prueba, parámetros globales, rubros) se cargan por migración. Rollback: revertir la versión del jar; las migraciones se escriben compatibles hacia atrás (expandir/contraer).

## Open Questions

- Duración exacta del plan de prueba y periodo de gracia antes de suspender (se parametriza; no cambia el diseño).
- Si los planes se configurarán desde el portal de implementación o desde un backoffice separado: este cambio solo expone la API de plataforma, que cualquiera de los dos podrá consumir.
- Lista inicial de rubros y sus semillas (unidades, categorías) — se cargan como datos versionados.
