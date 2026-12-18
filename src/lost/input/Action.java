package lost.input;

import java.awt.event.KeyEvent;

/**
 * Acciones del juego, su nombre y su asignación <em>por defecto</em>: con qué
 * tecla (o botón del ratón) y qué botón del mando se hacen.
 * <p>
 * Se irán añadiendo según el juego las necesite. Tener los valores por
 * defecto aquí, en un solo sitio, es lo que permite mostrar siempre el glifo
 * correcto. La asignación <em>actual</em> la guarda {@link Bindings} (la puede
 * cambiar el jugador y se recupera de disco), así que el resto del código
 * pregunta siempre por {@link #getKey()} / {@link #getButton()}.
 */
public enum Action {
    MOVE_LEFT("Izquierda", KeyEvent.VK_A, Button.DPAD_LEFT),
    MOVE_RIGHT("Derecha", KeyEvent.VK_D, Button.DPAD_RIGHT),
    MOVE_UP("Arriba", KeyEvent.VK_W, Button.DPAD_UP),
    MOVE_DOWN("Abajo", KeyEvent.VK_S, Button.DPAD_DOWN),
    JUMP("Saltar", KeyEvent.VK_SPACE, Button.SOUTH),
    // Atacar justo cuando llega un golpe es el parry: no hay botón aparte.
    ATTACK("Atacar / Parry", Keyboard.MOUSE_LEFT, Button.WEST),
    // Agachado, el dash es un deslizamiento. Se dispara con
    // una pulsación y se corre mientras se mantiene pulsado.
    DASH("Dash", Keyboard.MOUSE_RIGHT, Button.RIGHT_TRIGGER),
    // Agachado mientras se mantiene.
    CROUCH("Agacharse", KeyEvent.VK_CONTROL, Button.EAST),
    // Dash especial que daña lo que atraviesa. Se mantiene para cargarlo y
    // gasta barra de poder, igual que curarse.
    SPECIAL("Especial", Keyboard.MOUSE_MIDDLE, Button.RIGHT_SHOULDER),
    HEAL("Curar", KeyEvent.VK_F, Button.LEFT_SHOULDER),
    // Solo sirve tras una esquiva perfecta y gasta barra de lanzamiento.
    // Pasa de la E a la Q: la E es ahora el gancho (decisión de Zia, 18/12).
    THROW("Lanzar", KeyEvent.VK_Q, Button.NORTH),
    // Gancho: se apunta con la dirección y tira hacia un borde o un enemigo.
    HOOK("Gancho", KeyEvent.VK_E, Button.LEFT_TRIGGER),
    // Abre el menú de enemigos de Entrenamiento. En el teclado es Tab: Swing se
    // lo queda para cambiar de foco, así que la ventana le quita esa travesía.
    ENEMY_MENU("Menú de enemigos", KeyEvent.VK_TAB, Button.BACK),
    // En el menú sale del juego; en el juego, vuelve al menú.
    EXIT("Salir", KeyEvent.VK_ESCAPE, Button.START);

    private final String label;
    private final int defaultKey;
    private final Button defaultButton;

    Action(String label, int key, Button button) {
        this.label = label;
        this.defaultKey = key;
        this.defaultButton = button;
    }

    /** Nombre que se muestra al jugador junto al glifo. */
    public String getLabel() {
        return label;
    }

    /**
     * La tecla actual ({@code KeyEvent.VK_...} o botón del ratón
     * {@code Keyboard.MOUSE_...}): la de {@link Bindings}, que empieza en la
     * por defecto.
     */
    public int getKey() {
        return Bindings.keyOf(this);
    }

    /** El botón del mando actual, con la misma regla que la tecla. */
    public Button getButton() {
        return Bindings.buttonOf(this);
    }

    /** Código de tecla con el que nace la acción, antes de cualquier cambio. */
    public int getDefaultKey() {
        return defaultKey;
    }

    /** Botón del mando con el que nace la acción, antes de cualquier cambio. */
    public Button getDefaultButton() {
        return defaultButton;
    }
}
