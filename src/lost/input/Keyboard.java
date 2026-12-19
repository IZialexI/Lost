package lost.input;

import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.util.Arrays;

/**
 * Estado del teclado y de los botones del ratón. Cada botón se trata como una
 * tecla más, con un código propio ({@link #MOUSE_LEFT}...): así una acción
 * puede ir en cualquiera de los dos sin que nadie más tenga que distinguirlos.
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
 * Además, {@code tapped} recuerda lo que se ha pulsado desde la última foto: en
 * un PC lento, un toque corto empieza y acaba entre dos pasos y, sin él, se perdería.
 * Los métodos {@code synchronized} evitan que los dos hilos toquen
 * {@code live} a la vez.
 */
public class Keyboard extends KeyAdapter {

    /** Aquí acaban las teclas habituales y empiezan los botones del ratón. */
    private static final int MOUSE_BASE = 256;
    public static final int MOUSE_LEFT = MOUSE_BASE + MouseEvent.BUTTON1;
    /** Pulsar la rueda. */
    public static final int MOUSE_MIDDLE = MOUSE_BASE + MouseEvent.BUTTON2;
    public static final int MOUSE_RIGHT = MOUSE_BASE + MouseEvent.BUTTON3;
    /** Las teclas raras y los botones de más, con códigos mayores, se ignoran. */
    private static final int KEY_COUNT = MOUSE_RIGHT + 1;

    private final boolean[] live = new boolean[KEY_COUNT];
    private final boolean[] tapped = new boolean[KEY_COUNT];
    private final boolean[] current = new boolean[KEY_COUNT];
    private final boolean[] previous = new boolean[KEY_COUNT];

    @Override
    public synchronized void keyPressed(KeyEvent e) {
        setKey(e, true);
    }

    @Override
    public synchronized void keyReleased(KeyEvent e) {
        setKey(e, false);
    }

    /** Un botón del ratón ({@code MouseEvent.BUTTON...}) se ha pulsado o soltado. */
    public synchronized void setMouseButton(int button, boolean pressed) {
        set(MOUSE_BASE + button, pressed);
    }

    /** Suelta todas las teclas y botones (por ejemplo, cuando la ventana pierde el foco). */
    public synchronized void releaseAll() {
        Arrays.fill(live, false);
        Arrays.fill(tapped, false);
    }

    /** Toma la foto del teclado. Se llama una vez al principio de cada paso. */
    public synchronized void poll() {
        System.arraycopy(current, 0, previous, 0, KEY_COUNT);
        for (int keyCode = 0; keyCode < KEY_COUNT; keyCode++) {
            current[keyCode] = live[keyCode] || tapped[keyCode]; // Un toque ya soltado cuenta al menos un paso.
        }
        Arrays.fill(tapped, false);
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

    /**
     * ¿Se ha pulsado alguna tecla (o botón del ratón) en este paso?
     * Devuelve su código o -1. Lo usa la pantalla de controles para saber
     * qué tecla nueva se ha pulsado.
     */
    public synchronized int anyPressedCode() {
        for (int keyCode = 0; keyCode < KEY_COUNT; keyCode++) {
            if (wasPressed(keyCode)) {
                return keyCode;
            }
        }
        return -1;
    }

    private void setKey(KeyEvent e, boolean pressed) {
        // Una tecla rara puede tener el código de un botón del ratón: no cuenta.
        if (e.getKeyCode() < MOUSE_BASE) {
            set(e.getKeyCode(), pressed);
        }
    }

    private void set(int keyCode, boolean pressed) {
        if (isValid(keyCode)) {
            live[keyCode] = pressed;
            tapped[keyCode] |= pressed;
        }
    }

    private boolean isValid(int keyCode) {
        return keyCode >= 0 && keyCode < KEY_COUNT;
    }
}
