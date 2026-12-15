package juego.input;

import java.awt.event.KeyEvent;

/**
 * Acciones del juego y con qué tecla y qué botón se hacen.
 * <p>
 * Se irán añadiendo según el juego las necesite. Tener la asignación aquí,
 * en un solo sitio, es lo que permite mostrar siempre el glifo correcto.
 */
public enum Action {
    MOVE_LEFT("Izquierda", KeyEvent.VK_A, Button.DPAD_LEFT),
    MOVE_RIGHT("Derecha", KeyEvent.VK_D, Button.DPAD_RIGHT),
    MOVE_UP("Arriba", KeyEvent.VK_W, Button.DPAD_UP),
    MOVE_DOWN("Abajo", KeyEvent.VK_S, Button.DPAD_DOWN),
    // Un toque y se corre hasta que se deja de avanzar. En el mando es
    // hundir el stick con el que se mueve.
    RUN("Correr", KeyEvent.VK_SHIFT, Button.LEFT_STICK),
    JUMP("Saltar", KeyEvent.VK_SPACE, Button.SOUTH),
    // Atacar justo cuando llega un golpe es el parry: no hay botón aparte.
    ATTACK("Atacar / Parry", KeyEvent.VK_J, Button.WEST),
    // Hacia abajo en diagonal, el dash es un deslizamiento.
    DASH("Dash", KeyEvent.VK_K, Button.EAST),
    // Dash especial que daña lo que atraviesa. Se mantiene para cargarlo y
    // gasta barra de poder, igual que curarse.
    SPECIAL("Especial", KeyEvent.VK_L, Button.RIGHT_SHOULDER),
    HEAL("Curar", KeyEvent.VK_U, Button.LEFT_SHOULDER),
    // Solo sirve tras una esquiva perfecta.
    THROW("Lanzar", KeyEvent.VK_I, Button.NORTH),
    // En el menú sale del juego; en el juego, vuelve al menú.
    EXIT("Salir", KeyEvent.VK_ESCAPE, Button.START);

    private final String label;
    private final int key;
    private final Button button;

    Action(String label, int key, Button button) {
        this.label = label;
        this.key = key;
        this.button = button;
    }

    /** Nombre que se muestra al jugador junto al glifo. */
    public String getLabel() {
        return label;
    }

    /** Código de tecla ({@code KeyEvent.VK_...}). */
    public int getKey() {
        return key;
    }

    public Button getButton() {
        return button;
    }
}
