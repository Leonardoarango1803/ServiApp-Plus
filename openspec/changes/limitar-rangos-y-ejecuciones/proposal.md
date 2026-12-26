# Proposal

## Why

Varias operaciones trabajan sin tope de rango, de tamaño o de ejecuciones a la vez (issue #18, corrida 2 de la auditoría: 2 hallazgos medios y 7 bajos). Un usuario con permisos normales puede ocupar la memoria o las conexiones que comparten todas las empresas, o hacer lentas las pantallas de su propia empresa:
- **Medios.** El simulador de campañas y el de promociones arman un objeto por día, producto y canal, sin límite de días. Una campaña o promoción de varios años puede agotar la memoria del servidor.
- **Bajos:**
  - la búsqueda de sesiones de caja y el listado de reportes diarios cargan todo el rango, sin tope, con consultas por cada fila;
  - el ingreso masivo busca cada código antes de contar las líneas, y los ajustes de inventario no cuentan las líneas;
  - el perfil tributario acepta un régimen desde el año 0000, y el calendario recorre cada mes desde entonces en cada consulta;
  - la descarga de adjuntos de WhatsApp lee el archivo entero en memoria antes de revisar los 16 MB y no tiene tiempos de espera;
  - los reportes personalizados no limitan cuántos corren a la vez por usuario o por empresa, y cada uno ocupa una conexión hasta 30 segundos;
  - el proveedor simulado de facturación guarda cada ticket en memoria, para siempre.

Todavía no hay despliegue ni un límite de solicitudes delante de la API, así que todos los topes van en la aplicación.

## What Changes

- **Simuladores:** simular una promoción o una campaña de más de 366 días responde 400 en `promocion.hasta` o en `campanaId`, antes de armar nada.
- **Campañas:** crear o editar una campaña de más de 366 días responde 400 en `hasta`. Las promociones pueden seguir durando más; solo su simulación tiene el tope.
- **Caja:** la búsqueda de sesiones admite hasta 92 días; más responde 400 en `hasta`.
- **Ventas:** el listado de reportes diarios admite hasta 92 días; más responde 400 en `hasta`.
- **Inventario:** el ingreso masivo y los ajustes rechazan más de 10 000 líneas con 400, antes de buscar códigos o tocar el stock.
- **Tributos:** el mes de inicio de un régimen va de 2000-01 a 12 meses después del mes actual; fuera de eso responde 400. Un régimen ya guardado con un inicio anterior a 2000-01 se calcula desde 2000-01.
- **WhatsApp:** la descarga de un adjunto usa tiempos de espera (10 s para conectar y 30 s sin recibir datos, los mismos del resto del cliente de Meta) y se corta al pasar de 16 MB, también cuando Meta no informa el tamaño. Lo que pasa del tope se trata igual que hoy un adjunto de más de 16 MB.
- **Reportes:** cada usuario corre hasta 2 reportes a la vez (ejecución, vista previa o exportación) y cada empresa hasta 4. Más responde 429 `DEMASIADAS_SOLICITUDES` con `Retry-After`. Los topes se configuran por propiedades.
- **Proveedor simulado de facturación:** guarda hasta 10 000 tickets; al pasar ese número descarta los más antiguos.

Fuera de alcance:
- paginar la búsqueda de sesiones y los reportes diarios: con el tope de días alcanza;
- un límite general de solicitudes por usuario, que se decide con el despliegue;
- el límite de cinco fotos por producto con subidas simultáneas (no está en el issue).

## Capabilities

### New Capabilities

(ninguna)

### Modified Capabilities

- `tienda/simuladores`: tope de días de lo simulado.
- `tienda/campanas`: tope de duración de una campaña.
- `tienda/caja`: tope del rango de la búsqueda de sesiones.
- `tienda/ventas`: tope del rango del listado de reportes diarios.
- `tienda/movimientos-inventario`: tope de líneas antes de procesar el ingreso masivo y los ajustes.
- `tienda/tributos`: mes de inicio de un régimen acotado.
- `tienda/conversaciones`: descarga acotada de adjuntos entrantes.
- `tienda/reportes-personalizados`: ejecuciones a la vez por usuario y por empresa.
- `tienda/comprobantes-electronicos`: memoria acotada del proveedor simulado.

## Impact

- **Código:** `SimulacionServicio`, `CampanasServicio`, `SesionesServicio.buscar`, `ReportesDiariosServicio.listar`, `MovimientosServicio` (`ingresarMasivo` y `ajustar`), `TributosServicio` y `CalendarioTributario`, `ClienteMetaHttp.descargar`, `EjecucionReportes` y `LimitesReportes`, y `ProveedorSimulado`.
- **Sin migraciones.** Dos propiedades nuevas de reportes, con valores por defecto.
- **Cambio incompatible para los clientes de la API:** rangos que hoy responden ahora dan 400, y ejecuciones de reportes a la vez dan 429.
- **Pruebas:** una clase nueva con un caso por tope. `backend/README.md` documenta los topes.
