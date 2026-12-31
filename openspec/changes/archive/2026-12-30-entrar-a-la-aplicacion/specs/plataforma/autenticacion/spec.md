## MODIFIED Requirements

### Requirement: Inicio de sesión
El sistema SHALL autenticar usuarios por correo y contraseña y devolver un token de acceso de corta duración. El token de renovación MUST entregarse solo en una cookie que la página no pueda leer, limitada a las rutas de sesión y al mismo sitio, y MUST NOT aparecer en la respuesta. Las contraseñas MUST almacenarse con un hash adaptativo y nunca en texto plano.

#### Scenario: Credenciales válidas
- **WHEN** un usuario envía correo y contraseña correctos
- **THEN** el sistema devuelve un token de acceso y la lista de empresas a las que pertenece, y entrega el token de renovación en la cookie

#### Scenario: Credenciales inválidas
- **WHEN** un usuario envía una contraseña incorrecta
- **THEN** el sistema responde no autorizado con un mensaje genérico que no revela si el correo existe, y no entrega ninguna cookie

#### Scenario: Entrar sobre otra sesión
- **WHEN** alguien entra en un navegador que todavía tiene la cookie de otra sesión
- **THEN** el sistema cierra esa sesión y entrega la cookie de la nueva

### Requirement: Renovación y cierre de sesión
El sistema SHALL renovar el token de acceso con el token de renovación de la cookie y SHALL invalidarlo y borrar la cookie al cerrar sesión. Cada token de renovación MUST usarse una sola vez, también si llega dos veces a la vez.

#### Scenario: Renovación reutilizada
- **WHEN** se presenta un token de renovación que ya fue usado
- **THEN** el sistema lo rechaza, invalida todas las sesiones derivadas de él y borra la cookie

#### Scenario: Dos renovaciones a la vez
- **WHEN** llegan a la vez dos renovaciones con el mismo token
- **THEN** el sistema acepta a lo sumo una y responde 401 a la otra

#### Scenario: Cierre de sesión
- **WHEN** un usuario cierra sesión y luego intenta renovar con el mismo token
- **THEN** el sistema responde no autorizado

#### Scenario: Cierre y renovación a la vez
- **WHEN** un usuario cierra sesión mientras otra pestaña la renueva
- **THEN** ningún token de renovación de esa sesión sigue sirviendo

#### Scenario: Renovar sin cookie
- **WHEN** se pide renovar sin la cookie, aunque el token venga en el cuerpo
- **THEN** el sistema responde 401

#### Scenario: Pedido desde otra página
- **WHEN** el navegador indica que la renovación o el cierre lo pide otra página, aunque sea de un subdominio
- **THEN** el sistema responde prohibido y no gasta, no cierra ni borra la sesión

## ADDED Requirements

### Requirement: Elegir empresa con la sesión vigente
Elegir empresa SHALL exigir el token de acceso y el token de renovación vigente de la misma persona, usarlo una sola vez y continuar la misma sesión. Un token de acceso MUST NOT bastar para obtener otro token de renovación.

#### Scenario: Token de acceso sin la cookie
- **WHEN** se pide elegir empresa con un token de acceso válido, sin la cookie o con la de otra persona
- **THEN** el sistema responde no autorizado y no entrega ninguna cookie

#### Scenario: Elegir después de salir
- **WHEN** se cierra la sesión y luego se intenta elegir empresa con un token de acceso que aún no vence
- **THEN** el sistema responde no autorizado

#### Scenario: Elegir después de poner una clave nueva
- **WHEN** una persona acepta una invitación con una clave nueva y otra sesión anterior de su cuenta intenta elegir empresa
- **THEN** el sistema responde no autorizado

#### Scenario: Empresa sin acceso
- **WHEN** se elige una empresa a la que la persona no pertenece
- **THEN** el sistema responde prohibido y la sesión sigue sirviendo para elegir otra
