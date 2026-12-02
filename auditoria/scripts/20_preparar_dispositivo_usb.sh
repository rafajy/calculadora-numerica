#!/usr/bin/env bash
# 20_preparar_dispositivo_usb.sh — Comprueba el móvil conectado por USB (o Wi-Fi),
# guarda sus ajustes originales y lo prepara para las pruebas.
# Los ajustes se restauran con 21_restaurar_dispositivo.sh al terminar.
# Uso: bash auditoria/scripts/20_preparar_dispositivo_usb.sh [--mantener-animaciones]
. "$(dirname "$0")/comun.sh"
requiere_config

QUITAR_ANIM=1
[ "${1:-}" = "--mantener-animaciones" ] && QUITAR_ANIM=0

command -v adb >/dev/null 2>&1 || morir "adb no encontrado."
adb start-server >/dev/null 2>&1
if adb devices | tr -d '\r' | grep -q 'unauthorized'; then
  morir "El móvil no ha autorizado este ordenador. Desbloquéalo, acepta 'Permitir depuración USB' (marca 'Permitir siempre') y repite."
fi
if [ -z "$DEVICE_SERIAL" ]; then
  FISICOS="$(listar_dispositivos_listos | grep -v '^emulator-' || true)"
  N="$(printf '%s\n' "$FISICOS" | grep -c . || true)"
  [ "$N" -eq 0 ] && morir "No hay ningún móvil físico listo. Revisa cable (de datos), modo 'Transferencia de archivos' y depuración USB."
  [ "$N" -gt 1 ] && morir "Hay varios móviles: define DEVICE_SERIAL en auditoria.env. Conectados: $(echo $FISICOS)"
  DEVICE_SERIAL="$FISICOS"
fi
seleccionar_dispositivo
fijar_dispositivo_actual "$DEVICE_SERIAL"

S="$(sesion_actual)"
FICHA="$S/dispositivo.txt"
{
  echo "Serial:      $DEVICE_SERIAL"
  echo "Fabricante:  $(sh_ getprop ro.product.manufacturer)"
  echo "Modelo:      $(sh_ getprop ro.product.model)"
  echo "Android:     $(sh_ getprop ro.build.version.release) (API $(sh_ getprop ro.build.version.sdk))"
  echo "Capa:        $(sh_ getprop ro.build.display.id)"
  echo "ABI:         $(sh_ getprop ro.product.cpu.abi)"
  echo "Pantalla:    $(sh_ wm size | awk '{print $NF}') @ $(sh_ wm density | awk '{print $NF}') dpi"
  echo "Batería:     $(sh_ dumpsys battery | awk -F': ' '/level/ {print $2; exit}')%"
  echo "Almacén /data libre: $(sh_ df -h /data | awk 'NR==2 {print $4}')"
  V="$(sh_ dumpsys package "$APP_ID" | awk -F= '/versionName/ {print $2; exit}')"
  echo "App instalada: ${V:-no} (${APP_ID})"
} | tee "$FICHA"

# Guardar ajustes originales (una sola vez por dispositivo, para no sobrescribir con valores ya modificados)
ORIG="$EVID_ROOT/.ajustes_originales_$DEVICE_SERIAL.txt"
if [ ! -f "$ORIG" ]; then
  {
    for k in window_animation_scale transition_animation_scale animator_duration_scale stay_on_while_plugged_in; do
      echo "global $k $(sh_ settings get global $k)"
    done
    for k in font_scale accelerometer_rotation user_rotation screen_off_timeout; do
      echo "system $k $(sh_ settings get system $k)"
    done
    echo "uimode night $(sh_ cmd uimode night | awk '{print $NF}')"
    echo "red wifi $(sh_ settings get global wifi_on)"
    echo "red datos $(sh_ settings get global mobile_data)"
  } > "$ORIG"
  ok "Ajustes originales guardados en $ORIG"
else
  aviso "Ya existían ajustes originales guardados ($ORIG); no se sobrescriben."
fi

if [ "$QUITAR_ANIM" = "1" ]; then
  adb shell settings put global window_animation_scale 0
  adb shell settings put global transition_animation_scale 0
  adb shell settings put global animator_duration_scale 0
  ok "Animaciones desactivadas (se restaurarán al final)"
fi
adb shell svc power stayon usb && ok "Pantalla encendida mientras esté conectado por USB"

case "$(sh_ getprop ro.product.manufacturer | tr '[:upper:]' '[:lower:]')" in
  xiaomi|redmi|poco) aviso "Xiaomi/HyperOS: activa también 'Instalar vía USB' y 'Depuración USB (ajustes de seguridad)' en Opciones de desarrollador, o fallarán la instalación y los toques simulados." ;;
  samsung) aviso "Samsung: si la app trabaja en segundo plano, revisa 'Batería > Límites de uso en segundo plano'." ;;
  huawei|honor|oppo|vivo|realme|oneplus) aviso "Esta marca suele cerrar apps en segundo plano: inclúyelo en las pruebas (ahorro de batería)." ;;
esac
info "Recuerda: usa SOLO cuentas y datos de prueba en este móvil durante la auditoría."
ok "Móvil listo: $DEVICE_SERIAL"
