package lost.input;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BOOLEAN;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_SHORT;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;

/**
 * Puente mínimo con SDL3, la librería en C que usamos para leer los mandos.
 * <p>
 * Java no sabe leer mandos por sí solo. SDL3 sí: habla con cada tipo de mando
 * (XInput en Xbox, HID en DualSense...) y los presenta todos con la misma
 * distribución de botones. Para llamarla usamos la API FFM de Java
 * ({@code java.lang.foreign}): se busca cada función dentro de la librería y
 * se describe su firma en C para que Java sepa cómo pasarle los datos.
 * <p>
 * Solo están las funciones que el juego usa. Todas deben llamarse desde el
 * hilo que creó este objeto: la memoria reservada pertenece a ese hilo.
 */
final class Sdl {

    // Valores copiados de las cabeceras de SDL3 (SDL_init.h, SDL_events.h,
    // SDL_gamepad.h). Si SDL los cambiara, habría que actualizarlos aquí.
    private static final int INIT_GAMEPAD = 0x2000;
    static final int EVENT_GAMEPAD_ADDED = 0x653;
    static final int EVENT_GAMEPAD_REMOVED = 0x654;
    static final int GAMEPAD_TYPE_PS3 = 4;
    static final int GAMEPAD_TYPE_PS4 = 5;
    static final int GAMEPAD_TYPE_PS5 = 6;

    // Ejes de mando (SDL_GamepadAxis). Los sticks van de -32768 a 32767 (en
    // Y, negativo es arriba) y los gatillos de 0 a 32767.
    static final int AXIS_LEFT_X = 0;
    static final int AXIS_LEFT_Y = 1;
    static final int AXIS_LEFT_TRIGGER = 4;
    static final int AXIS_RIGHT_TRIGGER = 5;

    /** SDL_Event es una unión de 128 bytes; de ella solo leemos dos campos. */
    private static final long EVENT_SIZE = 128;
    private static final long EVENT_TYPE_OFFSET = 0;
    /** Campo {@code which} (id del mando) de SDL_GamepadDeviceEvent. */
    private static final long EVENT_GAMEPAD_ID_OFFSET = 16;

    /** Nombres con los que puede estar instalada SDL3 según el sistema. */
    private static final String[] LIBRARY_NAMES = { "libSDL3.so.0", System.mapLibraryName("SDL3") };

    // La arena es la dueña de la memoria nativa que usamos. Al cerrarla se
    // libera todo de golpe, también la propia librería.
    private final Arena arena = Arena.ofConfined();
    private final Linker linker = Linker.nativeLinker();
    private final SymbolLookup library;
    private final MemorySegment event;

    private final MethodHandle setHint;
    private final MethodHandle init;
    private final MethodHandle quit;
    private final MethodHandle getError;
    private final MethodHandle pollEvent;
    private final MethodHandle openGamepad;
    private final MethodHandle closeGamepad;
    private final MethodHandle getGamepadType;
    private final MethodHandle getGamepadButton;
    private final MethodHandle getGamepadAxis;
    private final MethodHandle rumbleGamepad;

    /**
     * Carga SDL3 y arranca su sistema de mandos.
     *
     * @throws IllegalStateException si SDL3 no está instalada o no arranca.
     */
    Sdl() {
        library = loadLibrary();

        // Cada FunctionDescriptor es la firma en C: primero el tipo que
        // devuelve y después los de sus parámetros. Un puntero es ADDRESS.
        setHint = function("SDL_SetHint", FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, ADDRESS));
        init = function("SDL_Init", FunctionDescriptor.of(JAVA_BOOLEAN, JAVA_INT));
        quit = function("SDL_Quit", FunctionDescriptor.ofVoid());
        getError = function("SDL_GetError", FunctionDescriptor.of(ADDRESS));
        pollEvent = function("SDL_PollEvent", FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS));
        openGamepad = function("SDL_OpenGamepad", FunctionDescriptor.of(ADDRESS, JAVA_INT));
        closeGamepad = function("SDL_CloseGamepad", FunctionDescriptor.ofVoid(ADDRESS));
        getGamepadType = function("SDL_GetGamepadType", FunctionDescriptor.of(JAVA_INT, ADDRESS));
        getGamepadButton = function("SDL_GetGamepadButton", FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, JAVA_INT));
        getGamepadAxis = function("SDL_GetGamepadAxis", FunctionDescriptor.of(JAVA_SHORT, ADDRESS, JAVA_INT));
        rumbleGamepad = function("SDL_RumbleGamepad",
                FunctionDescriptor.of(JAVA_BOOLEAN, ADDRESS, JAVA_SHORT, JAVA_SHORT, JAVA_INT));

        event = arena.allocate(EVENT_SIZE);

        // Por defecto SDL captura Ctrl+C para convertirlo en un evento suyo,
        // y la terminal ya no podría cerrar el juego.
        call(setHint, arena.allocateFrom("SDL_NO_SIGNAL_HANDLERS"), arena.allocateFrom("1"));

        if (!(boolean) call(init, INIT_GAMEPAD)) {
            String error = error();
            arena.close();
            throw new IllegalStateException("SDL_Init ha fallado: " + error);
        }
    }

    /** Apaga SDL y libera toda su memoria. El objeto no puede usarse después. */
    void close() {
        call(quit);
        arena.close();
    }

    /** Último mensaje de error de SDL. */
    String error() {
        MemorySegment text = (MemorySegment) call(getError);
        // SDL devuelve un puntero sin tamaño conocido; reinterpret le da uno
        // suficiente para leer la cadena hasta su '\0' final.
        return text.reinterpret(Long.MAX_VALUE).getString(0);
    }

    /**
     * Saca el siguiente evento de la cola de SDL.
     *
     * @return su tipo, o 0 si la cola está vacía.
     */
    int nextEvent() {
        boolean hasEvent = (boolean) call(pollEvent, event);
        return hasEvent ? event.get(JAVA_INT, EVENT_TYPE_OFFSET) : 0;
    }

    /** Id del mando del último evento leído. Solo vale para eventos de mando. */
    int eventGamepadId() {
        return event.get(JAVA_INT, EVENT_GAMEPAD_ID_OFFSET);
    }

    /** @return el mando abierto, o {@link MemorySegment#NULL} si ha fallado. */
    MemorySegment openGamepad(int id) {
        return (MemorySegment) call(openGamepad, id);
    }

    void closeGamepad(MemorySegment gamepad) {
        call(closeGamepad, gamepad);
    }

    /** Modelo del mando (SDL_GamepadType): Xbox, PS5, Switch... */
    int gamepadType(MemorySegment gamepad) {
        return (int) call(getGamepadType, gamepad);
    }

    boolean gamepadButton(MemorySegment gamepad, int button) {
        return (boolean) call(getGamepadButton, gamepad, button);
    }

    /** Valor de un eje: de -32768 a 32767 en los sticks, de 0 a 32767 en los gatillos. */
    short gamepadAxis(MemorySegment gamepad, int axis) {
        return (short) call(getGamepadAxis, gamepad, axis);
    }

    /**
     * Activa los dos motores del mando ({@code low} y {@code high} en [0, 1]) durante
     * {@code durationMs} ms. Pasar 0 en ambos detiene la vibración en curso.
     */
    boolean rumbleGamepad(MemorySegment gamepad, double low, double high, int durationMs) {
        short lowU16 = (short) Math.clamp(Math.round(low * 0xFFFF), 0, 0xFFFF);
        short highU16 = (short) Math.clamp(Math.round(high * 0xFFFF), 0, 0xFFFF);
        return (boolean) call(rumbleGamepad, gamepad, lowU16, highU16, Math.max(0, durationMs));
    }

    private SymbolLookup loadLibrary() {
        for (String name : LIBRARY_NAMES) {
            try {
                return SymbolLookup.libraryLookup(name, arena);
            } catch (IllegalArgumentException e) {
                // No está con este nombre: se prueba el siguiente.
            }
        }
        arena.close();
        throw new IllegalStateException("SDL3 no está instalada");
    }

    private MethodHandle function(String name, FunctionDescriptor signature) {
        MemorySegment address = library.find(name)
                .orElseThrow(() -> new IllegalStateException("SDL3 no tiene " + name + "; ¿versión antigua?"));
        return linker.downcallHandle(address, signature);
    }

    /**
     * Llama a una función de SDL. {@code invokeWithArguments} declara que
     * puede lanzar cualquier cosa, así que aquí se convierte en una excepción
     * normal y el resto de métodos queda limpio.
     */
    private static Object call(MethodHandle function, Object... arguments) {
        try {
            return function.invokeWithArguments(arguments);
        } catch (Throwable e) {
            throw new IllegalStateException("Fallo al llamar a SDL", e);
        }
    }
}
