package juego.audio;

/**
 * Efectos de sonido del juego. Cada uno tiene una o varias grabaciones
 * ({@code res/sonido/golpe1.wav}, {@code golpe2.wav}...) y se elige una al azar
 * cada vez, para que repetirlo mucho no canse.
 */
public enum Sound {

    /** Espada contra un cuerpo: cualquier golpe que quita vida, a quien sea. */
    HIT("golpe", 3, 0.9, true),
    /** El golpe que mata a un enemigo: como {@link #HIT}, pero más fuerte y sangriento. */
    KILL("muerte", 3, 1, true),
    /** Choque de espadas: cualquier parry, lo haga quien lo haga. */
    PARRY("parry", 3, 0.75, true),
    DASH("dash", 3, 0.7, true),
    SHOT("disparo", 3, 0.6, true),
    /** El tiempo se frena y vuelve a la normalidad: estos dos marcan el cambio, así que no se frenan. */
    TIME_SLOWS("lento", 1, 0.8, false),
    TIME_RESUMES("normal", 1, 0.8, false);

    final String file;
    final int variants;
    final double volume;
    /** ¿Le afecta la cámara lenta? */
    final boolean slowable;

    Sound(String file, int variants, double volume, boolean slowable) {
        this.file = file;
        this.variants = variants;
        this.volume = volume;
        this.slowable = slowable;
    }
}
