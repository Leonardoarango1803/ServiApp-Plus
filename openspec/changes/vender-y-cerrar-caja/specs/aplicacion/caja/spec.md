# aplicacion/caja Specification

## Purpose
Permite llevar el efectivo de una caja durante el día, desde que se abre hasta que se cuenta y se cierra, sin adelantar cuánto debería haber.

## ADDED Requirements

### Requirement: Abrir la caja desde la pantalla
Quien tiene CAJA:OPERAR SHALL abrir una caja de su sede. La pantalla MUST proponer el monto que quedó en el último cierre y avisar si se abre con otro.

#### Scenario: Con lo que quedó
- **WHEN** el último cierre dejó 38.90 y el cajero abre sin cambiar el monto
- **THEN** la caja queda abierta con 38.90

#### Scenario: Con otro monto
- **WHEN** escribe 30.00
- **THEN** la pantalla avisa, antes de abrir, que la diferencia de 8.90 quedará registrada

#### Scenario: Ya la abrió otra persona
- **WHEN** otra persona abrió la caja un momento antes
- **THEN** la pantalla lo dice y muestra la caja abierta

#### Scenario: Sede sin cajas
- **WHEN** la sede todavía no tiene cajas
- **THEN** la pantalla lo explica y dice a quién pedirla

### Requirement: Mover dinero de la caja
La pantalla SHALL registrar ingresos, egresos y dinero guardado en el fondo, con su categoría y motivo, y mostrar los movimientos del más reciente al más antiguo. Un movimiento MUST NOT registrarse dos veces por un corte de conexión sin que la persona lo confirme.

#### Scenario: Egreso
- **WHEN** registra un egreso de 12.00 para pasajes
- **THEN** aparece primero en la lista

#### Scenario: Se corta, pero se registró
- **WHEN** el egreso se registra y la respuesta no llega
- **THEN** la pantalla consulta la caja, lo encuentra y lo da por hecho

#### Scenario: No alcanza el efectivo
- **WHEN** un cajero sin CAJA:SUPERVISAR registra un egreso mayor al efectivo que hay
- **THEN** la pantalla dice que no alcanza, sin decir cuánto hay

### Requirement: Efectivo esperado fuera de la vista del cajero
La pantalla MUST mostrar cuánto debe haber en el cajón solo si el backend lo entrega. MUST NOT calcularlo ni mostrar un total de efectivo por su cuenta.

#### Scenario: Cajero
- **WHEN** un cajero sin CAJA:SUPERVISAR abre Caja
- **THEN** ve el fondo inicial, los movimientos y los totales de Yape y tarjeta, sin el total de efectivo

#### Scenario: Encargada
- **WHEN** la encargada abre la misma caja
- **THEN** ve además cuánto debe haber

### Requirement: Contar y cerrar
Quien abrió la caja, o quien tiene CAJA:SUPERVISAR, SHALL cerrarla contando por billetes y monedas o escribiendo el total. La comparación MUST aparecer después de enviar el conteo. Si falta más que la tolerancia, MUST pedir una explicación. Al final se decide cuánto se guarda y se ve cuánto queda.

#### Scenario: Cuadra
- **WHEN** debe haber 130.00, cuenta 130.00 y guarda 100.00
- **THEN** la caja se cierra sin diferencia y la pantalla dice que quedan 30.00

#### Scenario: Corrige el conteo
- **WHEN** cuenta 120.00, ve que faltan 10.00 y vuelve a contar 130.00
- **THEN** la caja cierra con 130.00 y los dos conteos quedan registrados

#### Scenario: Falta dinero
- **WHEN** faltan 20.00 y la tolerancia es 5.00
- **THEN** no puede cerrar hasta escribir qué pasó

#### Scenario: Sobra dinero
- **WHEN** sobran 15.00
- **THEN** puede marcarlos como ventas sin registro o dejarlos como sobrante

#### Scenario: Entra una venta después de contar
- **WHEN** otra persona vende en efectivo en esa caja después del conteo
- **THEN** la pantalla explica qué pasó y pide contar otra vez, sin borrar lo demás

#### Scenario: Sede que registra solo el total del día
- **WHEN** la sede está en modo REPORTE_DIARIO
- **THEN** el cierre pide el efectivo contado y los totales de los otros medios, y muestra cuánto se vendió
