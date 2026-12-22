package lost.world;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.Random;

/**
 * Efectos visuales del mundo: polvo, sangre, chispas, manchas en el suelo y
 * destellos de disparo. Todo vive en <b>pools de tamaño fijo</b> (arrays
 * paralelos y un cursor circular): en pleno combate no se crea ni un objeto
 * por fotograma, y si se piden más partículas de las que caben, las más
 * viejas se pisan en lugar de crecer sin límite.
 * <p>
 * Las coordenadas son de mundo: la cámara los desplaza al pintar. Solo es
 * dibujo y física de adorno: no influye en la jugabilidad. Se pinta en dos
 * pasadas: {@link #renderGround} (manchas, polvo y sangre, que la luz
 * oscurece como al resto del mundo) y {@link #renderEmissive} (chispas y
 * destellos, que brillan por encima de la oscuridad).
 */
final class Effects {

    /** Partículas simultáneas máximas y manchas de suelo máximas. */
    static final int CAPACITY = 512;
    static final int STAIN_CAPACITY = 96;
    private static final int FLASH_CAPACITY = 24;

    /** Tipos de partícula. */
    static final byte DUST = 1;
    static final byte BLOOD = 2;
    static final byte SPARK = 3;

    private static final double GRAVITY = 1500;
    private static final double STAIN_TIME = 9;
    private static final double STAIN_FADE = 3;
    /** Un destello de boca de arma dura esto (s). */
    private static final double MUZZLE_TIME = 0.09;

    /** Paleta cacheada: no se crea ningún Color al pintar. 0-2 polvo, 3-5 sangre, 6-8 chispa cálida, 9-11 chispa cian. */
    private static final Color[] PALETTE = {
        new Color(150, 140, 135), new Color(120, 112, 118), new Color(175, 165, 160),
        new Color(170, 12, 28), new Color(120, 6, 20), new Color(210, 30, 40),
        new Color(255, 236, 160), new Color(255, 255, 255), new Color(255, 170, 70),
        new Color(130, 235, 255), new Color(230, 250, 255), new Color(70, 190, 255),
    };
    private static final java.awt.BasicStroke STROKE_1 = new java.awt.BasicStroke(1);
    private static final java.awt.BasicStroke STROKE_2 = new java.awt.BasicStroke(2);
    private static final java.awt.BasicStroke STROKE_4 = new java.awt.BasicStroke(4);
    private static final Color STAIN_COLOR = new Color(110, 6, 20);
    /** Un nivel de transparencia por cada paso de 1/16: así se cambia de AlphaComposite pocas veces. */
    private static final AlphaComposite[] ALPHAS = new AlphaComposite[17];

    static {
        for (int i = 0; i < ALPHAS.length; i++) {
            ALPHAS[i] = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, i / 16f);
        }
    }

    // Partículas, en arrays paralelos. Viva = life > 0.
    private final byte[] kind = new byte[CAPACITY];
    private final byte[] color = new byte[CAPACITY];
    private final double[] px = new double[CAPACITY];
    private final double[] py = new double[CAPACITY];
    private final double[] pvx = new double[CAPACITY];
    private final double[] pvy = new double[CAPACITY];
    private final double[] life = new double[CAPACITY];
    private final double[] maxLife = new double[CAPACITY];
    private final double[] size = new double[CAPACITY];
    private int cursor;

    // Manchas de sangre en el suelo.
    private final double[] sx = new double[STAIN_CAPACITY];
    private final double[] sy = new double[STAIN_CAPACITY];
    private final double[] sw = new double[STAIN_CAPACITY];
    private final double[] sLife = new double[STAIN_CAPACITY];
    private int stainCursor;

    // Destellos (de la boca del arma): también emiten luz.
    private final double[] fx = new double[FLASH_CAPACITY];
    private final double[] fy = new double[FLASH_CAPACITY];
    private final double[] fAngle = new double[FLASH_CAPACITY];
    private final double[] fLife = new double[FLASH_CAPACITY];
    private int flashCursor;

    private final Random random = new Random();
    private final Rectangle2D.Double probe = new Rectangle2D.Double(0, 0, 2, 2);

    // Lo que se recuerda de cada jugador (hay dos como mucho) para saber cuándo aterriza o frena.
    private final double[] lastVx = new double[2];
    private final double[] lastVy = new double[2];
    private final boolean[] lastGround = new boolean[2];
    private final double[] slideDust = new double[2];

    // ---------------------------------------------------------------- emisores

    /** Polvo de arrastre: {@code dirX} es hacia dónde sale (−1, 0 o 1; 0 = a los dos lados). */
    void dust(double x, double y, int dirX, int count) {
        for (int i = 0; i < count; i++) {
            int side = dirX != 0 ? dirX : (random.nextBoolean() ? 1 : -1);
            spawn(DUST, x + random.nextGaussian() * 6, y - 2, side * (40 + random.nextDouble() * 110),
                    -(10 + random.nextDouble() * 50), 0.35 + random.nextDouble() * 0.3, 6 + random.nextInt(3) * 2,
                    random.nextInt(3));
        }
    }

    /**
     * Sangre de un golpe que quita vida. Con la opción «Sangre: No» salen chispas
     * en su lugar (las del propio golpe, sin rojo).
     *
     * @param dirX hacia dónde sale despedida (el golpe empuja hacia ahí).
     */
    void blood(double x, double y, int dirX, int count) {
        if (!GameOptions.blood()) {
            sparks(x, y, dirX, Math.max(3, count / 2));
            return;
        }
        for (int i = 0; i < count; i++) {
            double angle = -Math.PI / 2 + (dirX == 0 ? random.nextGaussian() * 1.2 : dirX * (0.9 + random.nextGaussian() * 0.5));
            double speed = 120 + random.nextDouble() * 360;
            spawn(BLOOD, x + random.nextGaussian() * 6, y + random.nextGaussian() * 8, Math.cos(angle) * speed,
                    Math.sin(angle) * speed, 0.8 + random.nextDouble() * 0.5, 4 + random.nextInt(2) * 2, 3 + random.nextInt(3));
        }
    }

    /** Chispas: golpe en guardia, parry, bala contra una pared. */
    void sparks(double x, double y, int dirX, int count) {
        for (int i = 0; i < count; i++) {
            double angle = dirX == 0 ? random.nextDouble() * Math.PI * 2
                    : (dirX > 0 ? 0 : Math.PI) + random.nextGaussian() * 0.9;
            double speed = 160 + random.nextDouble() * 420;
            spawn(SPARK, x, y, Math.cos(angle) * speed, Math.sin(angle) * speed - 40, 0.12 + random.nextDouble() * 0.16,
                    2 + random.nextInt(2) * 2, 6 + random.nextInt(3));
        }
    }

    /** Chispas direccionales en la dirección 2D del golpe, con un pequeño destello en el contacto. */
    void hitSparks(double x, double y, double dirX, double dirY, int count, boolean heavy) {
        double baseAngle = Math.hypot(dirX, dirY) > 1e-6 ? Math.atan2(dirY, dirX) : 0;
        double spread = heavy ? 0.85 : 0.65;
        double minSpeed = heavy ? 240 : 170;
        double maxAdd = heavy ? 480 : 340;
        for (int i = 0; i < count; i++) {
            double angle = baseAngle + random.nextGaussian() * spread;
            double speed = minSpeed + random.nextDouble() * maxAdd;
            spawn(SPARK, x, y, Math.cos(angle) * speed, Math.sin(angle) * speed - 30,
                    (heavy ? 0.16 : 0.11) + random.nextDouble() * 0.14, 2, 6 + random.nextInt(3));
        }
        flash(x, y, baseAngle, heavy ? 0.075 : 0.05);
    }

    /** Chispas de parry o desvío de bala: con {@code cyan} salen en tonos de la espada/bala devuelta. */
    void deflect(double x, double y, double dirX, double dirY, boolean cyan) {
        double baseAngle = Math.hypot(dirX, dirY) > 1e-6 ? Math.atan2(dirY, dirX) : 0;
        int paletteBase = cyan ? 9 : 6;
        for (int i = 0; i < 12; i++) {
            double angle = i < 8 ? baseAngle + random.nextGaussian() * 0.75 : random.nextDouble() * Math.PI * 2;
            double speed = 220 + random.nextDouble() * 460;
            spawn(SPARK, x, y, Math.cos(angle) * speed, Math.sin(angle) * speed - 20,
                    0.14 + random.nextDouble() * 0.15, 2, paletteBase + random.nextInt(3));
        }
        flash(x, y, baseAngle, 0.08);
    }

    /** Chispas de una bala que da en un sólido: rebotan hacia atrás respecto a su trayectoria. */
    void impact(double x, double y, double angle) {
        for (int i = 0; i < 6; i++) {
            double a = angle + Math.PI + random.nextGaussian() * 0.7;
            double speed = 120 + random.nextDouble() * 380;
            spawn(SPARK, x, y, Math.cos(a) * speed, Math.sin(a) * speed, 0.1 + random.nextDouble() * 0.15, 2, 6 + random.nextInt(3));
        }
        flash(x, y, angle + Math.PI, 0.05);
    }

    /**
     * Una explosión: bola de chispas en todas direcciones, humo que sube y destellos que salen en abanico. Todo con las
     * partículas de siempre (polvo, chispas y destellos); el aro y la luz los pone {@link World}.
     */
    void explosion(double x, double y) {
        sparks(x, y, 0, 26);
        for (int i = 0; i < 10; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double speed = 60 + random.nextDouble() * 220;
            spawn(DUST, x, y, Math.cos(angle) * speed, Math.sin(angle) * speed - 80, 0.5 + random.nextDouble() * 0.5,
                    8 + random.nextInt(3) * 2, random.nextInt(3));
        }
        for (int i = 0; i < 6; i++) {
            flash(x, y, i * Math.PI / 3 + random.nextDouble(), 0.16);
        }
    }

    /** Destello en la boca del arma, apuntando hacia donde sale la bala. */
    void muzzle(double x, double y, double angle) {
        flash(x, y, angle, MUZZLE_TIME);
        for (int i = 0; i < 4; i++) {
            double a = angle + random.nextGaussian() * 0.35;
            double speed = 200 + random.nextDouble() * 300;
            spawn(SPARK, x, y, Math.cos(a) * speed, Math.sin(a) * speed, 0.08 + random.nextDouble() * 0.08, 2, 8);
        }
    }

    private void flash(double x, double y, double angle, double time) {
        int i = flashCursor++ % FLASH_CAPACITY;
        fx[i] = x;
        fy[i] = y;
        fAngle[i] = angle;
        fLife[i] = time;
    }

    private void spawn(byte type, double x, double y, double vx, double vy, double time, double dotSize, int paletteIndex) {
        int i = cursor++ % CAPACITY; // Pisa la más vieja si el pool está lleno.
        kind[i] = type;
        color[i] = (byte) paletteIndex;
        px[i] = x;
        py[i] = y;
        pvx[i] = vx;
        pvy[i] = vy;
        life[i] = time;
        maxLife[i] = time;
        size[i] = dotSize;
    }

    private void stain(double x, double y, double width) {
        int i = stainCursor++ % STAIN_CAPACITY;
        sx[i] = x;
        sy[i] = y;
        sw[i] = width;
        sLife[i] = STAIN_TIME;
    }

    // ------------------------------------------------------------- movimiento

    /**
     * El polvo que levanta un jugador: al deslizarse, al aterrizar con fuerza y
     * al frenar corriendo. Se deduce de su estado, sin tocar la clase Player.
     */
    void watch(int index, Player player, double dt) {
        if (index >= lastVx.length) {
            return;
        }
        double feetY = player.y + player.height;
        boolean ground = player.onGround;
        if (player.isSliding() && ground) {
            slideDust[index] -= dt;
            if (slideDust[index] <= 0) {
                slideDust[index] = 0.045;
                dust(player.centerX() - player.facing * 26, feetY, -player.facing, 2);
            }
        }
        if (ground && !lastGround[index] && lastVy[index] > 620) {
            dust(player.centerX(), feetY, 0, 5 + (int) Math.min(8, (lastVy[index] - 620) / 120));
        }
        boolean braking = ground && lastGround[index] && Math.abs(lastVx[index]) > 380
                && Math.abs(player.vx) < Math.abs(lastVx[index]) - 90 && !player.isSliding();
        if (braking) {
            dust(player.centerX(), feetY, (int) -Math.signum(lastVx[index]), 3);
        }
        lastVx[index] = player.vx;
        lastVy[index] = player.vy;
        lastGround[index] = ground;
    }

    /** Avanza todo: las gotas caen y, al tocar un suelo, dejan mancha. */
    void update(World world, double dt) {
        for (int i = 0; i < CAPACITY; i++) {
            if (life[i] <= 0) {
                continue;
            }
            life[i] -= dt;
            byte type = kind[i];
            if (type == DUST) {
                double drag = Math.max(0, 1 - 4 * dt);
                pvx[i] *= drag;
                pvy[i] = pvy[i] * drag - 30 * dt; // Sube despacio.
                size[i] += 14 * dt;
            } else if (type == BLOOD) {
                pvy[i] += GRAVITY * dt;
                pvx[i] *= Math.max(0, 1 - 1.2 * dt);
            } else {
                pvy[i] += GRAVITY * 0.4 * dt;
            }
            double nx = px[i] + pvx[i] * dt;
            double ny = py[i] + pvy[i] * dt;
            if (type == BLOOD) {
                Rectangle2D.Double hit = solidAt(world, nx, ny);
                if (hit != null) {
                    if (pvy[i] > 0 && py[i] <= hit.y + 4) {
                        stain(nx, hit.y, 6 + size[i] * 2 + random.nextInt(3) * 2);
                    }
                    life[i] = 0;
                    continue;
                }
            }
            px[i] = nx;
            py[i] = ny;
        }
        for (int i = 0; i < STAIN_CAPACITY; i++) {
            sLife[i] -= dt;
        }
        for (int i = 0; i < FLASH_CAPACITY; i++) {
            fLife[i] -= dt;
        }
    }

    private Rectangle2D.Double solidAt(World world, double x, double y) {
        probe.x = x - 1;
        probe.y = y - 1;
        for (Rectangle2D.Double solid : world.getSolids()) {
            if (solid.intersects(probe) && world.isVisibleSolid(solid)) {
                return solid;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ pintado

    /** Manchas, polvo y sangre: parte del mundo, detrás de los personajes. */
    void renderGround(Graphics2D g, Rectangle2D.Double view) {
        java.awt.Composite saved = g.getComposite();
        int bucket = -1;
        g.setColor(STAIN_COLOR);
        for (int i = 0; i < STAIN_CAPACITY; i++) {
            if (sLife[i] <= 0 || sx[i] < view.x - 40 || sx[i] > view.getMaxX() + 40 || sy[i] < view.y - 40 || sy[i] > view.getMaxY() + 40) {
                continue;
            }
            int b = (int) Math.min(12, Math.ceil(sLife[i] / STAIN_FADE * 12));
            if (b != bucket) {
                g.setComposite(ALPHAS[b]);
                bucket = b;
            }
            int w = ((int) sw[i]) & ~1;
            g.fillRect(((int) sx[i] - w / 2) & ~1, ((int) sy[i] - 2) & ~1, w, 2);
            g.fillRect(((int) sx[i] - w / 2 + 2) & ~1, ((int) sy[i] - 4) & ~1, Math.max(2, w - 4), 2);
        }
        bucket = -1;
        for (int i = 0; i < CAPACITY; i++) {
            if (life[i] <= 0 || (kind[i] != DUST && kind[i] != BLOOD) || !inView(i, view)) {
                continue;
            }
            double t = life[i] / maxLife[i];
            int b = kind[i] == DUST ? (int) Math.ceil(t * 6) : 16; // El polvo se desvanece; la sangre, no.
            if (b != bucket) {
                g.setComposite(ALPHAS[b]);
                bucket = b;
            }
            g.setColor(PALETTE[color[i]]);
            int s = ((int) size[i]) & ~1;
            g.fillRect(((int) px[i] - s / 2) & ~1, ((int) py[i] - s / 2) & ~1, s, s);
        }
        g.setComposite(saved);
    }

    /** Chispas y destellos: brillan por encima de la oscuridad. */
    void renderEmissive(Graphics2D g, Rectangle2D.Double view) {
        g.setStroke(STROKE_2);
        for (int i = 0; i < CAPACITY; i++) {
            if (life[i] <= 0 || kind[i] != SPARK || !inView(i, view)) {
                continue;
            }
            g.setColor(PALETTE[color[i]]);
            double k = 0.035; // Un trazo corto en la dirección del movimiento.
            g.drawLine((int) px[i], (int) py[i], (int) (px[i] - pvx[i] * k), (int) (py[i] - pvy[i] * k));
        }
        g.setStroke(STROKE_4);
        for (int i = 0; i < FLASH_CAPACITY; i++) {
            if (fLife[i] <= 0) {
                continue;
            }
            double t = Math.min(1, fLife[i] / MUZZLE_TIME);
            double len = 10 + 26 * t;
            double cos = Math.cos(fAngle[i]);
            double sin = Math.sin(fAngle[i]);
            g.setColor(PALETTE[8]);
            g.drawLine((int) fx[i], (int) fy[i], (int) (fx[i] + cos * len), (int) (fy[i] + sin * len));
            g.setStroke(STROKE_2);
            g.setColor(PALETTE[7]);
            g.drawLine((int) fx[i], (int) fy[i], (int) (fx[i] + cos * len * 0.7), (int) (fy[i] + sin * len * 0.7));
            g.setStroke(STROKE_4);
        }
        g.setStroke(STROKE_1);
    }

    private boolean inView(int i, Rectangle2D.Double view) {
        return px[i] >= view.x - 20 && px[i] <= view.getMaxX() + 20 && py[i] >= view.y - 20 && py[i] <= view.getMaxY() + 20;
    }

    /** Da luz a los destellos y a las chispas más grandes. */
    void emitLights(Lighting lighting) {
        for (int i = 0; i < FLASH_CAPACITY; i++) {
            if (fLife[i] > 0) {
                lighting.addLight(fx[i], fy[i], 150, 0xFFC878, Math.min(1, fLife[i] / MUZZLE_TIME));
            }
        }
    }

    // ------------------------------------------------------------------ estado (para pruebas)

    /** Partículas vivas de un tipo. */
    int count(byte type) {
        int n = 0;
        for (int i = 0; i < CAPACITY; i++) {
            if (life[i] > 0 && kind[i] == type) {
                n++;
            }
        }
        return n;
    }

    /** Destellos de boca de arma vivos. */
    int flashes() {
        int n = 0;
        for (int i = 0; i < FLASH_CAPACITY; i++) {
            if (fLife[i] > 0) {
                n++;
            }
        }
        return n;
    }

    int stains() {
        int n = 0;
        for (int i = 0; i < STAIN_CAPACITY; i++) {
            if (sLife[i] > 0) {
                n++;
            }
        }
        return n;
    }

    /** Vacía todo (al reiniciar una pantalla no deben quedar manchas). */
    void clear() {
        java.util.Arrays.fill(life, 0);
        java.util.Arrays.fill(sLife, 0);
        java.util.Arrays.fill(fLife, 0);
    }
}
