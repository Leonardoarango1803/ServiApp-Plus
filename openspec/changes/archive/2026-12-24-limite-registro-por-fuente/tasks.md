# Tasks

## 1. Pruebas primero

- [x] 1.1 En `RegistroProtegidoTest`, agregar casos con la IP fijada en la solicitud de MockMvc, uno por escenario del spec:
  - misma IP en el tope, con otro correo → 429 y nada creado;
  - mismo correo con otras mayúsculas desde otra IP → 429;
  - otra fuente sigue registrando;
  - IPv6 de la misma red /64 → 429;
  - 5 registros en paralelo con 1 de cupo → exactamente 1 empresa;
  - huellas de más de 24 horas vacías tras un registro nuevo;
  - registro desde la plataforma sin huellas.

  Restaurar el tope por fuente en `@AfterEach`. Verificar que fallan antes de implementar.
- [x] 1.2 En `PruebaIntegracion.ajustarTopeDeRegistros`, subir también `REGISTROS_PUBLICOS_POR_FUENTE_DIA` para la suite, porque todas las pruebas registran desde la misma IP. Exponer el valor en una constante como `TOPE_REGISTROS_PRUEBAS`.

## 2. Base de control

- [x] 2.1 Migración `V1_28__registro_por_fuente.sql`:
  - columnas `huella_ip_registro` y `huella_correo_registro` (`CHAR(64)`, nulas);
  - índices parciales por cada huella y `creado_en`, con `WHERE origen = 'REGISTRO' AND huella_… IS NOT NULL`;
  - el parámetro `REGISTROS_PUBLICOS_POR_FUENTE_DIA` (ENTERO, `3`, protegido, `minimo` 1, `maximo` 50).

  Verificar con `mvn -o -q -DskipTests install` y arrancando las pruebas de registro.
- [x] 2.2 Agregar a `Empresa` los dos campos con sus accesores. Agregar a `EmpresaRepositorio`:
  - el conteo por huella de IP y por huella de correo desde una fecha;
  - el primer registro de cada una;
  - el `UPDATE` que borra las huellas viejas (`@Modifying`).

## 3. Registro

- [x] 3.1 `RegistroEmpresas.registrarPublico(Solicitud, String ip)`: calcular las huellas (`DireccionIp.clave`, correo en minúsculas sin espacios). Dentro de la transacción y del bloqueo: borrar las huellas viejas, exigir el tope por IP, exigir el tope por correo y, al final, el global. Guardar las huellas en la empresa. Calcular `Retry-After` desde el registro más antiguo de la fuente.
- [x] 3.2 `RegistroController.registrar` pasa `req.getRemoteAddr()` a `registrarPublico`. Verificar con `RegistroProtegidoTest` en verde.

## 4. Documentación y verificación

- [x] 4.1 Actualizar `backend/README.md`, en el punto del tope global del registro público: el tope por fuente, la IP por /64, el correo sin mayúsculas, las huellas y su borrado.
- [x] 4.2 Correr las pruebas del área sin otro Maven en el árbol: `RegistroProtegidoTest`, `EstadoRegistroTest`, `AprovisionamientoTest`, `ParametrosTest`, `ArquitecturaModulosTest` y `ExtremoAExtremoTest`. Todas en verde.
- [x] 4.3 Correr la suite completa con `mvn -o verify` en segundo plano. Debe terminar con 0 fallos.
  - Resultado (2026-12-24): 916 pruebas. Hubo 13 fallos en `BackofficeExtremoAExtremoTest`, `PlanesEdicionTest`, `SuscripcionesTest` y `VariantesLimitePlanTest`, que corrieron después de medianoche: `PruebaBackoffice.HOY` fija la fecha al cargar la clase y la suite empezó el día anterior. Repetidas el mismo día, las 4 clases pasan sin fallos, junto con las pruebas del área.
- [x] 4.4 Hacer la revisión de seguridad del diff con la skill `security-audit` en modo revisión de un cambio, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Archivar el cambio con sincronización de specs, con aprobación del dueño.
- Commit `security(plataforma): tope diario por fuente en el registro público de empresas` con `Refs` al archivo y `Closes #5`, y luego push.
