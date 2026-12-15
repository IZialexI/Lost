package juego.input;

/**
 * Entrada del juego: une teclado y mandos y la traduce a {@link Action}s.
 * <p>
 * La lógica pregunta por acciones ("¿se ha pulsado CONFIRM?"), nunca por
 * teclas o botones concretos. Así todo funciona igual con cualquier
 * dispositivo y se sabe qué glifo mostrar para cada acción.
 * <p>
 * Es la entrada del jugador 1 (teclado + cualquier mando) y por eso sirve
 * como {@link PlayerInput}: el mundo no necesita saber de qué dispositivo
 * viene, solo que hay un jugador.
 */
public class Input implements PlayerInput {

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
    @Override
    public boolean isDown(Action action) {
        return keyboard.isDown(action.getKey()) || gamepads.isDown(action.getButton());
    }

    /** ¿Se ha hecho la acción justo en este paso? Útil para acciones únicas, como saltar. */
    @Override
    public boolean wasPressed(Action action) {
        return keyboard.wasPressed(action.getKey()) || gamepads.wasPressed(action.getButton());
    }

    /**
     * Dirección horizontal de movimiento, de -1 (izquierda) a 1 (derecha).
     * Las teclas y la cruceta dan -1, 0 o 1; el stick, cualquier valor
     * intermedio. Si se usan a la vez, mandan las teclas y la cruceta.
     */
    @Override
    public double moveX() {
        return axis(Action.MOVE_LEFT, Action.MOVE_RIGHT, gamepads.stickX());
    }

    /** Dirección vertical de movimiento, de -1 (arriba) a 1 (abajo). */
    @Override
    public double moveY() {
        return axis(Action.MOVE_UP, Action.MOVE_DOWN, gamepads.stickY());
    }

    /** Dispositivo usado por última vez; decide qué glifos se muestran. */
    public DeviceType getActiveDevice() {
        return activeDevice;
    }

    private double axis(Action negative, Action positive, double stick) {
        int digital = (isDown(positive) ? 1 : 0) - (isDown(negative) ? 1 : 0);
        return digital != 0 ? digital : stick;
    }
}
