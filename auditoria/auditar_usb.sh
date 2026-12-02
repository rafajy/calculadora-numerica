#!/usr/bin/env bash
# =====================================================================
#  auditar_usb.sh — Auditoría completa en el MÓVIL conectado, con UNA orden.
#
#  Hace, por este orden: configuración inicial (si falta), comprobación del
#  entorno, espera a que conectes y autorices el móvil, guarda sus ajustes,
#  compila e instala el APK, ejecuta la parte automática y abre Claude Code
#  con la auditoría exploratoria lanzada. Al salir (también con Ctrl+C)
#  devuelve el móvil a sus ajustes originales.
#
#  Uso:   bash auditoria/auditar_usb.sh [opciones]
#
#  Opciones:
#    --serial X            móvil a usar si hay varios conectados (ver: adb devices)
#    --wifi IP:PUERTO      conecta por depuración inalámbrica (ya vinculada con adb pair)
#    --con-monkey          incluye la prueba de estrés aleatoria (solo con cuenta de pruebas)
#    --limpio              borra los datos de la app en el móvil antes de empezar (pide confirmación)
#    --compilar            recompila el APK aunque ya exista
#    --sin-gradle          no ejecuta tests ni lint
#    --requisitos "R..."   limita la prueba exploratoria (p. ej. "REQ-001 REQ-004")
#    --solo-automatica     no abre Claude Code (solo la parte automática)
#    --solo-claude         omite la parte automática
#    --corregir "BUG..."   en vez de auditar, corrige y verifica fallos ("BUG-001 BUG-002" o "todos")
#    --desatendido         Claude trabaja sin preguntar (claude -p); el resultado queda en un registro
#    --claude-opciones "…" opciones extra para claude (p. ej. "--model opus")
#    --si                  no hace preguntas: acepta los valores por defecto
#    -h, --ayuda           muestra esta ayuda
# =====================================================================
# shellcheck disable=SC1091
. "$(dirname "$0")/scripts/lib_modos.sh"
S_DIR="$AUDIT_DIR/scripts"

SERIAL_OPC=""; WIFI=""; MONKEY=0; LIMPIO=0; COMPILAR=0; SIN_GRADLE=0
REQS=""; SOLO_AUTO=0; SOLO_CLAUDE=0; CORREGIR=""; DESAT=0; EXTRA=""
while [ $# -gt 0 ]; do
  case "$1" in
    --serial) SERIAL_OPC="${2:?Falta el serial}"; shift ;;
    --wifi) WIFI="${2:?Falta IP:PUERTO}"; shift ;;
    --con-monkey) MONKEY=1 ;;
    --limpio) LIMPIO=1 ;;
    --compilar) COMPILAR=1 ;;
    --sin-gradle) SIN_GRADLE=1 ;;
    --requisitos) REQS="${2:?Faltan los requisitos}"; shift ;;
    --solo-automatica) SOLO_AUTO=1 ;;
    --solo-claude) SOLO_CLAUDE=1 ;;
    --corregir) CORREGIR="${2:?Indica los fallos o 'todos'}"; shift ;;
    --desatendido) DESAT=1 ;;
    --claude-opciones) EXTRA="${2:-}"; shift ;;
    --si|-y) SI_A_TODO=1 ;;
    -h|--ayuda|--help) sed -n '2,30p' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
    *) morir "Opción desconocida: $1 (usa --ayuda)" ;;
  esac
  shift
done

# --------------------------------------------------------------------
preparar_proyecto usb
if [ -n "$CORREGIR" ] && [ ! -f "$AUDIT_DIR/INFORME_AUDITORIA.md" ]; then
  morir "No existe auditoria/INFORME_AUDITORIA.md: haz primero la auditoría (sin --corregir)."
fi

export MODO_TIEMPOS=usb
[ -n "$WIFI" ] && export OMITIR_PRUEBA_RED=1

titulo "Comprobación del entorno"
bash "$S_DIR/00_comprobar_entorno.sh" || morir "Instala lo que falta (ver arriba) y vuelve a ejecutar."
[ "$SOLO_AUTO" = "1" ] || comprobar_claude || exit 1

# --------------------------------------------------------------------
titulo "Conexión con el móvil"
adb start-server >/dev/null 2>&1
if [ -n "$WIFI" ]; then
  adb connect "$WIFI" | tr -d '\r'
  [ -z "$SERIAL_OPC" ] && SERIAL_OPC="$WIFI"
  aviso "Conexión por Wi-Fi: la prueba 'sin red' cortará adb. Se omite en la parte automática."
fi
[ -n "$SERIAL_OPC" ] && DEVICE_SERIAL="$SERIAL_OPC"

moviles_listos() { listar_dispositivos_listos | grep -v '^emulator-' || true; }
explicado=0; t=0
while :; do
  if [ -n "$DEVICE_SERIAL" ]; then
    listar_dispositivos_listos | grep -qx "$DEVICE_SERIAL" && break
  else
    L="$(moviles_listos)"; N="$(printf '%s\n' "$L" | grep -c . || true)"
    [ "$N" -eq 1 ] && { DEVICE_SERIAL="$L"; break; }
    if [ "$N" -gt 1 ]; then
      info "Hay varios móviles conectados:"
      i=0; for s in $L; do i=$((i+1)); echo "   $i) $s  $(adb -s "$s" shell getprop ro.product.model 2>/dev/null | tr -d '\r')"; done
      if [ "$INTERACTIVO" = "1" ] && [ "$SI_A_TODO" = "0" ]; then
        n="$(leer_valor "¿Cuál uso? (número)" "1")"
        DEVICE_SERIAL="$(printf '%s\n' "$L" | sed -n "${n}p")"
        [ -n "$DEVICE_SERIAL" ] && break
      fi
      morir "Indica el móvil con --serial <serial>"
    fi
  fi
  if adb devices | tr -d '\r' | grep -q 'unauthorized'; then
    [ "$explicado" != "u" ] && { aviso "Móvil detectado pero NO autorizado: desbloquéalo y acepta «¿Permitir depuración USB?» (marca «Permitir siempre»)."; explicado="u"; }
  elif [ "$explicado" = "0" ]; then
    info "Esperando al móvil. Si no aparece en unos segundos:"
    echo "   1. Ajustes > Información del teléfono > toca 7 veces «Número de compilación»"
    echo "   2. Opciones de desarrollador > activa «Depuración USB»"
    echo "      (Xiaomi/Redmi/POCO: activa también «Instalar vía USB» y «Depuración USB (ajustes de seguridad)»)"
    echo "   3. Conecta con un cable de DATOS y elige «Transferencia de archivos» si lo pregunta"
    explicado=1
  fi
  sleep 3; t=$((t+3))
  [ $t -ge 300 ] && morir "No se ha detectado ningún móvil autorizado en 5 minutos."
done
export DEVICE_SERIAL
fijar_dispositivo_actual "$DEVICE_SERIAL"
ok "Móvil: $DEVICE_SERIAL — $(adb -s "$DEVICE_SERIAL" shell getprop ro.product.manufacturer | tr -d '\r') $(adb -s "$DEVICE_SERIAL" shell getprop ro.product.model | tr -d '\r')"

# Restaurar SIEMPRE el móvil al salir (fin normal, error o Ctrl+C)
restaurar_al_salir() {
  local rc=$?
  trap - EXIT INT TERM
  echo; titulo "Restaurando el móvil"
  bash "$S_DIR/35_permisos.sh" restaurar >/dev/null 2>&1 || true
  bash "$S_DIR/21_restaurar_dispositivo.sh" || aviso "Revisa a mano: animaciones, rotación, tamaño de letra, modo oscuro, Wi-Fi y datos."
  exit $rc
}
trap restaurar_al_salir EXIT
trap 'exit 130' INT TERM

if [ "$MONKEY" = "1" ]; then
  preguntar "El monkey toca al azar: puede enviar formularios o borrar datos de la cuenta abierta en la app. ¿Hay una cuenta de PRUEBAS?" n || MONKEY=0
fi

# -------------------------------------------------------------------- PLAN
GR=1; [ "$SIN_GRADLE" = "1" ] && GR=0
HACER_AUTO=0; [ -z "$CORREGIR" ] && [ "$SOLO_CLAUDE" = "0" ] && HACER_AUTO=1
NREQ="$(contar_requisitos "$REQS")"; NREQ_NOTA=""
[ "$NREQ" -eq 0 ] && { NREQ=8; NREQ_NOTA=" (no hay REQ-xxx en las especificaciones; supongo 8)"; }
[ -n "$(motivo_compilar "$COMPILAR")" ] && plan_add "Compilar APK ($(motivo_compilar "$COMPILAR"))" "$(estimar compilar_apk)" "$(marca_hist compilar_apk)"
plan_add "Preparar el móvil e instalar la app" "$(( $(estimar preparar_usb) + $(estimar instalar) ))"
EST_AUTO=0
if [ "$HACER_AUTO" = "1" ]; then
  L="$(pasos_automatica usb 0 "$GR" "$MONKEY")"; EST_AUTO="$(total_pasos "$L")"
  plan_add "Parte automática ($(echo "$L" | wc -w | tr -d ' ') pasos)" "$EST_AUTO" "detalle al empezar"
fi
if [ "$SOLO_AUTO" = "0" ]; then
  if [ -n "$CORREGIR" ]; then
    NBUG="$(contar_fallos "$CORREGIR")"; [ "$NBUG" -eq 0 ] && NBUG=3
    plan_fase_claude corregir "$NBUG" "corregir y verificar $NBUG fallo(s)"
  else
    plan_fase_claude auditar "$NREQ" "prueba exploratoria de $NREQ requisito(s)"
  fi
fi
plan_mostrar
[ -n "$NREQ_NOTA" ] && [ "$SOLO_AUTO" = "0" ] && [ -z "$CORREGIR" ] && aviso "Requisitos$NREQ_NOTA"
info "Las estimaciones de Claude Code son orientativas: dependen de la app y de lo que tardes en responderle."
info "En un móvil real hay pasos que te pedirá hacer a mano (cámara, llamadas...): no están en la estimación."

# -------------------------------------------------------------------- EJECUCIÓN
if [ -n "$(motivo_compilar "$COMPILAR")" ]; then
  medir compilar_apk "Compilar APK" "$(estimar compilar_apk)" asegurar_apk "$COMPILAR"
else
  asegurar_apk "$COMPILAR"
fi

preparar_e_instalar() {
  bash "$S_DIR/20_preparar_dispositivo_usb.sh" || morir "No se pudo preparar el móvil."
  titulo "Instalación"
  local inst=()
  if [ "$LIMPIO" = "1" ]; then
    if preguntar "--limpio BORRARÁ los datos de $APP_ID en este móvil (sesión, ajustes, contenido). ¿Seguro?" n; then inst+=(--limpio); else LIMPIO=0; fi
  fi
  bash "$S_DIR/30_instalar_lanzar.sh" "${inst[@]}" || morir "No se pudo instalar la app (ver el motivo arriba)."
}
medir "" "Preparar el móvil e instalar la app" "$(( $(estimar preparar_usb) + $(estimar instalar) ))" preparar_e_instalar

SESIONES=""
if [ "$HACER_AUTO" = "1" ]; then
  titulo "Parte automática (móvil $DEVICE_SERIAL)"
  OPC=()
  [ "$SIN_GRADLE" = "1" ] && OPC+=(--sin-gradle)
  [ "$MONKEY" = "1" ] && OPC+=(--con-monkey)
  medir "" "Parte automática" "$EST_AUTO" bash "$S_DIR/ejecutar_auditoria_automatica.sh" usb "${OPC[@]}"
  SESIONES="$(ultima_sesion)"
fi
F_TIEMPOS="${SESIONES:-$EVID_ROOT}/tiempos_globales_$(marca_tiempo).txt"

if [ "$SOLO_AUTO" = "1" ]; then
  resumen_tiempos "$F_TIEMPOS"
  ok "Parte automática terminada. Evidencias: $SESIONES"
  info "Para continuar con Claude: bash auditoria/auditar_usb.sh --solo-claude"
  exit 0
fi

# La parte automática restaura el móvil al acabar: lo preparamos otra vez para Claude
bash "$S_DIR/20_preparar_dispositivo_usb.sh" >/dev/null 2>&1 || true

# Con --solo-claude, reutiliza las evidencias de la última parte automática de este modo
if [ -z "$SESIONES" ] && [ "$SOLO_CLAUDE" = "1" ] && [ -z "$CORREGIR" ]; then
  # shellcheck disable=SC2012
  ULT="$(ls -dt "$EVID_ROOT"/*_usb 2>/dev/null | head -n 1)"
  if [ -n "$ULT" ] && [ -f "$ULT/resumen_automatico.txt" ]; then
    preguntar "Uso las evidencias de la última parte automática (${ULT##*/})?" s && SESIONES="$ULT"
  fi
fi

if [ -n "$CORREGIR" ]; then
  PROMPT="$(prompt_correccion "$CORREGIR")"; TIPO=corregir; CANT="$NBUG"; ET="Corregir $NBUG fallo(s)"
else
  HECHA=1; [ -z "$SESIONES" ] && HECHA=0
  PROMPT="$(prompt_auditoria usb "$SESIONES" "$REQS" "$HECHA")"; TIPO=auditar; CANT="$NREQ"; ET="Prueba exploratoria ($NREQ req.)"
  [ -n "$NREQ_NOTA" ] && CANT=0
  [ -n "$WIFI" ] && PROMPT="$PROMPT
Conexión por Wi-Fi: no ejecutes la prueba 'red' (cortaría la conexión con el móvil)."
fi
mkdir -p "$EVID_ROOT"
info "Fase de Claude Code — estimado $(fmt_dur "$EST_CLAUDE") (fin ~$(hora_dentro_de "$EST_CLAUDE"))"
medir "" "Claude Code: $ET" "$EST_CLAUDE" lanzar_claude "$PROMPT" "$DESAT" "$EXTRA" "$EVID_ROOT/claude_$(marca_tiempo).log"
aprender_claude "$TIPO" "$CANT" "$ULTIMA_DUR"

titulo "Fin"
[ -f "$AUDIT_DIR/INFORME_AUDITORIA.md" ] && ok "Informe: auditoria/INFORME_AUDITORIA.md"
[ -f "$AUDIT_DIR/MATRIZ_TRAZABILIDAD.csv" ] && ok "Matriz:  auditoria/MATRIZ_TRAZABILIDAD.csv"
[ -n "$SESIONES" ] && info "Evidencias: $SESIONES"
resumen_tiempos "$F_TIEMPOS"
[ -z "$CORREGIR" ] && info "Para corregir: bash auditoria/auditar_usb.sh --corregir todos   (o \"BUG-001 BUG-002\")"
# (la restauración del móvil se hace al salir)
