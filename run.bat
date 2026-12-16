@echo off
rem Compila y ejecuta el juego en Windows usando solo el JDK (22 o superior).
rem En Linux, run.sh hace lo mismo. Para los mandos hace falta SDL3.dll en el PATH.
cd /d "%~dp0"
if exist out rmdir /s /q out
rem Con -sourcepath basta nombrar Main: javac encuentra el resto de clases.
javac -d out -sourcepath src src\juego\Main.java || exit /b 1
rem res: los sonidos y los dibujos, que el juego lee como recursos. En Windows se separa con ;
java --enable-native-access=ALL-UNNAMED -cp out;res juego.Main
