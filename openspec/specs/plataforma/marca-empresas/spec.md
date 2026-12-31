# plataforma/marca-empresas Specification

## Purpose

Define el nombre comercial y el logo con que cada empresa ve la aplicación, quién los configura y qué marca se muestra según el plan.

## Requirements

### Requirement: Marca visible según el plan
Cualquier usuario autenticado de una empresa SHALL poder consultar con `GET /api/v1/marca` la marca que debe mostrar la aplicación: `nombre`, `propia` (si es la marca de la empresa), `logo` (la huella del logo, o nulo si no hay) y `mostrarPie`. El plan MUST ser el del período vigente de la empresa.

#### Scenario: Cambio de plan
- **WHEN** una empresa con plan PRUEBA paga BASICO y un usuario vuelve a consultar la marca
- **THEN** recibe la marca de su empresa en lugar de la del producto

### Requirement: Marca en un plan pagado
Con un plan pagado, el nombre SHALL ser el comercial o, si falta, la razón social, `propia` SHALL ser verdadero y `mostrarPie` SHALL ser falso.

#### Scenario: Plan pagado con marca completa
- **WHEN** un cajero de una empresa con plan BASICO, nombre comercial "Mercado Don Julio" y logo consulta la marca
- **THEN** recibe el nombre "Mercado Don Julio", `propia` verdadero, la huella del logo y `mostrarPie` falso

#### Scenario: Plan pagado sin configurar
- **WHEN** un usuario de "INVERSIONES DON JULIO SAC", con plan PRO y sin marca configurada, consulta la marca
- **THEN** recibe el nombre "INVERSIONES DON JULIO SAC", `propia` verdadero, `logo` nulo y `mostrarPie` falso

#### Scenario: Plan pagado en gracia o vencido
- **WHEN** un usuario de una empresa con plan BASICO, vencida por falta de pago, consulta la marca
- **THEN** recibe la marca de su empresa, porque su plan sigue siendo pagado

### Requirement: Marca del producto en el plan de prueba
Con un plan de prueba, el nombre SHALL ser "ServiApp Plus", `propia` SHALL ser falso, `logo` SHALL ser nulo y `mostrarPie` SHALL ser verdadero, aunque la empresa tenga una marca guardada.

#### Scenario: Plan de prueba
- **WHEN** un usuario de una empresa con plan PRUEBA consulta la marca
- **THEN** recibe el nombre "ServiApp Plus", `propia` falso, `logo` nulo y `mostrarPie` verdadero

### Requirement: Logo de la empresa
Un usuario autenticado SHALL poder descargar el logo de su empresa con `GET /api/v1/marca/logo`, con su tipo real, `nosniff` y caché privada. Si la empresa no tiene logo o su plan es de prueba, MUST responder 404. Un usuario MUST NOT poder obtener el logo de una empresa a la que no pertenece.

#### Scenario: Descargar el logo
- **WHEN** un usuario de una empresa con plan pagado y logo PNG pide el logo
- **THEN** recibe la imagen con tipo `image/png` y la cabecera `X-Content-Type-Options: nosniff`

#### Scenario: Logo en plan de prueba
- **WHEN** una empresa que ya tenía logo vuelve al plan PRUEBA y un usuario pide el logo
- **THEN** el sistema responde 404

#### Scenario: Empresas separadas
- **WHEN** la empresa A tiene logo, la empresa B no, y un usuario de B pide el logo
- **THEN** el sistema responde 404

### Requirement: Configuración de la marca por un operador
Un operador ADMIN o VENTAS SHALL poder cambiar el nombre comercial de una empresa con `PUT /api/v1/plataforma/empresas/{empresaId}/marca`, y subir o quitar su logo con `PUT` y `DELETE` en `/marca/logo` de la misma empresa. Cualquier operador SHALL poder consultar la marca guardada y su logo con `GET`. Un usuario de una empresa MUST recibir 403 en estas rutas.

#### Scenario: Operador de soporte
- **WHEN** un operador SOPORTE intenta subir el logo de una empresa
- **THEN** el sistema responde 403, aunque sí puede consultar la marca

#### Scenario: Administrador de la empresa
- **WHEN** el administrador de una empresa llama a la ruta de marca de la plataforma
- **THEN** el sistema responde 403

### Requirement: Nombre comercial
El nombre comercial SHALL tener de 1 a 60 caracteres, sin contar los espacios de los extremos y sin caracteres de control. Enviarlo nulo SHALL quitarlo.

#### Scenario: Poner el nombre comercial
- **WHEN** un operador VENTAS pone el nombre comercial " Mercado Don Julio " a una empresa con plan BASICO
- **THEN** se guarda "Mercado Don Julio" y los usuarios de la empresa lo reciben en su siguiente consulta

#### Scenario: Nombre demasiado largo
- **WHEN** un operador envía un nombre comercial de 61 caracteres
- **THEN** el sistema responde un error de validación en `nombreComercial` y no cambia nada

#### Scenario: Quitar el nombre comercial
- **WHEN** un operador envía el nombre comercial nulo
- **THEN** los usuarios de la empresa vuelven a ver la razón social

### Requirement: Formato del logo
El logo SHALL ser una imagen JPEG, PNG o WebP de hasta 1 MB y de 64 a 2000 píxeles por lado, comprobada por su contenido y no por su nombre. Otro formato, incluido SVG, MUST responder un error de validación en `archivo`. Reemplazar o quitar un logo MUST borrar el archivo anterior solo después de guardar el cambio.

#### Scenario: Archivo SVG
- **WHEN** un operador sube un archivo SVG con el nombre "logo.png"
- **THEN** el sistema responde un error de validación en `archivo` y conserva el logo anterior

#### Scenario: Reemplazar el logo
- **WHEN** un operador sube un logo nuevo a una empresa que ya tenía uno
- **THEN** la empresa muestra el nuevo, con otra huella, y el archivo anterior se borra

### Requirement: Marca reservada a los planes pagados
Cambiar el nombre comercial o subir un logo a una empresa con plan de prueba MUST responder 409 `PLAN_SIN_MARCA` sin guardar nada. Quitar el logo SHALL permitirse con cualquier plan. Pasar de un plan pagado a uno de prueba MUST NOT borrar la marca guardada, y volver a un plan pagado SHALL mostrarla de nuevo.

#### Scenario: Logo en plan de prueba
- **WHEN** un operador sube un logo a una empresa con plan PRUEBA
- **THEN** el sistema responde 409 `PLAN_SIN_MARCA` y no guarda el archivo

#### Scenario: Volver a un plan pagado
- **WHEN** una empresa con logo pasa a PRUEBA y después paga BASICO
- **THEN** sus usuarios vuelven a ver su nombre comercial y su logo sin configurarlos otra vez

### Requirement: Empresa sin base disponible
Consultar o cambiar desde la plataforma la marca de una empresa cuya base no está disponible MUST responder 409 `EMPRESA_NO_DISPONIBLE`. Si está en mantenimiento, MUST responder 409 `EMPRESA_EN_MANTENIMIENTO`. En ambos casos no se guarda ningún archivo.

#### Scenario: Restauración en curso
- **WHEN** un operador sube un logo mientras la empresa está en mantenimiento por una restauración
- **THEN** el sistema responde 409 `EMPRESA_EN_MANTENIMIENTO` y no guarda el archivo

### Requirement: Marca dentro de los datos de la empresa
La marca SHALL formar parte de los respaldos, la restauración, la exportación de datos y la baja de la empresa. Una restauración SHALL dejar el nombre comercial y el logo que había en el respaldo.

#### Scenario: Restaurar un respaldo anterior
- **WHEN** se restaura un respaldo hecho antes de cambiar el logo
- **THEN** la empresa vuelve a mostrar el logo anterior y la imagen se puede descargar

### Requirement: Marca de las empresas de una persona
Una persona con sesión SHALL poder consultar el nombre y el logo de cada empresa en la que está activa, aunque no haya elegido ninguna. Con un plan pagado, el nombre SHALL ser el comercial o, si falta, la razón social. Con un plan de prueba SHALL ser la razón social, sin logo. Una empresa ajena, inexistente, con la invitación sin aceptar o en la que fue desactivada MUST responder el mismo 404. Un acceso de soporte MUST responder 404. Si la base de la empresa no está disponible, SHALL responder 409 sin afectar a las demás. La consulta MUST NOT gastar el límite por IP de las rutas de autenticación.

#### Scenario: Antes de elegir empresa
- **WHEN** Ana, que pertenece a dos empresas con plan pagado y todavía no elige, consulta la marca de cada una
- **THEN** recibe el nombre comercial y el logo de cada una

#### Scenario: Plan de prueba
- **WHEN** consulta la marca de una empresa suya con plan de prueba que tenía nombre comercial y logo
- **THEN** recibe la razón social, sin logo, y pedir la imagen responde 404

#### Scenario: Empresa ajena
- **WHEN** Ana consulta la marca de una empresa a la que no pertenece, de otra que no existe y de otra que la invitó y aún no acepta
- **THEN** las tres responden el mismo 404

#### Scenario: Le quitan el acceso
- **WHEN** a Ana la desactivan en una empresa y consulta su marca con la sesión que ya tenía
- **THEN** responde 404

#### Scenario: Una base que no está disponible
- **WHEN** una de sus dos empresas está en mantenimiento
- **THEN** esa responde 409 y la otra entrega su marca
