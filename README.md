# JUEGO

> Nombre provisional. Se renombrará (repo y documento de Outline) cuando se decida el nombre definitivo.

Juego 2D en Java hecho a mano con Java2D/Swing, sin motores ni librerías externas.

- **Objetivo:** demo jugable el **20/12/2026**; versión terminada antes de fin de año.
- **Documento de diseño (resumen):** Outline → colección *Proyectos* → «JUEGO».
- **Detalle técnico:** [`docs/DISENO.md`](docs/DISENO.md).

## Ejecutar
Requiere JDK 21 o superior.

```sh
./run.sh
```

`Esc` o la X de la ventana cierran el juego.

## Estructura
```
src/juego/
├── Main.java            Punto de entrada
├── core/
│   ├── Game.java        Bucle principal (lógica a paso fijo + dibujo)
│   └── Window.java      Ventana y renderizado activo con doble búfer
└── input/
    └── Keyboard.java    Estado del teclado por paso (pulsada / recién pulsada)
```
