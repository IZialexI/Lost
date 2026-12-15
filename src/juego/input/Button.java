package juego.input;

/**
 * Botones del mando con la distribución estándar de SDL.
 * <p>
 * Los nombres indican la <em>posición</em>, no la letra: {@code SOUTH} es el
 * de abajo de los cuatro botones principales, que en Xbox es la A y en
 * PlayStation la cruz. Qué se dibuja para cada uno lo decide
 * {@link juego.ui.Glyphs}.
 * <p>
 * En SDL los gatillos son ejes (de 0, suelto, a 32767, a fondo). Aquí se
 * tratan como botones para poder asignarles acciones igual que al resto.
 */
public enum Button {
    SOUTH(0),
    EAST(1),
    WEST(2),
    NORTH(3),
    BACK(4),
    GUIDE(5),
    START(6),
    LEFT_STICK(7),
    RIGHT_STICK(8),
    LEFT_SHOULDER(9),
    RIGHT_SHOULDER(10),
    DPAD_UP(11),
    DPAD_DOWN(12),
    DPAD_LEFT(13),
    DPAD_RIGHT(14),
    LEFT_TRIGGER(Sdl.AXIS_LEFT_TRIGGER, true),
    RIGHT_TRIGGER(Sdl.AXIS_RIGHT_TRIGGER, true);

    /** Código en SDL: un SDL_GamepadButton o, si es gatillo, un SDL_GamepadAxis. */
    final int sdlCode;
    final boolean trigger;

    Button(int sdlCode) {
        this(sdlCode, false);
    }

    Button(int sdlCode, boolean trigger) {
        this.sdlCode = sdlCode;
        this.trigger = trigger;
    }
}
