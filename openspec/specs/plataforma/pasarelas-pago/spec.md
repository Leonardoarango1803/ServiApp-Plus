# plataforma/pasarelas-pago Specification

## Purpose
Define qué pasarelas de pago ofrece la plataforma y con qué modelo de cobro, para que cada negocio conecte la suya y la plataforma pueda sumar pasarelas, incluida una propia, sin cambiar las tiendas.

## Requirements

### Requirement: Catálogo de pasarelas
La plataforma SHALL mantener un catálogo de pasarelas de pago. Cada pasarela tiene código, nombre, medios que soporta (por ejemplo TARJETA, YAPE, PAGO_EFECTIVO), modelos de cobro que admite, si admite reembolsos parciales, y estado activo. Un operador ADMIN SHALL activarlas y desactivarlas. Una pasarela desactivada MUST NOT aceptar cobros nuevos, pero sus cobros en curso siguen recibiendo notificaciones y consultas.

#### Scenario: Desactivar una pasarela
- **WHEN** el ADMIN desactiva una pasarela que tiene un cobro pendiente
- **THEN** no se pueden crear cobros nuevos con ella, y el cobro pendiente se sigue actualizando

### Requirement: Modelos de cobro
El sistema SHALL distinguir dos modelos de cobro:
- **`CUENTA_PROPIA`:** el negocio cobra en su cuenta de la pasarela y la pasarela le cobra su comisión.
- **`PLATAFORMA`:** la plataforma cobra y liquida al negocio. Queda reservado para una pasarela propia futura.

Conectar una cuenta con el modelo `PLATAFORMA` MUST responder 422 `MODELO_NO_DISPONIBLE` mientras ninguna pasarela activa lo admita.

#### Scenario: Modelo de plataforma no disponible
- **WHEN** una empresa intenta conectar una cuenta con el modelo `PLATAFORMA`
- **THEN** el sistema responde 422 `MODELO_NO_DISPONIBLE`

### Requirement: Pasarela simulada
La plataforma SHALL incluir la pasarela `SIMULADA`, que se comporta como una pasarela real con checkout alojado, notificaciones firmadas, consulta y reembolsos. Su página de pago permite elegir el resultado: aprobado, rechazado o sin respuesta. Solo admite el modo de prueba y MUST estar desactivada en producción, salvo que un ADMIN la active para demostraciones.

#### Scenario: Pago simulado aprobado
- **WHEN** un cliente paga un pedido con la pasarela `SIMULADA` y elige "aprobado"
- **THEN** la pasarela envía una notificación firmada y el pago queda aprobado
