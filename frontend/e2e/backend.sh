#!/usr/bin/env bash
# Backend real para las pruebas de navegador: PostgreSQL y la aplicación, con datos que se borran al terminar.
set -euo pipefail
cd "$(dirname "$0")"
JAR=${JAR:-../../backend/app/target/gestion.jar}
[ -f "$JAR" ] || { echo "Falta $JAR: en backend/, mvn -o -DskipTests package" >&2; exit 1; }
PG=${PG_BIN:-$(ls -d /usr/lib/postgresql/*/bin 2>/dev/null | sort -V | tail -1)}
[ -x "$PG/initdb" ] || { echo "No se encontró PostgreSQL: indique su carpeta bin en PG_BIN" >&2; exit 1; }

DATOS=$(mktemp -d)
PG_PUERTO=${PG_PUERTO:-55432}
# PostgreSQL no arranca como root.
como() { if [ "$(id -u)" = 0 ]; then (cd / && runuser -u postgres -- "$@"); else "$@"; fi; }
[ "$(id -u)" = 0 ] && chown postgres "$DATOS"
fin() {
  set +e
  if [ -n "${APP:-}" ]; then kill "$APP" 2>/dev/null; wait "$APP" 2>/dev/null; fi
  como "$PG/pg_ctl" -D "$DATOS/pg" -m immediate stop >/dev/null 2>&1
  rm -rf "$DATOS"
}
trap fin EXIT
trap 'exit 0' INT TERM

como "$PG/initdb" -D "$DATOS/pg" -U postgres -A trust -E UTF8 --locale=C >/dev/null
# Cada empresa abre sus conexiones, y las pruebas crean decenas de empresas.
como "$PG/pg_ctl" -D "$DATOS/pg" -w -l "$DATOS/pg.log" \
  -o "-p $PG_PUERTO -c listen_addresses=127.0.0.1 -c unix_socket_directories='' -c fsync=off -c max_connections=600" start >/dev/null

# Las claves son de mentira y viven lo que dura la prueba.
PUERTO=${PUERTO:-18080} PUERTO_GESTION=${PUERTO_GESTION:-18081} \
BD_URL_PLANTILLA="jdbc:postgresql://127.0.0.1:$PG_PUERTO/{bd}" BD_USUARIO=postgres BD_CLAVE= \
OPERADOR_CORREO=operador@serviapp.test OPERADOR_CLAVE=ClaveDePrueba123 \
SPRING_MAIL_HOST=127.0.0.1 SPRING_MAIL_PORT=${CORREO_PUERTO:-12525} \
NOTIFICACIONES_CORREO_REMITENTE=avisos@serviapp.test INVITACIONES_URL_ACEPTACION=http://localhost/invitacion# CONTRASENA_URL_ENLACE=http://localhost/contrasena# \
FACTURACION_CLAVE_CIFRADO=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY= \
ARCHIVOS_DIR="$DATOS/archivos" APP_AUTH_SOLICITUDESPORMINUTOIP=2000 \
java -jar "$JAR" &
APP=$!
wait "$APP"
