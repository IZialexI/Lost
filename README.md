# Lost

> El nombre es el de la historia de la que viene Eclipse, la protagonista.

Juego 2D en Java hecho a mano con Java2D/Swing, sin motores ni librerías externas.

- **Objetivo:** demo jugable el **20/12/2026**; versión terminada antes de fin de año.
- **Documento de diseño (resumen):** Outline → colección *Proyectos* → «Lost».
- **Detalle técnico:** [`docs/DISENO.md`](docs/DISENO.md).

## Ejecutar
Requiere JDK 22 o superior (usa la API FFM para leer los mandos con SDL3).

```sh
./run.sh      # Linux
run.bat       # Windows
```

Empieza a pantalla completa; `F11` la quita y la pone.

En Windows, sin `SDL3.dll` en el PATH el juego funciona solo con teclado.

### Paquete autocontenido (Windows)

Para PCs sin Java instalado (por ejemplo, para una demo):

```sh
sh build-windows-package.sh
```

Genera `dist/Lost-Windows.zip` con su propio JDK, `SDL3.dll` y el juego:
basta descomprimirlo y ejecutar `Lost.bat`, sin instalar nada.

## Controles
| Acción | Teclado y ratón | Mando (Xbox / PlayStation) |
|---|---|---|
| Moverse / apuntar dash y ataques | WASD | Stick izquierdo o cruceta |
| Saltar | Espacio | A / ✕ |
| Atacar (y parry) | Clic izquierdo | X / □ |
| Dash (agachado: deslizarse) | Clic derecho | RT / R2 |
| Correr | Mantener clic derecho | Mantener RT / R2 |
| Agacharse | Mantener Ctrl | Mantener B / ○ |
| Dash especial (mantener para cargar) | Pulsar la rueda | RB / R1 |
| Curar | F | LB / L1 |
| Gancho | E | LT / L2 |
| Lanzar (tras esquiva perfecta) | Q | Y / △ |
| Menú de enemigos (Entrenamiento) | Tab | View / Create |
| Pausa / volver | Esc | Menu / Options |

## Estructura
```
src/lost/
├── Main.java            Punto de entrada
├── core/
│   ├── Game.java        Bucle principal (lógica a paso fijo + dibujo)
│   └── Window.java      Ventana y renderizado activo con doble búfer
├── audio/               Efectos de sonido y mezclador (con cámara lenta)
├── input/               Teclado + mandos (SDL3) traducidos a acciones
├── ui/
│   └── Glyphs.java      Glifos de teclas y botones según el dispositivo
└── world/
    ├── World.java       Escena: escenario, entidades y resolución del combate
    ├── Entity.java      Cuerpo con física y choques con el escenario
    ├── Player.java      Personaje (máquina de estados)
    ├── Enemy.java       Base de enemigos: vida, estamina, aturdimiento, lanzado
    ├── Brute.java       Enemigo de porra (cuerpo a cuerpo)
    ├── Gunner.java      Enemigo tirador
    └── Bullet.java      Bala (se puede devolver con parry)
```

Los sonidos están en `res/sonido/`, con su origen y licencia en `CREDITOS.md`; la música, en `res/musica/`, con la suya.
