#!/usr/bin/env bash
# 21_restaurar_dispositivo.sh — Devuelve el dispositivo a sus ajustes originales
# (animaciones, rotación, tamaño de letra, modo oscuro, red, pantalla).
# Uso: bash auditoria/scripts/21_restaurar_dispositivo.sh
. "$(dirname "$0")/comun.sh"
seleccionar_dispositivo

ORIG="$EVID_ROOT/.ajustes_originales_$DEVICE_SERIAL.txt"
adb shell dumpsys deviceidle unforce >/dev/null 2>&1 || true
adb shell am set-inactive "$APP_ID" false >/dev/null 2>&1 || true

if [ -f "$ORIG" ]; then
  adb shell cmd connectivity airplane-mode disable >/dev/null 2>&1 || true   # las pruebas de red pueden haberlo activado
  while read -r ambito clave valor; do
    [ -z "$ambito" ] && continue
    case "$ambito" in
      uimode)
        [ -n "$valor" ] && adb shell cmd uimode night "$valor" >/dev/null 2>&1 ;;
      red)
        if [ "$clave" = "wifi" ]; then
          if [ "$valor" = "0" ]; then adb shell svc wifi disable; else adb shell svc wifi enable; fi
        else
          if [ "$valor" = "0" ]; then adb shell svc data disable; else adb shell svc data enable; fi
        fi >/dev/null 2>&1 ;;
      *)
        if [ -z "$valor" ] || [ "$valor" = "null" ]; then
          adb shell settings delete "$ambito" "$clave" >/dev/null 2>&1
        else
          adb shell settings put "$ambito" "$clave" "$valor"
        fi ;;
    esac
    echo "   $ambito/$clave -> ${valor:-borrado}"
  done < "$ORIG"
  rm -f "$ORIG"
  ok "Ajustes originales restaurados"
elif ! es_emulador; then
  info "No hay ajustes guardados para $DEVICE_SERIAL: no se ha cambiado nada que restaurar."
else
  info "Emulador sin ajustes guardados: restauro valores estándar."
  adb shell cmd connectivity airplane-mode disable >/dev/null 2>&1 || true
  adb shell svc wifi enable >/dev/null 2>&1 || true
  adb shell svc data enable >/dev/null 2>&1 || true
  adb shell settings put system font_scale 1.0
  adb shell settings put system accelerometer_rotation 1
  adb shell cmd uimode night no >/dev/null 2>&1 || true
fi
ok "Dispositivo $DEVICE_SERIAL restaurado"
