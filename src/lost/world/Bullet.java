package lost.world;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;

import lost.sprite.SegmentTrack.Segment;

/**
 * Bala del tirador o del dron. Va en línea recta (no le afecta la gravedad)
 * hasta que choca con algo.
 * <p>
 * Si el jugador le hace parry, sale devuelta hacia quien la disparó y, al
 * darle, le hace el mismo efecto que un parry: aturdido y sin estamina.
 * <p>
 * Se pinta como un <b>trazador pixel art</b> estricto en rejilla 2×2
 * ({@link PixelDraw}): estela discreta de bloques 2×2, cuerpo escalonado de
 * proyectil y cabeza en cruz/rombo nítida sin suavizado ni óvalos vectoriales.
 * La hitbox sigue siendo el cuadrado de siempre ({@link #RADIUS}).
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
    private static final Color ENEMY_OUTER = new Color(195, 36, 38);
    private static final Color REFLECTED_OUTER = new Color(46, 145, 220);
    private static final Color ENEMY_TIP = new Color(255, 212, 130);
    private static final Color REFLECTED_TIP = new Color(205, 248, 255);
    private static final Color CORE = new Color(255, 255, 255);

    /** Posiciones anteriores que forman la estela, y cada cuánto se apunta una (s). */
    static final int TRAIL = 8;
    private static final double TRAIL_STEP = 1.0 / 90;
    /** Largo del trazo vivo de la bala (px): lo que se ve aun sin estela. */
    private static final double STREAK = 36;

    /** Versiones del color con la opacidad bajando por la estela, para no crear Color al pintar. */
    private static final Color[] ENEMY_FADE = fades(ENEMY_COLOR);
    private static final Color[] REFLECTED_FADE = fades(REFLECTED_COLOR);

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
            result[i] = new Color(base.getRed(), base.getGreen(), base.getBlue(), (int) (190 * Math.pow(1 - i / (double) TRAIL, 1.5)));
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
        if (world.interactive().hitBullet(world, this)) {
            alive = false;
            return;
        }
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

    double prevX() {
        return prevX;
    }

    double prevY() {
        return prevY;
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
     * Trazador pixel art en rejilla 2×2: estela de bloques discretos, cuerpo del
     * proyectil escalonado (borde exterior, cuerpo saturado y núcleo blanco) y
     * cabeza en rombo/cruz nítida.
     */
    void render(Graphics2D g) {
        Color[] fade = reflected ? REFLECTED_FADE : ENEMY_FADE;
        double speed = Math.hypot(vx, vy);
        double ux = speed == 0 ? 1 : vx / speed;
        double uy = speed == 0 ? 0 : vy / speed;
        double tailX = x - ux * STREAK;
        double tailY = y - uy * STREAK;

        // Estela discreta en bloques 2×2: de la cola del trazo hacia las posiciones viejas.
        int prevGx = PixelDraw.cell(tailX);
        int prevGy = PixelDraw.cell(tailY);
        for (int k = 0; k < trailCount; k++) {
            int index = (trailHead - 1 - k + TRAIL * 2) % TRAIL;
            double sx = trailX[index];
            double sy = trailY[index];
            if ((sx - tailX) * ux + (sy - tailY) * uy > 0) {
                continue;
            }
            int gx = PixelDraw.cell(sx);
            int gy = PixelDraw.cell(sy);
            g.setColor(fade[Math.min(TRAIL - 1, k)]);
            PixelDraw.lineCells(g, prevGx, prevGy, gx, gy, 1);
            prevGx = gx;
            prevGy = gy;
        }

        // Cuerpo del trazador: contorno exterior grueso (3 píxeles de arte) en el tramo delantero,
        // afilándose a 1 píxel de arte en la cola.
        double midTailX = x - ux * STREAK * 0.68;
        double midTailY = y - uy * STREAK * 0.68;
        g.setColor(reflected ? REFLECTED_OUTER : ENEMY_OUTER);
        PixelDraw.line(g, tailX, tailY, midTailX, midTailY, 1);
        PixelDraw.line(g, midTailX, midTailY, x, y, 3);

        // Banda central de color vivo y núcleo blanco en la parte delantera.
        g.setColor(color());
        PixelDraw.line(g, tailX + ux * 4, tailY + uy * 4, x, y, 1);
        g.setColor(reflected ? REFLECTED_TIP : ENEMY_TIP);
        PixelDraw.line(g, x - ux * STREAK * 0.5, y - uy * STREAK * 0.5, x, y, 1);
        g.setColor(CORE);
        PixelDraw.line(g, x - ux * STREAK * 0.35, y - uy * STREAK * 0.35, x, y, 1);

        // Cabeza del proyectil en rombo/cruz pixel art 2×2 (sin fillOval).
        int hx = PixelDraw.cell(x);
        int hy = PixelDraw.cell(y);
        g.setColor(reflected ? REFLECTED_OUTER : ENEMY_OUTER);
        PixelDraw.cross(g, hx, hy, 2);
        g.setColor(reflected ? REFLECTED_TIP : ENEMY_TIP);
        PixelDraw.cross(g, hx, hy, 1);
        g.setColor(CORE);
        PixelDraw.block(g, hx, hy, 1);
    }
}
