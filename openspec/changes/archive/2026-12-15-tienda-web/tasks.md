## 1. Base: módulo, directorio y rutas públicas

- [x] 1.1 Crear el módulo Maven `tienda/tiendaweb` (`pe.gestion.tiendaweb`) con sus dependencias (compartido, catalogo, almacenes, inventario, ventas) y registrarlo en el `pom.xml` raíz y en `app`. Verificar que `ArquitecturaModulosTest` lo acepte.
- [x] 1.2 Escribir la migración de control `V1_15__tienda_web.sql` (plataforma). Debe crear la tabla `tienda_direccion` y sembrar el módulo `TIENDA_WEB` (dependencias VENTAS e INVENTARIO), los permisos `TIENDA_WEB:CONFIGURAR` y `TIENDA_WEB:PEDIDOS`, y su inclusión en los planes PRUEBA y PRO.
- [x] 1.3 Crear el contrato `compartido.api.DirectorioTiendas` y su implementación en plataforma: reservar dirección con palabras reservadas y 409 `DIRECCION_EN_USO`, publicar y despublicar, y resolver con caché que se invalida al cambiar.
- [x] 1.4 Abrir `/api/v1/publico/**` en `ConfiguracionSeguridad`. Agregar a `FiltroContextoEmpresa` la rama pública: resolver el slug y exigir empresa ACTIVA, esquema sano, tienda publicada y módulo activo; si falla, 404 `TIENDA_NO_DISPONIBLE`. El seguimiento queda disponible con la tienda despublicada. Probar que un token de otra empresa no cambia la empresa resuelta.

## 2. Configuración y catálogo público

- [x] 2.1 Escribir la migración de empresa de tiendaweb con las tablas de D4: tienda, recojo, zonas, productos publicados, pedidos, líneas, eventos, correlativo, teléfonos bloqueados y rechazos.
- [x] 2.2 Implementar la configuración de la tienda (`TIENDA_WEB:CONFIGURAR`):
  - datos con las validaciones de slug, WhatsApp y medios de pago;
  - canales `WHATSAPP` y `WEB`, con 422 `WHATSAPP_REQUERIDO`;
  - modo y plazos de reserva, modo y umbral de disponibilidad, y topes;
  - apariencia: logo, color y banners con vigencia;
  - recojo por sede con almacén, y zonas de delivery;
  - productos publicados individualmente, por categoría o por modelo (con variantes excluidas), con descripción, orden y destacados;
  - publicación con 422 `TIENDA_INCOMPLETA` y la lista de faltantes, y despublicación.
- [x] 2.3 Implementar el catálogo público con DTOs propios:
  - datos de la tienda con la clave pública del captcha;
  - categorías con productos publicados;
  - productos paginados con filtro por categoría y búsqueda sin tildes;
  - los modelos como un solo artículo con rango de precios, y el detalle con atributos y combinaciones;
  - precio vigente con la promoción del día, y disponibilidad por forma de entrega según el modo y el umbral;
  - banners vigentes.

  Probar que la respuesta no incluye costo ni stock.

## 3. Fotos de productos

- [x] 3.1 Crear `compartido.archivos.AlmacenArchivos` y su implementación en disco bajo `ARCHIVOS_DIR`, con rutas generadas por el servidor.
- [x] 3.2 Escribir la migración de catálogo `producto_foto`. Implementar la subida (tipo por contenido, 2 MB, dimensiones, 5 fotos con 422 `LIMITE_FOTOS`), el orden, la eliminación y la descarga con cabeceras de caché y `nosniff`. Agregar la ruta pública que solo sirve fotos de productos publicados. Probar el archivo disfrazado y el aislamiento entre empresas.

## 4. Reservas, cupón y venta de pedido

- [x] 4.1 Escribir la migración de inventario `reserva_stock` con `vence_en`. Ampliar `InventarioApi` con `reservar`, `extenderReserva`, `liberarReserva` y `disponibles`, usando bloqueo de filas y contando solo reservas vigentes. Probar dos reservas concurrentes sobre el último stock y una reserva vencida que deja de contar.
- [x] 4.2 Agregar `uso_cupon.pedido_ref` y ampliar `PromocionesVenta` con `reservarUso`, `pasarUsoAVenta` y `liberarPedido`. Probar que un cupón con límite cuenta los pedidos confirmados.
- [x] 4.3 Escribir la migración de ventas con `cargo_envio`, `origen` y `pedido_web_numero`, y reemplazar la vista de reportes. Implementar `VentasApi.registrarDePedido`: precios congelados, cargo de envío en el total, pagos y caja, salida de stock que libera la reserva, y uso del cupón pasado a la venta. Probar que reportes y rentabilidad no cuentan el envío y que anular la venta devuelve stock y cupón.

## 5. Pedidos web

- [x] 5.1 Implementar el cálculo público del carrito: líneas no válidas, disponibilidad, cupón con motivo, envío y pedido mínimo.
- [x] 5.2 Implementar el registro del pedido:
  - recálculo con 409 `PRECIOS_CAMBIARON`, 422 `SIN_STOCK`, `PEDIDO_MINIMO` y `CUPON_NO_VALIDO`;
  - canal habilitado (422 `CANAL_NO_HABILITADO`) y cantidad máxima por producto (422 `CANTIDAD_MAXIMA`);
  - reserva al registrar en modo `AL_PEDIR`;
  - correlativo consecutivo sin huecos y código de seguimiento con hash;
  - precios congelados;
  - canal `WHATSAPP`: enlace `wa.me` con el mensaje recortado a 20 líneas; canal `WEB`: resumen y enlace de consulta opcional.

  Probar dos pedidos concurrentes que reciben números consecutivos.
- [x] 5.3 Crear el contrato `AvisoPedidos` en notificaciones. Ampliar `ClienteWhatsApp` con el nombre de la plantilla y enviar el aviso después del commit, guardando el resultado en el pedido. Probar el aviso no configurado y el aviso fallido.
- [x] 5.4 Implementar el seguimiento y la cancelación por el cliente: 404 uniforme, comparación del código en tiempo constante, teléfono enmascarado y 409 `PEDIDO_NO_CANCELABLE`.
- [x] 5.5 Implementar la gestión de pedidos (`TIENDA_WEB:PEDIDOS`):
  - bandeja con filtros, búsqueda y contador, y detalle con historial;
  - ajuste antes de confirmar;
  - confirmación según el modo de reserva (reservar, extender o informar faltantes) y el cupón;
  - renovación de una reserva vencida;
  - listo;
  - entrega con `registrarDePedido` (exige `VENTAS:CREAR`);
  - cancelación con motivo.

  Validar las transiciones de estado con bloqueo del pedido. Probar que una venta rechazada conserva el pedido y la reserva.
- [x] 5.6 Crear la fuente `PEDIDO_WEB` de la bandeja de pendientes, con pendientes, reservas vencidas y confirmados antiguos. Crear el proceso cada 5 minutos que vence los pedidos sin confirmar, libera sus reservas y marca las reservas vencidas de los confirmados. Probar los tres modos de reserva.

## 6. Protección

- [x] 6.1 Generalizar el limitador por IP en `LimitadorPublico`, con los límites de consultas, pedidos y seguimiento como parámetros globales y respuesta 429 con `Retry-After`.
- [x] 6.2 Crear `VerificadorCaptcha` con la implementación de Turnstile (timeout y fail-closed), el parámetro `CAPTCHA_OBLIGATORIO` y un bean falso para las pruebas.
- [x] 6.3 Implementar en el registro, en el orden de D8:
  - campo trampa;
  - teléfono bloqueado, con su gestión;
  - topes por teléfono;
  - tope de pendientes de la tienda y semáforo por empresa con 503 `TIENDA_SATURADA`;
  - idempotencia con 409 `CLAVE_REUTILIZADA`;
  - `ip_hash` con HMAC;
  - registro de rechazos con su resumen de 24 horas y la limpieza a los 30 días.

  Probar cada rechazo de la spec.

## 7. Cierre

- [x] 7.1 Escribir una prueba de extremo a extremo:
  1. Una empresa configura y publica su tienda con los dos canales, recojo, una zona de delivery, un banner, un modelo con variantes, fotos y una promoción.
  2. Un visitante calcula su carrito y registra un pedido por WhatsApp con cupón, recibe el enlace `wa.me` y sigue el pedido. Otro compra por el canal `WEB`.
  3. La tienda ajusta el pedido, lo confirma (la tienda web muestra la reserva) y lo entrega; la venta tiene el cargo de envío y el stock baja.
  4. Otro pedido vence sin confirmarse. En una tienda con `AL_PEDIR`, una reserva vence y el stock vuelve a estar disponible.
  5. Un teléfono bloqueado y un captcha inválido son rechazados.
- [x] 7.2 Documentar en `backend/README.md` la tienda web: módulo, configuración, canales, apariencia, rutas públicas, pedidos y estados, modos de reserva, antiabuso, fotos y variables de entorno. Actualizar el párrafo de pruebas.
- [x] 7.3 Correr la suite completa (`mvn -o test`) sin fallos, incluido `ArquitecturaModulosTest`.
