# Design

## Context

- **El límite actual.** `NumerosAcotados` (en `compartido`) define el límite común: hasta 30 dígitos, una escala entre −30 y 30 y un texto de hasta 100 caracteres. Lo aplican:
  - `DeserializadorDecimalAcotado`, para los cuerpos JSON;
  - `ConfiguracionNumeros`, para los parámetros de URL;
  - `TiposDato`, para los parámetros `DECIMAL`;
  - `MovimientosServicio`, para el CSV de ingreso masivo;
  - `reportes/consulta/Valores`, para los filtros.

  Un número fuera del límite lanza `NumeroFueraDeLimite`, y `ManejadorErrores` lo traduce a 400 `VALIDACION` con el campo.
- **Lo que falta.** El límite no mira el valor. `1E+20` tiene un dígito y escala −20, así que pasa. Si el servicio no tiene un máximo, Hibernate intenta guardarlo y PostgreSQL responde `numeric field overflow` (SQLState `22003`). Spring lo envuelve en una `DataIntegrityViolationException`, que `ManejadorErrores.integridad` responde como 409 `CONFLICTO`.
- **Columnas.**
  - Las anchas son `NUMERIC(14,2)` (332 usos), `(14,3)`, `(14,4)`, `(12,2)` y `(16,6)`. El mayor valor que cabe en todas es casi 10¹⁰.
  - Las angostas y quién las valida hoy:

    | Columnas | Tipo | Validación actual |
    |---|---|---|
    | posición y medidas de almacenes y ubicaciones | `(10,3)` | `AlmacenesServicio.validarEspacio`, hasta 1000 |
    | giro | `(4,1)` | `AlmacenesServicio.validarEspacio`, menos de 360 |
    | comisión de tarjeta | `(6,3)` | `CuentasServicio`, menos de 100 |
    | horas extra | `(5,2)` y `(7,2)` | `AsistenciaServicio`, de 0 a 24; la planilla las suma |
    | porcentaje de promociones | `(7,3)` | `PromocionesServicio` |
    | porcentaje de márgenes | `(7,2)` | `MargenesServicio.validarPorcentaje` |
    | tasa de IGV | `(6,4)` | facturación |
    | porcentaje de lotes de precios | `(7,2)` | `LotesServicio`, solo mayor que −100: **falta el máximo** |
    | tasa de préstamos | `(12,6)` | `PrestamosServicio.tem`, solo no negativa: **falta el máximo** |

## Goals / Non-Goals

**Goals:**
- Que un valor demasiado grande responda siempre 400 y nunca 409, con el campo cuando se conoce.
- Un solo tope común en el mismo lugar que el límite de dígitos, para que valga también en las rutas futuras.

**Non-Goals:**
- Un máximo de negocio en cada campo de cada servicio (opción descartada por el dueño).
- Cambiar columnas o migrar datos.
- Los campos `double`/`int`/`long`: Jackson ya rechaza un entero que no cabe, y ningún `double` recibe montos.

## Decisions

### D1. Tope común en `NumerosAcotados`

- **Qué se agrega.** `MAXIMO_VALOR = 10 000 000 000` (10¹⁰). `admite` comprueba además `v.abs() < MAXIMO_VALOR`.
- **Sin costo extra.** La comparación ocurre después de la de escala y precisión, así que el número ya está acotado y comparar no cuesta.
- **Mensaje.** El de `NumeroFueraDeLimite` pasa a decir que el valor absoluto debe ser menor que 10 000 000 000, además del límite de dígitos.
- **Dónde vale.** Todos los que usan `admite` o `leer` reciben el tope sin cambios propios.

*Alternativa descartada:* un tope por tipo de columna. Exige saber la columna desde el deserializador, que no la conoce.

### D2. Red de seguridad para `22003`

27 servicios atrapan `DataIntegrityViolationException` para responder su propio 409, por ejemplo `ComprasServicio` ("misma clave o mismo comprobante"). Si el desborde llegara como esa excepción, quedaría oculto antes de llegar al manejador general.

Por eso se traduce antes:
- **`DialectoJpa`** extiende `HibernateJpaDialect`. Si la causa es una `SQLException` con SQLState `22003`, devuelve `NumeroNoCabeEnColumna` en vez de la traducción normal.
  - Las dos fábricas de `EntityManager` lo usan (`setJpaDialect`).
  - Vale para los repositorios y para el commit de `JpaTransactionManager`, que traducen con el dialecto de la fábrica.
- **`NumeroNoCabeEnColumna`** extiende `NonTransientDataAccessException`, no `DataIntegrityViolationException`, así que ningún `catch` de servicio la atrapa.
- **`ManejadorErrores`** la responde con 400 `VALIDACION`, el mensaje "Un número no cabe en el valor máximo permitido" y sin `errores`.
- **Respaldo.** `ManejadorErrores.integridad` también revisa las causas: si una `DataIntegrityViolationException` llega por otro camino, como JDBC directo, con `22003`, responde lo mismo. Si no, sigue en 409.
- **Sin dependencias.** Solo usa `java.sql.SQLException`, así que `compartido` no gana dependencias de PostgreSQL.

*Alternativa descartada:* tocar cada uno de los 27 `catch`. Es fácil olvidar uno nuevo.

### D3. Los dos máximos que faltan

- **Lotes de precios.** `LotesServicio` rechaza `porcentaje > 1000`. Es el mismo máximo que el CHECK de márgenes (`porcentaje <= 1000`).
- **Préstamos.** `PrestamosServicio.tem` rechaza `tasa > 1000`, para TEA y para TEM. Cabe de sobra en `NUMERIC(12,6)` y cubre tasas informales altas.

## Risks / Trade-offs

- **[Un cálculo legítimo de más de 10¹⁰]** → No hay montos así en una pyme. Los simuladores reciben datos de un negocio, no resultados.
- **[El 400 de la red no nombra el campo]** → PostgreSQL no da la columna en `22003`. Es el último recurso: los campos que llegan por la API ya se cortan antes con su nombre.
- **[Otro SQLState `22003` que no sea de una solicitud]** → Solo ocurre al convertir números, y en este sistema todos vienen de una solicitud o de un cálculo con ella.

## Migration Plan

Sin migración. Se despliega con el backend. Para revertir, se vuelve a la versión anterior.

## Open Questions

Ninguna.
