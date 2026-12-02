#!/usr/bin/env bash
# 39_maestro.sh — Ejecuta los flujos de prueba de extremo a extremo escritos en YAML (Maestro).
# Uso: bash auditoria/scripts/39_maestro.sh [flujo.yaml | carpeta]   (por defecto auditoria/maestro/)
# Instalar Maestro: curl -fsSL "https://get.maestro.mobile.dev" | bash   (requiere Java 17+)
. "$(dirname "$0")/comun.sh"
requiere_config
seleccionar_dispositivo
command -v maestro >/dev/null 2>&1 || PATH="$HOME/.maestro/bin:$PATH"
command -v maestro >/dev/null 2>&1 || morir "Maestro no instalado: curl -fsSL \"https://get.maestro.mobile.dev\" | bash"
S="$(sesion_actual)"; OUT="$S/maestro"; mkdir -p "$OUT"
OBJ="${1:-$AUDIT_DIR/maestro}"

marca_logcat "PRUEBA maestro $OBJ"
info "Ejecutando flujos Maestro: $OBJ"
cd "$OUT" || exit 1   # las capturas takeScreenshot se guardan aquí
if maestro --device "$DEVICE_SERIAL" test "$OBJ" \
     -e APP_ID="$APP_ID" -e TEST_USER="$TEST_USER" -e TEST_PASSWORD="$TEST_PASSWORD" \
     --format junit --output "$OUT/maestro_junit.xml" 2>&1 | tee "$OUT/maestro_salida.txt"; then
  ok "Todos los flujos Maestro pasaron"
else
  error "Algún flujo Maestro falló (ver $OUT/maestro_salida.txt)"
fi
[ -d "$HOME/.maestro/tests" ] && info "Capturas y registros de fallos de Maestro: $HOME/.maestro/tests/ (la carpeta más reciente)"
