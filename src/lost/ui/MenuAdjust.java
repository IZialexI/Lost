package lost.ui;

import java.awt.event.KeyEvent;

import lost.input.Keyboard;
import lost.input.PlayerInput;

/**
 * Izquierda/derecha para cambiar un valor (cuántos enemigos, un volumen). Al marcar la dirección se cambia una vez y, mientras se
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
        // Las flechas no están mapeadas como acción de juego (A/D sí), así que
        // se leen directas del teclado.
        int arrows = (keyboard.isDown(KeyEvent.VK_RIGHT) ? 1 : 0) - (keyboard.isDown(KeyEvent.VK_LEFT) ? 1 : 0);
        double direction = arrows != 0 ? arrows : input.moveX();
        if (Math.abs(direction) <= STICK_THRESHOLD) {
            held = false;
            repeatTimer = 0;
            return 0;
        }
        boolean first = !held;
        held = true;
        repeatTimer -= dt;
        if (first || repeatTimer <= 0) {
            repeatTimer = first ? REPEAT_DELAY : REPEAT_INTERVAL;
            return direction > 0 ? 1 : -1;
        }
        return 0;
    }
}