# Diseño de Lost

Documento de diseño detallado. El resumen vive en Outline (Proyectos → Lost).

## Concepto
_Pendiente._

## Mecánicas
Vista lateral, combate de reflejos. Dos modos: **Historia** (pantallas largas con cámara que sigue
a Eclipse, la protagonista) y **Supervivencia** (una arena del tamaño de la pantalla, por rondas hasta
que caen todos los jugadores). La sesión vive en una máquina de estados (menú → opciones → partida →
pausa → fin).

### Jugador (`world/Player`)
La protagonista es **Eclipse**.

Asignación predeterminada (se puede cambiar en Opciones → Controles):

| Acción | Teclado y ratón | Mando (Xbox / PlayStation) |
|---|---|---|
| Moverse y apuntar | `W` `A` `S` `D` | stick izquierdo o cruceta |
| Saltar | `Espacio` | `A` / `✕` |
| Atacar / parry | clic izquierdo | `X` / `□` |
| Dash (mantener: correr) | clic derecho | `RT` / `R2` |
| Agacharse | `Ctrl` | `B` / `○` |
| Especial | clic de la rueda | `RB` / `R1` |
| Curar | `F` | `LB` / `L1` |
| **Gancho** | **`E`** | **`LT` / `L2`** |
| **Lanzar** | **`Q`** | `Y` / `△` |
| Pausa | `Esc` | `Start` / `Options` |

- **Andar** (250 px/s) y **correr** (540 px/s): correr = **mantener el botón
  de dash** (clic derecho / mando `RT`); al soltarlo, se anda. Una pulsación
  dispara el dash y, si el botón queda mantenido al acabar (o cancelar) el
  dash, se corre desde ese momento.
- **Andar hacia atrás y girarse** (como en *Hollow Knight: Silksong*): en el suelo, mirando a un lado
  y empujando al otro, anda hacia atrás en guardia **0,1 s** (`BACKPEDAL_TIME`) sin girarse y luego se
  da la vuelta (gesto de 0,12 s). Soltar antes lo deja mirando adonde miraba. Corriendo o en el aire
  gira al instante, como siempre. La velocidad no cambia: solo hacia dónde mira y el dibujo.
  - **Saltar retrocediendo = voltereta hacia atrás**: salta **más alto** que un salto normal
    (velocidad inicial ×1,25: 1025 frente a 820, *propuesta*); durante 0,55 s
    (`BACKFLIP_TIME`, o hasta tocar el suelo si el salto es corto) sigue mirando hacia delante y luego
    gira hacia donde va.
  - **Dash hacia la espalda retrocediendo** (también desde la voltereta, o pulsando a la vez la
    espalda y el dash desde quieto) **= pirueta hacia atrás**: el dash de siempre, pero sin girarse,
    así que al acabar sigue de cara al enemigo. Solo en horizontal; en diagonal es el dash normal.
- **Salto** con altura variable (soltar pronto = salto corto), *coyote time*
  (0,08 s) y salto adelantado (0,1 s). Manteniendo **abajo en el aire, cae más
  rápido** (gravedad ×2,5), pero solo tras **0,20 s** seguidos en el aire con
  abajo pulsado: margen para apuntar hacia abajo un momento sin caer a plomo.
- **Agacharse** (mantener `Ctrl` / `B`, en el suelo): el cuerpo baja de 64 a 34 px y
  se anda despacio (110 px/s). Cualquier acción levanta. Al guardia ligero se le esquiva
  agachándose **cuando ya ha fijado el disparo** (últimos 0,25 s); si uno está
  agachado desde antes, apunta más abajo y le da.
- **Dash** en cualquier dirección (8 con teclas, analógico con el stick):
  1400 px/s durante 0,15 s, invulnerable y **atraviesa a los enemigos** sin
  hacerles daño. **Sin dirección se hace en el sitio**: solo invulnerable.
  Uno en el aire hasta tocar suelo. **Tras una esquiva perfecta, el dash
  vuelve a estar disponible al instante** (cooldown a 0, también en el aire):
  se puede dashar encadenado para huir rápido o para encadenar otra esquiva
  perfecta.
  - **Canceles**: **atacar** y el **especial** cortan el dash y el dash
    especial al instante: el ataque sale con su combo e impulsillo, y la
    especial con barra pasa a carga (sin barra, el dash termina). **Saltar**
    cancela el deslizamiento y el dash **en tierra** (en el aire, el dash no
    se cancela): el salto arrastra `vx` tal cual, sin recortes.
  - **Deslizamiento** (0,42 s): el cuerpo baja a menos de la mitad y pasa por
    debajo de las balas. Se hace de tres formas:
    - **agachado + dash**, en el suelo, hacia donde se marque o se mire;
    - **agacharse corriendo por el suelo** (|vx| ≥ 400 px/s, `RUN_SLIDE_MIN_SPEED`):
      desliza hacia donde corría conservando la velocidad que llevaba, con el
      mínimo de siempre (650 px/s); andando —por debajo de 400, como el 250— se
      agacha como siempre. El deslizamiento al caer manda sobre este.
    - **agacharse mantenido justo al caer**, venga de un dash, un salto o un
      borde. Va hacia donde se empuja o, sin empujar, hacia donde lleva la
      inercia (desde 250 px/s); cayendo a plomo solo se agacha.

    Sin agacharse, un dash en diagonal contra el suelo sigue recto por él. Al
    acabar, si se mantiene el botón, sigue agachado.
    - **Al revés, dash + agacharse**: agacharse durante un dash en el suelo (o al tocarlo con él)
      lo convierte en deslizamiento **con la velocidad que llevaba** (hasta 1400 px/s), que va
      cayendo hasta los 325 con los que acaban todos. Cubre mucho más en menos tiempo.
    - **Tumba**: pasa por debajo de todos los enemigos sin chocar. No les quita vida, sí **15 de
      estamina** (*propuesta*; con la debilidad de cada uno), les corta lo que hicieran y los deja
      **tumbados 0,8 s** (*propuesta*, `Enemy.KNOCKDOWN_TIME`), incluido levantarse. Tumbados no
      actúan ni estorban, y se les puede golpear.
    - **Rebote**: saltar al pasar por debajo o en los **0,25 s** siguientes rebota en el enemigo,
      como el rebote de la esquiva perfecta: Eclipse sale de encima de él a 1250 px/s con el dash
      del aire, y lo empuja y **lo vuelve a tumbar** (sin daño ni estamina, *propuesta*). Se puede saltar desde él: el salto sale **con impulso**
    (`vx = dirección × máx(|vx|, 1000)`), sube más que andando y no se queda
    corto hacia delante como el dash.
  - **Inercia en el aire**: en estado normal y en el aire, si se va más rápido
    que andar o correr y no se empuja en contra, se frena con 700 px/s²
    (`AIR_DRAG`) en vez de con los 2400 del control; empujando en contra, se
    frena con control. Vale también para el salto desde el dash y el de pared.
    En el suelo no cambia nada.
  - **Abajo recto en el aire = onda expansiva** si el dash llega al suelo:
    zona de 300 px (algo más que una plataforma) que aturde 0,25 s y empuja.
    No quita vida; quita 15 de estamina, y si el enemigo ya está roto solo lo
    empuja más lejos. **Tiene 5 s de recarga** (icono debajo de la barra de
    poder mientras se recupera).
- **Ataque con katana** (0,24 s) **en cualquier dirección**. El daño y el parry siguen directamente a
  los segmentos de la pista `.arma` del dibujo en cada fotograma (`sprite/SegmentTrack`, `world/HitGeometry`,
  `world/CombatResolver`), barridos de forma continua entre el paso anterior y el actual contra las
  cápsulas `.cuerpo` del objetivo (en vez de la caja genérica anterior de 94×64). Cada golpe del combo
  y cada dirección tienen así su propio alcance y recorrido, y un mismo golpe da una sola vez por
  enemigo. Los fotogramas con `-` en `.arma` no cortan (preparación y seguimiento). Al dar, empuja un
  poco al jugador hacia donde ataca (impulsillo, mucho menor que el dash especial).
  - **Combo de 3 golpes**, ágil: encadenando atacar (a partir de 0,18 s del golpe anterior, y
    hasta 0,4 s después de acabar) el 2.º golpe hace ×1,25 y el 3.º ×1,5; el 4.º vuelve a ×1. El
    1.º dura 0,24 s y los encadenados 0,3 s (*propuestas*). Los tajos son **cerrados y curvos**: el
    arco del arma y la estela van pegados al cuerpo, con el mismo alcance. **El efecto del 3.º
    depende del tamaño** del enemigo
    (ver «Tamaños de enemigo»). Recibir un golpe rompe el combo.
  - **Parry encadenable**: tras un parry, el siguiente ataque puede
    encadenarse al instante, saltándose la espera de los 0,18 s (igual que
    el dash tras esquiva perfecta). Cada ataque encadenado también puede
    parar, así que se puede parsear en cadena. El extra se
    consume al encadenar y se limpia si se recibe un golpe o el ataque
    acaba de forma normal.
- **Ataque corriendo**: atacar mientras se corre (sin apuntar arriba ni abajo) es una **pirueta
  con dos tajos hacia delante** (0,48 s), que avanza frenando desde 540 px/s. Cada tajo hace el
  daño de los dos primeros golpes del combo (×1 y ×1,25), llena barra y puede parar. Corta de 0,06
  a 0,18 s y de 0,26 a 0,38 s (*propuestas*). El **dash la cancela**; no sigue el combo.
- **Parry: la katana toca el arma enemiga.** Si, mientras corta, el barrido de `.arma` de la katana
  toca el barrido de `.arma` de un enemigo cuando es peligrosa (la porra en porrazo/estocada/barrido,
  la espada en cada tajo, tajo en salto y dash, el culatazo; no en el aviso ni en reposo; con 4 px de
  holgura entre hojas finas en `HitGeometry.PARRY_CLASH_MARGIN`) o una bala (si no atravesó antes el
  cuerpo por la espalda), es parry, antes de que el golpe le dé: el golpe
  no le hace nada y pasa todo lo de siempre (el enemigo queda aturdido y pierde estamina, la bala
  sale devuelta hacia quien la disparó, +10 de poder, sonido de parry y parry encadenable), con una chispa
  en el punto exacto del choque y un temblor pequeño (3 px, 0,1 s). Sustituye a la ventana de 0,10 s al
  principio del ataque.
  - **Hay que cortar hacia el arma**: un tajo hacia arriba no para un porrazo que viene de frente,
    ni un tajo hacia delante una bala que llega por la espalda (y contra un dron desde arriba, el
    tajo hacia arriba intercepta su disparo).
  - **Arma y cuerpo a la vez**: cuentan las dos cosas, el parry y el golpe (como antes, cuando un
    parry también podía dar).
  - **Cuándo pulsar** (medido en la Sim, con el enemigo atacando de verdad): contra el porrazo (6 pasos),
    el tajo del ninja (4-6 pasos), el tajo en salto (3 pasos), el culatazo (6 pasos) y las balas (8 pasos).
  - Tanto `.arma` como `.cuerpo` salen del mismo programa que dibuja las tiras (`make.py` y `dron.py`):
    `res/sprites/<personaje>/<animación>.arma` y `.cuerpo` (`sprite/SegmentTrack`), una línea por
    fotograma con cero (`-`) o más segmentos separados por ` | ` (`x0 y0 x1 y1 grosor` en px de arte;
    dos espadas = dos segmentos). Si falta un `.cuerpo`, se usa `quieto.cuerpo`; si falta todo, la caja.
  - El **parry del ninja al jugador** no cambia: solo lo hace sin estar atacando, y el del
    jugador solo existe contra un arma que está atacando, así que no se cruzan.
- **Dash especial** (mantener el botón de especial y soltar): gasta 40 de
  poder y sale un dash al doble de recorrido (~420 px) que **atraviesa
  enemigos hirientes** (el doble que uno normal; cargado hasta 1 s, el
  cuádruple) y **devuelve las balas** que toca. Si hace una esquiva perfecta
  con él, su daño se duplica. Al llegar al suelo:
  - abajo recto → **onda expansiva especial**: más ancha (450 px), aturde 0,5 s,
    quita 30 de estamina y empuja más fuerte.
  - con agacharse mantenido → **deslizamiento que daña** (también soltándolo
    agachado en el suelo): atraviesa enemigos
    hirientes en vez de solo pasar por debajo de las balas.
  - mientras se carga, el personaje **no se mueve**; en el aire **flota**
    (sin gravedad ni caída).
- **Curar**: canalizada 1 s con el personaje plantado. La barra se gasta **al
  iniciar** y la cura se aplica al acabar, en proporción (barra llena = 3 de
  vida). Si un golpe interrumpe, **la cura se pierde y la barra no vuelve**.
  Recarga de 8 s (icono debajo de la barra de poder). La vida no se recupera
  de ninguna otra forma.
- 6 de vida; tras recibir daño, 0,8 s invulnerable.

### Gancho (`world/Hook`)
`E` / `LT` / `L2`. Sirve para llegar antes a un sitio y para alcanzar a un enemigo y patearlo.
- **Apuntado**: stick o teclas; sin marcar nada, **diagonal hacia delante y arriba** (*propuesta*).
  No hace falta puntería: vale lo que caiga en una franja de **120 px** (seis
  plataformas de grosor) a lo largo de la dirección, hasta **480 px**; si hay
  varios, el más cercano a la línea.
- **Agarres**: las esquinas de arriba de los sólidos con `World.isGrabbable` (todos salvo los que el nivel marca `noagarre`) en
  las que quepa el cuerpo encima, y los enemigos. El cable no atraviesa sólidos.
- El apuntado no se dibuja: solo un **círculo morado** sobre el agarre, mientras haya uno y el
  gancho esté listo. Sin agarre, el botón no hace nada ni gasta.
- **Tirón**: 0,07 s de cable y después 1600 px/s en línea recta. Sale de pie, agachado o desde la
  pared. **El dash y el ataque lo cancelan**. Se suelta solo al cabo de 1 s si no llega.
- **A un borde**: llega encaramado y da un saltito hacia dentro (450 arriba, 220 adelante) que lo
  deja subido y con margen para seguir.
- **A un enemigo**: **patada** al llegar: −20 de estamina (con su debilidad), le corta el ataque, lo
  aturde 0,25 s y lo empuja (450 px/s, a escala de su tamaño); sin daño a la vida. Eclipse da un
  saltito. **Atacar en los 0,3 s siguientes** lanza el golpe fuerte (el 3.º del combo, con su
  efecto según el tamaño).
- **Recarga**: 0,8 s desde que se lanza. Llegar recarga el dash del aire.
- **Sonido**: el corte de katana al lanzar y el golpe en la patada; no hay uno propio.
- Todos los números de esta sección son *propuestas*.

### Paredes
- En la arena de Supervivencia, las paredes laterales (40 px) están **dentro de la pantalla**,
  de arriba hasta el suelo, y hay un techo invisible en `y = 0`. En Historia las pone cada nivel. Cuenta como pared cualquier sólido de **120 px de alto o más**
  (`World.WALL_MIN_HEIGHT`): las plataformas (20 px) no, y así valdrá para
  escenarios futuros.
- **Pegarse** (estado `WALL`): en el aire, tocando una pared y empujando
  hacia ella (`|moveX| > 0,3`), el personaje se pega: sin gravedad, mirando
  hacia fuera. Al dejar de empujar se suelta y cae. Al pegarse **recarga el
  dash** (disponible y sin cooldown). Un dash que choca contra una pared
  termina y, si se empuja hacia ella, se pega.
- **Correr por la pared**: pegado, arriba sube a 380 px/s y abajo baja a
  520 px/s; sin vertical se queda quieto. Al llegar al suelo vuelve a la
  normalidad; arriba se para en el techo.
- **Salto de pared**: pegado, o hasta 0,1 s después de soltarse
  (`WALL_COYOTE`), sale siempre hacia fuera. Con abajo: diagonal abajo
  (700, +500). Solo empujando hacia fuera, sin vertical: horizontal (950,
  −150). Neutro, hacia la pared o con arriba: diagonal arriba (600, −820).
  Después manda la inercia del aire. Como pegarse exige empujar hacia la
  pared, el salto se comprueba antes que la suelta: se puede saltar a la vez
  que se cambia el stick hacia fuera.
- **Ataques y dash en la pared**: salen **hacia fuera**: la componente
  horizontal que apuntaba hacia la pared se invierte (derecha-abajo en la
  pared derecha ataca hacia izquierda-abajo); la vertical se respeta. Atacar
  no despega de la pared (sin impulsillo ni caída) y al acabar sigue pegado si
  se sigue empujando. Mientras está pegado solo se puede saltar, dashar y
  atacar (ni especial ni curar).
- **Enemigos**: solo chocan con las paredes como con cualquier sólido; el
  guardia ligero que tiene la pared a la espalda al alejarse reposiciona hacia el
  otro lado en vez de quedarse empujando.

### Barra de poder
Máximo 100. Se llena con los ataques normales que aciertan (+4) y, mucho más,
con los parrys (+10) y las esquivas perfectas (+12). Se gasta en el dash
especial y en curarse. El nombre definitivo está pendiente.

### Barra de lanzamiento
Máximo 100, debajo de la de poder. Lanzar gasta **30** (el especial, 40 de la suya)
y sin ella no se puede. Se llena a la vez que la de poder y con lo mismo. Cada
lanzamiento necesita una esquiva perfecta, pero con sus +12 no se paga solo.

### Iconos de recarga y HUD (`world/Hud`)
El HUD vive en su propia clase (`world/Hud`, separado de `World`) con el mismo lenguaje cyberpunk de los menús (placas oscuras con esquinas en chaflán, acentos violeta para Eclipse y naranja-ámbar para el jugador 2, pensadas para leerse sin esfuerzo en una pantalla de 8"):
- **Bloque por jugador** (arriba a la izquierda, 288×86 px; en coop se apilan con salto de 122 px): encabezado con nombre (`ECLIPSE` / `P1 · ECLIPSE` / `P2 · JUGADOR 2`) y lectura numérica de vida (o `ABATIDO`), **6 celdas de vida inclinadas** con relleno fraccional, barra de poder `ESP` (pasa a cian al alcanzar el coste del especial) y barra de lanzamiento `LAN`, con muescas cada coste. Con ≤ 2 de vida el borde pasa a carmesí.
- **Iconos de recarga**: debajo de la placa se muestran las habilidades en recarga (**Onda** y **Cura**) **solo mientras se recargan** (estilo Cyberpunk 2077): pastillas de **96×28 px** con icono vectorial, progreso horizontal, segundos a **18 px** y etiqueta a **15 px**. Cuando están listas desaparecen.
- **Modo y avisos**: arriba a la derecha, placa en chaflán con el texto del modo (`Ronda N`, `Pantalla 1 · tramo`, `Entrenamiento`) a 24 px (y debajo la pastilla del menú de enemigos en Entrenamiento). En Supervivencia, cada ronda muestra una **tarjeta de ronda** (`SUPERVIVENCIA / RONDA N`) en la franja superior central; los avisos de modo y jugador abatido usan tarjetas coherentes sin tapar el suelo ni los personajes.
- **Franja inferior**: barra fija de **38 px** pegada al borde inferior con los glifos del dispositivo activo (24 px), eliminando las dos líneas de texto sueltas que antes tapaban a Eclipse y el suelo. Los avisos contextuales (contraataque, escondites y conductos) van en pastillas oscuras con borde luminoso.
- **Rendimiento**: medido en la sala final de la Pantalla 1 (media de 200 fotogramas headless): **4,99 ms/fotograma** (frente a los 5,1 ms previos).

### Estamina de los enemigos (escudo)
- Mientras al enemigo le queda estamina, **a su vida solo llega el 25 % del
  daño**; el golpe se lleva sobre todo estamina: 10 un ataque normal, 20 uno
  fuerte (más si está cargado), 35 un parry.
- Cada enemigo aguanta distinto: el **ligero** pierde ×1,5, el **pesado** y el **ninja** ×0,9.
- La estamina se recupera sola (25/s) tras 1,5 s sin perderla; la vida no.
- A 0 de estamina el enemigo queda **roto**: 1,6 s aturdido y recibiendo el
  doble de daño. Al salir vuelve con la estamina llena.
- Parry a un porrazo: aturdido 0,25 s. Parry a una bala: sale devuelta hacia
  el guardia ligero, más rápida, y al darle le hace el mismo efecto.
- Los golpes normales no interrumpen los ataques enemigos: para cortarlos hay que
  hacer parry. La excepción es el último golpe del combo contra un mediano (o
  contra un pequeño, porque lo rompe).

### Tamaños de enemigo (`Enemy.Size`)
Cada enemigo es pequeño, mediano o grande, y eso decide qué le hace el **último
golpe del combo** del jugador (`takeFinisher`):

| Tamaño | Enemigo | Último golpe del combo |
|---|---|---|
| Pequeño | Guardia ligero | Le **rompe la estamina de golpe** y lo empuja **lejos** (1100 px/s) |
| Mediano | Ninja | Le **corta el ataque** en curso, le quita ×2,5 de estamina (25) y lo empuja normal (480 px/s) |
| Grande | Guardia pesado | Solo **más daño** (×1,5 a vida y estamina): ni le corta el ataque ni lo mueve. **Sin estamina**, sale empujado como un mediano |

- Al mediano no lo rompe de golpe, pero si ya le quedaba poca estamina puede
  agotarla como cualquier otro golpe. Lo mismo el grande: si este golpe lo deja
  sin estamina, ya cuenta como roto y lo empuja.
- Estos empujes no se escalan por área (los demás sí), para que un grande roto
  vuele igual que un mediano. El ×2 de la esquiva perfecta sí se aplica.
- El ninja puede hacerle parry también a este golpe.

### Esquiva perfecta
Si un ataque llega en los primeros 0,1 s del dash (también en el sitio), el
tiempo se ralentiza 0,5 s (los enemigos y las balas van al 20 %; los parries
no la tienen) y se puede contraatacar al enemigo que atacó, si está a menos de
260 px:
- **Golpear** (atacar): se planta junto a él y le da un golpe normal.
- **Rebotar** (saltar): salta sobre él (aturdido, −25 de estamina), lo
  **empuja en horizontal** (600, hacia donde marque el stick o, sin marcar,
  hacia donde mira) y sale disparado hacia arriba (1250) con el dash del aire
  recuperado.
- **Lanzar** (gasta barra de lanzamiento): lo tira en la dirección marcada (en
  arco). Sirve para romper la guardia: al estrellarse pierde **45 de estamina**
  (el especial, de 20 a 40 según la carga) pero solo 0,5 de vida. Si choca con
  otro enemigo, los dos se llevan el golpe.
- Tras una esquiva perfecta, **cualquier ataque empuja más** al enemigo
  (×2 durante 1 s real). Los empujes escalan con el tamaño del enemigo: el
  guardia pesado, casi la mitad que el guardia ligero.

### Menús, pausa y máquina de estados
`core/Game` es una máquina de estados: `MENU → OPTIONS → INPUT_TEST`, `PLAYING ⇄
PAUSED` y `GAMEOVER`. Cada pantalla es una clase de `lost.ui` con una sola
responsabilidad (`MenuScreen`, `OptionsScreen`, `InputTestScreen`,
`PauseScreen`, `GameOverScreen`); `Game` solo decide a cuál se pasa. Por debajo
comparten `MenuList` (opciones, navegación y opciones deshabilitadas),
`MenuNav` (entrada), `MenuPainter` (colores, títulos, paneles y glifos de
ayuda) y `Fonts` (tipografías).
Navegación con teclado (W/S o flechas + Enter/Espacio) y con cualquier mando
(cruceta/stick + A o X; el clic del ratón no confirma); **Atrás** en submenús,
pausa y tarjetas funciona con **Esc / Start** y también con **B / Círculo**
(`MenuNav.isBack`, sin dispararse con Ctrl en teclado); los glifos se dibujan
según el dispositivo activo (`Glyphs.drawBackPrompt` muestra B / ○ en mando y
Esc en teclado).

- **Portada y logotipo** (`ui/TitleArtwork`, `ui/LostLogo`, `ui/MenuScreen`): el menú principal usa diseño asimétrico con carril izquierdo (logotipo, insignia de récord y las 5 opciones a x=68, ancho 440 px) y la ilustración a la derecha. `TitleArtwork` pinta `res/portada.png` en **pixel art estricto a escala 2** (**640×360** píxeles de arte opacos, alfa 255, paleta cyberpunk cerrada de 42 colores con dithering Bayer 4×4 selectivo en cielo/niebla/neón y manchas limpias en Eclipse, generada con `.sim/ui/portada_pixel.py`), escalada ×2 a 1280×720 con `NEAREST_NEIGHBOR` (bloques exactos de 2×2 píxeles de pantalla) junto con lluvia y chispas animadas alineadas a múltiplos de 2; si el fichero faltara, cae a una composición provisional al mismo grano 2×2. El logotipo **«LOST»** (`LostLogo`, 440×112 px base) está dibujado con geometría cyberpunk propia (no con fuente): trazos biselados, la «O» convertida en el eclipse cortado por un tajo diagonal, desplazamiento cromático magenta, destello periódico cada 3,8 s y fallo de señal de 0,11 s cada 4,6 s.
- **Transiciones** (`ui/MenuTransition`): cambios visuales cortos y no bloqueantes (≤ 0,3 s) que **nunca retrasan la entrada** (`Game` cambia de estado y atiende la entrada al instante). Entre menús (`MENU_SWAP`, **0,20 s**): deslizamiento lateral suave de 26 px (`easeOutCubic`) y barrido de escaneo cian; al entrar en partida desde un menú (`TO_GAME`, **0,25 s**): velo oscuro con pulso cian-violeta que se abre sobre la acción.
- **Estilo** (`MenuPainter`, `SelectionBand`): paleta cyberpunk centralizada (cian `40F0FF`, violeta `A855FF`, magenta `FF40C0`, ámbar `FFB840`, carmesí `F0465A`, fondo `080B14`), paneles con esquinas en chaflán y remates de esquina (`chamferPanel`), barra inferior fija de ayuda (54 px, glifos a 30 px) y banda de foco acotada a su panel (barra lateral cian, degradado cian-violeta y marcador pulsante, deslizamiento en 0,08 s). Opciones booleanas en `OptionsScreen` usan pastillas «SÍ / NO» (`drawToggle`, listo para añadir «Vibración»); `LevelSelectScreen` muestra filas-tarjeta con índice `01..03`, estado `DISPONIBLE` / `SIN TERMINAR` y candado; `SoundScreen` usa barra segmentada en degradado cian-violeta con lectura `N / 10`; `PauseScreen`, `TrainingScreen`, `LevelTransition`, `GameOverScreen`, `StoryOverScreen` y `DemoEndScreen` comparten el mismo formato de tarjeta enmarcada. *Propuestas*: todas las medidas y duraciones visuales.

- **Tipografía** (`ui/Fonts`): «Press Start 2P» solo para títulos y «Jersey 10»
  para todo lo demás, cargadas una vez de `res/fuentes/` con `Font.createFont`
  (`title(size)` y `text(size)`; créditos en `res/fuentes/CREDITOS.md`). Si una
  falta, se avisa por stderr y se usa la fuente de reserva del sistema: los
  menús se ven feos, pero el juego sigue. Jersey 10 es estrecha y pequeña, así
  que sus tamaños van un 25 % más altos que los de antes (listas a 50, cuerpo a
  30-40) y sin negrita. Press Start 2P es muy ancha: los títulos van a 44-56
  (el largo, «Selector de niveles», mide 1064 px con 56) y «LOST» a 96. El HUD
  hereda `Fonts.text(16)`, que `Game.render` fija al empezar a pintar. Jersey 10
  no trae `▶` ni `◀`: los marcadores y flechas se dibujan con triángulos
  (`MenuPainter.arrow`).
- **Fondo en movimiento** (`ui/MenuBackdrop`): el fondo de **todos** los menús
  (principal, historia, selector, opciones, controles, prueba de entrada,
  sonido, los dos fines de partida y el fin de la demo) es la **última
  pantalla jugada**, con la vista recorriéndola despacio (**45 px/s**) de un
  extremo al otro y vuelta, como el menú inicial de *Minecraft*. El mundo se
  crea una vez con sonido mudo y `World.renderBackdrop` pinta solo escenario
  (parallax, sólidos, decorado, escondites, lámparas, lluvia y luz): ni jugadores, ni
  enemigos, ni conos, ni HUD, y sin actualizar nada de la partida. El camino
  pasa por la salida del jugador y los reaparecimientos de los tramos
  (`Level.sections()`), interpolando la altura; la vista no pasa de los bordes
  del nivel y, en una arena de una sola pantalla, hace un vaivén de **8 px**
  (periodo 9 s). El recorrido frena y arranca suave en los extremos (suavizado
  cúbico). Encima, un velo **pre-pintado una vez**: azulado oscuro (alpha 150),
  viñeta radial y líneas de monitor (cada 3 px, alpha 14) para que el texto se
  lea siempre. Lo tiene `Game`, que lo avanza en `update` y lo pinta antes que
  la pantalla: al pasar de un menú a otro **no da saltos**; al empezar
  cualquier partida se recrea con la pantalla nueva. En la pausa y el menú de
  enemigos se sigue viendo la partida congelada de debajo.
  La última pantalla se guarda al empezar Historia, Supervivencia o
  Entrenamiento en `~/.local/share/lost/ultima` (`core/LastLevelStore`, nombre
  del fichero sin extensión); sin fichero, vacío o corrupto, se usa
  `pantalla1`. Coste medido (media de 200 fotogramas, renderizado por software
  headless): **5,5 ms** el fondo completo, de los que ~2,1 son el velo; un
  fotograma de partida con luz cuesta 4,4-5,7 ms, así que el fondo se queda en
  lo suyo (y sobra de sobra para los 16,7 ms de 60 fps).
- **Estilo** (`MenuPainter`): cian `40F0FF`, magenta `FF40C0`, texto `EBEBEB` y
  fondo casi negro azulado `0A0C14`, centralizados ahí. Los títulos van en
  cian con sombra magenta desplazada 4 px (`MenuPainter.title`); «LOST» lleva
  además el eclipse del juego detrás (disco negro con aro de luz cian) y un
  **fallo de señal** de 0,1 s cada 4 s (franjas horizontales desviadas). La
  opción marcada va dentro de una **banda inclinada** translúcida con borde
  cian y marcador dibujado (`ui/SelectionBand`), que se desliza a la fila
  elegida en **0,08 s**. Detrás de los bloques de texto (cifras de fin de
  partida, punto de control, «Gracias por jugar», tabla de controles, columnas
  de la prueba de entrada) hay paneles translúcidos con borde cian tenue
  (`MenuPainter.panel`). La pausa y el rótulo entre pantallas llevan el mismo
  tratamiento de título.
- **Menú principal**: Modo Historia · Supervivencia · Entrenamiento · Opciones ·
  Salir, con el récord bajo el título. Esc / Start salen directo.
- **Modo Historia** (`ui/StoryMenuScreen`): Continuar · Nueva partida · Selector de niveles · Volver.
  - El progreso (pantalla y punto de control) se guarda solo en `~/.local/share/lost/historia`
    (`core/ProgressStore`) al empezar una pantalla y al alcanzar cada punto de control. Es **uno**: el
    selector también lo cambia. Se borra con «Nueva partida» y al acabar la demo.
  - **Continuar** vuelve a ese punto de control con la vida llena y las barras vacías; sin partida sale en gris.
  - **Selector** (`ui/LevelSelectScreen`): la cadena de pantallas, siguiendo `siguiente` desde la primera.
    Solo se puede confirmar una pantalla **ya terminada** alguna vez: las que falten se ven en gris
    con «  (sin terminar)» y confirmarlas no hace nada; «Volver» siempre está activo. La selección
    empieza en la primera abierta o, si no hay ninguna, en «Volver». Las terminadas se guardan en un
    fichero aparte, `~/.local/share/lost/terminadas` (`core/CompletedStore`, una clave por pantalla):
    las anota `Game.finishStoryLevel()` al terminar cualquier pantalla —también la última— y **no** las
    borran «Nueva partida» ni el fin de la demo.
- **Opciones** (igual desde el menú y desde la pausa): Prueba de entrada ·
  Controles · Pantalla completa (sí/no) · **Sangre (sí/no)** · Sonido · Volver. Esc también vuelve. «Volver»
  regresa a donde se abrieron.
- **Controles**: una fila por acción (todas menos Salir, que siempre vuelve y
  pausa) con su nombre, el glifo de teclado/ratón y el glifo del mando
  (Xbox o PlayStation según el último mando usado). Confirmar una fila espera
  la siguiente pulsación: tecla o botón de ratón reasignan la tecla; botón o
  gatillo del mando, el botón. Si la tecla o el botón ya lo usaba otra
  acción, **se intercambian** (`input/Bindings`), así nunca hay dos acciones
  con lo mismo. Esc / Start cancela la espera y el clic o botón con el que se
  confirma la fila no cuenta como pulsación nueva (la escucha empieza en el
  fotograma siguiente). Última fila, «Restablecer predeterminados».
  Los cambios valen al instante (todo lee `Action.getKey()` /
  `getButton()`, que ahora pasan por `Bindings`) y se guardan al momento en
  `~/.local/share/lost/controles` con `core/BindingsStore` (formato
  `Properties`, una línea por acción; ruta inyectable como el récord): se
  carga al arrancar y un fichero que falte o esté corrupto cae a los
  predeterminados sin fallar. El stick y las flechas del menú siguen
  funcionando aunque se reasignen las de moverse.
- **Sonido** (`ui/SoundScreen`): volumen de la música (7 de 10 al principio) y de los efectos (10), con izquierda y
  derecha (`ui/MenuAdjust`). Se oye al momento y se guarda con las demás opciones.
- **Prueba de entrada**: una columna por dispositivo (teclado y cada mando,
  con su tipo y número) con todas las acciones de `Action` y su glifo,
  iluminadas mientras se mantienen, y el stick izquierdo de cada mando
  dibujado con su posición. Como Salir también se prueba, para volver hay que
  **mantenerlo 1 s** (barra de progreso y «Mantén Salir para volver»); soltar
  reinicia la cuenta. La foto por dispositivo sale de `Input.deviceStates()`.
- **Pausa**: jugando, Esc / Start de cualquier jugador abre el menú de pausa
  sobre la partida congelada (`Game` deja de actualizar el `World`: ni
  enemigos, ni balas, ni cámara lenta, ni tiempo). Opciones: Continuar ·
  Opciones · Menú principal (abandona la partida). Esc en la pausa =
  Continuar.
- **Fin de partida**: al caer **todos** los jugadores, el tiempo se frena a ritmo
  constante hasta detenerse en **0,75 s** (`World.DEATH_TIME`) y entonces sale la
  pantalla del modo de juego, que cada modo elige al empezar (`Game.startGame`).
  Durante la caída no cuentan más rondas ni puede entrar el jugador 2. En coop, si
  queda alguien en pie no es el final: ver «Jugador abatido».
- **Pantalla de Supervivencia**: «Rondas sobrevividas:
  N», «Récord: M» y «Otra vez»/«Menú». Cada partida empieza con un `World`
  nuevo.
- **Pantalla de Historia** (`ui/StoryOverScreen`), mismo estilo: «HAS CAÍDO», el último punto de
  control y «Reintentar» (desde ese punto de control) / «Menú».
- **Fin de la demo** (`ui/DemoEndScreen`): al terminar la última pantalla (la 3, tras la
  cinemática final; en general, un nivel sin `siguiente`), «FIN DE LA DEMO» y «Pulsa [glifo] para volver al menú», con el glifo de confirmar
  (saltar) del dispositivo activo.

### Supervivencia por rondas y récord
- Ronda 1: 1 guardia pesado + 1 guardia ligero. Cada ronda siguiente añade un enemigo más
  (mezcla de tipos; desde la ronda 2, uno de cada tres es ninja) hasta
  un tope de 8 por oleada.
- Oleada caída → pasada corta de 1,5 s → siguiente ronda. El HUD muestra
  «Ronda N».
- **Récord persistente**: entero en `~/.local/share/lost/record`
  (`core/RecordStore`, con la ruta inyectable para poder probarlo en un
  directorio temporal). Se carga al arrancar, se actualiza al morir si la
  ronda alcanzada supera el récord y se muestra en el menú y en la
  pantalla de fin.

### Entrenamiento (`world/TrainingRules`, `res/niveles/entrenamiento.nivel`)
- Arena de 2560×900, el doble de ancha que la de Supervivencia, con ocho plataformas a tres alturas y una pared suelta
  para rebotar. La cámara sigue al jugador. Sin rondas ni récord, y empieza sin enemigos.
- **Menú de enemigos** (`ui/TrainingScreen`): Create en PlayStation, View en Xbox, Tab en teclado (acción `ENEMY_MENU`,
  reasignable). Congela la partida. Cuatro filas (pesado, ligero, ninja y dron). Arriba y abajo eligen el enemigo; izquierda y derecha, cuántos (0 a 6). «Generar» los
  hace salir. Las cantidades se conservan hasta volver al menú principal.
- **Ascensor**, a la derecha del todo: se abre, salen de uno en uno cada 0,35 s, ya en combate y con los tipos
  mezclados, y se cierra. Se puede pedir más con otros en pie, hasta **20** a la vez; lo que pase de ahí no sale.
- Al caer todos, la arena empieza de nuevo sin pantalla de fin. En coop, el abatido vuelve a los 2 s.

### Coop drop-in
- Estando en partida, un SEGUNDO mando conectado mete al jugador 2 con
  cualquier botón de cara (A/B/X/Y): mismo personaje en naranja, con su
  propia vida/estamina/poder y controlado por su mando vía `GamepadInput`
  (si el mando se desconecta, ese jugador deja de responder: no revienta).
  Mientras está dentro, su mando no cuenta para el jugador 1
  (`FirstPlayerInput`); en los menús y la pausa sirven todos.
- Al entrar, TODOS los enemigos pasan a ×1,5 de vida y estamina y **×1,25 de daño** (antes ×1,5;
  *propuesta*: con el daño nuevo, a ×1,5 un combo del guardia pesado mataba de una vez) como
  estado del enemigo (`buffed` en `Enemy`): retroactivo a los existentes
  (escalando lo que tienen, sin curar de más) y a los que nazcan después.
- Los enemigos apuntan y atacan al jugador vivo más cercano; `World` lleva
  una lista de jugadores, con el HUD apilado por jugador. GAMEOVER solo
  cuando todos los jugadores están muertos.

- **Jugador abatido**: si cae uno y queda otro en pie, el tiempo va al 30 % para
  todos durante **0,5 s** (`World.DOWNED_TIME`), el sonido se frena con él y sale
  «Eclipse ha caído» (o «Jugador 2 ha caído», que aún no tiene nombre), que se desvanece en los 0,7 s siguientes. Cuando los
  personajes tengan nombre, saldrá el nombre. Si cae también el otro, manda la
  caída final de 0,75 s.
- **Revivir**: depende del modo de juego. En Supervivencia, al empezar la ronda
  siguiente, en su sitio de salida, con **la mitad de la vida** y las barras vacías.
  En Historia, en cuanto **ningún enemigo despierto queda en pie** (nadie le persigue), junto al
  compañero y también con media vida.
- **Coop en Historia**: igual (drop-in con el segundo mando, ×1,5 a los enemigos), sin rondas. El
  jugador 2 entra junto al 1 y la cámara sigue el punto medio de los vivos.

### Enemigos
En los textos, el bruto es el **guardia pesado**, el tirador el **guardia ligero** y el espadachín el
**ninja** (las clases conservan su nombre).

#### Balance (18/12/2026)
Que salud, daño, estamina, velocidad y agresividad pesen más sin que sea injusto: cada enemigo pega
fuerte, pero cada combo quita como mucho un golpe (la invulnerabilidad de 0,8 s tapa el resto) y el
aviso de cada ataque es igual o más largo que antes. Todo son *propuestas* para probar.

| | Antes | Ahora |
|---|---|---|
| **Pesado**: vida | 12 | **16** |
| estamina (debilidad; efectiva = 100 / debilidad) | ×0,65 (154) | **×0,9 (111)**: se rompe antes; roto es cuando se le quita la vida |
| daño (porrazo / último del combo) | 2 / 3 | **3 / 3** |
| combo | los dos porrazos podían dar (5 de 6; en coop, 7,5: mataba) | **si el 1.º da, no sigue**: el 2.º solo llega al que esquivó el 1.º |
| velocidad | 150 | **120** |
| aviso / recuperación tras el combo | 0,5 (0,7 el 2.º) / 0,55 s | **0,55** (0,7) / **0,8 s** |
| giro | al instante | **0,3 s** (mientras, ni anda ni ataca) |
| **Ninja**: vida | 7 | **10** |
| estamina | ×1,0 (100) | **×0,9 (111)**, como el pesado |
| daño (tajo, dash) | 1 | **1,5** |
| velocidad | 280 | **330** |
| aviso 1.er tajo / entre tajos | 0,35 / 0,16 s | **0,42 / 0,2 s** (ataca algo más lento) |
| recuperación / espera entre dashes | 0,4 s / 3–4 s | **0,3 s / 2–3 s** (más agresivo) |
| **Ligero**: daño por bala | 1 | **3** (como el pesado; de la ráfaga solo puede dar una) |
| vida, estamina, velocidad, agresividad | 4, ×1,5, 120, apunta 0,8 s | igual |
| bala devuelta al guardia ligero | 1 | 1 (`Bullet.REFLECTED_DAMAGE`: con 3 moriría de una) |
| **Coop**: daño | ×1,5 | **×1,25** (vida y estamina siguen a ×1,5) |

- **Guardia pesado** (`world/Brute`, 16 de vida): va a por el jugador, levanta la porra
  (0,55 s de aviso parpadeando en naranja) y golpea (3 de daño). Si el porrazo **no** ha dado y el
  jugador sigue cerca, **encadena un segundo porrazo** con más pausa (0,7 s de aviso)
  que hace **3 de daño y empuja al jugador ×2,5**; luego se queda 0,8 s
  expuesto. Un parry corta el combo entero.
- **Guardia ligero** (`world/Gunner`, 4 de vida): se mantiene a 280–520 px, apunta
  0,8 s con una línea que sigue al jugador y que se fija en los últimos 0,25 s,
  y suelta una **ráfaga de 3 balas** (una cada 0,18 s, todas hacia el mismo
  punto fijado; 3 de daño cada una, 1150 px/s). Apunta a la altura del pecho,
  por eso el deslizamiento la esquiva.
- **Ninja** (`world/Swordsman`, 10 de vida, 44×70, estamina ×0,9): más
  vida que el ligero y menos que el pesado, y más alcance que el pesado
  (**120 px**). **Combo de 3 tajos** rápidos: preparación de 0,42 s el primero
  y 0,2 s entre tajos (parpadeo naranja como el pesado), tajo de 0,08 s y
  0,3 s de recuperación; **1,5 de daño** por tajo. Un parry corta el
  combo. Se acerca a 330 px/s: más rápido que un jugador andando, menos que uno corriendo.
  - **Dash en cualquier dirección**: cada 2–3 s, si el jugador está a 200–600 px (en línea recta, sin
    sólidos en medio), **se ilumina 0,4 s** (cian, distinto del aviso naranja de los tajos) y se
    lanza hacia él a 1100 px/s durante 0,3 s, sin gravedad; hace 1,5 de daño al tocarle. Con menos de
    40 px de desnivel va recto por el suelo; hacia abajo desde una plataforma, recto hasta pasar el
    borde y luego en diagonal.
  - **Parry al jugador**: si un ataque normal del jugador le va a dar de
    frente y no está atacando, dashando, aturdido ni roto, y su parry (1,5 s
    de recarga) está listo, el golpe no le hace nada (destello blanco) y el
    jugador queda **0,25 s sin poder atacar** (`attackLock`: ni atacar ni, por
    tanto, parryar; el personaje parpadea en gris). El golpe y el combo en
    curso se cortan. Un golpe que ya le ha dado no se puede parryar a mitad.
  - **Durante su dash**: el parry del jugador le hace inmune a ese dash, pero
    no le afecta a él (ni aturdido ni estamina) ni da poder al jugador. Si el
    jugador dasha en la **misma dirección** y se solapan, el ninja se
    queda **aturdido 0,25 s** y su dash termina; si ese dash del jugador es
    una **esquiva perfecta**, pierde además un 25 % de su estamina máxima. En
    dirección contraria solo se le esquiva.
  - Aparece desde la **ronda 2**, uno de cada tres enemigos de la oleada; el
    buff del coop le aplica igual.
#### Ataques variados (18/12/2026)
Cada tipo alterna sus ataques en orden fijo (se aprende). Todos tienen su aviso y **todos se pueden
parar** con el choque de armas (la Sim prueba cada uno de verdad: entre 3 y 8 pasos de margen). Los
números son *propuestas*.

| Enemigo | Ataque | Aviso | Daño | Cómo se esquiva |
|---|---|---|---|---|
| Pesado | Porrazo (y el segundo, si el primero no da; empieza a 42 px) | 0,55 s (0,7), naranja | 3 | apartarse, dash |
| | **Estocada eléctrica**: desde más lejos (48 px); sigue a `estocada.arma` | 0,6 s, **azul** | 3 | **agachándose** (va al pecho) |
| | **Barrido** a ras de suelo (empieza a 42 px); sigue a `barrido.arma` | 0,6 s, naranja, agachado con la porra atrás | 3 | **saltando** |
| Ligero | Ráfaga de pie, al pecho | línea 0,8 s | 3 | deslizándose por debajo |
| | **Ráfaga con la rodilla en tierra**, a 20–25 px del suelo (solo a un nivel parecido, 40 px) | línea 0,8 s, más baja | 3 | **saltando** |
| | **Culatazo** si se le pegan (24 px), cada 3 s como mucho; empuja ×2 | 0,45 s, naranja | 1,5 | apartarse |
| Ninja | Combo de 3 tajos (empieza a 78 px), en **dos órdenes** que se alternan (siempre acaba en estocada) | 0,42 / 0,2 s, naranja | 1,5 | apartarse, dash |
| | **Tajo en salto**: cada 2,5–4 s, con el jugador a 130–320 px; cae a 88 px y corta al bajar | 0,3 s agachado, naranja | 1,5 | pasar por debajo, apartarse |
| | **Estocada tras el dash**, si acaba con el jugador al alcance | 0,3 s, naranja | 1,5 | apartarse (es un solo golpe) |

- El pesado pasa al siguiente ataque de la rueda al acabar uno o si se lo cortan.
- **Salto del ninja**: como el del jugador (820 px/s, 146 px). **Rebota en la pared** (600 px/s hacia
  fuera y otra vez el salto entero, una vez por salto) si salta o hace el dash por el aire contra ella,
  y cae dando el tajo.
- En el tajo en salto, la zona que hace daño acaba 30 px por encima de los pies, para que la espada
  llegue antes que el golpe y dé tiempo al parry.
- La pistola es corta: para el parry del culatazo cuenta también el brazo.
- El cuerpo del ligero no se encoge al disparar agachado: es solo el dibujo y la altura del disparo.
- **Eclipse** alterna dos versiones de los dos primeros golpes del combo (`ataque1b`, `ataque2b`) cada vez
  que empieza otro tras haber encadenado. Solo cambia el dibujo: mismos tiempos, alcance y daño.

#### Moverse por el nivel: subir bordes y buscar al jugador (`world/NavGraph`, `world/Traversal`)
- **Grafo de navegación** sobre los sólidos del nivel, hecho una vez por nivel (`World.navGraph()`).
  Nodos: las **caras de arriba** de los sólidos con sitio encima (60 px), unidas si se tocan a la misma
  altura y cortadas por lo que tienen apoyado. Aristas, según lo que sabe hacer cada tipo
  (`NavGraph.Mobility`): **dejarse caer** por un borde, **saltar un hueco** (arco de 40 px por encima),
  **subir un borde** (salta, se cuelga, se aúpa y pasa por encima) y, el ninja, **escalar una pared**
  (corre pared arriba a 700 px/s y pasa por encima).
- **Ruta**: Dijkstra de la cara donde está a la del jugador (la que tiene debajo si salta). Si no se
  puede llegar, va a la cara alcanzable más cercana: **nunca se queda quieto a su altura**. Se
  recalcula cada **0,4 s** (a destiempo entre enemigos), no en cada fotograma. Subir va por un camino
  fijo (sin física), con sus animaciones `trepar` (y `pared_subir` el ninja). **Saltar es física real.**
- Pesado y ninja siguen la ruta mientras el jugador está en otra cara; en la misma, pelean como
  siempre. El **ligero** la sigue cuando lleva **0,5 s sin línea de tiro** (un sólido en medio), y ya no
  empieza a apuntar sin verle (antes vaciaba la ráfaga contra la pared).

| (*propuestas*) | Sube bordes de hasta | Tarda en subir | Salta huecos de | Paredes |
|---|---|---|---|---|
| Pesado | 175 px | 0,75 s (algo despacio) | 120 px | no |
| Ligero | 175 px | 0,5 s | 180 px | no |
| Ninja | 200 px | 0,28 s (rápido) | 280 px | sí, de cualquier altura |

  Subir 175 px: salta y se agarra con los brazos por encima de la cabeza (la arena tiene las
  plataformas a 170 px del suelo). Saltando un hueco sube como mucho el 95 % de eso. En la arena el
  pesado llega a las plataformas laterales y el ligero y el ninja también a la alta; en la Pantalla 1
  el ninja recorre todo (y vuelve a subir de la sala final por su pared de 480 px).
- **Vulnerables al escalar**: un golpe mientras suben un borde o escalan va **entero a la vida, como
  sin estamina** (sin el 25 % del escudo, sin quitar estamina) y los **tira**; al tocar el suelo
  pierden **30 de estamina** (`Enemy.CLIMB_FALL_STAMINA`, con su debilidad). Cualquier empujón,
  aturdimiento o derribo también los descuelga. **El ninja no**: colgado **para todos los golpes**
  (aunque tenga el parry en recarga) y **aparta al jugador** de un empujón (600 px/s).
- Saltando un hueco no se le pilla sin guardia: solo al subir.

**Saltos** (22/12, *propuestas*): agacharse, despegar con `(vx, vy)` calculados para `World.GRAVITY` (el arco
más bajo que no toca techos ni esquinas), vuelo y aterrizaje con polvo 2×2 y una recuperación corta. En el
aire el cuerpo se inclina hacia donde va (8 px subiendo, 4 bajando). Un golpe en el aire corta el salto: cae
desde donde esté, con su escudo. Si una pared lo frena o tarda 0,55 s más de lo previsto, se suelta y la IA
vuelve a calcular la ruta.

| | Agachado | Recuperación | Polvo al caer |
|---|---|---|---|
| Ninja | 0,08 s | 0,08 s | 4–6 |
| Ligero | 0,11 s | 0,11 s | 5–8 |
| Pesado | 0,14 s | 0,16 s | 9–13 |

Tiras opcionales `salto_agacharse` y `aterrizar`: se usan solas en cuanto existan; mientras, posturas de
`saltar` (el ninja, `aviso_salto`; el pesado, `recuperar`).

#### Reacciones al golpe y muertes (`world/HitStagger`, `world/Fallen`, 22/12)
**Tambaleo** (solo dibujo: no cambia caja, física ni tiempos; números *propuestas*). El cuerpo se dobla por
franjas desplazadas de 2 en 2 px, sin girar ni interpolar: de **frente** se echa atrás, por la **espalda** se
va de bruces (×1,25), desde **arriba** se hunde y desde **abajo** se estira. Salta al recibir un golpe o perder
estamina. No se dobla atacando (el arma dibujada tiene que coincidir con la que hace daño).

| | Cabeza | Dura |
|---|---|---|
| Ligero | 12 px | 0,30 s |
| Ninja | 8 px | 0,16 s |
| Pesado con estamina | 2 px | 0,10 s |
| Pesado roto | 12 px | 0,40 s |

Sin estamina, ligero y ninja también ×1,5 en distancia y ×1,6 en tiempo.

**Muertes**. El enemigo sale de la lista al momento (no estorba ni cuenta) y deja un **cuerpo** (`Fallen`) con
física, que dura **6 s** y parpadea el último 1,2 s:
- **De frente**: sale hacia atrás con impulso y queda boca arriba.
- **Por la espalda** (también el remate silencioso por detrás): se dobla y cae de bruces, casi en el sitio.
- **En el aire** (saltando, cayendo, colgado, lanzado o por una explosión): arco con gravedad, rebota contra
  paredes y una vez contra el suelo si cae fuerte, con polvo y un golpe seco.

Tiras opcionales `abatido_frente`, `abatido_espalda` y `abatido_aire`; mientras no existan, `derribado`,
`lanzado` y `quieto`. No dejan cuerpo el dron ni los remates desde un conducto.

- Los empujones (golpes, onda) se frenan solos: los enemigos no fijan su
  velocidad de golpe, se acercan a la que quieren andar. El empujón se
  multiplica por un factor que sale de su área (`pushScale`): cuanto más
  grande, menos volará.

### Temblor de pantalla (`world/ScreenShake`)
- **Cuándo**: cada vez que **cualquiera acierta un golpe** (el jugador a un enemigo, un enemigo o una
  bala al jugador, el rebote, estrellar a un lanzado...). Sutil, en píxeles de pantalla (1280×720):

  | Golpe | Fuerza | Duración |
  |---|---|---|
  | Normal del jugador (también bala devuelta, choque de lanzados) | 2,5 px | 0,12 s |
  | Último del combo, o enemigo lanzado que se estrella | 4,5 px | 0,18 s |
  | Golpe que mata a un enemigo | 6 px | 0,22 s |
  | Al jugador | 7 px | 0,22 s |
  | Al jugador, y cae | 10 px | 0,35 s |
  | Onda expansiva (golpea el suelo aunque no pille a nadie) | 4 px | 0,2 s |
- **Para usarlo en más sitios**: `world.screenShake().shake(fuerza, duración)` desde cualquier cosa
  que tenga el `World`. No hay que limpiar nada: se apaga solo.
- **Varios a la vez se suman**, con un tope de **12 px**: tres golpes seguidos tiemblan más que uno,
  pero nunca marean. Cada uno decae con el cuadrado del tiempo que le queda (fuerte al principio y se
  apaga sin cortes). La oscilación es continua (senos de 31 y 23 Hz por eje), no saltos al azar.
- **Tiempo real**: no se frena con la cámara lenta (al 20 %, un temblor de 0,15 s duraría 0,75 s). En
  la pausa se queda quieto, porque el mundo no se actualiza.
- Solo mueve el **dibujo** del mundo (escenario con sus fondos, personajes, balas, ondas, textos
  flotantes), sumado a la cámara: ni la lógica ni las cajas de choque. **El HUD, el tinte de la cámara lenta y los menús no tiemblan.** Lo que
  toca el borde de la pantalla (suelo, paredes) se pinta un poco más largo para no dejar hueco.
- Cómo se entera: quien recibe un golpe lo apunta (`Entity.struck`, con `Impact` ligero, fuerte o
  fatal) y `World` lo recoge una vez por paso (`consumeImpact`), como la caída o la onda. Así cualquier
  forma nueva de herir tiembla sin acordarse de ello.

### Cámara (`world/Camera`)
- **Sigue** al jugador (en coop, al punto medio de los vivos) centrado en horizontal y con el centro
  de la vista **110 px por encima** de él (`LOOK_UP`: se ve más de lo que hay arriba y menos suelo).
  Suavizado exponencial con rapidez **14/s**: en un dash (1400 px/s) se queda unos 80 px por detrás
  y lo alcanza en ~0,25 s. Va en tiempo real (no se frena en la cámara lenta).
- **Limitada a los bordes del nivel**: nunca enseña lo que hay fuera. Si el nivel es más pequeño que
  la vista, lo centra.
- **Zonas de cámara fija**: rectángulos del nivel; con el jugador dentro, la vista se centra en un punto
  fijo. Al entrar o salir de una (o acabar una cinemática) la rapidez baja a **4,5/s** y vuelve a 14
  poco a poco (12/s por segundo): el cambio se ve como un paneo, sin saltos. **Supervivencia es una
  zona fija** que ocupa toda la arena.
- **Cinemáticas**: `lockTo(x, y)` fija la vista en un punto al instante, `moveTo(x, y, rapidez)` la lleva
  suave (por defecto 3/s) y `release()` la devuelve a seguir o a su zona.
- `World.isOnScreen` (lo usan las balas para desaparecer) mira la vista de la cámara con **200 px de
  margen**: la bala de un guardia ligero que dispara desde justo fuera de la vista sigue viva.
- El HUD, los avisos y los menús se pintan sin cámara ni temblor.

### Niveles (`lost.level`, `res/niveles/*.nivel`)
Cada pantalla es un **fichero de texto** que se lee sin librerías (`level/LevelParser` → `level/Level`,
solo datos). `World` monta el nivel y las reglas de su modo (`GameRules`: `SurvivalRules` con las
rondas, `StoryRules` con lo de Historia). Para añadir una pantalla basta con su fichero y apuntarla
con `siguiente` desde la anterior.

**Probar una pantalla suelta**: `LOST_PANTALLA=<fichero sin extensión> ./run.sh` (p. ej. `pantalla3`) hace que
«Modo Historia» empiece en ella sin pasar por su menú. Sin la variable (o si el nombre no existe, con un aviso en la consola), empieza en
la Pantalla 1.

**Formato**: una orden por línea; `#` empieza un comentario. Unidades en píxeles de pantalla, Y hacia
abajo, (0, 0) arriba a la izquierda del nivel. Personajes y decorados se colocan por el **centro de los
pies**.

| Orden | Qué hace |
|---|---|
| `nombre <texto>` | Nombre para el HUD |
| `tamano <ancho> <alto>` | Límites del nivel (la cámara no pasa de aquí) |
| `subtitulo <texto>` | Línea pequeña del rótulo que sale al entrar en la pantalla desde otra |
| `siguiente <fichero>` / `siguiente fin` | Pantalla que viene después (nombre sin `.nivel`); `fin` o sin la orden = última hecha (fin de la demo). Si el fichero no existe, también cae al fin de la demo |
| `lejano <tema>` | Fondo lejano (`res/escenarios/lejano_<tema>.png`) |
| `musica <pista>` | Música en bucle (`res/musica/<pista>.wav`); sin la orden, silencio |
| `jugador <x> <pies>` | Salida del jugador |
| `solido <x> <y> <ancho> <alto> [material] [noagarre]` | Sólido. Material: `suelo`, `pared`, `plataforma`, `techo` o `invisible`; sin él, sale de la forma (≥ 120 de alto pared, ≤ 24 plataforma, si no suelo). `noagarre`: sus bordes no se agarran con el gancho |
| `camara <x> <y> <ancho> <alto> <cx> <cy>` | Zona de cámara fija y centro de la vista |
| `seccion <nombre>` | Empieza un tramo (los `_` se leen como espacios) |
| `control <x> <y> <ancho> <alto>` | Punto de control del tramo: se guarda al entrar; se reaparece en el centro de su borde de abajo |
| `sala <x> <y> <ancho> <alto>` | Habitación del tramo; los enemigos que siguen son de ella |
| `enemigo ligero\|pesado\|ninja\|dron <x> <pies> [mira] [patrulla <x1> <x2> \| quieto]` | Enemigo del tramo (y de la última sala); `mira` 1 o -1 (por defecto -1); `patrulla`: sin activar hace la ronda entre esas dos x; sin `patrulla` recibe una **ronda automática** (ver «Sigilo → Rondas»); `quieto`: se queda parado y mirando adonde mira. En el `dron`, la segunda cifra no son los pies sino **la altura de su centro** (≈ 215 px sobre el suelo); ver «Dron» |
| `escondite contenedor\|armario\|taquilla <x> <pies>` | Escondite sin colisión donde Eclipse puede meterse (`res/escenarios/escondite_<tipo>.png` y `escondite_<tipo>_dentro.png`); `x` = centro, `pies` = suelo. Ver «Sigilo → Escondites» |
| `conducto <x> <y> <ancho> <alto> [cerrado_izq] [cerrado_der]` | Conducto de ventilación (caja exterior; alto 70-74, chapa de 12 px arriba y abajo, que crea la propia orden). Bocas abiertas en los extremos salvo que se cierren. Ver «Conductos» |
| `rejilla <x> <y>` | Rejilla de 64 px en el suelo de un conducto ya escrito: `x` = centro, `y` = suelo del tubo (`y + alto - 12` del conducto), a 40 px o más de sus extremos |
| `cobertura <x> <y> <ancho> <alto>` | Cobertura baja táctica (`ancho ≥ 16`, `alto` 20–56, recomendado 38–40): bloquea balas y vista al agacharse detrás; se puede saltar encima; no agarrable con gancho |
| `cristal <x> <y> <ancho> <alto>` | Panel de cristal rompible (`ancho ≥ 8`, `alto ≥ 16`): bloquea paso y balas entero pero deja ver a través; se rompe de un tajo, dash, onda, golpe o bala, emite ruido y abre el hueco |
| `nodo <x> <pies> [energia\|pulso]` | Objeto de combate apoyado en el suelo (`x` = centro, `pies` = suelo; `32×44` px; por defecto `energia`): cubre balas entero y detona una sola vez al golpearlo o dispararle |
| `laser <x1> <y1> <x2> <y2> <encendido> <apagado> [fase]` | Haz láser entre emisores (`largo ≥ 16`, `encendido > 0`, `apagado` 0 fijo o ≥ 0,50 s; últimos 0,50 s = aviso visible). `fase` opcional en s (por defecto 0) |
| `suelo_elec <x> <y> <ancho> <encendido> <apagado> [fase]` | Tramo de suelo electrificado en `(x, y)` (`ancho ≥ 24`, `encendido > 0`, `apagado` 0 fijo o ≥ 0,55 s; últimos 0,55 s = aviso visible). `fase` opcional en s |
| `vapor <x> <y> <arriba\|abajo\|izq\|der> <largo> <encendido> <apagado> [fase]` | Chorro de vapor desde `(x, y)` (`largo ≥ 40`, ancho 40, `encendido > 0`, `apagado` 0 fijo o ≥ 0,50 s; últimos 0,50 s = aviso visible). Empuja y bloquea la vista activo |
| `oleada <n>` | Los enemigos que siguen son de la oleada n de su tramo (por defecto, la 1). De la 2 en adelante no están al empezar: llegan, ya en combate y con el aviso «REFUERZOS», al caer la anterior |
| `salida <x> <y> <ancho> <alto>` | Salida al aire libre: se abre al limpiar su tramo (todas sus oleadas) y, al entrar, lanza la cinemática final |
| `lluvia <desde x> <hasta x>` | Tramo a la intemperie: llueve |
| `ascensor <x> <y> <ancho> <alto>` | Ascensor que termina la pantalla; se abre al limpiar su tramo |
| `fondo <desde x> <hasta x> <tema> [suelo]` | Fondo medio de ese tramo horizontal; se alinea con su suelo (por defecto, el de la salida) |
| `decorado <tipo> <x> <pies>` | Decorado sin colisión (`res/escenarios/deco_<tipo>.png`) |
| `ambiente <desde x> <hasta x> <oscuridad> [rrggbb]` | Oscuridad ambiente de ese tramo horizontal: 0 = a plena luz, 1 = negro; el color (por defecto `080a18`) es el tono de la sombra. Entre dos zonas se funde en 240 px. Sin ninguna orden `ambiente` ni `luz`, el nivel no se oscurece |
| `luz radial\|techo <x> <y> <radio> <rrggbb> <intensidad> [neon\|averia]` | Luz fija. `radial`: foco redondo de ese radio. `techo`: cono hacia abajo de ese largo (apertura de 76°) con una lámpara dibujada en (x, y). Intensidad 0–1. `neon`: titila; `averia`: se apaga a rachas |

Los colores se escriben **sin `#`** (en el fichero eso empieza un comentario). Un error dice el fichero y la línea. La arena de Supervivencia es `supervivencia.nivel`: mismos sólidos
de siempre, cámara fija y el techo invisible marcado `noagarre`.

- **Agarre**: `World.isGrabbable(sólido)` dice si sus bordes se pueden agarrar (por defecto sí). Los
  agarrables llevan neón en los bordes; los que no, acero apagado.
- **Datos para la IA**: `World.level()` da límites, salas, tramos y enemigos; `World.getSolids()`, todo
  lo sólido; `World.navGraph()`, por dónde se puede ir; `World.lineOfSight` y `World.rayLength`, la vista.

### Sigilo: enemigos sin activar (`Enemy.Awareness`)
- En Historia los enemigos nacen **sin activar** (`DORMANT`): de **ronda** (la de `patrulla` en el nivel o una
  automática; `quieto` los deja parados): van y vienen a 70 px/s y se paran 1,2 s en cada punta antes de girarse), sin perseguir ni
  atacar. En Supervivencia nacen ya en combate, como siempre.
- **Campo de visión**: un cono hacia donde miran de **520 px** de alcance y **±32°**, desde los ojos.
  **Los sólidos lo tapan**: no ven a través de paredes ni plataformas, ni detrás de ellos. Se ve como
  una **luz tenue** (crema, más intensa cerca de los ojos) recortada por los mismos sólidos (rayos
  contra los sólidos, `World.rayLength`); se tiñe de naranja mientras se dan cuenta. Ese cono **ilumina
  de verdad** en la capa de luz: en las oficinas a oscuras se ve lo que ellos ven (ver «Efectos y luz»).
- **Al ver a un jugador** pasan a `NOTICING`: se quedan mirando con un **«!»** rojo que crece encima
  de la cabeza y entran en combate (`ALERT`; el «!» se queda 0,5 s) al cabo de `Enemy.noticeTime()`:
  **ninja 0,25 s, ligero 0,5 s, pesado 1 s** (19/12/2026; antes, 0,35 s para todos). Dentro de ese margen
  se le puede rematar. Si al acabar el tiempo ya no la ven ni la oyen, **no entran en combate**: van a
  mirar al sitio (ver «Ruido»). Un golpe que no los mata (derribo, onda, patada del gancho) los mete en
  combate al momento.
- **Avisan a los de muy cerca**: el que entra en combate, por lo que sea, avisa a los que están a
  **300 px** o menos (entre centros, `StoryRules.ALARM_RANGE`) **en su misma sala** (o, sin sala, a
  los que tampoco tienen), que entran a la vez. Los avisados no avisan a su vez. Ya no despierta toda
  la sala al entrar en ella ni por distancia: hace falta que te vean (*propuesta*).
- **Sin estar en combate no tienen barras de vida ni estamina y mueren de un golpe** (cualquier golpe
  que quite vida: katana, especial, bala devuelta...). El ninja sin activar tampoco hace parry.
- Ya en combate no vuelven a desactivarse, salvo escondiéndose (ver «Escondites»).
- El **guardia ligero de Historia no se baja andando de su plataforma** (`keepToLedges`), salvo para
  seguir su ruta cuando no tiene línea de tiro. Empujado o lanzado, sí cae.

#### Reaparecer en un punto de control (19/12/2026)
- **Fallo real**: al reaparecer en un punto de control se cargan todos los enemigos de ese tramo y los siguientes, y los
  puntos de control caen en mitad de las salas: en el helipuerto de la Pantalla 3 y en dos tramos de la 1 había enemigos con el
  cono encima del sitio de reaparición, así que se daban cuenta nada más cargar y se avisaban unos a otros (en el helipuerto,
  con la ronda de los pesados, todos). Lo reproduce `Sim.checksReaparicion`.
- **Arreglo de raíz** (`StoryRules.Protection`): quien reaparece (tramo de inicio > 0) **no es visible** hasta que se mueve
  más de **48 px**, ataca o hace dash, recibe daño o pasan **6 s** (`RESPAWN_GRACE`). `Enemy.sees` lo consulta (`World.isConcealed`),
  así que tampoco los que están dándose cuenta o buscando la ven. Con Eclipse quieta 3 s, nadie entra en combate ni empieza a
  darse cuenta en ningún punto de control de las tres pantallas, ni siquiera con la ronda en marcha. Los refuerzos de la oleada 2
  del helipuerto siguen llegando en combate. *Propuesta*: el tope de 6 s y los 48 px.

#### Ruido (`World.noise`, `NoiseKind`, 19/12/2026)
- Contrato (lo usa la explosión del dron): `World.noise(x, y, radio, NoiseKind)`. `STEP`: pasos de Eclipse; `DISTRACTION`: algo que se va a
  mirar (una explosión). Con **un sólido en medio** el radio cuenta **la mitad**. Los que pelean no hacen caso.
- Radios de Eclipse (`Player.noiseRadius`, cada paso en `World.makeFootstepNoise`): **andar 140**, **correr 320**, **deslizarse 140** (también el deslizamiento al agacharse corriendo),
  **caer al suelo de 160 a 300** según la velocidad de caída (por debajo de 350 px/s no suena; a 1100 suena 300). **Agachada no se la
  oye nunca**, tampoco al aterrizar agachada con menos de 700 px/s (~110 px de caída); desde más alto, sí. El dash y estar quieta no
  suenan; escondida, tampoco. *Propuesta*: el dash silencioso y los umbrales de caída.
- `STEP`: quien lo oye sin pelear se **gira hacia el sitio** y empieza a darse cuenta (el «!»), igual que si la viera. Al acabar el
  tiempo entra en combate si la ve o la sigue oyendo (0,3 s de memoria); si no, va a mirar el sitio.
- `DISTRACTION`: va **andando al sitio por su ruta del `NavGraph`** (120 px/s), mira alrededor **3 s** (se gira cada segundo) y
  **vuelve a donde estaba** para retomar su ronda. Tope de 10 s por trayecto: si no puede llegar (sitio inalcanzable), mira desde
  donde llegó y vuelve; nadie se queda atascado.
- Encima de la cabeza: el «!» rojo al darse cuenta y un **«?» ámbar** mientras va a mirar o busca (`Awareness.SEARCHING`). Los dos se pintan con `Fonts.text` (hasta 38 px, sin negrita).

#### Remate silencioso (`World.tryTakedown`, `Player.State.TAKEDOWN`, 19/12/2026)
- Con el botón de atacar y un enemigo que **no está en combate** (de ronda, dándose cuenta o buscando) a **90 px** (entre centros, a
  su altura y con línea de visión) —**130 px desde el aire**— Eclipse aparece justo **detrás** de él (si no cabe por un sólido o no
  hay suelo, **delante**; si en ningún lado, no hay remate) y lo elimina **sin ruido**: sin sonido, sin sacudida, sin avisar a los
  cercanos. **Dura 0,45 s** y es invulnerable. Animación: la tira del ataque corriendo (`ataque_carrera`); sin sprite nuevo.
- **Testigos**: el que no pelea y mira al muerto o a Eclipse (cono, sólidos) empieza a darse cuenta; los demás, no.
- Sin alcance de remate, el golpe normal sigue matando de uno al que no pelea, pero **hace ruido y avisa** a los de su sala a 300 px
  (`GameRules.loudKill`; antes el muerto desaparecía antes de poder avisar).

#### Rondas (19/12/2026)
- Todo enemigo de Historia sin `patrulla` ni `quieto` recibe una **ronda automática** (`StoryRules.autoPatrol`) sobre su superficie:
  hasta **240 px** a cada lado, con **20 px de margen** contra bordes y paredes, sin atravesar nada, con las paradas de siempre
  (1,2 s) en las puntas. Van **desfasadas** (cada una empieza 0,5 s más tarde, hasta 2,5 s). Con menos de **60 px** de recorrido se
  quedan donde están pero **se giran cada 2-3 s**. `quieto` los deja parados. Para que la ronda no los lleve a ver la entrada, el
  ligero de la primera sala de la Pantalla 3 lleva `patrulla 650 760` explícita.

- **Rondas a mano** (19/12/2026): en las salas con pisos y en las arenas (atrio final de la 1, patio de la 2, ático,
  azotea y helipuerto) casi todos llevan `patrulla` y mirada escritas, buscadas probando combinaciones en la
  simulación para que **ningún sitio de paso esté a la vista más del 85 % de un minuto** (*propuesta*; `Sim.checksColocacion`).
  Para lograrlo y compensar los drones se quitaron 6 guardias (1 en la Pantalla 2 y 5 en la 3).

#### Escondites (`world/Hideout`, `Level.Hideout`, 19/12/2026)
- Orden `escondite <contenedor|armario|taquilla> <x> <pies>`. Sin colisión; el contenedor es bajo y ancho (88×52 px), el armario
  (48×80) y la taquilla (36×76) son altos. Dibujos de `.sim/escenarios/make.py` (`escondite_<tipo>.png` y `escondite_<tipo>_dentro.png`,
  con **dos ojos cian en una rendija** para saber dónde está Eclipse).
- **Entrar**: en el suelo, a ≤ 44 px de él y a su altura, **arriba** (flanco, umbral 0,6, como el ascensor); encima sale el glifo «W
  Esconderse». **Salir**: arriba otra vez («Salir»), **saltar** o **atacar** (si hay uno a alcance de remate, lo remata). Entre un
  cambio y otro, 0,3 s. Dentro: no se mueve, no la ven (`World.isConcealed`) ni la oyen, no le dan balas ni golpes, no se cura ni usa el
  gancho. Cabe uno por escondite; en coop cada jugador se esconde por su cuenta y los enemigos pasan al otro si lo ven
  (`World.nearestLivingPlayer` ignora a los escondidos).
- **Si nadie la ve esconderse** (ningún enemigo en combate con línea de visión a ≤ 800 px, ni sin activar con ella en el cono): los
  que la perseguían `loseTrack`: van al último sitio donde la vieron (o al escondite), buscan 3 s con el «?», vuelven a su sitio y
  **patrullan otra vez sin activar**: sin barras, rematables, pueden volver a alertarse y a avisar (`fighting` se limpia), y **no
  recuperan vida**. Perder de vista solo pasa escondiéndose: una esquina no basta.
- **Si alguien la ve esconderse**: ese, los que avisa (`raiseAlarm`) y los demás que ya estaban en combate (*propuesta*: aquí todos
  convergen) **esperan fuera** a **120, 140 o 160 px** (por turnos y por lado, para no taparle la salida), mirando al escondite,
  **sin atacar ni rendirse**, sin límite de tiempo. Al salir pelean con **0,4 s** (`Enemy.STAKEOUT_GRACE`) antes de su primer ataque.
- **Colocación** (*propuesta*): dos por sala con pisos y al menos uno en cada tramo con enemigos, menos el pasillo del
  duelo con el ninja —14 en la Pantalla 1, 10 en la 2 y 10 en la 3—. Taquillas en mantenimiento, atrio y pozo;
  contenedores en almacén, galería, patio, fachada, azotea y helipuerto; armarios en oficinas, laboratorios y planta
  ejecutiva. **Ninguno queda encima del recorrido de una ronda** ni tapa un decorado (`Sim`).
- Supervivencia y Entrenamiento no cambian: todos nacen en combate y no hay escondites.

### Dron (`world/Drone`, 19/12/2026)
Enemigo que vigila desde arriba: «un ataque directo lo hace caer y explotar, siempre en la dirección del golpe». Las cifras
son *propuestas*.

- **Vuelo**: 48×28 px, flota a 200-230 px sobre el suelo que tiene debajo (sube y baja con las plataformas) con un balanceo
  suave (solo en el dibujo). No atraviesa sólidos. Sale a la altura con la que se coloca, ajustada a ese margen.
- **Ronda**: horizontal a 110 px/s. Vale `patrulla` y `quieto`; sin ellos, ronda automática de hasta **300 px** a cada lado
  hasta donde haya hueco a su altura.
- **Vista**: un foco **hacia abajo** de 380 px y ±35° que barre ±20°. Los sólidos lo tapan y alumbra en la capa de luz. Es
  **sordo**: ni pasos ni explosiones lo alertan (sí el aviso de un compañero).
- **Al verla**: entra en combate en **0,4 s** y avisa a los cercanos como los demás. La sigue a unos **220 px** en horizontal
  (170 px/s) y **dispara sin parar**: una bala cada **0,7 s**, con un destello del cañón de **0,25 s**, a **1000 px/s** y **1 de
  vida** (×1,25 en coop). La bala va a donde estaba Eclipse al empezar el destello, así que se esquiva; se para como las demás.
- **Cómo llega a ella** (no usa el `NavGraph`): sin línea de tiro durante 0,5 s, **baja** hasta la altura del pecho y **luego
  avanza** (si tiene la plataforma justo debajo, retrocede hasta poder bajar); si algo lo frena, lo rodea por arriba o por abajo
  (desvíos de 120 en 120 px, hasta 840). No resuelve laberintos: en un recoveco sin hueco se queda flotando.
- **No se rinde**, salvo que Eclipse se esconda sin que la vean: busca (130 px/s), mira 3 s y vuelve a su ronda. Si la ve
  esconderse, **espera encima** del escondite sin disparar.
- **Cae de un solo golpe**, sin barras: katana (cualquier golpe del combo), dash especial, patada del gancho, contraataques,
  onda expansiva o enemigo lanzado. Sale **en la dirección del golpe** a **900 px/s** con gravedad, dando vueltas y soltando
  chispas; recto hacia abajo, **a plomo a 1300 px/s**. Aturdir, tumbar, empujar y quitar estamina no le hacen nada.
- **Parry a su disparo**: la bala devuelta apunta a donde estará el dron (le da siempre en campo abierto) y lo lanza en la
  dirección de la bala. Este apuntado adelantado vale para todas las balas devueltas, también las del guardia ligero.
- **Explota** al tocar suelo, pared, techo o un enemigo (tope 4 s en el aire): **140 px**, mata a todo enemigo que alcance
  (también en combate y con estamina), **sin atravesar paredes** y sin dañar a ningún jugador. A otro dron no lo mata en el
  acto: lo tira. Temblor de 9 px, destello, aro, chispas, humo y `EXPLOSION`.
- **Atrae**: `World.noise(x, y, 700, DISTRACTION)`; los que no pelean van a mirar, sin entrar en combate.
- **Sin remate silencioso**. No estorba al jugador (se le atraviesa). Cuenta como enemigo para limpiar un tramo.
- **Dónde** (*propuesta*): ninguno en la Pantalla 1; 2 en la 2 (servidores y patio) y 3 en la 3 (fachada y dos en la
  azotea), todos con algún guardia a menos de 500 px y sin ver ningún punto de control. En el Entrenamiento es la cuarta
  fila del menú (sale de la cabina y sube). En Supervivencia no sale.
- **Código**: extiende `Enemy` para heredar avisos, rondas, escondites y gancho, y sobrescribe moverse, recibir golpes y la
  vista. `Enemy` no sabe que existe: solo ofrece ganchos generales (`isFlying`, `autoPatrolRange`, `canBeTakenDown`,
  `blocksPlayer`, `strikeAway`, `takeBullet`, `blast` y los de la visión).

### Salas con pisos (19/12/2026)
Las nueve salas de cámara fija de 560 px de alto (tres por pantalla) conservan ancho, puertas, cámara y puntos de control,
y dentro tienen **2 o 3 pisos** de losas de 20 px (`suelo`). Cifras *propuestas*:
- **Tres pisos**: losas a 200 y 400 px del suelo (libres: 180, 180 y 160 px). **Dos pisos**: losa a 220 px (libres: 200 y 320).
- **Huecos de mantenimiento** de 160 px con un escalón (`plataforma` de 90 px) a media altura y pegado a un lado: saltos de
  100-110 px. Los otros 70 px quedan libres para que hasta el pesado suba desde abajo. Cada losa tiene **al menos dos subidas**.
- **Sin rampas** (*propuesta*). Los pasos bajos solo existen como **conductos** (ver «Conductos»), que el `NavGraph` no
  cuenta como suelo: así nadie intenta meterse ni se queda contra ellos.
- Las losas tapan los conos. Guardias pesados, ligeros y ninjas siguen a Eclipse a cualquier piso (`Sim.checksSalas`).
- Luces de techo bajo cada losa y decorado por pisos.
- `World.rayLength` descarta primero los sólidos que quedan fuera del alcance del rayo: con los pisos, la capa de luz se
  salía de sus 2 ms.

| Pantalla | Sala 1 | Sala 2 | Sala 3 |
|---|---|---|---|
| 1 (oficinas) | 2 pisos, un hueco a cada lado | 3 pisos, dos huecos por losa | 3 pisos con atrio central arriba |
| 2 (laboratorios) | 3 pisos | 2 pisos y una mesa alta | 3 pisos, hueco alto pegado a la pared |
| 3 (planta ejecutiva) | 2 pisos | 3 pisos, dos huecos por losa | 3 pisos, pasarela alta abierta a los dos lados |

### Conductos (`world/Duct`, `world/DuctTakedown`, 19/12/2026)
Tubos de chapa colgados del techo, de una losa o de una pasarela por los que solo cabe Eclipse. Rutas **opcionales**:
las salas se pasan igual sin ellos. Todas las cifras son *propuestas*.
- **El tubo**: 72 px de alto, 48 de hueco (agachada mide 34, de pie 64) y chapa de 12. Sus sólidos son de verdad: las balas
  dan en ellos. El gancho no agarra sus esquinas; sí sus **bocas**.
- **Entrar**: saltando hacia una boca (se perdona: a 20 px de ella y con los pies entre 30 px por encima y 36 por debajo de
  su suelo, empujando o con agacharse pulsado; si va a dar con la cabeza por debajo junto a la boca, se la aparta), andando
  desde una plataforma a su altura, o con el gancho. Entra agachada.
- **Salir**: por las bocas, o con **abajo + saltar** sobre una rejilla.
- **Sin sitio no se levanta** (regla general, `Player.isCramped`, vale también para el túnel de 60 px de la Pantalla 1):
  aunque suelte agacharse, no salta, ataca, carga, cura, engancha ni contraataca; el dash es un deslizamiento. Lo que la
  pondría de pie (acabar un deslizamiento, caer abatida, aparecer junto al compañero) la deja agachada.
- **Oculta**: dentro no la ven ni la oyen (deslizarse sí suena) y ni golpes ni balas la tocan. Si la perseguían y nadie la
  vio meterse, la pierden; si la vieron, esperan **repartidos por las salidas** (bocas y rejillas), a 60-100 px de cada una,
  sin atacar. Es la misma regla que los escondites (`GameRules.playerHid`). Los enemigos y el dron no entran ni lo usan.
- **Dibujo**: chapa opaca con juntas, remaches y rendijas; con alguien dentro la cara se funde a un 22 % en 0,2 s. Las
  rejillas dejan caer un haz de luz. Si no va pegado a lo de arriba, cuelga de tirantes.

**Remates desde la rejilla.** Agachada sobre ella (±40 px) con un enemigo **que no está en combate** debajo (a ≤ 60 px del
centro de la rejilla, hasta 220 px por debajo y visible a través de ella) sale una flecha sobre él y los glifos:

| Remate | Cómo | Quién | Dura | Qué pasa |
|---|---|---|---|---|
| Subirlo | atacar | ligero y ninja (el pesado no cabe) | 0,7 s | Sin ruido ni cuerpo; ella sigue dentro, al borde del hueco |
| Caer encima | abajo + atacar | los tres | 0,5 s | Golpe sordo (ruido de distracción, 160 px); acaba agachada en la sala |

- Invulnerable mientras dura. Testigos, como el remate normal (`World.alertWitnesses`). El dron no se puede rematar.
- La rejilla usada para **subir** queda **abierta y colgando** el resto del intento: no vuelve a servir para subir (sí para
  caer encima, asomada al borde); dentro del tubo se **salta** el hueco (saltar junto a él, mirando al otro lado) y andando
  hacia él se cae. Un guardia sin activar que pasa por debajo se para **2 s** a mirarla con el «?», una vez.
- Caer encima no abre la rejilla (*propuesta*: el precio ya es quedar a la vista en la sala).
- Animaciones: `conducto_agarrar`, `conducto_caer` y `conducto_rematar` (`.sim/sprites/make.py`). El que sube usa su postura de
  siempre, con un forcejeo y un **cable** desde la rejilla (*propuesta*: la tira de «lanzado» parecía que salía volando).

**Dónde están** (en `res/niveles/`):

| Pantalla | Dónde | Rejillas (quién pasa) | Cómo se llega |
|---|---|---|---|
| 1 | Primera sala de oficinas, planta alta (x 7340-7640) | una (ligero) | saltando desde la planta alta, por cualquiera de las dos bocas, iluminadas |
| 1 | Almacén, colgado bajo la pasarela (x 11060-11560) | dos (ligero y pesado) | saltando desde el suelo |
| 2 | Segundo laboratorio, planta baja (x 1820-2380) | dos (ligero y pesado) | saltando desde el suelo |
| 3 | Segunda sala ejecutiva, planta baja (x 1800-2240) | una (ninja) | saltando desde el suelo |

### Coberturas, peligros y objetos de combate (`world/LevelInteractive`, 22/12/2026)
Repertorio de piezas interactivas opcionales para que los niveles combinen recorrido, sigilo y combate sin tocar el motor.
Todas son **100 % opcionales** (un nivel sin ellas activa el atajo `empty` de `LevelInteractive` con coste nulo) y se
dibujan en **pixel art estricto a grano `2×2`** (`PixelDraw`, alineado a `Sprite.SCALE = 2`, sin `BasicStroke`, `drawLine`
ni `fillOval`, con pools fijos de esquirlas y aros sin reservas por fotograma). Al reiniciar nivel o punto de control,
todas las piezas vuelven a su estado inicial (cristales enteros, nodos intactos, ciclos en su `fase`). Todas las cifras
son *propuestas*.

- **Coberturas bajas (`world/Cover`, orden `cobertura <x> <y> <ancho> <alto>`)**:
  - Sólido táctico bajo (`ancho ≥ 16`, `alto` de 20 a 56 px; recomendado `38–40` px), no agarrable con el gancho.
  - Detrás y agachada (34 px), Eclipse queda protegida de las balas (el barrido de bala en `Bullet.update` impide atravesar
    coberturas delgadas y enciende un destello en el borde balístico) y fuera de la línea de visión de los enemigos. De pie
    o al saltar por encima no la cubre; además se puede saltar y apoyarse encima (y los enemigos navegan sobre ella en el
    `NavGraph`).
  - Aspecto: parapeto blindado azul acero con remaches, franja de peligro ámbar/oscuro y borde superior balístico cian.
- **Cristales rompibles (`world/BreakableGlass`, orden `cristal <x> <y> <ancho> <alto>`)**:
  - Sólido mientras está entero (`ancho ≥ 8`, `alto ≥ 16`; p. ej. `16×140` vertical o `120×16` horizontal), pero marcado en
    `World.transparentSolids`: **bloquea paso y balas, no la vista** (los conos de visión atraviesan el cristal).
  - Se rompe de un solo impacto por tajo de Eclipse, **dash o dash especial** (rotura previa al movimiento para atravesarlo
    sin frenar), onda expansiva, golpe enemigo, enemigo lanzado o bala (la bala que lo rompe se detiene al estallarlo).
  - Al romperse quita su sólido (`World.removeSolid`, el `NavGraph` se actualiza solo), lanza esquirlas pixel art `2×2`,
    sonido, sacudida ligera (`2,5 px`), pulso en el mando (`HitFeedback.onGlassBreak`) y ruido de distracción
    (`SHATTER_NOISE = 380` px) que atrae a los guardias dormidos cercanos. Deja los anclajes metálicos con restos dentados.
- **Objetos de combate (`world/CombatProp`, orden `nodo <x> <pies> [energia|pulso]`)**:
  - Caja táctica de `32×44` px apoyada en el suelo (por defecto `energia`); mientras está entera actúa como cobertura compacta
    y detiene balas.
  - Reacciona una sola vez (`spent`, imposible disparar dos veces) a tajo, dash especial, onda expansiva, golpe enemigo,
    enemigo lanzado o bala: quita su sólido, dispara anillo pixel art `2×2`, chispas, luz, `Sound.EXPLOSION`, parada breve
    (`HitStop.Kind.LIGHT`), vibración (`HEAVY_HIT`), ruido de distracción (`520` px) y cadena (`0,10 s`) con otros nodos en su radio.
  - **`energia`** (núcleo ámbar, radio `170` px): `2,5` de daño, `55` de estamina, `1,1 s` de aturdimiento y empuje `420` px/s a enemigos con línea de visión (derriba drones).
  - **`pulso`** (núcleo cian PEM, radio `200` px): `0,5` de daño, `100` de estamina (rompe guardia al instante), `1,8 s` de aturdimiento y empuje `280` px/s.
  - **Regla de seguridad del jugador**: si lo detona Eclipse (tajo, especial, onda o bala devuelta), no daña a los jugadores; si lo dispara o golpea un enemigo a ≤ `100` px de Eclipse, hace `1,0` de daño (nunca mata de golpe desde vida sana).
- **Ciclo común de peligros periódicos (`world/HazardCycle`)**:
  - Con `apagado > 0`, el periodo es `encendido + apagado` dividido en: `apagado - aviso` seguro (`OFF`) → **`aviso` visible y seguro (`WARNING`, ≥ 0,45 s)** → `encendido` (`ACTIVE`). Con `apagado == 0` es fijo (`ACTIVE`). `fase` (opcional, en s) desfasa baterías de peligros.
  - El reloj avanza con `dt` del mundo (se congela durante `HitStop`).
- **Láseres (`world/LaserHazard`, orden `laser <x1> <y1> <x2> <y2> <encendido> <apagado> [fase]`)**:
  - Aviso visible de **`0,50 s`** (emisores parpadeantes + línea discontinua ámbar `2×2`, sin daño).
  - En `ACTIVE`: haz rojo-carmín con núcleo blanco `2×2` (radio `4` px, comprobado contra `.cuerpo`) y luz roja. Hace **`1,5`** de daño al jugador (con invulnerabilidad, retroceso y `HitFeedback`) y **`2,0`** + `0,5 s` de aturdimiento a enemigos (con enfriamiento de `0,6 s`, útil para empujar enemigos al haz).
  - **Regla de dash**: el dash normal y el dash especial atraviesan un láser activo sin daño (sin activar esquiva perfecta ni cámara lenta).
- **Suelos electrificados (`world/ElectricFloor`, orden `suelo_elec <x> <y> <ancho> <encendido> <apagado> [fase]`)**:
  - Aviso visible de **`0,55 s`** (bornes iluminados y miniarcos ámbar a ras de la placa, sin daño).
  - En `ACTIVE`: arcos eléctricos quebrados `2×2` en una franja de `14` px sobre `(x, y)` con luz ámbar. Al pisarlo hace **`1,5`** de daño y repele a Eclipse hacia arriba (`vy = -420`) para no quedar atrapada (el dash o el salto lo evitan); a enemigos terrestres les hace `1,5` de daño y `0,45 s` de aturdimiento (enfriamiento `0,7 s`).
- **Chorros de vapor (`world/SteamJet`, orden `vapor <x> <y> <arriba|abajo|izq|der> <largo> <encendido> <apagado> [fase]`)**:
  - Aviso visible de **`0,50 s`** (boquilla temblando con destello ámbar y bocanadas cortas, sin empuje ni ocultación).
  - En `ACTIVE`: columna densa gris-cian `2×2` de `40` px de ancho pintada detrás de los personajes (para no tapar a Eclipse) con luz suave. No quita vida: empuja en su dirección (`arriba` levanta hasta `-520 px/s` superando la gravedad para saltos con ritmo; lateral empuja hasta `420 px/s`, atravesable en dash) y **bloquea `lineOfSight` y `rayLength`** mientras dura, formando cortinas de sigilo intermitentes.
- **Rendimiento y capturas**: verificado con `.sim/lost/world/CapturasPeligros` (capturas en `orq/capturas/peligros/`): la sala final de Pantalla 1 se mantiene en ~`4,9 ms`/fotograma (sin subida) y una sala con las seis piezas activas a la vez ronda ~`3,9 ms`/fotograma.

### Modo Historia y Pantalla 1 (`world/StoryRules`, `res/niveles/pantalla1.nivel`)
- **Pantalla 1**: una planta de la torre corporativa, **17840 × 1500 px** (casi 14 pantallas de ancho),
  sin boss. Ampliada el 18/12/2026 al doble: las zonas de antes siguen en su orden y se intercalaron cuatro
  nuevas (*). Dificultad creciente: 0 enemigos → 1 ligero → 4 → 1 → salas de oficinas → sigilo → carrera →
  combate → duelo del ninja → sala final. Un **punto de control al entrar en cada zona** y uno a mitad
  en las largas (las salas de oficinas, el atrio y la galería). Cada bala quita 3 de vida, así que **nunca hay
  más de 2 ligeros a tiro uno de otro** antes de la sala final (la Sim lo comprueba).
  1. **Inicio \*** (x 40–2400, tramo `inicio`): vestíbulo muy iluminado (0,04), **sin enemigos** ni textos.
     Cajas de 60 y 110 px para saltar; un **túnel de 60 px de hueco** (de pie no cabe: agachado o deslizándose
     con dash); un **muro de 340 px** que se sube por dos escalones de plataformas o **corriendo por su pared**.
  2. **Plataformas** (x 2400–5400, tramos `plataformas` y `entreplanta`): el atrio de antes (plataformas a 110–120 px,
     entreplanta, foso con paredes de 340 y 580 px; 4 ligeros). Revisado: el **foso** tenía una salida solo por
     la pared; ahora tiene **dos plataformas más** (escalones de 110 px) y se sale saltando. Sube de y 1400 a 820.
  3. **Mantenimiento \*** (x 5400–6800): hueco vertical en penumbra azul con lámparas ámbar. Una escalera de
     plataformas (110 px) sube a un **muro de 330 px** que cierra el suelo (cara corrible, esquina agarrable con
     el **gancho** desde el suelo); luego una pasarela sube y baja (plataformas a 380, 270 y 380) con **1 ligero**
     arriba, y se baja de un salto.
  4. **Oficinas** (x 6800–10560, tramos `oficinas`, `oficinas_2`, `oficinas_3`): tres salas de 1200 × 560 con la
     puerta abajo (140 px), cada una con **cámara fija**, su punto de control y **2 o 3 pisos** (ver «Salas con pisos»).
     Guardias repartidos en pisos distintos: ligero arriba y pesado abajo en las dos primeras; en la tercera, pesado
     abajo y un ligero en cada piso alto.
  5. **Almacén \*** (x 10560–12400, tramos `almacen` y `almacen_2`): **sigilo con dos caminos**. Por **abajo**, entre un
     ligero de espaldas, un pesado de ronda y otro ligero de espaldas al final; por **arriba**, plataformas de
     120 px y una **pasarela de 800 px** sobre la ronda del pesado (la pasarela le tapa la vista al cono). Techo a
     y 160 con lámparas colgadas.
  6. **Galería \*** (x 12400–14800, tramos `galeria` y `galeria_2`): **carrera** de 1300 px con techo bajo (y 480–540):
     un ligero en el suelo y otro en una plataforma que ven todo el pasillo, y cajas de 60 px de cobertura:
     deslizarse, cubrirse o devolver balas. Después el **combate intermedio** a tres alturas: 2 ligeros en
     plataformas, 1 pesado de ronda y otro de guardia (sala de 1060 × 620).
  7. **Pasillo** (x 14800–16040): **un ninja solo**, con cámara fija para el duelo (igual que antes).
  8. **Sala final** (x 16040–17840): se baja de un salto (480 px); **plataformas a 110 y 220 px** (antes, 130 y 260,
     al límite del salto: *propuesta*) con 3 ligeros, 2 pesados y 2 ninjas, y el **ascensor en el centro**. La pared
     de la izquierda (480 px) sirve para volver a subir. Se llega al ascensor desde cualquier punto del suelo.
  - **Recorrible** (comprobado en la Sim con el grafo de navegación y las capacidades del jugador: bordes de hasta
    130 px, huecos de hasta 220): de la salida al ascensor, sin fosos sin salida, y todas las plataformas se alcanzan.
    Gancho, correr por la pared y voltereta solo dan atajos.
- **Ascensor** (`world/Elevator`): cerrado con luz roja mientras quede algún enemigo de la sala final;
  al limpiarla se abre (puertas que se separan en 0,6 s, luz verde que late, flecha que sube y baja) y
  sale «ASCENSOR ACTIVO» en grande. Dentro, en el suelo y **pulsando arriba** (stick > 0,6), termina
  la pantalla.
- **Puntos de control**: se guarda el tramo más avanzado cuya área de control pisa un jugador vivo
  («PUNTO DE CONTROL» sobre él). Al reintentar, se empieza allí con los enemigos de ese tramo y los
  siguientes; los de tramos anteriores no vuelven. El HUD dice «Pantalla 1 · <tramo>».
- Al terminar: si el nivel tiene `siguiente` (y existe), pasa a esa pantalla; si no, el fin de la demo.

#### Encadenado de pantallas (`ui/LevelTransition`, `World.Carry`, 18/12/2026)
- **Fundido**: 0,8 s a negro con el mundo congelado; 2,2 s de rótulo (nombre de la pantalla que llega en
  grande y su `subtitulo` debajo, con 0,4 s de entrada y salida), durante el cual se carga la pantalla nueva;
  0,8 s desde negro, ya jugando. Tiempos *propuestas*. Pausa y fin de partida no se mezclan con él.
- **Se conserva** (`World.carry()`): la **vida** de cada jugador con un mínimo de **la mitad** (3 de 6; el
  abatido llega también con media), las barras de **poder** y de **lanzamiento**, y el **coop**: si el jugador 2
  estaba y su mando sigue conectado entra con el 1 (enemigos reforzados). Todo lo demás (recargas de onda y
  cura, combo, gancho) empieza de cero. *Propuestas.*
- Se empieza en el tramo 0 de la nueva pantalla (el punto de control es el principio). **Reintentar** vuelve
  al punto de control con el estado con el que se entró a la pantalla (y con el compañero si entró en medio).
- **Cadena de la demo**: Pantalla 1 → (ascensor) → Pantalla 2 → (ascensor) → Pantalla 3 → (salida del helipuerto) →
  cinemática final → «FIN DE LA DEMO» → menú. La Sim la recorre entera con la máquina de estados de `Game`
  (`checksCadena`). La Pantalla 3 lleva su `subtitulo`: «Plantas ejecutivas y azotea».

### Pantalla 2: las plantas de I+D (`res/niveles/pantalla2.nivel`)
**10 900 × 1800 px**, 4 zonas (punto de control al entrar en cada una), solo guardias ligeros, pesados y ninjas
(11 / 6 / 4 más 2 drones = 23 enemigos, frente a los 29 de la Pantalla 1: 18 / 8 / 3), todos sin activar y colocados para el sigilo.
1. **Laboratorios** (x 40–4200, suelo a y 1600): tres salas de 1360 × 560 con **cámara fija**, puerta abajo
   (140 px) y **pisos** (ver «Salas con pisos»). Fríos y bien iluminados (0,16; una lámpara titila).
   Sala 1: pesado abajo y ligero en el piso del medio; sala 2: pesado y ligero abajo, ligero arriba; sala 3: ligero
   abajo, ninja en medio y ligero arriba.
2. **Hueco de servicio** (x 4200–5040): pozo de 840 px hasta la losa de arriba. Se sube con **6 plataformas en
   zigzag** (cada 120 px, huecos de 90 px, alcanzables de un salto) o corriendo por la pared izquierda
   (1260 px). Penumbra (0,80) con neón cian y lámpara roja con avería. Un ninja en la plataforma de
   1000 y un ligero vigilando el borde de arriba.
3. **Sala de servidores** (x 5040–7600, suelo a y 760): casi a oscuras (0,92), solo LED de los racks y una
   lámpara rota. Seis **racks de 120 px** (cobertura: tapan el cono de visión y sirven de plataforma):
   2 pesados de ronda, ligeros sobre los racks y **un dron** por encima (sustituye al ninja del fondo).
4. **Patio de servicio** (x 7600–10860, suelo a y 1000; se baja de un salto de 240, y se vuelve a subir por
   la pared): combate abierto con plataformas a 120, 240 y 360 px, focos en el lucernario (0,42), **un dron** y el
   **ascensor** al centro (se abre al limpiarlo; `siguiente pantalla3`). 3 ligeros en alturas, 2 pesados y
   2 ninjas, todos de ronda.
- Escenario nuevo en `make.py` (funciones propias, con su propio generador de azar para no alterar lo ya
  hecho): fondos medios `laboratorio`, `hueco` y `patio` (la sala de servidores reutiliza `servidores`) y
  decorados `mesalab`, `tanque`, `brazo` y `rackled`. Fondo lejano: la ciudad de siempre.

### Pantalla 3: plantas ejecutivas y azotea (`res/niveles/pantalla3.nivel`)
Última de la demo: **11400 × 2100 px**, 38 enemigos (32 colocados, de ellos 3 drones, y 6 de refuerzo), **sin jefe** y sin
`siguiente`: su salida lanza la cinemática final. Todo son *propuestas*. Un punto de control por tramo:
1. **Planta ejecutiva** (x 40–3780): recepción, despachos y sala de juntas; tres salas de 1200 × 560 de
   **cámara fija** con **pisos** (ver «Salas con pisos»), con 2, 4 y 4 enemigos (aquí ya hay ninjas de ronda).
2. **Ático** (x 3820–5560): una sala de 800 px de alto con altillos a 120 y 240 px; 6 enemigos.
3. **Fachada** (x 5600–6900): se sale a una terraza con lluvia y se sube de y 2000 a 760 por fuera: pasarelas
   de limpiacristales de 120 en 120 px y, al final, 400 px corriendo por la pared. Una cornisa a y 1300 impide
   subirla entera corriendo desde abajo. Caerse es volver a la terraza, no morir. 4 guardias y **un dron** en la terraza.
4. **Azotea** (x 6900–8900): maquinaria, vallas de neón y un patio hundido entre paredes de 340 px; 3 guardias y **dos drones**.
5. **Helipuerto** (x 8900–10860): **dos oleadas de 6** (2 pesados, 2 ligeros y 2 ninjas; después 1, 2 y 3). Los
   refuerzos salen por las puertas de las casetas y los ninjas caen del cielo. Al limpiarlo, «HELIPUERTO DESPEJADO» y la
   salida (`world/RooftopExit`) pasa de rojo a verde: basta con entrar.

El borde derecho de la azotea lo cierran sólidos invisibles apilados de **menos de 120 px**, que así no cuentan como
pared a la que pegarse. **Ambiente**: interiores a 0,52 y 0,48 con luz cálida; exterior a 0,26–0,34 con la luz del
eclipse y neones. **Lluvia** (`world/Rain`): dos capas inclinadas por el viento, solo dibujo (~0,5 ms).

### Cinemática final (`world/EscapeCutscene`)
Al entrar en la salida se quita el control y, en **22 s**, con el propio motor: bandas negras y el eclipse → plano corto
de **las llaves del jefe** en la mano de Eclipse, que aprieta el mando (no se explica cómo las tiene) → llegan 13
guardias y ninjas por la izquierda, desde arriba y por el borde → baja el transporte blindado (foco, polvo,
temblor) → corre y salta dentro mientras disparan → despega entre chispas → se aleja sobre la ciudad hacia el
eclipse → fundido y «FIN DE LA DEMO». Sin diálogos.
- **Todo va con un solo reloj**: cada plano tiene su segundo, así que siempre acaba. Los jugadores se mueven con su
  física y una entrada escrita; quien no haya subido en el segundo 13 sube igual. Los enemigos son figurantes
  y nadie hiere a nadie.
- **Saltarla**: confirmar, Esc/Start o Intro (en ella Start no pausa). No hace caso en los primeros 0,8 s, por si se llega
  machacando el salto.
- **Coop**: suben los dos; a 0,4 s, en negro, cada uno se coloca en su marca, entero y en pie aunque estuviera abatido. El
  jugador 2 no puede entrar a mitad.
- **Enganche del jefe**: en `pantalla3.nivel`, un tramo nuevo con él antes de la `salida` y la línea `salida` debajo de
  ese tramo; se abrirá al caer y la cinemática no cambia.
- **Dibujos**: `cine_transporte…` (cerrado, abierto, inclinado y dos tamaños de lejos) y `cine_llaves…`, en
  `make.py` (`images_cine`). Los personajes usan las animaciones que ya había.
- Se probó fuera de la ventana: las capturas las hace `.sim/lost/world/CapturasP3.java` en `/tmp/pantalla3-*.png`.

### Escenarios (`world/Scenery`, `world/SceneryTheme`, `res/escenarios/`)
Cuatro capas con parallax en **pixel art estricto a escala 2** (`Scenery.SCALE = 2`: 1 px de arte = 2×2 px de
pantalla, mismo grano único que los personajes y efectos), con alfa binario (0 o 255), paletas acotadas por
zona (referencia `zonas_concepto.png`) y trama ordenada Bayer 4×4 en lugar de degradados borrosos. Generado
por código modular en `.sim/escenarios/` (`make.py`, `art.py`, `tex.py`, `p1.py`, `p1_props.py`, `p23.py`,
`p23_props.py`, `modos.py`, numpy + Pillow; los PNG se commitean).

| Capa | Parallax | Qué es |
|---|---|---|
| Fondo lejano (`lejano_ciudad`, `lejano_cima`) | 0,15 horizontal, 0,10 vertical | `lejano_ciudad` (960×400 → 1920×800): ciudad nocturna en 3 planos con cielo tramado, neones discretos y el eclipse. `lejano_cima` (960×420 → 1920×840): cielo de tormenta sobre nubes, gran eclipse en (250, 130) de arte y agujas de torres. Dos carriles de tráfico aéreo en bloques 2×2 |
| Fondo profundo (`profundo_<tema>`) | 0,30 horizontal, 0,25 vertical | Arquitectura interior lejana propia de cada tramo (480×280 → 960×560; 480×400 en `atico`, 480×760 en `fachada`/`azotea`): tornos del vestíbulo, huecos de ascensor, racks, brazos robóticos y vapor tramado en I+D, torres vecinas o cuadrícula de entrenamiento. En salas cerradas (`mantenimiento`, `servidores`, `almacen`, `galeria`, `pasillo`, `hueco`) es **opaco**, evitando pintar la ciudad detrás |
| Fondo medio (`medio_<tema>`) | 0,50 | Estructura arquitectónica de 3 vanos (480 px de arte = 960 px en pantalla antes de repetir) con identidad por pantalla y zona: **Pantalla 1** azul acero frío (vestíbulo, atrio, oficinas con conductos de techo, servidores, mantenimiento, almacén, galería, pasillo, sala final), **Pantalla 2** verde-cian industrial (tríos de tanques bio, pasarelas con franjas de peligro amarillas, hueco y patio), **Pantalla 3** madera/ámbar cálida con ascensores cepillados (`ejecutiva`, `atico`) y exterior lluvioso (`fachada`, `azotea`), más `arena` (Supervivencia) y `entrenamiento` (resuelto por `SceneryTheme` sin tocar `entrenamiento.nivel`) |
| Juego | 1,0 | Sólidos con **12 familias de texturas por zona** (`tex_<familia>_suelo/relleno/pared/plataforma/techo`, `SceneryTheme`), remates metálicos en plataformas y paredes alineados a la rejilla 2×2, sombra bajo la chapa del suelo y bordes legibles (**cian** arriba agarrable, **magenta** en paredes agarrables, **acero apagado** si no se agarra). Decorado, escondites, conductos y cinemática en grano 2×2 y alfa binario |

- **Legibilidad**: brillo medio de `lejano_ciudad` ~18/255 (`lejano_cima` ~25), de todos los `profundo_*`
  (≤ 27/255) y `medio_*` (≤ 30/255) y de las superficies pisables de la capa de juego ~60–67/255 (sin grandes
  manchas saturadas de los colores de personaje: violeta, naranja, rojo o ámbar).
- **Rendimiento**: las imágenes se amplían ×2 con vecino más cercano una sola vez al cargarlas (`TYPE_INT_RGB`
  para las opacas y `TYPE_INT_ARGB_PRE` para las transparentes); las salas cerradas saltan el fondo lejano.
  Medido con `Capturas`: **~4,2 ms por fotograma** en la sala final (antes ~5,4 ms; ~4,8 ms en azotea con
  lluvia), sin tarjeta gráfica.
- **Lluvia y remates (rejilla 2×2)**: `Rain` pinta tres capas en bloques de 2×6 más salpicaduras 2×2 sobre los
  bordes superiores expuestos en tramos con `lluvia`; `Lighting.renderFixtures` adapta la carcasa de las
  lámparas de techo al estilo de la zona y refleja su parpadeo; `Elevator` y `RooftopExit` añaden detalle
  arquitectónico alineado a múltiplos de 2 px.
- **Propuesta, no hecho**: capa de primer plano (> 1,0); se dejó fuera para no tapar la acción.

### Efectos y luz (`world/Effects`, `world/Lighting`, `world/GameOptions`)
Una capa que no toca la jugabilidad (la hitbox de las balas, el parry y la IA siguen igual).

**Balas como trazadores** (`Bullet`, `PixelDraw`): dibujo en pixel art 2×2 estricto alineado al grano único del juego
(`Sprite.SCALE = 2`, solo `fillRect` en bloques discretos, sin `BasicStroke`, líneas suavizadas ni óvalos): trazo de
36 px orientado según su velocidad (borde exterior de 3 celdas que se afina a 1 en la cola, cuerpo de color, tramo
delantero caliente, núcleo blanco y **cabeza en rombo/cruz pixel art** de 5×5 celdas en la punta), con una **estela**
Bresenham 2×2 de sus últimas 8 posiciones (cada 1/90 s). Roja la del enemigo; **cian** la devuelta por parry. Hitbox:
la misma, 12×12 px.
- **Fogonazo del arma** (`Effects.muzzle`): abanico escalonado de bloques 2×2 y cruz pixel art de 0,09 s (con luz de
  radio 150), distinto en el guardia ligero (ámbar cálido + humo leve) y el dron (rojo-naranja).
- **Impactos distintos**: en pared o sólido (`Effects.impact`), deja un **agujero/marca** pixel art (cruz de 5×5 celdas
  y centro oscuro de 2×2) con brasa caliente los primeros 0,35 s que se desvanece en 10 s (últimos 3 s) junto a chispas
  Bresenham 2×2 y polvo; en personaje, chispas direccionales sin marca en pared; al desviarla la espada o el dash
  especial (`Effects.deflect`), abanico de chispas y destello **cian**.

**Partículas y marcas** (`Effects`): pools fijos sin reservas por fotograma (**512 partículas**, **96 manchas** de
sangre, **48 marcas** de bala en pared, **48 casquillos** y **24 destellos**; si se llenan, se pisan los más viejos).
Coordenadas de mundo, con descarte fuera de vista. Se pintan en dos pasadas: *suelo* (manchas, marcas, casquillos,
polvo y sangre, que la luz oscurece) y *emisiva* (chispas, brasas de impactos recientes y destellos, sobre la oscuridad).
- **Polvo**: al deslizarse (cada 0,045 s, atrás), al **arrancar un dash** (5 nubes atrás; 8 en especial; y estela cada
  0,04 s en suelo), al aterrizar con velocidad > 450 px/s, al frenar corriendo (> 380 px/s y pierde > 45 px/s en un
  paso, cada 0,06 s) y a los dos lados de la onda expansiva. Se desvanece en ~0,6 s.
- **Casquillos** (`Effects.casing`): expulsados por el guardia ligero hacia arriba y atrás en cada disparo (el dron no
  suelta casquillos). Giran en el aire, rebotan en los sólidos, se tumban al frenarse y duran 4,5 s (desvaneciendo el
  último segundo).
- **Sangre**: solo si el golpe **quita vida sin guardia** (enemigo roto) o mata; `Enemy.consumeBlood()` da la
  vida perdida. Gotas = 5 + 5 por punto de vida perdida (tope 44); ×1,8 en el último golpe del combo
  (`HEAVY`) y ×2,6 al matar (`FATAL`); sale en la dirección del golpe. Caen (gravedad 1500) y al tocar un
  suelo dejan una **mancha** que dura 9 s y se desvanece los últimos 3. Los jugadores heridos sangran
  igual. Contra la guardia (estamina) salen **chispas**; el parry ya tiene las suyas.
- **Opciones → «Sangre: Sí/No» y «Vibración: Sí/No»** (`GameOptions.blood()`, `GameOptions.vibration()`, guardadas en
  `~/.local/share/lost/opciones` por `core/OptionsStore`). Con «Sangre: No» la sangre se sustituye por chispas.

### Sensación táctil (`world/HitStop`, `world/HitReaction`, `world/AttackBuffer`, `world/HitFeedback`)
Capa de respuesta al golpe que no altera daño, tiempos de combate ni navegación (*propuestas* de números):
- **Parada al impacto** (`HitStop`): congela el mundo en tiempo real (el temblor, la cámara y el registro de entradas
  guardadas siguen activos). Se suma con un tope absoluto de **0,115 s** (~7 pasos a 60 fps) y no actúa durante la
  cámara lenta de caída/abatido:
  - golpe normal (`LIGHT`): **0,030 s** (~2 pasos);
  - golpe recibido por el jugador (`PLAYER_HIT`): **0,048 s** (~3 pasos);
  - parry (`PARRY`): **0,062 s** (~4 pasos);
  - último golpe del combo / enemigo estrellado (`HEAVY`): **0,078 s** (~5 pasos);
  - muerte de enemigo (`KILL`): **0,095 s** (~6 pasos).
- **Destello y retroceso visual** (`HitReaction`, en `Entity`): al recibir un golpe, el sprite da un **destello blanco**
  de **0,055 s** (con cola roja hasta 0,12 s en enemigos; Eclipse no desaparece al parpadear mientras dura el blanco) y
  un **retroceso visual** de **6 px** (ligero) u **11 px** (fuerte/mortal) en la dirección 2D del golpe que decae
  cuadráticamente en **0,12 s**, sin mover la hitbox.
- **Chispas direccionales** (`Effects.hitSparks` / `deflect`): en cada impacto salen chispas y un destello en la
  dirección 2D real del golpe (cálidas en golpes, cian al desviar balas), coordinadas desde `HitFeedback` con llamadas
  de una línea en `World`.
- **Ataque guardado** (`AttackBuffer`): pulsar atacar hasta **0,12 s** antes de poder atacar (final del golpe anterior,
  deslizamiento, bloqueo de ataque, parada al impacto...) guarda la intención y dispara el ataque en el primer paso
  disponible. Se limpia al ejecutar el ataque, iniciar otra acción o recibir un golpe.

**Iluminación** (`Lighting`): capa **encima del mundo y debajo de lo emisivo y el HUD**. Es un lienzo a un
**tercio de resolución** (3×3 px de pantalla) que se rellena con la oscuridad ambiente de la zona; cada luz es
un sprite pre-calculado (radial o cono, por color) que **quita oscuridad** (se suman) y deja un velo de su
color (32 %). Presupuesto ≤ 2 ms: medido, **~1,4–1,8 ms** a 1280×720 sin tarjeta gráfica (la mezcla final
se reparte en 8 tiras en paralelo cuando se pinta en memoria; con ventana se hace de una vez). A media
resolución (2×2) pasaba de 2,8 ms, de ahí el tercio.
- **API para otros sistemas**, cada fotograma, en `World.collectLights()` (o desde `GameRules.collectLights`):
  `lighting.addLight(x, y, radio, 0xRRGGBB, intensidad)` y
  `lighting.addCone(x, y, largo, ángulo, mitadDeApertura, 0xRRGGBB, intensidad)` (ángulo 0 = derecha,
  π/2 = abajo). Con un `Shape` de más (en coordenadas de mundo), el cono **se recorta** a esa forma.
  Las luces dinámicas se olvidan al pintar. Acceso: `World.lighting()` (y `World.effects()` para chispas/sangre/polvo).
- **Luces de los enemigos** (`Enemy.collectLights`, 18/12, *propuesta* de números):
  - **Cono de visión** (solo sin activar): intensidad 0,6, y 0,85 mientras se dan cuenta. Recortado a la misma
    forma que se pinta, así que los sólidos lo tapan y solo ilumina lo que ven (520 px, ±32°). Se pide más largo
    (×1,3) y abierto (±45°) de lo que ven para que el borde de la zona de peligro se distinga.
  - **Porra eléctrica** del pesado: luz en la punta, que tiembla un poco. Radio 90 e intensidad 0,45 en la mano,
    crece durante el aviso y llega a 190 y 1 en el golpe. Ámbar; azul en la estocada, como su aviso. La punta se
    busca en el propio dibujo (`Sprite.electricTip`, por los colores `ELEC` de `make.py`): vale para todas las
    animaciones. Consecuencia: en la oscuridad al pesado se le localiza por la porra.
- **Sobre la luz** se pintan también las barras de los enemigos, el «!» y la línea de puntería del ligero
  (`Enemy.renderOverlay`): son avisos y a oscuras no se leían.
- **Luces propias del mundo**: destello del disparo (radio 150, 0,09 s), balas (radio 90), chispas de choque, el ascensor (rojo
  fijo / verde que late, con un haz hacia abajo al abrirse), **neón de los bordes agarrables** (una luz cada
  260 px, cian arriba y magenta en las caras de pared, máx. 16 por fotograma) y un **brillo mínimo de 150 px
  alrededor de cada jugador** (Eclipse se lee siempre).
- **Pantalla 1** (ver `pantalla1.nivel`; 18/12 ampliada: inicio clarísimo 0,04; mantenimiento 0,55 con lámparas ámbar, una con avería; almacén 0,74 con lámparas colgadas; galería 0,82 (carrera, luces rojas) y 0,58 (combate)): atrio claro (0,10, focos blancos fríos); oficinas casi negras (0,88)
  **solo con las lámparas de techo** (dos por sala, una titila y otra tiene avería); pasillo del ninja en
  penumbra (0,78) con neones magenta/cian y una lámpara roja con avería; sala final (0,64) con lucernarios y
  la luz del ascensor. **Supervivencia**: arena a 0,08, dos lámparas de techo y un foco central.
- Propuesta, no hecho: mapa de normales / sombras proyectadas por los sólidos (las luces, salvo el cono de visión, atraviesan paredes).

Todos los números están como constantes al principio de cada clase, para
ajustarlos al probar.

## Arte y sonido
Estética **cyberpunk en pixel art** (decisión de Zia, 16/12). Escenarios: ver «Escenarios».

### Sprites
Los personajes tienen ya **diseños provisionales** (18/12/2026), dibujados por el generador
`.sim/sprites/make.py` encima del esqueleto de cada postura (capas de ropa, armadura y accesorios a
partir de las articulaciones): cualquier animación nueva sale con el diseño sin tocar nada más. Para
cambiar un diseño se edita `draw()` y las paletas de arriba del fichero, y se regeneran los PNG
(`python3 .sim/sprites/make.py res/sprites [hoja]`).

- **Eclipse (`jugador`)**: pelo blanco bajo una capucha (asoman mechones), antifaz violeta, traje oscuro
  ajustado, capa negra unida a la capucha que **sigue `tail` de la postura** (cae quieta, vuela en
  dash/carrera/salto), dos pistolas enfundadas en los muslos (decorativas) y katana de filo violeta.
  Se lee sobre fondos oscuros con **luz de borde fría** (azul claro) en los bordes de arriba y de atrás de
  lo oscuro. El acento violeta no lo usa ningún enemigo.
- **Jugador 2**: la misma Eclipse con el acento **naranja**. Ya no es un tinte sobre todo el sprite:
  `Sprite.secondPlayer` cambia píxel a píxel los 6 colores exactos del acento (`E_ACC` y `E_BLADE` del
  generador) por naranjas (`Sprite.RECOLOR_P2`, en caché por fotograma). Si se tocan esas paletas, hay que
  tocar la tabla (la Sim lo comprueba: todo el violeta pasa a naranja y lo demás no cambia).
  Los tintes de estado (dash, golpe, curar...) siguen siendo capas semitransparentes, igual en los dos.
- **Ninja (`espadachin`)**: ninja cibernético atlético (hombros anchos, cintura fina), casco con visor y
  cresta, peto y hombrera grises, acento **rojo**, katana (la hoja ya no es «espada»).
- **Guardia pesado (`bruto`)** y **guardia ligero (`tirador`)**: uniforme azul marino y chaleco gris con
  bandas reflectantes **ámbar** (acento de la corporación). El pesado (cuerpo ×1,45) lleva casco con visera
  oscura y hombreras, y **porra eléctrica** de 15 px de arte (antes 24) con punta y arcos amarillos; el
  ligero, gorra con placa y pistola.
- **Porra más corta → ajustes (propuesta)**: el `.arma` del porrazo se regenera solo con el dibujo (grosor
  2,0, antes 2,5) y `Brute.CLUB_REACH` baja de 80 a **64** px para que el golpe no llegue más lejos de lo que
  se ve. Al fusionar, los ataques nuevos bajan igual: estocada de 95 a **80** (empieza a 70 px, antes 80) y
  barrido de 80 a **64**, con sus estelas y `.arma` a juego. A ajustar al probar.

- Los golpes enemigos que se pueden parar llevan al lado un `.arma` con dónde está el arma en cada
  fotograma (ver «Parry»).
- Una tira por animación en `res/sprites/<personaje>/<animación>.png`, con los fotogramas en
  fila de izquierda a derecha. Cada fotograma es un **cuadrado del alto de la tira**, así que
  el número de fotogramas sale del tamaño y se puede cambiar.
- Cada píxel del dibujo son **2×2 en pantalla** (`Sprite.SCALE`): el juego equivale a 640×360.
- El personaje mira a la **derecha**, centrado a lo ancho y con los **pies en el borde de abajo**.
  Hacia la izquierda se pinta en espejo.

| Personaje | Alto del cuerpo | Lado del fotograma | Animaciones |
|---|---|---|---|
| `jugador` | 40 (38-39 en guardia, escala 2) | 112 | 41 tiras con dos espadas (`.sim/sprites/nativo/`): `quieto` (8), `andar` (10), `andar_atras` (8), `girar` (6), `correr` (10), `saltar` (8), `caer` (8), `voltereta` (10), `agacharse` (5), `agachado_andar` (8), `deslizar` (8), `dash` / `dash_arriba` / `dash_diagonal_arriba` / `dash_diagonal_abajo` / `dash_abajo` / `dash_sitio` (6) y `dash_atras` (8), `ataque1`-`3` / `ataque1b` / `ataque2b` / `ataque_arriba` / `ataque_abajo` / `ataque_pared` (10), `ataque_carrera` (12), `patada` (6), `pared` (6), `pared_subir` (10), `pared_bajar` (6), `cargar` (6), `curar` (8), `lanzar` (6), `golpeado` (5), `abatido` (8), `conducto_agarrar` (8), `conducto_caer` (6), `conducto_rematar` (6), `gancho_lanzar` (4), `gancho_tiron` (6) |
| `tirador` | 31 | 64 | `quieto`, `andar`, `apuntar`, `disparar`, `apuntar_agachado`, `disparar_agachado`, `aviso_culatazo`, `culatazo`, `aturdido`, `lanzado`, `derribado`, `trepar`, `saltar` |
| `espadachin` | 35 | 144 | `quieto`, `andar`, `aviso1`-`3`, `tajo1`-`3`, `recuperar`, `aviso_dash`, `dash`, `dash_arriba`, `dash_abajo`, `dash_diagonal_arriba`, `dash_diagonal_abajo`, `aviso_salto`, `salto_ataque`, `tajo_salto`, `parry`, `aturdido`, `lanzado`, `derribado`, `trepar`, `saltar`, `pared_subir` |
| `dron` | 14 (48×28 px) | 32 | `volando` (luz cian), `combate` (roja), `disparo`, `cayendo`; los dibuja `.sim/sprites/dron.py` |
| `bruto` | 40 | 144 | `quieto`, `andar`, `aviso`, `porrazo`, `aviso_estocada`, `estocada`, `aviso_barrido`, `barrido`, `recuperar`, `aturdido`, `lanzado`, `derribado`, `trepar`, `saltar` |

- `efectos/tajo_…` es la estela del golpe del jugador, aparte del cuerpo porque sale en 8
  direcciones. Mide 96 px de arte y se pinta centrada en la zona de golpe: su arco es cerrado y curvo
  alrededor del cuerpo y la punta llega al borde de fuera de los 94 px de alcance.
- **Katana**: hoja de 19 px de arte y mango de 4,5 (unos 3/4 de la altura del cuerpo; la hoja, 1,4
  veces la pierna). Algo más larga que una real para que se lea en pixel art. El lado de 96 del jugador deja sitio a la katana.
- **Eclipse lleva la katana** siempre en la mano (también corriendo, en la pared, curando
  o abatido), y la capa se queda atrás con el movimiento. Las animaciones
  buscan ser dinámicas: anticipación antes de cada acción, seguimiento después (la katana y la
  capa llegan tarde), la cadera que sube y baja y posturas inclinadas hacia el movimiento.
  - **Correr**: tronco muy echado, brazos estirados atrás y la katana horizontal atrás.
  - **Pared**: quieto, agazapado como una araña (los dos pies contra la pared por debajo de la cadera,
    las dos rodillas dobladas hacia delante, una mano en la pared; listo para saltar); **subiendo, corre por ella** con el cuerpo casi perpendicular a la pared e inclinado
    hacia arriba, sin agarrarse (es el ciclo de correr girado 90°); bajando, agachado frenando con
    un pie y una mano y la katana arriba por la velocidad.
  - **Combo**: 7 fotogramas por golpe; el 0 es la preparación, el 1-3 el corte (cuando da) y el
    resto, seguimiento y vuelta a la guardia.
  - Enemigos: más preparación en los avisos (guardia pesado y ninja se cargan antes de levantar el arma),
    un fotograma de impacto tras cada golpe y el retroceso del disparo más marcado. Sus tiempos no cambian.
- Las animaciones de acciones se reparten en lo que dura cada una (`during`), así que nunca se cortan
  ni se congelan; la Sim lo comprueba en el combo, el dash, la pirueta, la voltereta y el deslizamiento.
- **Tintes**: el estado se avisa echando un color por encima del dibujo: azul en el dash, dorado
  en la carga y el especial, verde al curarse, gris con el ataque bloqueado o abatido, rojo en el
  enemigo que recibe un golpe y naranja (o cian, en el dash del ninja) en los avisos.
  El jugador 2 no lleva tinte: se distingue por el acento naranja (ver arriba).

#### Generador nuevo de pixel art y comparativa Escala 2 vs Escala 1 (22/12/2026, rama `dic22/arte-base`)
Para ganar detalle manteniendo **pixel art estricto** (decisión de Zia, 22/12: el píxel se ve a tamaño
de juego, alfa **estrictamente 0 o 255** incluso en estelas, paleta cerrada sin degradados ni suavizado,
0 píxeles sueltos y **mismo grano en todo el juego**), el motor admite **escala por personaje**
(`Sprite.scaleOf(String name)`): conviven las tiras actuales (escala 2 por defecto) con tiras nuevas a
escala 1 o 2 durante la transición. Un personaje fija su escala con un fichero `res/sprites/<personaje>/escala`
(`1` o `2`, o en memoria con `Sprite.setScale`), sin tocar `Player`, `Enemy` ni `WeaponTrack`. `Animation`
etiqueta cada fotograma con su personaje para que `Sprite.draw`, `Sprite.secondPlayer` y `Sprite.electricTip`
apliquen su escala solos, y las pistas `.arma`/`.cuerpo` consultan el mismo `Sprite.scaleOf(name)`.

- **Camino técnico elegido — por código usando las láminas de Nano Banana solo como referencia visual**:
  se probaron ambos caminos sobre `quieto` (8 f), `correr` (10 f) y `ataque1` (10 f con doble espada) frente
  a `eclipse_lamina.png` (`orq/capturas/arte-base/comparacion_codigo_vs_piezas.png`). Recortar y encoger la
  lámina (estilo cómic, 672 px) introduce moteado en el traje oscuro, rompe los filos finos en diagonales,
  deja costuras en la capa y rigidiza articulaciones; el camino por código da pixel art limpio con alfa 0/255,
  paleta cerrada estricta, capucha picuda y antifaz legibles, filos continuos y escala a las 41 animaciones
  y a los enemigos. `piezas.py` (`--modo piezas`) se conserva solo como utilidad de contraste.
- **Elección de escala (abierta a decisión de Atlas sobre capturas reales 1280×720)**:
  el generador produce los mismos sprites, inercia y pistas `.cuerpo`/`.arma` en las dos opciones candidatas,
  comparadas sobre escenas reales completas de Pantalla 1 y Pantalla 2 con HUD y luces
  (`orq/capturas/arte-base/comparacion_escala_p1_1280x720.png`, `comparacion_escala_p2_1280x720.png` y
  `comparacion_escala_zoom_x3.png`). Regla rectora: **gana la que se lea claramente como pixel art con más
  detalle; ante la duda, escala 2**, y el grano elegido mandará en todo el juego (personajes, balas, efectos,
  escenarios y menús):
  - **Opción Escala 2 (`--escala 2`, más píxeles de arte que la vieja 32×2)** (*propuesta*): altura de referencia
    **40 px de arte** (**38-39 px** en guardia × 2 = **76-78 px** en pantalla, celda cuadrada **112×112**;
    hojas de 20 y 18,3 px de arte, grosor `.arma` 1,89 px). Comparte el grano 2×2 exacto de los escenarios y
    enemigos actuales y se lee con grano de pixel art muy nítido incluso en pantalla de 8".
  - **Opción Escala 1 (`--escala 1`, resolución nativa)** (*propuesta*): altura de referencia **74 px de arte**
    (**70-71 px** en guardia × 1 = **70-71 px** en pantalla, celda cuadrada **192×192**; hojas de 35 y 32 px
    de arte, grosor `.arma` 3,29 px). Permite mayor finura en silueta y placas, pero exige pasar también
    escenarios, enemigos y efectos al grano 1×1 para no mezclar tamaños de píxel.
- **Paleta cerrada de Eclipse (32 colores opacos exactos; alfa 0 o 255 en todo el sprite, 0 fuera de paleta, 0 sueltos)**:
  - Contorno exterior (1): `#0E0F1A` (`E_OUT`).
  - Traje oscuro (4): `#42485C`, `#32374A`, `#242838`, `#191C2A` (`E_SUIT`).
  - Placas tácticas acero-pizarra (4): `#747E94`, `#586076`, `#40465A`, `#2C3042` (`E_ARMOR` — hombreras, peto, brazales, rodilleras y grebas para separarse del fondo oscuro).
  - Capucha y capa (4): `#3E3E52`, `#2E2D40`, `#201F30`, `#151422` (`E_CAPE`).
  - Botas, guantes y cinturón (3): `#363A4A`, `#262937`, `#1A1C28` (`E_BOOT`).
  - Fundas, pistolas en los muslos y empuñaduras (3): `#5E6476`, `#444858`, `#2C2E3C` (`E_GUN`).
  - Pelo blanco (3): `#F6F8FF`, `#CED6EA`, `#96A0BA` (`E_HAIR`).
  - Piel (3): `#F0C6AA`, `#D29C82`, `#A06C5C` (`E_SKIN`).
  - Acento violeta (3) y filo energético (3) — **exactamente los 6 colores que `Sprite.secondPlayer` (`Sprite.RECOLOR_P2`) cambia a naranja para el jugador 2**:
    `#C45CFF`→`#FF9628`, `#9640D6`→`#D66C18`, `#682A9E`→`#9E480E`, `#ECCEFF`→`#FFE0AA`, `#C48CF6`→`#FFB05C`, `#9660CC`→`#CE7C2E`.
    Las estelas de tajo (`E_SMEAR_*`) usan esos mismos 3 colores con **alfa 255 puro** (sin semitransparencia),
    así que también pasan automáticamente a naranja en el jugador 2.
  - Luz de borde fría (1): `#92D4FF` (`E_RIM`) en cantos expuestos hacia arriba y atrás de la ropa oscura.
- **Uso del generador (`.sim/sprites/nativo/`)**:
  - `paletas.py` (paletas cerradas, recoloreado J2 y cuantización), `esqueleto.py` (cinemática inversa de
    dos huesos, soporte de dos espadas `w`/`w2` y `grip`/`grip2`, simulador de inercia de capa y pelo
    `simular_secuencia`, conversor `desde_make` y exportación `.cuerpo`/`.arma`), `lienzo.py` (rasterizador
    de pixel art estricto alfa 0/255), `eclipse.py` (`personaje_eclipse(escala)` para 1 y 2, dibujo y
    posturas), `piezas.py` (contraste con láminas), `generar.py` (CLI) y `capturas_prueba.py`.
  - Para generar cualquier animación nueva en la escala que se decida basta describir sus posturas (`P(...)`)
    y ejecutar:
    `python3 .sim/sprites/nativo/generar.py <carpeta_salida> --escala 2 [--debug hoja.png]`
    (o `--escala 1`).
  - Escribe `escala`, `<anim>.png`, `<anim>.cuerpo` (6 cápsulas) y, en ataques, `<anim>.arma` (un segmento por
    espada activa separados por ` | `, o `-` si no corta) en píxeles de arte desde el centro de los pies.
- **Eclipse completa a Escala 2 con dos espadas (22/12/2026, rama `dic22/eclipse`)**:
  - Las **41 tiras** de `res/sprites/jugador/` (más `res/sprites/jugador/escala` = `2`, 41 `.cuerpo` y 10 `.arma`)
    pasan al generador nuevo (`.sim/sprites/nativo/eclipse_movimiento.py` para las 31 de movimiento/estados y
    `eclipse_ataques.py` para los 10 ataques; se generan con
    `python3 .sim/sprites/nativo/generar.py res/sprites --escala 2 --conjunto todas --validar`).
  - **Celda y grano**: `112×112` px de arte × escala `2` (`76–80 px` de alto en pantalla), alfa estrictamente
    `0` o `255` (incluidas todas las estelas), paleta cerrada de 32 colores (`0` fuera de paleta, `0` píxeles
    sueltos) y recoloreado naranja completo del jugador 2 en las 41 tiras (incluidas las estelas de tajo).
  - **Dos espadas en todas las acciones**: en guardia/movimiento/pared/gancho/curar/abatido se distinguen las
    dos hojas (agarre normal y revés); en los 9 ataques de espada (`ataque1`–`3`, `1b`, `2b`, `_arriba`, `_abajo`,
    `_pared`, `_carrera`) trabajan en cortes alternos, tijera cruzada y doble simultáneo exportando **2 segmentos
    simultáneos** en `.arma` (` | `) en los fotogramas de cruce. En `patada` (6 f), ambas hojas van recogidas atrás
    y `.arma` sigue la pierna delantera (`cut_kick`).
  - **Estelas externas `efectos/tajo_*.png` (*propuesta*)**: `Player.render()` deja de pintar la estela externa
    semitransparente (`alpha = 150, 235`) encima de Eclipse, porque duplicaba la estela sobre las nuevas tiras
    (que ya integran estelas sólidas 0/255 alineadas a ambas hojas y recoloreables en J2). Los PNG de
    `res/sprites/efectos/` se conservan en disco sin romper `Sim.STRIPS`.
  - **Alturas de `.cuerpo` y tiempos verificados**: agachada (`agacharse`, `agachado_andar`) mantiene la cabeza
    en ≤ 38 px de pantalla (esquiva balas al pecho a 44,8 px y la estocada del pesado a 39 px); `deslizar`
    mantiene todos sus 8 fotogramas en ≤ 42 px; `dash_atras` usa 8 fotogramas para caber entera en los 9 pasos de
    `DASH_TIME = 0,15 s`; `ataque_carrera` (12 f) separa sus dos tajos dobles en f5 justo en `RUN_SECOND_SLASH`.
  - **Rendimiento**: 5,71 ms/fotograma en la sala final de Pantalla 1 (media de 300 f, dentro de los +2 ms de
    margen sobre la base de 5,1 ms). Capturas de verificación en `orq/capturas/eclipse/`.

### Sonido
| Efecto (`audio/Sound`) | Cuándo suena |
|---|---|
| `HIT`: espada contra un cuerpo | Cualquier golpe que quita vida, a jugadores y a enemigos (también balas, rebote y choques al lanzar) |
| `KILL`: golpe más fuerte y sangriento | El golpe que mata a un enemigo, en lugar del normal |
| `PARRY`: choque de espadas | Cualquier parry: del jugador, del ninja y al devolver balas con el especial. En los menús, confirmar, volver y abrir la pausa |
| `DASH` | Dash, deslizamiento, dash especial y dash del ninja. En los menús, cambiar de opción |
| `SWING`: katana cortando el aire | Cada ataque del jugador, acierte o no (si acierta, suena además el golpe). Corto (0,16 s) y agudo, distinto del dash; más bajo que el golpe |
| `EXPLOSION`: chasquido, bola de fuego y bombo | El dron al estrellarse (sintetizado, `.sim/sonido/dron.py`) |
| `SHOT`: pistola | Cada bala del guardia ligero y del dron. Grabación real de un disparo de .357 Magnum (1,1 s con su cola); avisa de peligro |
| `SHOCKWAVE`: golpe grave y aire | La onda expansiva |
| `CHARGE`: zumbido que sube 1 s | Cargar el especial; se corta al soltarlo, cancelarlo o recibir un golpe |
| `HEAL`: acorde que se abre y dos notas | Curarse; se corta si un golpe la interrumpe |
| `HOOK`: cable y enganche | El gancho |
| `ELEVATOR`: timbre y puertas | El ascensor se abre |
| `ALERT`: dos notas secas | Un enemigo ve a alguien, a la vez que su «!» |
| `TIME_SLOWS` / `TIME_RESUMES` | El tiempo se frena / vuelve a la normalidad |

- **Música**: una pista en bucle por pantalla (orden `musica` del nivel), más la del menú. Al cambiar, una se desvanece
  (0,6 s) y entra la otra. En la pausa sigue, de fondo. Va con el mundo: en cámara lenta también se frena y se apaga,
  y al caer todos se detiene con el tiempo.
- El salto no suena. El especial suena a dash y, si da a alguien, además a golpe.
- **Cámara lenta**: todo lo que suena se frena al 40 % (más largo y más grave) y se
  apaga con un filtro de agudos (2 kHz). La velocidad se desliza en unos 0,05 s, así
  que se oye caer el tono de lo que ya sonaba. En la pausa, los menús suenan normales.
- **Caída de todos los jugadores**: el sonido se frena con el tiempo hasta pararse (ver «Fin
  de partida») y se corta al salir la pantalla, para que nada a medias siga sonando en ella.
- Origen y licencia de las grabaciones (todas CC0): `res/sonido/CREDITOS.md`.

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
- **Pantalla completa** (`core/Window`): el juego empieza así; se cambia con `F11` o en Opciones.
  Se dibuja siempre en un lienzo de 1280×720 y la ventana lo amplía sin deformarlo, con franjas
  negras si la pantalla no es 16:9. No cambia la resolución del monitor: es una ventana sin marco
  del tamaño de la pantalla. El cursor se esconde. El cambio se pide desde cualquier hilo y se
  aplica entre dos fotogramas, porque hay que cerrar la ventana y crear otro búfer.
- **Hilos**: la ventana se crea en el EDT de Swing; el juego corre en el hilo `game-loop`. Cerrar con la X avisa al juego (`stop()`) y el bucle termina de forma ordenada.
- **Ratón**: sus botones entran por `Keyboard` como teclas con código propio
  (`MOUSE_LEFT`...), así una acción puede ir en cualquiera de los dos. No se apunta
  con él: los ataques van hacia donde marcan las teclas de movimiento.
- **Teclado** (`input/Keyboard`): Swing escribe el estado en vivo; al principio de cada paso se toma una foto (`poll()`). `isDown()` para acciones continuas, `wasPressed()` para acciones de una vez. Un toque que empieza y acaba entre dos fotos cuenta un paso (`tapped`): en un PC lento se perdía. Al perder el foco se sueltan todas las teclas.

### Mundo y combate
- Unidades en píxeles y segundos; `World` pasa a cada paso su duración (1/60 s).
- Choques con el escenario por ejes separados (`Entity.move`): primero X y
  luego Y, así se sabe contra qué lado se ha chocado. Si no hay movimiento
  vertical (`vy == 0`: quieto, o flotando en un dash o una carga), se sondra
  1 px bajo los pies para que `onGround` no dependa de la gravedad.
- `World` resuelve el combate después de mover a todos y muestrear sus armas (`WeaponTracker`),
  delegando todos los impactos en un resolutor único (`world/CombatResolver`) que calcula punto de
  contacto y dirección (`HitGeometry.Contact`) y los aplica en orden fijo: parrys, golpes enemigos,
  balas contra `.cuerpo` (radio `Bullet.BODY_RADIUS = 2` px, barridas desde el paso anterior; radio
  `6` px para parry), devolución de balas con el dash especial, ataque del jugador, perforación del
  dash especial, enemigos lanzados y empuje entre cuerpos.
- **Vista de depuración (`F3`, `world/HitboxOverlay`)**: alterna el dibujado encima de los sprites de
  las cápsulas de `.cuerpo` (verde), los segmentos activos de `.arma` (rojo/amarillo) con su barrido
  (naranja) y el trazo de las balas. También disponible en capturas con `--hitboxes` (`Capturas`) y en
  `.sim/lost/world/CapturasGolpes`.
- La cámara lenta de la esquiva perfecta se hace pasando a enemigos y balas un
  paso más corto; el jugador sigue a velocidad normal.

### Animaciones (`lost.sprite`)
- `Animation` guarda los fotogramas y **no lleva la cuenta** de por dónde va: quien la usa dice en
  qué momento está. Andar y correr avanzan con el **camino recorrido**, no con el tiempo, para que
  los pies vayan al ritmo del suelo (y de espaldas salga al revés); las acciones se reparten en lo
  que duran, así que cambiar un tiempo del combate no descuadra su dibujo.
- `Sprite` pinta un fotograma apoyado en los pies, en espejo si hace falta y con su tinte.
- El **combate sigue al dibujo** mediante `SegmentTrack` (`.arma` en todas las tiras de ataque y
  `.cuerpo` en todas las tiras de personaje, escalados desde un único punto `Animation.scaleFor`,
  preparado para escala por personaje y dos espadas); el choque con el escenario sigue usando la caja
  física de siempre (64 de pie, 34 agachada).
- Qué dibujo toca lo decide cada personaje en `currentFrame()`; `Animation.frameOf` devuelve en O(1)
  la animación y el índice del fotograma actual para alinear `.cuerpo` y `.arma`. Las del jugador
  están en `world/PlayerAnimations`.

### Sonido (`lost.audio`)
- **Mezclador a mano** (`Mixer`) sobre `javax.sound.sampled`, en su propio hilo y en
  bloques de 10 ms (unos 40 ms de búfer). No se usan los `Clip` de Java porque no
  permiten cambiar la velocidad, que es lo que necesita la cámara lenta.
- El mundo y los menús solo conocen la interfaz `SoundPlayer`: piden un `Sound` y no
  saben cómo se mezcla. Las pruebas le pasan una que solo apunta lo pedido.
- Cada efecto elige al azar entre sus grabaciones y varía el tono hasta un 6 %. El mismo
  no se repite antes de 30 ms: un tajo que da a tres enemigos no suena el triple.
- **Música** (`MusicTrack`): WAV en **IMA ADPCM** mono (4 bits por muestra), con un decodificador propio que
  descomprime sobre la marcha. Java no lee OGG ni MP3 y sin comprimir serían unos 70 MB en vez de 18. Las pistas
  duran compases exactos, así que el bucle es la pista entera. Las prepara `.sim/sonido/musica.py`.
- Sin tarjeta de sonido, el juego funciona igual, mudo.

### Mandos
- SDL3 llamada desde Java con la API FFM (`input/Sdl`), sin librerías de Java.
- Stick izquierdo con zona muerta circular (25 %) y recorrido reescalado.
- Glifos dibujados con Java2D según el último dispositivo usado (teclado, Xbox
  o PlayStation).
- Capa de entrada por jugador (`input/PlayerInput`): el mundo y el personaje
  solo piden una entrada, sin saber de qué dispositivo viene. El jugador 1
  usa teclado + mandos (`Input`, que implementa la interfaz) y el jugador 2
  su mando concreto (`GamepadInput`). `Gamepads` conserva el orden de
  conexión (el primero es el del jugador 1), da el mando de cada posición y
  avisa de las desconexiones.
- **Vibración** (`input/Rumble`, `SDL_RumbleGamepad` vía FFM en `input/Sdl` y `Gamepads`): pulsos cortos distintos por
  evento (*propuestas*, motor grave/agudo y ms): golpe normal (`HIT`, 0,25/0,45, 55 ms), golpe fuerte/onda
  (`HEAVY_HIT`, 0,55/0,55, 95 ms), parry (`PARRY`, 0,20/0,85, 75 ms), muerte/explosión (`KILL`, 0,75/0,65, 120 ms),
  golpe recibido (`PLAYER_HIT`, 0,90/0,50, 150 ms) y disparo a ≤ 420 px (`NEARBY_SHOT`, 0,15/0,25, 40 ms). Detrás de la
  interfaz `Rumble` para probarlo sin mando en la Sim; desactivable en Opciones → «Vibración: sí/no»
  (`GameOptions.vibration()`, clave `vibracion` en `OptionsStore`), se detiene al pausar o desactivar.

## Registro de cambios
- 15/12/2026 — Repositorio creado con nombre provisional.
- 15/12/2026 — Base del motor: ventana, bucle de paso fijo y teclado.
- 15/12/2026 — Mandos con SDL3 (Xbox/DualSense) y glifos por tipo de mando.
- 15/12/2026 — Personaje con salto, deslizamiento, dash, ataque y parry; esquiva perfecta con golpear/rebotar/lanzar; enemigos bruto (porra) y tirador; estamina tipo souls-like.
- 15/12/2026 — Estamina como escudo (25 % del daño a la vida), resistencia por enemigo, caída rápida, onda expansiva, barra de poder (ataque fuerte cargable y cura), deslizamiento con dash abajo en diagonal, dash en el sitio y más rápido, ataques en cualquier dirección, andar/correr.
- 15/12/2026 — Dash especial (cargar y soltar: atraviesa hiriente, devuelve balas, onda SPECIAL más ancha y fuerte, deslizamiento dañino, flota al cargar), curación canalizada de 1 s que se interrumpe y pierde la barra, cooldowns con iconos bajo la barra de poder (onda 5 s, cura 8 s), cámara lenta 0,5 s solo en esquiva perfecta, empuje ×2 tras esquiva perfecta, empujones escalados por tamaño, impulsillo en el ataque normal, poder más difícil de conseguir (+6/+14/+18).
- 15/12/2026 — Balas más rápidas (560 → 850 px/s), dash encadenable tras esquiva perfecta (cooldown a 0), ráfaga de 3 balas del tirador, combo de 3 porrazos del bruto (parry lo corta) y combo de 3 golpes del jugador (×1,25 y ×1,5).
- 15/12/2026 — Tanda demo: capa de entrada por jugador (`PlayerInput`; `Input` para el jugador 1, `GamepadInput` para el 2), máquina de estados con menú de entrada y pantalla de fin, supervivencia por rondas (tope de 8) con récord persistente en `~/.local/share/lost/record` (`RecordStore`), coop drop-in (jugador 2 naranja; enemigos ×1,5 como estado `buffed`, retroactivo; apuntan al jugador vivo más cercano; fin solo con todos muertos) y parry encadenable.
- 15/12/2026 — Correr ahora es **mantener el botón de dash** (fuera la acción RUN, el toque de Mayús/L3); canceles: atacar o el especial cortan el dash y el dash especial al instante (el ataque sale con su combo; la especial pasa a carga si hay barra, si no el dash termina) y **saltar cancela el deslizamiento y el dash en tierra** conservando `vx` sin recorte (el dash en el aire no se cancela).
- 16/12/2026 — Caída rápida con margen de 0,20 s (`FAST_FALL_DELAY`): el contador solo corre en el aire con abajo pulsado y se reinicia al soltar o tocar suelo; arregla el salto desde el deslizamiento, que se clavaba al suelo por seguir con abajo pulsado.
- 16/12/2026 — Fase A (tanda 6): salto desde el deslizamiento con impulso (`SLIDE_JUMP_SPEED` 1000) e inercia en el aire (`AIR_DRAG` 700); paredes visibles dentro de la pantalla y techo invisible; estado `WALL` (pegarse, correr por la pared, recarga del dash, salto de pared en tres direcciones con margen de 0,1 s, ataques y dash espejados hacia fuera, dash que se pega al chocar); el tirador reposiciona si está contra la pared.
- 16/12/2026 — Fase B1 (tanda 6): balas del tirador a 1150 px/s; rebote de la esquiva perfecta más alto (1250) y con empujón horizontal (600); combo del jugador más lento (encadenado desde 0,24 s, golpes 2.º y 3.º de 0,38 s) con el 3.er golpe empujando ×3; ventana de parry de 0,15 a 0,10 s.
- 16/12/2026 — Fase B2 (tanda 6): nuevo enemigo, el espadachín (`Swordsman`): 7 de vida, espada de 120 px, combo de 3 tajos rápidos de 1 de daño, dash con aviso luminoso de 0,4 s, parry al jugador (`attackLock` de 0,25 s en `Player`), inmunidad sin efecto al parry en su dash, aturdimiento de 0,25 s si el jugador dasha en su misma dirección (−25 % de estamina extra con esquiva perfecta) y aparición desde la ronda 2.
- 16/12/2026 — Fase C (tanda 6): pausa (Esc / Start congelan la partida y abren Continuar · Opciones · Menú principal; ya no se sale de la partida), menú principal completo (Historia · Supervivencia · Entrenamiento · Opciones · Salir, con las no implementadas en gris «Próximamente»), submenú de opciones (Prueba de entrada · Controles · Vídeo · Sonido · Volver) y pantalla de prueba de entrada (acciones iluminadas por dispositivo, stick de cada mando, salir manteniendo Salir 1 s). Nuevos estados `OPTIONS`, `INPUT_TEST` y `PAUSED` en `Game`, con `MenuList` y `MenuPainter` compartidos por todas las pantallas.
- 16/12/2026 — Revisión de la tanda 6: el espadachín ya no hace parry a un golpe que le acaba de dar; en coop el mando 2 ya no mueve también al jugador 1 (`FirstPlayerInput`); en los menús las opciones disponibles se distinguen de las de «Próximamente»; el HUD dice «Pausa» y la ayuda de la pausa no se pisa con él.
- 16/12/2026 — Tamaños de enemigo (`Enemy.Size`: tirador pequeño, espadachín mediano, bruto grande) que deciden el efecto del último golpe del combo (`takeFinisher`, sustituye al empuje ×3 para todos); el bruto pasa a un combo de 2 porrazos con más pausa (aviso de 0,7 s) y el último hace 3 de daño y empuja al jugador ×2,5.
- 16/12/2026 — Sonido: mezclador propio (`lost.audio`), golpes, parrys, dashes, disparos y menús, y cámara lenta que frena y apaga el sonido. Decidida la estética cyberpunk.
- 16/12/2026 — Sonido propio para la muerte de un enemigo (`KILL`) y caída del jugador: el tiempo y el sonido se frenan hasta pararse en 0,75 s antes de la pantalla de fin, que decide cada modo de juego.
- 16/12/2026 — Coop: al caer un jugador, el tiempo se frena 0,5 s con el aviso «Jugador n abatido», y revive al empezar la ronda siguiente. El cuerpo de un abatido ya no para las balas que van al otro jugador.
- 16/12/2026 — Controles: ratón (atacar, especial y curar), dash en `Mayús`/`RT`, lanzar en `F` y agacharse en `C`/`B`. Barra de lanzamiento propia; lanzar quita más guardia que el especial y muy poca vida.
- 16/12/2026 — El deslizamiento pasa a agachado + dash, o agacharse mantenido justo al caer (también con el especial); abajo en diagonal + dash ya no desliza.
- 16/12/2026 — Barras más caras y lentas: el especial pasa de 25 a 40 y el lanzamiento de 20 a 30; golpe +4, parry +10 y esquiva perfecta +12 (antes +6, +14 y +18), que ahora también llena la de lanzamiento.
- 16/12/2026 — Teclado y ratón: dash en el clic derecho, especial en la rueda, curar en `F` y lanzar en `E`.
- 16/12/2026 — Agacharse pasa de la `C` a `Ctrl`.
- 16/12/2026 — El jugador abatido revive con media vida.
- 16/12/2026 — Animaciones de todos los personajes en pixel art, con maniquíes blancos que se sustituirán por los diseños finales en las mismas posturas (`lost.sprite`, `res/sprites`).
- 16/12/2026 — Pantalla completa (`F11` o Opciones), y más rápidos al correr el jugador (420 → 540 px/s) y el espadachín (200 → 280 px/s).
- 17/12/2026 — Fase 1 (tanda ninja): temblor de pantalla reutilizable (`ScreenShake.shake(fuerza, duración)`, se suman con tope de 12 px, decae suave, en tiempo real); tiembla al acertar cualquier golpe (más si es el último del combo, mata o da al jugador) y con la onda expansiva. El HUD no tiembla.
- 17/12/2026 — Fase 2 (tanda ninja): el jugador lleva katana: zona de golpe de 86 px de largo (antes 64) y estela del tajo al mismo alcance; sonido de corte al aire (`SWING`, `aire1-3`) en cada ataque; disparos rehechos para sonar a pistola (estallido seco con cuerpo grave, sin el siseo que los confundía con el dash) y más fuertes, sin saturar el mezclador.
- 17/12/2026 — Fase 3 (tanda ninja): el protagonista es un ninja con katana siempre en la mano y todas sus animaciones se rehacen más dinámicas (anticipación, seguimiento, cintas en la nuca, más fotogramas); correr por la pared como Spider-Man, agazapado al pegarse y frenando al bajar; andar hacia atrás 0,2 s antes de girarse (`BACKPEDAL_TIME`), voltereta hacia atrás al saltar retrocediendo y pirueta al hacer dash hacia la espalda, sin cambiar la física; enemigos con más preparación e impacto en sus golpes.
- 17/12/2026 — Tanda ninja 2, punto 1: disparos rehechos otra vez: sonaban a tambor por el grave sintetizado; ahora son un chasquido seco en medios-altos con poco cuerpo, clic mecánico leve y cola corta de eco, igual de fuertes y sin saturar.
- 17/12/2026 — Tanda ninja 2, punto 2: pegado a la pared (quieto, bajando y atacando) tenía cada rodilla doblada hacia un lado; ahora las dos van hacia delante, agazapado. Repasadas todas las tiras con un comprobador de articulaciones (rodillas al revés o a lados distintos): no había más; los codos marcados como dudosos son posibles girando el hombro y se dejan.
- 17/12/2026 — Tanda ninja 2, punto 3: katana más larga (hoja de 15 a 19 px de arte, mango de 3,5 a 4,5) en todas las animaciones; el alcance sube lo mismo que la hoja (86 → 94 px) y la estela con él.
- 17/12/2026 — Tanda ninja 2, punto 4: parry nuevo: ocurre cuando la katana, mientras corta, toca el arma peligrosa de un enemigo (porra, espada, también en el dash del espadachín) o una bala, en vez de por la ventana de 0,10 s al empezar el ataque. El arma de cada golpe sigue a su dibujo (`.arma` junto a la tira, `WeaponTrack`). Chispa y temblor pequeño al chocar; arma y cuerpo a la vez cuentan los dos.
- 18/12/2026 — Controles reasignables: `input/Bindings` guarda la tecla y el botón actuales de cada acción (intercambio si se repiten) y `Action.getKey()`/`getButton()` leen de ahí; persistencia en `~/.local/share/lost/controles` (`core/BindingsStore`, formato `Properties`, se carga al arrancar; fichero ausente o corrupto cae a predeterminados). Pantalla nueva `ui/ControlsScreen` que abre Opciones → «Controles» (ya no en gris): una fila por acción (todas menos Salir) con glifo de teclado/ratón y de mando, la siguiente pulsación reasigna la tecla (teclado/ratón) o el botón (mando, gatillos incluidos), Esc/Start cancela la espera, la pulsación con la que se confirma no cuenta y hay fila «Restablecer predeterminados». Los cambios valen al instante y se guardan en el acto; estado nuevo `CONTROLS` en `Game`.
- 18/12/2026 — Jugador: disparo con una grabación real de .357 Magnum (CC0, BigSoundBank); retroceso de 0,2 a 0,1 s; voltereta con salto ×1,25; combo más rápido (0,24 / 0,3 s, encadenado desde 0,18) con tajos cerrados y curvos; ataque corriendo (pirueta de dos tajos); deslizamiento desde el dash conservando velocidad, que ahora tumba a los enemigos y permite rebotar en ellos; gancho (`Hook`) a bordes y enemigos con patada y golpe fuerte; animaciones nuevas (`ataque_carrera`, `gancho_lanzar`, `gancho_tiron`, `patada` y `derribado` de cada enemigo).
- 18/12/2026 — Tanda nivel, fase 1: cámara (`Camera`) que sigue al jugador o al punto medio en coop con suavizado (14/s), limitada a los bordes del nivel, zonas de cámara fija con transición suave y API de cinemáticas; el temblor se suma a ella y el HUD no se mueve. Supervivencia es una pantalla de cámara fija. `isOnScreen` mira la vista de la cámara (200 px de margen).
- 18/12/2026 — Tanda nivel, fase 2: los niveles salen de `World` a ficheros de texto en `res/niveles/` (`lost.level`), con sólidos, material, agarre, salida, zonas de cámara, tramos, salas, enemigos, ascensor, fondos y decorado; reglas de cada modo aparte (`SurvivalRules`, `StoryRules`); la arena de Supervivencia es un nivel más; `World.isGrabbable`; enemigos sin activar (`Enemy.Awareness`) que despiertan por sala, distancia o al recibir un golpe.
- 18/12/2026 — Tanda nivel, fase 3: modo Historia en el menú y Pantalla 1 (atrio, tres oficinas de cámara fija, pasillo con un ninja y sala final), puntos de control con reintento, pantalla de fin propia de Historia, ascensor que se abre al limpiar la sala final y fin de la demo con el glifo de confirmar; coop en Historia con revivir cuando nadie persigue.
- 18/12/2026 — Tanda nivel, fase 4: escenarios en tres capas con parallax (ciudad con el eclipse, interior de la torre por tramos, sólidos con textura y neón en los bordes agarrables) y decorado, generados en `.sim/escenarios/make.py`; la cámara mira 110 px por encima del jugador; plataformas ajustadas para subirse de un salto (el salto llega a 146 px).
- 18/12/2026 — Fusión de las ramas de la noche (controles, jugador, nivel): el gancho usa el `World.isGrabbable` del nivel (respeta `noagarre`) y `World.enemies()` (fuera el `getEnemies()` duplicado); derribar a un enemigo dormido deslizándose lo despierta, a él y a su sala, como cualquier golpe.
- 18/12/2026 — Diseños provisionales de los cuatro personajes en el generador de sprites (Eclipse con capucha, capa y luz de borde; ninja cibernético; guardias pesado y ligero con porra eléctrica corta, `CLUB_REACH` 80→64); el jugador 2 pasa de tinte naranja a cambio de acento (`Sprite.secondPlayer`).
- 18/12/2026 — Tanda enemigos, fase 1: balance nuevo (tabla en «Enemigos → Balance»): pesado con 16 de vida, menos estamina (×0,9), porrazos de 3, más lento (120), giro de 0,3 s y combo que no sigue si el primer porrazo da; ninja con 10 de vida, estamina ×0,9, tajos de 1,5, 330 px/s, avisos algo más largos y menos pausa; balas de 3 (devueltas, 1); en coop el daño pasa de ×1,5 a ×1,25.
- 18/12/2026 — Tanda enemigos, fase 2: grafo de navegación (`NavGraph`) sobre los sólidos del nivel; los enemigos suben bordes (`Traversal`, animaciones `trepar` y `saltar`, cada tipo a su ritmo), saltan huecos, se dejan caer y buscan siempre el camino hasta el jugador (ruta recalculada cada 0,4 s); el ninja escala paredes corriendo por ellas; el ligero sin línea de tiro va a buscarla; un golpe al escalar va entero a la vida y los tira (al caer, −30 de estamina), salvo al ninja, que hace parry y aparta al jugador.
- 18/12/2026 — Tanda enemigos, fase 3: sigilo. Sin activar ven en un cono (520 px, ±32°) que tapan los sólidos y que se pinta como una luz tenue recortada; al ver a alguien, «!» y a los 0,35 s entran en combate avisando a los de su sala a 300 px; sin activar no tienen barras y mueren de un golpe; rondas (`patrulla` en el nivel); entrar en una sala ya no despierta a nadie. Pantalla 1: ligeros de espaldas a la puerta y pesados de ronda en las oficinas.
- 18/12/2026 — Tanda enemigos, fase 4: ataques variados que se alternan y se pueden parar todos: pesado (porrazo, estocada eléctrica, barrido), ligero (ráfaga de pie, de rodilla en tierra y culatazo), ninja (dos órdenes de combo, tajo en salto, estocada tras el dash); el ninja salta como el jugador, rebota en las paredes y hace el dash en cualquier dirección; Eclipse alterna dos versiones de su combo.
- 18/12/2026 — Fusión de las ramas sprites y enemigos: las posturas nuevas (trepar, saltar, ataques variados, combo alternativo) salen ya con los diseños; con la porra corta, la estocada del pesado baja a 80 px de alcance (empieza a 70) y el barrido a 64; todas las armas del pesado con grosor 2,0 para el parry.
- 18/12/2026 — Tanda efectos: balas como trazadores con estela, destello de boca y chispas al impactar (la devuelta, en cian; hitbox igual); `Effects` con pools de partículas (polvo al deslizarse, aterrizar, frenar y en la onda; sangre por golpes que quitan vida, más en el 3.º del combo y la muerte, con manchas que se desvanecen; chispas contra la guardia); opción «Sangre: Sí/No» guardada (`core/OptionsStore`, `world/GameOptions`); capa de luz `Lighting` (ambiente por zona, luces radiales y de techo en cono, parpadeo, API `addLight`/`addCone`) con formato nuevo `ambiente`/`luz` en los niveles; Pantalla 1 y arena iluminadas; neón de los bordes, ascensor y brillo de jugadores emiten luz; el cable y la marca del gancho se pintan sobre la luz. `GameRules.collectLights` y `Player.renderHook` (ahora visible) son los dos puntos de contacto con código ajeno.
- 18/12/2026 — Fusión de la rama efectos: el cono de visión ilumina en la capa de luz, recortado por los sólidos (`Lighting.addCone` con recorte); la porra eléctrica da luz en la punta, más fuerte en el aviso y el golpe (`Sprite.electricTip`); el destello del disparo ya la daba; barras, «!» y línea de puntería se pintan sobre la luz (`Enemy.renderOverlay`); tirar a un enemigo mientras escala también sangra; la mezcla de la luz va en 8 tiras (antes 4) para seguir en ≤ 2 ms.
- 18/12/2026 — Pantalla 2 (rama pantalla2): encadenado de pantallas (`siguiente`, fundido a negro, rótulo con `subtitulo`, carga con vida —mínimo la mitad—, poder, lanzamiento y coop conservados; sin siguiente o sin fichero, fin de la demo); Pantalla 1 → Pantalla 2 → `pantalla3`; Pantalla 2 con 4 zonas (laboratorios de cámara fija, hueco de servicio vertical, sala de servidores a oscuras, patio de combate con ascensor), 22 enemigos con sigilo e iluminación por zona, fondos y decorados nuevos.
- 18/12/2026 — Pantalla 3 (plantas ejecutivas, ático, fachada, azotea y helipuerto) y cinemática final de la demo (`EscapeCutscene`): llaves, emboscada, transporte blindado y huida hacia el eclipse; se puede saltar. Órdenes nuevas del nivel: `oleada`, `salida` y `lluvia`. Variable `LOST_PANTALLA` para empezar Historia en una pantalla. La pantalla de fin de la demo ya no dice que Eclipse sube al siguiente piso.
- 18/12/2026 — Fusión de las ramas pantalla2 y pantalla3: Historia encadena las tres pantallas, la cinemática final y el fin de la demo; `LOST_PANTALLA` empieza de cero (sin estado de una pantalla anterior); rótulo de la Pantalla 3.
- 18/12/2026 — Tanda pantalla 1: la Pantalla 1 pasa de 9800 a 17840 px con cuatro zonas nuevas intercaladas (inicio sin enemigos con salto, túnel y muro; mantenimiento vertical con gancho; almacén de sigilo con dos caminos; galería con carrera y combate), puntos de control a mitad de las zonas largas, foso del atrio con escalones, sala final con escalones de 110 px (antes 130), temas y decorado nuevos en `make.py` y comprobaciones de recorrido en la Sim. *Propuestas*: todas las cifras y la colocación de enemigos.
- 18/12/2026 — Fusión de la rama pantalla1: la Pantalla 1 ampliada abre la cadena de Historia (1 → 2 → 3 → cinemática → fin de la demo) y conserva su rótulo; su valla de obra pasa a ser el decorado `vallaobra`, porque `valla` es el cartel de neón de la azotea de la Pantalla 3.
- 18/12/2026 — `run.sh` dibuja con el OpenGL de Java2D (`-Dsun.java2d.opengl=true`): en XWayland, ampliar el lienzo por software se comía la CPU (Xwayland al 89 %) y el juego iba a tirones.
- 18/12/2026 — El juego pasa a llamarse **Lost** (antes, JUEGO), como la historia de la que viene el personaje: paquete `lost`, repositorio, título de la ventana y del menú, datos en `~/.local/share/lost/` y variable `LOST_PANTALLA`.
- 18/12/2026 — Coop: el aviso al caer pasa de «Jugador n abatido» a «Eclipse ha caído»; el jugador 2 sale como «Jugador 2 ha caído» hasta que tenga personaje.
- 18/12/2026 — Menú de Modo Historia (Continuar, Nueva partida, Selector de niveles) con progreso guardado; modo Entrenamiento con ascensor y menú de enemigos; música en bucle por pantalla (ADPCM con decodificador propio), seis sonidos nuevos y Opciones → Sonido.
- 19/12/2026 — Tanda sigilo (rama dic19/sigilo): reaparecer en un punto de control ya no pone en combate a todos (protección hasta moverse o 6 s); ruido (`World.noise`, `NoiseKind.STEP/DISTRACTION`, andar 140, correr 320, caer 160–300, agachada nunca) con «?» ámbar y búsqueda; tiempos de alerta por tipo (ninja 0,25 s, ligero 0,5 s, pesado 1 s); remate silencioso por la espalda (90 px, 130 en el aire, 0,45 s); ronda automática (240 px, margen 20, `quieto`) para todos los de Historia; escondites (`escondite` en el nivel, contenedor, armario y taquilla; esperan fuera si la ven, pierden el rastro si no; 25 colocados provisionalmente). *Propuestas*: tope de 6 s y 48 px de la protección, dash silencioso, umbrales de caída, quién converge al verla esconderse, colocación de escondites.
- 19/12/2026 — Dron (rama dic19/sigilo): enemigo volador (`world/Drone`, «Dron») que ronda a 200-230 px con un foco hacia abajo (380 px, ±35°), dispara cada 0,7 s (1 de vida), cae de un golpe lanzado hacia donde iba (900 px/s; a plomo 1300) y explota (140 px, mata a todo enemigo, atrae a 700 px); parry a su bala, escondites, menú de Entrenamiento, uno en la Pantalla 2 y otro en la 3, sprites y sonido propios. Las balas devueltas apuntan ahora por delante del que disparó. *Propuestas*: todas las cifras, que sea sordo, que no estorbe al jugador, que la onda también lo tire y cómo rodea obstáculos.
- 19/12/2026 — Salas (rama dic19/sigilo): las nueve salas de cámara fija pasan a 2-3 pisos con huecos de mantenimiento; escondites recolocados (34), rondas a mano con huecos para pasar, drones (0 / 2 / 3) y 6 guardias menos; `World.rayLength` más barato. *Propuestas*: alturas y huecos de los pisos, sin conductos bajos, umbral del 85 %, colocación de guardias, escondites y drones.
- 19/12/2026 — Tanda ajustes: (1) corriendo por el suelo, agacharse hace un deslizamiento hacia donde se corría conservando la velocidad que llevaba (mínimo 650 px/s; umbral `RUN_SLIDE_MIN_SPEED` 400 px/s: andando, 250, se agacha como siempre); (2) la franja del gancho pasa de 60 a 120 px (`HALF_BAND` 60); (3) el selector de niveles solo confirma las pantallas ya terminadas —las no terminadas, en gris con «(sin terminar)»—, guardadas aparte en `~/.local/share/lost/terminadas` (`core/CompletedStore`), que «Nueva partida» y el fin de la demo no borran.
- 19/12/2026 — Menús tematizados: tipografías del juego (`ui/Fonts`: Press Start 2P en títulos, Jersey 10 en el resto, con reserva si faltan), fondo en movimiento con la última pantalla jugada (`ui/MenuBackdrop` + `World.renderBackdrop` + `core/LastLevelStore` en `~/.local/share/lost/ultima`, 45 px/s, sin saltos entre menús) y estilo cyberpunk en todas las pantallas (colores centralizados, títulos cian con sombra magenta y fallo de señal en «LOST», banda inclinada que se desliza en 0,08 s, paneles translúcidos). Capturas de todos los menús en `.sim/lost/ui/CapturasMenus`. *Propuestas*: todos los números del fondo y del estilo.
- 19/12/2026 — Arreglos de menús y HUD (revisión de Atlas): en Controles la banda se pinta **encima** del panel (antes quedaba apagada) y los textos de fila empiezan en x=110, tras el marcador, sin tocarse; la ayuda del HUD cuenta ya los tres modos de deslizamiento (agachado + Dash, agacharse corriendo o al caer) y el HUD se lee mejor: ronda y ayuda a **18 px** (la ayuda, partida en **2 líneas** de ≤ 1232 px, sin pisar la fila de glifos) y contador de recarga a **14 px**; en la prueba de entrada el título lleva el estilo cian con sombra magenta, los nombres de tecla («Tabulador», «Escape», «Options») se leen a **16 px** ensanchando la tecla (`Glyphs.draw` con tamaño mínimo de texto) y el panel crece a **566 px** de alto para que el stick quede dentro; «HAS CAÍDO» dibuja la I mayúscula normal con la tilde pintada encima (la Press Start 2P la sacaba minúscula). *Propuestas*: todos los números (110, 18, 14, 16, 566) son a ojo.
- 19/12/2026 — Integración (rama dic19/integracion): juntadas las tandas de sigilo, dron y salas con las de ajustes y menús. Ajustes del cruce: el fondo de los menús pinta los escondites; «?» y «!» usan la fuente del juego; en el menú de Entrenamiento, con la fila del dron, las filas suben (desde y 300, cada 54 px) y la franja de abajo crece a 120 px para que no se pisen con la ayuda del HUD. Comprobado en la Sim: ruido del deslizamiento al correr, fondo sin drones ni conos, el gancho ancho no empotra a Eclipse en las salas con pisos ni agarra un dron que cae. *Propuestas*: 300, 54 y 120.
- 19/12/2026 — Revisión final de Atlas: en «HAS CAÍDO» la tilde es una tilde (dos bloques de la rejilla de la fuente; antes parecía la de una «ñ») y la sombra magenta vuelve a quedar detrás del cian, como en los demás títulos; la franja de abajo de la pausa crece a 120 px, como la del Entrenamiento, para tapar la ayuda del HUD, que ahora ocupa dos líneas.
- 19/12/2026 — Teclado: un toque corto ya no se pierde en un PC lento (visto al probar el paquete en la máquina virtual de Windows, donde un Escape de 100 ms no abría la pausa). `Keyboard` guarda lo pulsado entre dos fotos. Los mandos no cambian: se leen una vez por paso.
- 19/12/2026 — Conductos (rama dic19/conductos, pendiente de que Zia la pruebe): órdenes `conducto` y `rejilla`, regla general de «sin sitio no se levanta» (arregla el túnel de 60 px de la Pantalla 1), ocultación y espera en las salidas, remates «subirlo» y «caer encima» con rejillas que se quedan abiertas, y cuatro conductos en los niveles. El gancho a una boca acaba agachada dentro. En la primera sala de oficinas el cartel pasa de x 7500 a 7720 para no estorbar la rejilla. *Propuestas*: todos los números.
- 22/12/2026 — Arte base (rama `dic22/arte-base`, aprobada por Atlas en **Escala 2**): escala por personaje en el motor (`Sprite.scaleOf`, `Animation.fromStrip`/etiquetado y fichero opcional `escala` por carpeta; conviven 1× y 2× con pies en su sitio y recoloreado J2 intacto, comprobado en Sim); generador de pixel art estricto (alfa 0 o 255 en todo el sprite, estelas incluidas; paleta cerrada de 32 colores; 0 sueltos) en `.sim/sprites/nativo/` con soporte para **escala 2** (~38-40×2, celda 112×112, elegida como grano único de todo el juego) y **escala 1** (~72-74×1, celda 192×192), dos espadas, inercia de capa y pelo, capucha picuda fiel a `eclipse_lamina.png` y exportación `.cuerpo`/`.arma`. Elegido el camino por código (láminas solo como referencia). *Propuestas*: medidas de ambas escalas y paleta de 32 colores.
- 22/12/2026 — Sensación táctil (rama `dic22/sensacion`): parada al impacto (`HitStop`: 30/48/62/78/95 ms, tope 115 ms), destello blanco y retroceso visual 2D (`HitReaction`), chispas direccionales y coordinación central (`HitFeedback`), ataque guardado (`AttackBuffer`, 0,12 s), vibración de mandos por SDL3 (`input/Rumble`, `SDL_RumbleGamepad`, 6 pulsos cortos y opción persistida «Vibración» en Opciones), balas con cabeza luminosa y fogonazos en abanico (ligero vs dron), marcas de bala en pared con brasa (tope 48, 10 s), polvo al dashar y al frenar corriendo (umbral 45 px/s, antes 90 inalcanzable) y casquillos de latón rebotantes del guardia ligero (tope 48, 4,5 s). Rendimiento medido en la sala final con pools al máximo: 4,44–5,21 ms/fotograma (sin subida apreciable). *Propuestas*: todas las duraciones de parada, intensidades/duraciones de vibración, topes de marcas y casquillos, ventana de 0,12 s y radio de disparo cercano (420 px).
- 22/12/2026 — Sensación táctil (alineación pixel art 2×2): eliminados `BasicStroke`, `drawLine` y `fillOval` en `Bullet` y `Effects`; nueva utilidad `PixelDraw` (rejilla `Sprite.SCALE = 2`, segmentos Bresenham en `fillRect`, cabezas de bala en cruz/rombo pixel art y fogonazos escalonados en bloques 2×2), con cero reservas por fotograma y rendimiento en sala final con pools al máximo de 4,56 ms/fotograma.
- 22/12/2026 — Golpes que siguen al dibujo (rama `dic22/golpes`): lector común `sprite/SegmentTrack` para `.arma` (23 tiras de ataque de jugador y enemigos) y `.cuerpo` (97 tiras de personajes, con respaldo en `quieto.cuerpo` y la caja), admitiendo varios segmentos por fotograma (` | `, listo para dos espadas) y fotogramas inactivos (`-`), con la escala unificada en `Animation.scaleFor` → `Sprite.scaleOf`. Exportación desde `make.py` y `dron.py` sin cambiar ningún PNG. Combate resuelto en `world/CombatResolver` (conectado con `HitFeedback`) con barrido continuo (`world/WeaponTracker`, `world/HitGeometry`), balas barridas contra `.cuerpo` (`Bullet.BODY_RADIUS = 2` px; parry `6` px, sin parar balas que ya entraron por la espalda) y resultado de impacto con punto de contacto y dirección (`HitGeometry.Contact`). Vista de depuración con `F3` (`world/HitboxOverlay`) y capturas en `CapturasGolpes`. *Propuestas*: `Brute.ATTACK_DISTANCE` 60→42, `Brute.Attack.THRUST` 70→48, `Swordsman.ATTACK_DISTANCE` 90→78, `Swordsman.JUMP_LANDING_GAP` 75→88, `Gunner.BUTT_DISTANCE` 30→24, `HitGeometry.PARRY_CLASH_MARGIN` 4 px entre hojas en parry, `culatazo.arma` desde el hombro hasta la pistola para pararlo a quemarropa.
- 22/12/2026 — Menús, portada, tarjetas y HUD (rama `dic22/menus`): portada asimétrica con `ui/TitleArtwork`, logotipo geométrico propio `ui/LostLogo` (con eclipse y tajo en la «O», destello y fallo de señal) y transiciones cortas no bloqueantes `ui/MenuTransition` (0,20 s entre menús, 0,25 s hacia partida); todos los submenús, pausa, menú de enemigos y tarjetas (`LevelTransition`, `GameOverScreen`, `StoryOverScreen`, `DemoEndScreen`, `StoryMenuScreen`, `LevelSelectScreen`, `OptionsScreen` con pastillas `SÍ/NO` incluyendo «Vibración», `SoundScreen`, `ControlsScreen`, `InputTestScreen`) unificados con paneles en chaflán, barra inferior fija de ayuda y atrás con **B / Círculo** además de Esc / Start; HUD extraído de `World` a `world/Hud` (placas por jugador en solo y coop, celdas de vida inclinadas, barras `ESP`/`LAN`, pastillas de recarga de 96×28 px solo activas al recargar, franja inferior compacta de 38 px sin tapar el suelo, avisos contextuales en pastilla y tarjeta de ronda `RONDA N` en Supervivencia). Rendimiento medido en la sala final de Pantalla 1: 4,99 ms/fotograma. *Propuestas*: todas las medidas, colores y tiempos visuales.
- 22/12/2026 — Portada en pixel art estricto a grano 2×2 (`dic22/menus`): generador reproducible `.sim/ui/portada_pixel.py` que convierte la referencia de portada a `res/portada.png` en **640×360** opacos (sin alfa, paleta cyberpunk cerrada de 42 colores, dithering Bayer 4×4 selectivo en cielo/niebla/neón, limpieza de píxeles huérfanos y oscurecimiento izquierdo integrado para el contraste del menú); `TitleArtwork` pinta a 1280×720 con `NEAREST_NEIGHBOR` y sin antialiasing, con lluvia, chispas y composición provisional estrictamente en bloques 2×2 alineados a pares.
- 22/12/2026 — Escenarios y arte (rama `dic22/escenarios-arte`): todos los escenarios, decorados, escondites, conductos y cinemática rehechos en **pixel art estricto a escala 2** (`Scenery.SCALE = 2`, grano único 2×2 con alfa binario 0/255, paletas acotadas según `zonas_concepto.png` —P1 azul acero con tornos y conductos, P2 verde-cian industrial con tríos de tanques bio, brazos robóticos y franjas de peligro, P3 ejecutiva cálida ámbar/madera y azotea lluviosa— y tramado Bayer 4×4); cuarta capa de parallax (`profundo_<tema>` a 0,30×/0,25×, opaca en salas cerradas); 12 familias de texturas por zona (`SceneryTheme`), remates metálicos, luminarias de techo por zona, lluvia en 3 capas con salpicaduras 2×2, ascensor y helipuerto alineados a la rejilla 2×2, y aspecto propio para Entrenamiento distinto de Supervivencia sin modificar `.nivel`. Rendimiento mejorado (~4,2 ms en `Capturas`, antes ~5,4 ms; ~4,8 ms en azotea con lluvia). *Propuestas*: paletas por zona, 12 familias de texturas, capa profunda 0,30×/0,25× y diferenciación visual de Entrenamiento.
- 22/12/2026 — Enemigos (rama `dic22/enemigos-saltos`): saltos con física real (agacharse, arco con `World.GRAVITY`, aterrizaje con polvo; interrumpibles), tambaleo según de dónde viene el golpe (`HitStagger`) y muertes de frente, por la espalda y en el aire con cuerpo que se queda unos segundos (`Fallen`). Capturas en `CapturasEnemigosSaltos`. No cambian daño, vida, estamina ni sigilo.
- 22/12/2026 — Coberturas, peligros leíbles y objetos de combate (rama `dic22/peligros`): nuevas órdenes opcionales de `.nivel` (`cobertura`, `cristal`, `nodo`, `laser`, `suelo_elec`, `vapor`) en `Level`/`LevelParser` y coordinador `world/LevelInteractive` con atajo O(1) para niveles sin ellas (`Cover`, `BreakableGlass`, `CombatProp`, `HazardCycle`, `LaserHazard`, `ElectricFloor`, `SteamJet`). Todo dibujado en pixel art estricto `2×2` (`PixelDraw`), integrado con `Bullet`, `HitFeedback`, `World.noise`, `Lighting`, `lineOfSight`/`rayLength` (cristales transparentes a la vista; vapor activo bloquea visión) y reinicio limpio en puntos de control. Avisos visibles ≥ 0,50 s en todos los peligros cíclicos y dash seguro a través de láseres y suelos electrificados. Capturas revisadas en `orq/capturas/peligros/` y rendimiento sin regresión (~4,9 ms sala final, ~3,9 ms sala con todos los peligros activos). *Propuestas*: sintaxis de las 6 órdenes, daños/radios/tiempos de aviso y regla de dash en láseres.
- 22/12/2026 — Eclipse con dos espadas a Escala 2 (rama `dic22/eclipse`): sustituidas las **41 tiras** de `res/sprites/jugador/` (celda `112×112`, `escala` = `2`, 41 `.cuerpo` y 10 `.arma`) generadas en `.sim/sprites/nativo/` (`eclipse_movimiento.py` y `eclipse_ataques.py`) en pixel art estricto (alfa 0/255 incluidas estelas, paleta cerrada de 32 colores, 0 sueltos y recoloreado J2 naranja completo); los 9 ataques de espada alternan cortes, tijeras y dobles simultáneos con 2 segmentos en `.arma` (` | `) y `patada` sigue la pierna con las hojas recogidas. *Propuesta*: retirada en `Player.render()` la estela externa semitransparente `efectos/tajo_*` (las tiras ya integran estelas 0/255 en paleta de Eclipse/J2). Comprobaciones nuevas en `Sim.checksEclipseDosEspadas()` (1160 comprobaciones OK), capturas en `orq/capturas/eclipse/` (`CapturasEclipse` + `CapturasGolpes`) y rendimiento en sala final de 5,71 ms/fotograma.
