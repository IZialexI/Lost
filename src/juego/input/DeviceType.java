package juego.input;

/**
 * Tipo de dispositivo que está usando el jugador. Decide qué glifos se
 * muestran en pantalla.
 */
public enum DeviceType {
    KEYBOARD("Teclado"),
    XBOX("Xbox"),
    PLAYSTATION("PlayStation");

    private final String label;

    DeviceType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /**
     * Traduce el modelo de mando que da SDL. Todo lo que no es PlayStation
     * usa los glifos de Xbox, porque la distribución estándar de SDL es la
     * del mando de Xbox.
     */
    static DeviceType fromSdl(int sdlGamepadType) {
        return switch (sdlGamepadType) {
            case Sdl.GAMEPAD_TYPE_PS3, Sdl.GAMEPAD_TYPE_PS4, Sdl.GAMEPAD_TYPE_PS5 -> PLAYSTATION;
            default -> XBOX;
        };
    }
}
