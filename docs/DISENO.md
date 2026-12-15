# Diseño de JUEGO

Documento de diseño detallado. El resumen vive en Outline (Proyectos → JUEGO).

## Concepto
_Pendiente._

## Mecánicas
_Pendiente._

## Arte y sonido
_Pendiente._

## Decisiones técnicas
- Lenguaje: Java 21.
- Gráficos: **Java2D/Swing a mano**, sin motores ni librerías externas (decisión de Zia, 15/12). El objetivo también es aprender.
- Compilación: solo el JDK, con `run.sh` (javac + java). Sin Gradle/Maven mientras no haga falta.

### Normas de código
- Bien estructurado por paquetes, cada clase con una responsabilidad clara.
- Comentado en español: explicar el *porqué*, no repetir lo que ya dice el código.
- Bien tabulado (4 espacios) y legible.
- Nada redundante ni código que no se use: solo lo que el juego necesita.

### Base del motor
- **Bucle de paso fijo** (`core/Game`): la lógica se actualiza 60 veces por segundo pase lo que pase; el tiempo real se acumula y se gasta en pasos exactos. Tras dibujar, el hilo duerme hasta el siguiente paso. El retraso acumulado se limita a 5 pasos para no "recuperar" pausas largas.
- **Separación update/render**: `update()` cambia el estado, `render()` solo lo pinta.
- **Renderizado activo** (`core/Window`): `Canvas` + `BufferStrategy` con doble búfer; el bucle pinta cuando quiere, no Swing. `Toolkit.sync()` evita tirones en Linux.
- **Hilos**: la ventana se crea en el EDT de Swing; el juego corre en el hilo `game-loop`. Cerrar con la X avisa al juego (`stop()`) y el bucle termina de forma ordenada.
- **Teclado** (`input/Keyboard`): Swing escribe el estado en vivo; al principio de cada paso se toma una foto (`poll()`). `isDown()` para acciones continuas, `wasPressed()` para acciones de una vez. Al perder el foco se sueltan todas las teclas.

## Registro de cambios
- 15/12/2026 — Repositorio creado con nombre provisional.
- 15/12/2026 — Base del motor: ventana, bucle de paso fijo y teclado.
