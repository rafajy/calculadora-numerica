#!/usr/bin/env bash
# 38_tests_gradle.sh — Compila y ejecuta los tests del proyecto y el análisis lint.
# Uso: bash auditoria/scripts/38_tests_gradle.sh [compilar|unit|lint|instrumentados|todos]
#   instrumentados necesita un emulador o móvil conectado.
. "$(dirname "$0")/comun.sh"
cd "$PROJECT_DIR" || exit 1
[ -f ./gradlew ] || morir "No hay gradlew en $PROJECT_DIR"
chmod +x ./gradlew 2>/dev/null || true
S="$(sesion_actual)"; OUT="$S/tests"; mkdir -p "$OUT"
M=":$GRADLE_MODULE"; V="$GRADLE_VARIANT"
QUE="${1:-todos}"
declare -a RESUMEN=()

tarea() { # nombre tarea_gradle
  local n="$1" t="$2" log="$OUT/gradle_$1.txt"
  info "Ejecutando ./gradlew $t ..."
  if ./gradlew "$t" --continue --console=plain > "$log" 2>&1; then
    ok "$n: correcto"; RESUMEN+=("$n: OK")
  else
    error "$n: FALLÓ (ver $log)"; RESUMEN+=("$n: FALLO")
    grep -E 'FAILED|error:|e: |Exception|What went wrong' "$log" | head -n 25
  fi
}

case "$QUE" in
  compilar)       tarea compilar "$M:assemble$V" ;;
  unit)           tarea unit "$M:test${V}UnitTest" ;;
  lint)           tarea lint "$M:lint$V" ;;
  instrumentados) seleccionar_dispositivo; tarea instrumentados "$M:connected${V}AndroidTest" ;;
  todos)
    tarea compilar "$M:assemble$V"
    tarea unit "$M:test${V}UnitTest"
    tarea lint "$M:lint$V"
    if [ -n "$(listar_dispositivos_listos)" ] && [ -d "$GRADLE_MODULE/src/androidTest" ]; then
      seleccionar_dispositivo; tarea instrumentados "$M:connected${V}AndroidTest"
    else
      info "Tests instrumentados omitidos (sin dispositivo o sin carpeta src/androidTest)"
    fi ;;
  *) sed -n '2,4p' "$0"; exit 1 ;;
esac

# Copiar informes
for d in "$GRADLE_MODULE/build/reports" "$GRADLE_MODULE/build/test-results" "$GRADLE_MODULE/build/outputs/androidTest-results"; do
  [ -d "$d" ] && mkdir -p "$OUT/$(basename "$d")" && cp -R "$d/." "$OUT/$(basename "$d")/" 2>/dev/null
done
# Resumen de tests unitarios a partir de los XML JUnit
if ls "$OUT"/test-results/*/*.xml >/dev/null 2>&1; then
  TOT=0; FAL=0
  for x in "$OUT"/test-results/*/*.xml; do
    t="$(grep -o 'tests="[0-9]*"' "$x" | head -n 1 | tr -cd '0-9')"; f="$(grep -o 'failures="[0-9]*"' "$x" | head -n 1 | tr -cd '0-9')"
    TOT=$((TOT+${t:-0})); FAL=$((FAL+${f:-0}))
  done
  RESUMEN+=("Tests unitarios: $TOT ejecutados, $FAL fallidos")
fi
echo; printf '  %s\n' "${RESUMEN[@]}" | tee "$OUT/resumen_tests.txt"
info "Informes HTML en $OUT/reports (lint-results-*.html, tests/...)"
