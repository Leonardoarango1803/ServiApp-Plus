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

- Un día se marca como completo, medio día, descanso, falta justificada o falta sin aviso. En un día futuro solo se puede marcar un descanso, o aceptar un permiso.
- Si alguien de medio día sale más tarde, hay que elegir: contar el día completo o pagar horas extra.
- "Marcar según el horario" muestra primero la lista. Quien lleva días sin venir sale desmarcado, y lo que ya estaba marcado no cambia.
- Con dos días seguidos sin venir sale un aviso, hasta anotar qué pasó.
- Un día que ya está en un pago hecho no se cambia sin anular ese pago.
- Dos turnos de una persona no se pueden cruzar. Un turno puede pasar la medianoche.
- "Copiar semana" repite el horario de una semana en una, dos, tres o cuatro semanas seguidas, para todos o para algunos. Antes de copiar se ve cuántos turnos son, quién tiene permiso y si hay un feriado.
- Una semana sin horario ofrece copiar la última que lo tiene.
- Al copiar, los días que ya tienen turno se quedan como están, salvo que se elija cambiarlos. Nunca se tocan los días pasados, los ya marcados ni los permisos. Un turno que tenía alguien antes de su permiso sí se copia.
- La copia se puede deshacer. Lo que se cambió o se marcó después se queda.

Pagos:

- Se cobra por día trabajado o con sueldo fijo; cada día, semana, quincena, mes o al terminar.
- Con sueldo fijo se descuenta solo lo que faltó del turno. Un turno de medio día cumplido no se descuenta. Falta revisar que el servidor calcule igual.
- No se paga si falta marcar un día.
- Los adelantos y las compras se descuentan solos, sin dejar el pago en negativo. Lo que no alcanza pasa al siguiente.
- El descuento de un adelanto o una compra se puede bajar. Un bono u otro descuento pide su concepto.
- El dinero sale de la caja de la sede, del fondo de guardado o por fuera de la tienda. Si no alcanza, no se paga.
- Anular un pago pide un motivo y devuelve el dinero y los descuentos a como estaban.
- Un sueldo nuevo vale desde una fecha que aún no se pagó. Los días anteriores se pagan con el sueldo de antes.
- Al dar de baja a alguien se crea su liquidación. Si debe más de lo que cobra, se elige dejarlo pendiente o perdonarlo con un motivo.
- Dar de baja quita el acceso al sistema solo si quien lo hace también gestiona usuarios, y a una persona administradora solo se lo quita otra. Si no, la baja se guarda y la ficha avisa que falta quitar el acceso. Quien puede quitarlo lo hace desde ese aviso. Vincular a alguien con su usuario pide el mismo permiso; el usuario se elige de una lista. Si la persona no aceptó su invitación, se cancela. La única persona administradora no se puede dar de baja. El servidor ya cancela la invitación, protege a la única persona administradora ([proteger-usuarios-y-roles](../../../openspec/changes/archive/2026-12-25-proteger-usuarios-y-roles/proposal.md)) y pide el permiso para quitar el acceso y para vincular; la ficha recibe el aviso en `accesoPendiente` ([separar-cese-y-acceso](../../../openspec/changes/archive/2026-12-27-separar-cese-y-acceso/proposal.md)). Para verlo, en "Prototipo" están la encargada de personal que gestiona usuarios y la que no. Ángel, en "Ver cesados", es el ejemplo de alguien que todavía puede entrar.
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

## Quién ve qué

| Rol | Alcance |
|---|---|
| Cajero | Asistencia de su sede. Marca los días |
| Encargada de sede | Asistencia, turnos y equipo de su sede. No edita las fichas |
| Encargada de personal | Asistencia, turnos y equipo de todas las sedes. Crea, edita y da de baja |
| Administrador | Todo, con pagos, sueldos, adelantos y puestos |

Solo quien administra ve cuánto gana cada persona. La encargada de sede ve en la libreta lo que cada uno tiene por descontar, igual que el cajero, porque los adelantos salen de su caja. La encargada de personal no ve ningún monto: al crear a alguien, la administradora completa cuánto gana, y al darlo de baja, paga su liquidación.

## Lo tuyo

Cada persona consulta lo suyo desde el celular. No marca asistencia, no cambia nada y no ve lo de nadie más. Lo único que puede hacer es pedir un permiso o vacaciones.

| Pantalla | Qué muestra |
|---|---|
| Tus turnos | Si trabaja hoy y mañana, su semana y quién más tiene turno hoy en su sede |
| Tus días | Su mes en calendario y los totales. Al tocar un día salen su turno, su asistencia y cuándo se pagó |
| Tus pagos | Cuándo cobra, cuánto lleva, lo que gana, lo que se descuenta y las boletas anteriores. El monto se ve antes de cobrar, con el aviso de que puede cambiar |
| Permisos | Pedir un permiso o vacaciones, y ver la respuesta |

- Quien no usa ningún módulo entra directo aquí. En el control "Prototipo" es el rol Trabajador, con Leonardo de ejemplo.
- El cajero, la almacenera y la encargada de sede llegan desde su perfil, con "Ver lo tuyo". Conservan su menú.
- A quien gana por día se le muestra lo que lleva hasta hoy. A quien tiene sueldo fijo, lo que recibirá.
- Si falta marcar un día, se le avisa para que lo pida antes del pago.

Falta en el backend: rutas para que cada persona consulte solo sus turnos, su asistencia, sus pagos y su boleta. Hoy todo pide permisos de Personal o Planilla, que muestran a todo el equipo.

## Resumen del mes

Se abre desde Equipo y desde Tus reportes. Muestra el mes de cada persona como una fila de cuadritos, igual que en la libreta, y los totales junto a los del mes anterior. Si el mes no ha terminado, se compara hasta el mismo día.

- Quien administra ve además cuánto pagó: los pagos entregados más los adelantos, por persona y por sede. Cuenta lo entregado en el mes, aunque sea por días del mes anterior. Lo que falta pagar va aparte.
- Las compras a cuenta no se suman, porque no es dinero que salió. Ya están descontadas de los pagos.
- Las encargadas ven los días, sin montos. La descarga tampoco los trae. El cajero no entra.
- No hay tardanzas, porque la libreta no guarda la hora de llegada.

Falta en el backend: un resumen por mes y sede, y datos de personal para armar reportes propios.

## Permisos y vacaciones

- La persona elige permiso, salud o vacaciones, los días y el motivo. En un permiso el motivo es obligatorio. Puede cancelar el pedido mientras no le respondan.
- El pedido aparece en Asistencia. Responden el administrador, la encargada de esa sede y la encargada de personal. El cajero lo ve, pero no responde ni quita permisos. Nadie responde su propio pedido.
- Antes de responder se ve quién queda con turno y qué horas no cubre nadie.
- Para no aceptar hay que escribir por qué.
- Al aceptar, sus turnos de esos días salen del horario y no se le puede asignar otro. Si se quita el permiso, los turnos vuelven. No se puede quitar si algún día ya está en un pago.
- A quien cobra por día no se le pagan esos días. A quien tiene sueldo fijo, quien responde elige si se descuentan los días que le tocaba venir.
- Se piden como máximo 30 días seguidos y desde hoy.
- Lo que se acuerda de palabra se registra en Turnos, con "Anotar".
- Al aceptar, no aceptar o quitar un permiso se ofrece **avisar por WhatsApp**. Se abre WhatsApp en el equipo de quien respondió, con el mensaje escrito, y esa persona lo envía. También está al ver un permiso aceptado. Sirve sobre todo para quien no entra al sistema.
- El mensaje no lleva el motivo de la persona ni dice que es por salud, porque puede leerse en una pantalla bloqueada. Si la ficha no tiene teléfono, se elige el contacto en WhatsApp.
- El sistema no envía ese mensaje solo ni anota que se envió: los avisos inmediatos por evento quedaron fuera del alcance de notificaciones.

Por definir:

- **Días de vacaciones que le quedan:** no se muestran, porque ya se decidió no calcular vacaciones por ahora.

Falta en el backend: los pedidos y sus respuestas, y marcar una falta justificada en un día futuro. Hoy un día futuro solo admite descanso.

**Vista del cajero:** en el control "Prototipo" se elige el rol. El cajero ve solo la asistencia de su sede y marca los días. No ve turnos, pagos, equipo ni cuánto gana cada persona. En la libreta sí ve lo que cada uno tiene por descontar y el día en que cobró. Un día que ya está en un pago no lo puede cambiar: se lo pide a la administradora. En el backend falta separar ese permiso: `PERSONAL:VER`, que hace falta para ver la libreta, también permite consultar las condiciones de pago de cada empleado. Lo mismo pasa con las dos encargadas.

Falta en el backend: copiar una semana de turnos y la lista de feriados. En el prototipo los feriados son de ejemplo.

Fuera de alcance, por decisión de la propuesta de planilla: PLAME, T-Registro, AFP, ONP, EsSalud, renta de quinta, gratificaciones, CTS, vacaciones e indemnización. Por eso no hay pantalla de planilla oficial.

Las personas y los montos son de ejemplo.
