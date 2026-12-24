# Design

## Context

- **Vencimientos por módulo.** Ya existen consultas en finanzas: `GET /vencimientos?dias` de gastos fijos, alquileres y préstamos. Compras tiene `por-vencer` y `antiguedad` de cuentas por pagar. Ventas tiene la `antiguedad` de cuentas por cobrar, y sus documentos llevan `vencimiento`. Cada consulta materializa al leer lo que le falta (cuotas, mora, obligaciones).
- **Base de control.** La plataforma vive ahí: empresas, RUC, módulos, planes y parámetros globales, en el módulo Maven `plataforma`. `/api/v1/plataforma/**` ya está reservado a la autoridad de plataforma.
- **Contexto de empresa.** `ContextoEmpresa.ejecutarComo(id, …)` ejecuta código sobre la base de una empresa fuera de una solicitud web. `AccesoModulo` dice si un módulo está activo en la empresa actual y `EmpresaActual` da su RUC.
- **Tareas programadas.** Solo existen las de plataforma (`AprovisionadorProgramado`, con cron en America/Lima, desactivable por propiedad en las pruebas).
- **Usuarios.** Tienen correo en la base de control (`auth`), pero no teléfono. Sus permisos salen de sus roles en la base de la empresa. No existe un contrato para listar los usuarios de una empresa con sus permisos fuera de una solicitud.
- **Envíos.** No hay dependencia de correo ni de WhatsApp.

## Goals / Non-Goals

**Goals:**
- Una sola bandeja alimentada por las fuentes existentes, sin que notificaciones conozca sus tablas. Spring Modulith lo exige: notificaciones solo depende de `compartido`.
- Un calendario tributario calculado al consultar, como las cuotas de préstamos y alquileres. Así una prórroga cargada por la plataforma se ve al instante en todas las empresas.
- Resúmenes idempotentes por usuario, canal, empresa y día, aunque la tarea corra varias veces o en varias instancias.
- Pruebas sin red: los canales se reemplazan por dobles en las pruebas.

**Non-Goals:**
- Una cola de mensajería o un servicio de notificaciones aparte: todo corre en el mismo jar.
- Plantillas editables por la empresa.
- Más idiomas: los mensajes son en español.
- Una sincronización en tiempo real por eventos de cada módulo: la bandeja se sincroniza al leerla y antes de cada resumen.

## Decisions

### D1. Módulo Maven `tienda/notificaciones` y módulo de plataforma `NOTIFICACIONES`

Los paquetes `tributos` y `avisos` van en un módulo Maven nuevo que depende solo de `compartido`. El módulo de plataforma `NOTIFICACIONES`:
- no tiene dependencias;
- está en los planes PRUEBA y PRO;
- trae los permisos `NOTIFICACIONES:VER` (bandeja y preferencias propias), `NOTIFICACIONES:TRIBUTOS` (calendario y marcas) y `NOTIFICACIONES:GESTIONAR` (perfil tributario, anticipación, hora del resumen, envíos de la empresa y deshacer marcas).

*Alternativa:* ponerlo dentro de FINANZAS. Se descartó porque los avisos también vienen de COMPRAS y VENTAS, y una tienda sin FINANZAS igual necesita el calendario tributario.

### D2. Cronograma en la base de control

- **Tabla.** `cronograma_tributario (tipo MENSUAL|ANUAL, periodo 'YYYY-MM'|'YYYY', grupo '0'…'9'|'BC', vencimiento, registrado_por, registrado_en)`, con único `(tipo, periodo, grupo)`. Registrar un período reemplaza sus once filas en una transacción y copia las anteriores a `cronograma_tributario_cambio`.
- **API.** `CronogramaTributarioController` en `/api/v1/plataforma/cronograma-tributario`:
  - `PUT /{tipo}/{periodo}` con las once fechas;
  - `POST /importacion` con un cuerpo `text/csv` de columnas `tipo,periodo,d0,…,d9,bc`, todo o nada;
  - `GET ?anio=`;
  - `GET /pendientes`.
- **Validación.** Exige once fechas, cada una posterior al último día del período (al 31 de diciembre del ejercicio en ANUAL) y anterior a su fin más un año.
- **Lectura desde las empresas.** Va por el contrato `compartido.api.CronogramaTributario`, que implementa plataforma: `Map<String, LocalDate> vencimientos(String tipo, String grupo, String desde, String hasta)`. Es una consulta por rango, sin una consulta por período.

### D3. Perfil tributario y calendario calculado

- **Tablas de la base de empresa.**
  - `regimen_tributario (desde date, regimen, nota, usuario_id, registrado_en)`.
  - `perfil_tributario`, de una sola fila: `buen_contribuyente`, `plame`.
  - `declaracion (obligacion, periodo, presentada_en, numero_orden, nota, estado VIGENTE|DESHECHA, motivo, usuario_id)`, con único parcial `(obligacion, periodo) WHERE estado = 'VIGENTE'`.
- **Grupo del cronograma.** Es `'BC'` si la empresa es buen contribuyente. Si no, es el último dígito del RUC, de `EmpresaActual`. El prefijo `20` prohíbe el NRUS.
- **Obligaciones.** Códigos `CUOTA_NRUS`, `IGV_RENTA`, `PLAME` y `RENTA_ANUAL`, según el régimen vigente en el período (el de diciembre para la anual). El calendario no se materializa. Es una función de cuatro datos:
  - el historial de regímenes;
  - el perfil;
  - el cronograma leído en lote;
  - las declaraciones vigentes;

  evaluada con `Fechas.hoy()`.
- **Rango.** Va desde el primer `desde` hasta el último período con cronograma, sin pasar de diciembre del año siguiente (y, para la renta anual, del ejercicio en curso). Se agregan como `SIN_CRONOGRAMA` los períodos ya cerrados que no tienen cronograma.
- **Cambio de régimen.** Se rechaza si `desde` ≤ el período mensual más alto con una declaración VIGENTE.
- **Fuera de plazo.** Se calcula al leer (`presentada_en > vencimiento`). No se guarda, así una prórroga posterior lo corrige.

*Alternativa:* materializar las obligaciones por período. Se descartó porque obligaría a recalcularlas en todas las empresas ante cada prórroga de SUNAT.

### D4. Contrato `FuenteVencimientos`

En `compartido.api`:

```java
interface FuenteVencimientos {
  String fuente();                 // GASTO_FIJO, ALQUILER, PRESTAMO, CUENTA_POR_PAGAR, CUENTA_POR_COBRAR, TRIBUTO
  String modulo();                 // FINANZAS, COMPRAS, VENTAS, NOTIFICACIONES
  Set<String> permisos();          // basta uno para ver la fuente
  List<Vencimiento> pendientes(LocalDate hasta);
  record Vencimiento(UUID referenciaId, String titulo, String contraparte, BigDecimal monto, LocalDate vencimiento) {}
}
```

- **Implementaciones.**
  - Finanzas tiene tres: reutilizan los servicios de vencimientos existentes, con un parámetro de fecha tope.
  - Compras y ventas tienen una cada una, sobre sus documentos con saldo.
  - Tributos tiene una: obligaciones PENDIENTES o VENCIDAS con vencimiento conocido, con monto nulo.
- **Consumo.** Notificaciones las recibe con `ObjectProvider<FuenteVencimientos>.orderedStream()` y solo consulta las de módulos activos.
- **Fecha tope.** Pide hasta `hoy + 30` (el máximo de anticipación). La anticipación de cada fuente se aplica al leer, así cambiarla se ve sin sincronizar.

### D5. Avisos materializados y sincronizados

- **Por qué materializarlos.** El estado leído y descartado es por usuario y necesita un id estable.
- **Tablas.**
  - `aviso (id, fuente, referencia_id, huella, titulo, contraparte, monto, vencimiento, estado ACTIVO|RESUELTO, creado_en, resuelto_en)`. La `huella` combina fuente, referencia, vencimiento y monto, y tiene único parcial `WHERE estado = 'ACTIVO'`.
  - `aviso_usuario (aviso_id, usuario_id, leido_en, descartado_en)`.
- **Sincronización de la empresa.** Toma `pg_advisory_xact_lock` sobre una clave fija, consulta las fuentes, inserta las huellas nuevas y pasa a RESUELTO las activas que ya no aparecen. Si cambia el vencimiento o el monto, cambia la huella: el aviso viejo se resuelve y aparece uno nuevo, sin estado de usuario. Así vuelve a mostrarse aunque estuviera descartado.
- **Cuándo se sincroniza.** En cada consulta de la bandeja (el spec pide el estado actual) y antes de armar los resúmenes de la empresa. Las fuentes son consultas de pendientes de una pyme, acotadas a 30 días hacia adelante más lo vencido.
- **Visibilidad.** En la bandeja se filtra con las autoridades del token. En el resumen, con los permisos del destinatario (D7).

### D6. Preferencias y configuración

- **Preferencias por usuario y empresa.** `preferencia_notificacion (usuario_id PK, correo_activo, whatsapp_activo, telefono, consentimiento_en, actualizado_en)`. Las dos opciones empiezan en falso.
  - El teléfono se valida con `^\+519\d{8}$`.
  - Activar WhatsApp exige `acepto = true` y guarda `consentimiento_en`.
  - Desactivarlo conserva el teléfono.
- **Configuración de la empresa.** Va en los parámetros existentes, con valor global por defecto en la base de control: `AVISOS_HORA_RESUMEN` (texto `HH:mm`, `07:00`) y `AVISOS_ANTICIPACION` (JSON por fuente, 3 por defecto y `TRIBUTO` 5). `PUT /api/v1/avisos/configuracion` valida la hora y los rangos de 0 a 30 antes de guardar.

### D7. Destinatarios: contrato `UsuariosEmpresa`

Un contrato nuevo en `compartido.api`, que implementa `auth`: `List<Destinatario> activos()`, con `id`, `nombre`, `correo` y `permisos`. Lista los usuarios con membresía activa en la empresa actual y calcula sus permisos desde sus roles, igual que al emitir el token. El resumen de cada usuario es su bandeja: avisos activos, no descartados, visibles con sus permisos y dentro de la anticipación.

### D8. Tarea de resúmenes idempotente

- **Cron.** `ResumenesProgramados` corre con `@Scheduled(cron = "0 */15 * * * *", zone = "America/Lima")` y se desactiva con `app.notificaciones.programado=false` en las pruebas.
- **Por empresa.** Recorre las empresas ACTIVAS (por un contrato de plataforma, `EmpresasActivas`). Para cada una, con `ejecutarComo`, la procesa si NOTIFICACIONES está activo y ya pasó su hora del día. Si el servidor estuvo caído a esa hora, la primera corrida posterior la recupera.
- **Reclamo del envío.** Cada envío se reclama antes de salir: `INSERT INTO envio_notificacion (usuario_id, canal, fecha, estado 'PENDIENTE') ON CONFLICT DO NOTHING`. Solo quien inserta envía. Así no se duplica aunque corran dos instancias.
- **Estados.** Hay cuatro:
  - `ENVIADO` (con `intentos`);
  - `FALLIDO` (con `error`);
  - `OMITIDO` (con motivo: sin avisos o canal no configurado);
  - `PENDIENTE`.

  Las corridas siguientes del mismo día reintentan los `FALLIDO` con menos de 3 intentos.
- **Desencadenar a mano.** `ResumenesServicio.procesar(LocalDateTime ahora)` permite fijar el momento en las pruebas. Además, `POST /api/v1/plataforma/notificaciones/procesamiento` lo dispara para operación.

### D9. Canales detrás de una interfaz

```java
interface CanalEnvio { String canal(); boolean configurado(); void enviar(Destino destino, Resumen resumen); }
```

- **Correo.** Usa `JavaMailSender` (`spring-boot-starter-mail`) con `spring.mail.*` y `app.notificaciones.correo.remitente`, todo por variables de entorno. Está configurado si hay host y remitente. El cuerpo va en texto y HTML simple, armado con escape. Lista cada aviso con su monto, hasta 50 más "y N más", y lleva un enlace a `app.notificaciones.url-app`.
- **WhatsApp.** Usa la API de WhatsApp Cloud de Meta con `RestClient` (10 s de timeout): `POST /{phone-number-id}/messages`, con el mensaje de plantilla `app.notificaciones.whatsapp.plantilla` (idioma `es`). Token e id van por variables de entorno.
  - Los parámetros son: nombre de la empresa, número de vencidos, número por vencer y hasta tres títulos separados por " · ", sin saltos de línea, como pide Meta.
  - No incluye montos, para no mostrar cifras en la pantalla bloqueada.
- **Fallos.** Cualquier error de red o respuesta que no sea 2xx deja el envío FALLIDO con el código y un texto acotado.
- **Pruebas.** Los dos canales se reemplazan por dobles que guardan lo enviado y pueden fallar a pedido.

*Alternativa:* un proveedor de terceros (Twilio). Se descartó por costo adicional y porque Meta Cloud API es directa para un solo número de plataforma.

### D10. Privacidad y operación

- **Credenciales.** Solo viven en variables de entorno. `GET /api/v1/plataforma/notificaciones/canales` devuelve `configurado`, el remitente de correo y el número de WhatsApp enmascarado. `POST /api/v1/plataforma/notificaciones/prueba` envía a un destino dado.
- **Teléfono.** Lo ve solo su dueño.
- **Registro de envíos.** Muestra el destino enmascarado (`+51 98*****21`, `ro***@dominio.pe`) y no guarda el cuerpo del mensaje.

### D11. Migraciones

- **Control `V1_9__notificaciones.sql`:**
  - módulo, permisos y planes;
  - `cronograma_tributario` y su tabla de cambios;
  - los parámetros globales `AVISOS_HORA_RESUMEN` y `AVISOS_ANTICIPACION`.
- **Empresa `V1_21__notificaciones.sql`** (en `tienda/notificaciones`), con las tablas de D3, D5, D6 y D8:
  - `regimen_tributario`, `perfil_tributario` y `declaracion`;
  - `aviso` y `aviso_usuario`;
  - `preferencia_notificacion`;
  - `envio_notificacion`.

  Las pruebas de migración agregan `SIN_NOTIFICACIONES` a `EsquemaAnterior` y esperan la versión `1.21`.

### D12. API

| Ruta | Permiso |
|---|---|
| `GET /api/v1/tributos/perfil`, `PUT /api/v1/tributos/perfil` | VER: TRIBUTOS; cambiar: GESTIONAR |
| `GET /api/v1/tributos/calendario?anio&obligacion&estado` | TRIBUTOS |
| `POST /api/v1/tributos/declaraciones` (obligacion, periodo, fecha, numeroOrden, nota) | TRIBUTOS |
| `POST /api/v1/tributos/declaraciones/{id}/anulacion` (motivo) | GESTIONAR |
| `GET /api/v1/avisos?fuente` (bandeja), `GET /api/v1/avisos/no-leidos` | VER |
| `POST /api/v1/avisos/lectura` (ids o todos), `POST /api/v1/avisos/{id}/descarte` | VER |
| `GET /api/v1/avisos/preferencias`, `PUT /api/v1/avisos/preferencias` | VER |
| `GET /api/v1/avisos/configuracion`, `PUT /api/v1/avisos/configuracion` | GESTIONAR |
| `GET /api/v1/avisos/envios?desde&hasta` | VER (propios), GESTIONAR (todos) |
| `/api/v1/plataforma/cronograma-tributario/**`, `/api/v1/plataforma/notificaciones/**` | Plataforma |

## Risks / Trade-offs

- **Plantilla de WhatsApp.** Meta debe aprobarla y cobra cada mensaje. → Solo se envía a quien lo activó, uno por día y solo si hay avisos. Hasta tener credenciales y plantilla aprobada, el canal queda OMITIDO sin afectar el correo.
- **Usuarios en varias empresas.** Reciben un resumen por empresa. → Es aceptable para pymes. Un resumen consolidado por usuario queda para después.
- **Fuentes pesadas.** Una empresa con miles de documentos por cobrar hace pesada la sincronización. → Las fuentes devuelven solo lo pendiente hasta 30 días y la consulta usa índices por saldo y vencimiento. Si hiciera falta, se puede acotar la sincronización de la bandeja a una vez por minuto sin cambiar la API.
- **Fuentes que escriben al leer.** Alquileres y préstamos materializan cuotas y mora. → La sincronización corre en su propia transacción por empresa, igual que una consulta de vencimientos.
- **Errores en el cronograma.** Si la plataforma carga mal el cronograma, todas las empresas ven fechas erróneas. → Existen el historial de cambios y la consulta de pendientes. El spec no da asesoría tributaria: el calendario es informativo.
- **Varias instancias.** Dos instancias pueden correr la tarea a la vez. → El reclamo por clave única evita el doble envío, y el bloqueo consultivo evita avisos duplicados.

## Migration Plan

1. Desplegar con los canales sin configurar: las migraciones crean el módulo, los parámetros y las tablas, y los resúmenes quedan OMITIDOS.
2. El operador carga el cronograma vigente (`/importacion`) y revisa `/pendientes`.
3. Configurar SMTP por variables de entorno y verificarlo con `/prueba`. Luego hacer lo mismo con WhatsApp cuando Meta apruebe la plantilla.
4. **Reversa:** desactivar el módulo NOTIFICACIONES en los planes o en la empresa detiene bandeja y resúmenes. Las tablas nuevas no afectan a otros módulos.

## Open Questions

- El texto exacto de la plantilla de WhatsApp y su categoría (utilidad) se definen al registrarla en Meta. Solo cambia la configuración, no el código ni los specs.
