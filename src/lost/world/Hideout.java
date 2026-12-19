package lost.world;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import lost.level.Level;

/**
 * Un escondite del nivel (contenedor, armario o taquilla): sin colisión, con los pies de quien se mete en
 * ({@code x}, {@code feetY}). Cabe un jugador. Mientras hay alguien dentro se pinta su versión «con Eclipse dentro»
 * (ojos o una rendija) y quien juega sabe dónde está; los enemigos no la ven ni la oyen, pero el dibujo es de ellos
 * también, así que el sitio no se oculta: lo que se oculta es ella.
 * <p>
 * El dibujo es {@code res/escenarios/escondite_<tipo>.png} y {@code escondite_<tipo>_dentro.png}, de los que
 * se encarga {@code .sim/escenarios/make.py}.
 */
final class Hideout {

    /** Lo que puede estar de lado de la puerta del escondite para poder entrar (centro de los pies). */
    static final double ENTER_RANGE = 44;
    /** Diferencia de altura admitida entre sus pies y los del escondite. */
    private static final double FEET_TOLERANCE = 10;
    /** Arriba (flanco) tiene que pasar de esto para entrar o salir; el mismo umbral que el ascensor. */
    static final double UP_THRESHOLD = Elevator.UP_THRESHOLD;
    /** Tras entrar o salir no se vuelve a cambiar durante este rato: así un mismo toque no hace las dos cosas. */
    static final double SWITCH_LOCK = 0.3;

    private final Level.Hideout data;
    private final BufferedImage closed;
    private final BufferedImage occupied;
    private Player occupant;

    Hideout(Level.Hideout data) {
        this.data = data;
        this.closed = Scenery.image("escondite_" + data.type().word());
        this.occupied = Scenery.image("escondite_" + data.type().word() + "_dentro");
    }

    double x() {
        return data.x();
    }

    double feetY() {
        return data.feetY();
    }

    Level.HideoutType type() {
        return data.type();
    }

    Player occupant() {
        return occupant;
    }

    boolean isFree() {
        return occupant == null;
    }

    /** ¿Está ese jugador delante, en el suelo y a su altura? */
    boolean isInFront(Player player) {
        return player.onGround && Math.abs(player.centerX() - data.x()) <= ENTER_RANGE
                && Math.abs(player.y + player.height - data.feetY()) <= FEET_TOLERANCE;
    }

    /** Alguien se mete: queda dentro, plantado en el centro. */
    void enter(Player player) {
        occupant = player;
        player.x = data.x() - player.width / 2;
        player.y = data.feetY() - player.height;
    }

    /** Sale quien estaba dentro (si no hay nadie, no hace nada). */
    void leave() {
        occupant = null;
    }

    void render(Graphics2D g) {
        BufferedImage image = occupant == null ? closed : occupied;
        g.drawImage(image, (int) (data.x() - image.getWidth() / 2.0), (int) (data.feetY() - image.getHeight()), null);
    }

    /** ¿Se ve esto en la cámara? Para no pintar lo que está fuera. */
    boolean isNear(double left, double right) {
        double half = closed.getWidth() / 2.0;
        return data.x() + half >= left && data.x() - half <= right;
    }
}
