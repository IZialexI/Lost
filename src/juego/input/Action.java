package juego.input;

import java.awt.event.KeyEvent;

/**
 * Acciones del juego y con qué tecla y qué botón se hacen.
 * <p>
 * Se irán añadiendo según el juego las necesite. Tener la asignación aquí,
 * en un solo sitio, es lo que permite mostrar siempre el glifo correcto.
 */
public enum Action {
    CONFIRM("Confirmar", KeyEvent.VK_ENTER, Button.SOUTH),
    BACK("Atrás", KeyEvent.VK_ESCAPE, Button.EAST);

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
