# Tasks

## 1. Módulo, migraciones y contratos

- [x] 1.1 Crear el módulo Maven `tienda/notificaciones`, que depende solo de `compartido`, y agregarlo a `app`. Escribir la migración de control `V1_9__notificaciones.sql`:
  - el módulo `NOTIFICACIONES` con sus permisos, en los planes PRUEBA y PRO;
  - las tablas del cronograma y de sus cambios;
  - los parámetros globales `AVISOS_HORA_RESUMEN` y `AVISOS_ANTICIPACION` (D1, D2, D11).

  Verificar con `ArquitecturaModulosTest` y con una prueba de que una empresa nueva tiene el módulo y los permisos.
- [x] 1.2 Escribir la migración de empresa `V1_21__notificaciones.sql` con las tablas de D3, D5, D6 y D8. Agregar `EsquemaAnterior.SIN_NOTIFICACIONES` y actualizar a "1.21" las pruebas de migración existentes. Verificar que esas pruebas pasan.
- [x] 1.3 Agregar a `compartido.api` los contratos `CronogramaTributario`, `FuenteVencimientos`, `UsuariosEmpresa` y `EmpresasActivas`, con sus implementaciones en plataforma y auth (D2, D4, D7, D8). Verificar con una prueba de integración que `UsuariosEmpresa.activos()` devuelve los permisos que tendría el token de cada usuario.

## 2. Cronograma tributario de la plataforma

- [x] 2.1 Implementar el registro y reemplazo de un período con historial y validaciones (once grupos, fechas después del cierre), y la consulta por año (D2). Verificar con los escenarios de "Registro del cronograma de un período".
- [x] 2.2 Implementar la importación CSV, que registra todo o nada e informa la fila con error, y la consulta de pendientes hasta dos meses adelante. Verificar con los escenarios de "Importación del cronograma anual" y "Consulta del cronograma", incluido el acceso denegado a un usuario de empresa.

## 3. Calendario tributario de la empresa

- [x] 3.1 Implementar el perfil tributario: régimen con historial desde un período, prohibición del NRUS para RUC 20, buen contribuyente y PLAME, y el conflicto al cambiar el régimen sobre períodos con declaraciones (D3). Verificar con los escenarios de "Perfil tributario de la empresa" y "Cambio de régimen con declaraciones presentadas".
- [x] 3.2 Implementar el calendario calculado: obligaciones por régimen y período, grupo por dígito o BC, renta anual por el régimen de diciembre, y estados PENDIENTE, VENCIDA, PRESENTADA y SIN_CRONOGRAMA. Verificar con una prueba unitaria con las fechas 2027 de los escenarios y con pruebas de integración con fechas relativas de "Obligaciones según el régimen" y "Estado de cada obligación".
- [x] 3.3 Implementar la marca de declaración presentada (fuera de plazo calculado al leer), deshacer la marca con motivo, y `/api/v1/tributos` con permisos y módulo. Verificar con los escenarios de "Marca de declaración presentada" y "Acceso al calendario tributario".

## 4. Fuentes y bandeja de avisos

- [x] 4.1 Implementar `FuenteVencimientos` en finanzas (GASTO_FIJO, ALQUILER, PRESTAMO), compras (CUENTA_POR_PAGAR), ventas (CUENTA_POR_COBRAR) y tributos (TRIBUTO), con fecha tope y título legible (D4). Verificar con una prueba por fuente que devuelve lo pendiente y omite lo pagado, cobrado, omitido o presentado.
- [x] 4.2 Implementar la sincronización de avisos con huella, bloqueo consultivo y resolución automática, y la bandeja (D5):
  - visibilidad por permisos y módulo activo;
  - anticipación por fuente;
  - orden con lo vencido primero;
  - contador de no leídos y montos por fuente.

  Verificar con los escenarios de "Fuentes de vencimientos", "Avisos visibles según permisos", "Anticipación por fuente" y "Bandeja de avisos".
- [x] 4.3 Implementar leído y descartado por usuario, la reaparición cuando cambia el monto o el vencimiento, y la configuración de anticipación y hora del resumen (D6). Verificar con los escenarios de "Avisos leídos y descartados" y "Anticipación fuera de rango".

## 5. Preferencias, canales y resumen diario

- [x] 5.1 Implementar las preferencias por usuario: correo, WhatsApp con teléfono +51 y consentimiento con fecha, ambos desactivados por defecto (D6). Verificar con los escenarios de "Preferencias de notificación".
- [x] 5.2 Implementar los canales de correo (`spring-boot-starter-mail`) y WhatsApp Cloud API detrás de `CanalEnvio`, con su configuración por variables de entorno, y la consulta de canales y el envío de prueba de la plataforma (D9, D10). Verificar con dobles de prueba que el contenido del correo y los parámetros de la plantilla son los esperados, y con el escenario "WhatsApp sin configurar".
- [x] 5.3 Implementar el resumen diario idempotente. Incluye:
  - la tarea cada 15 minutos (desactivable) y `procesar(ahora)`;
  - el reclamo por usuario, canal y día;
  - OMITIDO sin avisos o sin canal;
  - los reintentos hasta tres;
  - la consulta de envíos con destino enmascarado (D8).

  Verificar con los escenarios de "Resumen diario", "Registro y reintento de envíos" y "Módulo de notificaciones".

## 6. Integración y documentación

- [x] 6.1 Escribir una prueba de extremo a extremo:
  - una tienda en el RMT con cronograma cargado, una declaración vencida, un recibo por vencer, una cuota de alquiler vencida y una factura de proveedor;
  - dos usuarios con permisos distintos, uno con correo y WhatsApp;
  - el resumen procesado dos veces, un pago que resuelve un aviso y una marca de declaración presentada.

  Verificar las bandejas, los mensajes de los dobles y el registro de envíos.
- [x] 6.2 Documentar en `backend/README.md` la sección de notificaciones y tributos:
  - endpoints y permisos;
  - carga del cronograma y formato CSV;
  - variables de entorno de correo y WhatsApp;
  - fuentes y anticipación.

  Agregar el cambio al párrafo de pruebas y verificar que los ejemplos de la sección coinciden con la API.
- [x] 6.3 Correr la suite completa en segundo plano (`mvn -o test`) y verificar que no hay fallas, `ArquitecturaModulosTest` incluido.

## Workflow follow-up

- Archivar el cambio cuando el usuario lo pida, sincronizando los specs de `plataforma/cronograma-tributario`, `tienda/tributos` y `tienda/notificaciones`.
