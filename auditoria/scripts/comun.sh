#!/usr/bin/env bash
# =====================================================================
#  comun.sh — Funciones compartidas por todos los scripts de auditoría.
#  No se ejecuta directamente: los demás scripts lo cargan con "source".
#  Funciona en macOS, Linux, WSL y Windows (Git Bash).
# =====================================================================

# Git Bash (Windows) convierte rutas como /sdcard/x en C:/Program Files/Git/sdcard/x.
# Esto lo desactiva para que los comandos "adb shell" reciban rutas Android correctas.
export MSYS_NO_PATHCONV=1
export MSYS2_ARG_CONV_EXCL="*"

COMUN_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
AUDIT_DIR="$(cd "$COMUN_DIR/.." && pwd)"
PROJECT_DIR="$(cd "$AUDIT_DIR/.." && pwd)"
EVID_ROOT="$AUDIT_DIR/evidencias"
CONF_FILE="$AUDIT_DIR/config/auditoria.env"

# ---------------------------------------------------------------------
#  Mensajes
# ---------------------------------------------------------------------
if [ -t 1 ]; then
  C_OK=$'\033[32m'; C_WARN=$'\033[33m'; C_ERR=$'\033[31m'; C_INFO=$'\033[36m'; C_FIN=$'\033[0m'
else
  C_OK=""; C_WARN=""; C_ERR=""; C_INFO=""; C_FIN=""
fi
info()  { printf '%s[INFO]%s %s\n'  "$C_INFO" "$C_FIN" "$*"; }
ok()    { printf '%s[ OK ]%s %s\n'  "$C_OK"   "$C_FIN" "$*"; }
aviso() { printf '%s[AVISO]%s %s\n' "$C_WARN" "$C_FIN" "$*" >&2; }
error() { printf '%s[ERROR]%s %s\n' "$C_ERR"  "$C_FIN" "$*" >&2; }
morir() { error "$*"; exit 1; }
marca_tiempo() { date +%Y%m%d_%H%M%S; }

# ---------------------------------------------------------------------
#  Configuración
# ---------------------------------------------------------------------
# Las variables de entorno tienen prioridad sobre auditoria.env
# (p. ej. DEVICE_SERIAL=emulator-5556 bash auditoria/scripts/31_capturar_estado.sh x)
VARS_SOBRESCRIBIBLES="APP_ID APK_PATH DEVICE_SERIAL GRADLE_MODULE GRADLE_VARIANT AVD_NAME AVD_API MONKEY_EVENTS MONKEY_SEED"
cargar_config() {
  local _v _t
  for _v in $VARS_SOBRESCRIBIBLES; do printf -v "_ENV_$_v" '%s' "${!_v:-}"; done
  if [ -f "$CONF_FILE" ]; then
    # shellcheck disable=SC1090
    . "$CONF_FILE"
  fi
  for _v in $VARS_SOBRESCRIBIBLES; do
    _t="_ENV_$_v"
    if [ -n "${!_t}" ]; then printf -v "$_v" '%s' "${!_t}"; fi
  done
}
cargar_config
: "${APP_ID:=}"
: "${MAIN_ACTIVITY:=}"
: "${APK_PATH:=}"
: "${GRADLE_MODULE:=app}"
: "${GRADLE_VARIANT:=Debug}"
: "${AVD_NAME:=auditoria_api35}"
: "${AVD_API:=35}"
: "${AVD_DEVICE:=pixel_7}"
: "${AVD_PLAYSTORE:=no}"
: "${DEVICE_SERIAL:=}"
: "${MONKEY_EVENTS:=5000}"
: "${MONKEY_THROTTLE_MS:=250}"
: "${MONKEY_SEED:=12345}"
: "${ARRANQUES_EN_FRIO:=5}"
: "${TEST_USER:=}"
: "${TEST_PASSWORD:=}"

requiere_config() {
  [ -f "$CONF_FILE" ] || morir "Falta $CONF_FILE. Cópialo desde auditoria.env.ejemplo y rellénalo."
  [ -n "$APP_ID" ] && [ "$APP_ID" != "com.ejemplo.miapp" ] \
    || morir "Define APP_ID (applicationId real de la app) en $CONF_FILE"
}

# ---------------------------------------------------------------------
#  SDK de Android: localizar herramientas aunque no estén en el PATH
# ---------------------------------------------------------------------
detectar_sdk() {
  local c
  for c in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}" \
           "$HOME/Library/Android/sdk" "$HOME/Android/Sdk" "$HOME/Android/sdk"; do
    if [ -n "$c" ] && [ -d "$c" ]; then echo "$c"; return 0; fi
  done
  if [ -n "${LOCALAPPDATA:-}" ]; then
    c="$LOCALAPPDATA/Android/Sdk"
    command -v cygpath >/dev/null 2>&1 && c="$(cygpath -u "$c")"
    if [ -d "$c" ]; then echo "$c"; return 0; fi
  fi
  return 1
}

SDK_DIR="$(detectar_sdk || true)"
if [ -n "$SDK_DIR" ]; then
  export ANDROID_HOME="$SDK_DIR"
  PATH="$SDK_DIR/platform-tools:$SDK_DIR/emulator:$SDK_DIR/cmdline-tools/latest/bin:$PATH"
  if [ -d "$SDK_DIR/build-tools" ]; then
    BT_ULTIMA="$(ls -1 "$SDK_DIR/build-tools" 2>/dev/null | sort -V | tail -n 1)"
    [ -n "$BT_ULTIMA" ] && PATH="$SDK_DIR/build-tools/$BT_ULTIMA:$PATH"
  fi
  export PATH
fi

# Herramientas que se instalan en el directorio del usuario y solo entran en el PATH
# al abrir una terminal nueva (Maestro, Claude Code, jadx instalado a mano)
for _d in "$HOME/.maestro/bin" "$HOME/.local/bin" "$HOME/.claude/local" "$HOME/jadx/bin" "$HOME/.local/jadx/bin"; do
  case ":$PATH:" in *":$_d:"*) ;; *) [ -d "$_d" ] && PATH="$PATH:$_d" ;; esac
done
unset _d
export PATH

# Devuelve la ruta de una herramienta, probando también .bat/.exe (Windows).
resolver_cmd() {
  local n="$1" r
  for r in "$n" "$n.bat" "$n.exe" "$n.cmd"; do
    if command -v "$r" >/dev/null 2>&1; then command -v "$r"; return 0; fi
  done
  return 1
}

# ---------------------------------------------------------------------
#  Dispositivo (emulador o móvil)
# ---------------------------------------------------------------------
PUNTERO_DISP="$EVID_ROOT/.dispositivo_actual"

listar_dispositivos_listos() {
  adb devices 2>/dev/null | tr -d '\r' | awk 'NR>1 && $2=="device" {print $1}'
}

seleccionar_dispositivo() {
  command -v adb >/dev/null 2>&1 || morir "adb no encontrado. Instala Android SDK Platform-Tools."
  local lista n
  if [ -n "$DEVICE_SERIAL" ]; then
    listar_dispositivos_listos | grep -qx "$DEVICE_SERIAL" \
      || morir "El dispositivo $DEVICE_SERIAL no está conectado o no está autorizado (adb devices)."
    export ANDROID_SERIAL="$DEVICE_SERIAL"; return 0
  fi
  if [ -f "$PUNTERO_DISP" ]; then
    local p; p="$(tr -d '\r\n' < "$PUNTERO_DISP")"
    if [ -n "$p" ] && listar_dispositivos_listos | grep -qx "$p"; then
      DEVICE_SERIAL="$p"; export ANDROID_SERIAL="$p"; return 0
    fi
  fi
  lista="$(listar_dispositivos_listos)"
  n="$(printf '%s\n' "$lista" | grep -c . || true)"
  if [ "$n" -eq 0 ]; then
    adb devices | grep -q unauthorized && morir "Dispositivo NO autorizado: acepta el aviso de depuración USB en el móvil."
    morir "No hay ningún dispositivo/emulador listo (adb devices)."
  fi
  if [ "$n" -gt 1 ]; then
    error "Hay varios dispositivos conectados:"; printf '   %s\n' $lista >&2
    morir "Indica cuál usar con DEVICE_SERIAL en auditoria.env o: DEVICE_SERIAL=xxxx $0"
  fi
  DEVICE_SERIAL="$lista"; export ANDROID_SERIAL="$lista"
}

fijar_dispositivo_actual() { mkdir -p "$EVID_ROOT"; printf '%s\n' "$1" > "$PUNTERO_DISP"; }
es_emulador() { case "${ANDROID_SERIAL:-$DEVICE_SERIAL}" in emulator-*) return 0;; *) [ "$(sh_ getprop ro.kernel.qemu)" = "1" ];; esac; }

# adb shell sin retornos de carro (\r) en la salida
sh_() { adb shell "$@" 2>/dev/null | tr -d '\r'; }

pid_app() { sh_ pidof "$APP_ID" | awk '{print $1}'; }
app_viva() { [ -n "$(pid_app)" ]; }

marca_logcat() { adb shell log -t AUDITORIA "\"$*\"" >/dev/null 2>&1 || true; }

contar_crashes() {
  adb logcat -b crash -d 2>/dev/null | tr -d '\r' | grep -c "Process: $APP_ID" || true
}

detectar_actividad_principal() {
  if [ -n "$MAIN_ACTIVITY" ]; then echo "$MAIN_ACTIVITY"; return 0; fi
  sh_ cmd package resolve-activity --brief -c android.intent.category.LAUNCHER "$APP_ID" | tail -n 1 | grep '/' || true
}

lanzar_app() {
  # Trae la tarea existente al frente (o la crea), igual que tocar el icono.
  adb shell monkey -p "$APP_ID" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1 || true
  sleep "${1:-3}"
}

esperar_reposo() { sleep "${1:-2}"; }

# ---------------------------------------------------------------------
#  Sesión de evidencias
# ---------------------------------------------------------------------
PUNTERO_SESION="$EVID_ROOT/.sesion_actual"

nueva_sesion() {
  local modo="${1:-manual}" d
  d="$EVID_ROOT/$(marca_tiempo)_$modo"
  mkdir -p "$d"/{capturas,ui,logs,estatico,rendimiento,ciclo_vida,permisos,monkey,tests,maestro}
  printf '%s\n' "$d" > "$PUNTERO_SESION"
  echo "$d"
}

sesion_actual() {
  local d=""
  [ -f "$PUNTERO_SESION" ] && d="$(tr -d '\r\n' < "$PUNTERO_SESION")"
  if [ -z "$d" ] || [ ! -d "$d" ]; then d="$(nueva_sesion manual)"; fi
  echo "$d"
}

# ---------------------------------------------------------------------
#  APK
# ---------------------------------------------------------------------
localizar_apk() {
  if [ -n "$APK_PATH" ]; then
    case "$APK_PATH" in /*|[A-Za-z]:*) echo "$APK_PATH";; *) echo "$PROJECT_DIR/$APK_PATH";; esac
    return 0
  fi
  local var_dir
  var_dir="$(printf '%s' "$GRADLE_VARIANT" | tr '[:upper:]' '[:lower:]')"
  # shellcheck disable=SC2012
  ls -t "$PROJECT_DIR/$GRADLE_MODULE/build/outputs/apk/$var_dir/"*.apk \
        "$PROJECT_DIR/$GRADLE_MODULE/build/outputs/apk/"*/*.apk 2>/dev/null | head -n 1
}

# ---------------------------------------------------------------------
#  Interfaz: volcado de pantalla y lista de elementos
# ---------------------------------------------------------------------
# Vuelca la jerarquía de vistas a un XML local. Reintenta si la pantalla está animándose.
volcar_ui() {
  local destino="$1"
  for _ in 1 2 3; do
    adb shell rm -f /sdcard/window_dump.xml >/dev/null 2>&1
    if adb shell uiautomator dump /sdcard/window_dump.xml 2>&1 | grep -q "dumped to"; then
      adb pull /sdcard/window_dump.xml "$destino" >/dev/null 2>&1 && return 0
    fi
    sleep 1
  done
  return 1
}

# Convierte el XML en una tabla legible: n|texto|id|descripcion|clase|clic|centroX,centroY|limites
listar_elementos() {
  grep -o '<node [^>]*>' "$1" | awk '
    function attr(s, name,   r) {
      r = " " name "=\"[^\"]*\""
      if (match(s, r)) return substr(s, RSTART + length(name) + 3, RLENGTH - length(name) - 4)
      return ""
    }
    {
      t = attr($0, "text"); id = attr($0, "resource-id"); d = attr($0, "content-desc")
      c = attr($0, "class"); k = attr($0, "clickable"); sc = attr($0, "scrollable")
      pw = attr($0, "password"); en = attr($0, "enabled"); b = attr($0, "bounds")
      if (t == "" && d == "" && k != "true" && sc != "true" && c !~ /EditText/) next
      bb = b; gsub(/\]\[/, ",", bb); gsub(/[\[\]]/, "", bb); split(bb, a, ",")
      cx = int((a[1] + a[3]) / 2); cy = int((a[2] + a[4]) / 2)
      sub(/^.*\./, "", c)
      extra = ""
      if (k == "true") extra = extra "clic "
      if (sc == "true") extra = extra "scroll "
      if (pw == "true") extra = extra "password "
      if (en == "false") extra = extra "DESACTIVADO "
      n++
      printf "%3d | %-30s | %-35s | %-25s | %-14s | %-18s | %d,%d | %s\n", n, substr(t,1,30), id, substr(d,1,25), c, extra, cx, cy, b
    }'
}

# Busca un elemento y devuelve "x y" de su centro. Modo: texto | id | desc. Coincidencia parcial sin mayúsculas.
buscar_elemento() {
  local xml="$1" modo="$2" valor="$3"
  grep -o '<node [^>]*>' "$xml" | awk -v modo="$modo" -v val="$valor" '
    function attr(s, name,   r) {
      r = " " name "=\"[^\"]*\""
      if (match(s, r)) return substr(s, RSTART + length(name) + 3, RLENGTH - length(name) - 4)
      return ""
    }
    BEGIN { campo = (modo == "texto") ? "text" : (modo == "id") ? "resource-id" : "content-desc"; v = tolower(val) }
    {
      x = tolower(attr($0, campo))
      if (x == "" ) next
      exacto = (x == v); parcial = (index(x, v) > 0)
      if (!exacto && !parcial) next
      b = attr($0, "bounds"); gsub(/\]\[/, ",", b); gsub(/[\[\]]/, "", b); split(b, a, ",")
      pos = int((a[1] + a[3]) / 2) " " int((a[2] + a[4]) / 2)
      if (exacto && mejor_exacto == "") mejor_exacto = pos
      if (parcial && mejor_parcial == "") mejor_parcial = pos
    }
    END { if (mejor_exacto != "") print mejor_exacto; else if (mejor_parcial != "") print mejor_parcial }'
}

# Escapa texto para "adb shell input text" (espacios -> %s, metacaracteres con \)
escapar_input() {
  printf '%s' "$1" | sed -e 's/[\\"'"'"'&|;<>()$`*?#!~]/\\&/g' -e 's/ /%s/g'
}

es_ascii() { printf '%s' "$1" | LC_ALL=C grep -q '[^ -~]' && return 1 || return 0; }

# ---------------------------------------------------------------------
#  Tiempos: estimaciones, registro e historial
#  Cada ejecución real se guarda en evidencias/.historial_tiempos.tsv y las
#  estimaciones siguientes usan la media de las 5 últimas (por modo y prueba).
# ---------------------------------------------------------------------
HIST_TIEMPOS="$EVID_ROOT/.historial_tiempos.tsv"
: "${MODO_TIEMPOS:=general}"

ahora_s() { date +%s; }

# Rellena con espacios hasta N caracteres (printf cuenta bytes y descuadra con tildes)
pad() { local s="$1" w="$2" n; n=${#s}; printf '%s%*s' "$s" $(( w > n ? w - n : 0 )) ''; }

fmt_dur() { # segundos -> "45 s", "3 min 05 s", "1 h 10 min"
  local s="${1:-0}"
  if [ "$s" -lt 60 ]; then echo "$s s"
  elif [ "$s" -lt 3600 ]; then printf '%d min %02d s\n' $((s/60)) $((s%60))
  else printf '%d h %02d min\n' $((s/3600)) $((s%3600/60)); fi
}

hora_dentro_de() { # segundos -> HH:MM
  local t=$(( $(date +%s) + ${1:-0} ))
  date -d "@$t" +%H:%M 2>/dev/null || date -r "$t" +%H:%M 2>/dev/null || echo "?"
}

registrar_tiempo() { # clave segundos [modo]
  mkdir -p "$EVID_ROOT"
  printf '%s\t%s\t%s\t%s\n' "$(date +%Y-%m-%d_%H:%M)" "${3:-$MODO_TIEMPOS}" "$1" "$2" >> "$HIST_TIEMPOS"
}

# Valor por defecto (primera vez, sin historial), calculado a partir de la configuración
tiempo_defecto() {
  local n
  case "$1" in
    entorno)            echo 5 ;;
    crear_emulador)     echo 600 ;;      # incluye descarga de la imagen (~1-2 GB)
    arrancar_emulador)  echo 90 ;;
    preparar_usb)       echo 10 ;;
    compilar_apk)       if [ -d "$PROJECT_DIR/$GRADLE_MODULE/build" ]; then echo 60; else echo 240; fi ;;
    gradle)             if [ -d "$PROJECT_DIR/$GRADLE_MODULE/build" ]; then echo 150; else echo 400; fi ;;
    estatico)           if command -v jadx >/dev/null 2>&1; then echo 120; else echo 20; fi ;;
    logcat_iniciar|logcat_parar|restaurar|evidencias) echo 5 ;;
    instalar)           echo 25 ;;
    permisos)           echo 25 ;;
    cv_rotacion)        echo 16 ;;
    cv_fondo)           echo 18 ;;
    cv_muerte)          echo 18 ;;
    cv_oscuro)          echo 12 ;;
    cv_fuente)          echo 14 ;;
    cv_red)             echo 32 ;;
    cv_doze)            echo 30 ;;
    cv_pantalla)        echo 14 ;;
    rendimiento_*)      n="${1#rendimiento_}"; echo $(( n * 11 + 25 )) ;;
    monkey_*)           n="${1#monkey_}"; echo $(( n * MONKEY_THROTTLE_MS / 1000 * 11 / 10 + 15 )) ;;
    maestro)            n="$(find "$AUDIT_DIR/maestro" -maxdepth 1 -name '*.yaml' ! -name config.yaml 2>/dev/null | wc -l | tr -d ' ')"
                        echo $(( 20 + n * 40 )) ;;
    claude_por_req)     echo 420 ;;      # 7 min por requisito, incluida lectura e informe
    claude_por_bug)     echo 600 ;;      # 10 min por fallo: test, corrección, verificación
    *)                  echo 30 ;;
  esac
}

# estimar clave [modo] -> media de las 5 últimas ejecuciones reales, o el valor por defecto
estimar() {
  local clave="$1" modo="${2:-$MODO_TIEMPOS}" m=""
  if [ -f "$HIST_TIEMPOS" ]; then
    m="$(awk -F'\t' -v c="$clave" -v mo="$modo" '$2==mo && $3==c {v[++n]=$4}
         END { if (n) { s=0; k=0; for (i=(n>5?n-4:1); i<=n; i++) { s+=v[i]; k++ }; printf "%d", s/k } }' "$HIST_TIEMPOS")"
  fi
  [ -n "$m" ] && { echo "$m"; return; }
  tiempo_defecto "$clave"
}

# ¿La estimación viene del historial? (para indicarlo en el plan)
estimacion_aprendida() {
  [ -f "$HIST_TIEMPOS" ] && awk -F'\t' -v c="$1" -v mo="${2:-$MODO_TIEMPOS}" '$2==mo && $3==c {f=1} END{exit !f}' "$HIST_TIEMPOS"
}

# Pruebas de ciclo de vida según el modo
pruebas_ciclo_vida() { # modo
  if [ "$1" = "emulador" ]; then echo "rotacion fondo muerte oscuro fuente red doze pantalla"
  elif [ "${OMITIR_PRUEBA_RED:-0}" = "1" ]; then echo "rotacion fondo muerte oscuro fuente doze"
  else echo "rotacion fondo muerte oscuro fuente red doze"; fi
}

# Estimación de un paso de la parte automática (los compuestos suman sus partes)
est_paso() { # clave
  local t=0 p
  case "$1" in
    ciclo_vida) for p in $(pruebas_ciclo_vida "$MODO_TIEMPOS"); do t=$(( t + $(estimar "cv_$p") )); done; echo "$t" ;;
    rendimiento) estimar "rendimiento_$ARRANQUES_EN_FRIO" ;;
    monkey)      estimar "monkey_$MONKEY_EVENTS" ;;
    *)           estimar "$1" ;;
  esac
}

clave_historial() { # clave de paso -> clave con la que se guarda en el historial
  case "$1" in
    rendimiento) echo "rendimiento_$ARRANQUES_EN_FRIO" ;;
    monkey)      echo "monkey_$MONKEY_EVENTS" ;;
    *)           echo "$1" ;;
  esac
}

desc_paso() {
  case "$1" in
    entorno) echo "Comprobar entorno" ;;
    arrancar_emulador) echo "Arrancar emulador" ;;
    preparar_usb) echo "Preparar móvil USB" ;;
    gradle) echo "Compilar, tests unitarios y lint" ;;
    estatico) echo "Análisis estático del APK" ;;
    logcat_iniciar) echo "Grabar logcat" ;;
    instalar) echo "Instalar y abrir la app" ;;
    permisos) echo "Permisos denegados" ;;
    ciclo_vida) echo "Ciclo de vida ($(pruebas_ciclo_vida "$MODO_TIEMPOS" | wc -w | tr -d ' ') pruebas)" ;;
    rendimiento) echo "Rendimiento ($ARRANQUES_EN_FRIO arranques)" ;;
    monkey) echo "Estrés monkey ($MONKEY_EVENTS eventos)" ;;
    maestro) echo "Flujos Maestro" ;;
    logcat_parar) echo "Detener logcat y resumir errores" ;;
    restaurar) echo "Restaurar ajustes del dispositivo" ;;
    evidencias) echo "Índice de evidencias" ;;
    *) echo "$1" ;;
  esac
}

maestro_disponible() {
  command -v maestro >/dev/null 2>&1 && ls "$AUDIT_DIR"/maestro/*.yaml >/dev/null 2>&1
}

# Lista de pasos de la parte automática: modo arrancar(0|1) gradle(0|1) monkey(0|1)
pasos_automatica() {
  local modo="$1" arr="$2" gr="$3" mk="$4" L="entorno"
  if [ "$modo" = "emulador" ]; then
    [ "$arr" = "1" ] && [ -z "$(listar_dispositivos_listos | grep '^emulator-' || true)" ] && L="$L arrancar_emulador"
  else
    L="$L preparar_usb"
  fi
  [ "$gr" = "1" ] && [ -f "$PROJECT_DIR/gradlew" ] && L="$L gradle"
  L="$L estatico logcat_iniciar instalar permisos ciclo_vida rendimiento"
  [ "$mk" = "1" ] && L="$L monkey"
  maestro_disponible && L="$L maestro"
  L="$L logcat_parar"
  [ "$modo" = "usb" ] && L="$L restaurar"
  echo "$L evidencias"
}

total_pasos() { local t=0 p; for p in $1; do t=$(( t + $(est_paso "$p") )); done; echo "$t"; }

# Número de requisitos a probar: lista explícita o REQ-xxx distintos en las especificaciones
contar_requisitos() {
  if [ -n "${1:-}" ]; then echo "$1" | wc -w | tr -d ' '; return; fi
  local n
  n="$(grep -rhoIE 'REQ-[0-9]+' "$AUDIT_DIR/especificaciones" --exclude='ESPECIFICACIONES_PLANTILLA.md' 2>/dev/null | sort -u | wc -l | tr -d ' ')"
  echo "${n:-0}"
}
