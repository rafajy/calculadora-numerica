#!/usr/bin/env bash
# 34_ciclo_vida.sh — Pruebas de "vida real" que rompen muchas apps:
#   rotacion   girar la pantalla y volver
#   fondo      salir a la pantalla de inicio y volver
#   muerte     el sistema mata el proceso en segundo plano y el usuario vuelve (restauración de estado)
#   oscuro     cambiar a modo oscuro y volver
#   fuente     letra grande (130 % y 200 %) para detectar textos cortados
#   red        quitar la conexión y recuperarla
#   pantalla   apagar y encender la pantalla (solo emulador o móvil sin bloqueo)
#   doze       modo de ahorro profundo (Doze) y App Standby
#   todas      todas las anteriores (pantalla solo en emulador)
# Uso: bash auditoria/scripts/34_ciclo_vida.sh [prueba ...]
# Deja la app en la pantalla que quieras probar ANTES de ejecutarlo: las pruebas parten de ahí.
. "$(dirname "$0")/comun.sh"
requiere_config
seleccionar_dispositivo
S="$(sesion_actual)"; OUT="$S/ciclo_vida"; mkdir -p "$OUT"
RES="$OUT/resultados.txt"
[ -f "$RES" ] || printf '%-10s | %-10s | %-14s | %s\n' "PRUEBA" "APP VIVA" "CRASH NUEVO" "CAPTURAS" > "$RES"
CAP="$(dirname "$0")/31_capturar_estado.sh"

capturar() { bash "$CAP" "$1" | head -n 1 | sed 's/^Captura: //'; }

registrar() { # prueba crashes_antes capturas...
  local p="$1" c0="$2"; shift 2
  local viva="sí" nuevo="no"
  app_viva || viva="NO"
  [ "$(contar_crashes)" -gt "$c0" ] && nuevo="SÍ"
  printf '%-10s | %-10s | %-14s | %s\n' "$p" "$viva" "$nuevo" "$(for f in "$@"; do basename "$f"; done | tr '\n' ' ')" | tee -a "$RES"
  if [ "$nuevo" = "SÍ" ]; then
    adb logcat -b crash -d | tr -d '\r' | tail -n 40 > "$OUT/crash_$p.txt"
    error "Cierre inesperado durante '$p' -> $OUT/crash_$p.txt"
  fi
  app_viva || lanzar_app 3
}

prueba_rotacion() {
  local c0 a b c; c0="$(contar_crashes)"; marca_logcat "PRUEBA rotacion"
  a="$(capturar rot_0_vertical)"
  adb shell settings put system accelerometer_rotation 0
  adb shell settings put system user_rotation 1; sleep 3; b="$(capturar rot_1_horizontal)"
  adb shell settings put system user_rotation 0; sleep 3; c="$(capturar rot_2_vertical_otra_vez)"
  adb shell settings put system accelerometer_rotation 1
  registrar rotacion "$c0" "$a" "$b" "$c"
}

prueba_fondo() {
  local c0 a b; c0="$(contar_crashes)"; marca_logcat "PRUEBA fondo"
  a="$(capturar fondo_0_antes)"
  adb shell input keyevent KEYCODE_HOME; sleep 8
  lanzar_app 3; b="$(capturar fondo_1_al_volver)"
  registrar fondo "$c0" "$a" "$b"
}

prueba_muerte() {
  local c0 a b p1 p2; c0="$(contar_crashes)"; marca_logcat "PRUEBA muerte_proceso"
  a="$(capturar muerte_0_antes)"; p1="$(pid_app)"
  adb shell input keyevent KEYCODE_HOME; sleep 3
  adb shell am kill "$APP_ID"; sleep 2
  if app_viva; then aviso "El sistema no mató el proceso (puede tener un servicio en primer plano)."; fi
  lanzar_app 4; p2="$(pid_app)"; b="$(capturar muerte_1_restaurada)"
  [ "$p1" != "$p2" ] && info "Proceso recreado ($p1 -> $p2): compara las capturas; la pantalla y los datos escritos deberían conservarse."
  registrar muerte "$c0" "$a" "$b"
}

prueba_oscuro() {
  local c0 a b; c0="$(contar_crashes)"; marca_logcat "PRUEBA modo_oscuro"
  adb shell cmd uimode night yes >/dev/null; sleep 3; a="$(capturar oscuro_1_activado)"
  adb shell cmd uimode night no  >/dev/null; sleep 3; b="$(capturar oscuro_2_desactivado)"
  registrar oscuro "$c0" "$a" "$b"
}

prueba_fuente() {
  local c0 a b; c0="$(contar_crashes)"; marca_logcat "PRUEBA fuente_grande"
  adb shell settings put system font_scale 1.3; sleep 3; a="$(capturar fuente_130)"
  adb shell settings put system font_scale 2.0; sleep 3; b="$(capturar fuente_200)"
  adb shell settings put system font_scale 1.0; sleep 2
  registrar fuente "$c0" "$a" "$b"
}

prueba_red() {
  local c0 a b c wifi datos; c0="$(contar_crashes)"; marca_logcat "PRUEBA sin_red"
  wifi="$(sh_ settings get global wifi_on)"; datos="$(sh_ settings get global mobile_data)"
  adb shell svc wifi disable >/dev/null 2>&1; adb shell svc data disable >/dev/null 2>&1
  sleep 4
  if sh_ ping -c 1 -W 2 8.8.8.8 | grep -q '1 received'; then
    adb shell cmd connectivity airplane-mode enable >/dev/null 2>&1; sleep 4
  fi
  sh_ ping -c 1 -W 2 8.8.8.8 | grep -q '1 received' && aviso "No pude cortar la red desde adb: actívala/desactívala a mano (modo avión) cuando se indique."
  a="$(capturar red_0_sin_conexion)"
  lanzar_app 2; adb shell input keyevent KEYCODE_BACK; sleep 1; lanzar_app 3   # forzar recarga
  b="$(capturar red_1_sin_conexion_recargada)"
  adb shell cmd connectivity airplane-mode disable >/dev/null 2>&1
  [ "$wifi" = "0" ] || adb shell svc wifi enable >/dev/null 2>&1
  [ "$datos" = "0" ] || adb shell svc data enable >/dev/null 2>&1
  sleep 8; c="$(capturar red_2_recuperada)"
  registrar red "$c0" "$a" "$b" "$c"
}

prueba_pantalla() {
  local c0 a; c0="$(contar_crashes)"; marca_logcat "PRUEBA pantalla_apagada"
  adb shell input keyevent KEYCODE_SLEEP; sleep 6
  adb shell input keyevent KEYCODE_WAKEUP; sleep 1
  adb shell wm dismiss-keyguard >/dev/null 2>&1; adb shell input keyevent 82; sleep 2
  a="$(capturar pantalla_1_reencendida)"
  registrar pantalla "$c0" "$a"
}

prueba_doze() {
  local c0 a; c0="$(contar_crashes)"; marca_logcat "PRUEBA doze"
  adb shell input keyevent KEYCODE_HOME
  adb shell dumpsys battery unplug >/dev/null 2>&1
  adb shell dumpsys deviceidle force-idle >/dev/null 2>&1
  adb shell am set-inactive "$APP_ID" true >/dev/null 2>&1
  info "Dispositivo en Doze y app en reposo durante 20 s (las tareas en segundo plano deberían posponerse, no fallar)..."
  sleep 20
  adb shell am set-inactive "$APP_ID" false >/dev/null 2>&1
  adb shell dumpsys deviceidle unforce >/dev/null 2>&1
  adb shell dumpsys battery reset >/dev/null 2>&1
  lanzar_app 4; a="$(capturar doze_1_al_volver)"
  registrar doze "$c0" "$a"
}

PRUEBAS=("$@"); [ ${#PRUEBAS[@]} -eq 0 ] && PRUEBAS=(todas)
if [ "${PRUEBAS[0]}" = "todas" ]; then
  PRUEBAS=(rotacion fondo muerte oscuro fuente red doze)
  es_emulador && PRUEBAS+=(pantalla)
fi
if [ "$MODO_TIEMPOS" = "general" ]; then
  if es_emulador; then MODO_TIEMPOS=emulador; else MODO_TIEMPOS=usb; fi
fi
TOT=0; for p in "${PRUEBAS[@]}"; do TOT=$(( TOT + $(estimar "cv_$p") )); done
info "${#PRUEBAS[@]} pruebas — estimado $(fmt_dur "$TOT") (fin ~$(hora_dentro_de "$TOT"))"
TT="$OUT/tiempos.txt"
[ -f "$TT" ] || printf '  %-10s %12s %12s\n' "PRUEBA" "ESTIMADO" "REAL" > "$TT"

app_viva || lanzar_app 3
for p in "${PRUEBAS[@]}"; do
  case "$p" in
    rotacion|fondo|muerte|oscuro|fuente|red|pantalla|doze)
      e="$(estimar "cv_$p")"
      info "Prueba: $p (estimado $(fmt_dur "$e"))"
      t0="$(ahora_s)"; "prueba_$p"; d=$(( $(ahora_s) - t0 ))
      registrar_tiempo "cv_$p" "$d"
      printf '  %-10s %12s %12s\n' "$p" "$(fmt_dur "$e")" "$(fmt_dur "$d")" >> "$TT"
      info "$p terminada en $(fmt_dur "$d")" ;;
    *) aviso "Prueba desconocida: $p" ;;
  esac
done
echo; ok "Resultados: $RES"
info "Revisa las capturas por pares (antes/después): datos perdidos, textos cortados o pantallas en blanco son fallos aunque la app no se cierre."
