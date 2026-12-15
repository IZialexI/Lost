package juego.input;

/**
 * Lo que necesita un jugador para jugar, sin importar el dispositivo:
 * teclado, el primer mando o el segundo. {@link Input} lo implements para
 * el jugador 1 y {@link GamepadInput} para el jugador 2.
 */
public interface PlayerInput {

    /** ¿Se mantiene la acción? Útil para acciones continuas, como andar. */
    boolean isDown(Action action);

    /** ¿Se ha hecho la acción justo en este paso? Útil para acciones únicas, como saltar. */
    boolean wasPressed(Action action);

    /** Stick izquierdo en X (de -1 a 1); 0 si el dispositivo no tiene stick. */
    default double stickX() {
        return 0;
    }

    /** Stick izquierdo en Y (de -1 a 1, positivo abajo); 0 si no lo tiene. */
    default double stickY() {
        return 0;
    }

    /**
     * Dirección horizontal de movimiento: las teclas/cruceta mandan (dan -1, 0
     * o 1) y, si no hay ninguna, se usa el stick analógico.
     */
    default double moveX() {
        int digital = (isDown(Action.MOVE_RIGHT) ? 1 : 0) - (isDown(Action.MOVE_LEFT) ? 1 : 0);
        return digital != 0 ? digital : stickX();
    }

    /** Dirección vertical de movimiento, con la misma regla que {@link #moveX}. */
    default double moveY() {
        int digital = (isDown(Action.MOVE_DOWN) ? 1 : 0) - (isDown(Action.MOVE_UP) ? 1 : 0);
        return digital != 0 ? digital : stickY();
    }
}