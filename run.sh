#!/usr/bin/env sh
# Compila y ejecuta el juego usando solo el JDK (sin Gradle ni Maven).
set -e
cd "$(dirname "$0")"
rm -rf out
javac -d out $(find src -name '*.java')
java -cp out juego.Main
