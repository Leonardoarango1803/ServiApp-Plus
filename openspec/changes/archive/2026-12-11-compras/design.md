# Design: compras

## Context

La motivación está en proposal.md. El comportamiento está en los specs nuevos `tienda/proveedores`, `tienda/pedidos-compra`, `tienda/compras`, `tienda/recepcion-mercaderia` y `tienda/cuentas-por-pagar`, y en los deltas de `tienda/caja`, `tienda/fondo-guardado` y `tienda/movimientos-inventario`. Los deltas solo agregan requisitos.

Estado del código que condiciona el diseño:

- **Inventario:**
  - `InventarioApi` hoy solo expone la salida por venta, la reversión, el stock y los lugares con stock.
  - `MovimientosServicio.ingresar(Cabecera, List<Linea>, clave)` ya registra ingresos idempotentes con motivo COMPRA, kárdex y costo promedio.
  - `ConsultasInventario.bajoMinimo()` calcula lo que falta para llegar al mínimo, pero para todos los almacenes de la empresa.
- **Catálogo y almacenes:**
  - `CatalogoApi` da nombre, costo y stock mínimo del producto.
  - `AlmacenesApi.AlmacenInfo` trae `sedeId`, y `tiendaDeSede(sedeId)` da el almacén de la tienda.
  - El catálogo no tiene tallas ni colores.
- **Caja y fondo:**
  - `caja_movimiento` tiene `origen` VARCHAR(30), `referencia_id`, naturaleza, empleado y la marca `reversion`.
  - `fondo_movimiento` tiene `proveedor` como texto, `referencia_id`, `reversion` y `origen` VARCHAR(30).
  - El contrato `PagosPersonalCaja` resuelve la sesión abierta y valida EFECTIVO_INSUFICIENTE y SALDO_INSUFICIENTE, pero solo para PAGO_PERSONAL.
- **Configuración:**
  - Listas por empresa en `lista_valor_item`, con CRUD en `/api/v1/configuracion/listas/{lista}` y semillas globales por rubro.
  - Parámetros con herencia global → empresa → sede, y `VerificadorUsoLista` para impedir borrar un valor en uso.
  - Los rubros son MULTIRUBRO, BODEGA y FERRETERIA.
- **Archivos:** la subida por multipart ya se usa en el ingreso por CSV, con límite de 5 MB en `application.yml`.
- **Persistencia:**
  - La última migración de empresa es `V1_14__reversiones` (caja) y la de control `V1_5__planilla`.
  - Las versiones de empresa son únicas entre módulos.
  - Las pruebas de migración esperan la versión "1.14" y deshacen esquemas con `EsquemaAnterior`.

## Goals / Non-Goals

**Goals:**
- Que la lista del cuaderno, el pedido por WhatsApp, la compra, la encomienda y el conteo queden en un solo hilo trazable: línea de pedido → línea de compra → línea de recepción → ingreso al kárdex.
- Que cada movimiento de dinero (pago al contado, abono o gasto de recepción) quede en la caja o el fondo en la misma transacción que lo origina, y que su anulación lo revierta.
- Que el stock solo suba con el visto bueno, una sola vez, con lo contado y no con lo comprado.
- Que cada empresa adapte el flujo con listas y parámetros, sin código.

**Non-Goals:**
- Variantes de producto por talla y color: las tallas y los colores de las líneas son etiquetas, no stock.
- Envío o lectura de mensajes por la API de WhatsApp: el sistema solo arma el texto y el enlace.
- Prorrateo del flete en el costo, devoluciones a proveedores, notas de crédito y crédito fiscal.
- Almacenamiento externo de archivos: S3 u otro similar.

## Decisions

### D1. Módulo Maven nuevo `tienda/compras`

Paquete `pe.gestion.compras`, con entidades y repositorios en `pe.gestion.compras.datos`, y servicios para proveedores, pedidos, compras, recepciones, cuentas por pagar y adjuntos. Los controladores llevan `@RequiereModulo(Modulos.COMPRAS)`.

Depende de los módulos `inventario`, `catalogo` y `almacenes` por sus APIs públicas, como ya hace ventas. Habla con caja por un contrato de `compartido.api`, porque caja ya depende de ventas y una dependencia directa podría cerrar un ciclo.

- **Alternativa descartada:** poner compras dentro de `inventario`. Mezcla dinero y deuda con stock, y obliga a inventario a conocer la caja.

### D2. Contratos entre módulos

- **`InventarioApi`** suma dos métodos:

  ```java
  record LineaIngreso(UUID productoId, BigDecimal cantidad, BigDecimal costoUnitario /* null = costo vigente */) {}
  UUID ingresarCompra(UUID almacenId, List<LineaIngreso> lineas, LocalDate fecha, String documentoRef, String clave);
  record Faltante(UUID productoId, String codigo, String nombre, BigDecimal stockMinimo, BigDecimal stock, BigDecimal falta) {}
  List<Faltante> bajoMinimoEnSede(UUID sedeId);
  ```

  `ingresarCompra` delega en `ingresar` con motivo COMPRA y clave `recepcion:<id>`, así que repetirlo devuelve el mismo movimiento. Agrupa las líneas por producto y costo, y resuelve el costo vigente desde el catálogo cuando viene nulo. `bajoMinimoEnSede` reutiliza el cálculo de `bajoMinimo()`, pero solo con los almacenes activos de la sede.

- **`compartido.api.OperacionesCompraCaja`**, implementado por caja:

  ```java
  record Salida(UUID movimientoId, UUID sesionId, UUID apartadoId) {}
  boolean disponible();
  Salida egresoCaja(UUID sedeId, UUID cajaId, String categoria, String naturaleza, BigDecimal monto,
                    String proveedor, UUID empleadoId, String origen, UUID referenciaId, String motivo);
  Salida revertirEnCaja(UUID sedeId, UUID cajaId, String categoria, String naturaleza, BigDecimal monto,
                        String proveedor, String origen, UUID referenciaId, String motivo);
  Salida salidaFondo(UUID sedeId, UUID apartadoId, UUID proveedorId, String proveedor, BigDecimal monto,
                     LocalDate fecha, String origen, UUID referenciaId, String motivo);
  Salida revertirEnFondo(UUID sedeId, UUID apartadoId, BigDecimal monto, LocalDate fecha,
                         String origen, UUID referenciaId, String motivo);
  ```

  La implementación reutiliza la resolución de sesión y las reglas de `PagosPersonalCaja`: CAJA_NO_ABIERTA, EFECTIVO_INSUFICIENTE, SALDO_INSUFICIENTE y la entrada al saldo general si el apartado está cerrado.

  Valores de `origen`: COMPRA, ABONO_PROVEEDOR y GASTO_RECEPCION, y sus anulaciones ANULACION_COMPRA, ANULACION_ABONO y ANULACION_GASTO_RECEPCION. Ninguno pasa de 30 caracteres.

  - **Alternativa descartada:** generalizar `PagosPersonalCaja`. Cambiaría la firma que usa la planilla, ya probada, sin ganar nada.

- **Si CAJA no está activo**, compras rechaza los orígenes CAJA y FONDO con CAJA_NO_DISPONIBLE, como hace la planilla. EXTERNO sigue funcionando.

### D3. La lista abierta es un pedido en estado ABIERTA

Una sola tabla `pedido_compra` con estados ABIERTA → ENVIADO → EN_COMPRA → CERRADO, o ANULADO. Un índice único parcial `(sede_id) WHERE estado = 'ABIERTA'` garantiza una lista abierta por sede. Enviar la lista le asigna número y fecha, la pasa a ENVIADO y crea la nueva lista abierta, todo en la misma transacción y con la fila bloqueada (`FOR UPDATE`). Así, una línea que se anota mientras se envía queda en una lista o en la otra, nunca en ninguna.

`pedido_linea` guarda:
- Lo anotado: descripción, cantidad nula si no se indicó, `tallas` y `colores` como `jsonb` con códigos de lista, precio de referencia, producto, proveedor sugerido y nota, con quién y cuándo se anotó.
- El seguimiento: estado, cantidad comprada manual, costo, motivo de no compra y quién marcó.
- El cierre: la decisión, TRASLADAR o DESISTIR, con su motivo.
- La trazabilidad: `origen_linea_id`, la línea de la que viene; `raiz_linea_id`, la primera línea de la cadena, para contar en cuántos pedidos estuvo; y `recepcion_id`, si vino de un faltante de recepción.

Estados de línea: PENDIENTE, COMPRADO, COMPRADO_PARCIAL, NO_COMPRADO y DESISTIDO. Una línea trasladada conserva su estado de seguimiento y tiene decisión TRASLADAR.

- **Alternativa descartada:** tablas separadas para la lista y el pedido. Enviar obligaría a copiar las líneas y partiría la trazabilidad.

### D4. Lo comprado de una línea de pedido

La cantidad comprada efectiva de una línea de pedido se calcula así:
- Si la línea tiene líneas de compra vigentes ligadas, es la suma de esas líneas.
- Si no tiene, es la cantidad que marcó el dueño a mano.

El estado se recalcula al ligar o anular una compra:
- Sin cantidad pedida, cualquier compra deja la línea COMPRADO.
- Con cantidad pedida, la línea queda COMPRADO si se cubre y COMPRADO_PARCIAL si no.

La compra solo puede ligar líneas de su pedido de origen. Así la marca a mano sirve cuando el dueño no registra compras, y la compra manda cuando sí lo hace.

### D5. Modelo de compras, recepciones y deuda (migración de empresa `V1_15__compras`)

- `proveedor`:
  - Índice único `lower(nombre)` entre los activos, y único `numero_documento` entre los activos cuando no es nulo.
  - `plazo_credito_dias` se fija al registrar el proveedor, con el parámetro de la empresa.
- `compra`:
  - Totales: `total`, `pagado` y `credito`.
  - Referencias: `pedido_id` y `recepcion_id`, nulo mientras la compra está libre.
  - `idempotencia` única y estado REGISTRADA o ANULADA.
  - Índice único parcial `(proveedor_id, tipo_comprobante, serie, numero)` para las compras no anuladas con número.
- `compra_linea`: descripción, producto, cantidad NUMERIC(14,3), costo NUMERIC(14,4), tallas, colores y `pedido_linea_id`.
- `compra_pago`: origen, monto, medio y referencia externos, sesión, apartado, `movimiento_id` y `revertido`.
- `recepcion`:
  - Número, almacén, origen, agencia y lugar de entrega.
  - Guía, bultos enviados y recibidos, y flete por pagar.
  - Fechas de llegada, quién recibió, conteo y aprobación, y `movimiento_inventario_id`.
  - Estados EN_CAMINO, EN_TERMINAL, RECIBIDA, POR_APROBAR, APROBADA y ANULADA.
- `recepcion_linea`:
  - `esperada` indica si la línea estaba prevista.
  - Origen: `compra_linea_id` o `pedido_linea_id`.
  - Cantidades: esperada, contada y `partes`, el texto normalizado como "12+14".
  - Costo unitario y producto.
- `recepcion_gasto`: categoría, monto, origen, medio, empleado, sesión, movimiento, estado y motivo de anulación.
- `recepcion_evento`: historial de estados, observaciones del dueño y diferencia de bultos.
- `documento_pagar`: sede, proveedor, `compra_id` (nulo para deuda inicial), emisión, vencimiento, monto, saldo, estado y nota.
- `abono_proveedor` y `abono_aplicacion`: igual que cobros en cuentas por cobrar, con origen, apartado, sesión, movimiento, idempotencia única y anulación.
- `correlativo_compras (sede_id, tipo, ultimo)`: numera pedidos (P-0001) y recepciones (R-0001) con `FOR UPDATE`.

Una compra está en a lo sumo una recepción vigente porque `compra.recepcion_id` es único por compra. Anular la recepción lo deja nulo.

La deuda y los abonos son por sede, porque el dinero sale de la caja o el fondo de una sede. Un abono solo se aplica a documentos de su propia sede y del mismo proveedor.

### D6. Adjuntos en la base de la empresa

Se guardan en dos tablas:
- `adjunto`: tipo y id de la entidad (PEDIDO, COMPRA o RECEPCION), nombre, tipo de contenido, tamaño, descripción y auditoría.
- `adjunto_contenido`: los bytes, en una tabla aparte para no cargarlos al listar.

Se validan la extensión y el tipo MIME (JPG, PNG, WEBP o PDF), y los bytes iniciales, porque no basta con confiar en la extensión. El límite es 5 MB por archivo, el de multipart que ya existe, y 10 adjuntos por entidad.

- **Por qué en la base:** el respaldo y el aislamiento por empresa salen gratis, y es poco volumen (una o dos fotos por compra).
- **Alternativa descartada por ahora:** almacenamiento de objetos. Se puede migrar después sin cambiar la API.

### D7. Mensaje de WhatsApp armado en el servidor

`GET /api/v1/compras/pedidos/{id}/mensaje` y `GET /api/v1/compras/pedidos/{id}/seguimiento/mensaje` devuelven `{texto, enlace}`.

- **El texto:** se arma con `ENCABEZADO_PEDIDO`, la sede, el número y la fecha, y una línea por faltante. Las tallas y los colores se muestran con su nombre de lista.
- **El número:** se normaliza a dígitos. Un celular peruano de 9 dígitos que empieza con 9 se completa con el prefijo 51.
- **El enlace:** es `https://wa.me/<numero>?text=<UTF-8 url-encoded>`, o `https://wa.me/?text=...` sin número.

El sistema no hace ninguna llamada externa: el cliente abre el enlace.

- **Alternativa descartada:** la API de WhatsApp Business. Exige cuenta verificada, plantillas y costo por conversación, y queda para el cambio de WhatsApp/CRM.

### D8. Conteo a ciegas y partes

- **Partes:** se aceptan con el patrón `^\d+(\.\d{1,3})?(\+\d+(\.\d{1,3})?)*$`, sin contar espacios. Se guarda el texto normalizado y la suma.
- **Ciegas:** la vista de la recepción se arma según los permisos del usuario. Antes de POR_APROBAR, la cantidad esperada solo va en la respuesta a quien tiene COMPRAS:APROBAR o COMPRAS:GESTIONAR. Las rutas de conteo solo piden COMPRAS:RECIBIR.

### D9. Aprobación e ingreso en una transacción

`aprobar` bloquea la recepción. Si ya está APROBADA, devuelve el resultado anterior. Si no, en la misma transacción:
- valida que el almacén sea de la sede, con `AlmacenesApi`;
- llama a `InventarioApi.ingresarCompra` con las líneas que tienen producto y cantidad contada mayor que cero;
- guarda `movimiento_inventario_id`;
- pasa la recepción a APROBADA;
- crea en la lista abierta las líneas faltantes elegidas.

Si `APROBACION_RECEPCION` es falso, `terminarConteo` llama a la misma lógica.

El costo sale de la línea de compra. Las líneas a mano o no esperadas no tienen costo, así que toman el costo vigente del producto.

### D10. Configuración por empresa

- **Rubro y listas globales:** rubro nuevo ROPA. Listas globales nuevas:
  - `TALLA` (XS–XXL, 28–38, ESTANDAR) y `COLOR` (comunes), para ROPA y MULTIRUBRO.
  - `TIPO_COMPROBANTE_COMPRA` (FACTURA, BOLETA, NOTA_VENTA, RECIBO, SIN_COMPROBANTE).
  - `AGENCIA_ENCOMIENDA` (Shalom, Olva Courier, Marvisur, Flores, Otra).
  - `MOTIVO_NO_COMPRA` (NO_HABIA, YA_NO_FABRICAN, PRECIO_ALTO, SIN_DINERO, OTRO).
- **Categorías de egreso:** ENCOMIENDA ("Pago de encomienda", GASTO) y PASAJES_MERCADERIA (GASTO), editables. PAGO_PROVEEDOR (COMPRA_MERCADERIA, `sistema: true`) solo la usan los abonos.
- **Empresas existentes:** las migraciones de empresa insertan estos valores con `ON CONFLICT DO NOTHING`, como en `V1_13`.
- **Valores en uso:** compras implementa `VerificadorUsoLista` para impedir quitar una talla, un color, una agencia o un motivo en uso. Esos valores se pueden desactivar.
- **Parámetros nuevos:**
  - `WHATSAPP_PEDIDOS`: TEXTO, vacío, por sede.
  - `ENCABEZADO_PEDIDO`: TEXTO, "Pedido de mercadería".
  - `PLAZO_CREDITO_PROVEEDOR`: ENTERO, 15.
  - `APROBACION_RECEPCION`: BOOLEANO, verdadero.

### D11. Módulo, permisos y migraciones de control

- **`V1_6__compras` (control):**
  - Módulo COMPRAS, que depende de INVENTARIO, con los permisos `COMPRAS:VER`, `ANOTAR`, `GESTIONAR`, `RECIBIR`, `APROBAR` y `PAGAR`.
  - El módulo entra a los planes PRUEBA y PRO.
  - Agrega el rubro ROPA, las listas globales, las categorías y los parámetros.
  - `MigradorEmpresas` ya resincroniza los permisos del Administrador.
- **Migraciones de empresa:**
  - `V1_15__compras` (compras): todas las tablas de D5 y D6, y las listas para las empresas existentes.
  - `V1_16__caja_compras` (caja): `caja_movimiento.proveedor` VARCHAR(200), `caja_movimiento.proveedor_id` y `fondo_movimiento.proveedor_id`.
- **Pruebas de migración:** pasan a esperar "1.16". `EsquemaAnterior` suma `SIN_COMPRAS`, que deshace V1_15 y V1_16, y se encadena antes de `SIN_PLANILLA`.

### D12. API

- `/api/v1/proveedores`: CRUD, búsqueda e historial de costos por producto.
- `/api/v1/compras/listas/{sedeId}`: líneas de la lista abierta, sugerencias y envío.
- `/api/v1/compras/pedidos`: consulta, mensaje, marcas, resumen de seguimiento, cierre, anulación y trazabilidad.
- `/api/v1/compras`: registro, corrección del comprobante, anulación y consulta.
- `/api/v1/compras/recepciones`: registro, llegada, gastos, conteo, comparación, aprobación, observación y anulación.
- `/api/v1/compras/{tipo}/{id}/adjuntos`: adjuntos de pedidos, compras y recepciones.
- `/api/v1/cuentas-por-pagar`: deuda inicial, abonos, anulación, estado de cuenta, antigüedad y vencimientos.

Todas las escrituras con dinero o stock aceptan el encabezado `Idempotency-Key`, como ventas y planilla.

## Risks / Trade-offs

- **[Conteo a ciegas]** Un usuario con COMPRAS:VER puede ver las cantidades en el detalle de la compra. → El conteo a ciegas solo vale si el rol de quien cuenta tiene COMPRAS:RECIBIR sin COMPRAS:VER. Se documenta así en el README.
- **[Tallas como texto]** Sin variantes, "Polo varón talla M" no tiene stock propio. → Las líneas guardan tallas y colores como códigos de lista, y el futuro cambio de catálogo de prendas podrá mapearlas a variantes.
- **[Tamaño de la base]** Las fotos en bytea hacen crecer la base de cada empresa. → Límites de 5 MB y 10 adjuntos por entidad, y contenido en una tabla aparte. Si crece, se migra a almacenamiento de objetos.
- **[Enlace largo]** Un pedido con muchas líneas puede pasar el límite práctico de largo de URL en algunos clientes. → La respuesta siempre incluye el texto para copiar, y el cliente ofrece "Copiar" además de "Abrir en WhatsApp".
- **[Costo con IGV]** Para una empresa del régimen general, el costo con IGV infla el margen calculado. → Supuesto aceptado. El crédito fiscal queda para el cambio tributario.
- **[Líneas sin producto]** Una recepción aprobada con líneas sin producto no sube el stock. → Antes de aprobar, la vista lista las líneas sin producto y permite vincularlas.

## Migration Plan

1. Desplegar con las migraciones de control V1_6 y de empresa V1_15 y V1_16. `MigradorEmpresas` aplica las de empresa a todas las bases al arrancar.
2. Las empresas existentes reciben el módulo COMPRAS solo cuando el operador lo contrata. Las de plan PRUEBA o PRO lo reciben por el plan.
3. **Reversión:** como en los cambios anteriores, desplegar la versión previa. Las tablas nuevas quedan sin uso, y las columnas nuevas de caja aceptan nulos y no afectan el código anterior.
