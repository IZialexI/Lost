package lost.world;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.List;

import lost.audio.Sound;
import lost.level.Level;

/**
 * Objeto de combate apoyado en el suelo ({@code nodo <x> <pies> [energia|pulso]}).
 * <p>
 * Mientras está entero sirve como cobertura compacta ({@code 32×44} px) y detiene
 * balas. Al recibir un tajo, dash especial, onda expansiva, golpe enemigo, enemigo
 * lanzado o disparo, detona <b>una sola vez</b> con una descarga radial:
 * <ul>
 *   <li>{@code energia} (ámbar): {@code 2,5} de daño, {@code 55} de estamina y {@code 1,1 s}
 *       de aturdimiento en {@code 170} px.</li>
 *   <li>{@code pulso} (cian PEM): {@code 0,5} de daño, {@code 100} de estamina (rompe
 *       guardia al instante) y {@code 1,8 s} de aturdimiento en {@code 200} px.</li>
 * </ul>
 * Si lo detona el propio jugador, no se daña a sí mismo; si lo dispara o golpea un
 * enemigo con el jugador pegado (≤ {@code 100} px), hace un daño leve ({@code 1,0})
 * que nunca mata de golpe desde vida sana.
 */
final class CombatProp {

    static final double WIDTH = 32;
    static final double HEIGHT = 44;

    static final double ENERGY_RADIUS = 170;
    static final double PULSE_RADIUS = 200;
    static final double NOISE_RADIUS = 520;
    private static final double PLAYER_BLAST_RADIUS = 100;
    private static final double PLAYER_SELF_DAMAGE = 1.0;
    private static final double CHAIN_DELAY = 0.10;

    private static final Color OUTLINE = new Color(14, 18, 28);
    private static final Color BODY = new Color(46, 54, 68);
    private static final Color BODY_LIGHT = new Color(84, 96, 118);
    private static final Color SCORCH = new Color(22, 24, 32);

    private static final Color ENERGY_CORE = new Color(255, 196, 68);
    private static final Color ENERGY_BRIGHT = new Color(255, 244, 180);
    private static final Color ENERGY_DARK = new Color(188, 92, 28);

    private static final Color PULSE_CORE = new Color(72, 220, 255);
    private static final Color PULSE_BRIGHT = new Color(216, 250, 255);
    private static final Color PULSE_DARK = new Color(36, 112, 168);

    private final Level.NodeType type;
    private final Rectangle2D.Double box;
    private boolean spent;
    /** Cuenta atrás cuando otro nodo cercano provoca una detonación en cadena. */
    private double chainTimer = -1;
    private boolean chainFromPlayer;
    private int chainPlayerIndex;

    CombatProp(Level.CombatNode data) {
        this.type = data.type();
        this.box = new Rectangle2D.Double(data.x() - WIDTH / 2, data.feetY() - HEIGHT, WIDTH, HEIGHT);
    }

    Level.NodeType type() {
        return type;
    }

    Rectangle2D.Double box() {
        return box;
    }

    boolean isSpent() {
        return spent;
    }

    double radius() {
        return type == Level.NodeType.PULSE ? PULSE_RADIUS : ENERGY_RADIUS;
    }

    /** Avanza una posible detonación en cadena pendiente. */
    void update(World world, double dt, List<CombatProp> allProps, LevelInteractive interactive) {
        if (spent || chainTimer < 0) {
            return;
        }
        chainTimer -= dt;
        if (chainTimer <= 0) {
            detonate(world, chainFromPlayer, chainPlayerIndex, allProps, interactive);
        }
    }

    private void armChain(boolean fromPlayer, int playerIndex) {
        if (!spent && chainTimer < 0) {
            chainTimer = CHAIN_DELAY;
            chainFromPlayer = fromPlayer;
            chainPlayerIndex = playerIndex;
        }
    }

    /**
     * Detona el nodo una sola vez.
     *
     * @param fromPlayer  si lo activó un ataque o bala reflejada de Eclipse (no daña a los jugadores).
     * @param playerIndex índice del jugador que lo activó (o {@code -1} si vino de un enemigo).
     */
    boolean detonate(World world, boolean fromPlayer, int playerIndex, List<CombatProp> allProps,
            LevelInteractive interactive) {
        if (spent) {
            return false;
        }
        spent = true;
        chainTimer = -1;
        world.removeSolid(box);

        double cx = box.getCenterX();
        double cy = box.getCenterY();
        double blastRadius = radius();
        boolean pulse = type == Level.NodeType.PULSE;

        world.sounds().play(Sound.EXPLOSION);
        world.screenShake().shake(pulse ? 5.5 : 7.0, 0.28);
        world.feedback().onPropBlast(cx, cy, pulse, playerIndex);
        world.effects().sparks(cx, cy, 0, 18);
        interactive.spawnBlastRing(cx, cy, blastRadius, pulse);

        double damage = pulse ? 0.5 : 2.5;
        double staminaLoss = pulse ? 100.0 : 55.0;
        double stunTime = pulse ? 1.8 : 1.1;
        double push = pulse ? 280.0 : 420.0;

        for (Enemy enemy : world.enemies()) {
            if (!enemy.isAlive() || !reaches(world, enemy.bounds(), cx, cy, blastRadius)) {
                continue;
            }
            boolean wasBroken = enemy.isBroken();
            int dir = enemy.centerX() >= cx ? 1 : -1;
            enemy.setLastAttacker(playerIndex >= 0 ? playerIndex : 0);
            enemy.takeHazardHit(damage, staminaLoss, stunTime, dir, push);
            world.announceBreak(enemy, wasBroken);
        }

        // Si un enemigo dispara el nodo junto a Eclipse, hace daño leve (1,0), nunca mortal de golpe.
        if (!fromPlayer) {
            for (Player player : world.players()) {
                if (player.isAlive() && reaches(world, player.bounds(), cx, cy, PLAYER_BLAST_RADIUS)) {
                    int dir = player.centerX() >= cx ? 1 : -1;
                    player.receiveHazardDamage(cx, PLAYER_SELF_DAMAGE, dir * 240, -240, true);
                }
            }
        }

        // Reacción en cadena con otros nodos cercanos a la vista.
        for (CombatProp other : allProps) {
            if (other != this && !other.spent && reaches(world, other.box, cx, cy, blastRadius)) {
                other.armChain(fromPlayer, playerIndex);
            }
        }

        world.noise(cx, cy, NOISE_RADIUS, NoiseKind.DISTRACTION);
        return true;
    }

    private static boolean reaches(World world, Rectangle2D.Double target, double cx, double cy, double radius) {
        double nearX = Math.clamp(cx, target.x, target.getMaxX());
        double nearY = Math.clamp(cy, target.y, target.getMaxY());
        if (Math.hypot(nearX - cx, nearY - cy) > radius) {
            return false;
        }
        double tx = target.getCenterX();
        for (double ty : new double[] { target.y + 6, target.getCenterY(), target.getMaxY() - 6 }) {
            if (world.lineOfSight(cx, cy, tx, ty)) {
                return true;
            }
        }
        return false;
    }

    void collectLights(Lighting lighting, Rectangle2D.Double view, double clock) {
        if (spent) {
            return;
        }
        double cx = box.getCenterX();
        double cy = box.getCenterY();
        if (cx + 100 < view.x || cx - 100 > view.getMaxX() || cy + 100 < view.y || cy - 100 > view.getMaxY()) {
            return;
        }
        double pulse = 0.48 + 0.14 * Math.sin(clock * 5.0 + cx * 0.03);
        int rgb = type == Level.NodeType.PULSE ? 0x48DCFF : 0xFFAE38;
        lighting.addLight(cx, cy, 96, rgb, pulse);
    }

    void render(Graphics2D g, Rectangle2D.Double view, double clock) {
        if (box.getMaxX() < view.x - 16 || box.x > view.getMaxX() + 16
                || box.getMaxY() < view.y - 16 || box.y > view.getMaxY() + 16) {
            return;
        }
        int s = PixelDraw.G;
        int x = PixelDraw.snap(box.x);
        int y = PixelDraw.snap(box.y);
        int w = PixelDraw.snap(box.width);
        int h = PixelDraw.snap(box.height);

        if (spent) {
            // Placa quemada en el suelo tras detonar (sin colisión).
            g.setColor(SCORCH);
            g.fillRect(x - s, y + h - s * 2, w + s * 2, s * 2);
            g.setColor(BODY);
            g.fillRect(x + s, y + h - s * 3, s * 4, s);
            g.fillRect(x + w - s * 5, y + h - s * 3, s * 4, s);
            g.setColor(OUTLINE);
            g.fillRect(x + s * 6, y + h - s * 2, s * 4, s);
            return;
        }

        boolean pulse = type == Level.NodeType.PULSE;
        boolean blink = ((int) (clock * (chainTimer >= 0 ? 18 : 4))) % 2 == 0;
        Color core = pulse ? PULSE_CORE : ENERGY_CORE;
        Color bright = pulse ? PULSE_BRIGHT : ENERGY_BRIGHT;
        Color dark = pulse ? PULSE_DARK : ENERGY_DARK;

        // Contorno biselado 2×2.
        g.setColor(OUTLINE);
        g.fillRect(x + s * 2, y, w - s * 4, s);
        g.fillRect(x + s, y + s, w - s * 2, s);
        g.fillRect(x, y + s * 2, w, h - s * 2);

        // Carcasa metálica superior e inferior.
        g.setColor(BODY);
        g.fillRect(x + s, y + s * 2, w - s * 2, h - s * 3);
        g.setColor(BODY_LIGHT);
        g.fillRect(x + s * 2, y + s, w - s * 4, s);
        g.fillRect(x + s, y + s * 2, s, h - s * 4);
        // Base ancha de apoyo.
        g.setColor(OUTLINE);
        g.fillRect(x - s, y + h - s * 2, w + s * 2, s * 2);
        g.setColor(BODY_LIGHT);
        g.fillRect(x, y + h - s * 2, w, s);

        // Núcleo de energía / PEM central con celdas pulsantes 2×2.
        int coreX = x + s * 3;
        int coreY = y + s * 5;
        int coreW = w - s * 6;
        int coreH = h - s * 9;
        g.setColor(dark);
        g.fillRect(coreX, coreY, coreW, coreH);
        g.setColor(core);
        g.fillRect(coreX + s, coreY + s, coreW - s * 2, coreH - s * 2);
        g.setColor(blink ? bright : core);
        g.fillRect(coreX + s * 2, coreY + s * 2, Math.max(s, coreW - s * 4), Math.max(s, coreH - s * 4));

        // Bandas metálicas de contención cruzando el núcleo.
        g.setColor(OUTLINE);
        int midY = y + (h / (s * 2)) * s;
        g.fillRect(x + s, midY, w - s * 2, s);
        g.setColor(BODY_LIGHT);
        g.fillRect(x + s * 2, midY - s, s * 2, s);
        g.fillRect(x + w - s * 4, midY - s, s * 2, s);

        // Baliza superior parpadeante (lectura de objeto interactivo).
        g.setColor(blink ? bright : dark);
        g.fillRect(x + (w / (s * 2)) * s - s, y + s * 2, s * 2, s);
    }
}
