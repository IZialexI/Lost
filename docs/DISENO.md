# Diseño de JUEGO

Documento de diseño detallado. El resumen vive en Outline (Proyectos → JUEGO).

## Concepto
_Pendiente._

## Mecánicas
Vista lateral, combate de reflejos. Por ahora todo se prueba en una arena del
tamaño de la pantalla: los enemigos reaparecen al acabar con ellos y, si el
jugador muere, se reinicia.

### Jugador (`world/Player`)
- Correr, **salto** con altura variable (soltar pronto = salto corto), *coyote
  time* (0,08 s) y salto adelantado (0,1 s).
- **Deslizamiento** (0,42 s): el cuerpo baja a menos de la mitad y pasa por
  debajo de las balas. Se puede saltar desde él conservando la velocidad.
- **Dash** en cualquier dirección (8 con teclas, analógico con el stick), 0,16 s.
  Invulnerable y **atraviesa a los enemigos** sin hacerles daño. Uno en el aire
  hasta tocar suelo.
- **Ataque** (0,3 s, 1 de daño). Sus primeros 0,15 s son la ventana de
  **parry**: si llega un golpe o una bala, no hace daño.
- 6 de vida; tras recibir daño, 0,8 s invulnerable.

### Parry y estamina
- Parry a un porrazo: el enemigo queda **aturdido 0,25 s** y pierde 35 de
  **estamina** (de 100).
- Parry a una bala: sale devuelta hacia el tirador, más rápida, y al darle le
  hace el mismo efecto (más 1 de daño).
- La estamina se recupera sola (25/s) tras 1,5 s sin perderla. Si llega a 0 el
  enemigo queda **roto**: 1,6 s aturdido y recibiendo el doble de daño.
- Los golpes normales no interrumpen los ataques enemigos: para cortarlos hay
  que hacer parry.

### Esquiva perfecta
Si un ataque llega en los primeros 0,1 s del dash, el tiempo se ralentiza (los
enemigos y las balas van al 20 %) y durante 0,6 s se puede contraatacar al
enemigo que atacó, si está a menos de 260 px:
- **Golpear** (atacar): se planta junto a él y le da un golpe normal.
- **Rebotar** (saltar): salta sobre él (1 de daño, aturdido, −25 de estamina)
  y sale disparado hacia arriba con el dash del aire recuperado.
- **Lanzar**: lo tira en la dirección marcada (en arco). Al estrellarse pierde
  2 de vida, y si choca con otro enemigo, también le hace 2.

### Enemigos
- **Bruto** (`world/Brute`, 8 de vida): va a por el jugador, levanta la porra
  (0,5 s de aviso parpadeando en naranja), golpea (2 de daño) y se queda 0,55 s
  expuesto.
- **Tirador** (`world/Gunner`, 4 de vida): se mantiene a 280–520 px, apunta
  0,8 s con una línea que sigue al jugador y que se fija en los últimos 0,25 s,
  y dispara (1 de daño). Apunta a la altura del pecho, por eso el
  deslizamiento la esquiva.

Todos los números están como constantes al principio de cada clase, para
ajustarlos al probar.

## Arte y sonido
_Pendiente._

## Decisiones técnicas
- Lenguaje: Java 22 o superior (API FFM para los mandos); el proyecto fija Temurin 25 con mise.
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

### Mundo y combate
- Unidades en píxeles y segundos; `World` pasa a cada paso su duración (1/60 s).
- Choques con el escenario por ejes separados (`Entity.move`): primero X y
  luego Y, así se sabe contra qué lado se ha chocado.
- `World` resuelve el combate después de mover a todos, en un orden fijo:
  porrazos, balas, ataque del jugador, enemigos lanzados y empuje entre cuerpos.
- La cámara lenta de la esquiva perfecta se hace pasando a enemigos y balas un
  paso más corto; el jugador sigue a velocidad normal.

### Mandos
- SDL3 llamada desde Java con la API FFM (`input/Sdl`), sin librerías de Java.
- Stick izquierdo con zona muerta circular (25 %) y recorrido reescalado.
- Glifos dibujados con Java2D según el último dispositivo usado (teclado, Xbox
  o PlayStation).

## Registro de cambios
- 15/12/2026 — Repositorio creado con nombre provisional.
- 15/12/2026 — Base del motor: ventana, bucle de paso fijo y teclado.
- 15/12/2026 — Mandos con SDL3 (Xbox/DualSense) y glifos por tipo de mando.
- 15/12/2026 — Personaje con salto, deslizamiento, dash, ataque y parry; esquiva perfecta con golpear/rebotar/lanzar; enemigos bruto (porra) y tirador; estamina tipo souls-like.
