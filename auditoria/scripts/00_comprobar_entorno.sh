#!/usr/bin/env bash
# 00_comprobar_entorno.sh — Comprueba que están instaladas las herramientas necesarias.
# Uso: bash auditoria/scripts/00_comprobar_entorno.sh
. "$(dirname "$0")/comun.sh"

faltan_oblig=0
comprobar() { # nombre obligatorio(si/no) comando_version
  local nombre="$1" oblig="$2" ruta
  if ruta="$(resolver_cmd "$nombre")"; then
    ok "$nombre -> $ruta"
  elif [ "$oblig" = "si" ]; then
    error "$nombre NO encontrado (obligatorio)"; faltan_oblig=$((faltan_oblig+1))
  else
    aviso "$nombre no encontrado (opcional)"
  fi
}

info "Sistema: $(uname -s) $(uname -m)"
if [ -n "$SDK_DIR" ]; then ok "Android SDK: $SDK_DIR"; else error "Android SDK no localizado (define ANDROID_HOME)"; faltan_oblig=$((faltan_oblig+1)); fi
if [ -f "$CONF_FILE" ]; then ok "Configuración: $CONF_FILE (APP_ID=${APP_ID:-sin definir})"; else aviso "Falta $CONF_FILE (cópialo de auditoria.env.ejemplo)"; fi

echo; info "Herramientas obligatorias"
comprobar adb si
comprobar java si
echo; info "Para el emulador"
comprobar emulator no
comprobar sdkmanager no
comprobar avdmanager no
echo; info "Análisis del APK"
comprobar apkanalyzer no
comprobar aapt2 no
comprobar apksigner no
comprobar jadx no
echo; info "Pruebas"
comprobar maestro no
[ -f "$PROJECT_DIR/gradlew" ] && ok "gradlew presente en el proyecto" || aviso "No hay gradlew en $PROJECT_DIR (no se podrán compilar ni ejecutar tests)"
echo; info "Empaquetado"
comprobar zip no
comprobar python3 no

if command -v java >/dev/null 2>&1; then
  echo; info "Java: $(java -version 2>&1 | head -n 1)"
fi
if command -v adb >/dev/null 2>&1; then
  echo; info "Dispositivos conectados:"; adb devices -l | tr -d '\r' | sed '1d;/^$/d;s/^/   /'
  adb devices | grep -q unauthorized && aviso "Hay un dispositivo NO autorizado: desbloquea el móvil y acepta la depuración USB."
fi
if [ -d "$SDK_DIR/system-images" ]; then
  echo; info "Imágenes de sistema instaladas:"; find "$SDK_DIR/system-images" -mindepth 3 -maxdepth 3 -type d 2>/dev/null | sed "s#$SDK_DIR/system-images/#   #"
fi
if command -v emulator >/dev/null 2>&1; then
  echo; info "Emuladores (AVD) creados:"; emulator -list-avds 2>/dev/null | sed 's/^/   /'
fi

echo
if [ "$faltan_oblig" -gt 0 ]; then error "Faltan $faltan_oblig herramientas obligatorias."; exit 1; fi
ok "Entorno listo para auditar."
