package juego.input;

/**
 * Entrada del juego: une teclado y mandos y la traduce a {@link Action}s.
 * <p>
 * La lógica pregunta por acciones ("¿se ha pulsado CONFIRM?"), nunca por
 * teclas o botones concretos. Así todo funciona igual con cualquier
 * dispositivo y se sabe qué glifo mostrar para cada acción.
 */
public class Input {

    private final Keyboard keyboard;
    private final Gamepads gamepads = new Gamepads();
    private DeviceType activeDevice = DeviceType.KEYBOARD;

    public Input(Keyboard keyboard) {
        this.keyboard = keyboard;
    }

    /** Arranca los mandos. Debe llamarse desde el hilo del bucle. */
    public void start() {
        gamepads.start();
    }

    public void stop() {
        gamepads.stop();
    }

    /**
     * Toma la foto de este paso y actualiza el dispositivo activo: el último
     * con el que se ha pulsado algo. Si se desconecta el último mando, se
     * vuelve al teclado.
     */
    public void poll() {
        keyboard.poll();
        gamepads.poll().ifPresent(device -> activeDevice = device);

        if (keyboard.anyPressed() || !gamepads.anyConnected()) {
            activeDevice = DeviceType.KEYBOARD;
        }
    }

    /** ¿Se mantiene la acción? Útil para acciones continuas, como andar. */
    public boolean isDown(Action action) {
        return keyboard.isDown(action.getKey()) || gamepads.isDown(action.getButton());
    }

    /** ¿Se ha hecho la acción justo en este paso? Útil para acciones únicas, como saltar. */
    public boolean wasPressed(Action action) {
        return keyboard.wasPressed(action.getKey()) || gamepads.wasPressed(action.getButton());
    }

    /** Dispositivo usado por última vez; decide qué glifos se muestran. */
    public DeviceType getActiveDevice() {
        return activeDevice;
    }
}
