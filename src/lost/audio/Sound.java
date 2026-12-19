package lost.audio;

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
    /**
     * La katana cortando el aire: cada ataque del jugador, acierte o no (si
     * acierta suena además el golpe). Corto y agudo, para no confundirse con
     * el dash, y bajo: suena muchísimo y no debe tapar los golpes.
     */
    SWING("aire", 3, 0.4, true),
    /** Pistola: estallido seco con cuerpo y cola corta. Más fuerte que el resto: es el aviso de peligro. */
    SHOT("disparo", 3, 0.85, true),
    /** La onda expansiva golpea el suelo. */
    SHOCKWAVE("onda", 1, 0.9, true),
    /** Carga del especial: sube durante 1 s, lo que tarda en llenarse. Se corta al soltarlo. */
    CHARGE("carga", 1, 0.7, true),
    /** Curación: 1 s canalizando y dos notas al hacer efecto. Se corta si un golpe la interrumpe. */
    HEAL("cura", 1, 0.8, true),
    /** El gancho: disparo, cable y enganche. */
    HOOK("gancho", 1, 0.6, true),
    /** Timbre y puertas del ascensor. */
    ELEVATOR("ascensor", 1, 0.7, true),
    /** Un enemigo ha visto a alguien: es el aviso del sigilo, a la vez que su «!». */
    ALERT("alerta", 1, 0.7, true),
    /** El dron se estrella y explota: el sonido más fuerte del juego, porque mata a todo lo que alcanza. */
    EXPLOSION("explosion", 1, 0.9, true),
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
