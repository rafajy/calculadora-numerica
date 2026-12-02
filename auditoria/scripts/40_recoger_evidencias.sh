#!/usr/bin/env bash
# 40_recoger_evidencias.sh — Cierra la sesión: guarda información del dispositivo y la app,
# genera un índice de evidencias y (opcional) un bugreport completo y un zip.
# Uso: bash auditoria/scripts/40_recoger_evidencias.sh [--bugreport] [--zip]
. "$(dirname "$0")/comun.sh"
S="$(sesion_actual)"
BUG=0; ZIPEAR=0
for a in "$@"; do case "$a" in --bugreport) BUG=1 ;; --zip) ZIPEAR=1 ;; esac; done

if [ -n "$(listar_dispositivos_listos)" ]; then
  seleccionar_dispositivo
  {
    echo "Dispositivo: $DEVICE_SERIAL — $(sh_ getprop ro.product.manufacturer) $(sh_ getprop ro.product.model), Android $(sh_ getprop ro.build.version.release) (API $(sh_ getprop ro.build.version.sdk))"
    echo "Pantalla: $(sh_ wm size | awk '{print $NF}') @ $(sh_ wm density | awk '{print $NF}') dpi"
    [ -n "$APP_ID" ] && sh_ dumpsys package "$APP_ID" | grep -E 'versionName|versionCode|targetSdk|firstInstallTime|lastUpdateTime' | sed 's/^ */App: /'
  } > "$S/entorno.txt"
  adb logcat -b crash -d > "$S/logs/buffer_crash_final.txt" 2>/dev/null || true
  if [ "$BUG" = "1" ]; then
    info "Generando bugreport (tarda 1-3 minutos)..."
    adb bugreport "$S/logs/bugreport.zip" >/dev/null 2>&1 && ok "bugreport guardado"
  fi
fi

IDX="$S/INDICE.md"
{
  echo "# Evidencias de la sesión $(basename "$S")"; echo
  [ -f "$S/entorno.txt" ] && { echo '```'; cat "$S/entorno.txt"; echo '```'; echo; }
  for sub in estatico capturas ui logs ciclo_vida permisos monkey rendimiento tests maestro; do
    n="$(find "$S/$sub" -type f 2>/dev/null | wc -l | tr -d ' ')"
    [ "$n" -gt 0 ] || continue
    echo "## $sub ($n ficheros)"
    find "$S/$sub" -maxdepth 1 -type f 2>/dev/null | sort | sed "s#$S/#- #" | head -n 200
    echo
  done
  for f in ciclo_vida/resultados.txt logs/resumen_errores.txt rendimiento/rendimiento.txt tests/resumen_tests.txt estatico/hallazgos_estaticos.txt; do
    [ -f "$S/$f" ] && { echo "## Resumen: $f"; echo '```'; head -n 40 "$S/$f"; echo '```'; echo; }
  done
} > "$IDX"
ok "Índice de evidencias: $IDX"

if [ "$ZIPEAR" = "1" ]; then
  cd "$(dirname "$S")" || exit 1
  Z="$(basename "$S").zip"
  if command -v zip >/dev/null 2>&1; then zip -qr "$Z" "$(basename "$S")"
  elif command -v python3 >/dev/null 2>&1; then python3 -m zipfile -c "$Z" "$(basename "$S")"
  else Z="$(basename "$S").tar.gz"; tar -czf "$Z" "$(basename "$S")"; fi
  ok "Evidencias comprimidas: $(dirname "$S")/$Z"
fi
