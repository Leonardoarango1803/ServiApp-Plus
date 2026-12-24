# Design

## Context

- **Cómo entran hoy los decimales:**
  - **Cuerpos JSON.** Unos 60 tipos de `@RequestBody`, en plataforma, caja, catálogo, compras, finanzas, inventario, pagos, personal, precios, simuladores, tienda web y ventas, tienen campos `BigDecimal`, directos o en listas anidadas. Jackson los lee con su `BigDecimalDeserializer`, que acepta números y textos, y no limita el exponente.
  - **Cuerpos sin tipo.** Los simuladores reciben `Map<String, Object>` y lo convierten con `mapper.convertValue`. En el mapa los números son `Double`, porque `USE_BIG_DECIMAL_FOR_FLOATS` está apagado. La conversión al tipo final vuelve a pasar por el deserializador de `BigDecimal`.
  - **Parámetros de la URL.** Ninguna ruta tiene hoy un `@RequestParam` o `@PathVariable` decimal.
  - **Textos convertidos a número:**
    - `TiposDato.validar`, para los parámetros `DECIMAL`, con `new BigDecimal(valor)`. Los servicios leen después el valor con `Parametros.decimal`, que usa `BigDecimal::new`, y lo usan en cálculos de cada venta.
    - `MovimientosServicio`, para el CSV de ingreso masivo.
    - `reportes/consulta/Valores.convertir`, para los filtros.
    - `RecepcionesServicio.sumar` ya está acotado por la expresión `PARTES`, sin exponente y con hasta 3 decimales.
    - `Formula` solo acepta dígitos y un punto, sin exponente.
- **Validaciones actuales:** varios servicios comprueban los decimales con `stripTrailingZeros().scale() > n`, por ejemplo `SoporteFinanzas.positivo`, `PromocionesServicio` y facturación. Esa comprobación no detecta una escala negativa. Solo facturación tiene máximos (`MAXIMO_*`), y los agregó el cambio `facturacion-electronica-sunat`.
- **Columnas:** el decimal más grande que se guarda es `NUMERIC(16,6)`. Lo común es `NUMERIC(14,2)` y `NUMERIC(14,3)`.
- **Errores:** `ManejadorErrores.malformado` responde 400 `SOLICITUD_INVALIDA` y saca el `campo` de la ruta de la `JsonMappingException` o del nombre del parámetro. `ErrorNegocio.validacion` arma `VALIDACION` con `errores: [{campo, mensaje}]`.
- **Jackson** 2.21 (Spring Boot 3.5.16). Spring Boot registra en su `ObjectMapper` todo bean de tipo `com.fasterxml.jackson.databind.Module`. `@SpringBootApplication` está en `pe.gestion`, así que escanea `compartido`.
- **Restricciones:** sin dependencias nuevas, sin migraciones, y las pruebas corren en Windows.

## Goals / Non-Goals

**Goals:**
- Que ningún decimal recibido de un cliente pueda tener una escala o una precisión que haga caro calcular con él, en todas las rutas presentes y futuras, sin tocar cada servicio.
- Responder 400 `VALIDACION` con el campo, en el formato de siempre.
- Aplicar el mismo límite a los textos que el sistema convierte en decimal.

**Non-Goals:**
- Máximos de negocio por campo, como los de facturación, en los demás módulos. Un `1E+20` dentro del límite común sigue llegando al servicio. Si el servicio no tiene un máximo, la base lo rechaza por desborde de la columna, y eso responde 409 `CONFLICTO` como hasta hoy. Ver Riesgos.
- Campos `double`/`Double` en los cuerpos: ninguno recibe montos, y `1E+999999999` en un `double` se lee como infinito sin costo.
- Quitar las validaciones de facturación. Se quedan, porque además fijan máximos de negocio.

## Decisions

### 1. El límite: 30 dígitos, escala entre −30 y 30, y 100 caracteres de texto

- **Escala** (`|scale| ≤ 30`). Es la causa del problema. Con 30, el peor `setScale(2)` arma un entero de 32 dígitos. Admite valores hasta 10³⁰ y hasta 30 decimales, de sobra para `NUMERIC(16,6)`. También cubre las cifras que salen de un `double` del cliente, que tienen 17 dígitos y, salvo valores menores que 10⁻¹³, menos de 30 decimales.
- **Precisión** (`precision ≤ 30`). Es defensa en profundidad. Ninguna columna pasa de 16 dígitos, y `CalculoPrestamos` trabaja con `DECIMAL64`, que da 16.
- **Largo del texto** (≤ 100 caracteres). Jackson ya lo limita a 1000. El CSV y los parámetros no tienen tope, y `new BigDecimal` sobre millones de dígitos cuesta tiempo cuadrático. Por eso el texto se mide antes de convertirlo.
- **Alternativa descartada:** 20 de escala y 30 de precisión, como proponía la revisión. También evitan el problema, pero rechazarían restos de coma flotante que hoy llegan al servicio, como `1.1102230246251565E-16`. 30 en ambos es una sola cifra, fácil de documentar, y sigue siendo inofensiva.
- Las tres cifras son constantes de `NumerosAcotados`, no parámetros. Una empresa no puede subirlas.

### 2. Barrera en el lector JSON

- `compartido/numeros/DeserializadorDecimalAcotado` envuelve al deserializador estándar, `NumberDeserializers.BigDecimalDeserializer.instance`. Delegar en él mantiene las coerciones de siempre: número, texto, vacío y `null`. Después comprueba el resultado con `NumerosAcotados.admite`.
- `ConfiguracionNumeros` (`@Configuration` en `compartido`) expone un `SimpleModule` con ese deserializador para `BigDecimal.class`. Así cubre los campos directos, las listas, los mapas con valores `BigDecimal` y `convertValue`.
- **Fuera de límite:** lanza `InvalidFormatException` (de tipo `JsonMappingException`) con causa `NumeroFueraDeLimite`. Al ser `JsonMappingException`, Jackson le agrega la ruta del campo mientras sube, por ejemplo `lineas[0].precio`. El mensaje no incluye el valor.
- **Por qué en el lector:** el texto `1E+999999999` se convierte en `BigDecimal` en tiempo constante (escala −999999999, valor sin escalar 1). El costo aparece después, al calcular. Rechazarlo al leer cierra todas las rutas sin depender de que cada servicio valide.
- **Alternativas descartadas:**
  - Validar en cada servicio, como facturación: son decenas de puntos, y una ruta nueva vuelve a abrir el problema.
  - Una anotación de Bean Validation (`@Digits`) en cada campo: el mismo problema, y además obliga a tocar unos 60 DTO.
  - Un `RequestBodyAdvice` que recorra el objeto ya leído: pierde la ruta del campo y necesita reflexión.
  - `StreamReadConstraints`: no tiene límite de exponente.
- **Lecturas internas:** el `ObjectMapper` es el de toda la aplicación, así que el límite también rige al leer JSON interno. Eso incluye los resultados guardados de los simuladores, los catálogos de pasarelas y proveedores de facturación, y las credenciales. Todos esos valores salen de cálculos o columnas acotados, muy por debajo de 30 dígitos. Los mappers creados con `new ObjectMapper()` no tienen el módulo y no leen montos.

### 3. Respuesta 400 `VALIDACION`

- `ManejadorErrores.malformado` busca en la cadena de causas un `NumeroFueraDeLimite`. Si lo encuentra, responde 400 `VALIDACION` con `errores: [{campo, mensaje}]`. El mensaje es fijo: "El número excede el límite de 30 dígitos o 30 decimales". El campo se resuelve con el método `campo(e)` que ya existe. Si no se conoce, usa `cuerpo`.
- Responde `VALIDACION` y no `SOLICITUD_INVALIDA` porque el JSON está bien formado y el valor es un número válido que no cumple una regla. Es además lo que ya devuelve la emisión manual de comprobantes (`EmisionManualTest.validaciones`), que no cambia.
- En `convertValue`, como en los simuladores, el error llega como `IllegalArgumentException` y cada servicio lo traduce como hoy (`ErrorNegocio.validacion("simulacion", ...)`).

### 4. Parámetros de la URL

- `ConfiguracionNumeros` también implementa `WebMvcConfigurer.addFormatters` y registra un `Converter<String, BigDecimal>` que usa `NumerosAcotados.leer`. Un conversor para el par exacto `String → BigDecimal` tiene prioridad sobre el genérico `String → Number` de Spring.
- Si falla, Spring lanza `MethodArgumentTypeMismatchException` con la causa `NumeroFueraDeLimite`, y el manejador responde `VALIDACION` con el nombre del parámetro.
- Hoy ninguna ruta lo usa, así que la prueba convierte con el `mvcConversionService` de la aplicación.

### 5. Textos convertidos a número

- `NumerosAcotados.leer(String)` mide el texto, lo convierte y comprueba el límite. Si algo falla, lanza `NumeroFueraDeLimite`, que extiende `NumberFormatException`. Así los `catch (NumberFormatException ...)` que ya existen lo atrapan sin cambios. Se usa en:
  - `TiposDato.validar`, en los dos `new BigDecimal`. Responde el error de validación de siempre en `valor`.
  - `Parametros.decimal`, en lugar de `BigDecimal::new`. Un valor guardado antes que exceda el límite falla rápido, en vez de dejar lento cada cálculo. No se espera que exista ninguno, así que no hay migración.
  - `MovimientosServicio`, en la cantidad y el costo del CSV. El error de línea nombra el campo que falló, `cantidad` o `costo`. Hoy siempre dice `cantidad`.
  - `Valores.convertir`, en `ENTERO`, `DECIMAL` y `DINERO`. Su `catch` ya traduce el error a `IllegalArgumentException`, que el servicio de reportes reporta como error del filtro.

## Risks / Trade-offs

- **Un cliente legítimo envía más de 30 decimales** (por ejemplo, restos de coma flotante menores que 10⁻¹³) → recibe 400 en vez de que el servicio redondee. Es aceptable: la mayoría de los servicios ya rechazan más de 2 a 6 decimales.
- **JSON interno con números fuera de límite** → la lectura falla. No hay fuentes conocidas. Las pruebas de simuladores, respaldos, pagos y facturación cubren esas lecturas, y `mvn -o verify` lo confirma.
- **Valores entre 10¹⁶ y 10³⁰** siguen llegando a los servicios que no tienen máximo, y terminan en 409 por desborde de la columna. No es un problema de rendimiento. Queda como mejora aparte poner máximos de negocio por campo, como en facturación.
- **Un mapper creado a mano** (`new ObjectMapper()`) que en el futuro lea cuerpos de clientes no tendría el límite. Hoy no hay ninguno. El Javadoc de `NumerosAcotados` lo advierte.
