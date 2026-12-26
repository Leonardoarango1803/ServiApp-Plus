# Tasks

## 1. Pruebas que fallan antes de corregir

- [x] 1.1 Partir de `main` de GitHub, que ya incluye `limitar-compras-por-sede`. Se trae cuando el dueño lo pida; sin eso no se empieza. (2026-12-26: la rama ya parte de `main` de GitHub.)
- [x] 1.2 Agregar a `ProveedoresTest` una prueba por escenario de "Quién ve la deuda de un proveedor", con tres personas que tienen un solo permiso cada una. Comprobar que el campo `deuda` no existe en la respuesta, no solo que sea cero. Verificar que fallan las de `ANOTAR` y `GESTIONAR`, y que la de `PAGAR` ya pasa. (2026-12-26: `laDeudaSoloLlegaAQuienVeLasCuentasPorPagar` y `quienSoloGestionaProveedoresNoVeLaDeuda`, en dos pruebas porque el plan de prueba admite 3 usuarios. Sin la corrección fallan ANOTAR y GESTIONAR; PAGAR y VER ya pasaban.)

## 2. Corrección

- [x] 2.1 En `ProveedoresServicio.vista`, incluir la deuda solo con `COMPRAS:VER` o `COMPRAS:PAGAR`, y omitir el campo en los demás casos (D1 y D2). Verificar con 1.2 en verde.

## 3. Documentación y verificación

- [x] 3.1 Actualizar `backend/README.md`: quién ve la deuda de un proveedor y que el campo puede faltar.
- [x] 3.2 Correr los paquetes `compras` y `finanzas`, `RutasApiTest` y `ArquitecturaModulosTest`. Todos en verde. (2026-12-26: 22 clases, 129 pruebas, todas en verde.)
- [x] 3.3 Correr la suite completa con `mvn -o verify`, sin otro Maven en el árbol. Debe terminar con 0 fallos. (2026-12-26: 1101 pruebas, junto con `exigir-finanzas-al-pagar-desde-cuenta`; la única falla es `VentasPreciosPorSedeTest.anularCobroOConsumoYCorregirReporteDeOtraSedeResponden403`, del #16, que lleva otra sesión.)
- [x] 3.4 Revisión de seguridad del diff con la skill `security-audit`, con aprobación previa del dueño. Anotar el resultado en `docs/seguridad/REGISTRO-AUDITORIA.md`, donde el #43 figura como abierto. (2026-12-26: revisor independiente, sin la skill `security-audit`, que no estaba instalada. Sin hallazgos; se agregó la prueba de `COMPRAS:VER` que sugirió. Anotado en el registro.)

## Workflow follow-up

- Aprobado por el dueño el 2026-12-25, sin cambios. Falta programarlo.
- Archivar con sincronización de specs y hacer el commit con `Closes #43`, cuando el dueño lo pida.
