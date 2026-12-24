# Design

## Context

`tienda-web` deja ya resueltos:
- el canal `WEB`;
- las reservas con vencimiento (`InventarioApi.reservar`, `extenderReserva` y `liberarReserva`);
- las rutas públicas resueltas por `FiltroContextoEmpresa`;
- la venta de pedido (`VentasApi.registrarDePedido`);
- el proceso periódico de pedidos.

El backend no tiene dependencias de pasarelas. Las llamadas HTTP salientes usan `RestClient`, como el captcha y WhatsApp. Ver proposal.md para el porqué.

## Goals / Non-Goals

**Goals:**
- Que agregar una pasarela real sea escribir una implementación de `PasarelaPago` sin tocar la tienda ni los pedidos.
- Que nunca se marque pagado un pedido sin la confirmación de la pasarela con el monto correcto.
- Que la plataforma nunca toque datos de tarjeta: solo checkout alojado o redirección.

**Non-Goals:**
- Pasarelas reales.
- Liquidaciones de plataforma.
- Pagos con POS.
- Tokenización de tarjetas propia.

## Decisions

### D1. Módulo `tienda/pagos` (`pe.gestion.pagos`) y contrato `PasarelaPago`
La interfaz `PasarelaPago` (código y capacidades) ofrece:
- `verificarCredenciales(cred)`;
- `crearCobro(cred, SolicitudCobro) → CobroCreado(idExterno, urlPago)`;
- `consultar(cred, idExterno) → EstadoExterno(estado, monto, moneda, comision, medio)`;
- `verificarNotificacion(cred, headers, body) → Optional<idExterno>`;
- `reembolsar(cred, idExterno, monto) → ResultadoReembolso`.

Las implementaciones son beans y se eligen por código. El módulo publica el contrato `compartido.api.CobrosEnLinea`, que usa tiendaweb:
- `crearCobro(pedidoRef, monto, venceEn)`;
- `reembolsar(pedidoRef, monto, motivo)`;
- `disponible()`.

Tiendaweb recibe los cambios de estado por el evento de Spring `CobroCambiado(pedidoRef, estado)`. Así pagos no conoce los pedidos.

*Alternativa descartada:* poner los pagos dentro de tiendaweb, lo que impediría reutilizarlos en suscripciones o en mostrador más adelante.

### D2. Catálogo en control y directorio de notificaciones
La migración de control (plataforma) crea:
- `pasarela (codigo PK, nombre, medios jsonb, modelos jsonb, reembolso_parcial, activa)`, sembrada con `SIMULADA`;
- el módulo `PAGOS_EN_LINEA` con sus permisos y planes;
- `cuenta_pasarela_directorio (token PK, empresa_id, cuenta_id)`.

El token es un valor aleatorio de 32 bytes que forma parte de la URL de notificación: `/api/v1/publico/pagos/notificaciones/{token}`. `FiltroContextoEmpresa` resuelve la empresa por el token. La seguridad real la da la verificación de la firma y la consulta a la pasarela.

### D3. Credenciales cifradas
`cuenta_pasarela.credenciales` guarda un JSON cifrado con AES-256-GCM (`javax.crypto`), con IV aleatorio por valor y la clave `PAGOS_CLAVE_CIFRADO` (32 bytes en base64). Sin la clave, el módulo arranca deshabilitado y lo informa. Las vistas muestran `••••` más los últimos 4 caracteres. Los registros y los errores pasan por un enmascarador.

*Alternativa descartada:* un servicio de secretos externo, que exige infraestructura.

### D4. Cobros y eventos en la base de empresa
- `cobro`: id, pedido_ref, cuenta_id, pasarela, modo, monto, moneda, estado, id_externo, url_pago, vence_en, comision, neto, medio, version.
- `cobro_evento`: origen, estado, payload resumido sin datos sensibles, recibido_en, y la clave de deduplicación `(id_externo, estado)`.
- `reembolso`: monto, motivo, tipo (PASARELA o MANUAL), referencia, resultado.

Las transiciones se hacen con `SELECT … FOR UPDATE` sobre el cobro. Un evento que no cambia el estado se ignora, y eso da la idempotencia.

### D5. Flujo de confirmación
1. La notificación verifica la firma; si falla, 401.
2. Responde 200 rápido, con el procesamiento asíncrono tras el commit del evento recibido.
3. Consulta la pasarela y aplica el estado.
4. Si el estado es APROBADO, compara monto y moneda.
5. Publica `CobroCambiado`.

El retorno del cliente (`/publico/tiendas/{slug}/pedidos/{numero}/pago`) también consulta a la pasarela antes de mostrar el estado.

`CobrosProgramados` corre cada minuto. Consulta los cobros sin cambio por más de 5 minutos y expira los vencidos: primero consulta, para no expirar un pago aprobado sin notificar.

### D6. Pedido y reserva
Al registrar un pedido con pago en línea, tiendaweb hace todo en la misma transacción:
- reserva con `venceEn = ahora + tiempo para pagar`;
- crea el pedido `ESPERANDO_PAGO`;
- llama a `crearCobro`.

Si la pasarela falla, hace rollback. Con APROBADO, extiende la reserva y pasa el pedido a `PAGADO`. Con EXPIRADO, pasa el pedido a `EXPIRADO`. Si el pago se aprueba tarde, intenta `reservar`, y si no alcanza deja el pedido `PAGADO_SIN_STOCK`.

### D7. Pasarela simulada
`PasarelaSimulada` guarda sus cobros en memoria (Caffeine, 24 h). Sirve una página HTML mínima en `/api/v1/publico/pagos/cobros-simulados/{cobroId}` con tres botones: aprobado, rechazado, sin respuesta. Firma sus notificaciones con HMAC-SHA256 usando la credencial secreta de la cuenta y las envía a la URL de notificación. Las pruebas la usan sin red, llamando a su servicio directamente.

### D8. Venta y caja
La lista `MEDIO_PAGO` recibe el ítem global `PAGO_EN_LINEA` con el atributo `efectivo=false` y `editable=false`. La caja ya suma solo los medios en efectivo a su saldo.

`registrarDePedido` recibe el pago fijo con su referencia (`cobro_id`) y rechaza otros pagos que lo reemplacen.

### D9. Nombres de las rutas
Las rutas siguen la convención de `backend/README.md`. Por ejemplo, verificar una cuenta es `POST /api/v1/cuentas-pasarela/{cuentaId}/verificacion` y pasarla a producción es `PATCH /api/v1/cuentas-pasarela/{cuentaId}/ambiente`. Un reembolso es un recurso del cobro: `POST /api/v1/cobros-en-linea/{cobroId}/reembolsos`. La consulta de la conciliación va con sus filtros en la consulta: `GET /api/v1/cobros-en-linea/conciliacion?desde=&hasta=`.

## Risks / Trade-offs

- **[Respuesta lenta de la pasarela al crear el cobro]** → Timeout de 10 s y 503 al cliente. La transacción de base se mantiene abierta durante la llamada: es aceptable porque el lote está acotado por el semáforo de la tienda.
- **[Notificaciones que llegan antes que el commit del cobro]** → Si no encuentra el cobro, la notificación responde 200 y el proceso de consulta lo recupera.
- **[Pérdida de la clave de cifrado]** → Las cuentas deben volver a conectarse. Se documenta respaldarla como secreto.
- **[Pago tardío sin stock]** → Estado explícito y aviso en la bandeja. La tienda decide entre entregar después o reembolsar.

## Migration Plan

1. Desplegar las migraciones aditivas de control y de empresa.
2. Configurar `PAGOS_CLAVE_CIFRADO`.
3. Activar `SIMULADA` solo en desarrollo y para demostraciones.
4. Rollback: desactivar el módulo o la pasarela. Los cobros en curso siguen consultándose hasta su estado final.
