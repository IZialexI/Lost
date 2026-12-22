package lost.world;

/**
 * Parada breve al impacto (<em>hitstop</em>): congela el mundo unos milisegundos
 * al acertar un golpe, un parry o una muerte para que el contacto se sienta con peso.
 * <p>
 * Va en tiempo real (como {@link ScreenShake}): no se alarga en la cámara lenta y
 * nunca se acumula más allá de {@link #MAX_TIME}, para no cortar el ritmo ni marear.
 * Mientras dura, el mundo guarda las pulsaciones de ataque para no tragarse entradas.
 */
final class HitStop {

    /**
     * Duración de la parada según lo que ha pasado, en segundos reales.
     * A 60 fps: 2 pasos en golpe normal, 3 al recibir daño, 4 en parry, 5 en golpe fuerte y 6 al matar.
     */
    enum Kind {
        /** Golpe normal, derribo o patada. */
        LIGHT(0.030),
        /** Golpe recibido por el jugador (no mortal: la muerte ya frena el tiempo). */
        PLAYER_HIT(0.048),
        /** Parry contra arma o bala. */
        PARRY(0.062),
        /** Último golpe del combo, enemigo estrellado o caída desde conducto. */
        HEAVY(0.078),
        /** Golpe que mata a un enemigo. */
        KILL(0.095);

        final double duration;

        Kind(double duration) {
            this.duration = duration;
        }
    }

    /** Tope absoluto de acumulación (s reales, ~7 pasos a 60 fps): varios golpes a la vez no congelan el juego. */
    static final double MAX_TIME = 0.115;

    private double remaining;

    /** Suma la parada de este impacto sin pasar nunca del tope {@link #MAX_TIME}. */
    void trigger(Kind kind) {
        if (kind != null) {
            remaining = Math.min(MAX_TIME, remaining + kind.duration);
        }
    }

    /**
     * Consume un paso de tiempo real.
     *
     * @return {@code true} si el mundo debe quedarse congelado en este paso.
     */
    boolean consume(double realDt) {
        if (remaining <= 0) {
            return false;
        }
        remaining = Math.max(0, remaining - realDt);
        return true;
    }

    /** ¿Queda parada pendiente? */
    boolean isActive() {
        return remaining > 0;
    }

    /** Segundos reales que quedan de parada. */
    double remaining() {
        return remaining;
    }

    /** Cancela cualquier parada en curso (por ejemplo, al caer todos los jugadores). */
    void clear() {
        remaining = 0;
    }
}
