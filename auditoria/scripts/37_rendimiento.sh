#!/usr/bin/env bash
# 37_rendimiento.sh — Mide arranque en frío y en caliente, fluidez (frames lentos) y memoria.
# Uso: bash auditoria/scripts/37_rendimiento.sh [n_arranques]
#   Para medir la fluidez de una pantalla concreta, déjala abierta antes; el script hace scroll en ella.
. "$(dirname "$0")/comun.sh"
requiere_config
seleccionar_dispositivo
S="$(sesion_actual)"; OUT="$S/rendimiento"; mkdir -p "$OUT"
N="${1:-$ARRANQUES_EN_FRIO}"
ACT="$(detectar_actividad_principal)"; [ -n "$ACT" ] || morir "No encuentro la actividad principal."
R="$OUT/rendimiento.txt"
marca_logcat "PRUEBA rendimiento"

estad() { awk '{s+=$1; if(min==""||$1<min)min=$1; if($1>max)max=$1} END {if(NR) printf "min %d ms | media %d ms | máx %d ms (n=%d)", min, s/NR, max, NR}'; }

info "Arranque en frío x$N..."
FRIO=""
for _ in $(seq 1 "$N"); do
  t="$(sh_ am start -S -W -n "$ACT" | awk -F': ' '/TotalTime/ {print $2}')"
  [ -n "$t" ] && FRIO="$FRIO$t"$'\n'
  sleep 3
done
info "Arranque en caliente x$N..."
CAL=""
for _ in $(seq 1 "$N"); do
  adb shell input keyevent KEYCODE_HOME; sleep 2
  t="$(sh_ am start -W -n "$ACT" | awk -F': ' '/TotalTime/ {print $2}')"
  [ -n "$t" ] && CAL="$CAL$t"$'\n'
  sleep 2
done

info "Midiendo fluidez con scroll..."
adb shell dumpsys gfxinfo "$APP_ID" reset >/dev/null
TAM="$(sh_ wm size | awk '{print $NF}' | tail -n 1)"; W="${TAM%x*}"; H="${TAM#*x}"
for _ in 1 2 3 4 5 6; do
  adb shell input swipe $((W/2)) $((H*75/100)) $((W/2)) $((H*25/100)) 250; sleep 1
done
for _ in 1 2 3; do
  adb shell input swipe $((W/2)) $((H*25/100)) $((W/2)) $((H*75/100)) 250; sleep 1
done
sh_ dumpsys gfxinfo "$APP_ID" > "$OUT/gfxinfo.txt"
sh_ dumpsys meminfo "$APP_ID" > "$OUT/meminfo.txt"

{
  echo "RENDIMIENTO — $(date)  dispositivo: $DEVICE_SERIAL  ($(sh_ getprop ro.product.model), Android $(sh_ getprop ro.build.version.release))"
  echo
  echo "Arranque en frío:     $(printf '%s' "$FRIO" | grep . | estad)"
  echo "Arranque en caliente: $(printf '%s' "$CAL" | grep . | estad)"
  echo "  Referencia (Android vitals): se considera excesivo un arranque en frío >= 5 s,"
  echo "  templado >= 2 s o en caliente >= 1,5 s (aquí 'caliente' = volver desde Inicio)."
  echo
  echo "Fluidez (scroll en la pantalla actual):"
  grep -E 'Total frames rendered|Janky frames|50th percentile|90th percentile|95th percentile|99th percentile|Number Slow' "$OUT/gfxinfo.txt" | sed 's/^/  /' | head -n 12
  echo
  echo "Memoria:"
  grep -E 'TOTAL PSS|TOTAL RSS|TOTAL:|Java Heap|Native Heap' "$OUT/meminfo.txt" | sed 's/^/  /' | head -n 6
} | tee "$R"
ok "Detalle en $OUT"
