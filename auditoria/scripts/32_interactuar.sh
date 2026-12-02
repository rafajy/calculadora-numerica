#!/usr/bin/env bash
# 32_interactuar.sh — "Las manos" de Claude: toca, escribe, desliza y pulsa teclas.
# Uso:
#   32_interactuar.sh texto "Iniciar sesión"   toca el elemento cuyo texto coincide (parcial, sin mayúsculas)
#   32_interactuar.sh id    "btn_login"         toca por resource-id (vale el final del id)
#   32_interactuar.sh desc  "Atrás"             toca por content-description (accesibilidad)
#   32_interactuar.sh xy    540 1650            toca en coordenadas
#   32_interactuar.sh largo 540 1650            pulsación larga
#   32_interactuar.sh escribir "hola mundo"     escribe en el campo con foco
#   32_interactuar.sh borrar [n]                borra n caracteres (por defecto 40)
#   32_interactuar.sh tecla  BACK|HOME|ENTER|TAB|APP_SWITCH|<KEYCODE>
#   32_interactuar.sh deslizar arriba|abajo|izquierda|derecha
#   32_interactuar.sh esperar <segundos>
#   32_interactuar.sh abrir                     abre (o trae al frente) la app
#   32_interactuar.sh enlace "miapp://ruta"     abre un deep link
# Añade --captura al final para guardar el estado después de la acción.
. "$(dirname "$0")/comun.sh"
seleccionar_dispositivo

CAPTURA=0
ARGS=()
for a in "$@"; do [ "$a" = "--captura" ] && CAPTURA=1 || ARGS+=("$a"); done
set -- "${ARGS[@]}"
ACCION="${1:-}"; shift || true

TAM="$(sh_ wm size | awk '{print $NF}' | tail -n 1)"; ANCHO="${TAM%x*}"; ALTO="${TAM#*x}"

tocar_elemento() {
  local modo="$1" valor="$2" tmp pos
  tmp="$(mktemp)"
  volcar_ui "$tmp" || { rm -f "$tmp"; morir "No pude leer la pantalla (uiautomator). Usa 'xy'."; }
  pos="$(buscar_elemento "$tmp" "$modo" "$valor")"
  rm -f "$tmp"
  [ -n "$pos" ] || morir "No hay ningún elemento con $modo='$valor' en pantalla. Ejecuta 31_capturar_estado.sh para ver la lista."
  # shellcheck disable=SC2086
  adb shell input tap $pos && ok "Tocado $modo='$valor' en ($pos)"
}

marca_logcat "ACCION $ACCION $*"
case "$ACCION" in
  texto|id|desc) tocar_elemento "$ACCION" "${1:?Falta el valor}" ;;
  xy)    adb shell input tap "${1:?x}" "${2:?y}" && ok "Tocado ($1,$2)" ;;
  largo) adb shell input swipe "${1:?x}" "${2:?y}" "$1" "$2" 1200 && ok "Pulsación larga ($1,$2)" ;;
  escribir)
    T="${1:?Falta el texto}"
    if ! es_ascii "$T"; then
      if adb shell ime list -s 2>/dev/null | grep -q adbkeyboard; then
        adb shell am broadcast -a ADB_INPUT_TEXT --es msg "\"$T\"" >/dev/null && ok "Escrito (ADBKeyBoard): $T"
      else
        aviso "El texto tiene caracteres no ASCII (ñ, tildes, emojis). 'adb input' no los admite."
        aviso "Instala ADBKeyBoard y actívalo como teclado, o usa datos de prueba sin tildes."
        T="$(printf '%s' "$T" | sed -e 's/á/a/g; s/à/a/g; s/ä/a/g; s/é/e/g; s/è/e/g; s/ë/e/g; s/í/i/g; s/ì/i/g; s/ï/i/g; s/ó/o/g; s/ò/o/g; s/ö/o/g; s/ú/u/g; s/ù/u/g; s/ü/u/g; s/ñ/n/g; s/ç/c/g; s/Á/A/g; s/À/A/g; s/Ä/A/g; s/É/E/g; s/È/E/g; s/Ë/E/g; s/Í/I/g; s/Ì/I/g; s/Ï/I/g; s/Ó/O/g; s/Ò/O/g; s/Ö/O/g; s/Ú/U/g; s/Ù/U/g; s/Ü/U/g; s/Ñ/N/g; s/Ç/C/g' | LC_ALL=C tr -cd ' -~')"
        aviso "Se escribirá la versión sin tildes: $T"
        adb shell input text "$(escapar_input "$T")" && ok "Escrito: $T"
      fi
    else
      adb shell input text "$(escapar_input "$T")" && ok "Escrito: $T"
    fi ;;
  borrar)
    n="${1:-40}"; adb shell input keyevent KEYCODE_MOVE_END
    k=""; for _ in $(seq 1 "$n"); do k="$k KEYCODE_DEL"; done
    # shellcheck disable=SC2086
    adb shell input keyevent $k && ok "Borrados $n caracteres" ;;
  tecla)
    K="${1:?Falta la tecla}"; case "$K" in KEYCODE_*|[0-9]*) ;; *) K="KEYCODE_$K";; esac
    adb shell input keyevent "$K" && ok "Tecla $K" ;;
  deslizar)
    cx=$((ANCHO/2)); cy=$((ALTO/2)); dx=$((ANCHO*35/100)); dy=$((ALTO*30/100))
    case "${1:?arriba|abajo|izquierda|derecha}" in
      arriba)    adb shell input swipe $cx $((cy+dy)) $cx $((cy-dy)) 300 ;;   # contenido sube (scroll hacia abajo)
      abajo)     adb shell input swipe $cx $((cy-dy)) $cx $((cy+dy)) 300 ;;
      izquierda) adb shell input swipe $((cx+dx)) $cy $((cx-dx)) $cy 300 ;;
      derecha)   adb shell input swipe $((cx-dx)) $cy $((cx+dx)) $cy 300 ;;
      *) morir "Dirección no válida" ;;
    esac && ok "Deslizado $1" ;;
  esperar) sleep "${1:-2}"; ok "Esperados ${1:-2} s" ;;
  abrir)   lanzar_app 2; app_viva && ok "App abierta" || error "La app no está en marcha" ;;
  enlace)  adb shell am start -W -a android.intent.action.VIEW -d "\"${1:?Falta la URL}\"" "$APP_ID" | tr -d '\r' | tail -n 3 ;;
  *) sed -n '2,20p' "$0"; exit 1 ;;
esac

sleep 1
if [ "$CAPTURA" = "1" ]; then bash "$(dirname "$0")/31_capturar_estado.sh" "tras_$ACCION"; fi
app_viva || error "¡La app ya no está en marcha tras la acción! Revisa: adb logcat -b crash -d"
