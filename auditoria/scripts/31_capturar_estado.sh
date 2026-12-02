#!/usr/bin/env bash
# 31_capturar_estado.sh — "Los ojos" de Claude: guarda captura de pantalla (PNG), jerarquía
# de vistas (XML), lista de elementos con coordenadas y la actividad visible.
# Uso: bash auditoria/scripts/31_capturar_estado.sh <etiqueta>
#   Imprime la ruta del PNG y la lista de elementos tocables para usar con 32_interactuar.sh
. "$(dirname "$0")/comun.sh"
seleccionar_dispositivo

ETQ="$(printf '%s' "${1:-estado}" | tr ' /' '__' | tr -cd '[:alnum:]_-')"
S="$(sesion_actual)"
N="$(find "$S/capturas" -name '*.png' 2>/dev/null | wc -l | tr -d ' ')"
PRE="$(printf '%03d' $((N+1)))_$ETQ"
PNG="$S/capturas/$PRE.png"; XML="$S/ui/$PRE.xml"; TXT="$S/ui/$PRE.txt"

adb exec-out screencap -p > "$PNG" 2>/dev/null
[ -s "$PNG" ] || { adb shell screencap -p /sdcard/aud_cap.png && adb pull /sdcard/aud_cap.png "$PNG" >/dev/null && adb shell rm -f /sdcard/aud_cap.png; }

{
  echo "Captura: $PNG"
  echo "Pantalla del dispositivo: $(sh_ wm size | awk '{print $NF}') (las coordenadas son en píxeles reales)"
  echo "Actividad visible: $(sh_ dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | head -n 1 | sed 's/^ *//')"
  echo "Ventana con foco: $(sh_ dumpsys window | grep -E 'mCurrentFocus' | head -n 1 | sed 's/^ *//')"
  echo "App viva: $(app_viva && echo "sí (PID $(pid_app))" || echo NO)"
  TECLADO="$(sh_ dumpsys input_method | grep -E 'mInputShown=true' | head -n 1)"
  echo "Teclado en pantalla: $([ -n "$TECLADO" ] && echo visible || echo oculto)"
  echo
  if volcar_ui "$XML"; then
    echo "  n | texto                          | resource-id                         | descripción               | clase          | propiedades        | centro x,y | límites"
    listar_elementos "$XML"
  else
    echo "(No se pudo volcar la jerarquía de vistas: pantalla animándose, vídeo, juego o Flutter/WebView."
    echo " Usa la captura PNG y coordenadas: bash 32_interactuar.sh xy X Y)"
  fi
} > "$TXT"

cat "$TXT"
