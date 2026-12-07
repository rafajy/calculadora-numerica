#!/bin/sh
# Genera los PNG del icono de escritorio (el dibujo de res/drawable/ic_lanzador_frente.xml sobre #1F4E8C, en un cuadrado redondeado) con
# ImageMagick. Coordenadas del lienzo de 108 de Android ampliadas ×1,3 alrededor del centro y llevadas a 512 px: v' = (1,3·v − 17,5)·512/108.
# Uso: sh escritorio/iconos/generar.sh   (desde la raíz del proyecto)
set -e
d=$(dirname "$0")
t() { python3 -c "import sys; print(round((1.3*float(sys.argv[1])-17.5)*512/108, 1))" "$1"; }
p() { echo "$(t "$1"),$(t "$2")"; }
convert -size 512x512 xc:none \
  -fill '#1F4E8C' -draw "roundrectangle 19,19 492,492 104,104" \
  -fill none -stroke '#CFE0FF' -strokewidth "$(python3 -c 'print(3*1.3*512/108)')" -draw "stroke-linecap round path 'M $(p 30 62) L $(p 82 62) M $(p 38 30) L $(p 38 80)'" \
  -stroke '#FFFFFF' -strokewidth "$(python3 -c 'print(5*1.3*512/108)')" -draw "stroke-linecap round path 'M $(p 28 80) C $(p 38 80) $(p 46 70) $(p 52 62) C $(p 58 54) $(p 64 38) $(p 80 32)'" \
  -stroke none -fill '#FFB74D' -draw "circle $(p 52 62) $(p 57.5 62)" \
  -depth 8 "$d/calculadora-numerica.png"
convert "$d/calculadora-numerica.png" -resize 256x256 "$d/../src/main/resources/icono/calculadora-numerica.png"
# el de Windows (.ico con varios tamaños)
convert "$d/calculadora-numerica.png" -define icon:auto-resize=256,128,64,48,32,16 "$d/calculadora-numerica.ico"
