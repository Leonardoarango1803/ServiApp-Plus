# Tasks

## 1. Límite común en `compartido`

- [x] 1.1 Crear el paquete `pe.gestion.compartido.numeros` con:
  - `NumerosAcotados`: las constantes `MAXIMA_PRECISION = 30`, `MAXIMA_ESCALA = 30` y `MAXIMO_TEXTO = 100`, y los métodos `admite(BigDecimal)` y `leer(String)`;
  - `NumeroFueraDeLimite extends NumberFormatException`, con un mensaje fijo que no incluye el valor.
- [x] 1.2 Crear `DeserializadorDecimalAcotado`, que delega en `NumberDeserializers.BigDecimalDeserializer.instance` y, si el valor no cabe, lanza `InvalidFormatException` con causa `NumeroFueraDeLimite`.
- [x] 1.3 Crear `ConfiguracionNumeros` (`@Configuration`, `WebMvcConfigurer`) con:
  - el bean `SimpleModule` que registra el deserializador para `BigDecimal`;
  - `addFormatters`, que registra el `Converter<String, BigDecimal>` con `NumerosAcotados.leer`.
- [x] 1.4 En `ManejadorErrores.malformado`, si la cadena de causas tiene un `NumeroFueraDeLimite`, responder 400 `VALIDACION` con `errores: [{campo, mensaje}]`, usando `campo(e)` o `cuerpo` si no se conoce.
- [x] 1.5 Prueba unitaria `NumerosAcotadosTest` (en `app/src/test/java/pe/gestion/compartido/numeros`), con estos casos:
  - los bordes 30/31 de precisión y de escala positiva y negativa;
  - 100/101 caracteres;
  - `1E+999999999` y `1E-999999999`, que se rechazan en menos de 100 ms;
  - `1E+3`, `12.50` y `0`, que se aceptan;
  - el texto de `NumeroFueraDeLimite`, sin el valor recibido.

## 2. Textos convertidos a número

- [x] 2.1 `TiposDato.validar`: usar `NumerosAcotados.leer` en los dos `new BigDecimal(valor.trim())`.
- [x] 2.2 `Parametros.decimal`: leer con `NumerosAcotados::leer` en lugar de `BigDecimal::new`.
- [x] 2.3 `MovimientosServicio` (CSV de ingreso masivo): leer la cantidad y el costo con `NumerosAcotados.leer`, y nombrar en el error de línea el campo que falló (`cantidad` o `costo`).
- [x] 2.4 `reportes/consulta/Valores.convertir`: usar `NumerosAcotados.leer` en `ENTERO`, `DECIMAL` y `DINERO`.

## 3. Pruebas de regresión por módulo

- [x] 3.1 Prueba de integración `NumerosEnormesTest` (en `app/src/test/java/pe/gestion/compartido/numeros`), que envía el número crudo con `RawValue`. Una ruta por módulo afectado, cada una comprobando 400 `VALIDACION`, el `errores[0].campo` esperado y una respuesta en menos de un segundo:
  - plataforma: crear un plan, con el token de operador;
  - caja: un movimiento de caja;
  - catálogo: el precio propio de un producto;
  - compras: una línea de compra;
  - finanzas: un gasto o un pago;
  - inventario: una línea de un ingreso;
  - pagos: un reembolso;
  - personal: una remuneración;
  - precios: una promoción o un cupón;
  - simuladores: una simulación de precio;
  - tienda web: una zona de envío;
  - ventas: el precio de una línea de venta, también con `1E-999999999` y con el número como texto.
  
  Facturación ya tiene su caso en `EmisionManualTest.validaciones`, que debe seguir pasando sin cambios. Cada caso nombra su controlador en la prueba: finanzas usa un gasto fijo y precios un cupón.
- [x] 3.2 En la misma clase, probar los textos convertidos a número:
  - un parámetro `DECIMAL` con `1E-999999999` responde 400 `VALIDACION` en `valor`;
  - un CSV de ingreso masivo con `1E+999999999` en la cantidad y `1E-999999999` en el costo devuelve el error de cada línea;
  - un filtro `MAYOR` de reportes con `"1E+999999999"` responde 400 `VALIDACION`.
- [x] 3.3 Probar el parámetro de URL: `mvcConversionService.convert("1E+999999999", BigDecimal.class)` lanza `ConversionFailedException` con causa `NumeroFueraDeLimite`, y `"12.50"` convierte bien.

## 4. Cierre

- [x] 4.1 Si el README lista las validaciones comunes de la API, agregar el límite de los números.
- [x] 4.2 Correr `mvn -o verify` desde `backend/`, sin otra ejecución de Maven en paralelo sobre el mismo árbol, y confirmar que pasa completo, incluidas `EmisionManualTest` y las pruebas de simuladores, respaldos y pagos.
- [x] 4.3 Validar el cambio con `openspec validate acotar-numeros-en-solicitudes --strict`.
