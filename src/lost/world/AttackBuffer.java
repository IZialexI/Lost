package lost.world;

/**
 * Ataque guardado (<em>input buffer</em>): si el jugador pulsa atacar un poco
 * antes de poder hacerlo (final del golpe anterior, bloqueo, deslizamiento,
 * parada al impacto...), la intención se guarda durante {@link #WINDOW} s y
 * el ataque sale en cuanto el personaje puede atacar.
 */
final class AttackBuffer {

    /** Ventana en la que se recuerda una pulsación adelantada de ataque (s). */
    static final double WINDOW = 0.12;

    private double timer;

    /** Avanza la cuenta atrás. */
    void update(double dt) {
        if (timer > 0) {
            timer = Math.max(0, timer - dt);
        }
    }

    /** Apunta una pulsación de ataque recién hecha. */
    void press() {
        timer = WINDOW;
    }

    /** ¿Hay un ataque guardado todavía dentro de la ventana? */
    boolean isBuffered() {
        return timer > 0;
    }

    /** Consume el ataque guardado si seguía activo. */
    boolean consume() {
        if (timer <= 0) {
            return false;
        }
        timer = 0;
        return true;
    }

    /** Borra cualquier ataque guardado (al empezar otra acción o recibir un golpe). */
    void clear() {
        timer = 0;
    }

    /** Segundos que le quedan a la pulsación guardada (0 si no hay ninguna). */
    double remaining() {
        return timer;
    }
}
