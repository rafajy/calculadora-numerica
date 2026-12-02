#!/usr/bin/env bash
# 30_instalar_lanzar.sh — Instala el APK en el dispositivo actual y lo abre midiendo el arranque.
# Uso: bash auditoria/scripts/30_instalar_lanzar.sh [--limpio] [--conceder-permisos] [--no-instalar] [ruta.apk]
#   --limpio             borra los datos de la app antes de abrirla (primer uso)
#   --conceder-permisos  concede todos los permisos en tiempo de ejecución al instalar
#   --no-instalar        solo abre la app ya instalada
. "$(dirname "$0")/comun.sh"
requiere_config
seleccionar_dispositivo

LIMPIO=0; GRANT=""; INSTALAR=1; APK=""
for a in "$@"; do
  case "$a" in
    --limpio) LIMPIO=1 ;;
    --conceder-permisos) GRANT="-g" ;;
    --no-instalar) INSTALAR=0 ;;
    -*) morir "Opción desconocida: $a" ;;
    *) APK="$a" ;;
  esac
done
S="$(sesion_actual)"

if [ "$INSTALAR" = "1" ]; then
  [ -z "$APK" ] && APK="$(localizar_apk)"
  [ -n "$APK" ] && [ -f "$APK" ] || morir "No encuentro el APK. Compila con ./gradlew assemble$GRADLE_VARIANT o pásalo como argumento."
  info "Instalando $(basename "$APK") en $DEVICE_SERIAL..."
  # shellcheck disable=SC2086
  RES="$(adb install -r -t $GRANT "$APK" 2>&1 | tr -d '\r')"
  echo "$RES" | tail -n 3
  if ! echo "$RES" | grep -q "Success"; then
    if echo "$RES" | grep -q "INSTALL_FAILED_UPDATE_INCOMPATIBLE\|signatures do not match"; then
      morir "Ya hay una versión de la app firmada con otro certificado. Desinstalarla BORRA sus datos: hazlo tú si estás de acuerdo (adb uninstall $APP_ID) y repite."
    fi
    echo "$RES" | grep -q "INSTALL_FAILED_USER_RESTRICTED" && morir "El móvil bloquea instalaciones por USB (en Xiaomi: activa 'Instalar vía USB')."
    echo "$RES" | grep -q "INSTALL_FAILED_NO_MATCHING_ABIS" && morir "El APK no incluye librerías nativas para la arquitectura de este dispositivo."
    echo "$RES" | grep -q "INSTALL_FAILED_OLDER_SDK" && morir "El dispositivo tiene una versión de Android inferior a minSdk."
    morir "La instalación falló (ver mensaje)."
  fi
  ok "Instalado"
fi

if [ "$LIMPIO" = "1" ]; then
  adb shell pm clear "$APP_ID" >/dev/null && ok "Datos de la app borrados (estado de primer uso)"
fi

ACT="$(detectar_actividad_principal)"
[ -n "$ACT" ] || morir "No encuentro la actividad de inicio de $APP_ID. Defínela en MAIN_ACTIVITY."
info "Actividad principal: $ACT"

CRASH_ANTES="$(contar_crashes)"
marca_logcat "ARRANQUE $APP_ID"
adb shell am force-stop "$APP_ID"
SALIDA="$(sh_ am start -W -n "$ACT")"
echo "$SALIDA" > "$S/rendimiento/primer_arranque.txt"
TT="$(echo "$SALIDA" | awk -F': ' '/TotalTime/ {print $2}')"
sleep 4

if app_viva; then
  ok "La app está en marcha (PID $(pid_app)). Arranque en frío: ${TT:-?} ms"
else
  error "La app NO está en marcha tras abrirla."
fi
if [ "$(contar_crashes)" -gt "$CRASH_ANTES" ]; then
  error "Se ha registrado un CIERRE INESPERADO al arrancar:"
  adb logcat -b crash -d | tr -d '\r' | tail -n 40 | tee "$S/logs/crash_arranque.txt"
fi
bash "$(dirname "$0")/31_capturar_estado.sh" arranque >/dev/null && ok "Captura inicial guardada"
