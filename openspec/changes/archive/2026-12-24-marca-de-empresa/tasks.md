# Tasks

## 1. Pruebas primero

- [x] 1.1 Crear `MarcaEmpresasTest` en `app/src/test/java/pe/gestion/plataforma`, con un caso por escenario de `marca-empresas`, salvo la restauración. Incluir plan pagado, prueba, vencida, dos empresas separadas, roles, SVG, reemplazo del archivo y empresa en mantenimiento. Verificar que fallan antes de implementar.
- [x] 1.2 Agregar a `RestauracionTest` el caso del logo anterior y a `ExportacionDatosTest` el de la marca en el ZIP. Verificar que fallan antes de implementar.

## 2. Base de la empresa

- [x] 2.1 Migración `plataforma/src/main/resources/db/empresa/V1_64__marca.sql` con la tabla `marca_empresa` de una sola fila (D1). Antes, confirmar que 64 sigue libre. Verificar que una empresa nueva y una existente migran.
- [x] 2.2 Entidad y repositorio en `pe.gestion.plataforma.datos`.

## 3. Servicio y rutas

- [x] 3.1 Servicio de marca: marca visible según el plan, logo visible, y configuración por un operador con el orden de D5.
- [x] 3.2 Tipo `MARCA` en `HistorialEmpresas`, con el nombre anterior y el nuevo, o si el logo se subió o se quitó.
- [x] 3.3 Rutas de la empresa y de los operadores (D4). Verificar con `MarcaEmpresasTest`, `RestauracionTest` y `ExportacionDatosTest` en verde.

## 4. Documentación y verificación

- [x] 4.1 Actualizar `backend/README.md` con las rutas, la regla del plan y los formatos del logo.
- [x] 4.2 Correr las pruebas del área: las de 3.3, `RutasApiTest`, `ArquitecturaModulosTest`, `AislamientoEmpresasTest`, `AuditoriaPlataformaTest` y `BajaEmpresasTest`. Todas en verde.
- [x] 4.3 Correr la suite completa con `mvn -o verify` en segundo plano, sin otro Maven en el árbol. Debe terminar con 0 fallos.
- [x] 4.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`.

## Workflow follow-up

- Archivar con sincronización de specs y hacer el commit, cuando el dueño lo pida.
