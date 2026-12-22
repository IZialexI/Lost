package lost.input;

/**
 * Vibración de los mandos: el mundo pide pulsos cortos por tipo de evento
 * ({@link Pulse}) sin saber si hay mandos conectados ni cómo habla SDL3 con
 * ellos. Las pruebas pasan una implementación falsa que solo apunta lo pedido.
 */
public interface Rumble {

    /** No vibra nada: útil sin mandos o en pruebas que no la necesitan. */
    Rumble NONE = (playerIndex, pulse) -> { };

    /**
     * Pulsos táctiles del juego: cada uno combina el motor grave (peso) y el
     * agudo (chasquido) durante unos milisegundos, siempre cortos para no cansar.
     */
    enum Pulse {
        /** Golpe normal dado a un enemigo: chasquido breve. */
        HIT(0.25, 0.45, 55),
        /** Golpe fuerte (3.º del combo, onda expansiva, enemigo estrellado): más cuerpo. */
        HEAVY_HIT(0.55, 0.55, 95),
        /** Parry contra arma o bala: golpe seco y metálico en el motor agudo. */
        PARRY(0.20, 0.85, 75),
        /** Muerte de un enemigo: seco y profundo. */
        KILL(0.75, 0.65, 120),
        /** Golpe recibido por el jugador: sacudida fuerte en graves. */
        PLAYER_HIT(0.90, 0.50, 150),
        /** Disparo cerca del jugador: toque corto y sutil. */
        NEARBY_SHOT(0.15, 0.25, 40);

        /** Motor de baja frecuencia (peso), de 0 a 1. */
        public final double low;
        /** Motor de alta frecuencia (chasquido), de 0 a 1. */
        public final double high;
        /** Duración del pulso en milisegundos. */
        public final int durationMs;

        Pulse(double low, double high, int durationMs) {
            this.low = low;
            this.high = high;
            this.durationMs = durationMs;
        }
    }

    /**
     * Lanza un pulso al mando del jugador {@code playerIndex} (0 = jugador 1,
     * 1 = jugador 2; -1 = todos los mandos conectados).
     */
    void play(int playerIndex, Pulse pulse);

    /** Detiene cualquier vibración en curso (al pausar o desactivar la opción). */
    default void stopAll() {
    }
}
