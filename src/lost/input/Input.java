package lost.input;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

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
public class Input implements PlayerInput, Rumble {

    private final Keyboard keyboard;
    private final Gamepads gamepads = new Gamepads();
    private DeviceType activeDevice = DeviceType.KEYBOARD;
    /** Entrada del jugador 2, creada al ligarla al segundo mando (drop-in coop). */
    private GamepadInput secondPlayer;
    /** El mando al que está ligada esa entrada, para avisarle si se desconecta. */
    private Gamepad secondPlayerPad;

    public Input(Keyboard keyboard) {
        this.keyboard = keyboard;
        gamepads.setOnDisconnect(gamepad -> {
            if (gamepad == secondPlayerPad && secondPlayer != null) {
                secondPlayer.onDisconnected(); // Deja de responder: todo a 0.
            }
        });
    }

    /** Arranca los mandos. Debe llamarse desde el hilo del bucle. */
    public void start() {
        gamepads.start();
    }

    public void stop() {
        gamepads.stopRumble();
        gamepads.stop();
    }

    @Override
    public void play(int playerIndex, Pulse pulse) {
        if (pulse != null) {
            gamepads.rumble(playerIndex, pulse.low, pulse.high, pulse.durationMs);
        }
    }

    @Override
    public void stopAll() {
        gamepads.stopRumble();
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
        return keyboard.isDown(action.getKey()) || gamepads.isDown(action.getButton(), null);
    }

    /** ¿Se ha hecho la acción justo en este paso? Útil para acciones únicas, como saltar. */
    @Override
    public boolean wasPressed(Action action) {
        return keyboard.wasPressed(action.getKey()) || gamepads.wasPressed(action.getButton(), null);
    }

    /**
     * Dirección horizontal de movimiento, de -1 (izquierda) a 1 (derecha).
     * Las teclas y la cruceta dan -1, 0 o 1; el stick, cualquier valor
     * intermedio. Si se usan a la vez, mandan las teclas y la cruceta.
     */
    @Override
    public double moveX() {
        return axis(Action.MOVE_LEFT, Action.MOVE_RIGHT, gamepads.stickX(null));
    }

    /** Dirección vertical de movimiento, de -1 (arriba) a 1 (abajo). */
    @Override
    public double moveY() {
        return axis(Action.MOVE_UP, Action.MOVE_DOWN, gamepads.stickY(null));
    }

    /** Dispositivo usado por última vez; decide qué glifos se muestran. */
    public DeviceType getActiveDevice() {
        return activeDevice;
    }

    /** ¿Hay un segundo mando conectado? El primero es el del jugador 1, junto al teclado. */
    public boolean hasSecondGamepad() {
        return gamepads.gamepadAt(1) != null;
    }

    /** ¿Se ha pulsado un botón de cara (A/B/X/Y) en el segundo mando? */
    public boolean secondGamepadFaceButtonPressed() {
        return gamepads.faceButtonJustPressed(1);
    }

    /**
     * ¿Se ha pulsado algún botón o gatillo de algún mando en este paso?
     * Lo usa la pantalla de controles para reasignar botones del mando.
     */
    public Button justPressedButton() {
        return gamepads.anyButtonJustPressed();
    }

    /**
     * La entrada del jugador 2, ligada al segundo mando conectado. Se crea
     * una sola vez: si ese mando se desconecta, la entrada queda muda en vez
     * de reventar (ver {@link GamepadInput#onDisconnected}).
     */
    public GamepadInput secondPlayerInput() {
        if (secondPlayer == null) {
            secondPlayerPad = gamepads.gamepadAt(1);
            secondPlayer = new GamepadInput(secondPlayerPad);
        }
        return secondPlayer;
    }

    /**
     * La entrada del jugador 1 mientras hay un jugador 2 en la partida: todo
     * menos el mando del 2. Los menús y la pausa siguen usando esta clase
     * entera, para que respondan a cualquiera de los dos.
     */
    public PlayerInput firstPlayerInput() {
        return new FirstPlayerInput(keyboard, gamepads, secondPlayerPad);
    }

    /**
     * Foto de cada dispositivo por separado: primero el teclado y luego cada
     * mando en orden de conexión. A diferencia del resto de {@code Input},
     * no mezcla dispositivos: es para la prueba de entrada.
     */
    public List<DeviceState> deviceStates() {
        List<DeviceState> states = new ArrayList<>();
        Set<Action> keys = EnumSet.noneOf(Action.class);
        for (Action action : Action.values()) {
            if (keyboard.isDown(action.getKey())) {
                keys.add(action);
            }
        }
        states.add(new DeviceState("Teclado y ratón", DeviceType.KEYBOARD, keys, false, 0, 0));

        Gamepad pad;
        for (int i = 0; (pad = gamepads.gamepadAt(i)) != null; i++) {
            Set<Action> held = EnumSet.noneOf(Action.class);
            for (Action action : Action.values()) {
                if (pad.isDown(action.getButton())) {
                    held.add(action);
                }
            }
            String model = pad.getType() == DeviceType.PLAYSTATION ? "PlayStation" : "Xbox";
            states.add(new DeviceState("Mando " + model + " " + (i + 1), pad.getType(), held, true, pad.getStickX(), pad.getStickY()));
        }
        return states;
    }

    private double axis(Action negative, Action positive, double stick) {
        int digital = (isDown(positive) ? 1 : 0) - (isDown(negative) ? 1 : 0);
        return digital != 0 ? digital : stick;
    }
}
