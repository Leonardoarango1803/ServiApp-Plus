# Tasks

## 1. Pruebas primero

- [x] 1.1 En `NumerosAcotadosTest`, agregar los casos del spec "Valor máximo de los decimales en las solicitudes":
  - precio `1E+20` en una venta, con 400 en `lineas[0].precio`;
  - monto `9999999999.99` aceptado;
  - cantidad `-1E+12` rechazada;
  - parámetro `DECIMAL` `1E+15` rechazado.

  Más una prueba unitaria de `NumerosAcotados.admite` en el borde: 9 999 999 999.999 se admite y 10 000 000 000 no. Ajustar los casos que ya no valen: `1E+30` deja de admitirse, el texto del mensaje cambia y el caso de importe de `EmisionManualTest.validaciones` pasa a una cantidad de 9 999 999 999 por un precio de 1000. Verificar que los casos nuevos fallan.
- [x] 1.2 Agregar pruebas de los demás specs:
  - compra a crédito cuyo total desborda → 400;
  - código duplicado → sigue en 409;
  - lote con porcentaje 5000 → 400, y con 1000 → precios por 11;
  - simulación de préstamo con TEA 2000 → 400, y con TEM 1000 → muestra el cronograma.

  Ubicarlas en las clases de prueba de cada módulo (`NumerosEnormesTest`, `PreciosTest` y `PrestamosTest`). Verificar que las de 400 fallan.

## 2. Tope común y red de seguridad

- [x] 2.1 En `NumerosAcotados`, agregar `MAXIMO_VALOR` y la comparación en `admite`, y actualizar el mensaje de `NumeroFueraDeLimite`. Verificar con 1.1 en verde.
- [x] 2.2 Agregar `NumeroNoCabeEnColumna` y `DialectoJpa` en `compartido/persistencia`, usar el dialecto en las dos fábricas de `EntityManager`, y responder la excepción con 400 `VALIDACION` en `ManejadorErrores` (más el respaldo en `integridad`); lo demás sigue en 409. Verificar con las pruebas de desborde y de duplicado de 1.2.

## 3. Máximos que faltan

- [x] 3.1 `LotesServicio`: porcentaje hasta 1000, con el mensaje "El porcentaje debe ser distinto de 0, mayor que -100 y de hasta 1000". Verificar con las pruebas de lote de 1.2.
- [x] 3.2 `PrestamosServicio.tem`: tasa hasta 1000, con el mensaje "Indique la tasa en porcentaje, de 0 a 1000". Verificar con las pruebas de préstamo de 1.2 y con `PrestamosTest`.

- [x] 3.3 `TiposDato.validar` con rango: un ENTERO que `Long` admite pero que pasa el tope común responde 400 por rango, no una excepción sin manejar (observación de la revisión de seguridad). Verificar con `ParametroRetencionTest`.

## 4. Documentación y verificación

- [x] 4.1 Actualizar `backend/README.md`: el tope común, la red de seguridad del desborde y los dos máximos nuevos. Verificar leyendo la sección.
- [x] 4.2 Correr las pruebas del área sin otro Maven en el árbol: `NumerosAcotadosTest`, `EmisionManualTest`, `PreciosTest`, `PrestamosTest`, `NumerosEnormesTest`, `RutasApiTest`, `SolicitudesMalformadasTest` y `ArquitecturaModulosTest`. Todas en verde.
- [x] 4.3 Correr la suite completa con `mvn -o verify` en segundo plano. Debe terminar con 0 fallos.
- [x] 4.4 Hacer la revisión de seguridad del diff con la skill `security-audit` en modo revisión de un cambio, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Archivar el cambio con sincronización de specs, con aprobación del dueño.
- Commit `fix(compartido): tope de valor para los decimales de las solicitudes` con `Refs` al archivo y `Closes #3`, y luego push.
