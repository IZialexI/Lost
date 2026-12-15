package juego.world;

/**
 * Las ondas expansivas que salen al caer contra el suelo con un dash hacia
 * abajo. Ninguna quita vida: aturden, empujan y quitan algo de estamina. Si
 * el enemigo ya está roto, no pierde nada más, pero sale despedido más lejos.
 * <p>
 * Los empujes son los de un enemigo del tamaño del tirador; a los más
 * grandes les afectan menos (ver {@link Enemy#knockBack}).
 */
enum Shockwave {
    /** La del dash normal. Tiene tiempo de recarga. */
    NORMAL(300, 0.25, 15, 700, 1100, 300),
    /** La del dash especial: más ancha y más fuerte. Ya cuesta barra de poder. */
    SPECIAL(450, 0.5, 30, 1000, 1500, 400);

    /** Alto de la zona afectada, a ras de suelo: igual para las dos. */
    static final double HEIGHT = 90;

    /** Ancho de la zona afectada, centrada en los pies del jugador. Una plataforma mide 220. */
    final double width;
    final double stun;
    final double staminaLoss;
    final double push;
    final double brokenPush;
    /** Velocidad hacia arriba con la que salen los enemigos empujados. */
    final double lift;

    Shockwave(double width, double stun, double staminaLoss, double push, double brokenPush, double lift) {
        this.width = width;
        this.stun = stun;
        this.staminaLoss = staminaLoss;
        this.push = push;
        this.brokenPush = brokenPush;
        this.lift = lift;
    }
}
