# Design

## Context

- La marca está en la base de cada empresa, para que entre en sus respaldos y en su baja. `GET /api/v1/marca` la entrega solo para la empresa de la sesión.
- Al iniciar sesión y en cada renovación, el sistema entrega la lista de empresas con su razón social y su estado, leídos de la base de control.
- Con un plan de prueba, dentro de la empresa se ve la marca de ServiApp Plus.

## Goals / Non-Goals

**Goals:** reconocer cada empresa a la vista, sin hacer más lento ni más frágil el ingreso.

**Non-Goals:** cambiar dónde se guarda la marca, quién la cambia o cómo se ve dentro de la empresa.

## Decisions

### D1. Se pide aparte, una vez por empresa

- `GET /api/v1/mis-empresas/{empresaId}/marca` → `{nombre, logo}`, donde `logo` es la huella de la imagen o nulo.
- `GET /api/v1/mis-empresas/{empresaId}/marca/logo` → la imagen, con las mismas cabeceras que `/api/v1/marca/logo`.

La página dibuja la lista de inmediato y pide las marcas a la vez, de a cuatro como máximo y hasta 10 segundos cada una. Si la base de una empresa no responde, solo esa se queda con su razón social y se puede elegir igual.

Van fuera de `/api/v1/auth/` porque ahí rige el límite por IP: quien tiene varias empresas, o una oficina con una sola conexión, gastaría el cupo para iniciar sesión.

Descartado:
- **Agregar la marca a la respuesta del ingreso.** Habría que abrir la base de cada empresa en cada ingreso y en cada renovación. Una base lenta demoraría la entrada a todas.
- **Copiar la marca a la base de control.** La lectura sería más rápida, pero la copia quedaría distinta al restaurar un respaldo. No se justifica para una lista de pocas empresas.

### D2. Solo las propias

- Hace falta que la persona pertenezca a la empresa y esté activa en ella, comprobado en cada solicitud y no con lo que dice su token.
- Una empresa ajena, una que no existe, una invitación sin aceptar y una pertenencia desactivada responden el mismo 404.
- Con un acceso de soporte también responde 404: ese acceso sirve para una sola empresa, que ya tiene `/api/v1/marca`.
- La empresa sale de la dirección y no de la sesión. Por eso estas rutas no fijan la empresa de la sesión, y la lectura usa la indicada solo mientras dura.

### D3. Qué nombre se ve

- **Plan pagado:** el nombre comercial o, si falta, la razón social, y el logo si lo hay.
- **Plan de prueba:** la razón social, sin logo. Decir "ServiApp Plus" como dentro de la empresa no serviría para elegir.
- Una empresa en preparación, con su base caída o en mantenimiento responde 409, como en las rutas de los operadores. La página ni siquiera pide la marca de las que no se pueden elegir.

### D4. La lista

- Primero sale la razón social y, al llegar la marca, el nombre y el logo la reemplazan en su mismo lugar. Los botones sirven desde el principio y el orden no cambia. La fila solo crece un poco si suma la razón social a otra nota.
- Un logo ancho o alto entra completo en su cuadro, sin recortarse. Es decorativo: el nombre va siempre escrito.
- Con dos nombres iguales se agrega la razón social debajo.
- Quien tiene una sola empresa entra directo, así que no se pide nada.
- Las marcas quedan en la memoria de la página mientras dura la sesión. Al salir se descartan, junto con las imágenes.

## Risks / Trade-offs

- **[El nombre cambia a la vista un instante después]** → Ocurre solo la primera vez en cada sesión y no bloquea. Esperar las marcas haría depender el ingreso de la base más lenta.
- **[Abre la base de cada empresa de la persona]** → Son una o dos lecturas cortas por empresa y las que ya llegaron no se repiten al renovar. Los accesos que no se usan se cierran solos al minuto.
- **[Una ruta con la empresa en la dirección]** → La pertenencia se comprueba antes de leer nada, con pruebas de cada caso de D2.

## Migration Plan

Sin migración de datos. Se publica primero el backend: la web nueva con el backend anterior sigue mostrando la razón social.

## Open Questions

Ninguna.
