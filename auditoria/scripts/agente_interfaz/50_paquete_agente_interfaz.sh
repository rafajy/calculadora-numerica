#!/usr/bin/env bash
# Genera paquete_agente_interfaz/: todo lo que necesita un agente externo para proponer mejoras de la interfaz.
#   --capturar   recorre la app en un emulador (CapturasParaAgenteTest, 60–90 min) antes de armar el paquete
# Emulador: ANDROID_SERIAL (por omisión emulator-5562; hace falta Android 8+ para las capturas).
set -euo pipefail
RAIZ="$(git -C "$(dirname "$0")" rev-parse --show-toplevel)"
AQUI="$RAIZ/auditoria/scripts/agente_interfaz"
SALIDA="$RAIZ/paquete_agente_interfaz"
ORIGEN="$RAIZ/app/build/outputs/connected_android_test_additional_output/debugAndroidTest/connected"
export JAVA_HOME="${JAVA_HOME:-$HOME/.local/share/jdks/temurin-21.0.13+9}"

if [[ "${1:-}" == "--capturar" ]]; then
    export ANDROID_SERIAL="${ANDROID_SERIAL:-emulator-5562}"
    rm -rf "$RAIZ/app/build/outputs/connected_android_test_additional_output"
    (cd "$RAIZ" && ./gradlew :app:connectedDebugAndroidTest --console=plain -q \
        -Pandroid.testInstrumentationRunnerArguments.class=es.rafael.calcnumerica.nativa.CapturasParaAgenteTest \
        -Pandroid.testInstrumentationRunnerArguments.capturas=si) || echo "aviso: la prueba de capturas terminó con fallos (ver fallos_captura.txt)"
    (cd "$RAIZ" && ./gradlew assembleMedicion --console=plain -q) || true
fi

AGENTE="$(find "$ORIGEN" -maxdepth 2 -type d -name agente 2>/dev/null | head -1)"
# Sin capturas en build/ (las borra cualquier otra tanda de pruebas instrumentadas), se reutilizan las del paquete anterior.
if [[ ( -z "$AGENTE" || ! -f "$AGENTE/indice.tsv" ) && -f "$SALIDA/indice_capturas.tsv" ]]; then
    TEMPORAL="$(mktemp -d)"
    trap 'rm -rf "$TEMPORAL"' EXIT
    AGENTE="$TEMPORAL/agente"
    mkdir -p "$AGENTE"
    cp -r "$SALIDA/capturas" "$SALIDA/arboles" "$AGENTE/"
    cp "$SALIDA/indice_capturas.tsv" "$AGENTE/indice.tsv"
    echo "Reutilizo las capturas del paquete anterior"
fi
[[ -n "$AGENTE" && -f "$AGENTE/indice.tsv" ]] || { echo "No hay capturas: ejecuta con --capturar" >&2; exit 1; }
python3 -I "$AQUI/armar_paquete.py" "$RAIZ" "$SALIDA" "$AGENTE"
echo "Paquete en $SALIDA"
