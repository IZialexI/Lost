package lost.world;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.Arrays;
import java.util.Random;

/**
 * Efectos visuales del mundo: polvo, sangre, chispas, casquillos del guardia
 * ligero, manchas en el suelo, marcas de bala en paredes y destellos de arma
 * e impacto. Todo vive en <b>pools de tamaño fijo</b> (arrays paralelos y
 * cursor circular): en pleno combate no se crea ni un objeto por fotograma, y
 * si se piden más elementos de los que caben, los más viejos se pisan en lugar
 * de crecer sin límite.
 * <p>
 * Todo se dibuja en <b>pixel art 2×2 estricto</b> ({@link PixelDraw}): bloques
 * discretos alineados a {@code Sprite.SCALE}, sin trazos vectoriales suavizados
 * ni óvalos. Se pinta en dos pasadas: {@link #renderGround} (manchas, marcas de
 * bala, casquillos, polvo y sangre, que la luz oscurece) y {@link #renderEmissive}
 * (chispas, brasas de impacto y destellos, que brillan sobre la oscuridad).
 */
final class Effects {

    /** Topes de cada pool: nunca crecen ni reservan memoria durante la partida. */
    static final int CAPACITY = 512;
    static final int STAIN_CAPACITY = 96;
    static final int MARK_CAPACITY = 48;
    static final int CASING_CAPACITY = 48;
    private static final int FLASH_CAPACITY = 24;

    /** Tipos de partícula. */
    static final byte DUST = 1;
    static final byte BLOOD = 2;
    static final byte SPARK = 3;

    /** Estilos de destello: boca de arma (ligero/dron), impacto cálido o desvío cian. */
    private static final byte FLASH_MUZZLE_GUNNER = 0;
    private static final byte FLASH_MUZZLE_DRONE = 1;
    private static final byte FLASH_IMPACT = 2;
    private static final byte FLASH_DEFLECT = 3;

    private static final double GRAVITY = 1500;
    private static final double STAIN_TIME = 9;
    private static final double STAIN_FADE = 3;
    private static final double MARK_TIME = 10;
    private static final double MARK_FADE = 3;
    /** Tiempo durante el que el agujero de bala en la pared conserva una brasa encendida (s). */
    private static final double MARK_EMBER_TIME = 0.35;
    private static final double CASING_TIME = 4.5;
    private static final double CASING_FADE = 1.0;
    /** Un destello de boca de arma dura esto (s). */
    private static final double MUZZLE_TIME = 0.09;
    /** Velocidad mínima de caída para levantar polvo al aterrizar (px/s). */
    private static final double LAND_DUST_SPEED = 450;

    /** Paleta cacheada: no se crea ningún Color al pintar. 0-2 polvo, 3-5 sangre, 6-8 chispa cálida, 9-11 chispa cian. */
    private static final Color[] PALETTE = {
        new Color(150, 140, 135), new Color(120, 112, 118), new Color(175, 165, 160),
        new Color(170, 12, 28), new Color(120, 6, 20), new Color(210, 30, 40),
        new Color(255, 236, 160), new Color(255, 255, 255), new Color(255, 170, 70),
        new Color(130, 235, 255), new Color(230, 250, 255), new Color(70, 190, 255),
    };
    private static final Color STAIN_COLOR = new Color(110, 6, 20);
    private static final Color MARK_RING = new Color(28, 24, 30);
    private static final Color MARK_CORE = new Color(8, 6, 10);
    private static final Color MARK_EMBER = new Color(255, 155, 65);
    private static final Color CASING_BRASS = new Color(228, 184, 72);
    private static final Color CASING_GLINT = new Color(255, 242, 185);
    private static final Color DRONE_FLASH = new Color(255, 80, 60);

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

    // Marcas / agujeros de bala en sólidos (paredes, plataformas).
    private final double[] mx = new double[MARK_CAPACITY];
    private final double[] my = new double[MARK_CAPACITY];
    private final double[] mLife = new double[MARK_CAPACITY];
    private int markCursor;

    // Casquillos expulsados por el guardia ligero.
    private final double[] cx = new double[CASING_CAPACITY];
    private final double[] cy = new double[CASING_CAPACITY];
    private final double[] cvx = new double[CASING_CAPACITY];
    private final double[] cvy = new double[CASING_CAPACITY];
    private final double[] cLife = new double[CASING_CAPACITY];
    private final double[] cAngle = new double[CASING_CAPACITY];
    private final double[] cSpin = new double[CASING_CAPACITY];
    private int casingCursor;

    // Destellos (boca de arma, impactos y desvíos): también emiten luz.
    private final double[] fx = new double[FLASH_CAPACITY];
    private final double[] fy = new double[FLASH_CAPACITY];
    private final double[] fAngle = new double[FLASH_CAPACITY];
    private final double[] fLife = new double[FLASH_CAPACITY];
    private final double[] fMax = new double[FLASH_CAPACITY];
    private final byte[] fStyle = new byte[FLASH_CAPACITY];
    private int flashCursor;

    private final Random random = new Random();
    private final Rectangle2D.Double probe = new Rectangle2D.Double(0, 0, 2, 2);

    // Lo que se recuerda de cada jugador (hay dos como mucho) para saber cuándo aterriza, dasha o frena.
    private final double[] lastVx = new double[2];
    private final double[] lastVy = new double[2];
    private final boolean[] lastGround = new boolean[2];
    private final boolean[] lastDash = new boolean[2];
    private final double[] slideDust = new double[2];
    private final double[] dashDust = new double[2];
    private final double[] brakeDust = new double[2];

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
        flash(x, y, baseAngle, heavy ? 0.075 : 0.05, FLASH_IMPACT);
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
        flash(x, y, baseAngle, 0.08, cyan ? FLASH_DEFLECT : FLASH_IMPACT);
    }

    /**
     * Bala que da en un sólido (pared, plataforma, suelo): deja marca/agujero
     * que se desvanece, suelta polvo de impacto y chispas que rebotan hacia atrás.
     */
    void impact(double x, double y, double angle) {
        bulletMark(x, y);
        for (int i = 0; i < 8; i++) {
            double a = angle + Math.PI + random.nextGaussian() * 0.75;
            double speed = 140 + random.nextDouble() * 380;
            spawn(SPARK, x, y, Math.cos(a) * speed, Math.sin(a) * speed, 0.11 + random.nextDouble() * 0.15, 2, 6 + random.nextInt(3));
        }
        for (int i = 0; i < 3; i++) {
            double a = angle + Math.PI + random.nextGaussian() * 0.6;
            double speed = 35 + random.nextDouble() * 80;
            spawn(DUST, x, y, Math.cos(a) * speed, Math.sin(a) * speed - 15, 0.28 + random.nextDouble() * 0.22,
                    4 + random.nextInt(2) * 2, random.nextInt(3));
        }
        flash(x, y, angle + Math.PI, 0.06, FLASH_IMPACT);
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
            flash(x, y, i * Math.PI / 3 + random.nextDouble(), 0.16, FLASH_IMPACT);
        }
    }

    /** Destello en la boca del arma del guardia ligero, apuntando hacia donde sale la bala. */
    void muzzle(double x, double y, double angle) {
        muzzle(x, y, angle, false);
    }

    /**
     * Fogonazo en la boca del arma (guardia ligero o dron): estrella de luz,
     * chispas rápidas hacia delante y, en arma de fuego, un soplo leve de humo.
     */
    void muzzle(double x, double y, double angle, boolean drone) {
        flash(x, y, angle, MUZZLE_TIME, drone ? FLASH_MUZZLE_DRONE : FLASH_MUZZLE_GUNNER);
        int count = drone ? 5 : 4;
        for (int i = 0; i < count; i++) {
            double a = angle + random.nextGaussian() * 0.35;
            double speed = 220 + random.nextDouble() * 320;
            spawn(SPARK, x, y, Math.cos(a) * speed, Math.sin(a) * speed, 0.08 + random.nextDouble() * 0.08, 2,
                    drone ? 6 + random.nextInt(3) : 8);
        }
        if (!drone) {
            for (int i = 0; i < 2; i++) {
                double a = angle + random.nextGaussian() * 0.5;
                double speed = 35 + random.nextDouble() * 55;
                spawn(DUST, x, y, Math.cos(a) * speed, Math.sin(a) * speed - 18, 0.25 + random.nextDouble() * 0.18, 4,
                        random.nextInt(3));
            }
        }
    }

    /**
     * Expulsa un casquillo de latón del guardia ligero hacia arriba y atrás:
     * gira en el aire, rebota en el suelo y se desvanece tras unos segundos.
     */
    void casing(double x, double y, int dirX) {
        int side = dirX != 0 ? dirX : (random.nextBoolean() ? 1 : -1);
        int i = casingCursor++ % CASING_CAPACITY;
        cx[i] = x;
        cy[i] = y;
        cvx[i] = side * (70 + random.nextDouble() * 70);
        cvy[i] = -(150 + random.nextDouble() * 90);
        cLife[i] = CASING_TIME;
        cAngle[i] = random.nextDouble() * Math.PI * 2;
        cSpin[i] = side * (12 + random.nextDouble() * 10);
    }

    private void flash(double x, double y, double angle, double time, byte style) {
        int i = flashCursor++ % FLASH_CAPACITY;
        fx[i] = x;
        fy[i] = y;
        fAngle[i] = angle;
        fLife[i] = time;
        fMax[i] = time;
        fStyle[i] = style;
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

    private void bulletMark(double x, double y) {
        int i = markCursor++ % MARK_CAPACITY;
        mx[i] = x;
        my[i] = y;
        mLife[i] = MARK_TIME;
    }

    // ------------------------------------------------------------- movimiento

    /**
     * El polvo que levanta un jugador: al deslizarse, al empezar o recorrer un
     * dash, al aterrizar y al frenar corriendo. Se deduce de su estado, sin
     * cargar la clase Player con dibujo de partículas.
     */
    void watch(int index, Player player, double dt) {
        if (index >= lastVx.length) {
            return;
        }
        double feetY = player.y + player.height;
        boolean ground = player.onGround;
        boolean dashing = player.isDashing() || player.isSpecialDashing();
        if (dashing && !lastDash[index]) {
            // Al arrancar el dash: ráfaga de polvo hacia atrás (o a ambos lados si es en el sitio).
            int back = Math.abs(player.vx) > 50 ? (int) -Math.signum(player.vx) : 0;
            dust(player.centerX() + back * 14, ground ? feetY : player.centerY() + 14, back,
                    player.isSpecialDashing() ? 8 : 5);
            dashDust[index] = 0.04;
        } else if (dashing && ground) {
            dashDust[index] -= dt;
            if (dashDust[index] <= 0) {
                dashDust[index] = 0.04;
                int back = Math.abs(player.vx) > 50 ? (int) -Math.signum(player.vx) : -player.facing;
                dust(player.centerX() + back * 16, feetY, back, 2);
            }
        }
        if (player.isSliding() && ground) {
            slideDust[index] -= dt;
            if (slideDust[index] <= 0) {
                slideDust[index] = 0.045;
                dust(player.centerX() - player.facing * 26, feetY, -player.facing, 2);
            }
        }
        if (ground && !lastGround[index] && lastVy[index] > LAND_DUST_SPEED) {
            int count = 4 + (int) Math.min(8, (lastVy[index] - LAND_DUST_SPEED) / 110);
            dust(player.centerX(), feetY, 0, count);
        }
        brakeDust[index] -= dt;
        // La aceleración en suelo es 4000 px/s² (~66,7 px/s por paso a 60 fps): bajar más de 45 px/s desde carrera es frenar.
        boolean braking = ground && lastGround[index] && Math.abs(lastVx[index]) > 380
                && Math.abs(player.vx) < Math.abs(lastVx[index]) - 45 && !player.isSliding() && !dashing;
        if (braking && brakeDust[index] <= 0) {
            brakeDust[index] = 0.06;
            dust(player.centerX(), feetY, (int) -Math.signum(lastVx[index]), 3);
        }
        lastVx[index] = player.vx;
        lastVy[index] = player.vy;
        lastGround[index] = ground;
        lastDash[index] = dashing;
    }

    /** Avanza partículas, manchas, marcas de bala, casquillos y destellos. */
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
        for (int i = 0; i < CASING_CAPACITY; i++) {
            if (cLife[i] <= 0) {
                continue;
            }
            cLife[i] -= dt;
            if (Math.abs(cvx[i]) > 1 || Math.abs(cvy[i]) > 1) {
                cvy[i] += GRAVITY * dt;
                double nx = cx[i] + cvx[i] * dt;
                double ny = cy[i] + cvy[i] * dt;
                cAngle[i] += cSpin[i] * dt;
                Rectangle2D.Double hit = solidAt(world, nx, ny);
                if (hit != null) {
                    if (cvy[i] > 0 && cy[i] <= hit.y + 6) {
                        cy[i] = hit.y - 2;
                        if (Math.abs(cvy[i]) > 55) {
                            cvy[i] = -cvy[i] * 0.42;
                            cvx[i] *= 0.62;
                            cSpin[i] *= 0.6;
                        } else {
                            cvy[i] = 0;
                            cvx[i] = 0;
                            cSpin[i] = 0;
                            cAngle[i] = 0; // Queda tumbado sobre el suelo.
                        }
                    } else {
                        cvx[i] = -cvx[i] * 0.4;
                    }
                } else {
                    cx[i] = nx;
                    cy[i] = ny;
                }
            }
        }
        for (int i = 0; i < STAIN_CAPACITY; i++) {
            sLife[i] -= dt;
        }
        for (int i = 0; i < MARK_CAPACITY; i++) {
            mLife[i] -= dt;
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

    /** Manchas, marcas de bala, casquillos, polvo y sangre en bloques 2×2 alineados a la rejilla. */
    void renderGround(Graphics2D g, Rectangle2D.Double view) {
        int gSize = PixelDraw.G;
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
            int w = Math.max(gSize, PixelDraw.snap(sw[i]));
            int x = PixelDraw.snap(sx[i] - w / 2.0);
            int y = PixelDraw.snap(sy[i]);
            g.fillRect(x, y - gSize, w, gSize);
            g.fillRect(x + gSize, y - gSize * 2, Math.max(gSize, w - gSize * 2), gSize);
        }
        // Agujeros / quemaduras de bala en las paredes (cruz pixel art de 4×4 celdas de arte).
        bucket = -1;
        for (int i = 0; i < MARK_CAPACITY; i++) {
            if (mLife[i] <= 0 || mx[i] < view.x - 20 || mx[i] > view.getMaxX() + 20 || my[i] < view.y - 20 || my[i] > view.getMaxY() + 20) {
                continue;
            }
            int b = (int) Math.min(14, Math.ceil(mLife[i] / MARK_FADE * 14));
            if (b != bucket) {
                g.setComposite(ALPHAS[b]);
                bucket = b;
            }
            int gx = PixelDraw.cell(mx[i]);
            int gy = PixelDraw.cell(my[i]);
            g.setColor(MARK_RING);
            PixelDraw.cross(g, gx, gy, 2);
            g.setColor(MARK_CORE);
            PixelDraw.block(g, gx, gy, 2);
        }
        // Casquillos de latón del guardia ligero (2×1 o 1×2 píxeles de arte según su giro).
        bucket = -1;
        for (int i = 0; i < CASING_CAPACITY; i++) {
            if (cLife[i] <= 0 || cx[i] < view.x - 20 || cx[i] > view.getMaxX() + 20 || cy[i] < view.y - 20 || cy[i] > view.getMaxY() + 20) {
                continue;
            }
            int b = (int) Math.min(16, Math.ceil(cLife[i] / CASING_FADE * 16));
            if (b != bucket) {
                g.setComposite(ALPHAS[b]);
                bucket = b;
            }
            int x = PixelDraw.snap(cx[i]);
            int y = PixelDraw.snap(cy[i]);
            boolean upright = Math.abs(Math.sin(cAngle[i])) > 0.65;
            g.setColor(CASING_BRASS);
            if (upright) {
                g.fillRect(x, y - gSize, gSize, gSize * 2);
            } else {
                g.fillRect(x - gSize, y, gSize * 2, gSize);
            }
            g.setColor(CASING_GLINT);
            g.fillRect(x, y, gSize, gSize);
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
            int cells = Math.max(1, (int) Math.round(size[i] / gSize));
            PixelDraw.block(g, PixelDraw.cell(px[i]), PixelDraw.cell(py[i]), cells);
        }
        g.setComposite(saved);
    }

    /** Chispas, brasas de impactos recientes y fogonazos en pixel art 2×2 estricto: brillan sobre la oscuridad. */
    void renderEmissive(Graphics2D g, Rectangle2D.Double view) {
        // Brasa caliente en marcas de bala recién hechas.
        for (int i = 0; i < MARK_CAPACITY; i++) {
            double age = MARK_TIME - mLife[i];
            if (mLife[i] <= 0 || age > MARK_EMBER_TIME || mx[i] < view.x - 20 || mx[i] > view.getMaxX() + 20
                    || my[i] < view.y - 20 || my[i] > view.getMaxY() + 20) {
                continue;
            }
            int gx = PixelDraw.cell(mx[i]);
            int gy = PixelDraw.cell(my[i]);
            g.setColor(age < MARK_EMBER_TIME * 0.4 ? PALETTE[7] : MARK_EMBER);
            PixelDraw.block(g, gx, gy, age < MARK_EMBER_TIME * 0.4 ? 2 : 1);
        }
        // Chispas direccionales: trazos discretos Bresenham de 1 píxel de arte (2×2 pantalla).
        for (int i = 0; i < CAPACITY; i++) {
            if (life[i] <= 0 || kind[i] != SPARK || !inView(i, view)) {
                continue;
            }
            g.setColor(PALETTE[color[i]]);
            double k = 0.035;
            PixelDraw.line(g, px[i], py[i], px[i] - pvx[i] * k, py[i] - pvy[i] * k, 1);
        }
        // Fogonazos e impactos: abanico escalonado de bloques 2×2 y cruz pixel art en la boca.
        for (int i = 0; i < FLASH_CAPACITY; i++) {
            if (fLife[i] <= 0 || fx[i] < view.x - 60 || fx[i] > view.getMaxX() + 60
                    || fy[i] < view.y - 60 || fy[i] > view.getMaxY() + 60) {
                continue;
            }
            double t = Math.min(1, fLife[i] / Math.max(0.01, fMax[i]));
            byte style = fStyle[i];
            boolean muzzle = style == FLASH_MUZZLE_GUNNER || style == FLASH_MUZZLE_DRONE;
            Color outer = style == FLASH_MUZZLE_DRONE ? DRONE_FLASH : style == FLASH_DEFLECT ? PALETTE[9] : PALETTE[8];
            Color mid = style == FLASH_DEFLECT ? PALETTE[10] : PALETTE[6];
            double len = muzzle ? 14 + 24 * t : 8 + 16 * t;
            double cos = Math.cos(fAngle[i]);
            double sin = Math.sin(fAngle[i]);
            int gx0 = PixelDraw.cell(fx[i]);
            int gy0 = PixelDraw.cell(fy[i]);

            // Lengua principal escalonada: base gruesa (3 celdas) y punta fina (1 celda).
            g.setColor(outer);
            PixelDraw.line(g, fx[i], fy[i], fx[i] + cos * len * 0.55, fy[i] + sin * len * 0.55, muzzle ? 3 : 2);
            PixelDraw.line(g, fx[i] + cos * len * 0.45, fy[i] + sin * len * 0.45, fx[i] + cos * len, fy[i] + sin * len, 1);
            // En fogonazos de arma, dos lenguas laterales en abanico de bloques 2×2.
            if (muzzle) {
                double sideLen = len * 0.58;
                double a1 = fAngle[i] + 0.65;
                double a2 = fAngle[i] - 0.65;
                PixelDraw.line(g, fx[i], fy[i], fx[i] + Math.cos(a1) * sideLen, fy[i] + Math.sin(a1) * sideLen, 1);
                PixelDraw.line(g, fx[i], fy[i], fx[i] + Math.cos(a2) * sideLen, fy[i] + Math.sin(a2) * sideLen, 1);
                PixelDraw.cross(g, gx0, gy0, t > 0.45 ? 2 : 1);
            }
            g.setColor(mid);
            PixelDraw.line(g, fx[i], fy[i], fx[i] + cos * len * 0.7, fy[i] + sin * len * 0.7, 1);
            g.setColor(PALETTE[7]);
            PixelDraw.line(g, fx[i], fy[i], fx[i] + cos * len * 0.45, fy[i] + sin * len * 0.45, 1);
            PixelDraw.cross(g, gx0, gy0, t > 0.5 ? 1 : 0);
        }
    }

    private boolean inView(int i, Rectangle2D.Double view) {
        return px[i] >= view.x - 20 && px[i] <= view.getMaxX() + 20 && py[i] >= view.y - 20 && py[i] <= view.getMaxY() + 20;
    }

    /** Da luz a los destellos de boca de arma, impacto y desvío. */
    void emitLights(Lighting lighting) {
        for (int i = 0; i < FLASH_CAPACITY; i++) {
            if (fLife[i] > 0) {
                int rgb = fStyle[i] == FLASH_MUZZLE_DRONE ? 0xFF5840 : fStyle[i] == FLASH_DEFLECT ? 0x78DCFF : 0xFFC878;
                lighting.addLight(fx[i], fy[i], 150, rgb, Math.min(1, fLife[i] / Math.max(0.01, fMax[i])));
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

    /** Destellos de boca de arma o impacto vivos. */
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

    /** Marcas de bala en paredes actualmente visibles. */
    int marks() {
        int n = 0;
        for (int i = 0; i < MARK_CAPACITY; i++) {
            if (mLife[i] > 0) {
                n++;
            }
        }
        return n;
    }

    /** Casquillos vivos actualmente en el mundo. */
    int casings() {
        int n = 0;
        for (int i = 0; i < CASING_CAPACITY; i++) {
            if (cLife[i] > 0) {
                n++;
            }
        }
        return n;
    }

    /** Vacía todo (al reiniciar una pantalla no deben quedar manchas, marcas ni casquillos). */
    void clear() {
        Arrays.fill(life, 0);
        Arrays.fill(sLife, 0);
        Arrays.fill(mLife, 0);
        Arrays.fill(cLife, 0);
        Arrays.fill(fLife, 0);
    }
}
