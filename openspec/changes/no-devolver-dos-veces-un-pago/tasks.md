# Tasks

## 1. Pruebas que fallan antes de corregir

- [ ] 1.1 Pasarela simulada que devuelve el dinero y no responde a tiempo: la devolución queda anotada y un segundo intento no llega a la pasarela.
- [ ] 1.2 Dos devoluciones simultáneas del mismo cobro: la pasarela recibe una sola.
- [ ] 1.3 Lo mismo al cancelar un pedido pagado, y entregar el pedido mientras la devolución está pendiente.
- [ ] 1.4 Verificar que fallan con el código actual.

## 2. Corrección

- [ ] 2.1 Migración por empresa y estado `PENDIENTE` con su índice único (D1).
- [ ] 2.2 Separar `ReembolsosServicio` en anotar, pedir y cerrar (D1 y D2).
- [ ] 2.3 Agregar la clave y `consultarReembolso` a `PasarelaPago` y a la simulada, y la revisión de cada minuto (D3).
- [ ] 2.4 Agregar el cierre a mano y el aviso (D4). Impedir eliminar la cuenta con devoluciones pendientes.
- [ ] 2.5 Cancelar, entregar y renovar la reserva de un pedido web (D5).
- [ ] 2.6 Probar el apagado entre anotar y cerrar, el cierre a mano a la vez que el automático, y los permisos.

## 3. Documentación y verificación

- [ ] 3.1 Actualizar `backend/README.md`: devoluciones, la ruta nueva y qué debe cumplir una pasarela.
- [ ] 3.2 Correr las pruebas de `pagos`, `tiendaweb`, `notificaciones` y `ArquitecturaModulosTest`, y diez veces las nuevas.
- [ ] 3.3 Correr la suite completa con `mvn -o verify` una sola vez, al final. Debe terminar con 0 fallos.
- [ ] 3.4 Revisión de seguridad del diff, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Aprobado por el dueño el 2026-12-27, con las tres decisiones: cierre a mano a los 10 minutos, pedido retenido y volver a cancelar al confirmarse.
- Archivar con sincronización de specs y hacer el commit con `Closes #61`, cuando el dueño lo pida.
