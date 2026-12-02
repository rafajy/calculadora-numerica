#!/usr/bin/env bash
# =====================================================================
#  auditar_chat.sh — Prepara TODO para auditar en un chat de Claude, con UNA orden.
#
#  Hace, por este orden: configuración inicial (si falta), compilación del APK
#  si hace falta, análisis estático del APK (si tienes el SDK de Android),
#  paquete .zip con código, APK, especificaciones y evidencias, y el prompt
#  ya rellenado con los datos de tu app y copiado al portapapeles.
#  Después solo tienes que abrir un chat, adjuntar el .zip y pegar.
#
#  Uso:   bash auditoria/auditar_chat.sh [opciones]
#
#  Opciones:
#    --compilar        recompila el APK aunque ya exista
#    --sin-apk         no incluye el APK en el paquete (si pesa demasiado; adjúntalo aparte)
#    --sin-analisis    no hace el análisis estático previo
#    --segunda-ronda   empaqueta solo auditoria/evidencias_manuales/ (capturas, vídeos, logcat
#                      de tus pruebas en el móvil) con el prompt de la segunda ronda
#    --no-abrir        no abre la carpeta del paquete al terminar
#    --si              no hace preguntas: acepta los valores por defecto
#    -h, --ayuda       muestra esta ayuda
# =====================================================================
# shellcheck disable=SC1091
. "$(dirname "$0")/scripts/lib_modos.sh"
S_DIR="$AUDIT_DIR/scripts"
SALIDA="$AUDIT_DIR/paquete_chat"

COMPILAR=0; SIN_APK=0; SIN_ANALISIS=0; SEGUNDA=0; ABRIR=1
while [ $# -gt 0 ]; do
  case "$1" in
    --compilar) COMPILAR=1 ;;
    --sin-apk) SIN_APK=1 ;;
    --sin-analisis) SIN_ANALISIS=1 ;;
    --segunda-ronda) SEGUNDA=1 ;;
    --no-abrir) ABRIR=0 ;;
    --si|-y) SI_A_TODO=1 ;;
    -h|--ayuda|--help) sed -n '2,24p' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
    *) morir "Opción desconocida: $1 (usa --ayuda)" ;;
  esac
  shift
done

copiar_portapapeles() { # fichero
  local f="$1"
  if command -v pbcopy >/dev/null 2>&1; then pbcopy < "$f"
  elif command -v powershell.exe >/dev/null 2>&1; then
    local w; w="$(cygpath -w "$f" 2>/dev/null || wslpath -w "$f" 2>/dev/null || echo "$f")"
    powershell.exe -NoProfile -Command "Get-Content -Raw -Encoding UTF8 '$w' | Set-Clipboard" >/dev/null 2>&1
  elif command -v wl-copy >/dev/null 2>&1; then wl-copy < "$f"
  elif command -v xclip >/dev/null 2>&1; then xclip -selection clipboard < "$f"
  elif command -v xsel >/dev/null 2>&1; then xsel -b < "$f"
  else return 1; fi
}

abrir_carpeta() {
  [ "$ABRIR" = "1" ] && [ "$INTERACTIVO" = "1" ] || return 0
  if command -v open >/dev/null 2>&1 && [ "$(uname -s)" = "Darwin" ]; then open "$1"
  elif command -v explorer.exe >/dev/null 2>&1; then explorer.exe "$(cygpath -w "$1" 2>/dev/null || wslpath -w "$1" 2>/dev/null || echo "$1")" || true
  elif command -v xdg-open >/dev/null 2>&1; then xdg-open "$1" >/dev/null 2>&1 &
  fi
}

esc_sed() { printf '%s' "$1" | sed -e 's/[|&\\]/\\&/g'; }

entregar() { # zip prompt
  local zip="$1" pr="$2"
  titulo "Listo"
  ok "Paquete:  ${zip#"$PROJECT_DIR"/} ($(du -h "$zip" | cut -f1))"
  ok "Prompt:   ${pr#"$PROJECT_DIR"/}"
  if copiar_portapapeles "$pr"; then ok "El prompt está copiado en el portapapeles."; else info "Copia el prompt desde el fichero indicado."; fi
  echo
  echo "  Ahora:"
  echo "   1. Abre un chat nuevo en Claude (claude.ai o la app)."
  echo "   2. Adjunta el fichero $(basename "$zip")."
  echo "   3. Pega el prompt (Ctrl+V / Cmd+V) y envía."
  [ "$SIN_APK" = "1" ] && echo "   4. Adjunta también el APK: $(localizar_apk)"
  abrir_carpeta "$(dirname "$zip")"
}

mkdir -p "$SALIDA"

# ---------------------------------------------------------------- 2.ª ronda
if [ "$SEGUNDA" = "1" ]; then
  EM="$AUDIT_DIR/evidencias_manuales"
  [ -d "$EM" ] && [ -n "$(ls -A "$EM" 2>/dev/null)" ] || morir "Pon tus capturas, vídeos o logcat en auditoria/evidencias_manuales/ (con nombres que digan qué prueba son)."
  TS="$(marca_tiempo)"; Z="$SALIDA/segunda_ronda_$TS.zip"
  ( cd "$AUDIT_DIR" && if command -v zip >/dev/null 2>&1; then zip -qr "$Z" evidencias_manuales
    elif command -v python3 >/dev/null 2>&1; then python3 -m zipfile -c "$Z" evidencias_manuales
    else Z="${Z%.zip}.tar.gz"; tar -czf "$Z" evidencias_manuales; fi )
  [ -f "$Z" ] || Z="${Z%.zip}.tar.gz"
  PR="$SALIDA/PROMPT_SEGUNDA_RONDA_$TS.txt"
  awk '/^## Segunda ronda/{f=1} f && /^> /{sub(/^> /,""); print}' "$AUDIT_DIR/prompts/PROMPT_1_CHAT.md" > "$PR"
  printf '\nFicheros: %s\n' "$(cd "$EM" && find . -type f | sed 's#^\./##' | tr '\n' ' ')" >> "$PR"
  info "Usa el MISMO chat de la primera ronda."
  entregar "$Z" "$PR"; exit 0
fi

# ---------------------------------------------------------------- 1.ª ronda
preparar_proyecto chat

if [ "$SIN_APK" = "0" ] || [ "$SIN_ANALISIS" = "0" ]; then
  if [ -f "$PROJECT_DIR/gradlew" ] || [ -n "$(localizar_apk)" ]; then asegurar_apk "$COMPILAR"
  else aviso "No hay APK ni gradlew: el paquete irá sin APK."; SIN_APK=1; SIN_ANALISIS=1; fi
fi

EXTRA_DIR=""
if [ "$SIN_ANALISIS" = "0" ]; then
  if resolver_cmd apkanalyzer >/dev/null || resolver_cmd aapt2 >/dev/null; then
    titulo "Análisis estático del APK"
    nueva_sesion chat >/dev/null
    bash "$S_DIR/02_analisis_estatico.sh" && EXTRA_DIR="$(ultima_sesion)/estatico"
  else
    info "Sin herramientas del SDK (apkanalyzer/aapt2): Claude analizará el APK en el chat."
  fi
fi

titulo "Empaquetando"
OPC=(); [ "$SIN_APK" = "1" ] && OPC+=(--sin-apk)
PAQUETE_EXTRA_DIR="$EXTRA_DIR" bash "$S_DIR/01_preparar_paquete_chat.sh" "${OPC[@]}" || morir "No se pudo crear el paquete."
# shellcheck disable=SC2012
ZIP="$(ls -t "$SALIDA"/paquete_auditoria_* 2>/dev/null | head -n 1)"

# Prompt rellenado con los datos del proyecto
PR="$SALIDA/PROMPT_LISTO_$(marca_tiempo).txt"
awk '/^ROL$/{f=1} /^## Segunda ronda/{f=0} f{a[++n]=$0}
     END{while (n>0 && (a[n]=="" || a[n]=="---")) n--; for (i=1;i<=n;i++) print a[i]}' \
    "$AUDIT_DIR/prompts/PROMPT_1_CHAT.md" > "$PR.tmp"
STR="$PROJECT_DIR/$GRADLE_MODULE/src/main/res/values/strings.xml"
NOMBRE="$(sed -n 's/.*<string name="app_name"[^>]*>\([^<]*\)<.*/\1/p' "$STR" 2>/dev/null | head -n 1)"
VER="$(valor_gradle versionName)"; MIN="$(valor_gradle minSdk minSdkVersion)"; TGT="$(valor_gradle targetSdk targetSdkVersion)"
sed -i.bak \
  -e "s|^- App: .*|- App: $(esc_sed "${NOMBRE:-[nombre]}"), applicationId $(esc_sed "${APP_ID:-[applicationId]}"), versión $(esc_sed "${VER:-[versión]}").|" \
  -e "s|^- Dispositivos objetivo: .*|- Dispositivos objetivo: minSdk $(esc_sed "${MIN:-?}"), targetSdk $(esc_sed "${TGT:-?}") [añade si es para móviles, tabletas, orientación].|" \
  "$PR.tmp"
if [ -n "${BACKEND_PRUEBAS:-}" ] || { [ -n "${TEST_USER:-}" ] && [ "$TEST_USER" != "tester@ejemplo.com" ]; }; then
  sed -i.bak -e "s|^- Backend: .*|- Backend: $(esc_sed "${BACKEND_PRUEBAS:-sin backend}"). Usuario de prueba: $(esc_sed "${TEST_USER:-no aplica}") (contraseña en las especificaciones o pídemela).|" "$PR.tmp"
fi
rm -f "$PR.tmp.bak"; mv "$PR.tmp" "$PR"
grep -q '\[' "$PR" && info "Revisa los [corchetes] que quedan en el prompt antes de enviarlo."

entregar "$ZIP" "$PR"
echo
info "Cuando hayas hecho en el móvil las pruebas que Claude te pida, pon las evidencias en"
info "auditoria/evidencias_manuales/ y ejecuta: bash auditoria/auditar_chat.sh --segunda-ronda"
