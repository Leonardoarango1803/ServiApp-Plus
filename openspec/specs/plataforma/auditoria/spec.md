# plataforma/auditoria Specification

## Purpose
Deja en cada empresa un registro de solo lectura de quién hizo qué, cuándo, desde dónde y en qué sede, con el antes y el después de los cambios sensibles, para que la empresa y soporte puedan revisarlo.

## Requirements

### Requirement: Registro automático de escrituras
Toda solicitud `POST`, `PUT`, `PATCH` o `DELETE` hecha por un usuario o por soporte sobre una ruta de la empresa que termine con éxito (2xx) o rechazada por permisos (403) SHALL quedar registrada. El registro guarda la fecha, el usuario, el operador y el acceso de soporte si los hay, el método, la ruta con sus identificadores, el código de respuesta y la IP del cliente. Las rutas públicas y los webhooks MUST NOT registrarse.

#### Scenario: Escritura exitosa
- **WHEN** un usuario crea un proveedor y la respuesta es 201
- **THEN** la auditoría de su empresa tiene un registro con su usuario, `POST`, la ruta de proveedores, 201, su IP y la hora

#### Scenario: Rechazo por permisos
- **WHEN** un usuario sin `CONFIGURACION:ROLES` intenta editar un rol y recibe 403
- **THEN** queda un registro con su usuario, la ruta del rol y el código 403

#### Scenario: Error de validación
- **WHEN** una solicitud de creación de producto responde 422
- **THEN** no se agrega ningún registro

#### Scenario: Pedido de la tienda web
- **WHEN** un cliente anónimo hace un pedido en la tienda web pública
- **THEN** no se agrega ningún registro a la auditoría

### Requirement: Registro detallado de acciones sensibles
Las acciones sensibles SHALL registrarse con un código de acción propio, su módulo, el tipo e identificador del recurso, la sede cuando aplica, y los campos que cambiaron con su valor anterior y nuevo. Cuando una solicitud tiene registro detallado, MUST NOT tener además un registro automático.

#### Scenario: Cambio de precio
- **WHEN** un usuario cambia el precio de un producto de 10.00 a 12.50 en la sede Centro
- **THEN** queda un registro de acción `PRECIOS.PRECIO_CAMBIADO` con el producto, la sede Centro, precio antes 10.00 y después 12.50, y no hay otro registro automático de esa solicitud

#### Scenario: Cambio de roles de un usuario
- **WHEN** el administrador cambia los roles de un usuario de "Vendedor" a "Vendedor" y "Cajero"
- **THEN** queda un registro `USUARIOS.ROLES_CAMBIADOS` con el usuario afectado, roles antes y roles después

### Requirement: Acciones sensibles cubiertas
SHALL registrarse en detalle: usuarios, invitaciones, roles, parámetros y listas, módulos, sedes, precios y promociones, cierre y movimientos de caja, anulaciones de ventas, ajustes y traslados de inventario, exportaciones de datos y de reportes, y la conexión o desconexión de pasarelas de pago y canales de atención.

#### Scenario: Anulación de una venta
- **WHEN** un cajero anula una venta con el motivo "cobro duplicado"
- **THEN** queda un registro `VENTAS.VENTA_ANULADA` con la venta, su sede, el motivo y el estado antes y después

#### Scenario: Ajuste de inventario
- **WHEN** un almacenero ajusta el stock de un producto de 15 a 12 unidades
- **THEN** queda un registro `INVENTARIO.STOCK_AJUSTADO` con el producto, el almacén, su sede y las cantidades antes y después

### Requirement: Datos secretos fuera de la auditoría
El registro MUST NOT guardar contraseñas, tokens, claves de API, credenciales de pasarelas o de canales ni el cuerpo de las solicitudes. Un campo secreto que cambia SHALL registrarse solo como cambiado, sin sus valores.

#### Scenario: Cambio de credenciales de una pasarela
- **WHEN** un usuario reemplaza la clave secreta de una cuenta de pasarela
- **THEN** el registro indica que la clave cambió y no contiene ni la clave anterior ni la nueva

### Requirement: Inicios de sesión en la empresa
Cada vez que un usuario selecciona una empresa al iniciar sesión SHALL quedar en la auditoría de esa empresa un registro `SESION.INICIADA` con el usuario, la IP y la hora. Las renovaciones de token MUST NOT registrarse.

#### Scenario: Ingreso a la empresa
- **WHEN** un usuario inicia sesión y selecciona la empresa A
- **THEN** la auditoría de A tiene un registro `SESION.INICIADA` con su usuario y su IP

#### Scenario: Renovación
- **WHEN** el mismo usuario renueva su token 15 minutos después
- **THEN** no se agrega ningún registro

### Requirement: Acciones del sistema
Los cambios hechos por tareas programadas sobre datos de la empresa SHALL registrarse con el actor `SISTEMA` y sin usuario. Esto incluye al menos la aplicación de cambios de precio programados.

#### Scenario: Precio programado aplicado
- **WHEN** la tarea programada aplica un cambio de precio cuya fecha llegó
- **THEN** queda un registro `PRECIOS.PRECIO_CAMBIADO` con actor `SISTEMA`, el producto y los precios antes y después

### Requirement: Registro inmutable
La auditoría MUST ser de solo lectura: la API SHALL NOT ofrecer forma de crear, editar ni borrar registros, y la base de la empresa MUST rechazar la modificación de un registro y su borrado fuera de la depuración por antigüedad.

#### Scenario: Modificación directa rechazada
- **WHEN** una sentencia intenta actualizar un registro de auditoría en la base de la empresa
- **THEN** la base rechaza la sentencia y el registro no cambia

### Requirement: Falla del registro sin falla de la operación
Si no se puede guardar un registro de auditoría, la operación del usuario MUST mantener su resultado. La falla SHALL quedar en el log con la empresa y el identificador de la solicitud, y SHALL contarse en una métrica.

#### Scenario: Base de auditoría no disponible
- **WHEN** el registro de una escritura exitosa falla al guardarse
- **THEN** el usuario recibe la respuesta exitosa de su operación y la métrica de fallos de auditoría aumenta en uno

### Requirement: Consulta de la auditoría
Los usuarios con `CONFIGURACION:AUDITORIA` SHALL poder listar la auditoría de su empresa del más reciente al más antiguo, paginada y filtrable por rango de fechas, usuario, módulo, acción, recurso y sede. El rango MUST NOT superar 92 días. Sin rango, SHALL devolver los últimos 7 días.

#### Scenario: Filtro por usuario y módulo
- **WHEN** el administrador pide la auditoría de mayo filtrada por un usuario y el módulo VENTAS
- **THEN** recibe solo los registros de ese usuario en ventas de mayo, del más reciente al más antiguo

#### Scenario: Rango demasiado amplio
- **WHEN** se pide la auditoría desde enero hasta junio
- **THEN** responde 400 indicando que el rango máximo es de 92 días

#### Scenario: Sin permiso
- **WHEN** un usuario sin `CONFIGURACION:AUDITORIA` consulta la auditoría
- **THEN** responde 403

### Requirement: Detalle de un registro
Un usuario con `CONFIGURACION:AUDITORIA` SHALL poder ver un registro con todos sus datos, incluidos los campos con su valor anterior y nuevo, y el nombre del usuario o del operador que lo hizo.

#### Scenario: Ver un cambio de parámetro
- **WHEN** el administrador abre el registro de un cambio del parámetro `MODO_VENTAS`
- **THEN** ve el usuario, la hora, la sede si aplica, el valor anterior y el nuevo

### Requirement: Auditoría limitada por sede
Un usuario sin `CONFIGURACION:TODAS_LAS_SEDES` SHALL ver solo los registros de las sedes a las que tiene acceso. Los registros sin sede SHALL verse solo con `CONFIGURACION:TODAS_LAS_SEDES`.

#### Scenario: Usuario de una sede
- **WHEN** un usuario con auditoría y acceso solo a la sede Norte consulta la auditoría
- **THEN** recibe los registros de la sede Norte y ninguno de Centro ni de los que no tienen sede

#### Scenario: Pedir una sede ajena
- **WHEN** ese mismo usuario abre el detalle de un registro de la sede Centro
- **THEN** responde 404

### Requirement: Descarga de la auditoría
Un usuario con `CONFIGURACION:AUDITORIA` SHALL poder descargar en CSV los registros que vería con los mismos filtros, con un máximo de 50 000 filas. La descarga SHALL quedar registrada como acción `AUDITORIA.DESCARGADA` con sus filtros.

#### Scenario: Descarga de un mes
- **WHEN** el administrador descarga la auditoría de marzo
- **THEN** recibe un CSV con los registros de marzo y la auditoría tiene un registro `AUDITORIA.DESCARGADA` con ese rango

#### Scenario: Demasiadas filas
- **WHEN** los filtros pedidos devuelven más de 50 000 registros
- **THEN** responde 422 pidiendo un rango menor

### Requirement: Retención de la auditoría
La plataforma SHALL borrar cada día los registros con más meses que el parámetro global protegido `AUDITORIA_RETENCION_MESES`, que vale 12 por defecto y MUST estar entre 3 y 60. Las empresas MUST NOT poder cambiarlo.

#### Scenario: Depuración diaria
- **WHEN** corre la depuración con retención de 12 meses
- **THEN** se borran los registros de más de 12 meses de cada empresa y los más nuevos se conservan

#### Scenario: Valor fuera de rango
- **WHEN** un operador intenta fijar `AUDITORIA_RETENCION_MESES` en 1
- **THEN** responde 400 y el valor no cambia
