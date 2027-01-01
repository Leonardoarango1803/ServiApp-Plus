## ADDED Requirements

### Requirement: Categorías y fotos para quien vende
Un usuario con VENTAS:CREAR SHALL consultar las categorías y las fotos de los productos aunque no tenga INVENTARIO:VER. Crear, editar u ordenar cualquiera de las dos MUST seguir pidiendo INVENTARIO:EDITAR.

#### Scenario: Cajero filtra por categoría
- **WHEN** un usuario con VENTAS:CREAR, sin INVENTARIO:VER, pide las categorías y la foto de un producto
- **THEN** recibe las dos

#### Scenario: Cajero consulta el kárdex
- **WHEN** ese mismo usuario pide la ficha o el kárdex de un producto
- **THEN** el sistema responde 403 PERMISO_DENEGADO
