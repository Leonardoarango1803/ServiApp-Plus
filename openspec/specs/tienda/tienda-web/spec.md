# tienda/tienda-web Specification

## Purpose
Permite que cada empresa publique una tienda web propia, con su catálogo, sus precios, su apariencia y sus formas de entrega. La tienda vende por WhatsApp, por la misma página o por ambos canales, según lo que configure el negocio.

## Requirements

### Requirement: Módulo TIENDA_WEB
El sistema SHALL ofrecer el módulo contratable `TIENDA_WEB`, que depende de VENTAS e INVENTARIO y se incluye en los planes PRUEBA y PRO. Sus permisos son `TIENDA_WEB:CONFIGURAR` (configurar y publicar la tienda) y `TIENDA_WEB:PEDIDOS` (gestionar los pedidos). Sin el módulo activo, las rutas de gestión MUST responder 403. La tienda pública de esa empresa MUST responder 404 `TIENDA_NO_DISPONIBLE`, igual que una tienda inexistente.

#### Scenario: Plan sin el módulo
- **WHEN** una empresa con plan BASICO consulta la configuración de su tienda web
- **THEN** el sistema responde 403 porque el módulo `TIENDA_WEB` no está contratado

#### Scenario: Tienda de una empresa que perdió el módulo
- **WHEN** una empresa con la tienda publicada deja de tener el módulo `TIENDA_WEB` y un visitante abre su dirección
- **THEN** el sistema responde 404 `TIENDA_NO_DISPONIBLE`

### Requirement: Configuración de la tienda web
Un usuario con `TIENDA_WEB:CONFIGURAR` SHALL configurar la tienda web de su empresa con estos datos:
- la dirección (`slug`);
- el nombre público y una descripción breve;
- el número de WhatsApp de la tienda, en formato +51 de 9 dígitos que empieza con 9;
- el horario de atención, como texto;
- los medios de pago aceptados contra entrega, tomados de la lista de medios de pago de la empresa, sin "a cuenta";
- el mensaje de bienvenida.

#### Scenario: Configuración válida
- **WHEN** se configura la dirección "bodega-angel", el nombre "Bodega Ángel", el WhatsApp +51987654321 y los medios EFECTIVO y YAPE
- **THEN** la configuración queda guardada y la tienda todavía no es pública

#### Scenario: WhatsApp inválido
- **WHEN** se configura el WhatsApp "01 4567890"
- **THEN** el sistema rechaza la solicitud con 400 en el campo `whatsapp`

### Requirement: Canales de venta de la tienda
La tienda SHALL habilitar uno o ambos canales de venta:
- **`WHATSAPP`:** el cliente arma su pedido en la página y lo envía al WhatsApp de la tienda. Exige el número de WhatsApp configurado.
- **`WEB`:** el cliente completa la compra en la misma página y recibe la confirmación y el seguimiento ahí.

Con ambos canales habilitados, el cliente elige al finalizar. Cada pedido MUST guardar el canal por el que entró. La tienda MUST tener al menos un canal habilitado.

#### Scenario: Solo compra en la página
- **WHEN** la tienda habilita solo el canal `WEB` y no tiene WhatsApp configurado
- **THEN** la configuración se acepta y la tienda pública ofrece solo "Comprar aquí"

#### Scenario: WhatsApp sin número
- **WHEN** se habilita el canal `WHATSAPP` sin número de WhatsApp configurado
- **THEN** el sistema responde 422 `WHATSAPP_REQUERIDO`

### Requirement: Apariencia de la tienda
Un usuario con `TIENDA_WEB:CONFIGURAR` SHALL configurar la apariencia de la tienda:
- el logo (JPEG, PNG o WebP de hasta 1 MB);
- el color principal, en hexadecimal `#RRGGBB`;
- hasta 5 banners con imagen, título opcional, enlace opcional a una categoría o a un modelo, orden, y vigencia opcional desde y hasta.

La tienda pública MUST mostrar solo los banners vigentes, en su orden.

#### Scenario: Banner de una fecha especial
- **WHEN** se crea el banner "Día de la Madre" vigente del 1 al 11 de mayo, enlazado a la categoría "Regalos"
- **THEN** la tienda pública lo muestra entre esas fechas y deja de mostrarlo el 12 de mayo

### Requirement: Dirección única de la tienda
La dirección (`slug`) de la tienda SHALL tener de 3 a 40 caracteres en minúsculas, dígitos y guiones, y no ser una palabra reservada (por ejemplo `api`, `admin`, `www`). MUST validarse contra todas las empresas de la plataforma, y el sistema MUST responder 409 `DIRECCION_EN_USO` si ya existe. Cambiar la dirección MUST dejar de servir la anterior.

#### Scenario: Cambio de dirección
- **WHEN** la tienda cambia su dirección de "bodega-angel" a "angel-market"
- **THEN** la tienda se sirve en "angel-market" y "bodega-angel" responde 404 `TIENDA_NO_DISPONIBLE`

#### Scenario: Dirección usada por otra empresa
- **WHEN** otra empresa ya usa la dirección "bodega-angel" y se intenta configurarla
- **THEN** el sistema responde 409 `DIRECCION_EN_USO`

#### Scenario: Dirección reservada o mal formada
- **WHEN** se intenta configurar la dirección "Admin" o "a"
- **THEN** el sistema rechaza la solicitud con 400 en el campo `slug`

### Requirement: Recojo en sede y delivery por zonas
La tienda web SHALL ofrecer al menos una forma de entrega:
- **Recojo en sede:** en una o varias sedes activas de la empresa. Cada sede de recojo indica el almacén del que salen sus pedidos.
- **Delivery:** por zonas con nombre, costo de envío (≥ 0), pedido mínimo opcional, la sede y el almacén que atienden, y estado activo.

Una zona MUST tener un nombre único en la tienda. El costo de envío MUST sumarse al total del pedido.

#### Scenario: Zona de delivery con pedido mínimo
- **WHEN** se crea la zona "Miraflores" con costo 8.00, pedido mínimo 30.00, atendida por la sede "Principal" desde el almacén "TIENDA"
- **THEN** la zona aparece entre las formas de entrega de la tienda pública

#### Scenario: Sede inactiva como recojo
- **WHEN** se intenta habilitar el recojo en una sede desactivada
- **THEN** el sistema rechaza la solicitud con 422 `SEDE_INACTIVA`

### Requirement: Publicación de la tienda
Un usuario con `TIENDA_WEB:CONFIGURAR` SHALL publicar y despublicar la tienda. Publicar MUST exigir:
- dirección y nombre;
- al menos un canal habilitado con sus requisitos;
- al menos un medio de pago;
- al menos una forma de entrega activa;
- al menos un producto publicado.

Si falta algo, la respuesta MUST ser 422 `TIENDA_INCOMPLETA` con los faltantes. Despublicada, la tienda MUST responder 404 `TIENDA_NO_DISPONIBLE`, y sus pedidos y seguimientos se conservan.

#### Scenario: Publicación completa
- **WHEN** la tienda tiene dirección, nombre, el canal WHATSAPP con su número, medio EFECTIVO, recojo en la sede Principal y 12 productos publicados, y se publica
- **THEN** la tienda queda pública en su dirección

#### Scenario: Publicación sin productos
- **WHEN** se publica una tienda sin productos publicados
- **THEN** el sistema responde 422 `TIENDA_INCOMPLETA` con el faltante `PRODUCTOS`

#### Scenario: Tienda despublicada
- **WHEN** se despublica la tienda y un visitante abre su dirección
- **THEN** el sistema responde 404 `TIENDA_NO_DISPONIBLE`, y el cliente que ya tenía un pedido todavía puede consultar su seguimiento

### Requirement: Productos publicados
La empresa SHALL elegir qué productos activos se publican en la tienda web: producto por producto, por categoría o por modelo. Puede dar a cada uno una descripción web y un orden, y destacar productos en la portada. La tienda pública MUST mostrar solo los productos publicados y activos. Un producto desactivado en el catálogo MUST dejar de mostrarse sin despublicarlo.

#### Scenario: Publicar una categoría
- **WHEN** se publican todos los productos activos de la categoría "Bebidas", que tiene 8 productos activos y 1 inactivo
- **THEN** quedan publicados los 8 productos activos

#### Scenario: Producto desactivado
- **WHEN** se desactiva en el catálogo un producto publicado
- **THEN** el producto deja de aparecer en la tienda pública

### Requirement: Publicación de modelos
Publicar un modelo SHALL publicar sus variantes activas, incluidas las que se generen después, salvo las que se excluyan una por una.

#### Scenario: Publicar un modelo con una talla excluida
- **WHEN** se publica el modelo "Polo básico" con 6 variantes y se excluye la variante "XXL Blanco"
- **THEN** la tienda ofrece 5 variantes del modelo

### Requirement: Catálogo público
Cualquier visitante, sin cuenta, SHALL consultar en la dirección pública de una tienda publicada:
- los datos de la tienda: nombre, descripción, horario, canales, apariencia, formas de entrega y medios de pago;
- las categorías con productos publicados, y los destacados;
- los productos publicados, paginados, por categoría o buscados por nombre o código sin distinguir tildes ni mayúsculas.

Las variantes de un modelo MUST aparecer como un solo artículo.

#### Scenario: Búsqueda sin tildes
- **WHEN** un visitante busca "limon" y hay un producto publicado "Limón x kg"
- **THEN** el producto aparece en el resultado

#### Scenario: Modelo como un solo artículo
- **WHEN** un visitante lista la categoría "Polos", que tiene publicado el modelo "Polo básico" con 6 variantes
- **THEN** el listado muestra un solo artículo "Polo básico" con el rango de precios de sus variantes

### Requirement: Datos de cada producto en la tienda pública
Cada producto de la tienda pública SHALL mostrar su nombre, descripción, unidad, fotos, precio base, precio vigente con la promoción del día si la hay, y disponibilidad. Un modelo MUST mostrar sus atributos con los valores que tienen variantes publicadas, y el precio y la disponibilidad de cada combinación. La respuesta MUST NOT incluir costos, márgenes, datos de proveedores ni datos internos de la empresa.

#### Scenario: Producto con promoción
- **WHEN** un visitante consulta el polo de 40.00 durante la promoción "Fiestas Patrias" (15 %)
- **THEN** ve precio base 40.00, precio vigente 34.00 y el nombre de la promoción

#### Scenario: Talla agotada
- **WHEN** un visitante abre el "Polo básico" y la variante M Negro no tiene stock disponible
- **THEN** ve la combinación M Negro como agotada y las demás con su disponibilidad

#### Scenario: Sin datos internos
- **WHEN** un visitante consulta un producto con costo 18.00
- **THEN** la respuesta no incluye el costo

### Requirement: Disponibilidad en la tienda web
La disponibilidad de un producto SHALL calcularse por forma de entrega:
- stock disponible = stock del almacén que atiende − cantidades con reserva vigente;
- sin forma de entrega elegida, el producto está disponible si alguna forma de entrega activa tiene stock disponible mayor que 0;
- los productos de unidades no enteras se muestran disponibles con cualquier cantidad positiva.

Un carrito abierto MUST NOT reservar stock.

#### Scenario: Producto reservado
- **WHEN** el almacén TIENDA tiene 3 unidades de un producto, un pedido tiene una reserva vigente de 3 y es la única forma de entrega activa
- **THEN** la tienda muestra el producto como agotado

#### Scenario: Disponible por otra sede
- **WHEN** un producto no tiene stock en el almacén de recojo de la sede Principal pero sí en el de la zona de delivery "Surco"
- **THEN** la tienda muestra el producto como disponible, y al elegir recojo en Principal aparece como agotado

### Requirement: Cómo se muestra la disponibilidad
La tienda SHALL elegir cómo muestra la disponibilidad:
- **`SOLO_ESTADO`:** `DISPONIBLE` o `AGOTADO`.
- **`POCAS_UNIDADES`** (por defecto): agrega `ULTIMAS_UNIDADES` cuando el stock disponible es menor o igual al umbral, de 1 a 20, 3 por defecto.
- **`CANTIDAD`:** muestra la cantidad disponible hasta el umbral, y por encima solo `DISPONIBLE`.

#### Scenario: Últimas unidades
- **WHEN** la tienda usa `POCAS_UNIDADES` con umbral 3 y un producto tiene 2 unidades disponibles
- **THEN** la tienda pública muestra `ULTIMAS_UNIDADES` sin la cantidad

#### Scenario: Cantidad con tope
- **WHEN** la tienda usa `CANTIDAD` con umbral 10 y un producto tiene 25 unidades disponibles
- **THEN** la tienda pública muestra `DISPONIBLE` sin la cantidad

### Requirement: Precios por canal en la tienda pública
Cuando la tienda habilita los dos canales y el precio vigente de un producto difiere entre ellos, la tienda pública SHALL mostrar el precio de cada canal con su promoción. El carrito MUST calcular con el canal elegido.

#### Scenario: Más barato por WhatsApp
- **WHEN** el polo de 40.00 tiene un precio de oferta de 29.90 solo en `WHATSAPP`
- **THEN** la tienda muestra 29.90 por WhatsApp y 40.00 comprando en la página

### Requirement: Ofertas relámpago en la tienda pública
Un producto con una promoción con horario o cupo SHALL mostrar la hora de fin de la oferta. Si la tienda lo habilita, también muestra las unidades restantes del cupo. Agotado el cupo, la tienda MUST mostrar el precio normal.

#### Scenario: Cuenta regresiva
- **WHEN** una oferta rige hasta las 14:00 con 12 unidades restantes y la tienda muestra el cupo
- **THEN** el producto muestra el precio de oferta, la hora de fin 14:00 y 12 unidades restantes

### Requirement: Campañas en la tienda pública
Una campaña activa que incluye un canal de la tienda SHALL tener su página pública con su nombre, descripción, banner, productos destacados con sus precios vigentes, y las promociones vigentes. Fuera de su vigencia, la página MUST responder 404.

#### Scenario: Página de la campaña
- **WHEN** un visitante abre la campaña "DIA-MADRE-2027" el 5 de mayo
- **THEN** ve sus 12 productos destacados con los precios de la promoción "Regalos 15 %"

### Requirement: Sede en la configuración de entregas
Habilitar, cambiar o quitar el recojo de una sede, y crear o cambiar una zona de delivery, MUST exigir que el usuario tenga acceso a la sede indicada y, al cambiar una zona, también a la sede que la atiende hoy. Si no lo tiene, el sistema MUST responder 403 `SEDE_NO_PERMITIDA` sin cambiar nada.

#### Scenario: Recojo en una sede ajena
- **WHEN** un usuario con `TIENDA_WEB:CONFIGURAR` que solo tiene la sede "CENTRO" habilita, cambia o quita el recojo en la sede "NORTE"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y el recojo de "NORTE" no cambia

#### Scenario: Zona atendida por una sede ajena
- **WHEN** ese usuario crea una zona atendida por "NORTE", o cambia el costo de una zona que hoy atiende "NORTE"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y la zona no se crea ni cambia

#### Scenario: Mover una zona a una sede ajena
- **WHEN** ese usuario cambia una zona de "CENTRO" para que la atienda "NORTE"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y la zona sigue en "CENTRO"

#### Scenario: Usuario con todas las sedes
- **WHEN** un usuario con `CONFIGURACION:TODAS_LAS_SEDES` habilita el recojo en "NORTE"
- **THEN** el recojo queda habilitado

### Requirement: Productos publicados sin precio
Un producto publicado que no tiene precio base MUST NOT mostrarse en la tienda pública ni poder pedirse. SHALL aparecer sin publicarlo de nuevo cuando lo tenga. De un modelo se muestran solo las variantes con precio.

#### Scenario: Se completa el precio
- **WHEN** un producto publicado sin precio recibe el precio 25.00
- **THEN** aparece en la tienda pública a 25.00

#### Scenario: Producto sin precio en un carrito
- **WHEN** un visitante envía un carrito con el id de un producto publicado sin precio
- **THEN** esa línea responde `NO_DISPONIBLE`

#### Scenario: Modelo con una variante sin precio
- **WHEN** un modelo publicado sin precio tiene 6 variantes y solo la XXL tiene precio propio
- **THEN** la tienda pública ofrece solo la XXL
