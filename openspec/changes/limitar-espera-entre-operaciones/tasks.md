# Tasks

## 1. Pruebas que fallan antes de corregir

- [ ] 1.1 Crear `EsperaEntreOperacionesTest`: con una cuenta ocupada, un cobro recibe 409 `OPERACION_OCUPADA`, no guarda nada y se puede repetir con la misma clave; el resto de la empresa responde mientras tanto. Probar bloqueo de fila y turno.
- [ ] 1.2 Agregar dos operaciones que se esperan entre sí (409) y la falta de conexiones (503).
- [ ] 1.3 Agregar el reembolso que espera más del límite después de llamar a la pasarela: queda registrado y la pasarela recibe una sola llamada. Lo mismo para un pago aprobado que llega por notificación y para la respuesta de un comprobante.
- [ ] 1.4 Agregar el contador de avisos: cinco consultas a la vez ocupan una sola conexión y no pierden avisos.
- [ ] 1.5 Verificar que 1.1, 1.2 y 1.4 fallan con el código actual, y que 1.3 falla con el límite puesto y sin D3.

## 2. Corrección

- [ ] 2.1 Agregar `app.bd.espera-bloqueo` y aplicarlo solo a las conexiones de empresa (D1). Verificar que control, migración y restauración no lo llevan.
- [ ] 2.2 Traducir los errores en `ManejadorErrores` (D2).
- [ ] 2.3 Crear `EsperaBloqueos.sinLimite` y usarla en pagos, facturación, mensajes y correos (D3), con la prueba que revisa las clases.
- [ ] 2.4 Limitar el refresco de avisos (D4).
- [ ] 2.5 Correr las pruebas nuevas diez veces seguidas sin fallos.

## 3. Documentación y verificación

- [ ] 3.1 Escribir en `backend/README.md` el límite, su configuración, los códigos nuevos y cuándo usar `sinLimite`.
- [ ] 3.2 Correr las pruebas de `finanzas`, `ventas`, `caja`, `pagos`, `facturacion`, `notificaciones` y `ArquitecturaModulosTest`. Todas en verde.
- [ ] 3.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos.
- [ ] 3.4 Revisión de seguridad del diff, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-26, con el máximo de 10 segundos.
- Archivar con sincronización de specs y hacer el commit con `Closes #54`, cuando el dueño lo pida.
