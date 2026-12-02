#!/usr/bin/env bash
# =====================================================================
#  auditar_emulador.sh — Auditoría completa en emulador con UNA orden.
#
#  Hace, por este orden: configuración inicial (si falta), comprobación del
#  entorno, creación y arranque del emulador, compilación del APK, parte
#  automática de la auditoría y apertura de Claude Code con la auditoría
#  exploratoria ya lanzada.
#
#  Uso:   bash auditoria/auditar_emulador.sh [opciones]
#
#  Opciones:
#    --api N               versión de Android del emulador (por defecto AVD_API de la config)
#    --tambien-minsdk      repite la parte automática en un 2.º emulador con la versión mínima (minSdk)
#    --limpio              emulador y app sin datos (como recién instalados)
#    --sin-ventana         no muestra la ventana del emulador
#    --compilar            recompila el APK aunque ya exista
#    --sin-gradle          no ejecuta tests ni lint
#    --sin-monkey          omite la prueba de estrés aleatoria
#    --requisitos "R..."   limita la prueba exploratoria (p. ej. "REQ-001 REQ-004")
#    --solo-automatica     no abre Claude Code (solo la parte automática)
#    --solo-claude         omite la parte automática (la ejecuta Claude si hace falta)
#    --corregir "BUG..."   en vez de auditar, corrige y verifica fallos ("BUG-001 BUG-002" o "todos")
#    --desatendido         Claude trabaja sin preguntar (claude -p); el resultado queda en un registro
#    --claude-opciones "…" opciones extra para claude (p. ej. "--model opus")
#    --apagar-al-final     apaga el emulador al terminar
#    --si                  no hace preguntas: acepta los valores por defecto
#    -h, --ayuda           muestra esta ayuda
# =====================================================================
# shellcheck disable=SC1091
. "$(dirname "$0")/scripts/lib_modos.sh"
S_DIR="$AUDIT_DIR/scripts"

API=""; MINSDK=0; LIMPIO=0; SIN_VENTANA=0; COMPILAR=0; SIN_GRADLE=0; SIN_MONKEY=0
REQS=""; SOLO_AUTO=0; SOLO_CLAUDE=0; CORREGIR=""; DESAT=0; EXTRA=""; APAGAR=0
while [ $# -gt 0 ]; do
  case "$1" in
    --api) API="${2:?Falta el número de API}"; shift ;;
    --tambien-minsdk) MINSDK=1 ;;
    --limpio) LIMPIO=1 ;;
    --sin-ventana) SIN_VENTANA=1 ;;
    --compilar) COMPILAR=1 ;;
    --sin-gradle) SIN_GRADLE=1 ;;
    --sin-monkey) SIN_MONKEY=1 ;;
    --requisitos) REQS="${2:?Faltan los requisitos}"; shift ;;
    --solo-automatica) SOLO_AUTO=1 ;;
    --solo-claude) SOLO_CLAUDE=1 ;;
    --corregir) CORREGIR="${2:?Indica los fallos o 'todos'}"; shift ;;
    --desatendido) DESAT=1 ;;
    --claude-opciones) EXTRA="${2:-}"; shift ;;
    --apagar-al-final) APAGAR=1 ;;
    --si|-y) SI_A_TODO=1 ;;
    -h|--ayuda|--help) sed -n '2,31p' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
    *) morir "Opción desconocida: $1 (usa --ayuda)" ;;
  esac
  shift
done

# --------------------------------------------------------------------
preparar_proyecto emulador
if [ -n "$CORREGIR" ] && [ ! -f "$AUDIT_DIR/INFORME_AUDITORIA.md" ]; then
  morir "No existe auditoria/INFORME_AUDITORIA.md: haz primero la auditoría (sin --corregir)."
fi
[ -n "$API" ] && { AVD_API="$API"; AVD_NAME="auditoria_api$API"; }

titulo "Comprobación del entorno"
bash "$S_DIR/00_comprobar_entorno.sh" || morir "Instala lo que falta (ver arriba) y vuelve a ejecutar."
command -v emulator >/dev/null 2>&1 || morir "Falta el Android Emulator: Android Studio > SDK Manager > SDK Tools > Android Emulator."
[ "$SOLO_AUTO" = "1" ] || comprobar_claude || exit 1

export MODO_TIEMPOS=emulador

# Devuelve el serial del emulador que está ejecutando el AVD indicado
serial_de_avd() {
  local s n
  for s in $(listar_dispositivos_listos | grep '^emulator-' || true); do
    n="$(adb -s "$s" emu avd name 2>/dev/null | head -n 1 | tr -d '\r')"
    [ "$n" = "$1" ] && { echo "$s"; return 0; }
  done
  return 1
}
avd_existe() { emulator -list-avds 2>/dev/null | tr -d '\r' | grep -qx "$1"; }

asegurar_emulador() { # nombre_avd api -> deja DEVICE_SERIAL exportado
  local avd="$1" api="$2" s args=()
  if ! avd_existe "$avd"; then
    titulo "Creando el emulador $avd (Android API $api) — estimado $(fmt_dur "$(estimar crear_emulador)")"
    medir crear_emulador "Crear emulador $avd" "$(estimar crear_emulador)" \
      bash "$S_DIR/10_crear_emulador.sh" "$api" "$avd" || morir "No se pudo crear el emulador."
  fi
  if s="$(serial_de_avd "$avd")"; then
    ok "El emulador $avd ya estaba en marcha ($s)"
    if [ "$LIMPIO" = "1" ]; then aviso "--limpio no borra un emulador ya abierto: ciérralo si quieres empezar de cero."; fi
  else
    titulo "Arrancando el emulador $avd — estimado $(fmt_dur "$(estimar arrancar_emulador)")"
    [ "$LIMPIO" = "1" ] && args+=(--limpio)
    [ "$SIN_VENTANA" = "1" ] && args+=(--sin-ventana)
    medir arrancar_emulador "Arrancar emulador $avd" "$(estimar arrancar_emulador)" \
      bash "$S_DIR/11_arrancar_emulador.sh" "$avd" "${args[@]}" || morir "El emulador no arrancó."
    s="$(tr -d '\r\n' < "$EVID_ROOT/.dispositivo_actual")"
  fi
  DEVICE_SERIAL="$s"; export DEVICE_SERIAL
  fijar_dispositivo_actual "$s"
}

# -------------------------------------------------------------------- PLAN
GR=1; [ "$SIN_GRADLE" = "1" ] && GR=0
MK=1; [ "$SIN_MONKEY" = "1" ] && MK=0
HACER_AUTO=0; [ -z "$CORREGIR" ] && [ "$SOLO_CLAUDE" = "0" ] && HACER_AUTO=1
NREQ="$(contar_requisitos "$REQS")"; NREQ_NOTA=""
[ "$NREQ" -eq 0 ] && { NREQ=8; NREQ_NOTA=" (no hay REQ-xxx en las especificaciones; supongo 8)"; }
MIN=""; [ "$MINSDK" = "1" ] && [ "$HACER_AUTO" = "1" ] && MIN="$(detectar_min_sdk)"

plan_add "Preparación y comprobación del entorno" 15
avd_existe "$AVD_NAME" || plan_add "Crear emulador $AVD_NAME (incluye descarga)" "$(estimar crear_emulador)" "$(marca_hist crear_emulador)"
serial_de_avd "$AVD_NAME" >/dev/null || plan_add "Arrancar emulador $AVD_NAME" "$(estimar arrancar_emulador)" "$(marca_hist arrancar_emulador)"
[ -n "$(motivo_compilar "$COMPILAR")" ] && plan_add "Compilar APK ($(motivo_compilar "$COMPILAR"))" "$(estimar compilar_apk)" "$(marca_hist compilar_apk)"
EST_AUTO=0; EST_AUTO_MIN=0
if [ "$HACER_AUTO" = "1" ]; then
  L="$(pasos_automatica emulador 0 "$GR" "$MK")"; EST_AUTO="$(total_pasos "$L")"
  plan_add "Parte automática ($(echo "$L" | wc -w | tr -d ' ') pasos)" "$EST_AUTO" "detalle al empezar"
  if [ -n "$MIN" ] && [ "$MIN" != "$AVD_API" ]; then
    avd_existe "auditoria_api$MIN" || plan_add "Crear emulador auditoria_api$MIN" "$(estimar crear_emulador)"
    plan_add "Arrancar emulador auditoria_api$MIN" "$(estimar arrancar_emulador)"
    L2="$(pasos_automatica emulador 0 0 "$MK")"; EST_AUTO_MIN="$(total_pasos "$L2")"
    plan_add "Parte automática en API $MIN (minSdk)" "$EST_AUTO_MIN"
  fi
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

# -------------------------------------------------------------------- EJECUCIÓN
asegurar_emulador "$AVD_NAME" "$AVD_API"
SERIAL_PRINCIPAL="$DEVICE_SERIAL"
if [ -n "$(motivo_compilar "$COMPILAR")" ]; then
  medir compilar_apk "Compilar APK" "$(estimar compilar_apk)" asegurar_apk "$COMPILAR"
else
  asegurar_apk "$COMPILAR"
fi

SESIONES=""; SESION_PRINCIPAL=""
if [ "$HACER_AUTO" = "1" ]; then
  titulo "Parte automática (emulador $DEVICE_SERIAL)"
  OPC=(--no-arrancar)
  [ "$SIN_GRADLE" = "1" ] && OPC+=(--sin-gradle)
  [ "$SIN_MONKEY" = "1" ] && OPC+=(--sin-monkey)
  [ "$LIMPIO" = "1" ] && OPC+=(--limpio)
  medir "" "Parte automática" "$EST_AUTO" bash "$S_DIR/ejecutar_auditoria_automatica.sh" emulador "${OPC[@]}"
  SESIONES="$(ultima_sesion)"; SESION_PRINCIPAL="$SESIONES"

  if [ "$MINSDK" = "1" ]; then
    if [ -z "$MIN" ]; then
      aviso "No pude averiguar minSdk: omito la segunda pasada."
    elif [ "$MIN" = "$AVD_API" ]; then
      info "minSdk ($MIN) coincide con el emulador principal: no hace falta segunda pasada."
    else
      asegurar_emulador "auditoria_api$MIN" "$MIN"
      titulo "Parte automática en Android API $MIN (minSdk, $DEVICE_SERIAL)"
      OPC2=(--no-arrancar --sin-gradle)
      [ "$SIN_MONKEY" = "1" ] && OPC2+=(--sin-monkey)
      medir "" "Parte automática en API $MIN (minSdk)" "$EST_AUTO_MIN" \
        bash "$S_DIR/ejecutar_auditoria_automatica.sh" emulador "${OPC2[@]}"
      SESIONES="$SESIONES y $(ultima_sesion) (Android API $MIN = minSdk)"
      info "Apagando el emulador de minSdk para liberar memoria..."
      adb -s "$DEVICE_SERIAL" emu kill >/dev/null 2>&1 || true
      DEVICE_SERIAL="$SERIAL_PRINCIPAL"; export DEVICE_SERIAL
      fijar_dispositivo_actual "$SERIAL_PRINCIPAL"
    fi
  fi
fi
F_TIEMPOS="${SESION_PRINCIPAL:-$EVID_ROOT}/tiempos_globales_$(marca_tiempo).txt"

if [ "$SOLO_AUTO" = "1" ]; then
  resumen_tiempos "$F_TIEMPOS"
  ok "Parte automática terminada. Evidencias: $SESIONES"
  info "Para continuar con Claude: bash auditoria/auditar_emulador.sh --solo-claude"
  [ "$APAGAR" = "1" ] && adb -s "$SERIAL_PRINCIPAL" emu kill >/dev/null 2>&1
  exit 0
fi

# -------------------------------------------------------------------- CLAUDE
# Con --solo-claude, reutiliza las evidencias de la última parte automática de este modo
if [ -z "$SESIONES" ] && [ "$SOLO_CLAUDE" = "1" ] && [ -z "$CORREGIR" ]; then
  # shellcheck disable=SC2012
  ULT="$(ls -dt "$EVID_ROOT"/*_emulador 2>/dev/null | head -n 1)"
  if [ -n "$ULT" ] && [ -f "$ULT/resumen_automatico.txt" ]; then
    preguntar "Uso las evidencias de la última parte automática (${ULT##*/})?" s && SESIONES="$ULT"
  fi
fi

if [ -n "$CORREGIR" ]; then
  PROMPT="$(prompt_correccion "$CORREGIR")"; TIPO=corregir; CANT="$NBUG"; ET="Corregir $NBUG fallo(s)"
else
  HECHA=1; [ -z "$SESIONES" ] && HECHA=0
  PROMPT="$(prompt_auditoria emulador "$SESIONES" "$REQS" "$HECHA")"; TIPO=auditar; CANT="$NREQ"; ET="Prueba exploratoria ($NREQ req.)"
  [ -n "$NREQ_NOTA" ] && CANT=0   # no aprender de un número de requisitos supuesto
fi
mkdir -p "$EVID_ROOT"
info "Fase de Claude Code — estimado $(fmt_dur "$EST_CLAUDE") (fin ~$(hora_dentro_de "$EST_CLAUDE"))"
medir "" "Claude Code: $ET" "$EST_CLAUDE" lanzar_claude "$PROMPT" "$DESAT" "$EXTRA" "$EVID_ROOT/claude_$(marca_tiempo).log"
aprender_claude "$TIPO" "$CANT" "$ULTIMA_DUR"

# -------------------------------------------------------------------- FIN
titulo "Fin"
[ -f "$AUDIT_DIR/INFORME_AUDITORIA.md" ] && ok "Informe: auditoria/INFORME_AUDITORIA.md"
[ -f "$AUDIT_DIR/MATRIZ_TRAZABILIDAD.csv" ] && ok "Matriz:  auditoria/MATRIZ_TRAZABILIDAD.csv"
[ -n "$SESIONES" ] && info "Evidencias: $SESIONES"
resumen_tiempos "$F_TIEMPOS"
if [ "$APAGAR" = "1" ]; then adb -s "$SERIAL_PRINCIPAL" emu kill >/dev/null 2>&1 && ok "Emulador apagado"; fi
[ -z "$CORREGIR" ] && info "Para corregir: bash auditoria/auditar_emulador.sh --corregir todos   (o \"BUG-001 BUG-002\")"
