# Tasks

## 1. Pruebas que fallan antes de corregir

- [x] 1.1 Crear `LimitesRecursosTest` con un caso por tope:
  - simular una promoción de tres años y una campaña larga, guardada por SQL;
  - crear una campaña de dos años;
  - buscar sesiones de un año;
  - listar reportes diarios de dos años y con el fin antes del inicio;
  - un ingreso masivo y un ajuste de 10 001 líneas;
  - registrar un régimen desde 0000-01 y desde dentro de dos años.

  Agregar también los casos que siguen igual: 366 días de simulación, 92 días de búsqueda y de listado, y un régimen desde 2000-01.
- [x] 1.2 Agregar pruebas unitarias para:
  - la descarga de adjuntos, con un servidor local que envía más de 16 MB con y sin `Content-Length` y uno que no responde;
  - el tope de ejecuciones de reportes, con ejecuciones que esperan;
  - el proveedor simulado con 10 001 tickets.

  Correr las pruebas y verificar que fallan antes de implementar.

## 2. Rangos y tamaños

- [x] 2.1 Simuladores y campañas: tope de 366 días en `SimulacionServicio` (promoción y campaña) y en `CampanasServicio.validar`.
- [x] 2.2 Caja y ventas: tope de 92 días en `SesionesServicio.buscar` y en `ReportesDiariosServicio.listar`, que también rechaza un fin anterior al inicio.
- [x] 2.3 Inventario: contar `lineas` y `conteos` contra `MAX_LINEAS` al inicio de `ingresarMasivo` y `ajustar`.
- [x] 2.4 Tributos: rango de 2000-01 a 12 meses adelante en el inicio de un régimen, y `CalendarioTributario` desde 2000-01 como mínimo.

## 3. Descargas, ejecuciones y memoria

- [x] 3.1 `ClienteMetaHttp.descargar`: tiempos de espera, rechazo por `Content-Length` y lectura cortada al pasar de 16 MB.
- [x] 3.2 Reportes: permisos por usuario y por empresa en `EjecucionReportes.correr`, con 429 `DEMASIADAS_SOLICITUDES` y `Retry-After`, y las propiedades nuevas en `LimitesReportes`.
- [x] 3.3 `ProveedorSimulado`: mapa de tickets con tope de 10 000, que descarta los más antiguos.

## 4. Documentación y verificación

- [x] 4.1 Actualizar `backend/README.md` con cada tope, las dos propiedades nuevas y el cambio incompatible, y agregar el cambio a la lista de cambios cubiertos.
- [x] 4.2 Correr las pruebas del área sin otro Maven en el árbol: las clases nuevas, las de `pe.gestion.simuladores`, `pe.gestion.precios`, `pe.gestion.caja`, `pe.gestion.ventas`, `pe.gestion.inventario`, `pe.gestion.notificaciones`, `pe.gestion.mesaayuda`, `pe.gestion.reportes` y `pe.gestion.facturacion`, y `ArquitecturaModulosTest`. Todas en verde. (2026-12-26: suite completa en la nube; todas las clases del área en verde salvo `VentasPreciosPorSedeTest`, que es del cambio `filtrar-ventas-precios-por-sede`.)
- [x] 4.3 Hacer la revisión de seguridad del diff con la skill `security-audit` en modo revisión de un cambio, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`, marcar los 9 hallazgos como corregidos y dejar el dato del dueño: aún no hay despliegue ni límite de solicitudes delante de la API. (2026-12-26: revisor independiente, sin la skill. 1 hallazgo medio y 1 bajo, corregidos: el aprendizaje del aumento solo usa promociones que empezaron en los últimos 366 días, y la exportación mantiene su lugar hasta generar el archivo. Pruebas: `SimuladoresTest.promocionPasadaDeHaceMasDeUnAnioNoSeAprende` y `ExportacionReportesTest.exportarConLaEmpresaEnSuTopeResponde429`.)
- [x] 4.4 Correr la suite completa antes de las 22:30 y anotar el resultado. (2026-12-26, en la nube con `LC_ALL=C.UTF-8`: 997 pruebas, 1 falla y 1 omitida. La falla es `VentasPreciosPorSedeTest.anularCobroOConsumoYCorregirReporteDeOtraSedeResponden403`, del cambio `filtrar-ventas-precios-por-sede`: el consumo del personal ya crea el reporte del día y la prueba intenta registrarlo después, así que recibe 409. Antes se corrigió `EsquemaAnterior`, que no deshacía V1_65 ni V1_66 y hacía fallar 7 pruebas de migración y la de restauración.)
