# Web pública y registro

Prototipo navegable: abrir [index.html](index.html) en el navegador. El botón "Prototipo" no es parte del producto: elige qué pasa al crear la tienda, llena un ejemplo y cambia la hora. Los datos son inventados y nada se guarda.

## Idea

Hay un local cerrado en la calle y es el de la persona que visita la página. Al escribir el nombre de su tienda, el letrero se pinta y la persiana sube. El mismo local la acompaña en el registro: el rubro llena los estantes, el RUC aparece en la fachada y la contraseña le pone candado. Cuando la empresa está lista, la persiana se abre.

La portada no muestra funciones en una lista. Cuenta un día: a las 7:30 se abre la caja, a las 12:40 se vende, a las 5:15 se ve qué falta y a las 8:50 se cierra. El cielo cambia con cada hora, igual que dentro del sistema.

## Pantallas

| Pantalla | Qué hay |
|---|---|
| Portada | El local, el nombre y el botón para crear la tienda |
| Un día | Cuatro momentos con un pedazo real de cada pantalla |
| Planes | Tres edificios. Cada ventana es una parte del sistema, así que se ve cuánto trae cada uno. Precio por mes o por año |
| Preguntas | Fin de la prueba, RUC, celular y datos |
| Tu tienda | Letrero, RUC, razón social y rubro |
| Tus datos | Nombre, correo, celular opcional, contraseña y verificación de seguridad |
| Preparando | Se puede cerrar la página: el servidor sigue solo. Si tarda más de lo normal, lo dice y pide no crearla otra vez |
| Abierta | Hasta cuándo dura la prueba, por dónde empezar y la entrada |
| No se pudo preparar | El equipo ya fue avisado y no hay que registrarse otra vez |

## Contraste con lo ya decidido

| Decidido antes | En el diseño |
|---|---|
| Toda empresa nueva empieza con la prueba de 30 días | Los tres planes se muestran, pero solo la prueba tiene botón. Los otros se eligen al terminarla |
| Planes: Básico S/ 49.90 al mes o S/ 499 al año, Profesional S/ 99.90 o S/ 999 | Son los del sistema, con sus límites. El ahorro del año se calcula |
| La referencia de planes propone un plan señuelo | No se usa, ni se empuja a uno en particular |
| Los precios de los planes incluyen IGV | Cada tarjeta de pago lo dice, al mes y al año |
| La prueba no tiene días de gracia, y vencida permite consultar y descargar | Lo dice la primera pregunta, sin esconderlo |
| El RUC tiene 11 números y empieza en 10 o 20 | Se revisa antes de seguir |
| Un correo con cuenta exige la contraseña de esa cuenta | El campo lo avisa desde el inicio |
| El registro pide una verificación de seguridad y tiene un máximo por día | Casilla antes de crear, y un aviso para volver mañana que no dice cuál límite se alcanzó |
| El servidor solo dice en proceso, lista o fallida | No hay porcentaje inventado |
| En la prueba se ve la marca ServiApp Plus | El nombre y el logo propios aparecen como parte de los planes pagados |

## Reglas

- No se inventan clientes, opiniones ni cifras de uso.
- La contraseña vive solo mientras la página está abierta.
- Si se bloquea la cuenta, no responde la verificación, hay muchos intentos o no hay internet, el formulario lo explica y conserva lo escrito.
- Al entrar desde "Abierta" se usa lo que la persona acaba de escribir para iniciar sesión.
- Sin animación, si la persona pidió menos movimiento.

## Falta en el backend

- **Nombre del letrero:** el registro no tiene dónde guardarlo, solo la razón social. Hoy se perdería. Convendría guardarlo como nombre comercial, que se vería al pagar un plan.
- **Planes en la web:** ninguna ruta pública entrega planes y precios. Los de esta página están escritos en el prototipo.
- **Avisar cuando se resuelve una falla:** nadie le escribe a la persona cuando su empresa por fin queda lista.
- **Verificar el correo:** el registro no lo comprueba. Alguien puede equivocarse al escribirlo y no poder recuperar su contraseña después.

## Por definir

- **Términos y privacidad:** hay que escribirlos con ayuda legal. Incluye dejar constancia de que la persona los aceptó.
- **Contacto:** el WhatsApp o correo de ventas para la página.
- **Más de 3 personas en la prueba:** la prueba trae todo el Profesional, pero con 3 lugares. Quien quiera probar turnos y planilla con su equipo se queda corto.
