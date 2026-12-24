# Design

## Context

- **Datos de la empresa.** La plataforma guarda el plan y el vencimiento en `plataforma.empresa` (`plan_id`, `vence_en`). No hay tabla de suscripción. Las contrataciones de módulos viven en `plataforma.empresa_modulo` (origen `PLAN` o manual) y los límites se leen del plan actual en `LimitesPlan`, que hoy controla `USUARIOS`, `ALMACENES` y `PRODUCTOS`.
- **Ciclo de vida.** `CicloVidaEmpresas.vencer()` corre a las 00:10 (hora de Lima) y pasa a `VENCIDA` toda empresa `ACTIVA` con `vence_en < hoy`. Solo la prueba tiene `vence_en`: `asignarPlan` deja nulo el vencimiento de un plan pagado y reactiva una empresa vencida o suspendida.
- **Filtro de empresa.** `FiltroContextoEmpresa` toma la empresa del token y bloquea las escrituras de las empresas `VENCIDA` y `SUSPENDIDA`. No vuelve a comprobar la membresía en cada solicitud: la membresía se valida al emitir el token.
- **Operadores.** Un operador es un `auth.usuario` con `operador = true`. El claim `plataforma` se convierte en la autoridad `PLATAFORMA`, que protege `/api/v1/plataforma/**`. Hay una sola cuenta de operador y la crea `crearOperador` desde variables de entorno.
- **Bandeja de avisos.** `tienda/notificaciones` arma la bandeja con los beans `FuenteVencimientos`, de cualquier módulo. Cada fuente tiene sus días de anticipación por defecto en `ConfiguracionAvisos.FUENTES`, y la empresa los puede cambiar con `AVISOS_ANTICIPACION`.
- **Contexto de la empresa.** `ContextoEmpresa.ejecutarComo(empresa, …)` permite consultar la base de una empresa desde el código de plataforma, como ya lo hacen `DestinatariosEmpresa` y el recálculo de saldos.

## Goals / Non-Goals

**Goals:**
- Una API de operador completa para buscar, cobrar, renovar, suspender, implementar y dar soporte a las empresas.
- Que las condiciones de cada empresa (plan, precio, módulos y límites) sean las de su período vigente, para que editar un plan no cambie a nadie a mitad de período.
- Que cada acción sobre una empresa quede registrada.

**Non-Goals:**
- El portal gráfico del backoffice.
- Cobro en línea (pasarela, débito automático) y comprobantes electrónicos de la suscripción: los pagos se registran a mano.
- Prorrateo al cambiar de plan a mitad de período: el cambio sin pago no cobra diferencia.
- Doble factor para operadores e impersonación de un usuario concreto de la empresa.
- Métricas del negocio (ingresos recurrentes, cancelaciones): se podrán armar después con los pagos y el historial.

## Decisions

### D1. Suscripción en períodos con condiciones copiadas

Tablas nuevas en el esquema `plataforma`:

- `periodo_suscripcion(id, empresa_id, plan_id, ciclo, precio, condiciones JSONB, desde, hasta, origen, pago_id, anulado)`.
  - `origen` puede ser `PRUEBA`, `EXTENSION`, `PAGO`, `ASIGNACION` o `MIGRACION`.
  - `condiciones` tiene la forma `{"modulos": [...], "limites": {"USUARIOS": 3, ...}}` y se copia del plan al crear el período.
- `suscripcion(empresa_id PK, periodo_id, plan_id, ciclo, precio, condiciones, inicio, fin)`. Es la foto del período vigente, que leen `LimitesPlan` y la ficha.

La regla es una sola. El **período vigente** es el último período no anulado con `desde ≤ hoy`, o el último de todos si ninguno empezó. Su `fin` es el mayor `hasta` de los períodos no anulados.

`Suscripciones.aplicar(empresaId)` recalcula todo lo que depende del período vigente:

- `suscripcion`;
- `empresa.plan_id` y `empresa.vence_en = fin`;
- los `empresa_modulo` de origen `PLAN`, con la misma lógica que hoy usa `asignarPlan`, y el evento `ContratacionCambiada` si cambian;
- el estado de la empresa (D2).

`aplicar` se llama:

- después de registrar o anular un pago;
- al extender una prueba o asignar un plan;
- al activar una empresa. La activación crea el primer período: la prueba (`PRUEBA`, de hoy a hoy + duración) o, si la empresa se registró con un plan pagado, un mes de ese plan (`ASIGNACION`, de hoy a hoy + 1 mes − 1 día). Lo que pase después de ese mes se cobra con pagos;
- en el proceso de las 00:10, para las empresas con un período que empieza hoy o con el fin o la gracia vencidos.

**Alternativa descartada: versionar los planes** (`plan_version`). Daba el mismo resultado con más tablas. Además, un período anulado tendría que apuntar a la versión anterior, mientras que la copia en el período ya la guarda.

**Pagos y fechas de los períodos.**

- `pago_suscripcion` tiene estas columnas: `id, empresa_id, fecha, monto, esperado, medio, referencia, observacion, plan_id, ciclo, periodos, desde, hasta, operador_id, anulado, motivo_anulacion, anulado_por, anulado_en`.
- Un pago crea **un solo** período de `desde` a `hasta`, aunque cubra varios ciclos.
- Cuándo empieza `desde`:
  - si la empresa está en prueba o `VENCIDA`, en la fecha del pago;
  - si no, el día siguiente al `fin` actual (también en gracia).
- Cuándo termina `hasta`: `desde.plusMonths(n)` o `desde.plusYears(n)`, menos un día.
- Precio y monto esperado:
  - el precio de `ANUAL` es `plan.precio_anual`; un plan sin precio anual no admite `ANUAL`;
  - el monto esperado es precio × períodos;
  - si el monto difiere, la observación es obligatoria.
- **Anulación.** Solo se anula el último pago no anulado. Se marcan como anulados el pago y su período, y se vuelve a llamar a `aplicar`. Así el fin vuelve al anterior y, si el período anulado era el vigente, también vuelven el plan y las condiciones anteriores.

**Asignar plan sin pago** (`POST /empresas/{id}/plan`, ahora para ADMIN y VENTAS):

- Crea un período `ASIGNACION` desde hoy hasta el `fin` actual, con el plan nuevo.
- Rechaza una empresa `VENCIDA` con 409 `REQUIERE_PAGO`.
- Rechaza un plan de prueba.

**Extensión de prueba** (`POST /empresas/{id}/prueba/extension {dias, motivo}`):

- Crea un período `EXTENSION` del plan de prueba que empieza el día siguiente al fin de la prueba, o hoy si ya venció.
- El total extendido es la suma de los períodos `EXTENSION` y no puede pasar de 60 días.
- Si la empresa no está en prueba, responde 409 `NO_ESTA_EN_PRUEBA`.

### D2. Estado y período de gracia

- **Gracia.** Viene del parámetro global `DIAS_GRACIA` (`ENTERO`, 7, de 0 a 30, no protegido). La prueba no tiene gracia: un plan es de prueba si `es_prueba`.
- **Cálculo en `aplicar`**, solo para empresas `ACTIVA` o `VENCIDA`; `SUSPENDIDA`, `PENDIENTE` y `ERROR_APROVISIONAMIENTO` no se tocan:
  - `limite = fin`, o `fin + DIAS_GRACIA` si el plan vigente es pagado;
  - si `hoy > limite`, la empresa queda `VENCIDA`; si no, `ACTIVA`.
- **Proceso nocturno.** `vencer()` pasa a usar esta regla con una consulta que ya incluye la gracia.
- **Reactivar** (`POST /empresas/{id}/reactivacion {motivo}`, solo desde `SUSPENDIDA`): deja la empresa `ACTIVA` y llama a `aplicar`, que la deja `VENCIDA` si ya pasó el límite.
- **Suspender** (`POST /empresas/{id}/suspension {motivo}`): reemplaza a `/suspender`, que se mantiene como alias y exige el mismo motivo.
- `enGracia` se calcula: plan pagado y `fin < hoy ≤ fin + gracia`.
- **Migración de empresas existentes** (control `V1_13`):
  - **Empresa en prueba.** Período `PRUEBA` desde `activada_en` (o `creado_en`) hasta `vence_en`.
  - **Empresa con plan pagado y `vence_en` nulo.** Período `MIGRACION` mensual desde hoy hasta hoy + 30 días: su fin cae 30 días después de la migración. Su estado no cambia.
  - Las condiciones se toman del plan actual: sus módulos y sus límites.
  - Una empresa sin activar (`PENDIENTE` o `ERROR`) no recibe período. Lo recibe al activarse.

### D3. Planes editables y límite de sedes

- **Columnas nuevas en `plan`:** `precio_anual NUMERIC(12,2) NULL`. La columna `activo` ya existe.
- **Edición** (`PUT /planes/{codigo}` con nombre, precio, precioAnual, módulos y límites; ADMIN):
  - valida las dependencias entre módulos igual que al crear;
  - reemplaza `plan_modulo` y `plan_limite`;
  - no toca a ninguna empresa.
- **Desactivar y reactivar:** `POST /planes/{codigo}/desactivacion` y `POST /planes/{codigo}/activacion`.
  - Al desactivar se comprueba que quede otro plan de prueba activo.
  - Si no queda, responde 409 `PLAN_PRUEBA_REQUERIDO`.
- **Planes desactivados al pagar o asignar.** Un plan desactivado solo se acepta en un pago o una asignación si es el plan vigente de la empresa.
- **`LimitesPlan`** lee los límites de `suscripcion.condiciones` (los del período vigente). Si una empresa no tiene suscripción (aún no se activó), los lee del plan como hoy.
- **Límite `SEDES`:** `SedesServicio.crear` llama a `VerificadorLimites.verificar("SEDES", activas)`.
- **Límites de los planes semilla:** `SEDES` 3 en PRUEBA, 2 en BASICO y 5 en PRO. Las pruebas existentes que crean varias sedes usan PRUEBA, así que con 3 caben; si alguna pasa de ese número, se ajusta la prueba, no el plan.
- **Precios anuales semilla:** BASICO 499.00 y PRO 999.00.

### D4. Operadores y roles

- **Columna nueva** `auth.usuario.rol_operador VARCHAR(20) NULL`, con `ADMIN`, `SOPORTE` o `VENTAS`.
  - Un operador activo tiene `operador = true` y un rol.
  - Desactivar pone `operador = false`, conserva el rol para listarlo y revoca sus tokens de renovación.
  - La migración pone `ADMIN` a los operadores existentes.
- **Token y autoridades.** El token agrega el claim `rolOperador`. `ConfiguracionSeguridad.convertidor()` da `PLATAFORMA` y `PLATAFORMA:<ROL>`.
- **Permisos por ruta.** Cada método de `PlataformaController` y de los controladores nuevos lleva `@PreAuthorize("hasAnyAuthority(...)")` según la matriz del spec. `ADMIN` va en todas.
- **API de operadores.** `CuentasApi` (auth) suma `crearOperador`, `operadores`, `cambiarRol` y `desactivarOperador`/`activarOperador`. La regla de "al menos un ADMIN activo" se comprueba en auth con un bloqueo de fila (`SELECT … FOR UPDATE` sobre los ADMIN).
- **Rutas** (`/api/v1/plataforma/operadores`, solo ADMIN): `GET` lista, `POST {correo, nombre, rol, clave}` crea (o da el rol a una cuenta existente; un operador repetido responde 409 `OPERADOR_DUPLICADO`), `PUT /{id}/rol {rol}`, `POST /{id}/desactivacion` y `POST /{id}/activacion`. Quitar al último ADMIN activo responde 409 `ULTIMO_ADMINISTRADOR`. Cambiar el rol también revoca las sesiones, para que el token nuevo traiga el rol nuevo.
- **Matriz aplicada.** Todos los roles: consultar módulos, planes, empresas (listado, ficha, módulos, pagos, historial, accesos de soporte), notas e implementación. ADMIN y VENTAS: registrar empresas, asignar plan, registrar pagos, ver el cobrado, extender pruebas, suspender, reactivar y asignar el responsable. ADMIN y SOPORTE: abrir y cerrar accesos de soporte, reintentar aprovisionamientos, ver inconsistencias y recalcular saldos. Solo ADMIN: crear y editar módulos y planes, contratar módulos sueltos, anular pagos, operadores, parámetros globales, cronograma tributario, canales de notificación de la plataforma, migraciones, cola de aprovisionamiento y proceso de vencimientos.
- **Clave inicial.** La da el ADMIN y no se repite en las respuestas, igual que en los usuarios de empresa.
- **Operador inicial.** `asegurarOperador` crea o promueve la cuenta configurada como `ADMIN`.

### D5. Acceso de soporte

- **Tablas de control:**
  - `acceso_soporte(id, empresa_id, operador_id, motivo, modo, inicio, fin, cerrado_en, cerrado_por_operador, revocado_por_usuario)`;
  - `acceso_soporte_registro(id, acceso_id, metodo, ruta, estado_http, fecha)`.
- **Estados** (se calculan, no se guardan): `ABIERTO`, `VENCIDO`, `CERRADO` (lo cerró un operador) y `REVOCADO` (lo revocó la empresa).
- **Apertura** (`POST /api/v1/plataforma/empresas/{id}/soporte {motivo, minutos, modo}`; SOPORTE o ADMIN):
  - **Validaciones.** La empresa tiene que estar `ACTIVA`, `VENCIDA` o `SUSPENDIDA`. Con un acceso abierto del mismo operador a la misma empresa, responde 409 `ACCESO_ABIERTO`. El modo `COMPLETO` lee el parámetro `SOPORTE_ESCRITURA` de la empresa con `ContextoEmpresa.ejecutarComo`; si está desactivado, responde 422 `SOPORTE_ESCRITURA_NO_PERMITIDA`.
  - **Token.** `EmisorTokens` lo emite con `emp`, `sub` = el operador, `permisos` = los permisos de los módulos activos de la empresa (de `modulo_permiso`), `soporte` = id del acceso, `soporteModo` y `exp` = fin. No se emite token de renovación.
  - **Respuesta:** `{acceso, token, expiraEn}`.
- **Control en `FiltroContextoEmpresa`** (plataforma). No hay un filtro aparte: el filtro de contexto ya resuelve la empresa del token y bloquea las escrituras de una empresa vencida o suspendida, y el control del acceso va en el mismo lugar, con `AccesosSoporte`. Solo actúa si el token tiene el claim `soporte`:
  1. Busca el acceso (caché Caffeine de 10 s que se invalida al cerrar o revocar). Si no está abierto o es de otra empresa, responde 401 `ACCESO_SOPORTE_TERMINADO`.
  2. En modo `LECTURA`, cualquier método que no sea GET, HEAD u OPTIONS responde 403 `ACCESO_SOPORTE_LECTURA`.
  3. Después de la respuesta, inserta el registro con el método, la ruta (sin la consulta) y el estado HTTP; una escritura rechazada en modo lectura también queda registrada, con 403. Si el registro falla, solo se anota en el log: no tumba la solicitud.
  - Las reglas de empresa vencida o suspendida se aplican igual que a los usuarios de la empresa.
- **Auditoría.** `EntidadAuditada` ya toma el `sub` del token como autor, así que los cambios quedan firmados por el usuario del operador.
- **Membresía.** El token de soporte se emite sin membresía en `auth.membresia`. `FiltroContextoEmpresa` no la comprueba.
- **Rutas de la empresa** (`/api/v1/soporte/accesos`; `CONFIGURACION:USUARIOS`):
  - `GET` lista y `GET /{id}` devuelve el acceso con su registro;
  - `POST /{id}/revocacion` revoca;
  - las consultas leen la base de control filtrando por la empresa del contexto.
- **Rutas del operador:**
  - `GET /api/v1/plataforma/empresas/{id}/soporte` lista los accesos;
  - `POST /api/v1/plataforma/soporte/{accesoId}/cierre` cierra uno propio;
  - `GET /api/v1/plataforma/soporte/{accesoId}` devuelve el acceso con su registro.
- **`SOPORTE_ESCRITURA`** es un parámetro global (`BOOLEANO`, `false`, no protegido). Cada empresa fija su propio valor con `PUT /api/v1/parametros/SOPORTE_ESCRITURA`, como cualquier parámetro con herencia.

### D6. Uso de recursos y checklist de implementación

- **Contrato `compartido.api.ContadorRecursos`.** Tiene un solo método: `Map<String, Long> contar()`, que corre en la empresa actual. Lo implementan:
  - auth: `USUARIOS` (activos);
  - plataforma: `SEDES` (activas);
  - almacenes: `ALMACENES`;
  - catálogo: `PRODUCTOS` (activos);
  - caja: `CAJAS`;
  - ventas: `VENTAS` (ventas detalladas más reportes diarios).
- **Cómo se cuentan.** Plataforma junta los resultados con `ObjectProvider<ContadorRecursos>` dentro de `ContextoEmpresa.ejecutarComo`, solo si la empresa está operable. Si la base no responde o un contador falla, el uso queda como no disponible (`uso.disponible = false`, sin cifras) y la ficha se devuelve igual.
- **Pasos del checklist:** `SEDE`, `ALMACEN`, `PRODUCTOS`, `USUARIOS`, `CAJA`, `PRIMERA_VENTA` y `CAPACITACION`.
  - **Pasos automáticos.** Se resuelven con los contadores: sedes ≥ 1, almacenes ≥ 1, productos ≥ 10, usuarios ≥ 2, cajas ≥ 1 y ventas ≥ 1.
  - **Pasos que no aplican.** `CAJA` exige el módulo CAJA; `PRIMERA_VENTA` exige VENTAS; `PRODUCTOS` y `ALMACEN` exigen INVENTARIO. Sin su módulo contratado y vigente, el paso no aplica.
  - **Paso manual.** `CAPACITACION`.
- **Tablas:**
  - `implementacion(empresa_id PK, responsable_id, estado, resueltos, aplicables, completada_en)`: el avance es `resueltos / aplicables`;
  - `implementacion_paso(empresa_id, paso, estado [COMPLETO|OMITIDO], nota, operador_id, fecha)`, que guarda lo manual y lo omitido.
- **Cuándo se recalcula.** El avance y el estado guardados se recalculan al consultar la ficha o el checklist, al marcar un paso y en el proceso de las 00:10, para las empresas `EN_CURSO` y `ACTIVA`. Así el filtro del listado no tiene que abrir cada base. Si la base no responde, no se guarda nada. Una vez `COMPLETA`, no vuelve atrás.
- **Marcar un paso.** `COMPLETO` solo vale para `CAPACITACION` (los automáticos se completan con los datos); `OMITIDO` exige nota; `PENDIENTE` borra la marca manual.
- **Rutas:**
  - `GET /empresas/{id}/implementacion`;
  - `POST /empresas/{id}/implementacion/{paso}` con `{estado: COMPLETO|OMITIDO|PENDIENTE, nota}`;
  - `PUT /empresas/{id}/implementacion/responsable {operadorId}`.

### D7. Listado, ficha, notas e historial

- **Listado** (`GET /api/v1/plataforma/empresas`):
  - **Parámetros:** `texto`, `estado`, `plan`, `venceHasta`, `enGracia`, `implementacion`, `pagina` y `tamano` (por defecto 20, hasta 100).
  - **Consulta.** Es SQL nativo (`NamedParameterJdbcTemplate` sobre la base de control) sobre `empresa`, unida con `suscripcion`, `plan` e `implementacion`, ordenada por fecha de registro descendente. La búsqueda compara `translate(lower(ruc || razón social || correo), 'áéíóúüñàèìòù', 'aeiouunaeiou')` con el texto normalizado de la misma forma en Java: no depende de la extensión `unaccent`.
  - **Respuesta:** usa el `Pagina` de `compartido.api`.
- **Ficha** (`GET /empresas/{id}`). Amplía la vista actual con `suscripcion`, `modulos`, `uso`, `pagos` (últimos 5), `implementacion` y `ultimaNota`. Los campos que ya existían conservan su nombre.
- **Notas:** `empresa_nota(id, empresa_id, texto, autor_id, creado_en)`.
  - `GET` y `POST /empresas/{id}/notas`;
  - `DELETE /empresas/{id}/notas/{notaId}`, solo para el autor o un ADMIN.
- **Historial:** `empresa_evento(id, empresa_id, tipo, detalle JSONB, operador_id NULL, fecha)`.
  - Lo escribe `HistorialEmpresas.registrar(empresaId, tipo, detalle)` dentro de la misma transacción de control. El operador sale de `UsuarioActual` y queda nulo en los procesos programados.
  - Tipos: `REGISTRO`, `ACTIVACION`, `ESTADO`, `PLAN`, `PAGO`, `PAGO_ANULADO`, `PRUEBA_EXTENDIDA`, `MODULO`, `NOTA`, `IMPLEMENTACION`, `SOPORTE`.
  - `GET /empresas/{id}/historial?tipo&pagina&tamano`. El filtro `PAGO` trae también `PAGO_ANULADO`; un tipo desconocido responde 400.
  - Además de los servicios de suscripción, registran eventos el registro y la activación (`REGISTRO`, `ACTIVACION`), `Contrataciones` (`MODULO`: contratación, vigencia y retiro), las notas, la implementación y los accesos de soporte.

### D8. Pagos y suscripción de la empresa

- **Rutas de pagos:**
  - `POST /empresas/{id}/pagos` (ADMIN, VENTAS);
  - `GET /empresas/{id}/pagos`;
  - `POST /empresas/{id}/pagos/{pagoId}/anulacion {motivo}` (ADMIN);
  - `GET /api/v1/plataforma/pagos?desde&hasta&medio&plan`, que devuelve los pagos y el total cobrado.
- **`GET /api/v1/suscripcion`.** Lo puede usar cualquier usuario autenticado de la empresa, sin permiso especial. Pasa por `FiltroContextoEmpresa`, así que funciona aunque la empresa esté `VENCIDA`. Devuelve:
  - `plan`, `ciclo`, `precio`, `fin`, `diasRestantes`, `enGracia`, `graciaHasta` y `estado`;
  - los últimos 5 pagos (fecha, monto, medio, desde y hasta), sin observación ni operador.
- **Fuente de la bandeja.**
  - **Contrato.** Se agrega la constante `FuenteVencimientos.SUSCRIPCION`. Plataforma la implementa con módulo `CONFIGURACION` y permiso `CONFIGURACION:MODULOS`.
  - **Contenido.** `pendientes(hasta)` devuelve un aviso si `fin ≤ hasta`, la empresa no es de prueba ni está suspendida, y no existe un período posterior a `fin`. El aviso lleva el título "Renovación del plan <nombre>", el monto = precio actual del plan en el ciclo de la empresa (lo que costará renovar, aunque el plan haya cambiado de precio) y el vencimiento = `fin`.
  - **Anticipación.** `ConfiguracionAvisos` suma `SUSCRIPCION` a sus fuentes con 7 días por defecto.

### D9. Migraciones y orden

- Control `V1_13__backoffice.sql` (plataforma):
  - tablas de D1, D5, D6 y D7;
  - `precio_anual`;
  - parámetros `DIAS_GRACIA` y `SOPORTE_ESCRITURA`;
  - límites `SEDES`;
  - precios anuales semilla;
  - migración de suscripciones (D2).
- Control `V1_14__operadores.sql` (auth): `rol_operador`. Flyway de control lee `classpath:db/control` de todos los módulos en una sola secuencia de versiones, así que auth usa el número siguiente al de plataforma; `V1_14` corre después de `V1_13`.
- `EsquemaAnterior` y las pruebas de migración no cambian: solo cubren las bases de empresa, y este cambio no agrega migraciones de empresa.

## Risks / Trade-offs

- **[BREAKING] Los planes pagados empiezan a vencer.** Una empresa en producción podría quedar en solo lectura si nadie registra su pago. → Las existentes reciben 30 días más 7 de gracia, y el listado filtra "por vencer" y "en gracia" para que ventas las persiga.
- **Abrir la base de cada empresa en la ficha y en el checklist** cuesta una conexión por consulta. → Solo se hace en la ficha y en el proceso nocturno, nunca en el listado, que usa el avance guardado.
- **Token de soporte con todos los permisos.** → Dura poco, no se renueva, se revoca de inmediato (la caché dura 10 s como máximo), queda todo registrado y el modo completo exige el consentimiento de la empresa.
- **El registro de soporte en la base de control crece con cada solicitud.** → Es pequeño (sin cuerpo ni consulta). La depuración queda para un cambio de observabilidad.
- **Cambio de plan sin pago sin prorrateo.** → Se acepta. Ventas usa la observación del siguiente pago para cualquier ajuste.
- **Pruebas existentes que dependen de `asignarPlan` reactivando una empresa vencida** (escenario "Reactivación" del cambio fundación). → Se reescriben para registrar un pago, como dice el nuevo escenario.
