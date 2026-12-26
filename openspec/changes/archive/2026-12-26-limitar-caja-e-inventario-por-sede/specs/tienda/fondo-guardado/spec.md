# tienda/fondo-guardado (delta)

## ADDED Requirements

### Requirement: Fondo de otra sede
Cerrar un apartado de una sede sin acceso para el usuario MUST responder 403 `SEDE_NO_PERMITIDA`, sin cambiarlo y sin informar su saldo. Un depósito desde el fondo a una cuenta de una sede sin acceso MUST responder 403 `SEDE_NO_PERMITIDA`, sin sacar dinero del fondo.

#### Scenario: Apartado ajeno
- **WHEN** un usuario con acceso solo a "NORTE" cierra un apartado de "CENTRO" que tiene S/ 500
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA`, sin el saldo, y el apartado sigue abierto

#### Scenario: Depósito a otra sede
- **WHEN** ese usuario deposita desde el fondo de "NORTE" en la cuenta de "CENTRO"
- **THEN** el sistema responde 403 `SEDE_NO_PERMITIDA` y no cambian el fondo ni la cuenta
