# tienda/escenarios-simulacion Specification

## Purpose

Guarda las simulaciones como escenarios para decidir con calma, lanzar la promoción simulada sin volver a escribirla y, cuando el período ya corrió, comparar lo que se esperaba con lo que realmente se vendió.

## Requirements

### Requirement: Escenarios guardados
Un usuario con SIMULADORES:SIMULAR SHALL guardar una simulación de promoción o de precio como escenario con un nombre de hasta 120 caracteres. El escenario MUST guardar los datos de entrada, el resultado tal como se calculó, el usuario y la fecha. Consultarlo después no lo recalcula. Un usuario con SIMULADORES:VER SHALL listar y consultar los escenarios. SIMULADORES:SIMULAR SHALL eliminarlos.

#### Scenario: Guardar una simulación
- **WHEN** se guarda como "Polos 15 % Fiestas Patrias" la simulación del polo al 15 %
- **THEN** el escenario queda con tipo PROMOCION, sus datos, su resultado (32 unidades y margen 384.00), el usuario y la fecha

#### Scenario: Resultado congelado
- **WHEN** después de guardar el escenario sube el costo del polo y se consulta el escenario
- **THEN** el escenario muestra el mismo resultado que al guardarlo

#### Scenario: Nombre vacío
- **WHEN** se guarda un escenario sin nombre
- **THEN** el sistema responde con un error de validación en nombre

### Requirement: Promoción creada desde un escenario
Un usuario con SIMULADORES:SIMULAR y PRECIOS:PROMOCIONES SHALL crear la promoción real a partir de un escenario de promoción, con los mismos datos y el nombre que indique. El escenario MUST quedar vinculado a esa promoción. Un escenario ya vinculado MUST rechazar otra creación con 409 `ESCENARIO_CON_PROMOCION`. Un escenario de precio MUST rechazarla con un error de validación.

#### Scenario: Lanzar la promoción simulada
- **WHEN** se crea la promoción desde el escenario "Polos 15 % Fiestas Patrias"
- **THEN** existe la promoción de 15 % con el alcance y la vigencia del escenario, y el escenario muestra la promoción vinculada

#### Scenario: Segunda creación
- **WHEN** se vuelve a crear la promoción desde el mismo escenario
- **THEN** el sistema responde 409 `ESCENARIO_CON_PROMOCION`

#### Scenario: Sin permiso de promociones
- **WHEN** un usuario con SIMULADORES:SIMULAR pero sin PRECIOS:PROMOCIONES crea la promoción desde un escenario
- **THEN** el sistema responde 403

### Requirement: Comparación de una promoción con lo real
Un usuario con SIMULADORES:VER SHALL comparar un escenario de promoción con lo vendido desde su inicio hasta hoy o su fin. Lo real son las ventas detalladas no anuladas de sus productos y sedes en los días en que rige. Lo estimado se reduce a esos días. Por unidades, descuento, venta neta y margen MUST mostrar estimado, real y desviación porcentual. Antes del inicio MUST responder 422 `ESCENARIO_NO_INICIADO`.

#### Scenario: A mitad de la campaña
- **WHEN** el escenario estimó 32 polos en 10 días, ya pasaron 5 días de vigencia y se vendieron 18 polos
- **THEN** la comparación muestra 16 unidades estimadas, 18 reales y desviación +12.50 %, y la marca como parcial

#### Scenario: Escenario que no empezó
- **WHEN** se compara un escenario cuya vigencia empieza mañana
- **THEN** el sistema responde 422 `ESCENARIO_NO_INICIADO`

#### Scenario: Venta anulada en la campaña
- **WHEN** se anula una de las ventas del período del escenario
- **THEN** la comparación deja de contarla

### Requirement: Comparación de un cambio de precio con lo real
Un escenario de precio con fecha de inicio SHALL compararse con lo vendido desde esa fecha hasta hoy: unidades y margen reales contra las unidades por día estimadas (período base por la variación esperada) por los días transcurridos. Sin fecha de inicio o antes de ella MUST responder 422 `ESCENARIO_NO_INICIADO`.

#### Scenario: Diez días con el precio nuevo
- **WHEN** el escenario estimó 2 unidades por día con variación de −10 %, pasaron 10 días desde su inicio y se vendieron 20 unidades
- **THEN** la comparación muestra 18 unidades estimadas, 20 reales y desviación +11.11 %

### Requirement: Exportación de escenarios
Un usuario con SIMULADORES:VER SHALL descargar un escenario y su comparación en Excel (`.xlsx`) o CSV. El archivo MUST tener una fila de encabezado, una fila por producto y una fila de totales, con los montos como números. El CSV usa UTF-8 con BOM, coma como separador y punto decimal.

#### Scenario: Descarga del escenario en Excel
- **WHEN** se descarga en Excel un escenario de promoción con dos productos
- **THEN** el libro tiene una hoja con el encabezado, dos filas de productos y la fila de totales

### Requirement: Acceso a los escenarios
Los escenarios SHALL requerir el módulo SIMULADORES activo y son de la empresa: todos sus usuarios con SIMULADORES:VER los ven. Sin el módulo o sin el permiso MUST responder 403.

#### Scenario: Módulo inactivo
- **WHEN** la empresa desactiva SIMULADORES y lista los escenarios
- **THEN** el sistema responde 403

### Requirement: Escenarios de campaña
La simulación de una campaña SHALL guardarse como escenario de tipo `CAMPANA` vinculado a la campaña. La comparación con lo real de un escenario de campaña MUST mostrar estimado, real y desviación por promoción, por canal y en total, con las mismas reglas que la comparación de una promoción.

#### Scenario: Campaña contra su simulación
- **WHEN** el escenario de la campaña estimó 100 unidades y, ya finalizada, se vendieron 120
- **THEN** la comparación muestra desviación +20 % en total y el detalle por canal

### Requirement: Comparación de una campaña con productos sin costo
Al comparar un escenario de campaña con algún producto sin costo, el margen estimado, el real y su desviación SHALL quedar vacíos en el total, en cada promoción y en cada canal. El margen de cada producto con costo SHALL compararse igual que siempre. Unidades, descuento y venta neta MUST comparar todos los productos. La regla vale también para los escenarios guardados antes de existir. En ellos, un producto sin ventas en el período base cuenta como si no tuviera costo, porque no se distinguen.

#### Scenario: Producto con costo y sin ventas en el período base
- **WHEN** se compara un escenario guardado con esta regla, de una campaña cuyos productos tienen costo, pero uno no tuvo ventas en el período base
- **THEN** el margen se compara en el total, en las promociones y en los canales

#### Scenario: Campaña con un producto sin costo
- **WHEN** se compara una campaña con polos con costo y bolsas sin costo
- **THEN** el margen sale vacío en el total, en las promociones y en los canales, el de los polos muestra estimado y real, y las unidades suman los dos productos

### Requirement: Sedes de un escenario guardado
Un escenario SHALL recordar las sedes con cuyas ventas se calculó, y compararse con lo vendido en esas mismas sedes. Un usuario sin acceso a todas ellas MUST NOT verlo en la lista, y leerlo, exportarlo, compararlo o eliminarlo MUST responder 404. Los escenarios guardados antes de este cambio cuentan como de todas las sedes.

#### Scenario: Escenario de toda la empresa
- **WHEN** el dueño guarda un escenario con las ventas de todas las tiendas y un usuario de NORTE pide la lista
- **THEN** el escenario no aparece

#### Scenario: Comparación del escenario de una tienda
- **WHEN** un usuario de NORTE guardó un escenario y el dueño lo compara con lo real
- **THEN** la comparación cuenta solo las ventas de NORTE

### Requirement: Comparación con ventas reales sin costo
Al comparar un escenario de promoción, precio o campaña, si parte de lo vendido de una fila no tiene costo, su margen real y su desviación SHALL quedar vacíos, y la fila MUST marcarse con `realSinCosto`. Vale para cada producto, promoción y canal, y el total queda igual si le pasa a alguna de sus filas. El margen estimado MUST conservarse, salvo que ya deba ir vacío por un producto simulado sin costo. Unidades, descuento y venta neta MUST comparar todo lo vendido.

#### Scenario: Ventas anteriores al primer costo
- **WHEN** se compara un escenario de promoción de polos y gorras, y parte de las gorras se vendió antes de registrar su costo
- **THEN** las gorras y el total muestran el margen estimado, con el real vacío y `realSinCosto`, y los polos comparan su margen completo

#### Scenario: Canal sin ventas afectadas
- **WHEN** en un escenario de campaña las ventas sin costo fueron solo por WhatsApp
- **THEN** WhatsApp queda sin margen real, y el canal de la página conserva el suyo
