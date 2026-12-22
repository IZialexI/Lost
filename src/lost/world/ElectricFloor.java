package lost.world;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import lost.level.Level;
import lost.level.LevelParser;

/**
 * Tramo de suelo electrificado ({@code suelo_elec <x> <y> <ancho> <encendido> <apagado> [fase]}).
 * <p>
 * Cicla {@code apagado → aviso (0,55 s) → encendido}. En fase de aviso las bobinas
 * parpadean en ámbar con chispas previas sin dañar; en fase activa, arcos eléctricos
 * nítidos en pixel art {@code 2×2} recorren la franja sobre el suelo y dañan al pisarla
 * (impulsando a Eclipse hacia arriba para no quedar atrapada). Saltar por encima o
 * atravesar en dash evita el daño.
 */
final class ElectricFloor {

    static final double PLAYER_DAMAGE = 1.5;
    static final double ENEMY_DAMAGE = 1.5;
    private static final double ARC_HEIGHT = 14;
    private static final double ENEMY_HIT_COOLDOWN = 0.7;

    private static final Color RAIL_DARK = new Color(22, 26, 36);
    private static final Color RAIL_METAL = new Color(56, 62, 78);
    private static final Color RAIL_COPPER = new Color(152, 102, 42);
    private static final Color LED_OFF = new Color(92, 68, 24);
    private static final Color ARC_OUTER = new Color(246, 152, 32);
    private static final Color ARC_MID = new Color(255, 224, 72);
    private static final Color ARC_CORE = new Color(255, 252, 224);

    private final double x;
    private final double y;
    private final double width;
    private final Rectangle2D.Double damageZone;
    private final Rectangle2D.Double renderBounds;
    private final HazardCycle cycle;
    private final Map<Enemy, Double> enemyCooldowns = new IdentityHashMap<>();

    ElectricFloor(Level.ElectricFloor data) {
        this.x = data.x();
        this.y = data.y();
        this.width = data.width();
        this.damageZone = new Rectangle2D.Double(x + 4, y - ARC_HEIGHT, Math.max(8, width - 8), ARC_HEIGHT + 2);
        this.renderBounds = new Rectangle2D.Double(x - 10, y - ARC_HEIGHT - 10, width + 20, ARC_HEIGHT + 24);
        this.cycle = new HazardCycle(data.onTime(), data.offTime(), LevelParser.ELECTRIC_WARN_TIME, data.phase());
    }

    HazardCycle.Phase phase() {
        return cycle.phase();
    }

    boolean isActive() {
        return cycle.isActive();
    }

    void update(World world, List<Player> players, List<Enemy> enemies, double dt) {
        cycle.update(dt);
        if (!enemyCooldowns.isEmpty()) {
            enemyCooldowns.replaceAll((e, t) -> t - dt);
            enemyCooldowns.entrySet().removeIf(entry -> entry.getValue() <= 0 || !entry.getKey().isAlive());
        }
        if (!cycle.isActive()) {
            return;
        }
        double centerX = x + width * 0.5;
        for (int i = 0; i < players.size(); i++) {
            Player player = players.get(i);
            if (!player.isAlive() || player.isOutOfReach() || player.isTakingDown()) {
                continue;
            }
            if (damageZone.intersects(player.bounds())) {
                int pushDir = player.centerX() >= centerX ? 1 : -1;
                if (player.receiveHazardDamage(centerX, PLAYER_DAMAGE, pushDir * 240, -420, true)) {
                    world.feedback().onHazardHit(player.centerX(), y - 6, pushDir, -1, i);
                }
            }
        }
        for (Enemy enemy : enemies) {
            if (!enemy.isAlive() || enemy.isFlying() || enemyCooldowns.containsKey(enemy)) {
                continue;
            }
            if (damageZone.intersects(enemy.bounds())) {
                int pushDir = enemy.centerX() >= centerX ? 1 : -1;
                enemy.takeHazardHit(ENEMY_DAMAGE, 25, 0.45, pushDir, 220);
                enemyCooldowns.put(enemy, ENEMY_HIT_COOLDOWN);
            }
        }
    }

    void collectLights(Lighting lighting, Rectangle2D.Double view) {
        if (!renderBounds.intersects(view)) {
            return;
        }
        HazardCycle.Phase p = cycle.phase();
        if (p == HazardCycle.Phase.OFF) {
            return;
        }
        boolean active = p == HazardCycle.Phase.ACTIVE;
        double intensity = active ? 0.62 : 0.22 + 0.26 * cycle.warnProgress();
        int count = Math.clamp((int) Math.ceil(width / 120.0), 1, 3);
        for (int i = 0; i < count; i++) {
            double px = x + width * (i + 0.5) / count;
            lighting.addLight(px, y - 6, active ? 105 : 70, 0xFFBE34, intensity);
        }
    }

    /** Placa conductora incrustada en el suelo y bornes metálicos en los extremos. */
    void renderScene(Graphics2D g, Rectangle2D.Double view) {
        if (!renderBounds.intersects(view)) {
            return;
        }
        int s = PixelDraw.G;
        int sx = PixelDraw.snap(x);
        int sy = PixelDraw.snap(y);
        int sw = Math.max(s * 12, PixelDraw.snap(width));

        // Raíl incrustado en el borde del suelo.
        g.setColor(RAIL_DARK);
        g.fillRect(sx, sy - s, sw, s * 4);
        g.setColor(RAIL_METAL);
        g.fillRect(sx + s, sy, sw - s * 2, s * 2);

        // Segmentos de cobre alternos a lo largo de la pista.
        g.setColor(RAIL_COPPER);
        for (int cx = sx + s * 5; cx < sx + sw - s * 6; cx += s * 6) {
            g.fillRect(cx, sy - s, Math.min(s * 3, sx + sw - s * 5 - cx), s * 2);
        }

        // Bornes terminales izquierdo y derecho.
        drawCoil(g, sx, sy - s * 3, s);
        drawCoil(g, sx + sw - s * 4, sy - s * 3, s);
    }

    /** Chispas de aviso o arcos eléctricos activos en pixel art 2×2 (brillan sobre la oscuridad). */
    void renderEmissive(Graphics2D g, Rectangle2D.Double view) {
        if (!renderBounds.intersects(view)) {
            return;
        }
        int s = PixelDraw.G;
        int sx = PixelDraw.snap(x);
        int sy = PixelDraw.snap(y);
        int sw = Math.max(s * 12, PixelDraw.snap(width));
        HazardCycle.Phase p = cycle.phase();

        if (p == HazardCycle.Phase.OFF) {
            g.setColor(LED_OFF);
            g.fillRect(sx + s, sy - s * 2, s * 2, s);
            g.fillRect(sx + sw - s * 3, sy - s * 2, s * 2, s);
            return;
        }

        int tick = (int) (cycle.time() * 16);
        if (p == HazardCycle.Phase.WARNING) {
            double wp = cycle.warnProgress();
            boolean blink = ((int) (cycle.time() * (10 + wp * 14))) % 2 == 0;
            g.setColor(blink ? ARC_CORE : ARC_OUTER);
            PixelDraw.cross(g, PixelDraw.cell(sx + s * 2), PixelDraw.cell(sy - s * 2), blink ? 2 : 1);
            PixelDraw.cross(g, PixelDraw.cell(sx + sw - s * 2), PixelDraw.cell(sy - s * 2), blink ? 2 : 1);

            // Miniarcos y chispas previas a ras de la placa (lectura inmediata del aviso antes de electrificar).
            int sparks = 3 + (int) (wp * 4);
            for (int k = 0; k < sparks; k++) {
                int h = hash(tick * 31 + k * 97 + sx);
                int px = sx + s * 4 + (h % Math.max(1, sw - s * 8));
                int py = sy - s * 2 - ((h >>> 8) % 3) * s;
                g.setColor(k % 2 == 0 ? ARC_MID : ARC_OUTER);
                PixelDraw.line(g, px - s * 2, sy - s, px, py, 1);
                PixelDraw.line(g, px, py, px + s * 2, sy - s, 1);
            }
            return;
        }

        // Activo: dos cadenas quebradas de arcos eléctricos en Bresenham 2×2 entre los bornes.
        g.setColor(ARC_CORE);
        PixelDraw.cross(g, PixelDraw.cell(sx + s * 2), PixelDraw.cell(sy - s * 2), 2);
        PixelDraw.cross(g, PixelDraw.cell(sx + sw - s * 2), PixelDraw.cell(sy - s * 2), 2);

        int steps = Math.clamp((int) (width / 22), 3, 12);
        drawArcChain(g, sx + s * 2, sx + sw - s * 2, sy - s * 2, steps, tick, ARC_OUTER, 2);
        drawArcChain(g, sx + s * 2, sx + sw - s * 2, sy - s * 2, steps, tick, ARC_MID, 1);
        drawArcChain(g, sx + s * 2, sx + sw - s * 2, sy - s * 2, steps, tick + 17, ARC_CORE, 1);
    }

    private static void drawArcChain(Graphics2D g, int x0, int x1, int baseY, int steps, int seed, Color color,
            int thickness) {
        g.setColor(color);
        int prevX = x0;
        int prevY = baseY;
        for (int i = 1; i <= steps; i++) {
            int nx = i == steps ? x1 : x0 + (x1 - x0) * i / steps;
            int lift = i == steps ? 0 : (2 + (hash(seed * 53 + i * 131 + x0) % 6)) * PixelDraw.G;
            int ny = baseY - lift;
            PixelDraw.line(g, prevX, prevY, nx, ny, thickness);
            prevX = nx;
            prevY = ny;
        }
    }

    private static void drawCoil(Graphics2D g, int x, int y, int s) {
        g.setColor(RAIL_DARK);
        g.fillRect(x, y, s * 4, s * 4);
        g.setColor(RAIL_METAL);
        g.fillRect(x + s, y, s * 2, s * 3);
    }

    private static int hash(int n) {
        int h = n * 0x9E3779B1;
        h ^= h >>> 15;
        h *= 0x85EBCA6B;
        h ^= h >>> 13;
        return h & 0x7FFFFFFF;
    }
}
