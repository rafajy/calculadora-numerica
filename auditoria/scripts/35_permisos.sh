#!/usr/bin/env bash
# 35_permisos.sh — Prueba cómo responde la app cuando el usuario deniega permisos.
# Uso:
#   35_permisos.sh listar                  permisos en tiempo de ejecución y su estado
#   35_permisos.sh probar-denegacion       revoca todos, abre la app, captura y restaura el estado original
#   35_permisos.sh revocar <PERMISO>       p. ej. android.permission.CAMERA
#   35_permisos.sh conceder <PERMISO>
# Revocar un permiso reinicia el proceso de la app: es el comportamiento normal de Android.
. "$(dirname "$0")/comun.sh"
requiere_config
seleccionar_dispositivo
S="$(sesion_actual)"; OUT="$S/permisos"; mkdir -p "$OUT"

listar() {
  sh_ dumpsys package "$APP_ID" | sed -n '/runtime permissions:/,/^ *[A-Za-z ]*:$/p' \
    | grep -E '^[[:space:]]+[a-zA-Z0-9_.]+: granted=' | sed -E 's/^[[:space:]]+//; s/, flags=.*//' | sort -u
}

case "${1:-listar}" in
  listar)
    L="$(listar)"; [ -n "$L" ] && echo "$L" | tee "$OUT/permisos_estado.txt" || info "La app no declara permisos peligrosos (o no está instalada)." ;;
  revocar)  adb shell pm revoke "$APP_ID" "${2:?Falta el permiso}" && ok "Revocado $2" ;;
  conceder) adb shell pm grant  "$APP_ID" "${2:?Falta el permiso}" && ok "Concedido $2" ;;
  probar-denegacion)
    ORIG="$OUT/permisos_originales.txt"; listar > "$ORIG"
    [ -s "$ORIG" ] || { info "No hay permisos en tiempo de ejecución que probar."; exit 0; }
    c0="$(contar_crashes)"; marca_logcat "PRUEBA permisos_denegados"
    while IFS=: read -r perm _; do adb shell pm revoke "$APP_ID" "$perm" >/dev/null 2>&1; done < "$ORIG"
    # Quitar la marca "no volver a preguntar" solo de esta app (Android 11+; si falla, no pasa nada)
    while IFS=: read -r perm _; do
      adb shell pm clear-permission-flags "$APP_ID" "$perm" user-set user-fixed >/dev/null 2>&1 || true
    done < "$ORIG"
    lanzar_app 4
    bash "$(dirname "$0")/31_capturar_estado.sh" permisos_denegados_inicio | head -n 1
    info "La app debería pedir el permiso con una explicación o funcionar en modo limitado, nunca cerrarse."
    if [ "$(contar_crashes)" -gt "$c0" ]; then
      error "Cierre inesperado con permisos denegados"; adb logcat -b crash -d | tr -d '\r' | tail -n 40 > "$OUT/crash_permisos.txt"
    else ok "Sin cierres inesperados al arrancar sin permisos"; fi
    info "Para probar cada función que usa un permiso, navega a ella ahora (32_interactuar.sh) y después ejecuta: 35_permisos.sh restaurar"
    ;;
  restaurar)
    ORIG="$OUT/permisos_originales.txt"; [ -f "$ORIG" ] || morir "No hay estado original guardado."
    while IFS= read -r linea; do
      perm="${linea%%:*}"
      case "$linea" in *granted=true*) adb shell pm grant "$APP_ID" "$perm" >/dev/null 2>&1 ;; *) adb shell pm revoke "$APP_ID" "$perm" >/dev/null 2>&1 ;; esac
    done < "$ORIG"
    ok "Permisos restaurados al estado original" ;;
  *) sed -n '2,8p' "$0"; exit 1 ;;
esac
