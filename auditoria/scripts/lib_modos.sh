#!/usr/bin/env bash
# =====================================================================
#  lib_modos.sh — Funciones de los scripts de modo (auditar_chat.sh,
#  auditar_emulador.sh, auditar_usb.sh). No se ejecuta directamente.
# =====================================================================
# shellcheck disable=SC1091
. "$(dirname "${BASH_SOURCE[0]}")/comun.sh"

SI_A_TODO=0          # --si: no preguntar, aceptar las opciones por defecto
INTERACTIVO=0; [ -t 0 ] && INTERACTIVO=1

titulo() { printf '\n%s══════ %s ══════%s\n' "$C_INFO" "$*" "$C_FIN"; }

# preguntar "¿Texto?" s|n   -> devuelve 0 si la respuesta es sí
preguntar() {
  local txt="$1" def="${2:-s}" r
  if [ "$SI_A_TODO" = "1" ] || [ "$INTERACTIVO" = "0" ]; then [ "$def" = "s" ]; return; fi
  if [ "$def" = "s" ]; then printf '%s [S/n] ' "$txt"; else printf '%s [s/N] ' "$txt"; fi
  read -r r || r=""
  r="$(printf '%s' "$r" | tr '[:upper:]' '[:lower:]')"
  [ -z "$r" ] && r="$def"
  case "$r" in s|si|sí|y|yes) return 0 ;; *) return 1 ;; esac
}

# leer_valor "Texto" "valor_por_defecto" -> imprime la respuesta
leer_valor() {
  local txt="$1" def="${2:-}" r
  if [ "$SI_A_TODO" = "1" ] || [ "$INTERACTIVO" = "0" ]; then echo "$def"; return; fi
  printf '%s%s: ' "$txt" "${def:+ [$def]}" >&2
  read -r r || r=""
  echo "${r:-$def}"
}

fijar_config() { # CLAVE VALOR -> escribe en auditoria.env
  local k="$1" v="$2"
  if grep -q "^$k=" "$CONF_FILE"; then
    sed -i.bak "s|^$k=.*|$k=\"$v\"|" "$CONF_FILE" && rm -f "$CONF_FILE.bak"
  else
    printf '%s="%s"\n' "$k" "$v" >> "$CONF_FILE"
  fi
  printf -v "$k" '%s' "$v"
}

# ---------------------------------------------------------------------
#  Lectura del proyecto Gradle
# ---------------------------------------------------------------------
fichero_gradle_modulo() {
  local m="${1:-$GRADLE_MODULE}"
  for f in "$PROJECT_DIR/$m/build.gradle.kts" "$PROJECT_DIR/$m/build.gradle"; do
    [ -f "$f" ] && { echo "$f"; return 0; }
  done
  return 1
}

detectar_modulo_app() {
  fichero_gradle_modulo "$GRADLE_MODULE" >/dev/null && { echo "$GRADLE_MODULE"; return; }
  local f
  f="$(grep -lE 'com\.android\.application|android\.application' "$PROJECT_DIR"/*/build.gradle* 2>/dev/null | head -n 1)"
  [ -n "$f" ] && basename "$(dirname "$f")"
}

valor_gradle() { # clave [alternativa] -> valor literal de build.gradle(.kts), si es literal
  local f; f="$(fichero_gradle_modulo)" || return 0
  local k
  for k in "$@"; do
    sed -nE "s/^[[:space:]]*${k}[[:space:]]*(=|[[:space:]])[[:space:]]*[\"']?([A-Za-z0-9_.-]+)[\"']?[[:space:]]*(\/\/.*)?$/\2/p" "$f" | head -n 1 | grep . && return 0
  done
  return 0
}

detectar_app_id()  { valor_gradle applicationId namespace; }
detectar_min_sdk() {
  local v; v="$(valor_gradle minSdk minSdkVersion | grep -E '^[0-9]+$' || true)"
  if [ -z "$v" ]; then
    local apk a; apk="$(localizar_apk)"; a="$(resolver_cmd apkanalyzer || true)"
    [ -n "$apk" ] && [ -f "$apk" ] && [ -n "$a" ] && v="$("$a" manifest min-sdk "$apk" 2>/dev/null)"
  fi
  echo "$v"
}

# ---------------------------------------------------------------------
#  Preparación del proyecto (se hace sola la primera vez)
# ---------------------------------------------------------------------
preparar_proyecto() { # modo: chat | emulador | usb
  local modo="$1"
  titulo "Preparación del proyecto"
  [ -f "$PROJECT_DIR/gradlew" ] || aviso "No veo gradlew en $PROJECT_DIR: ¿has copiado el kit en la raíz del proyecto Android?"

  # 1) auditoria.env
  if [ ! -f "$CONF_FILE" ]; then
    cp "$AUDIT_DIR/config/auditoria.env.ejemplo" "$CONF_FILE"
    ok "Creado auditoria/config/auditoria.env a partir del ejemplo"
  fi
  cargar_config

  # 2) Módulo y APP_ID
  local m; m="$(detectar_modulo_app)"
  if [ -n "$m" ] && [ "$m" != "$GRADLE_MODULE" ]; then fijar_config GRADLE_MODULE "$m"; ok "Módulo de la app detectado: $m"; fi
  if [ -z "$APP_ID" ] || [ "$APP_ID" = "com.ejemplo.miapp" ]; then
    local id; id="$(detectar_app_id)"
    if [ -n "$id" ]; then
      id="$(leer_valor "applicationId detectado (Intro para aceptar)" "$id")"
    else
      id="$(leer_valor "No encuentro el applicationId en build.gradle. Escríbelo (p. ej. com.miempresa.miapp)" "")"
    fi
    if [ -n "$id" ]; then fijar_config APP_ID "$id"; ok "APP_ID = $id"
    elif [ "$modo" != "chat" ]; then morir "Necesito APP_ID: escríbelo en $CONF_FILE"
    fi
  else
    ok "APP_ID = $APP_ID"
  fi

  # 3) CLAUDE.md con las reglas de auditoría (modos con Claude Code)
  if [ "$modo" != "chat" ]; then
    local cm="$PROJECT_DIR/CLAUDE.md"
    if [ ! -f "$cm" ]; then
      printf '@auditoria/CLAUDE_AUDITORIA.md\n' > "$cm"; ok "Creado CLAUDE.md con las reglas de auditoría"
    elif ! grep -q '@auditoria/CLAUDE_AUDITORIA.md' "$cm"; then
      printf '\n@auditoria/CLAUDE_AUDITORIA.md\n' >> "$cm"; ok "Añadida a CLAUDE.md la importación de las reglas de auditoría"
    fi
    [ -f "$PROJECT_DIR/.claude/settings.json" ] || aviso "Falta .claude/settings.json del kit: Claude Code pedirá permiso para cada orden."
    [ -f "$PROJECT_DIR/.claude/skills/auditar-apk/SKILL.md" ] || aviso "Falta .claude/skills/ del kit (comandos /auditar-apk y /verificar-correcciones)."
  fi

  # 4) .gitignore
  if [ -d "$PROJECT_DIR/.git" ] || [ -f "$PROJECT_DIR/.gitignore" ]; then
    local l
    for l in auditoria/evidencias/ auditoria/paquete_chat/ auditoria/config/auditoria.env; do
      grep -qxF "$l" "$PROJECT_DIR/.gitignore" 2>/dev/null || { printf '%s\n' "$l" >> "$PROJECT_DIR/.gitignore"; info "Añadido a .gitignore: $l"; }
    done
  fi

  # 5) Especificaciones
  local n
  n="$(find "$AUDIT_DIR/especificaciones" -type f ! -name 'ESPECIFICACIONES_PLANTILLA.md' ! -name '.*' 2>/dev/null | wc -l | tr -d ' ')"
  if [ "$n" -eq 0 ]; then
    aviso "auditoria/especificaciones/ solo tiene la plantilla: sin especificaciones la auditoría"
    aviso "solo detectará errores genéricos, no incumplimientos de requisitos."
    preguntar "¿Continuar sin especificaciones?" n || morir "Añade tus especificaciones en auditoria/especificaciones/ y vuelve a ejecutar."
  else
    ok "Especificaciones: $n fichero(s)"
  fi
}

# ---------------------------------------------------------------------
#  APK: compilar si falta o si el código es más reciente
# ---------------------------------------------------------------------
motivo_compilar() { # forzar(0|1) -> imprime el motivo para compilar, o nada
  local forzar="${1:-0}" apk
  [ -n "$APK_PATH" ] && return 0
  apk="$(localizar_apk)"
  if [ "$forzar" = "1" ]; then echo "se pidió --compilar"
  elif [ -z "$apk" ] || [ ! -f "$apk" ]; then echo "no hay APK compilado"
  elif [ -n "$(find "$PROJECT_DIR/$GRADLE_MODULE/src" -newer "$apk" -type f 2>/dev/null | head -n 1)" ]; then echo "el código es más reciente que el APK"
  fi
}

asegurar_apk() { # [forzar=1]
  local forzar="${1:-0}" apk motivo
  apk="$(localizar_apk)"
  if [ -n "$APK_PATH" ]; then
    [ -f "$apk" ] || morir "APK_PATH apunta a un fichero que no existe: $apk"
    ok "APK indicado en la configuración: $apk"; return 0
  fi
  motivo="$(motivo_compilar "$forzar")"
  if [ -n "$motivo" ]; then
    [ -f "$PROJECT_DIR/gradlew" ] || { [ -n "$apk" ] && { aviso "Sin gradlew: uso el APK existente"; return 0; }; morir "No hay APK ni gradlew para compilarlo."; }
    titulo "Compilando ($motivo)"
    ( cd "$PROJECT_DIR" && chmod +x ./gradlew 2>/dev/null; ./gradlew ":$GRADLE_MODULE:assemble$GRADLE_VARIANT" --console=plain ) \
      || morir "La compilación falló. Corrígela (o pide a Claude que lo haga) y vuelve a ejecutar."
    apk="$(localizar_apk)"
  fi
  [ -n "$apk" ] && [ -f "$apk" ] || morir "No encuentro el APK tras compilar (variante $GRADLE_VARIANT)."
  ok "APK: ${apk#"$PROJECT_DIR"/}"
}

# ---------------------------------------------------------------------
#  Plan de tiempos de los scripts de modo
# ---------------------------------------------------------------------
# shellcheck disable=SC2034  # ULTIMA_DUR y EST_CLAUDE los usan los scripts de modo
PLAN_TXT=""; PLAN_TOTAL=0; RES_TXT=""; RES_EST=0; ULTIMA_DUR=0; EST_CLAUDE=0; T_GLOBAL_INI="$(date +%s)"

plan_add() { # descripción segundos [nota]
  PLAN_TXT="$PLAN_TXT$(printf '  %s %14s  %s' "$(pad "$1" 48)" "$(fmt_dur "$2")" "${3:-}")"$'\n'
  PLAN_TOTAL=$(( PLAN_TOTAL + $2 ))
}

plan_mostrar() {
  titulo "Plan y tiempos estimados"
  printf '  %-48s %14s\n' "Fase" "Estimado"
  printf '%s' "$PLAN_TXT"
  printf '  %-48s %14s\n' "TOTAL" "$(fmt_dur "$PLAN_TOTAL")"
  info "Hora aproximada de fin: $(hora_dentro_de "$PLAN_TOTAL")  ·  (*) basado en tus ejecuciones anteriores"
}

# medir <clave_historial|""> <descripción> <estimado> comando... (en el shell actual)
medir() {
  local k="$1" d="$2" e="$3" t0 rc dur; shift 3
  t0="$(date +%s)"
  "$@"; rc=$?
  dur=$(( $(date +%s) - t0 )); export ULTIMA_DUR="$dur"
  RES_TXT="$RES_TXT$(printf '  %s %12s %12s' "$(pad "$d" 48)" "$(fmt_dur "$e")" "$(fmt_dur "$dur")")"$'\n'
  RES_EST=$(( RES_EST + e ))
  [ "$rc" -eq 0 ] && [ -n "$k" ] && registrar_tiempo "$k" "$dur"
  return "$rc"
}

resumen_tiempos() { # fichero donde guardarlo
  local total=$(( $(date +%s) - T_GLOBAL_INI )) f="$1"
  [ -n "$RES_TXT" ] || return 0
  mkdir -p "$(dirname "$f")"
  {
    printf '  %-48s %12s %12s\n' "Fase" "Estimado" "Real"
    printf '%s' "$RES_TXT"
    printf '  %-48s %12s %12s\n' "TOTAL (incluye preparación y esperas)" "$(fmt_dur "$RES_EST")" "$(fmt_dur "$total")"
  } > "$f"
  titulo "Tiempos: estimado / real"
  cat "$f"
  info "Guardado en ${f#"$PROJECT_DIR"/}. Las próximas estimaciones tendrán en cuenta estos tiempos."
}

marca_hist() { estimacion_aprendida "$1" && echo "(*)"; }

# Estimación de la fase de Claude: auditoría por requisitos o corrección por fallos
estimar_fase_claude() { # tipo(auditar|corregir) cantidad -> segundos
  local por
  if [ "$1" = "corregir" ]; then por="$(estimar claude_por_bug)"; else por="$(estimar claude_por_req)"; fi
  echo $(( por * $2 ))
}

contar_fallos() { # "todos" | "BUG-001 BUG-002"
  if [ "$1" = "todos" ]; then
    grep -oE 'BUG-[0-9]+' "$AUDIT_DIR/INFORME_AUDITORIA.md" 2>/dev/null | sort -u | wc -l | tr -d ' '
  else
    echo "$1" | wc -w | tr -d ' '
  fi
}

plan_fase_claude() { # tipo cantidad etiqueta -> añade la fase al plan y deja EST_CLAUDE
  local tipo="$1" n="$2" et="$3" min max clave
  [ "$tipo" = "corregir" ] && clave=claude_por_bug || clave=claude_por_req
  EST_CLAUDE="$(estimar_fase_claude "$tipo" "$n")"; min=$(( EST_CLAUDE * 6 / 10 )); max=$(( EST_CLAUDE * 15 / 10 ))
  plan_add "Claude Code: $et" "$EST_CLAUDE" "entre $(fmt_dur "$min") y $(fmt_dur "$max") $(marca_hist "$clave")"
}

# ---------------------------------------------------------------------
#  Claude Code
# ---------------------------------------------------------------------
comprobar_claude() {
  command -v claude >/dev/null 2>&1 && return 0
  error "Claude Code no está instalado (o no está en el PATH)."
  echo "  macOS / Linux / WSL:  curl -fsSL https://claude.ai/install.sh | bash" >&2
  echo "  Windows PowerShell:   irm https://claude.ai/install.ps1 | iex" >&2
  echo "  Después abre una terminal nueva y vuelve a ejecutar este script." >&2
  return 1
}

# lanzar_claude <prompt> <desatendido 0|1> <opciones extra> <fichero_log>
lanzar_claude() {
  local prompt="$1" desat="$2" extra="$3" log="$4"
  comprobar_claude || exit 1
  cd "$PROJECT_DIR" || exit 1
  printf '%s\n' "$prompt" > "$AUDIT_DIR/evidencias/.ultimo_prompt.txt" 2>/dev/null || true
  if [ "$desat" = "1" ]; then
    titulo "Claude Code en modo desatendido"
    info "Claude trabajará sin preguntarte. Las acciones de la lista 'ask' de .claude/settings.json se le denegarán."
    info "Registro: $log"
    # shellcheck disable=SC2086
    claude -p "$prompt" --permission-mode acceptEdits $extra 2>&1 | tee "$log"
    info "Para seguir esa conversación: claude -p --continue \"tu mensaje\"  (o revisa el registro)"
  else
    titulo "Abriendo Claude Code"
    info "Claude empieza solo. Te pedirá permiso para las acciones sensibles; escribe /exit al terminar."
    # shellcheck disable=SC2086
    claude $extra "$prompt"
  fi
}

prompt_auditoria() { # modo sesiones requisitos automatica_hecha(0|1)
  local modo="$1" sesiones="${2//$PROJECT_DIR\//}" reqs="$3" hecha="$4" fich
  if [ "$modo" = "usb" ]; then fich="PROMPT_3_CLAUDE_CODE_USB.md"; else fich="PROMPT_2_CLAUDE_CODE_EMULADOR.md"; fi
  printf 'Haz la auditoría de esta app siguiendo auditoria/prompts/%s y las reglas de auditoria/CLAUDE_AUDITORIA.md.\n' "$fich"
  printf 'Dispositivo: %s (%s). Ya está arrancado y preparado; los scripts lo usan automáticamente.\n' "$DEVICE_SERIAL" "$modo"
  if [ "$hecha" = "1" ]; then
    printf 'La parte automática YA se ha ejecutado; NO la repitas. Evidencias: %s.\n' "$sesiones"
    printf 'Haz los pasos de lectura (configuración, especificaciones y código), revisa esas evidencias empezando por INDICE.md y resumen_automatico.txt, y continúa con la prueba exploratoria y el informe.\n'
  else
    printf 'La parte automática no se ha ejecutado: ejecútala tú con ejecutar_auditoria_automatica.sh %s%s.\n' "$modo" "$([ "$modo" = "emulador" ] && echo ' --no-arrancar')"
  fi
  [ -n "$reqs" ] && printf 'Limita la prueba exploratoria a estos requisitos: %s.\n' "$reqs"
  [ "$modo" = "usb" ] && printf 'Es un móvil real: respeta todas las reglas de seguridad y, al terminar, ejecuta 21_restaurar_dispositivo.sh.\n'
  printf 'Tiempos: antes de la prueba exploratoria publica un plan con el tiempo estimado de cada requisito y el total; mide el real de cada uno y recoge en el informe la sección Tiempos (incluido tiempos.txt de la parte automática).\n'
  printf 'Termina con auditoria/INFORME_AUDITORIA.md, auditoria/MATRIZ_TRAZABILIDAD.csv y un resumen breve.\n'
}

prompt_correccion() { # bugs
  printf 'Corrige y verifica estos fallos: %s. Sigue auditoria/prompts/PROMPT_4_CORREGIR_Y_VERIFICAR.md y las reglas de auditoria/CLAUDE_AUDITORIA.md.\n' "$1"
  printf 'Los pasos de cada fallo están en auditoria/INFORME_AUDITORIA.md. Dispositivo listo: %s.\n' "$DEVICE_SERIAL"
  printf 'Tiempos: antes de empezar estima cuánto llevará cada fallo; al terminar indica el real de cada uno en el informe.\n'
}

ultima_sesion() { tr -d '\r\n' < "$EVID_ROOT/.sesion_actual" 2>/dev/null; }

# Aprende cuánto tarda Claude por requisito o por fallo (solo sesiones de más de 2 minutos)
aprender_claude() { # tipo cantidad duracion
  [ "${2:-0}" -gt 0 ] && [ "${3:-0}" -gt 120 ] || return 0
  if [ "$1" = "corregir" ]; then registrar_tiempo claude_por_bug $(( $3 / $2 ))
  else registrar_tiempo claude_por_req $(( $3 / $2 )); fi
}
