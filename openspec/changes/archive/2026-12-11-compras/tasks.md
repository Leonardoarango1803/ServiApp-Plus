# Tasks

Requiere `caja-y-guardado`, `cuentas-por-cobrar` y `planilla` implementados.

## 1. Módulo, catálogo de configuración y migraciones

- [x] 1.1 Crear el módulo Maven `tienda/compras` (paquete `pe.gestion.compras`) y agregarlo a `app`. Verificar que `mvn -q -o install -DskipTests` compila y que `ArquitecturaModulosTest` pasa.
- [x] 1.2 Crear `db/control/V1_6__compras.sql` (design D10 y D11) con:
  - el módulo COMPRAS, su dependencia de INVENTARIO, sus permisos y los planes PRUEBA y PRO;
  - el rubro ROPA;
  - las listas globales TALLA, COLOR, TIPO_COMPROBANTE_COMPRA, AGENCIA_ENCOMIENDA y MOTIVO_NO_COMPRA;
  - las categorías ENCOMIENDA, PASAJES_MERCADERIA y PAGO_PROVEEDOR;
  - los cuatro parámetros.

  Agregar las constantes a `Modulos` y `Parametros`. Verificar con una prueba que una empresa nueva de rubro ROPA tiene COMPRAS, tallas y colores, y que su Administrador tiene los permisos nuevos.
- [x] 1.3 Crear las migraciones de empresa:
  - `V1_15__compras` en compras, con las tablas de design D5 y D6 y las listas para las empresas existentes;
  - `V1_16__caja_compras` en caja.

  Agregar `EsquemaAnterior.SIN_COMPRAS`. Actualizar `CajaConfiguracionTest`, `CuentasPorCobrarTest` y `PlanillaMigracionTest` para que esperen "1.16". Verificar que una empresa existente migra y recibe las listas nuevas.

## 2. Proveedores

- [x] 2.1 Implementar el CRUD, la búsqueda y la desactivación de proveedores, con validación de RUC y DNI y unicidad entre activos (`/api/v1/proveedores`). Verificar los escenarios "Proveedor de Gamarra", "RUC inválido", "Nombre repetido" y "Búsqueda por teléfono".
- [x] 2.2 Implementar el plazo de crédito por defecto desde PLAZO_CREDITO_PROVEEDOR. Verificar los escenarios "Plazo por defecto" y "Plazo propio".

## 3. Contratos con inventario y caja

- [x] 3.1 Agregar `ingresarCompra` y `bajoMinimoEnSede` a `InventarioApi` (design D2). Verificar con pruebas de inventario los escenarios "Recepción aprobada", "Sin costo en la línea" e "Ingreso repetido" del delta de movimientos-inventario, y que el mínimo por sede ignora otras sedes.
- [x] 3.2 Crear `compartido.api.OperacionesCompraCaja` e implementarlo en caja, reutilizando la resolución de sesión y las reglas de `PagosPersonalCaja`. Guardar proveedor, origen y referencia en caja y fondo. Verificar con pruebas de caja:
  - de caja: "Compra pagada desde la caja", "Anulación de un abono pagado en caja" y "Pago mayor que el efectivo";
  - de fondo: "Abono desde un apartado", "Anulación del abono" y "Saldo insuficiente";
  - que las pruebas de planilla siguen pasando.

## 4. Lista de faltantes y pedidos

- [x] 4.1 Implementar la lista abierta por sede y sus líneas, con tallas y colores validados contra las listas, producto opcional y quitado según su origen (design D3). Verificar:
  - "Anotar durante la semana", "Quitar una línea anotada por error" y "Quitar una línea trasladada";
  - "Faltan tallas de un modelo", "Faltan colores con precio de referencia", "Talla que no existe" y "Línea vinculada al catálogo".
- [x] 4.2 Implementar las sugerencias por stock mínimo con `bajoMinimoEnSede`. Verificar los escenarios "Producto bajo el mínimo", "Ya anotado" y "Agregar todas".
- [x] 4.3 Implementar el envío del pedido con correlativo, bloqueo de la lista y nueva lista abierta. Verificar los escenarios "Lista enviada al dueño", "Pedido directo al proveedor" y "Lista vacía", y que una línea anotada en paralelo al envío no se pierde.
- [x] 4.4 Implementar el mensaje y el enlace de WhatsApp del pedido y del seguimiento (design D7). Verificar los escenarios "Mensaje al dueño", "Línea con tallas y colores", "Sin número configurado" y "Avance del dueño", y la normalización del número.
- [x] 4.5 Implementar las marcas de seguimiento, el cierre con traslado o desistimiento y la anulación. Verificar:
  - las marcas: "Comprado", "Ya no lo venden", "Comprado en parte" y "No comprado sin motivo";
  - el cierre: "Pasar al siguiente pedido", "Desistir", "Falta decidir" y "Todo comprado";
  - la anulación: "Pedido enviado por error" y "Pedido con seguimiento".
- [x] 4.6 Implementar la trazabilidad, los faltantes recurrentes, los desistidos y la consulta de pedidos. Verificar los escenarios "Faltante recurrente", "Desistidos del mes" y "Pedidos en curso".

## 5. Compras

- [x] 5.1 Implementar el registro de compras con líneas, comprobante e idempotencia. Verificar:
  - el registro: "Compra al por menor del dueño", "Reintento con la misma clave" y "Fecha futura";
  - las líneas: "Línea en texto libre", "Factura con IGV" y "Cantidad cero";
  - el comprobante: "Factura repetida" y "Corregir el número".
- [x] 5.2 Implementar el vínculo con el pedido de origen y el recálculo de lo comprado (design D4). Verificar los escenarios "Compra que cubre el pedido", "Dos compras para una línea" y "Pedido cerrado".
- [x] 5.3 Implementar los pagos al registrar la compra (CAJA, FONDO y EXTERNO), con CAJA_NO_DISPONIBLE si caja no está activo. Verificar:
  - "Mixto", "Crédito sin proveedor" y "Pagos mayores al total";
  - "Pago desde la caja", "Fondo insuficiente" y "Dinero del dueño".
- [x] 5.4 Implementar la anulación de compras con reversión de pagos, del documento y del pedido. Verificar los escenarios "Compra registrada dos veces", "Mercadería ya ingresada" y "Deuda con abonos".
- [x] 5.5 Implementar los adjuntos de pedidos, compras y recepciones (design D6), con validación de tipo, firma y tamaño, y el límite por entidad. Verificar los escenarios "Foto del comprobante" y "Archivo no permitido".
- [x] 5.6 Implementar la consulta de compras y el historial de costos por proveedor. Verificar los escenarios "Compras del mes por proveedor", "Comparar proveedores" y "Compra sin proveedor".

## 6. Recepción de mercadería

- [x] 6.1 Implementar el registro de la recepción, su contenido esperado y la llegada. Verificar:
  - el registro: "Encomienda despachada por el dueño", "Encomienda sin agencia" y "Proveedor que entrega en la tienda";
  - el contenido: "Saco con dos compras", "Compra ya incluida" y "Sin compras registradas";
  - la llegada: "Recogida del terminal" y "Falta un saco".
- [x] 6.2 Implementar los gastos de recepción con egreso en caja y su anulación. Verificar los escenarios "Flete pagado en la tienda", "Pasajes para recoger del terminal" y "Categoría que no es gasto", y "Flete de la encomienda" del delta de caja.
- [x] 6.3 Implementar el conteo por partes, las líneas no esperadas, el conteo a ciegas y la comparación (design D8). Verificar:
  - el conteo: "Cantidades por partes", "Llegó algo no esperado" y "Partes inválidas";
  - el conteo a ciegas: "El cajero cuenta" y "El dueño revisa";
  - la comparación: "Faltan polos" y "Todo cuadra".
- [x] 6.4 Implementar el visto bueno, la observación, la aprobación automática, el ingreso al stock y los faltantes a la lista (design D9). Verificar:
  - el visto bueno: "Dueño observa", "Dueño aprueba" y "Sin aprobación";
  - el ingreso: "Ingreso con el costo de la compra", "Línea sin producto" y "Aprobación repetida";
  - los faltantes: "Reponer lo que no llegó".
- [x] 6.5 Implementar el costo de la recepción, la anulación y la consulta. Verificar los escenarios "Costo con flete", "Encomienda registrada dos veces", "Recepción aprobada" y "Por llegar".

## 7. Cuentas por pagar

- [x] 7.1 Implementar el documento por pagar por compra a crédito y la deuda inicial. Verificar los escenarios "Compra mixta", "Compra al contado" y "Deuda anterior al sistema", y "Proveedor desactivado con deuda".
- [x] 7.2 Implementar los abonos con aplicación por vencimiento o elegida, idempotencia y origen CAJA, FONDO o EXTERNO. Verificar:
  - "Abono a los que vencen primero", "Abono a un documento elegido", "Abono mayor que la deuda" y "Reintento con la misma clave";
  - "Pago al proveedor desde el fondo", "Pago al proveedor desde la caja" y "Transferencia del dueño".
- [x] 7.3 Implementar la anulación de abonos, el estado de cuenta, la antigüedad y los vencimientos. Verificar los escenarios "Abono registrado por error", "Estado de cuenta de diciembre", "Deuda vencida" y "Por vencer esta semana".

## 8. Configuración, documentación e integración

- [x] 8.1 Implementar `VerificadorUsoLista` en compras para tallas, colores, agencias, motivos y tipos de comprobante. Verificar que quitar una talla en uso se rechaza y que desactivarla funciona.
- [x] 8.2 Documentar en `backend/README.md` el flujo de compras, el conteo a ciegas, los permisos por rol, los parámetros y las listas. Verificar que las rutas documentadas existen en los controladores.
- [x] 8.3 Escribir una prueba de extremo a extremo con el cuaderno del 2026-12-03:
  1. lista de la semana con tallas y colores;
  2. envío al dueño y mensaje;
  3. marcas con un faltante no comprado y trasladado;
  4. compra mixta con el fondo;
  5. encomienda al terminal con flete y pasajes desde la caja;
  6. conteo por partes con un faltante;
  7. observación, recuento y aprobación;
  8. comprobación del stock, el kárdex, la deuda y el resumen de la caja;
  9. abono y anulación.

  Verificar que pasa.
- [x] 8.4 Ejecutar `mvn -o test` completo. Verificar que pasan todas las pruebas, incluida `ArquitecturaModulosTest`.

## Workflow follow-up

- Archivar el cambio después de revisarlo y sincronizar los specs.
