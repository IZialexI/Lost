package lost.world;

import java.awt.geom.Rectangle2D;

import lost.audio.SoundPlayer;

/**
 * Algo del mundo con cuerpo: una caja que se mueve con velocidad y choca con
 * el escenario. El jugador y los enemigos heredan de aquí.
 * <p>
 * Unidades: píxeles y segundos. La Y crece hacia abajo, como en pantalla.
 */
abstract class Entity {

    /**
     * Lo fuerte que le han dado en este paso. {@link World} lo recoge para
     * hacer temblar la pantalla: así cualquier forma de herir (golpe, bala,
     * rebote, estrellarse...) tiembla sin que cada una tenga que acordarse.
     */
    enum Impact { NONE, LIGHT, HEAVY, FATAL }

    // Esquina superior izquierda y tamaño de la caja.
    protected double x;
    protected double y;
    protected double width;
    protected double height;

    protected double vx;
    protected double vy;
    protected boolean onGround;

    /** Hacia dónde mira: 1 a la derecha, -1 a la izquierda. */
    protected int facing = 1;

    /** Por donde suena lo que hace o le pasa. */
    protected final SoundPlayer sounds;

    /** El golpe más fuerte recibido desde que {@link World} lo recogió por última vez. */
    private Impact impact = Impact.NONE;
    /** Reacción visual al golpe (destello y retroceso en su dirección); no afecta a la física. */
    final HitReaction hitReaction = new HitReaction();
    /** Dirección 2D del último impacto recibido (vector no necesariamente unitario). */
    private double hitDirX = 1;
    private double hitDirY;
    /** Jugador (0 o 1) que dio el último golpe; -1 si no vino de un jugador concreto. */
    private int lastAttacker = -1;

    /** Crea la entidad con los pies en {@code feetY}, que es lo cómodo al colocarla. */
    protected Entity(double x, double feetY, double width, double height, SoundPlayer sounds) {
        this.x = x;
        this.y = feetY - height;
        this.width = width;
        this.height = height;
        this.sounds = sounds;
    }

    Rectangle2D.Double bounds() {
        return new Rectangle2D.Double(x, y, width, height);
    }

    double centerX() {
        return x + width / 2;
    }

    double centerY() {
        return y + height / 2;
    }

    /** Distancia entre los centros de las dos entidades. */
    double distanceTo(Entity other) {
        return Math.hypot(other.centerX() - centerX(), other.centerY() - centerY());
    }

    protected void applyGravity(double dt) {
        vy = Math.min(vy + World.GRAVITY * dt, World.MAX_FALL_SPEED);
    }

    /**
     * Avanza según la velocidad y resuelve los choques con el escenario.
     * <p>
     * Se mueve primero en X y luego en Y, cada eje por separado: así se sabe
     * en qué dirección se ha chocado y se puede, por ejemplo, deslizar pegado
     * a una pared mientras se cae.
     *
     * @return si ha chocado con algo en cualquiera de los dos ejes.
     */
    protected boolean move(World world, double dt) {
        boolean collided = false;

        x += vx * dt;
        for (Rectangle2D.Double solid : world.getSolids()) {
            if (vx != 0 && !ignores(solid) && solid.intersects(x, y, width, height)) {
                x = vx > 0 ? solid.x - width : solid.x + solid.width;
                vx = 0;
                collided = true;
            }
        }

        onGround = false;
        y += vy * dt;
        for (Rectangle2D.Double solid : world.getSolids()) {
            if (vy != 0 && !ignores(solid) && solid.intersects(x, y, width, height)) {
                if (vy > 0) {
                    y = solid.y - height;
                    onGround = true;
                } else {
                    y = solid.y + solid.height; // Cabezazo contra un techo.
                }
                vy = 0;
                collided = true;
            }
        }
        if (vy == 0) {
            // Sin movimiento vertical (quieto, o flotando en un dash o una
            // carga): se sondra 1 px bajo los pies para que onGround no
            // dependa de que la gravedad lo haya empujado contra el suelo.
            for (Rectangle2D.Double solid : world.getSolids()) {
                if (!ignores(solid) && solid.intersects(x, y + height, width, 1)) {
                    onGround = true;
                    break;
                }
            }
        }
        return collided;
    }

    /** ¿Atraviesa ahora este sólido? (Eclipse dejándose caer por una rejilla). */
    protected boolean ignores(Rectangle2D.Double solid) {
        return false;
    }

    /**
     * ¿Hay una pared pegada al cuerpo por ese lado? Se sondea 1 px al lado,
     * como el suelo en {@link #move}. Solo cuentan los sólidos altos
     * ({@link World#WALL_MIN_HEIGHT}): una plataforma no es pared.
     *
     * @param side 1 para la derecha, -1 para la izquierda.
     */
    protected boolean touchesWall(World world, int side) {
        double probeX = side > 0 ? x + width : x - 1;
        for (Rectangle2D.Double solid : world.getSolids()) {
            if (solid.height >= World.WALL_MIN_HEIGHT && solid.intersects(probeX, y, 1, height)) {
                return true;
            }
        }
        return false;
    }

    /** Apunta que le han dado; si en el mismo paso le dan varias veces, cuenta el más fuerte. */
    protected void struck(Impact strength) {
        if (strength.compareTo(impact) > 0) {
            impact = strength;
        }
    }

    /** El golpe apuntado con {@link #struck}; {@link World} lo recoge una sola vez. */
    Impact consumeImpact() {
        Impact taken = impact;
        impact = Impact.NONE;
        return taken;
    }

    /** Apunta la dirección 2D del último golpe recibido para chispas y retroceso visual. */
    void setHitDirection(double dirX, double dirY) {
        hitDirX = dirX;
        hitDirY = dirY;
    }

    double hitDirX() {
        return hitDirX;
    }

    double hitDirY() {
        return hitDirY;
    }

    void setLastAttacker(int playerIndex) {
        lastAttacker = playerIndex;
    }

    int lastAttacker() {
        return lastAttacker;
    }

    /** Acerca {@code value} a {@code target} como mucho {@code step}, sin pasarse. */
    protected static double approach(double value, double target, double step) {
        return value < target ? Math.min(value + step, target) : Math.max(value - step, target);
    }
}
