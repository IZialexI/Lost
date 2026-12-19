#!/bin/sh
# Construye el paquete Windows autocontenido de Lost:
# Temurin JDK 25 + SDL3.dll + clases compiladas + res, todo en dist/Lost-Windows.zip.
# El zip final no necesita nada instalado: se descomprime y se ejecuta Lost.bat.
# Requiere en la máquina del build: mise (o JDK 22+), curl, unzip y zip.
set -e
REPO=$(cd "$(dirname "$0")" && pwd)
DIST="$REPO/dist"
PKG="$DIST/Lost-Windows"
rm -rf "$PKG"; mkdir -p "$DIST"

echo "== [1/5] Compilando el juego (JDK del proyecto via mise) =="
cd "$REPO"
rm -rf out
if command -v mise >/dev/null 2>&1; then JDK="mise exec --"; else JDK=""; fi
$JDK javac -d out -sourcepath src src/lost/Main.java
echo "Compilado OK: $(find out -name '*.class' | wc -l) clases"

echo "== [2/5] Descargando Temurin JDK 25 para Windows x64 =="
curl -sL --retry 3 -o /tmp/temurin25-win.zip \
  "https://api.adoptium.net/v3/binary/latest/25/ga/windows/x64/jdk/hotspot/normal/eclipse"
ls -lh /tmp/temurin25-win.zip

echo "== [3/5] Descargando SDL3 (runtime Windows x64 de la última release) =="
TAG=$(curl -s https://api.github.com/repos/libsdl-org/SDL/releases/latest | grep -o '"tag_name": *"[^"]*"' | cut -d'"' -f4)
VER="${TAG#release-}"
echo "SDL3 $TAG"
curl -sL --retry 3 -o /tmp/sdl3-win.zip \
  "https://github.com/libsdl-org/SDL/releases/download/${TAG}/SDL3-${VER}-win32-x64.zip"
ls -lh /tmp/sdl3-win.zip

echo "== [4/5] Ensamblando el paquete =="
mkdir -p "$PKG"
command -v unzip >/dev/null || { echo "FALTA unzip"; exit 1; }
unzip -q /tmp/temurin25-win.zip -d "$PKG/jdk-tmp"
# -mindepth 1: sin esto el propio jdk-tmp casa con 'jdk-*' y se mueve él mismo.
JDKDIR=$(find "$PKG/jdk-tmp" -mindepth 1 -maxdepth 1 -type d -name 'jdk-*' | head -1)
[ -n "$JDKDIR" ] || { echo "Estructura JDK inesperada"; exit 1; }
mv "$JDKDIR" "$PKG/jdk"
rm -rf "$PKG/jdk-tmp"
[ -f "$PKG/jdk/bin/java.exe" ] || { echo "Falta java.exe en el JDK extraído"; exit 1; }
rm -rf /tmp/sdl3-extract && mkdir -p /tmp/sdl3-extract
unzip -q /tmp/sdl3-win.zip -d /tmp/sdl3-extract
SDLDLL=$(find /tmp/sdl3-extract -name 'SDL3.dll' | grep -i x64 | head -1)
[ -n "$SDLDLL" ] || SDLDLL=$(find /tmp/sdl3-extract -name 'SDL3.dll' | head -1)
[ -n "$SDLDLL" ] || { echo "SDL3.dll no encontrada en el zip"; exit 1; }
cp "$SDLDLL" "$PKG/SDL3.dll"
cp -r "$REPO/out" "$PKG/game-out"
cp -r "$REPO/res" "$PKG/game-res"
cat > "$PKG/Lost.bat" <<'BAT'
@echo off
rem Lost - demo. No necesita instalar nada: lleva su propio Java y SDL3.
cd /d "%~dp0"
set "PATH=%~dp0;%PATH%"
"%~dp0jdk\bin\java.exe" --enable-native-access=ALL-UNNAMED -cp "%~dp0game-out;%~dp0game-res" lost.Main
BAT

echo "== [5/5] Zip =="
cd "$DIST"
rm -f Lost-Windows.zip
zip -qr Lost-Windows.zip Lost-Windows
du -sh "$DIST/Lost-Windows.zip"
echo "== BUILD OK =="
