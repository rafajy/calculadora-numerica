#!/usr/bin/env bash
# 33_logcat.sh — Graba el registro del sistema durante la auditoría y resume los errores.
# Uso:
#   33_logcat.sh iniciar    vacía el registro y empieza a grabar en segundo plano
#   33_logcat.sh parar      deja de grabar y genera logs/resumen_errores.txt
#   33_logcat.sh errores    muestra ahora los cierres inesperados (buffer crash) y ANR
. "$(dirname "$0")/comun.sh"
requiere_config
seleccionar_dispositivo
S="$(sesion_actual)"; L="$S/logs"; mkdir -p "$L"
PIDF="$S/.logcat_pid"

resumir() {
  local f="$1" r="$L/resumen_errores.txt"
  {
    echo "RESUMEN DE ERRORES — $(date)"; echo "Fichero: $f"; echo
    echo "Cierres inesperados (FATAL EXCEPTION): $(grep -c 'FATAL EXCEPTION' "$f" || true)"
    echo "ANR (app no responde):                 $(grep -c "ANR in $APP_ID" "$f" || true)"
    echo "Errores nativos (signal / tombstone):  $(grep -cE 'Fatal signal|tombstone' "$f" || true)"
    echo "Violaciones StrictMode:                $(grep -c 'StrictMode' "$f" || true)"
    echo "Fugas detectadas (LeakCanary):         $(grep -c 'LeakCanary' "$f" || true)"
    echo "Frames saltados (Choreographer):       $(grep -c 'Skipped [0-9]* frames' "$f" || true)"
    echo
    echo "=== Detalle de cierres inesperados ==="; grep -A 25 'FATAL EXCEPTION' "$f" || true
    echo; echo "=== ANR ==="; grep -A 15 "ANR in $APP_ID" "$f" || true
    echo; echo "=== Errores (nivel E) de la app, agrupados ==="
    PIDS="$(grep -oE "Start proc [0-9]+:$APP_ID" "$f" | awk '{print $3}' | cut -d: -f1 | sort -u | tr '\n' '|')"
    [ -f "$S/.pids_app" ] && PIDS="$PIDS$(tr -d '\n' < "$S/.pids_app")"
    PIDS="${PIDS%|}"
    if [ -n "$PIDS" ]; then
      grep -E "^[0-9-]+ [0-9:.]+ +($PIDS) +[0-9]+ E " "$f" | sed -E 's/^[0-9-]+ [0-9:.]+ +[0-9]+ +[0-9]+ //' | sort | uniq -c | sort -rn | head -n 40
    else
      grep -E " E [^:]*: " "$f" | grep -i "$APP_ID" | head -n 40
    fi
    echo; echo "=== Marcas de la auditoría (para situar cada error) ==="; grep 'AUDITORIA' "$f" | tail -n 60 || true
  } > "$r"
  cat "$r" | head -n 12
  ok "Resumen: $r"
}

case "${1:-}" in
  iniciar)
    if [ -f "$PIDF" ] && kill -0 "$(cat "$PIDF")" 2>/dev/null; then aviso "Ya se está grabando (PID $(cat "$PIDF"))"; exit 0; fi
    adb logcat -c 2>/dev/null; adb logcat -b crash -c 2>/dev/null || true
    F="$L/logcat_$(marca_tiempo).txt"
    nohup adb logcat -v threadtime > "$F" 2>/dev/null &
    echo $! > "$PIDF"; echo "$F" > "$S/.logcat_fichero"
    P="$(pid_app)"; [ -n "$P" ] && printf '%s|' "$P" > "$S/.pids_app"
    marca_logcat "INICIO GRABACION"
    ok "Grabando logcat en $F" ;;
  parar)
    [ -f "$PIDF" ] || morir "No hay grabación activa."
    marca_logcat "FIN GRABACION"; sleep 1
    kill "$(cat "$PIDF")" 2>/dev/null || true; rm -f "$PIDF"
    F="$(cat "$S/.logcat_fichero")"
    adb logcat -b crash -d > "$L/buffer_crash.txt" 2>/dev/null || true
    ok "Grabación detenida: $F ($(du -h "$F" | cut -f1))"
    resumir "$F" ;;
  errores)
    echo "=== Buffer de cierres inesperados ==="; adb logcat -b crash -d | tr -d '\r' | tail -n 60
    echo; echo "=== ANR recientes ==="; adb logcat -d | tr -d '\r' | grep -A 10 "ANR in $APP_ID" | tail -n 30 ;;
  *) sed -n '2,7p' "$0"; exit 1 ;;
esac
