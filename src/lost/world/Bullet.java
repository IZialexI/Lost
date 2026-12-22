package lost.world;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;

import lost.sprite.SegmentTrack.Segment;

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
    /** Radio efectivo contra las cápsulas de cuerpo (.cuerpo): a juego con el trazo de 4 px del proyectil. */
    private static final double BODY_RADIUS = 2;
    private static final double REFLECT_SPEED_MULTIPLIER = 1.5;
    /** Daño a un jugador: como un porrazo del guardia pesado (antes 1). */
    static final double DAMAGE = 3;
    /** Daño al tirador cuando el parry se la devuelve: con 3 lo mataría de una bala. */
    static final double REFLECTED_DAMAGE = 1;

    private static final Color ENEMY_COLOR = new Color(255, 90, 70);
    /** El color del jugador (cian): así se ve de quién es la bala ahora. */
    private static final Color REFLECTED_COLOR = new Color(120, 220, 255);
    private static final Color ENEMY_HALO = new Color(255, 90, 70, 120);
    private static final Color REFLECTED_HALO = new Color(120, 220, 255, 120);
    private static final Color CORE = new Color(255, 255, 255);

    /** Posiciones anteriores que forman la estela, y cada cuánto se apunta una (s). */
    static final int TRAIL = 8;
    private static final double TRAIL_STEP = 1.0 / 90;
    /** Largo del trazo vivo de la bala (px): lo que se ve aun sin estela. */
    private static final double STREAK = 34;

    /** Versiones del color con la opacidad bajando por la estela, para no crear Color al pintar. */
    private static final Color[] ENEMY_FADE = fades(ENEMY_COLOR);
    private static final Color[] REFLECTED_FADE = fades(REFLECTED_COLOR);
    private static final BasicStroke[] WIDTHS = {
        new BasicStroke(2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND), new BasicStroke(4, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND),
        new BasicStroke(7, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND),
    };

    private double x;
    private double y;
    private double prevX;
    private double prevY;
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
        this.prevX = x;
        this.prevY = y;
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
        prevX = x;
        prevY = y;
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

    /** Segmento barrido en el último paso con radio de impacto contra cuerpos ({@code .cuerpo}). */
    Segment bodySegment() {
        return new Segment(prevX, prevY, x, y, BODY_RADIUS);
    }

    /** Segmento barrido en el último paso con radio de parry (generoso para cortar balas). */
    Segment parrySegment() {
        return new Segment(prevX, prevY, x, y, RADIUS);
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
     * Trazador: un trazo corto y brillante hacia atrás desde la bala, con una estela
     * (las posiciones antiguas, cada vez más tenues y finas) detrás.
     */
    void render(Graphics2D g) {
        Color[] fade = reflected ? REFLECTED_FADE : ENEMY_FADE;
        double speed = Math.hypot(vx, vy);
        double ux = speed == 0 ? 0 : vx / speed;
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
        g.setColor(CORE);
        g.setStroke(WIDTHS[0]);
        g.drawLine((int) (x - ux * STREAK * 0.7), (int) (y - uy * STREAK * 0.7), (int) x, (int) y);
        g.setStroke(new BasicStroke());
    }
}
