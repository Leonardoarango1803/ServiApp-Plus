# Tasks

## 1. Estructura del proyecto y build

- [x] 1.1 Crear `backend/` con POM padre (Java 21, Spring Boot 3.x) y módulos `compartido`, `auth`, `plataforma`, `tienda/{catalogo,almacenes,inventario,ventas,personal}` y `app`; verificar que `mvn -q verify` compila y genera un único jar ejecutable
- [x] 1.2 Agregar dependencias base (Web, Validation, Data JPA, Security, Flyway, PostgreSQL, springdoc, Spring Modulith, Caffeine, Bucket4j, PostgreSQL embebido para pruebas) y verificar que la app arranca contra un PostgreSQL local configurado por variables de entorno
- [x] 1.3 Crear `docker-compose.yml` opcional y `README` de desarrollo con los pasos de arranque; verificar siguiendo el README desde cero
- [x] 1.4 Agregar prueba de arquitectura de Spring Modulith que falle si un módulo accede a paquetes internos de otro; verificar que pasa

## 2. Base común y base de control

- [x] 2.1 Implementar en `compartido` el manejo de errores RFC 7807, la auditoría de entidades y el contexto de petición (usuario y empresa actuales); verificar con pruebas unitarias del formato de error
- [x] 2.2 Crear migraciones `db/control` con esquemas `auth` y `plataforma` (empresas, planes, módulos, contrataciones, parámetros globales, cola de aprovisionamiento, versión de esquema por empresa) y semillas de módulos, plan de prueba y rubros; verificar con prueba sobre PostgreSQL embebido que la base de control migra limpia

## 3. Multi-tenancy por base de datos

- [x] 3.1 Implementar el resolvedor de empresa actual y el proveedor de conexiones por empresa con pools perezosos, desalojo por inactividad y límite global; verificar con prueba que dos empresas usan bases distintas
- [x] 3.2 Implementar el migrador de bases de empresa (`db/empresa`) con concurrencia limitada, registro de versión y marcado de empresas con migración fallida; verificar con prueba donde una empresa falla y otra migra
- [x] 3.3 Prueba de aislamiento: un usuario de la empresa A no puede leer ni escribir un recurso de la empresa B por identificador (escenario "Intento de acceso cruzado")

## 4. Autenticación

- [x] 4.1 Implementar registro de credenciales con hash adaptativo, inicio de sesión y respuesta con empresas del usuario; verificar escenarios "Credenciales válidas" e "inválidas"
- [x] 4.2 Implementar emisión de JWT RS256 con claim de empresa, selección de empresa y validación del token en el resto de módulos; verificar escenarios de selección de empresa
- [x] 4.3 Implementar tokens de renovación rotativos con detección de reutilización y cierre de sesión; verificar escenarios de renovación
- [x] 4.4 Implementar bloqueo por intentos fallidos y rate limiting por IP en `/api/v1/auth/**`; verificar escenario "Bloqueo temporal"
- [x] 4.5 Implementar roles y permisos `MODULO:ACCION` en la base de empresa, gestión de usuarios de la empresa (invitar, desactivar, cambiar rol) y verificación de permiso por operación; verificar escenarios "Permiso faltante" y "Usuario desactivado"
- [x] 4.6 Documentar los endpoints de autenticación en OpenAPI y verificar que aparecen en `/swagger-ui`

## 5. Planes y módulos

- [x] 5.1 Implementar API de plataforma para catálogo de módulos (con dependencias) y planes (con módulos y límites); verificar escenarios de alta de módulo y plan
- [x] 5.2 Implementar contratación de módulos por empresa con vigencia, origen y validación de dependencias; verificar escenarios "Módulo adicional" y "Dependencias incluidas"
- [x] 5.3 Implementar la tabla `modulo_empresa`, sincronización por evento y reconciliación; verificar escenarios de sincronización al contratar y retirar
- [x] 5.4 Implementar `@RequiereModulo` con interceptor y caché invalidable que evalúe el acceso efectivo; verificar escenarios "Módulo inactivo", "Contratación vencida" y "Activar módulo no contratado"
- [x] 5.5 Implementar activación/desactivación por el administrador de la empresa, menú de módulos disponibles y control de límites del plan; verificar escenarios "Menú filtrado" y "Límite de usuarios alcanzado"

## 6. Aprovisionamiento de empresas

- [x] 6.1 Implementar registro de empresa con validación de RUC 10/20 y unicidad, asignación del plan de prueba y encolado; verificar escenarios de registro y "Asignación de prueba"
- [x] 6.2 Implementar el worker de aprovisionamiento con prioridad (`SKIP LOCKED`) y pasos idempotentes (crear base, migrar, semillas, módulos, administrador); verificar escenarios "Aprovisionamiento exitoso", "Falla" con reintento y "Prioridad de plan pagado"
- [x] 6.3 Implementar consulta de estado y ciclo de vida (vencimiento programado, suspensión, reactivación, modo solo lectura); verificar escenarios "Vencimiento de prueba" y "Reactivación"

## 7. Parámetros

- [x] 7.1 Implementar parámetros de valor único con validación de tipo, niveles global/empresa/sede, protección y resolución jerárquica con caché; verificar escenarios de herencia y "Intento de sobrescribir UIT"
- [x] 7.2 Implementar listas de valores con ítems globales y propios, desactivación y bloqueo de eliminación en uso; verificar escenarios "Medio de pago propio" y "Elemento en uso"
- [x] 7.3 Implementar historial de cambios y semillas por rubro integradas al aprovisionamiento; verificar escenarios "Consulta de historial" y "Rubro ferretería"

## 8. Catálogo de productos

- [x] 8.1 Implementar CRUD de productos con código único, desactivación y advertencia de margen negativo, protegido por módulo INVENTARIO; verificar escenarios del spec `tienda/catalogo-productos`
- [x] 8.2 Implementar códigos de barras múltiples, categorías jerárquicas, presentaciones con factor de conversión y búsqueda paginada; verificar escenarios de búsqueda, categoría y presentación

## 9. Almacenes y ubicaciones

- [x] 9.1 Implementar CRUD de almacenes con regla de una TIENDA activa por sede; verificar escenarios de almacenes
- [x] 9.2 Implementar niveles de ubicación configurables y ubicaciones jerárquicas con coordenadas y dimensiones opcionales; verificar escenarios de jerarquía y ubicaciones
- [x] 9.3 Implementar consultas de stock por producto/almacén/ubicación, localización fuera de tienda y productos bajo mínimo; verificar escenarios "Producto agotado en tienda" y "Producto bajo mínimo"

## 10. Movimientos de inventario

- [x] 10.1 Implementar ingresos, salidas y ajustes con actualización transaccional de stock, regla de stock negativo y costo promedio; verificar escenarios correspondientes
- [x] 10.2 Implementar transferencias atómicas entre almacenes/ubicaciones; verificar escenario "Reposición de tienda" y una prueba de concurrencia sin saldos inconsistentes
- [x] 10.3 Implementar kárdex append-only con reversión por movimiento inverso; verificar escenario "Reversión de ingreso"
- [x] 10.4 Implementar ingreso masivo por lista y CSV con validación por línea e `Idempotency-Key`; verificar escenarios "Archivo con errores" y "Reenvío del mismo lote"

## 11. Ventas

- [x] 11.1 Implementar configuración del modo de ventas por empresa/sede y su validación; verificar escenario "Modo solo reporte diario"
- [x] 11.2 Implementar reporte diario por medio de pago con cuadre, unicidad por sede/fecha y corrección con historial; verificar escenarios del reporte diario
- [x] 11.3 Implementar registro básico de clientes y ventas detalladas con correlativo por sede, pagos mixtos, a cuenta con cliente obligatorio y descuento de stock; verificar escenarios de venta detallada y ventas a cuenta
- [x] 11.4 Implementar anulación con devolución de stock y resumen de ventas sin doble conteo en modo AMBOS; verificar escenarios "Anulación" y "Resumen en modo AMBOS"

## 12. Personal

- [x] 12.1 Implementar empleados con cese, vínculo opcional a usuario y desactivación de acceso al cesar; verificar escenarios del spec `tienda/personal`
- [x] 12.2 Implementar puestos con historial de remuneración y turnos (incluye cruce de medianoche); verificar escenarios "Cambio de remuneración" y "Turno nocturno"
- [x] 12.3 Implementar asignación de horarios por fecha y patrón semanal con control de superposición y consultas por empleado/sede; verificar escenarios de horarios

## 13. Integración final

- [x] 13.1 Prueba de extremo a extremo con PostgreSQL embebido: registrar dos empresas, aprovisionarlas, iniciar sesión, crear producto, ingresar stock, vender y verificar aislamiento y acceso por módulo
- [x] 13.2 Verificar que la documentación OpenAPI cubre todas las rutas y que `openspec validate fundacion-saas-nucleo-tienda --strict` sigue sin errores

## Workflow follow-up

- Archivar el cambio cuando la implementación esté revisada.
- Crear los cambios de la hoja de ruta (planilla, finanzas, notificaciones, compras, precios/promociones, simuladores, reportes, visor 3D, tienda web/WhatsApp, CRM, portal de implementación).
