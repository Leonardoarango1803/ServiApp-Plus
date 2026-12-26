# tienda/proveedores Specification

## Purpose

Lleva los proveedores de cada empresa (a quién se le compra, cómo contactarlo, dónde está y cuánto crédito da) y el historial de lo que costó cada producto con cada proveedor.

## Requirements

### Requirement: Registro de proveedores
Un usuario con COMPRAS:GESTIONAR SHALL registrar, editar y desactivar proveedores con nombre obligatorio y, opcionalmente: tipo y número de documento (RUC de 11 dígitos o DNI de 8), teléfono, WhatsApp, contacto, lugar y notas. El nombre MUST ser único entre los proveedores activos, igual que el documento cuando se indica. Un proveedor desactivado MUST NOT elegirse en compras nuevas, pero conserva su historial y su deuda.

#### Scenario: Proveedor de Gamarra
- **WHEN** se registra el proveedor "Confecciones Rosita" con WhatsApp 987654321 y lugar "Gamarra, galería El Rey, stand 214"
- **THEN** el proveedor queda activo y disponible para pedidos y compras

#### Scenario: RUC inválido
- **WHEN** se registra un proveedor con RUC "2061234567"
- **THEN** el sistema rechaza el registro con un error de validación del documento

#### Scenario: Nombre repetido
- **WHEN** se registra otro proveedor activo llamado "Confecciones Rosita"
- **THEN** el sistema rechaza el registro por conflicto

#### Scenario: Proveedor desactivado con deuda
- **WHEN** se desactiva un proveedor que tiene 300.00 por pagar
- **THEN** el proveedor no aparece para compras nuevas y su deuda sigue pudiéndose pagar

### Requirement: Plazo de crédito del proveedor
Cada proveedor SHALL tener un plazo de crédito en días, que por defecto toma el parámetro PLAZO_CREDITO_PROVEEDOR de la empresa al registrarlo. Ese plazo MUST usarse para calcular el vencimiento de sus compras a crédito.

#### Scenario: Plazo por defecto
- **WHEN** PLAZO_CREDITO_PROVEEDOR es 15 y se registra un proveedor sin plazo
- **THEN** el proveedor queda con plazo de crédito de 15 días

#### Scenario: Plazo propio
- **WHEN** se registra un proveedor con plazo de 30 días
- **THEN** sus compras a crédito vencen a los 30 días de la fecha de compra

### Requirement: Búsqueda de proveedores
Un usuario con COMPRAS:VER SHALL buscar proveedores por nombre, documento o teléfono, y filtrarlos por activos o inactivos, con paginación. Cada resultado MUST mostrar su deuda pendiente cuando el usuario puede ver las cuentas por pagar.

#### Scenario: Búsqueda por teléfono
- **WHEN** se busca "987654"
- **THEN** el resultado incluye a "Confecciones Rosita" con su deuda pendiente

### Requirement: Historial de costos por proveedor
El sistema SHALL guardar, por cada línea de compra vinculada a un producto, el proveedor, la fecha y el costo unitario. Para un producto MUST poder consultarse el último costo con cada proveedor y su historial, del más reciente al más antiguo.

#### Scenario: Comparar proveedores
- **WHEN** un polo básico se compró a 18.00 con "Confecciones Rosita" el 2026-11-02 y a 16.50 con "Textil Norte" el 2026-12-03
- **THEN** la consulta del producto muestra el último costo de cada proveedor: 16.50 con "Textil Norte" y 18.00 con "Confecciones Rosita"

#### Scenario: Compra sin proveedor
- **WHEN** una compra al contado se registra sin proveedor
- **THEN** sus costos quedan en el historial del producto como "sin proveedor"

### Requirement: Deuda y costos del proveedor según la sede
La ficha y la lista de proveedores SHALL mostrar, a quien puede ver la deuda, solo la de sus sedes, y el historial de costos de un producto SHALL incluir solo compras de esas sedes. Los datos del proveedor son de toda la empresa. Un usuario con acceso a todas las sedes ve completos la deuda, si puede verla, y el historial.

#### Scenario: Historial de costos
- **WHEN** CENTRO compró un producto a S/ 8 y NORTE a S/ 9, y un usuario de NORTE pide el historial
- **THEN** ve solo la compra de S/ 9

#### Scenario: Deuda en la lista
- **WHEN** un usuario de NORTE con COMPRAS:VER lista los proveedores y uno tiene deuda solo en CENTRO
- **THEN** lo ve con deuda 0

### Requirement: Quién ve la deuda de un proveedor
La deuda de un proveedor SHALL incluirse solo para quien tiene COMPRAS:VER o COMPRAS:PAGAR, en la lista, en la ficha y en la respuesta al registrar, editar o cambiar el estado del proveedor. Para los demás el dato MUST faltar, no llegar en cero. Quien tiene COMPRAS:ANOTAR SHALL seguir buscando proveedores con sus demás datos.

#### Scenario: Quien solo anota
- **WHEN** un usuario que solo tiene COMPRAS:ANOTAR busca "987654" y a "Confecciones Rosita" se le deben 300.00
- **THEN** la encuentra con su teléfono y su lugar, sin el dato de la deuda

#### Scenario: Quien paga
- **WHEN** un usuario que solo tiene COMPRAS:PAGAR hace la misma búsqueda
- **THEN** la ve con una deuda de 300.00

#### Scenario: Quien solo gestiona proveedores
- **WHEN** un usuario que solo tiene COMPRAS:GESTIONAR abre la ficha de "Confecciones Rosita" y corrige su teléfono
- **THEN** ninguna de las dos respuestas incluye la deuda
