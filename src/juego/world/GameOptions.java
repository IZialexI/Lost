package juego.world;

/**
 * Opciones de juego que afectan al mundo y que el jugador cambia en
 * Opciones. De momento solo una: si sale sangre. Es estado global porque
 * es un ajuste del jugador, no de una partida; quien lo guarda en disco es
 * {@code juego.core.OptionsStore}.
 */
public final class GameOptions {

    private static volatile boolean blood = true;

    private GameOptions() {
    }

    /** ¿Sale sangre con los golpes? Con «no», salen chispas en su lugar. */
    public static boolean blood() {
        return blood;
    }

    public static void setBlood(boolean value) {
        blood = value;
    }
}
