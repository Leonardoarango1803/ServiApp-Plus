# Tasks

## 1. Base de control y piezas compartidas

- [x] 1.1 Escribir la migración de control `V1_19__respaldos.sql`:
  - tablas `respaldo`, `restauracion`, `exportacion_datos`, `exportacion_descarga` y `baja_empresa`;
  - `empresa.en_mantenimiento`;
  - estados `DADA_DE_BAJA` y `ELIMINADA` en el `CHECK` de `empresa.estado`;
  - el índice único parcial del RUC (`WHERE estado <> 'ELIMINADA'`);
  - los parámetros globales `RESPALDOS_RETENCION_DIAS`, `RESTAURACION_RETENCION_DIAS`, `DIAS_RETIRO_DATOS` y `DIAS_VENCIDA_PARA_BAJA` con sus rangos;
  - el permiso `CONFIGURACION:EXPORTAR_DATOS`.

  Agregar las entidades y los repositorios. Verificar que arranca la suite de plataforma (`AprovisionamientoTest`, `MigracionBackofficeTest`) y que el rol Administrador de una empresa nueva tiene el permiso nuevo.
- [x] 1.2 Agregar en `compartido` lo siguiente:
  - `LectorTablas`: lista de tablas y secuencias desde `pg_catalog`, `COPY ... TO STDOUT` en CSV dentro de una transacción `REPEATABLE READ READ ONLY`, con columnas permitidas y `DateStyle=ISO`;
  - `CargadorTablas`: orden topológico por claves foráneas, `COPY ... FROM STDIN` y `setval`.

  Verificar con una prueba de integración que copia una base sembrada a otra base vacía migrada y obtiene los mismos conteos y secuencias. La prueba debe incluir una tabla que se referencia a sí misma y textos con comas, comillas, saltos de línea y tildes.
- [x] 1.3 Agregar el cifrado por flujo AES-256-GCM con cabecera (versión, id de clave, IV), la huella SHA-256 con `DigestOutputStream` y la resolución de clave actual y claves anteriores (`RESPALDOS_CLAVE_CIFRADO`, `RESPALDOS_CLAVES_ANTERIORES`). Verificar con pruebas unitarias:
  - ida y vuelta de 50 MB sin cargar todo en memoria;
  - clave errónea;
  - un byte alterado, que debe fallar;
  - descifrado con una clave anterior.
- [x] 1.4 Agregar la interfaz `AlmacenRespaldos` y su implementación en disco (`app.respaldos.directorio`). En `AdministradorBasesDatos`, agregar `eliminar` (con `FORCE`) y la creación con nombre de restauración. En `AlmacenArchivos`, agregar listar, copiar, intercambiar y eliminar la carpeta de una empresa. Verificar con pruebas unitarias y de integración de cada operación, incluida la validación de nombres.

## 2. Respaldos

- [x] 2.1 Implementar el servicio de respaldo:
  - genera el paquete ZIP (manifiesto, `datos/*.csv`, `archivos/**`) cifrado por flujo;
  - registra filas, archivos, tamaño, versión, clave y huella;
  - verifica al terminar (`INVALIDO` si falla) y deja FALLIDO con el detalle ante un error.

  Verificar con pruebas el contenido del manifiesto (120 productos y 3 fotos) y que el archivo no contiene texto legible de la empresa. Verificar también la consistencia: una venta registrada en paralelo aparece completa o no aparece.
- [x] 2.2 Implementar `RespaldosProgramados`:
  - encolado nocturno de las empresas ACTIVA, VENCIDA y SUSPENDIDA sin respaldo del día;
  - ejecutor con `FOR UPDATE SKIP LOCKED`;
  - reanudación al arrancar;
  - retención: conservar el último COMPLETADO, no vencer los MANUAL ni los PREVIO_RESTAURACION, y borrar los FALLIDOS a los 7 días.

  Todo depende de `app.respaldos.programado`. Verificar con pruebas el proceso repetido el mismo día, la empresa DADA_DE_BAJA excluida, el fallo de una empresa que no detiene a las demás y la retención con fecha simulada.
- [x] 2.3 Implementar las rutas de operador:
  - `GET` y `POST /api/v1/plataforma/empresas/{empresaId}/respaldos` (motivo obligatorio, 409 `RESPALDO_EN_CURSO`);
  - `DELETE .../respaldos/{respaldoId}` (409 `RESPALDO_EN_USO`, historial);
  - `GET /api/v1/plataforma/respaldos-fallidos` (último intento fallido o más de 48 horas sin respaldo, y respaldos desactivados por falta de clave);
  - el último respaldo en la ficha de la empresa.

  Agregar los roles en `RolesOperador`. Verificar con pruebas los permisos de ADMIN, SOPORTE y VENTAS y cada error.
- [x] 2.4 Documentar en `backend/README.md` la sección de respaldos:
  - qué se respalda y qué no (la base de control);
  - formato y cifrado;
  - `RESPALDOS_CLAVE_CIFRADO`, su custodia y su rotación;
  - `app.respaldos.directorio` en otro volumen;
  - retención y monitoreo de respaldos fallidos.

## 3. Restauración

- [x] 3.1 Agregar el mantenimiento:
  - `en_mantenimiento` en `EstadoEmpresas.Vista`, con invalidación de la caché por evento;
  - 503 `EMPRESA_EN_MANTENIMIENTO` en `FiltroContextoEmpresa`, `DirectorioTiendasServicio` y `DirectorioCanalesServicio`;
  - exclusión en `EmpresasActivasServicio` para los procesos programados.

  Verificar con pruebas que una venta, la tienda web pública y el webhook de WhatsApp responden 503, y que otra empresa opera normalmente.
- [x] 3.2 Implementar el servicio de restauración:
  1. verificar la huella;
  2. tomar el respaldo PREVIO_RESTAURACION;
  3. crear la base nueva y migrarla a la versión del manifiesto;
  4. cargar los datos y las secuencias;
  5. migrarla a la versión actual y comparar los conteos;
  6. intercambiar los archivos y cambiar `nombre_bd`;
  7. cerrar el pool, registrar en el historial y quitar el mantenimiento.

  Ante cualquier fallo, eliminar la base nueva y la carpeta temporal y dejar la empresa intacta. Al arrancar, marcar FALLIDA la restauración EN_CURSO y apagar el mantenimiento. Verificar con pruebas:
  - productos borrados que vuelven con sus fotos;
  - una venta posterior que no choca con los correlativos restaurados;
  - un respaldo con versión de migraciones anterior;
  - un fallo simulado en la carga con la empresa intacta;
  - el reinicio a mitad de una restauración.
- [x] 3.3 Implementar las rutas:
  - `POST /api/v1/plataforma/empresas/{empresaId}/respaldos/{respaldoId}/restauracion`, solo para ADMIN, con motivo y confirmación del RUC (400 `CONFIRMACION_INVALIDA`, 409 `RESPALDO_NO_RESTAURABLE`, 409 si ya hay otra EN_CURSO);
  - `GET .../restauraciones`.

  Implementar en el proceso nocturno la eliminación de la base y los archivos anteriores pasados `RESTAURACION_RETENCION_DIAS`. Verificar con pruebas los permisos, cada error y la eliminación con fecha simulada.
- [x] 3.4 Documentar en `backend/README.md` la restauración: quién la pide, el respaldo previo, el mantenimiento, cómo deshacerla con el respaldo previo y la conservación de la base anterior.

## 4. Exportación de datos

- [x] 4.1 Implementar el generador del ZIP de exportación sobre `LectorTablas`:
  - CSV con BOM por tabla;
  - columnas secretas omitidas por patrón y por lista explícita;
  - `usuarios.csv` por la API de `auth`, sin claves;
  - `archivos/`, `diccionario.csv` (con columnas omitidas) y `LEEME.txt`.

  Verificar con pruebas:
  - conteos de productos y ventas;
  - texto con comas y tildes;
  - tabla vacía con solo el encabezado;
  - el token del canal de WhatsApp y los hashes de usuarios ausentes;
  - que toda columna con nombre sospechoso de la base sembrada esté clasificada.
- [x] 4.2 Implementar `ExportacionesProgramadas`: ejecutor, reintento al arrancar (vuelve a PENDIENTE), FALLIDA con mensaje entendible y limpieza a los 7 días (pasa a VENCIDA). Verificar con pruebas el reinicio durante la exportación y la limpieza con fecha simulada.
- [x] 4.3 Implementar las rutas de la empresa:
  - `POST` y `GET /api/v1/exportaciones-datos` (permiso `CONFIGURACION:EXPORTAR_DATOS`, 409 `EXPORTACION_EN_CURSO`);
  - `GET /api/v1/exportaciones-datos/{exportacionId}/archivo` (nombre `exportacion-<ruc>-<fecha>.zip`, registro de la descarga, 410 `EXPORTACION_VENCIDA`, 404 para otra empresa).

  Permitir estas rutas en `FiltroContextoEmpresa` para empresas VENCIDA, SUSPENDIDA y DADA_DE_BAJA. Verificar con pruebas el permiso, la empresa VENCIDA que exporta y la descarga cruzada entre empresas.
- [x] 4.4 Documentar en `backend/README.md` la exportación: contenido, formato, qué se omite, vigencia y cómo abrir los CSV en Excel.

## 5. Baja y eliminación

- [x] 5.1 Implementar en `CicloVidaEmpresas` los pasos a DADA_DE_BAJA, la reversión y la eliminación, con `baja_empresa` y el historial. Aplicar estas reglas:
  - 403 `EMPRESA_DADA_DE_BAJA` para las escrituras, salvo la exportación;
  - 409 `EMPRESA_DADA_DE_BAJA` para pagos y cambio de plan;
  - tienda web y canales cerrados (404);
  - inicio de sesión permitido hasta ELIMINADA.

  Verificar con pruebas cada regla del plazo de retiro.
- [x] 5.2 Implementar las rutas:
  - `POST /api/v1/baja`: permiso `CONFIGURACION:USUARIOS`, confirmación del RUC, 403 con token de soporte;
  - `POST /api/v1/plataforma/empresas/{empresaId}/baja`: solo ADMIN, con motivo;
  - `POST .../baja/reversion`: vuelve a ACTIVA o VENCIDA según la suscripción, 409 `BAJA_NO_REVERSIBLE` pasado el plazo.

  Verificar con pruebas cada caso y los permisos de SOPORTE y VENTAS.
- [x] 5.3 Implementar `BajasProgramadas`:
  - la baja automática después de `DIAS_VENCIDA_PARA_BAJA` (0 la desactiva, las SUSPENDIDA nunca);
  - la fuente de avisos `BAJA_EMPRESA` en `notificaciones`, que desaparece al volver a ACTIVA;
  - la eliminación definitiva idempotente por pasos: pool, bases, archivos, respaldos, exportaciones, `auth.quitarEmpresa`, datos de contacto y notas.

  Verificar con pruebas con fecha simulada:
  - baja a los 181 días;
  - aviso a 30 días;
  - fin del plazo con la base y la carpeta ya inexistentes;
  - el usuario de dos empresas que conserva la otra;
  - un fallo parcial que se completa la noche siguiente;
  - un RUC ELIMINADO que se registra de nuevo, y un RUC DADA_DE_BAJA que se rechaza.
- [x] 5.4 Documentar en `backend/README.md` el ciclo de baja: estados, plazos y parámetros, aviso, reversión, qué se elimina y qué se conserva (Ley 29733 y obligación contable de los pagos).

## 6. Integración

- [x] 6.1 Escribir `RespaldosExtremoAExtremoTest`:
  1. una empresa con ventas, productos con fotos y WhatsApp conectado recibe su respaldo nocturno;
  2. borra productos por error;
  3. un ADMIN restaura y los productos vuelven;
  4. la empresa exporta y el ZIP no tiene secretos;
  5. vence, pasa a la baja automática, descarga su exportación dentro del plazo;
  6. queda ELIMINADA sin rastro en disco ni en el servidor.

  Debe pasar.
- [x] 6.2 Actualizar la lista de cambios cubiertos en la sección "Pruebas" de `backend/README.md`, verificar con `ExtremoAExtremoTest` que las rutas nuevas están en la documentación OpenAPI y correr la suite completa (`mvn -o test`) sin fallos.
