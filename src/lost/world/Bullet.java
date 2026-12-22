package lost.world;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;

/**
 * Bala del tirador. Va en línea recta (no le afecta la gravedad) hasta que
 * choca con algo.
 * <p>
 * Si el jugador le hace parry, sale devuelta hacia quien la disparó y, al
 * darle, le hace el mismo efecto que un parry: aturdido y sin estamina.
 * <p>
 * Se pinta como un <b>trazador</b>: una línea fina y brillante orientada según
 * su velocidad, con una estela de sus últimas posiciones que se desvanece. La
 * hitbox sigue siendo el cuadrado de siempre ({@link #RADIUS}): el dibujo no
 * cambia lo que alcanza.
 */
final class Bullet {

    private static final double RADIUS = 6;
    private static final double REFLECT_SPEED_MULTIPLIER = 1.5;
    /** Daño a un jugador: como un porrazo del guardia pesado (antes 1). */
    static final double DAMAGE = 3;
    /** Daño al tirador cuando el parry se la devuelve: con 3 lo mataría de una bala. */
    static final double REFLECTED_DAMAGE = 1;

    private static final Color ENEMY_COLOR = new Color(255, 90, 70);
    /** El color del jugador (cian): así se ve de quién es la bala ahora. */
    private static final Color REFLECTED_COLOR = new Color(120, 220, 255);
    private static final Color ENEMY_HALO = new Color(255, 90, 70, 115);
    private static final Color ENEMY_TIP = new Color(255, 210, 140);
    private static final Color REFLECTED_HALO = new Color(120, 220, 255, 125);
    private static final Color REFLECTED_TIP = new Color(210, 248, 255);
    private static final Color CORE = new Color(255, 255, 255);

    /** Posiciones anteriores que forman la estela, y cada cuánto se apunta una (s). */
    static final int TRAIL = 8;
    private static final double TRAIL_STEP = 1.0 / 90;
    /** Largo del trazo vivo de la bala (px): lo que se ve aun sin estela. */
    private static final double STREAK = 36;

    /** Versiones del color con la opacidad bajando por la estela, para no crear Color al pintar. */
    private static final Color[] ENEMY_FADE = fades(ENEMY_COLOR);
    private static final Color[] REFLECTED_FADE = fades(REFLECTED_COLOR);
    private static final BasicStroke DEFAULT_STROKE = new BasicStroke();
    private static final BasicStroke[] WIDTHS = {
        new BasicStroke(2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND),
        new BasicStroke(4, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND),
        new BasicStroke(8, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND),
    };

    private double x;
    private double y;
    private double vx;
    private double vy;
    private final Enemy shooter;
    /** Daño a un jugador sin contar el buff coop: el del guardia ligero y el del dron no es el mismo. */
    private final double damage;
    private boolean reflected;
    private boolean alive = true;
    /** Estela: las últimas posiciones, la más reciente en {@code trailHead - 1}. */
    private final double[] trailX = new double[TRAIL];
    private final double[] trailY = new double[TRAIL];
    private int trailCount;
    private int trailHead;
    private double trailClock;

    Bullet(double x, double y, double vx, double vy, Enemy shooter) {
        this(x, y, vx, vy, shooter, DAMAGE);
    }

    Bullet(double x, double y, double vx, double vy, Enemy shooter, double damage) {
        this.damage = damage;
        this.x = x;
        this.y = y;
        this.vx = vx;
        this.vy = vy;
        this.shooter = shooter;
    }

    private static Color[] fades(Color base) {
        Color[] result = new Color[TRAIL];
        for (int i = 0; i < TRAIL; i++) {
            result[i] = new Color(base.getRed(), base.getGreen(), base.getBlue(), (int) (200 * Math.pow(1 - i / (double) TRAIL, 1.6)));
        }
        return result;
    }

    void update(World world, double dt) {
        trailClock += dt;
        while (trailClock >= TRAIL_STEP) {
            trailClock -= TRAIL_STEP;
            trailX[trailHead] = x;
            trailY[trailHead] = y;
            trailHead = (trailHead + 1) % TRAIL;
            trailCount = Math.min(TRAIL, trailCount + 1);
        }
        x += vx * dt;
        y += vy * dt;
        if (world.collidesWithSolid(bounds())) {
            alive = false;
            world.effects().impact(x, y, angle());
        } else if (!world.isOnScreen(bounds())) {
            alive = false;
        }
    }

    /** Hacia dónde va, en radianes (0 = derecha, π/2 = abajo). */
    double angle() {
        return Math.atan2(vy, vx);
    }

    /** El color con que se pinta: rojo si es del enemigo, el del jugador si la devolvió un parry. */
    Color color() {
        return reflected ? REFLECTED_COLOR : ENEMY_COLOR;
    }

    /** Cuántas posiciones tiene la estela ahora (hasta {@link #TRAIL}). */
    int trailLength() {
        return trailCount;
    }

    /** Su rgb sin transparencia, para que la luz que da sea del mismo color. */
    int rgb() {
        return color().getRGB() & 0xFFFFFF;
    }

    double getY() {
        return y;
    }

    double speedX() {
        return vx;
    }

    double speedY() {
        return vy;
    }

    /** Devuelta por un parry: va hacia quien la disparó, más rápida. */
    void reflect() {
        reflected = true;
        double speed = Math.hypot(vx, vy) * REFLECT_SPEED_MULTIPLIER;
        double dx = shooter.centerX() - x;
        double dy = shooter.centerY() - y;
        // Apunta a donde estará, no a donde está: el dron se mueve y la bala devuelta tiene que darle siempre.
        for (int i = 0; i < 2; i++) {
            double flight = Math.hypot(dx, dy) / speed;
            dx = shooter.centerX() + shooter.vx * flight - x;
            dy = shooter.centerY() + shooter.vy * flight - y;
        }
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
        return shooter.scaledDamage(damage);
    }

    boolean isAlive() {
        return alive;
    }

    /**
     * Trazador con cuerpo: estela que se afina y se apaga detrás, trazo vivo con
     * halo y una punta luminosa en cabeza que da sensación de proyectil con masa.
     */
    void render(Graphics2D g) {
        Color[] fade = reflected ? REFLECTED_FADE : ENEMY_FADE;
        double speed = Math.hypot(vx, vy);
        double ux = speed == 0 ? 1 : vx / speed;
        double uy = speed == 0 ? 0 : vy / speed;
        double tailX = x - ux * STREAK;
        double tailY = y - uy * STREAK;
        // La estela: de la cola del trazo hacia las posiciones viejas.
        double prevX = tailX;
        double prevY = tailY;
        for (int k = 0; k < trailCount; k++) {
            int index = (trailHead - 1 - k + TRAIL * 2) % TRAIL;
            double sx = trailX[index];
            double sy = trailY[index];
            // Lo que ya queda dentro del trazo vivo no hace falta pintarlo.
            if ((sx - tailX) * ux + (sy - tailY) * uy > 0) {
                continue;
            }
            g.setColor(fade[Math.min(TRAIL - 1, k)]);
            g.setStroke(WIDTHS[k < 3 ? 1 : 0]);
            g.drawLine((int) prevX, (int) prevY, (int) sx, (int) sy);
            prevX = sx;
            prevY = sy;
        }
        Color base = color();
        g.setColor(reflected ? REFLECTED_HALO : ENEMY_HALO);
        g.setStroke(WIDTHS[2]);
        g.drawLine((int) tailX, (int) tailY, (int) x, (int) y);
        g.setColor(base);
        g.setStroke(WIDTHS[1]);
        g.drawLine((int) tailX, (int) tailY, (int) x, (int) y);
        // Cuerpo delantero más caliente y núcleo blanco afilado hasta la punta.
        g.setColor(reflected ? REFLECTED_TIP : ENEMY_TIP);
        g.setStroke(WIDTHS[1]);
        g.drawLine((int) (x - ux * STREAK * 0.45), (int) (y - uy * STREAK * 0.45), (int) (x + ux * 2), (int) (y + uy * 2));
        g.setColor(CORE);
        g.setStroke(WIDTHS[0]);
        g.drawLine((int) (x - ux * STREAK * 0.65), (int) (y - uy * STREAK * 0.65), (int) (x + ux * 3), (int) (y + uy * 3));
        // Cabeza del proyectil: un núcleo brillante de 6×6 sobre la punta.
        int hx = (int) Math.round(x);
        int hy = (int) Math.round(y);
        g.setColor(reflected ? REFLECTED_HALO : ENEMY_HALO);
        g.fillOval(hx - 5, hy - 5, 10, 10);
        g.setColor(CORE);
        g.fillOval(hx - 2, hy - 2, 5, 5);
        g.setStroke(DEFAULT_STROKE);
    }
}
