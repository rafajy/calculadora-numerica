#!/usr/bin/env bash
# 02_analisis_estatico.sh — Analiza el APK sin ejecutarlo (manifest, permisos, firma,
# versiones de SDK, componentes exportados) y busca patrones de riesgo en el código.
# Uso: bash auditoria/scripts/02_analisis_estatico.sh [ruta.apk]
. "$(dirname "$0")/comun.sh"

APK="${1:-$(localizar_apk)}"
[ -n "$APK" ] && [ -f "$APK" ] || morir "No encuentro el APK. Compila (./gradlew assemble$GRADLE_VARIANT) o pásalo como argumento."
S="$(sesion_actual)"; OUT="$S/estatico"; mkdir -p "$OUT"
H="$OUT/hallazgos_estaticos.txt"; : > "$H"
hallazgo() { echo "- $*" >> "$H"; }

info "APK: $APK ($(du -h "$APK" | cut -f1))"
cp "$APK" "$OUT/" 2>/dev/null || true

APKANALYZER="$(resolver_cmd apkanalyzer || true)"
AAPT2="$(resolver_cmd aapt2 || true)"
APKSIGNER="$(resolver_cmd apksigner || true)"
MANIFEST="$OUT/AndroidManifest.xml"

if [ -n "$APKANALYZER" ]; then
  "$APKANALYZER" apk summary "$APK"              > "$OUT/resumen.txt" 2>&1
  "$APKANALYZER" manifest print "$APK"           > "$MANIFEST" 2>&1
  "$APKANALYZER" manifest permissions "$APK"     > "$OUT/permisos.txt" 2>&1
  {
    echo "minSdk: $("$APKANALYZER" manifest min-sdk "$APK" 2>/dev/null)"
    echo "targetSdk: $("$APKANALYZER" manifest target-sdk "$APK" 2>/dev/null)"
    echo "versionName: $("$APKANALYZER" manifest version-name "$APK" 2>/dev/null)"
    echo "versionCode: $("$APKANALYZER" manifest version-code "$APK" 2>/dev/null)"
    echo "debuggable: $("$APKANALYZER" manifest debuggable "$APK" 2>/dev/null)"
    echo "Tamaño descarga estimado: $("$APKANALYZER" apk download-size -h "$APK" 2>/dev/null)"
  } > "$OUT/versiones.txt"
  ok "Manifest, permisos y versiones extraídos con apkanalyzer"
elif [ -n "$AAPT2" ]; then
  "$AAPT2" dump badging "$APK"     > "$OUT/resumen.txt" 2>&1
  "$AAPT2" dump xmltree --file AndroidManifest.xml "$APK" > "$MANIFEST" 2>&1
  grep -E "uses-permission" "$OUT/resumen.txt" > "$OUT/permisos.txt" || true
  ok "Manifest extraído con aapt2 (formato árbol)"
else
  aviso "Ni apkanalyzer ni aapt2 disponibles: instala Android SDK Command-line Tools / Build-Tools."
fi

if [ -n "$APKSIGNER" ]; then
  "$APKSIGNER" verify --verbose --print-certs "$APK" > "$OUT/firma.txt" 2>&1 \
    && ok "Firma verificada" || { aviso "La verificación de firma falló (ver firma.txt)"; hallazgo "Firma del APK no verificable: revisar firma.txt"; }
  grep -qi "CN=Android Debug" "$OUT/firma.txt" && hallazgo "APK firmado con certificado de DEPURACIÓN (normal en debug; inaceptable para publicar)."
fi

if command -v jadx >/dev/null 2>&1; then
  info "Decompilando con jadx (puede tardar)..."
  jadx -q -d "$OUT/jadx" "$APK" >/dev/null 2>&1 && ok "Código decompilado en $OUT/jadx" || aviso "jadx terminó con errores (normal en parte del código)"
fi

# --- Heurísticas sobre el manifest -----------------------------------
if [ -s "$MANIFEST" ]; then
  grep -q 'debuggable="true"\|debuggable.*=.*0xffffffff' "$MANIFEST" && hallazgo "android:debuggable=true (aceptable solo en builds de depuración)."
  grep -q 'allowBackup="true"\|allowBackup.*0xffffffff' "$MANIFEST" && hallazgo "android:allowBackup=true: los datos de la app pueden copiarse con adb backup / copia en la nube. Revisar si guarda datos sensibles."
  grep -q 'usesCleartextTraffic="true"\|usesCleartextTraffic.*0xffffffff' "$MANIFEST" && hallazgo "usesCleartextTraffic=true: se permite HTTP sin cifrar."
  grep -q 'networkSecurityConfig' "$MANIFEST" || hallazgo "Sin networkSecurityConfig declarado (revisar política de tráfico en claro si minSdk < 28)."
  N_EXP="$(grep -c 'exported="true"' "$MANIFEST" || true)"
  [ "${N_EXP:-0}" -gt 1 ] && hallazgo "$N_EXP componentes con exported=true: comprobar que cada uno lo necesita y valida sus Intents."
  grep -q 'android.permission.READ_EXTERNAL_STORAGE\|WRITE_EXTERNAL_STORAGE' "$MANIFEST" && hallazgo "Usa permisos de almacenamiento heredados: en Android 13+ no se conceden; comprobar alternativa (Photo Picker / MediaStore)."
fi

# --- Patrones de riesgo en el código fuente ---------------------------
SRC="$PROJECT_DIR/$GRADLE_MODULE/src"
if [ -d "$SRC" ]; then
  R="$OUT/patrones_codigo.txt"
  SECRETOS="$(grep -rniEI --include='*.kt' --include='*.java' --include='*.xml' --include='*.json' \
      '(api[_-]?key|secret|password|passwd|token)[[:space:]]*[:=][[:space:]]*["'"'"'][^"'"'"']{6,}' "$SRC" 2>/dev/null | head -n 50 || true)"
  [ -n "$SECRETOS" ] && hallazgo "Posibles secretos escritos en el código (ver patrones_codigo.txt)."
  {
    echo "== Posibles secretos en el código =="
    echo "$SECRETOS"
    echo; echo "== URLs http:// sin cifrar =="
    grep -rnEI --include='*.kt' --include='*.java' --include='*.xml' 'http://[a-zA-Z0-9]' "$SRC" 2>/dev/null | grep -v 'schemas.android.com\|www.w3.org' | head -n 50
    echo; echo "== Operaciones de red/disco que podrían ir en el hilo principal =="
    grep -rnE --include='*.kt' --include='*.java' 'runBlocking|\.execute\(\)|allowMainThreadQueries|Thread\.sleep' "$SRC" 2>/dev/null | head -n 50
    echo; echo "== Non-null asserts (!!) y casts inseguros (Kotlin) =="
    grep -rnE --include='*.kt' '!!|as [A-Z][A-Za-z]+[^?]' "$SRC" 2>/dev/null | grep -v '^\s*//' | head -n 80
    echo; echo "== Excepciones silenciadas =="
    grep -rnE --include='*.kt' --include='*.java' 'catch *\([^)]*\) *\{ *\}|catch *\(e: *(Exception|Throwable)\) *\{ *\}' "$SRC" 2>/dev/null | head -n 50
    echo; echo "== TODO / FIXME =="
    grep -rnE --include='*.kt' --include='*.java' 'TODO|FIXME|HACK' "$SRC" 2>/dev/null | head -n 50
    echo; echo "== Logs que podrían filtrar datos =="
    grep -rnE --include='*.kt' --include='*.java' 'Log\.[dviwe]\(.*(password|token|email|user)' "$SRC" 2>/dev/null | head -n 30
  } > "$R"
  N_HTTP="$(grep -rnEI --include='*.kt' --include='*.java' --include='*.xml' 'http://[a-zA-Z0-9]' "$SRC" 2>/dev/null | grep -vc 'schemas.android.com\|www.w3.org' || true)"
  [ "${N_HTTP:-0}" -gt 0 ] && hallazgo "$N_HTTP URLs http:// sin cifrar en el código (ver patrones_codigo.txt)."
  N_BANG="$(grep -rnoE --include='*.kt' '!!' "$SRC" 2>/dev/null | wc -l | tr -d ' ')"
  [ "${N_BANG:-0}" -gt 0 ] && hallazgo "$N_BANG usos de '!!' en Kotlin: cada uno es un posible NullPointerException."
  ok "Patrones de riesgo en el código: $R"
fi

echo; info "Hallazgos estáticos ($H):"
if [ -s "$H" ]; then cat "$H"; else echo "  (ninguno automático; revisar manualmente)"; fi
ok "Resultados en $OUT"
