package juego.input;

import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.util.Arrays;

/**
 * Estado del teclado.
 * <p>
 * Swing avisa de las teclas en su propio hilo y en cualquier momento, pero la
 * lógica del juego necesita una foto fija de cada paso. Por eso hay tres
 * copias del estado:
 * <ul>
 *   <li>{@code live}: lo que dice Swing ahora mismo.</li>
 *   <li>{@code current}: la foto de este paso, la que lee el juego.</li>
 *   <li>{@code previous}: la foto del paso anterior, para saber si una tecla
 *       se acaba de pulsar.</li>
 * </ul>
 * Los métodos {@code synchronized} evitan que los dos hilos toquen
 * {@code live} a la vez.
 */
public class Keyboard extends KeyAdapter {

    /** Cubre todas las teclas habituales; las de código mayor se ignoran. */
    private static final int KEY_COUNT = 256;

    private final boolean[] live = new boolean[KEY_COUNT];
    private final boolean[] current = new boolean[KEY_COUNT];
    private final boolean[] previous = new boolean[KEY_COUNT];

    @Override
    public synchronized void keyPressed(KeyEvent e) {
        set(e.getKeyCode(), true);
    }

    @Override
    public synchronized void keyReleased(KeyEvent e) {
        set(e.getKeyCode(), false);
    }

    /** Suelta todas las teclas (por ejemplo, cuando la ventana pierde el foco). */
    public synchronized void releaseAll() {
        Arrays.fill(live, false);
    }

    /** Toma la foto del teclado. Se llama una vez al principio de cada paso. */
    public synchronized void poll() {
        System.arraycopy(current, 0, previous, 0, KEY_COUNT);
        System.arraycopy(live, 0, current, 0, KEY_COUNT);
    }

    /** ¿Está la tecla pulsada? Útil para acciones continuas, como andar. */
    public boolean isDown(int keyCode) {
        return isValid(keyCode) && current[keyCode];
    }

    /** ¿Se ha pulsado justo en este paso? Útil para acciones únicas, como saltar. */
    public boolean wasPressed(int keyCode) {
        return isValid(keyCode) && current[keyCode] && !previous[keyCode];
    }

    /** ¿Se ha pulsado alguna tecla en este paso? Sirve para saber qué dispositivo se usa. */
    public boolean anyPressed() {
        for (int keyCode = 0; keyCode < KEY_COUNT; keyCode++) {
            if (wasPressed(keyCode)) {
                return true;
            }
        }
        return false;
    }

    private void set(int keyCode, boolean pressed) {
        if (isValid(keyCode)) {
            live[keyCode] = pressed;
        }
    }

    private boolean isValid(int keyCode) {
        return keyCode >= 0 && keyCode < KEY_COUNT;
    }
}
