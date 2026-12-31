# Delta: plataforma/administracion-empresas

## ADDED Requirements

### Requirement: Estado del acceso del administrador
La ficha de la empresa SHALL indicar si su administrador inicial ya creó su contraseña: `PENDIENTE` con su entrega y su vencimiento, `VENCIDO` o `CREADO`. MUST NOT mostrar la clave ni el enlace.

#### Scenario: Administrador que todavía no entra
- **WHEN** un operador consulta la ficha de una empresa registrada hace una hora cuyo administrador no ha creado su contraseña
- **THEN** ve el acceso `PENDIENTE` y cuándo vence

#### Scenario: Administrador que ya entró
- **WHEN** el administrador crea su contraseña y un operador consulta la ficha
- **THEN** ve el acceso `CREADO`

### Requirement: Acceso nuevo para el administrador
Solo un operador ADMIN SHALL poder generar otro acceso, por correo o en pantalla, para el administrador inicial de una empresa que no haya creado su contraseña. El acceso anterior MUST dejar de servir. Si ya la creó, el sistema MUST responder 409 `CLAVE_YA_CREADA`; si la empresa está DADA_DE_BAJA o ELIMINADA, 409. El historial de cada empresa que administra esa cuenta SHALL registrar cada acceso generado de nuevo, con su forma de entrega y su operador, sin la clave ni el enlace.

#### Scenario: Clave vencida
- **WHEN** un operador ADMIN genera otro acceso por correo para una administradora cuya clave temporal venció
- **THEN** ella recibe un enlace, la clave anterior ya no sirve y el historial registra el evento ACCESO con ese operador y la entrega por correo

#### Scenario: Clave vista en pantalla
- **WHEN** un operador ADMIN genera otro acceso en pantalla
- **THEN** recibe la clave una sola vez y el historial registra que ese operador la vio

#### Scenario: Administrador con contraseña propia
- **WHEN** un operador ADMIN intenta generar un acceso para un administrador que ya creó su contraseña
- **THEN** el sistema responde 409 `CLAVE_YA_CREADA` y la contraseña no cambia

#### Scenario: Ventas y Soporte no generan accesos
- **WHEN** un operador VENTAS o SOPORTE intenta generar otro acceso para el administrador de una empresa
- **THEN** el sistema responde 403
