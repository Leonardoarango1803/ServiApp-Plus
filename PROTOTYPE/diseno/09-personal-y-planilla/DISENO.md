# Personal y planilla

Prototipo navegable: abrir [index.html](index.html) en el navegador, o entrar desde [Inicio y menú](../01-inicio-y-menu/index.html) con Dinero. El botón "Prototipo" no es parte del producto: cambia la hora y muestra la vista de celular. Los datos vuelven al inicio al recargar la página.

## Idea

Cada tienda se dibuja con su gente. Quien ya llegó está en su puesto: la caja, el estante, las cajas del almacén o la escalera. Quien falta marcar es una silueta. Al marcarlo, entra por la puerta.

Cada pago es un sobre con billetes. Al pagarlo, el sobre se cierra con un sello.

De tu [referencia de personal](../../escritorio/personal/REFERENCIAS.md) salen el plano que se ocupa al llegar cada persona y la credencial. El plano de oficina en 3D se cambió por la tienda.

## Pantallas

| Pantalla | Qué se hace |
|---|---|
| Asistencia | Ver quién llegó, marcar el día, revisar la libreta de la semana y atender a quien dejó de venir |
| Turnos | Armar el horario de la semana, crear tipos de turno y ver cuánta gente hay a cada hora |
| Pagos | Pagar uno o varios sobres, ver los que siguen y los ya pagados |
| Pago | Ver los días, lo que gana y lo que se descuenta; agregar un bono, confirmar, pagar, anular y ver la boleta |
| Equipo | Buscar personas, registrar a alguien y definir los puestos con su sueldo |
| Persona | Ver su credencial, cómo cobra y lo que debe; dar un adelanto, cambiar su sueldo o darla de baja |

En celular, el menú de abajo cambia a estas pantallas y los turnos muestran solo las horas.

## Reglas

Asistencia y turnos:

- Un día se marca como completo, medio día, descanso, falta justificada o falta sin aviso. En un día futuro solo se puede marcar un descanso.
- Si alguien de medio día sale más tarde, hay que elegir: contar el día completo o pagar horas extra.
- "Marcar según el horario" muestra primero la lista. Quien lleva días sin venir sale desmarcado, y lo que ya estaba marcado no cambia.
- Con dos días seguidos sin venir sale un aviso, hasta anotar qué pasó.
- Un día que ya está en un pago hecho no se cambia sin anular ese pago.
- Dos turnos de una persona no se pueden cruzar. Un turno puede pasar la medianoche.

Pagos:

- Se cobra por día trabajado o con sueldo fijo; cada día, semana, quincena, mes o al terminar.
- No se paga si falta marcar un día.
- Los adelantos y las compras se descuentan solos, sin dejar el pago en negativo. Lo que no alcanza pasa al siguiente.
- El descuento de un adelanto o una compra se puede bajar. Un bono u otro descuento pide su concepto.
- El dinero sale de la caja de la sede, del fondo de guardado o por fuera de la tienda. Si no alcanza, no se paga.
- Anular un pago pide un motivo y devuelve el dinero y los descuentos a como estaban.
- Un sueldo nuevo vale desde una fecha que aún no se pagó. Los días anteriores se pagan con el sueldo de antes.
- Al dar de baja a alguien se crea su liquidación. Si debe más de lo que cobra, se elige dejarlo pendiente o perdonarlo con un motivo.
- Cambiar el sueldo de un puesto no cambia lo que ya gana el equipo.
- Sin animación, si la persona pidió menos movimiento.

## Ya decidido

Sale de tus respuestas del 11 de diciembre y de la [propuesta de planilla](../../../openspec/changes/archive/2026-12-11-planilla/proposal.md):

- **Descansos:** los acuerdan el cajero o el dueño con cada persona, pueden cambiar cada semana y no se pagan. Por eso el sistema no los marca solo: un día sin marcar cuenta para el aviso de dos días sin venir. La casilla "Marcar descanso en los días sin turno" es opcional y empieza apagada.
- **Quién marca:** el cajero o el dueño, como en la libreta. Los días se proponen desde el horario. No hay reloj ni marcación propia.
- **De dónde sale el pago:** de la caja, como gasto del día; también del fondo de guardado o por fuera. Con la caja compartida de la sede, la administradora paga desde la caja que esté abierta. Con una caja por usuario, necesita abrir la suya.
- **AFP, ONP, gratificación, CTS y vacaciones:** no se calculan por ahora. Se guardan el régimen y la pensión de cada persona para un cambio posterior, y la boleta es interna.

## Por definir

- **Feriados trabajados:** no se habló de ellos. Por ahora se pagan como un día normal, y un extra se agrega como bono.
- **Medio día con sueldo fijo:** si el turno del sábado es de medio día, a quien tiene sueldo fijo se le descuenta medio día, aunque haya cumplido su turno. Conviene descontar solo lo que faltó de su turno.
- **Ver el monto antes de cobrar:** el prototipo lo muestra y avisa que puede cambiar. La alternativa es mostrarlo recién al confirmar el pago.

## Quién ve qué

| Rol | Alcance |
|---|---|
| Cajero | Asistencia de su sede. Marca los días |
| Encargada de sede | Asistencia, turnos y equipo de su sede. No edita las fichas |
| Encargada de personal | Asistencia, turnos y equipo de todas las sedes. Crea, edita y da de baja |
| Administrador | Todo, con pagos, sueldos, adelantos y puestos |

Solo quien administra ve cuánto gana cada persona. La encargada de sede ve en la libreta lo que cada uno tiene por descontar, igual que el cajero, porque los adelantos salen de su caja. La encargada de personal no ve ningún monto: al crear a alguien, la administradora completa cuánto gana, y al darlo de baja, paga su liquidación.

## Lo tuyo

Cada persona consulta lo suyo desde el celular. Solo mira: no marca, no cambia y no ve lo de nadie más.

| Pantalla | Qué muestra |
|---|---|
| Tus turnos | Si trabaja hoy y mañana, su semana y quién más tiene turno hoy en su sede |
| Tus días | Su mes en calendario y los totales. Al tocar un día salen su turno, su asistencia y cuándo se pagó |
| Tus pagos | Cuándo cobra, cuánto lleva, lo que gana, lo que se descuenta y las boletas anteriores |

- Quien no usa ningún módulo entra directo aquí. En el control "Prototipo" es el rol Trabajador, con Leonardo de ejemplo.
- El cajero, la almacenera y la encargada de sede llegan desde su perfil, con "Ver lo tuyo". Conservan su menú.
- A quien gana por día se le muestra lo que lleva hasta hoy. A quien tiene sueldo fijo, lo que recibirá.
- Si falta marcar un día, se le avisa para que lo pida antes del pago.

Falta en el backend: rutas para que cada persona consulte solo sus turnos, su asistencia, sus pagos y su boleta. Hoy todo pide permisos de Personal o Planilla, que muestran a todo el equipo.

**Vista del cajero:** en el control "Prototipo" se elige el rol. El cajero ve solo la asistencia de su sede y marca los días. No ve turnos, pagos, equipo ni cuánto gana cada persona. En la libreta sí ve lo que cada uno tiene por descontar y el día en que cobró. Un día que ya está en un pago no lo puede cambiar: se lo pide a la administradora. En el backend falta separar ese permiso: `PERSONAL:VER`, que hace falta para ver la libreta, también permite consultar las condiciones de pago de cada empleado. Lo mismo pasa con las dos encargadas.

Sin diseñar: permisos y vacaciones pedidos con anticipación, copiar el horario de una semana a otra, planilla oficial y reportes de personal. Las personas y los montos son de ejemplo.
