# Promociones, cupones y campañas

Prototipo navegable: abrir [index.html](index.html) en el navegador, o entrar desde [Inicio y menú](../01-inicio-y-menu/index.html) con Productos > Promociones. El botón "Prototipo" no es parte del producto: cambia el rol, la forma de registrar las ventas y la hora, y muestra la vista de celular. Los datos son de ejemplo y vuelven al inicio al recargar la página.

## Idea

El cordel de un puesto de mercado. Cada promoción es un cartel colgado con dos pinzas, con la oferta en letras grandes y el dibujo del producto. Una promoción en pausa queda colgando de una sola pinza. El color dice el tipo de oferta.

Los cupones son boletos con su talón. Las fechas del año son banderines: con color, si ya tienen campaña; en línea punteada, si falta prepararla.

Al crear una promoción, un cupón o una campaña, el cartel, el boleto o la lona cambian mientras se escribe.

## Pantallas

| Pantalla | Qué se hace |
|---|---|
| Promociones | Ver qué rige hoy, qué viene, qué está en pausa y qué terminó |
| Una promoción | Ver cuánto se vendió y se descontó, por canal y por sede, y lo que paga el cliente. Pausarla, editarla, terminarla antes o hacer otra igual |
| Cupones | Ver los vigentes y revisar por qué un código no pasa |
| Un cupón | Ver cuánto descontó, cuánto pagaron con él y cada venta donde se usó, con su cliente, canal y sede |
| Campañas | Ver las fechas del año y las campañas. Agregar una fecha propia u ocultar una sugerida |
| Una campaña | Copiar el enlace de su [página en la tienda web](../13-tienda-web/DISENO.md) y abrirla, ver lo vendido por canal frente a los días previos, sus promociones, cupones y productos, y ponerle una imagen |

El título de Campañas avisa la próxima fecha sin preparar: "En 19 días es Aniversario de la tienda". Desde su banderín, "Preparar campaña" llega con el nombre y las fechas puestos.

## Contraste con lo ya decidido

| Decidido antes | En el diseño |
|---|---|
| Cada línea recibe solo la promoción que más descuenta | Se dice arriba de la lista. Al crear una, avisa con cuáles coincide |
| Una promoción ya vendida solo cambia de nombre, se pausa o termina antes | El formulario deja solo el nombre. Para lo demás está "Hacer otra igual" |
| Una promoción usada no se alarga | "Terminar antes" solo acepta fechas anteriores a su fin |
| Un cupón usado no cambia su código ni su descuento, ni dura más | Esos campos quedan bloqueados |
| Un cupón desactivado no vuelve | Se avisa antes de desactivarlo |
| Una promoción o un cupón va en una sola campaña | Los de otra campaña salen bloqueados, con el nombre de esa campaña |
| Cancelar una campaña pausa sus promociones y desactiva sus cupones | La confirmación los lista uno por uno |
| Una campaña terminada no se cancela y una cancelada no se edita | No ofrece esos botones |
| Las fechas sugeridas se ocultan; las propias se editan o eliminan | Cada banderín ofrece lo que corresponde |
| El aviso de fecha sin campaña sale 21 días antes | El banderín se marca en ese plazo. Quien administra pasa de ahí a la regla en Ajustes |
| Los usos que cuentan son los de ventas no anuladas | Una venta anulada aparece en gris y no suma |
| Los resultados se comparan con un período igual, justo antes | "Antes" son los mismos días previos, y la pantalla dice desde cuándo |
| Las promociones necesitan ventas con sus productos | Si la tienda registra solo el total del día, lo explica |

## Quién ve qué

| Permiso | Qué puede hacer |
|---|---|
| `PRECIOS:VER` | Ver promociones, cupones, campañas y resultados, revisar un cupón, y abrir o copiar el enlace de una campaña |
| `PRECIOS:PROMOCIONES` | Además, crear, editar, pausar, terminar, desactivar y cancelar |

Es parte del módulo Precios, que viene en los planes de prueba y Profesional. Sin él, no aparece en el menú.

## Reglas

- No hay botón para eliminar promociones, cupones ni campañas: el servidor los conserva.
- El cartel avisa si algún producto quedaría por debajo de su costo. Es un aviso y deja guardar.
- Un horario lleva las dos horas, y la final va después de la inicial.
- El código de un cupón o de una campaña lleva de 3 a 40 letras, números o guiones, sin repetir aunque cambien las mayúsculas.
- Los usos de un cupón van del más nuevo al más antiguo, de 10 en 10 al inicio.
- Una promoción limitada a un canal o a una sede no muestra ese reparto.
- La imagen de una campaña pesa hasta 2 MB y mide de 200 a 4000 píxeles por lado. Sin imagen, se usa la lona dibujada.
- Las promociones de una campaña rigen en sus propias fechas. Si no son las mismas, lo avisa.
- Sin animación, si la persona pidió menos movimiento.

La letra de los carteles es Lilita One. Solo se usa en la oferta, los códigos y los nombres de campaña.

## Falta en el backend

- **Promociones de una campaña cancelada:** siguen unidas a ella y ya no se puede editar, así que no entran en otra campaña. La salida hoy es "Hacer otra igual".
- **Usos de un cupón, venta por venta:** el servidor guarda cada uso, pero solo entrega el total por cupón. Falta la lista con venta, fecha, sede, canal, cliente y descuento.
- **Resultados de una promoción por canal y sede:** el reporte da líneas, unidades y descuento, y filtra por una sede. Faltan lo vendido y el reparto por canal, que hoy solo se arma con un reporte personalizado.
- **Revisar un cupón:** el servidor lo revisa al calcular una venta con sus productos. Falta una consulta con solo el código, el monto y el canal.
- **Lona de la página pública:** el servidor guarda la imagen, no el dibujo por defecto. La tienda web tendría que dibujarlo.

## Decisiones del dueño

- **Venta anulada:** queda en la lista de usos, marcada, y no cuenta. La alternativa es no mostrarla.
- **Clientes en la lista de usos:** los ve cualquiera con `PRECIOS:VER`. La alternativa es pedir también permiso de Ventas y dejar solo los totales a los demás.

## Sin diseñar

No queda nada pendiente. Los 21 días del aviso se cambian en [Ajustes](../12-ajustes/DISENO.md) > Reglas > Precios, y Campañas lleva allí. Fuera de alcance, por la propuesta de promociones por canal: programas de puntos, envío de campañas a clientes y precios por canal fuera de una promoción.
