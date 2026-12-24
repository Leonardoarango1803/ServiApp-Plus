# Spec Delta

## Purpose

Identifica a los usuarios, establece con qué empresa trabajan en cada sesión y controla qué pueden hacer mediante roles y permisos, como componente separable del resto del backend.

## ADDED Requirements

### Requirement: Inicio de sesión
El sistema SHALL autenticar usuarios por correo y contraseña y devolver un token de acceso de corta duración y un token de renovación. Las contraseñas MUST almacenarse con un hash adaptativo y nunca en texto plano.

#### Scenario: Credenciales válidas
- **WHEN** un usuario envía correo y contraseña correctos
- **THEN** el sistema devuelve un token de acceso, un token de renovación y la lista de empresas a las que pertenece

#### Scenario: Credenciales inválidas
- **WHEN** un usuario envía una contraseña incorrecta
- **THEN** el sistema responde no autorizado con un mensaje genérico que no revela si el correo existe

### Requirement: Selección de empresa
Un usuario con acceso a varias empresas SHALL elegir una; el token resultante MUST identificar a esa empresa y todas las operaciones de negocio SHALL ejecutarse sobre la base de esa empresa.

#### Scenario: Usuario con dos empresas
- **WHEN** un usuario que pertenece a las empresas A y B selecciona B
- **THEN** recibe un token asociado a B y sus consultas devuelven solo datos de B

#### Scenario: Empresa ajena
- **WHEN** un usuario intenta seleccionar una empresa a la que no pertenece
- **THEN** el sistema responde acceso denegado

### Requirement: Renovación y cierre de sesión
El sistema SHALL renovar el token de acceso con un token de renovación válido y SHALL invalidar el token de renovación al cerrar sesión. Cada token de renovación MUST usarse una sola vez.

#### Scenario: Renovación reutilizada
- **WHEN** se presenta un token de renovación que ya fue usado
- **THEN** el sistema lo rechaza e invalida todas las sesiones derivadas de él

#### Scenario: Cierre de sesión
- **WHEN** un usuario cierra sesión y luego intenta renovar con el mismo token
- **THEN** el sistema responde no autorizado

### Requirement: Protección contra fuerza bruta
El sistema SHALL bloquear temporalmente una cuenta después de un número configurable de intentos fallidos consecutivos y SHALL limitar la tasa de intentos por dirección IP.

#### Scenario: Bloqueo temporal
- **WHEN** una cuenta acumula 5 intentos fallidos consecutivos con el límite configurado en 5
- **THEN** los siguientes intentos se rechazan durante el tiempo de bloqueo configurado, aun con la contraseña correcta

### Requirement: Roles y permisos por empresa
Cada empresa SHALL definir roles compuestos por permisos con formato módulo:acción (por ejemplo VENTAS:CREAR, INVENTARIO:VER) y asignarlos a sus usuarios. Toda operación protegida MUST verificar el permiso además del acceso efectivo al módulo.

#### Scenario: Permiso faltante
- **WHEN** un usuario con rol "Cajero" sin permiso INVENTARIO:AJUSTAR intenta registrar un ajuste de inventario
- **THEN** el sistema responde acceso denegado

#### Scenario: Rol administrador inicial
- **WHEN** se aprovisiona una empresa
- **THEN** su usuario administrador tiene un rol con todos los permisos de los módulos contratados

### Requirement: Gestión de usuarios de la empresa
El administrador de la empresa SHALL poder invitar, desactivar y cambiar roles de usuarios de su empresa. Desactivar un usuario MUST impedir nuevos inicios de sesión en esa empresa sin afectar su acceso a otras empresas.

#### Scenario: Usuario desactivado
- **WHEN** el administrador de la empresa A desactiva a un usuario que también pertenece a B
- **THEN** el usuario ya no puede seleccionar A pero sí puede seguir trabajando en B
