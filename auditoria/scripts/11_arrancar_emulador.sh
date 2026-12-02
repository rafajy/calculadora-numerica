#!/usr/bin/env bash
# 11_arrancar_emulador.sh — Arranca el emulador, espera a que termine de iniciar y lo
# deja preparado para pruebas (sin animaciones, pantalla siempre encendida).
# Uso: bash auditoria/scripts/11_arrancar_emulador.sh [nombre_avd] [--limpio] [--sin-ventana]
#   --limpio      borra los datos del emulador (como un móvil recién comprado)
#   --sin-ventana no muestra la ventana (más rápido; Claude ve la pantalla por capturas)
. "$(dirname "$0")/comun.sh"

NOMBRE="$AVD_NAME"; EXTRA=()
for a in "$@"; do
  case "$a" in
    --limpio) EXTRA+=(-wipe-data) ;;
    --sin-ventana) EXTRA+=(-no-window) ;;
    -*) morir "Opción desconocida: $a" ;;
    *) NOMBRE="$a" ;;
  esac
done

command -v emulator >/dev/null 2>&1 || morir "No encuentro 'emulator'. Instala Android Emulator en el SDK Manager."
emulator -list-avds 2>/dev/null | tr -d '\r' | grep -qx "$NOMBRE" \
  || morir "No existe el AVD '$NOMBRE'. Créalo con 10_crear_emulador.sh o elige uno de: $(emulator -list-avds | tr '\n' ' ')"

ANTES="$(listar_dispositivos_listos | grep '^emulator-' || true)"
mkdir -p "$EVID_ROOT"
LOG="$EVID_ROOT/emulador_$NOMBRE.log"
info "Arrancando '$NOMBRE'... (log: $LOG)"
nohup emulator -avd "$NOMBRE" -no-boot-anim -no-snapshot-save -netdelay none -netspeed full "${EXTRA[@]}" > "$LOG" 2>&1 &

# Esperar a que aparezca un emulador nuevo
SERIAL=""; t=0
while [ -z "$SERIAL" ] && [ $t -lt 180 ]; do
  sleep 3; t=$((t+3))
  for s in $(adb devices 2>/dev/null | tr -d '\r' | awk 'NR>1 && $1 ~ /^emulator-/ {print $1}'); do
    printf '%s\n' "$ANTES" | grep -qx "$s" || SERIAL="$s"
  done
done
[ -n "$SERIAL" ] || { tail -n 20 "$LOG" >&2; morir "El emulador no apareció en adb en 3 minutos (¿virtualización desactivada en la BIOS?)."; }
export ANDROID_SERIAL="$SERIAL"
info "Emulador detectado: $SERIAL. Esperando al arranque completo..."

t=0
until [ "$(sh_ getprop sys.boot_completed)" = "1" ]; do
  sleep 3; t=$((t+3)); [ $t -gt 420 ] && morir "El sistema no terminó de arrancar en 7 minutos."
done
sleep 5

# Preparar para pruebas
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell svc power stayon true
adb shell input keyevent 82   # desbloquear (sin PIN en el emulador)
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true

fijar_dispositivo_actual "$SERIAL"
ok "Emulador listo: $SERIAL — Android $(sh_ getprop ro.build.version.release) (API $(sh_ getprop ro.build.version.sdk)), pantalla $(sh_ wm size | awk '{print $NF}')"
