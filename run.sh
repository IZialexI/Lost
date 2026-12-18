#!/usr/bin/env sh
# Compila y ejecuta el juego usando solo el JDK (sin Gradle ni Maven).
#
# Necesita Java 22 o superior. Si mise está instalado, usa el JDK que fija
# mise.toml; si no, el java del sistema.
set -e
cd "$(dirname "$0")"

if command -v mise > /dev/null 2>&1; then
    JDK="mise exec --"
else
    JDK=""
fi

rm -rf out
$JDK javac -d out $(find src -name '*.java')
# res: los sonidos y los dibujos, que el juego lee como recursos.
# --enable-native-access: permiso para llamar a SDL3 (código nativo).
# -Dsun.java2d.opengl=true: pipeline OpenGL en vez del blit de software XRender
# (en XWayland el escalado por software se comía la CPU y clava el rendimiento).
$JDK java --enable-native-access=ALL-UNNAMED -Dsun.java2d.opengl=true -cp out:res juego.Main
