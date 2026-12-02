#!/usr/bin/env bash
# 36_monkey.sh — Prueba de estrés: miles de toques, gestos y teclas aleatorios dentro de la app.
# Encuentra cierres inesperados y bloqueos (ANR) que nadie probaría a mano.
# Uso: bash auditoria/scripts/36_monkey.sh [eventos] [semilla] [--si]
#   La misma semilla repite exactamente la misma secuencia (sirve para reproducir un fallo).
#   En un móvil físico pide confirmación salvo que se pase --si.
. "$(dirname "$0")/comun.sh"
requiere_config
seleccionar_dispositivo
S="$(sesion_actual)"; OUT="$S/monkey"; mkdir -p "$OUT"

EVENTOS="$MONKEY_EVENTS"; SEMILLA="$MONKEY_SEED"; CONFIRMADO=0; pos=0
for a in "$@"; do
  case "$a" in
    --si) CONFIRMADO=1 ;;
    *) pos=$((pos+1)); [ $pos -eq 1 ] && EVENTOS="$a"; [ $pos -eq 2 ] && SEMILLA="$a" ;;
  esac
done

if ! es_emulador && [ "$CONFIRMADO" = "0" ]; then
  aviso "Estás en un MÓVIL FÍSICO. El monkey toca al azar dentro de la app: puede enviar formularios,"
  aviso "publicar contenido o borrar datos de la cuenta con la que esté iniciada la sesión."
  aviso "Úsalo solo con una cuenta de pruebas. Para continuar repite el comando con --si"
  exit 2
fi

LOGF="$OUT/monkey_${SEMILLA}_${EVENTOS}.txt"
c0="$(contar_crashes)"
marca_logcat "PRUEBA monkey semilla=$SEMILLA eventos=$EVENTOS"
lanzar_app 3
info "Lanzando $EVENTOS eventos (semilla $SEMILLA, pausa ${MONKEY_THROTTLE_MS} ms). Duración aprox.: $((EVENTOS*MONKEY_THROTTLE_MS/60000 + 1)) min"
adb shell monkey -p "$APP_ID" -s "$SEMILLA" --throttle "$MONKEY_THROTTLE_MS" \
  --pct-syskeys 0 --pct-anyevent 0 --monitor-native-crashes -v -v "$EVENTOS" 2>&1 | tr -d '\r' > "$LOGF"

# Restaurar orientación por si el monkey la cambió
adb shell settings put system accelerometer_rotation 1 >/dev/null 2>&1
adb shell settings put system user_rotation 0 >/dev/null 2>&1

if grep -q "// CRASH" "$LOGF"; then
  error "CIERRE INESPERADO detectado por monkey:"; grep -A 25 "// CRASH" "$LOGF" | head -n 40
elif grep -q "NOT RESPONDING" "$LOGF"; then
  error "ANR (la app dejó de responder):"; grep -A 15 "NOT RESPONDING" "$LOGF" | head -n 30
elif grep -q "Monkey finished" "$LOGF"; then
  ok "Monkey terminó los $EVENTOS eventos sin cierres ni bloqueos."
else
  aviso "Monkey se interrumpió (ver $LOGF)"
fi
[ "$(contar_crashes)" -gt "$c0" ] && adb logcat -b crash -d | tr -d '\r' | tail -n 60 > "$OUT/crash_monkey_$SEMILLA.txt"
EV_HECHOS="$(grep -c ':Sending' "$LOGF" || true)"
info "Eventos enviados: $EV_HECHOS. Para reproducir: 36_monkey.sh $EVENTOS $SEMILLA"
bash "$(dirname "$0")/31_capturar_estado.sh" tras_monkey | head -n 1
