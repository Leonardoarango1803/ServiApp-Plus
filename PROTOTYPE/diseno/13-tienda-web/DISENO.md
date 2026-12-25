# Tienda web

Prototipo navegable: abrir [index.html](index.html) en el navegador, o entrar desde [Inicio y menú](../01-inicio-y-menu/index.html) con Vender > Tienda web. El botón "Prototipo" no es parte del producto: cambia entre la tienda y el cliente, el rol, una tienda abierta o recién creada y la hora, hace que un precio cambie mientras el cliente compra, prueba la comprobación contra robots y los estados del chat, y muestra la vista de celular. Los datos son de ejemplo y vuelven al inicio al recargar la página.

## Idea

El cliente llena una bolsa de papel y la tienda la despacha. Es la misma bolsa en los dos lados: los productos caen en ella al comprar, llega a la repisa de pedidos con su número, y se cierra cuando está lista.

La tienda del cliente es un puesto de mercado, con un toldo del color que elige la empresa. No usa el paisaje ni el menú del sistema, porque es la cara del negocio y no la de ServiApp Plus.

Las dos caras comparten los datos: un pedido hecho como cliente aparece en la bandeja, y lo que hace la tienda se ve en el seguimiento.

## Pantallas de la tienda

| Pantalla | Qué se hace |
|---|---|
| Pedidos | Ver tres repisas, por confirmar, preparando y listos, quiénes están pagando en línea, buscar los terminados, y ver cuántos intentos frenó la tienda en 24 horas |
| Un pedido | Confirmarlo, ajustarlo, marcar lo que ya está en la bolsa, entregarlo y cobrarlo, o cancelarlo |
| Vitrina | Encender lo que se muestra, producto por producto o por categoría, describirlo, escribir sus medidas, elegir qué tallas y colores se ven, y ordenar los productos arrastrándolos o con su número de puesto |
| Entregas | Habilitar el recojo por sede y las zonas de envío con su costo y mínimo, y elegir de qué almacén salen los productos de cada una |
| Tienda | Abrirla o cerrarla, y cambiar sus datos, canales, medios de pago, aspecto, anuncios con su imagen y sus fechas, stock y límites, viendo cómo queda |

Una tienda recién creada muestra qué falta para abrirla.

## Pantallas del cliente

| Pantalla | Qué se hace |
|---|---|
| Portada | Buscar, elegir una categoría y poner productos en la bolsa |
| Producto | Ver el precio, la oferta y si quedan pocos |
| Producto con oferta por poco tiempo | Ver en un reloj cuánto falta para que termine, o las unidades que quedan a ese precio, con las de su bolsa atenuadas |
| Producto con tallas y colores | Elegir el color y la talla en una prenda colgada del puesto, que se tiñe y cambia de tamaño |
| Producto con un tercer atributo | Elegir también, por ejemplo, manga corta o larga. El dibujo cambia y el precio propio de una opción se lee en su botón |
| Producto con un solo atributo | Elegir solo, por ejemplo, el aroma de una vela |
| Pronto en oferta | Ver desde el día anterior a qué hora empieza una oferta con horario y cuánto costará |
| Guía de medidas | Ver el producto entre dos reglas que crecen con cada talla, y escribir cuánto mide una prenda propia para saber qué talla le queda |
| Tu bolsa | Cambiar cantidades, cambiar la talla o el color de lo que ya puso, elegir la entrega, dejar los datos, usar un cupón, y pagar en línea o pedir |
| Comprobación | Pedir y escribir por el chat pasan por una comprobación de que es una persona. Casi siempre pasa sola |
| Conversación | Escribirle a la tienda, leer las respuestas y seguir desde el mismo equipo. El botón avisa los mensajes nuevos |
| Pagar | La página de la pasarela, con botones para probar otros finales |
| Página de una campaña | Llegar desde el enlace compartido, ver hasta cuándo dura, sus ofertas y sus productos, y ponerlos en la bolsa |
| Mi pedido | Ver en qué va, cancelarlo si aún no se confirma, o encontrarlo con su número y código |

## Contraste con lo ya decidido

| Decidido antes | En el diseño |
|---|---|
| Hay dos canales, WhatsApp y la página | Dos botones al final de la bolsa. Si solo hay uno, sale uno |
| El stock se aparta al confirmar, al pedir o nunca | Se elige en Tienda. Si no alcanza, la bolsa dice "Falta stock" y se ofrece ajustar |
| Una reserva vence y el pedido sigue confirmado | La bolsa lo avisa y se puede volver a apartar |
| Un pedido solo se ajusta hacia abajo y con motivo | El motivo se muestra al cliente |
| La entrega registra la venta, baja el stock y suma a la caja | Se dice antes de entregar, y se elige cómo pagó y el comprobante |
| El cliente cancela solo mientras está por confirmar | Después el botón desaparece |
| Un pedido con pago en línea no se confirma: al pagarse pasa directo a prepararse | Llega a la repisa Preparando con la cápsula "Pagado" prendida a la bolsa |
| Mientras el cliente paga, los productos quedan apartados | La tienda lo ve en "Esperando el pago", con su cuenta regresiva. No hay nada que hacer hasta que pague |
| Si no paga a tiempo, el pedido vence y suelta sus productos | El cliente puede pedir lo mismo otra vez con un botón |
| Un pago tardío puede encontrar el stock agotado | La bolsa dice "Falta stock", y se aparta cuando haya o se cancela y se devuelve |
| Cancelar un pedido pagado devuelve el dinero | El diálogo dice cuánto. Quien no puede devolver pagos no puede cancelarlo |
| Al entregar un pedido pagado, el dinero no entra a la caja | "Ya pagó" en vez de "Cobra" |
| El pago en línea solo funciona en la página | Al elegirlo se va el botón de WhatsApp. No se puede apagar la página mientras esté encendido |
| Los precios del pedido no cambian | El pedido guarda los suyos |
| El seguimiento pide número y código | Un dato equivocado no dice cuál falló |
| Un teléfono bloqueado no puede pedir | El mensaje no le dice que está bloqueado |
| Un modelo es un solo artículo, con el rango de precios de sus variantes | Una sola tarjeta que dice "Desde" cuando alguna talla tiene precio propio |
| Publicar un modelo publica todas sus variantes, también las que se generen después, salvo las excluidas | Se enciende el modelo entero. Al abrirlo, una tabla de talla por color marca cuáles se ven |
| Un modelo tiene de 1 a 3 atributos. Con tres, su stock es una tabla por cada valor del tercero | Igual al elegir qué se ve en la tienda, con un enlace para ocultar o mostrar una tabla completa |
| Una variante no se publica sola | No aparece suelta en la vitrina |
| Cada variante tiene su stock y su precio | El precio y "Últimas unidades" son los de la talla y el color elegidos |
| La página de una campaña abre solo en sus fechas y si la campaña vende por WhatsApp o por la página | Fuera de eso dice "Esta campaña no está disponible", sin contar por qué, y ofrece la tienda y las campañas en curso |
| Una oferta puede valer en un solo canal | El precio grande es el de la página. Si por WhatsApp sale menos, lo dicen la tarjeta y la bolsa, con el total de cada camino |
| Una oferta puede tener horario. A la hora de fin deja de valer | La bolsa avisa hasta qué hora vale. Si termina antes de pedir, dice cuánto cuesta ahora |
| Con un límite de unidades, solo las que quedan llevan la oferta | La bolsa lo separa: "5 a S/ 6.50 y 2 a S/ 7.80". Igual con el máximo por compra |
| La tienda decide si dice cuántas unidades quedan | Se elige en Tienda, junto al stock. Apagado, dice "Unidades limitadas". En una tienda nueva viene apagado; la de ejemplo lo tiene encendido |
| El pedido guarda su precio de oferta y aparta sus unidades. Si se cancela o vence, vuelven | Igual en el prototipo. Al ajustar el pedido también conserva su oferta |
| Si el total ya no es el que vio el cliente, el pedido no se registra | Un aviso dice qué producto cambió, por qué y el total nuevo. El cliente decide si sigue o vuelve a su bolsa, sin perder sus datos |
| Cada producto publicado tiene un orden | El número de la tarjeta es su lugar en la tienda. Ordenar es un borrador: nada cambia hasta tocar "Listo" |
| Hay hasta 5 anuncios, con orden, fechas y un enlace a una categoría o a un modelo | Una tira de seis semanas muestra cuándo sale cada uno y qué días quedan sin anuncio. Se puede ver cómo quedará la portada ese día |
| Cada sede de recojo y cada zona indica su almacén | Un selector en cada una. La tienda ofrece solo lo que hay ahí |
| El servidor rechaza un pedido sin la comprobación, también si el servicio no responde | El mensaje no culpa al cliente, conserva lo escrito y le da el WhatsApp de la tienda |
| El visitante no ve las notas internas ni quién lo atiende | Solo dice "La tienda" o "Mensaje automático" |
| El chat vence a los 30 días sin mensajes | Lo dice y ofrece empezar otro |
| La tienda ve cuántos rechazos hubo por motivo, sin direcciones de internet | Un resumen al final de Pedidos, con lo que conviene hacer. Primero van los que pueden ser clientes |
| La tienda cerrada no se ve, pero un pedido hecho sí | Igual en el prototipo |

## Quién ve qué

| Permiso | Rol de ejemplo | Qué puede hacer |
|---|---|---|
| `TIENDA_WEB:PEDIDOS` | Cajero | Atender los pedidos de su sede y bloquear teléfonos |
| `TIENDA_WEB:PEDIDOS` y `VENTAS:CREAR` | Cajero | Además, entregar |
| `PAGOS_EN_LINEA:REEMBOLSAR` | Administrador | Además, cancelar un pedido ya pagado |
| `TIENDA_WEB:CONFIGURAR` | Administrador | Vitrina, entregas y tienda |

## Reglas

- Los pedidos salen del más antiguo al más reciente. Sin respuesta, vencen a las 24 horas.
- Para abrir hacen falta dirección y nombre, un canal, un medio de pago, una forma de entrega y un producto. Mientras está abierta no se puede quitar el último de cada uno. El pago en línea cuenta como medio de pago.
- La dirección tiene de 3 a 40 letras, números o guiones. Al cambiarla, la anterior deja de funcionar.
- Cada forma de entrega usa el stock de una sede. Al cambiarla, la bolsa avisa si algo ya no alcanza.
- El mínimo de la zona se compara con los productos después de descuentos, sin contar el envío.
- El texto sobre el color del toldo es blanco u oscuro, el que se lea mejor.
- La tienda no agrega una prenda sin talla. El color ya viene puesto; la talla la elige siempre el cliente.
- Una talla agotada se ve tachada, pero se puede tocar: dice que se agotó y, si la hay en otro color, lo ofrece.
- El tercer atributo también lo elige siempre el cliente, porque puede cambiar el precio o no notarse en la foto. Si solo queda un valor a la vista, viene puesto y no se pregunta.
- Una opción se tacha si, con lo ya elegido, no queda ninguna. El aviso ofrece hasta dos salidas: otro color, otro valor del tercer atributo u otra talla.
- Cada talla y color es una línea aparte en la bolsa y en el pedido, para que quien prepara no se confunda.
- Al menos una variante queda a la vista. Para quitarlas todas se apaga el modelo, y al volver a encenderlo recuerda las que se habían ocultado.
- La guía tiene hasta cuatro medidas en centímetros. Cada medida se llena para todas las tallas o para ninguna. Sin medidas, el enlace no aparece.
- La talla sugerida es la primera cuya primera medida iguala o pasa la que escribió el cliente. No se guarda lo que escribe.
- Al cambiar una talla en la bolsa se conserva la cantidad, hasta lo que haya. Si esa talla ya estaba, se juntan en una línea.
- Tocar una oferta de la campaña muestra solo sus productos. Tocarla otra vez los muestra todos.
- Mientras dura una campaña, su lona sale en la portada, encima del anuncio.
- Las ofertas con hora de fin o con unidades limitadas salen primero en la portada, en "Por poco tiempo". Al buscar o elegir una categoría, esa parte se esconde.
- El reloj no corre segundo a segundo ni parpadea: informa sin apurar.
- Si el total baja mientras compra, el pedido sigue sin preguntar y el cliente ve cuánto paga de menos. Solo se pregunta cuando sube.
- Un producto que se enciende va al final. Desde su ficha se puede poner primero.
- Un anuncio sale y se va solo en sus fechas, las dos incluidas. Sin fecha inicial sale ya; sin fecha final queda hasta quitarlo.
- Si varios anuncios coinciden, salen juntos en su orden y se pasan con el dedo. No giran solos. Uno terminado cuenta dentro de los 5 hasta que se quita.
- Si dos ofertas alcanzan a un producto, se aplica la que más descuenta.
- Un modelo en oferta dice qué parte lo está: "20 % menos" si es todo, o "Talla L en oferta". Las tallas de una misma oferta comparten sus unidades.
- Una oferta que todavía no empieza no cambia el precio: se anuncia aparte y sin color de urgencia.
- La imagen de un anuncio es JPG, PNG o WebP, de 200 puntos de lado como mínimo y hasta 2 MB. El título va aparte para que se lea en el celular. Sin imagen, se dibujan los productos.
- Cambiar el almacén vale para los pedidos nuevos. Los ya hechos siguen saliendo de donde estaban.
- El chat se enciende y se apaga en Atención. Apagado, el botón no sale.
- Sin animación, si la persona pidió menos movimiento.

## Falta en el backend

- **Lo que ya está en la bolsa:** las marcas al preparar un pedido no se guardan. Si se recarga la página, se pierden.
- **Cancelar un pedido pagado que ya está listo:** el servidor lo cancela sin devolver el dinero ni pedir el permiso de reembolso. Solo devuelve en los pedidos pagados que aún se preparan. El prototipo devuelve en los dos casos.
- **Entregar después de una devolución parcial:** el servidor pide cobrar de nuevo lo que se devolvió, porque el total del pedido no baja. Un pedido pagado tampoco se puede ajustar.
- **Publicar una categoría:** el servidor publica solo los productos sueltos y se salta los modelos con tallas y colores. El prototipo publica los dos.

- **Qué ofrece cada promoción de la campaña:** el servidor entrega el nombre, el tipo y la fecha final, pero no el descuento ni sus productos. Sin eso no se pueden dibujar los carteles.
- **El máximo por compra de una oferta:** el servidor lo aplica, pero no se lo dice al cliente antes de llenar la bolsa.
- **Seguir solo si el total baja:** el servidor también rechaza el pedido cuando el total baja. La página tendría que enviarlo otra vez con el total nuevo.
- **La guía de medidas:** no existe en el servidor. Hay que guardar las medidas por modelo y talla, y entregarlas con el producto.
- **Guardar el orden de una vez:** el servidor lo cambia producto por producto. Hace falta una ruta que reciba la lista completa.
- **El lugar de un producto recién publicado:** el servidor le pone 0 y sale primero. El prototipo lo pone al final.
- **La marca "destacado":** el servidor la guarda, pero no cambia el orden. El diseño ya no la usa.
- **La campaña en la portada:** un anuncio solo lleva a una categoría o a un modelo, y la tienda no informa qué campañas están en curso.
- **Ofertas que vienen:** la tienda solo recibe las que ya están vigentes, sin la hora de inicio. Tampoco existe la opción de anunciarlas.
- **Anuncio sin imagen y cambiar su imagen:** el servidor exige una al crearlo y después solo deja cambiar los datos. Para otra imagen hay que quitarlo y crearlo de nuevo.
- **Ofertas de un modelo:** hay que confirmar que la portada entrega qué tallas o colores están en oferta, y no solo el precio menor.
- **Mensajes nuevos del chat:** el servidor no lleva la cuenta de los leídos por el visitante; la página la calcula al consultar.
- **El total por cada canal:** hay que confirmar que la bolsa puede calcular los dos antes de pedir.

La página no muestra los cupones de la campaña: la tienda decide a quién se los da.

Los cobros, las devoluciones y la conexión de la pasarela están en [Pagos en línea](../16-pagos-en-linea/DISENO.md). Los pedidos 119 a 127 son los mismos en los dos prototipos, pero cada uno guarda sus propios cambios.

## Necesita tu decisión

- **La dirección final de las tiendas.** Hoy es `serviapp.example/nombre`, un ejemplo. Falta comprar el dominio y elegir la forma: `dominio.pe/mi-tienda` o `mi-tienda.dominio.pe`. Lo ya construido funciona con la primera, que es la recomendada. En el prototipo se cambia en un solo lugar (`DOM`).
- **Anunciar ofertas antes de que empiecen.** Vende la visita de mañana, pero alguien puede esperar en vez de comprar hoy. El diseño lo deja a cada tienda; en una tienda nueva viene apagado.

## Fuera de alcance

- **Dominio propio por empresa:** la propuesta de la tienda lo deja para más adelante.
- **Cuentas de clientes:** el pedido se sigue con su número y código, sin registrarse.

No queda nada más por diseñar en este módulo.
