#!/bin/sh
# Prueba la versión web en este ordenador: compila la carpeta publicable y la sirve en http://localhost:8080
# (el navegador necesita un servidor: abrir index.html como archivo no carga el WebAssembly ni el modo sin conexión).
set -e
cd "$(dirname "$0")/.."
./gradlew -q :web:publicable
echo "Calculadora Numérica en http://localhost:8080  (Ctrl+C para parar)"
python3 -m http.server 8080 --bind 127.0.0.1 --directory web/build/publicar
