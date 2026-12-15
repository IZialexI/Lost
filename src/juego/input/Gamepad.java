package juego.input;

import java.lang.foreign.MemorySegment;

/**
 * Un mando conectado. Guarda el estado de sus botones en el paso actual y en
 * el anterior, igual que {@link Keyboard} hace con las teclas.
 */
final class Gamepad {

    /** Un gatillo cuenta como pulsado a partir de la mitad de su recorrido. */
    private static final short TRIGGER_THRESHOLD = Short.MAX_VALUE / 2;

    /** {@code values()} crea un array nuevo en cada llamada; se guarda uno. */
    private static final Button[] BUTTONS = Button.values();

    private final MemorySegment handle;
    private final DeviceType type;
    private final boolean[] current = new boolean[BUTTONS.length];
    private final boolean[] previous = new boolean[BUTTONS.length];

    Gamepad(MemorySegment handle, DeviceType type) {
        this.handle = handle;
        this.type = type;
    }

    DeviceType getType() {
        return type;
    }

    /** Lee el estado de todos los botones. Una vez al principio de cada paso. */
    void poll(Sdl sdl) {
        System.arraycopy(current, 0, previous, 0, current.length);
        for (Button button : BUTTONS) {
            current[button.ordinal()] = read(sdl, button);
        }
    }

    void close(Sdl sdl) {
        sdl.closeGamepad(handle);
    }

    boolean isDown(Button button) {
        return current[button.ordinal()];
    }

    boolean wasPressed(Button button) {
        return current[button.ordinal()] && !previous[button.ordinal()];
    }

    /** ¿Se ha pulsado algún botón en este paso? */
    boolean anyPressed() {
        for (Button button : BUTTONS) {
            if (wasPressed(button)) {
                return true;
            }
        }
        return false;
    }

    private boolean read(Sdl sdl, Button button) {
        if (button.trigger) {
            return sdl.gamepadAxis(handle, button.sdlCode) > TRIGGER_THRESHOLD;
        }
        return sdl.gamepadButton(handle, button.sdlCode);
    }
}
