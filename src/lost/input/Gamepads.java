package lost.input;

import java.lang.foreign.MemorySegment;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Todos los mandos conectados. Los abre al conectarse, los cierra al
 * desconectarse y combina su estado.
 * <p>
 * Se conservan en orden de conexión: el primero es el del jugador 1 (junto
 * al teclado) y los siguientes son los mandos drop-in de los demás jugadores.
 * <p>
 * Si SDL3 no está disponible, no hay mandos y el juego sigue funcionando con
 * teclado. Todos los métodos deben llamarse desde el hilo del bucle.
 */
final class Gamepads {

    /** Los cuatro botones de cara: con cualquiera entra el jugador 2. */
    private static final Button[] FACE_BUTTONS = { Button.SOUTH, Button.EAST, Button.WEST, Button.NORTH };

    /**
     * Mandos abiertos por su id en SDL. {@code LinkedHashMap} para no perder
     * el orden de conexión: de él sale qué mando es de cada jugador.
     */
    private final Map<Integer, Gamepad> connected = new LinkedHashMap<>();

    /** {@code null} si SDL3 no ha podido arrancar. */
    private Sdl sdl;

    /** Avisa cuando un mando se desconecta, para soltar la entrada que lo usaba. */
    private Consumer<Gamepad> onDisconnect = gamepad -> {
    };

    void start() {
        try {
            sdl = new Sdl();
        } catch (IllegalStateException e) {
            System.err.println("Mandos desactivados: " + e.getMessage());
        }
    }

    void stop() {
        if (sdl == null) {
            return;
        }
        for (Gamepad gamepad : connected.values()) {
            gamepad.close(sdl);
        }
        connected.clear();
        sdl.close();
        sdl = null;
    }

    /** Cambia el aviso de desconexión (lo usa quien ligó una entrada a un mando). */
    void setOnDisconnect(Consumer<Gamepad> listener) {
        onDisconnect = listener;
    }

    /**
     * El mando que ocupa la posición {@code index} en el orden de conexión
     * (0 es el del jugador 1), o {@code null} si no hay tantos conectados.
     */
    Gamepad gamepadAt(int index) {
        Iterator<Gamepad> it = connected.values().iterator();
        for (int i = 0; i < index && it.hasNext(); i++) {
            it.next();
        }
        return it.hasNext() ? it.next() : null;
    }

    /** ¿Se pulsó algún botón de cara (A/B/X/Y) en el mando {@code index}? */
    boolean faceButtonJustPressed(int index) {
        Gamepad gamepad = gamepadAt(index);
        if (gamepad == null) {
            return false;
        }
        for (Button button : FACE_BUTTONS) {
            if (gamepad.wasPressed(button)) {
                return true;
            }
        }
        return false;
    }

    /**
     * ¿Se ha pulsado algún botón o gatillo en algún mando en este paso?
     * Lo usa la pantalla de controles para saber qué botón nuevo se ha
     * pulsado; si hay varios, da el primero que se haya pulsado.
     */
    Button anyButtonJustPressed() {
        for (Gamepad gamepad : connected.values()) {
            for (Button button : Button.values()) {
                if (gamepad.wasPressed(button)) {
                    return button;
                }
            }
        }
        return null;
    }

    /**
     * Atiende las conexiones y desconexiones y lee el estado de cada mando.
     *
     * @return el tipo del mando que se ha usado en este paso,
     *         o vacío si no se ha tocado ninguno.
     */
    Optional<DeviceType> poll() {
        if (sdl == null) {
            return Optional.empty();
        }
        handleEvents();

        DeviceType used = null;
        for (Gamepad gamepad : connected.values()) {
            gamepad.poll(sdl);
            if (gamepad.anyInput()) {
                used = gamepad.getType();
            }
        }
        return Optional.ofNullable(used);
    }

    boolean anyConnected() {
        return !connected.isEmpty();
    }

    /**
     * Vibra el mando del jugador {@code playerIndex} (0 = jugador 1, 1 = jugador 2;
     * negativo = todos los conectados). Sin SDL o sin mando en esa posición, no hace nada.
     */
    void rumble(int playerIndex, double low, double high, int durationMs) {
        if (sdl == null) {
            return;
        }
        if (playerIndex < 0) {
            for (Gamepad gamepad : connected.values()) {
                gamepad.rumble(sdl, low, high, durationMs);
            }
            return;
        }
        Gamepad gamepad = gamepadAt(playerIndex);
        if (gamepad != null) {
            gamepad.rumble(sdl, low, high, durationMs);
        }
    }

    /** Detiene la vibración en todos los mandos conectados. */
    void stopRumble() {
        rumble(-1, 0, 0, 0);
    }

    /**
     * ¿Se mantiene el botón en algún mando? Como en las demás consultas, el
     * mando {@code excluded} no cuenta; {@code null} para mirarlos todos.
     */
    boolean isDown(Button button, Gamepad excluded) {
        for (Gamepad gamepad : connected.values()) {
            if (gamepad != excluded && gamepad.isDown(button)) {
                return true;
            }
        }
        return false;
    }

    boolean wasPressed(Button button, Gamepad excluded) {
        for (Gamepad gamepad : connected.values()) {
            if (gamepad != excluded && gamepad.wasPressed(button)) {
                return true;
            }
        }
        return false;
    }

    /** Stick izquierdo en X (de -1 a 1) del primer mando que lo esté moviendo. */
    double stickX(Gamepad excluded) {
        Gamepad gamepad = movingStick(excluded);
        return gamepad == null ? 0 : gamepad.getStickX();
    }

    /** Stick izquierdo en Y (de -1 a 1, positivo abajo) del primer mando que lo esté moviendo. */
    double stickY(Gamepad excluded) {
        Gamepad gamepad = movingStick(excluded);
        return gamepad == null ? 0 : gamepad.getStickY();
    }

    /**
     * Mando cuyo stick se está moviendo. Se toman X e Y del mismo mando:
     * mezclar ejes de mandos distintos daría direcciones sin sentido.
     */
    private Gamepad movingStick(Gamepad excluded) {
        for (Gamepad gamepad : connected.values()) {
            if (gamepad != excluded && gamepad.isStickMoved()) {
                return gamepad;
            }
        }
        return null;
    }

    /**
     * Vacía la cola de eventos de SDL. Solo interesan las conexiones; los
     * botones se leen directamente con {@link Gamepad#poll}. Al arrancar, SDL
     * también avisa así de los mandos que ya estaban conectados.
     */
    private void handleEvents() {
        int type;
        while ((type = sdl.nextEvent()) != 0) {
            switch (type) {
                case Sdl.EVENT_GAMEPAD_ADDED -> open(sdl.eventGamepadId());
                case Sdl.EVENT_GAMEPAD_REMOVED -> close(sdl.eventGamepadId());
                default -> {
                    // El resto de eventos no se usa.
                }
            }
        }
    }

    private void open(int id) {
        MemorySegment handle = sdl.openGamepad(id);
        if (handle.equals(MemorySegment.NULL)) {
            System.err.println("No se pudo abrir el mando: " + sdl.error());
            return;
        }
        connected.put(id, new Gamepad(handle, DeviceType.fromSdl(sdl.gamepadType(handle))));
    }

    private void close(int id) {
        Gamepad gamepad = connected.remove(id);
        if (gamepad != null) {
            gamepad.close(sdl);
            onDisconnect.accept(gamepad);
        }
    }
}
