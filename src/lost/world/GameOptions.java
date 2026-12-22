package lost.world;

/**
 * Opciones de juego que afectan al mundo y que el jugador cambia en
 * Opciones (sangre y vibración del mando). Es estado global porque es un
 * ajuste del jugador, no de una partida; quien lo guarda en disco es
 * {@code lost.core.OptionsStore}.
 */
public final class GameOptions {

    private static volatile boolean blood = true;
    private static volatile boolean vibration = true;

    private GameOptions() {
    }

    /** ¿Sale sangre con los golpes? Con «no», salen chispas en su lugar. */
    public static boolean blood() {
        return blood;
    }

    public static void setBlood(boolean value) {
        blood = value;
    }

    /** ¿Vibra el mando con los golpes, parrys, muertes y disparos cercanos? */
    public static boolean vibration() {
        return vibration;
    }

    public static void setVibration(boolean value) {
        vibration = value;
    }
}
