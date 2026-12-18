package juego.world;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;

/**
 * Bala del tirador. Va en línea recta (no le afecta la gravedad) hasta que
 * choca con algo.
 * <p>
 * Si el jugador le hace parry, sale devuelta hacia quien la disparó y, al
 * darle, le hace el mismo efecto que un parry: aturdido y sin estamina.
 */
final class Bullet {

    private static final double RADIUS = 6;
    private static final double REFLECT_SPEED_MULTIPLIER = 1.5;
    /** Daño a un jugador: como un porrazo del guardia pesado (antes 1). */
    static final double DAMAGE = 3;
    /** Daño al tirador cuando el parry se la devuelve: con 3 lo mataría de una bala. */
    static final double REFLECTED_DAMAGE = 1;

    private static final Color ENEMY_COLOR = new Color(255, 90, 70);
    private static final Color REFLECTED_COLOR = new Color(120, 220, 255);

    private double x;
    private double y;
    private double vx;
    private double vy;
    private final Enemy shooter;
    private boolean reflected;
    private boolean alive = true;

    Bullet(double x, double y, double vx, double vy, Enemy shooter) {
        this.x = x;
        this.y = y;
        this.vx = vx;
        this.vy = vy;
        this.shooter = shooter;
    }

    void update(World world, double dt) {
        x += vx * dt;
        y += vy * dt;
        if (world.collidesWithSolid(bounds()) || !world.isOnScreen(bounds())) {
            alive = false;
        }
    }

    /** Devuelta por un parry: va hacia quien la disparó, más rápida. */
    void reflect() {
        reflected = true;
        double speed = Math.hypot(vx, vy) * REFLECT_SPEED_MULTIPLIER;
        double dx = shooter.centerX() - x;
        double dy = shooter.centerY() - y;
        double length = Math.hypot(dx, dy);
        if (!shooter.isAlive() || length == 0) {
            // Sin a quién volver: simplemente da media vuelta.
            vx = -vx * REFLECT_SPEED_MULTIPLIER;
            vy = -vy * REFLECT_SPEED_MULTIPLIER;
            return;
        }
        vx = dx / length * speed;
        vy = dy / length * speed;
    }

    void destroy() {
        alive = false;
    }

    Rectangle2D.Double bounds() {
        return new Rectangle2D.Double(x - RADIUS, y - RADIUS, RADIUS * 2, RADIUS * 2);
    }

    double getX() {
        return x;
    }

    Enemy getShooter() {
        return shooter;
    }

    /** ¿La ha devuelto el jugador? Entonces daña a los enemigos y no a él. */
    boolean isReflected() {
        return reflected;
    }

    /** Daño contra los jugadores, con el buff coop de quien la disparó. */
    double getDamage() {
        return shooter.scaledDamage(DAMAGE);
    }

    boolean isAlive() {
        return alive;
    }

    void render(Graphics2D g) {
        g.setColor(reflected ? REFLECTED_COLOR : ENEMY_COLOR);
        g.fillOval((int) (x - RADIUS), (int) (y - RADIUS), (int) (RADIUS * 2), (int) (RADIUS * 2));
    }
}
