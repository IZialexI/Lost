package lost.audio;

/**
 * Los volúmenes que el jugador cambia en Opciones → Sonido, de 0 (mudo) a
 * {@link #MAX}. Es estado global porque es un ajuste del jugador, no de una
 * partida; quien lo guarda en disco es {@code lost.core.OptionsStore}.
 */
public final class AudioOptions {

    public static final int MAX = 10;
    /** La música nace por debajo de los efectos: en combate, lo que avisa son ellos. */
    public static final int DEFAULT_MUSIC = 7;
    public static final int DEFAULT_EFFECTS = 10;

    // volatile: los cambia el hilo del juego y los lee el del sonido.
    private static volatile int music = DEFAULT_MUSIC;
    private static volatile int effects = DEFAULT_EFFECTS;

    private AudioOptions() {
        // Solo métodos estáticos.
    }

    public static int music() {
        return music;
    }

    public static void setMusic(int value) {
        music = Math.clamp(value, 0, MAX);
    }

    public static int effects() {
        return effects;
    }

    public static void setEffects(int value) {
        effects = Math.clamp(value, 0, MAX);
    }

    /**
     * Por cuánto se multiplica el sonido con ese volumen. Al cuadrado, porque
     * el oído no es lineal: con una recta, de 10 a 5 apenas se notaría.
     */
    static double gain(int volume) {
        double fraction = (double) volume / MAX;
        return fraction * fraction;
    }
}
