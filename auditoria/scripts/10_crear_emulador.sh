#!/usr/bin/env bash
# 10_crear_emulador.sh — Descarga la imagen de sistema y crea el emulador (AVD) de auditoría.
# Uso: bash auditoria/scripts/10_crear_emulador.sh [API] [nombre_avd]
#   Ej.: bash auditoria/scripts/10_crear_emulador.sh 35            (usa AVD_NAME de la config)
#        bash auditoria/scripts/10_crear_emulador.sh 26 auditoria_api26   (versión mínima)
. "$(dirname "$0")/comun.sh"

API="${1:-$AVD_API}"
NOMBRE="${2:-$AVD_NAME}"
SDKMANAGER="$(resolver_cmd sdkmanager)" || morir "sdkmanager no encontrado. Instala 'Android SDK Command-line Tools (latest)' desde Android Studio > SDK Manager > SDK Tools."
AVDMANAGER="$(resolver_cmd avdmanager)" || morir "avdmanager no encontrado (va con las Command-line Tools)."

case "$(uname -m)" in
  arm64|aarch64) ABI="arm64-v8a" ;;
  *)             ABI="x86_64" ;;
esac
TAG="google_apis"; [ "$AVD_PLAYSTORE" = "si" ] && TAG="google_apis_playstore"
IMG="system-images;android-$API;$TAG;$ABI"

info "Imagen: $IMG"
info "Aceptando licencias del SDK..."
yes 2>/dev/null | "$SDKMANAGER" --licenses >/dev/null 2>&1 || true
info "Instalando platform-tools, emulator e imagen (la primera vez descarga ~1-2 GB)..."
"$SDKMANAGER" --install "platform-tools" "emulator" "$IMG" || morir "Fallo al instalar la imagen $IMG"

info "Creando AVD '$NOMBRE' (perfil $AVD_DEVICE)..."
echo "no" | "$AVDMANAGER" create avd --force -n "$NOMBRE" -k "$IMG" -d "$AVD_DEVICE" \
  || morir "No se pudo crear el AVD. Lista perfiles con: avdmanager list device"

# Ajustes recomendados del AVD: teclado físico, más RAM, sin animación de arranque
CFG="$HOME/.android/avd/$NOMBRE.avd/config.ini"
if [ -f "$CFG" ]; then
  for kv in "hw.keyboard=yes" "hw.ramSize=4096" "disk.dataPartition.size=6G" "hw.gpu.enabled=yes"; do
    k="${kv%%=*}"
    if grep -q "^$k" "$CFG"; then sed -i.bak "s#^$k.*#$kv#" "$CFG"; else echo "$kv" >> "$CFG"; fi
  done
  rm -f "$CFG.bak"
fi
ok "Emulador '$NOMBRE' creado (Android API $API, $ABI)."
info "Arráncalo con: bash auditoria/scripts/11_arrancar_emulador.sh $NOMBRE"
