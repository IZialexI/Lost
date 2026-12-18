package lost.ui;

import java.awt.event.KeyEvent;

import lost.input.Keyboard;
import lost.input.PlayerInput;

/**
 * Izquierda/derecha para cambiar un valor (la cantidad de enemigos del menú
 * de entrenamiento). Al marcar la dirección se cambia una vez y, mientras se
 * mantenga, se repite: primero tras una espera y después cada poco.
 * <p>
 * Sin sonido: lo pone quien lo usa, porque aquí un cambio puede no ser real
 * (ya estar en el mínimo o el máximo) y el aviso debería sonar solo cuando de
 * verdad cambia.
 */
final class MenuAdjust {

    /** Un stick más allá de esto cuenta como dirección marcada. */
    private static final double STICK_THRESHOLD = 0.4;
    /** Espera antes de la primera repetición manteniendo la dirección. */
    private static final double REPEAT_DELAY = 0.35;
    /** Con la dirección mantenida, se repite cada este tiempo. */
    private static final double REPEAT_INTERVAL = 0.15;

    /** Si la dirección venía marcada en el paso anterior: el flanco de pulsación. */
    private boolean held;
    /** Cuenta atrás de la repetición; corre solo mientras la dirección está marcada. */
    private double repeatTimer;

    /**
     * Avanza la navegación lateral un paso.
     *
     * @return -1, 0 o 1: el cambio de valor pedido en este paso.
     */
    int update(PlayerInput input, Keyboard keyboard, double dt) {
        // El teclado avisa por pulsación (con su propia repetición del sistema);
        // el stick y la cruceta se leen como dirección mantenida, con flanco.
        boolean left = keyboard.wasPressed(KeyEvent.VK_LEFT);
        boolean right = keyboard.wasPressed(KeyEvent.VK_RIGHT);
        if (left && !right) {
            return -1;
        }
        if (right && !left) {
            return 1;
        }

        boolean holding = Math.abs(input.moveX()) > STICK_THRESHOLD;
        if (!holding) {
            held = false;
            repeatTimer = 0;
            return 0;
        }
        boolean first = !held;
        held = true;
        repeatTimer -= dt;
        if (first || repeatTimer <= 0) {
            repeatTimer = first ? REPEAT_DELAY : REPEAT_INTERVAL;
            return input.moveX() > 0 ? 1 : -1;
        }
        return 0;
    }
}