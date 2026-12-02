#!/usr/bin/env bash
# 01_preparar_paquete_chat.sh — Empaqueta lo necesario para auditar en un chat de Claude:
#   código fuente (sin carpetas de compilación ni secretos), APK, especificaciones,
#   mapping.txt (si existe), evidencias manuales y un inventario del proyecto.
# Uso: bash auditoria/scripts/01_preparar_paquete_chat.sh [--sin-apk]
. "$(dirname "$0")/comun.sh"

INCLUIR_APK=1
[ "${1:-}" = "--sin-apk" ] && INCLUIR_APK=0

TS="$(marca_tiempo)"
SALIDA_DIR="$AUDIT_DIR/paquete_chat"
STAGE="$SALIDA_DIR/tmp_$TS"
NOMBRE="paquete_auditoria_$TS"
mkdir -p "$STAGE/$NOMBRE"/{codigo,apk,especificaciones,evidencias_manuales}
DEST="$STAGE/$NOMBRE"
LISTA="$STAGE/lista.txt"

cd "$PROJECT_DIR" || morir "No puedo entrar en $PROJECT_DIR"

# 1) Lista de ficheros del código fuente
if git rev-parse --is-inside-work-tree >/dev/null 2>&1; then
  info "Repositorio git detectado: uso git ls-files (respeta .gitignore)"
  git ls-files --cached --others --exclude-standard > "$LISTA.bruta"
else
  info "Sin git: recorro el proyecto excluyendo carpetas de compilación"
  find . -type f \
    -not -path '*/build/*' -not -path '*/.gradle/*' -not -path '*/.idea/*' \
    -not -path '*/.git/*' -not -path '*/.cxx/*' -not -path '*/node_modules/*' \
    -not -path './auditoria/evidencias/*' -not -path './auditoria/paquete_chat/*' \
    | sed 's#^\./##' > "$LISTA.bruta"
fi

# 2) Excluir secretos y binarios pesados
grep -Ev '(^|/)(local\.properties|keystore\.properties|secrets\.properties|\.env)$|\.(jks|keystore|p12|pem|key|apk|aab|so|zip)$|^auditoria/' \
  "$LISTA.bruta" > "$LISTA" || true
EXCLUIDOS="$(comm -23 <(sort "$LISTA.bruta") <(sort "$LISTA") | grep -E '\.(jks|keystore|p12|pem|key)$|properties$|\.env$' || true)"
[ -n "$EXCLUIDOS" ] && aviso "Excluidos por posible contenido secreto:" && printf '   %s\n' $EXCLUIDOS
grep -q 'google-services.json' "$LISTA" && aviso "Se incluye google-services.json. Si no quieres compartir sus claves, bórralo de $DEST/codigo antes de subir."

# 3) Copiar código manteniendo la estructura
tar -cf - -T "$LISTA" 2>/dev/null | tar -xf - -C "$DEST/codigo"
ok "Código copiado: $(wc -l < "$LISTA" | tr -d ' ') ficheros"

# 4) APK y mapping
if [ "$INCLUIR_APK" = "1" ]; then
  APK="$(localizar_apk)"
  if [ -n "$APK" ] && [ -f "$APK" ]; then cp "$APK" "$DEST/apk/"; ok "APK: $(basename "$APK")"
  else aviso "No encuentro el APK (compila con ./gradlew assemble$GRADLE_VARIANT o define APK_PATH)"; fi
fi
MAP="$(ls -t "$GRADLE_MODULE"/build/outputs/mapping/*/mapping.txt 2>/dev/null | head -n 1 || true)"
[ -n "$MAP" ] && cp "$MAP" "$DEST/apk/" && ok "mapping.txt incluido (para descifrar trazas ofuscadas)"

# 5) Especificaciones y evidencias que hayas reunido a mano
cp -R "$AUDIT_DIR/especificaciones/." "$DEST/especificaciones/" 2>/dev/null || true
[ -d "$AUDIT_DIR/evidencias_manuales" ] && cp -R "$AUDIT_DIR/evidencias_manuales/." "$DEST/evidencias_manuales/"
# Resultados del análisis estático hecho en tu ordenador (lo pasa auditar_chat.sh)
if [ -n "${PAQUETE_EXTRA_DIR:-}" ] && [ -d "$PAQUETE_EXTRA_DIR" ]; then
  mkdir -p "$DEST/analisis_estatico" && cp -R "$PAQUETE_EXTRA_DIR/." "$DEST/analisis_estatico/"
  rm -f "$DEST/analisis_estatico/"*.apk
  ok "Incluido el análisis estático del APK"
fi

# 6) Inventario
{
  echo "INVENTARIO DEL PROYECTO — $(date)"
  echo "APP_ID: ${APP_ID:-no definido}   Variante: $GRADLE_VARIANT   Módulo: $GRADLE_MODULE"
  echo; echo "== Ficheros de build =="
  for f in settings.gradle settings.gradle.kts build.gradle build.gradle.kts "$GRADLE_MODULE/build.gradle" "$GRADLE_MODULE/build.gradle.kts" gradle/libs.versions.toml gradle/wrapper/gradle-wrapper.properties; do
    [ -f "$f" ] && echo "  $f"
  done
  echo; echo "== Recuento por tipo =="
  sed -n 's/.*\.\([A-Za-z0-9]*\)$/\1/p' "$LISTA" | sort | uniq -c | sort -rn | head -n 15
  if git rev-parse --is-inside-work-tree >/dev/null 2>&1; then
    echo; echo "== Últimos commits =="; git log --oneline -n 20 2>/dev/null
    echo; echo "== Cambios sin commit =="; git status --short 2>/dev/null
  fi
} > "$DEST/INVENTARIO.txt"

# 7) Comprimir
cd "$STAGE" || exit 1
ZIP="$SALIDA_DIR/$NOMBRE.zip"
if command -v zip >/dev/null 2>&1; then
  zip -qr "$ZIP" "$NOMBRE"
elif command -v python3 >/dev/null 2>&1; then
  python3 -m zipfile -c "$ZIP" "$NOMBRE"
elif command -v python >/dev/null 2>&1; then
  python -m zipfile -c "$ZIP" "$NOMBRE"
elif command -v powershell.exe >/dev/null 2>&1; then
  powershell.exe -NoProfile -Command "Compress-Archive -Path '$NOMBRE' -DestinationPath '$(cygpath -w "$ZIP" 2>/dev/null || echo "$ZIP")'"
else
  ZIP="$SALIDA_DIR/$NOMBRE.tar.gz"; tar -czf "$ZIP" "$NOMBRE"
fi
cd "$PROJECT_DIR" && rm -rf "$STAGE"

TAM="$(du -h "$ZIP" | cut -f1)"
ok "Paquete listo: $ZIP ($TAM)"
info "Adjúntalo al chat junto con el prompt auditoria/prompts/PROMPT_1_CHAT.md"
info "Si el chat rechaza el tamaño, genera otro con --sin-apk y adjunta el APK por separado."
