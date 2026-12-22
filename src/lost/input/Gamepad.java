package lost.input;

import java.lang.foreign.MemorySegment;

/**
 * Un mando conectado. Guarda el estado de sus botones en el paso actual y en
 * el anterior, igual que {@link Keyboard} hace con las teclas, y la posición
 * del stick izquierdo, que es con el que se mueve el personaje.
 */
final class Gamepad {

    /** Un gatillo cuenta como pulsado a partir de la mitad de su recorrido. */
    private static final short TRIGGER_THRESHOLD = Short.MAX_VALUE / 2;

    /**
     * Zona muerta del stick, en fracción de su recorrido. En reposo los
     * sticks nunca marcan 0 exacto; por debajo de esto se ignora. Se mide la
     * distancia al centro (zona circular) y no cada eje por separado: así
     * las diagonales no se "enganchan" a los ejes.
     */
    private static final double STICK_DEADZONE = 0.25;

    /** {@code values()} crea un array nuevo en cada llamada; se guarda uno. */
    private static final Button[] BUTTONS = Button.values();

    private final MemorySegment handle;
    private final DeviceType type;
    private final boolean[] current = new boolean[BUTTONS.length];
    private final boolean[] previous = new boolean[BUTTONS.length];

    /** Stick izquierdo, de -1 a 1 en cada eje (Y positivo es abajo, como en pantalla). */
    private double stickX;
    private double stickY;

    Gamepad(MemorySegment handle, DeviceType type) {
        this.handle = handle;
        this.type = type;
    }

    DeviceType getType() {
        return type;
    }

    /** Lee botones y stick. Una vez al principio de cada paso. */
    void poll(Sdl sdl) {
        System.arraycopy(current, 0, previous, 0, current.length);
        for (Button button : BUTTONS) {
            current[button.ordinal()] = read(sdl, button);
        }
        readStick(sdl);
    }

    void close(Sdl sdl) {
        sdl.closeGamepad(handle);
    }

    /** Lanza un pulso de vibración en este mando si tiene un handle nativo válido. */
    void rumble(Sdl sdl, double low, double high, int durationMs) {
        if (handle != null && !handle.equals(MemorySegment.NULL)) {
            sdl.rumbleGamepad(handle, low, high, durationMs);
        }
    }

    boolean isDown(Button button) {
        return current[button.ordinal()];
    }

    boolean wasPressed(Button button) {
        return current[button.ordinal()] && !previous[button.ordinal()];
    }

    /** ¿Se ha pulsado algún botón o se está moviendo el stick? Sirve para saber qué dispositivo se usa. */
    boolean anyInput() {
        if (isStickMoved()) {
            return true;
        }
        for (Button button : BUTTONS) {
            if (wasPressed(button)) {
                return true;
            }
        }
        return false;
    }

    boolean isStickMoved() {
        return stickX != 0 || stickY != 0;
    }

    double getStickX() {
        return stickX;
    }

    double getStickY() {
        return stickY;
    }

    private boolean read(Sdl sdl, Button button) {
        if (button.trigger) {
            return sdl.gamepadAxis(handle, button.sdlCode) > TRIGGER_THRESHOLD;
        }
        return sdl.gamepadButton(handle, button.sdlCode);
    }

    private void readStick(Sdl sdl) {
        double x = sdl.gamepadAxis(handle, Sdl.AXIS_LEFT_X) / (double) Short.MAX_VALUE;
        double y = sdl.gamepadAxis(handle, Sdl.AXIS_LEFT_Y) / (double) Short.MAX_VALUE;
        double distance = Math.hypot(x, y);
        if (distance < STICK_DEADZONE) {
            stickX = 0;
            stickY = 0;
            return;
        }
        // Se reescala para que el recorrido útil vaya de 0 (borde de la zona
        // muerta) a 1 (tope). Sin esto, el personaje pasaría de golpe de
        // quieto a un cuarto de velocidad.
        double scale = Math.min(1, (distance - STICK_DEADZONE) / (1 - STICK_DEADZONE)) / distance;
        stickX = x * scale;
        stickY = y * scale;
    }
}
