# Proposal

## Why

La tienda ya registra en el sistema lo que tiene que pagar y cobrar: recibos de gastos fijos, cuotas de alquiler, préstamos, facturas de proveedores y ventas a cuenta. También tiene que presentar a SUNAT sus declaraciones mensuales y anuales. Pero hoy el dueño solo ve los vencimientos si entra a consultar cada módulo, y el cronograma de SUNAT lo revisa por su cuenta, según el último dígito de su RUC. Las multas por declarar tarde y la mora de los alquileres salen de olvidos. Este cambio reúne todos los vencimientos en una bandeja de avisos. También envía cada día un resumen por correo y por WhatsApp. Es el siguiente paso de la hoja de ruta, y los cambios de compras y de gastos fijos y alquileres dejaron sus avisos para él.

## What Changes

- **Cronograma tributario de la plataforma.** El administrador de la plataforma registra o importa cada año el cronograma de SUNAT:
  - el mensual, por período tributario;
  - el anual, por ejercicio;
  - cada uno con la fecha de vencimiento por último dígito del RUC y la de los buenos contribuyentes.

  El cronograma sirve a todas las empresas.
- **Perfil y calendario tributario de la empresa.** Cada empresa indica su régimen, con historial desde un período: NRUS, RER, RMT o General. Un RUC 20 no puede estar en el NRUS. También indica si es buen contribuyente y si declara planilla electrónica (PLAME). Con eso y el último dígito de su RUC, el sistema arma su calendario:
  - cuota NRUS o IGV-Renta mensual (PDT 621);
  - PLAME;
  - Renta anual en el RMT y el General.

  Cada obligación queda PENDIENTE, VENCIDA o PRESENTADA. Se marca como presentada con su fecha y número de orden opcional. No se calculan impuestos.
- **Bandeja de avisos.** Cada usuario ve los vencimientos próximos y los vencidos de las fuentes que su rol le permite ver. Puede marcarlos como leídos o descartarlos, y la bandeja tiene un contador de no leídos. Las fuentes son:
  - gastos fijos, alquileres cobrados y pagados, y préstamos (FINANZAS);
  - cuentas por pagar (COMPRAS);
  - cuentas por cobrar (VENTAS);
  - obligaciones tributarias.

  Un aviso se resuelve solo cuando su origen se paga, se cobra, se presenta o se anula. Los días de anticipación se configuran por fuente.
- **Resumen diario por correo y WhatsApp.** A la hora que configura la empresa, cada usuario que lo activó recibe un resumen de lo vencido y lo que vence pronto. Lo recibe por correo, por WhatsApp o por los dos, y solo si hay algo que avisar. Los envíos salen de un correo y de un número de WhatsApp Business de la plataforma, y el mensaje lleva el nombre de la empresa. El sistema:
  - envía como máximo un resumen por usuario, canal, empresa y día;
  - registra cada envío;
  - reintenta los fallidos.

  WhatsApp necesita el teléfono del usuario y su consentimiento explícito. Se puede desactivar en cualquier momento.
- **Módulo nuevo `NOTIFICACIONES`.** Está en los planes PRUEBA y PRO y trae los permisos `NOTIFICACIONES:VER`, `NOTIFICACIONES:TRIBUTOS` y `NOTIFICACIONES:GESTIONAR`.
- **Fuera de alcance:**
  - mensajes entrantes de WhatsApp, respuestas y baja por "STOP" (cambio de WhatsApp/CRM);
  - cálculo de impuestos, generación de PDT o formularios, libros electrónicos y SIRE;
  - avisos inmediatos por evento y notificaciones push;
  - credenciales de WhatsApp o SMTP propias de cada empresa;
  - avisos filtrados por sede.

## Capabilities

### New Capabilities
- `plataforma/cronograma-tributario`: cronograma de vencimientos de SUNAT por año, período o ejercicio y último dígito del RUC (más buenos contribuyentes), registrado e importado por el administrador de la plataforma.
- `tienda/tributos`: perfil tributario de la empresa (régimen con historial, buen contribuyente, PLAME) y su calendario de obligaciones con estado y marca de presentación.
- `tienda/notificaciones`: fuentes de vencimientos, bandeja de avisos por usuario según permisos, preferencias de canal y resumen diario por correo y WhatsApp con registro de envíos.

### Modified Capabilities
(ninguna: las fuentes existentes no cambian lo que hacen, solo exponen sus vencimientos al módulo de notificaciones)

## Impact

- **Base de control:** tablas del cronograma tributario, el módulo `NOTIFICACIONES` con sus permisos y planes, y los parámetros globales de los canales que no son secretos.
- **Base de cada empresa:** migración `V1_21` con:
  - el perfil tributario y su historial;
  - las declaraciones presentadas;
  - los avisos y su estado por usuario;
  - las preferencias de notificación;
  - el registro de envíos.
- **`compartido.api`:**
  - un contrato `FuenteVencimientos`, que implementan finanzas, compras y ventas;
  - un contrato de lectura del cronograma, que implementa plataforma.
- **Módulo Maven nuevo `tienda/notificaciones`:** el calendario tributario, la bandeja, los resúmenes y las tareas programadas en la zona America/Lima.
- **API nueva:**
  - `/api/v1/plataforma/cronograma-tributario`;
  - `/api/v1/tributos`;
  - `/api/v1/avisos` (bandeja y preferencias);
  - `/api/v1/plataforma/notificaciones`, para ver el estado de los canales y enviar una prueba.
- **Dependencias:** `spring-boot-starter-mail` para el correo y un cliente HTTP hacia la API de WhatsApp Cloud de Meta. Las credenciales van por variables de entorno, nunca en la base. Si no están configuradas, los envíos de ese canal quedan OMITIDOS.
- **Costo:** cada resumen por WhatsApp es un mensaje de plantilla de utilidad que Meta cobra. La plantilla debe aprobarse antes de usarla en producción.
