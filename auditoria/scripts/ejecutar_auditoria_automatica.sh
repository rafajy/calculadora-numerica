#!/usr/bin/env bash
# ejecutar_auditoria_automatica.sh — Ejecuta de una vez la parte AUTOMÁTICA de la auditoría
# y deja las evidencias listas para que Claude haga la parte exploratoria guiada por las
# especificaciones. Muestra antes un plan con el tiempo estimado de cada paso y la hora
# aproximada de fin, y al terminar compara lo estimado con lo real.
# Uso: bash auditoria/scripts/ejecutar_auditoria_automatica.sh <emulador|usb> [opciones]
#   --sin-gradle     no compila ni ejecuta tests/lint
#   --sin-monkey     omite la prueba de estrés
#   --con-monkey     ejecuta el monkey también en el móvil físico (solo con cuenta de pruebas)
#   --limpio         empieza con los datos de la app borrados
#   --no-arrancar    (emulador) usa un emulador que ya esté abierto
#   --solo-plan      muestra el plan con los tiempos estimados y no ejecuta nada
. "$(dirname "$0")/comun.sh"
requiere_config
D="$(dirname "$0")"

MODO="${1:-}"; shift || true
case "$MODO" in emulador|usb) ;; *) morir "Indica el modo: emulador o usb";; esac
export MODO_TIEMPOS="$MODO"
GRADLE=1; MONKEY=1; LIMPIO=""; ARRANCAR=1; SOLO_PLAN=0
[ "$MODO" = "usb" ] && MONKEY=0
for a in "$@"; do
  case "$a" in
    --sin-gradle) GRADLE=0 ;; --sin-monkey) MONKEY=0 ;; --con-monkey) MONKEY=1 ;;
    --limpio) LIMPIO="--limpio" ;; --no-arrancar) ARRANCAR=0 ;; --solo-plan) SOLO_PLAN=1 ;;
    *) aviso "Opción ignorada: $a" ;;
  esac
done

PASOS_LISTA="$(pasos_automatica "$MODO" "$ARRANCAR" "$GRADLE" "$MONKEY")"
TOTAL_EST="$(total_pasos "$PASOS_LISTA")"

mostrar_plan() {
  echo; info "══ PLAN DE LA PARTE AUTOMÁTICA ($MODO) ══"
  printf '  %-3s %-42s %14s\n' "#" "Paso" "Estimado"
  local i=0 p e marca
  for p in $PASOS_LISTA; do
    i=$((i+1)); e="$(est_paso "$p")"
    marca=""; estimacion_aprendida "$(clave_historial "$p")" && marca=" *"
    printf '  %-3s %s %14s%s\n' "$i" "$(pad "$(desc_paso "$p")" 42)" "$(fmt_dur "$e")" "$marca"
  done
  printf '  %-3s %-42s %14s\n' "" "TOTAL" "$(fmt_dur "$TOTAL_EST")"
  info "Fin aproximado: $(hora_dentro_de "$TOTAL_EST")   (* = estimación basada en tus ejecuciones anteriores)"
}
mostrar_plan
[ "$SOLO_PLAN" = "1" ] && exit 0

S="$(nueva_sesion "$MODO")"
info "Sesión de evidencias: $S"
T_INI="$(ahora_s)"; RESTANTE="$TOTAL_EST"
TIEMPOS="$S/tiempos.txt"
printf '%-42s | %-7s | %12s | %12s | %s\n' "Paso" "Estado" "Estimado" "Real" "Desviación" > "$TIEMPOS"
declare -a PASOS=()

ejecutar_paso() { # clave
  local clave="$1" desc est t0 dur estado dev
  desc="$(desc_paso "$clave")"; est="$(est_paso "$clave")"
  echo; info "══ $desc — estimado $(fmt_dur "$est") · quedan ~$(fmt_dur "$RESTANTE") (fin ~$(hora_dentro_de "$RESTANTE")) ══"
  t0="$(ahora_s)"
  if comando_paso "$clave"; then estado="OK"; else estado="FALLO"; fi
  dur=$(( $(ahora_s) - t0 ))
  RESTANTE=$(( RESTANTE - est )); [ "$RESTANTE" -lt 0 ] && RESTANTE=0
  if [ "$est" -gt 0 ]; then dev="$(( (dur - est) * 100 / est ))%"; else dev="-"; fi
  case "$dev" in -*) ;; *) dev="+$dev" ;; esac
  info "$desc: $estado en $(fmt_dur "$dur") (estimado $(fmt_dur "$est"))"
  PASOS+=("$(printf '%-6s %s %12s (est. %s)' "$estado" "$(pad "$desc" 42)" "$(fmt_dur "$dur")" "$(fmt_dur "$est")")")
  printf '%s | %-7s | %12s | %12s | %s\n' "$(pad "$desc" 42)" "$estado" "$(fmt_dur "$est")" "$(fmt_dur "$dur")" "$dev" >> "$TIEMPOS"
  # Solo se aprende de los pasos que terminan bien (un fallo rápido falsearía la media)
  [ "$estado" = "OK" ] && [ "$clave" != "ciclo_vida" ] && registrar_tiempo "$(clave_historial "$clave")" "$dur"
}

comando_paso() { # clave -> ejecuta el comando del paso
  case "$1" in
    entorno)           bash "$D/00_comprobar_entorno.sh" ;;
    arrancar_emulador) bash "$D/11_arrancar_emulador.sh" ;;
    preparar_usb)      bash "$D/20_preparar_dispositivo_usb.sh" ;;
    gradle)            bash "$D/38_tests_gradle.sh" todos ;;
    estatico)          bash "$D/02_analisis_estatico.sh" ;;
    logcat_iniciar)    bash "$D/33_logcat.sh" iniciar ;;
    instalar)          bash "$D/30_instalar_lanzar.sh" $LIMPIO ;;
    permisos)          bash "$D/35_permisos.sh" probar-denegacion; local r=$?
                       bash "$D/35_permisos.sh" restaurar >/dev/null 2>&1 || true
                       lanzar_app 3; return $r ;;
    ciclo_vida)        # shellcheck disable=SC2046
                       bash "$D/34_ciclo_vida.sh" $(pruebas_ciclo_vida "$MODO") ;;
    rendimiento)       bash "$D/37_rendimiento.sh" ;;
    monkey)            bash "$D/36_monkey.sh" "$MONKEY_EVENTS" "$MONKEY_SEED" --si ;;
    maestro)           bash "$D/39_maestro.sh" ;;
    logcat_parar)      bash "$D/33_logcat.sh" parar ;;
    restaurar)         bash "$D/21_restaurar_dispositivo.sh" ;;
    evidencias)        bash "$D/40_recoger_evidencias.sh" ;;
  esac
}

# Fija el dispositivo en cuanto está disponible (tras arrancar el emulador o preparar el móvil)
fijar_dispositivo_tras() { # paso
  case "$MODO:$1" in
    emulador:arrancar_emulador|usb:preparar_usb) ;;
    emulador:entorno) echo "$PASOS_LISTA" | grep -q arrancar_emulador && return 0 ;;
    *) return 0 ;;
  esac
  if [ "$MODO" = "emulador" ] && [ -z "$DEVICE_SERIAL" ]; then
    DEVICE_SERIAL="$(tr -d '\r\n' < "$PUNTERO_DISP" 2>/dev/null)"
    listar_dispositivos_listos | grep -qx "$DEVICE_SERIAL" || DEVICE_SERIAL="$(listar_dispositivos_listos | grep '^emulator-' | head -n 1)"
    [ -n "$DEVICE_SERIAL" ] || morir "No hay emulador en marcha."
    fijar_dispositivo_actual "$DEVICE_SERIAL"
  fi
  seleccionar_dispositivo
}

for p in $PASOS_LISTA; do
  ejecutar_paso "$p"
  fijar_dispositivo_tras "$p"
done
[ "$MODO" = "emulador" ] && bash "$D/21_restaurar_dispositivo.sh" >/dev/null 2>&1

T_TOTAL=$(( $(ahora_s) - T_INI ))
printf '%-42s | %-7s | %12s | %12s |\n' "TOTAL" "" "$(fmt_dur "$TOTAL_EST")" "$(fmt_dur "$T_TOTAL")" >> "$TIEMPOS"
[ -f "$S/ciclo_vida/tiempos.txt" ] && { echo; echo "Detalle del ciclo de vida:"; cat "$S/ciclo_vida/tiempos.txt"; } >> "$TIEMPOS"

echo; info "══ RESUMEN DE LA PARTE AUTOMÁTICA ══"
printf '  %s\n' "${PASOS[@]}" | tee "$S/resumen_automatico.txt"
printf '  %-6s %-42s %12s (est. %s)\n' "" "TOTAL" "$(fmt_dur "$T_TOTAL")" "$(fmt_dur "$TOTAL_EST")" | tee -a "$S/resumen_automatico.txt"
echo
ok "Evidencias en: $S   (tiempos: $TIEMPOS)"
info "Siguiente paso: Claude revisa $S/INDICE.md y hace la prueba exploratoria requisito por requisito."
