package lost.world;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import lost.level.Level;
import lost.level.LevelParser;
import lost.sprite.SegmentTrack.Segment;

/**
 * Haz láser entre dos emisores metálicos que alterna {@code apagado → aviso (0,50 s) → encendido}.
 * <p>
 * Solo daña en fase {@link HazardCycle.Phase#ACTIVE}. El dash normal y el dash especial
 * atraviesan el haz sin daño (no activan esquiva perfecta al ser un peligro fijo del
 * escenario). Los enemigos empujados o lanzados contra un láser activo también reciben
 * daño y aturdimiento breve.
 * <p>
 * Pintado en pixel art estricto {@code 2×2} ({@link PixelDraw}): emisores metálicos,
 * línea fina parpadeante en aviso y haz rojo-carmín con núcleo blanco al activarse.
 */
final class LaserHazard {

    static final double PLAYER_DAMAGE = 1.5;
    static final double ENEMY_DAMAGE = 2.0;
    private static final double BEAM_RADIUS = 4.0;
    private static final double ENEMY_HIT_COOLDOWN = 0.6;

    private static final Color HOUSING_DARK = new Color(24, 28, 38);
    private static final Color HOUSING_MID = new Color(64, 72, 90);
    private static final Color HOUSING_LIGHT = new Color(108, 120, 144);
    private static final Color LED_OFF = new Color(88, 28, 34);
    private static final Color WARN_COLOR = new Color(255, 168, 64);
    private static final Color WARN_BRIGHT = new Color(255, 232, 164);
    private static final Color BEAM_OUTER = new Color(172, 22, 42);
    private static final Color BEAM_MID = new Color(255, 58, 76);
    private static final Color BEAM_CORE = new Color(255, 240, 244);

    private final double x1;
    private final double y1;
    private final double x2;
    private final double y2;
    private final Segment beam;
    private final Rectangle2D.Double bounds;
    private final HazardCycle cycle;
    private final Map<Enemy, Double> enemyCooldowns = new IdentityHashMap<>();

    LaserHazard(Level.Laser data) {
        this.x1 = data.x1();
        this.y1 = data.y1();
        this.x2 = data.x2();
        this.y2 = data.y2();
        this.beam = new Segment(x1, y1, x2, y2, BEAM_RADIUS);
        double minX = Math.min(x1, x2) - 12;
        double minY = Math.min(y1, y2) - 12;
        this.bounds = new Rectangle2D.Double(minX, minY, Math.abs(x2 - x1) + 24, Math.abs(y2 - y1) + 24);
        this.cycle = new HazardCycle(data.onTime(), data.offTime(), LevelParser.LASER_WARN_TIME, data.phase());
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
        double midX = (x1 + x2) * 0.5;
        for (int i = 0; i < players.size(); i++) {
            Player player = players.get(i);
            if (!player.isAlive() || player.isOutOfReach() || player.isTakingDown()) {
                continue;
            }
            if (!bounds.intersects(player.bounds())) {
                continue;
            }
            HitGeometry.Contact hit = HitGeometry.segmentHitsBody(beam, player.bodySegments(), 1, 0);
            if (hit == null) {
                continue;
            }
            int pushDir = player.centerX() >= hit.x() ? 1 : -1;
            if (player.receiveHazardDamage(hit.x(), PLAYER_DAMAGE, pushDir * 290, -280, true)) {
                world.feedback().onHazardHit(hit.x(), hit.y(), pushDir, -0.35, i);
            }
        }
        for (Enemy enemy : enemies) {
            if (!enemy.isAlive() || enemyCooldowns.containsKey(enemy) || !bounds.intersects(enemy.bounds())) {
                continue;
            }
            HitGeometry.Contact hit = HitGeometry.segmentHitsBody(beam, enemy.bodySegments(), 1, 0);
            if (hit != null) {
                int pushDir = enemy.centerX() >= midX ? 1 : -1;
                enemy.takeHazardHit(ENEMY_DAMAGE, 20, 0.5, pushDir, 240);
                enemyCooldowns.put(enemy, ENEMY_HIT_COOLDOWN);
            }
        }
    }

    void collectLights(Lighting lighting, Rectangle2D.Double view) {
        if (!bounds.intersects(view)) {
            return;
        }
        HazardCycle.Phase p = cycle.phase();
        if (p == HazardCycle.Phase.OFF) {
            return;
        }
        boolean active = p == HazardCycle.Phase.ACTIVE;
        int rgb = active ? 0xFF3448 : 0xFFA438;
        double intensity = active ? 0.65 : 0.25 + 0.25 * cycle.warnProgress();
        double len = Math.hypot(x2 - x1, y2 - y1);
        int count = active ? Math.clamp((int) Math.ceil(len / 140.0), 1, 3) : 2;
        if (!active) {
            lighting.addLight(x1, y1, 68, rgb, intensity);
            lighting.addLight(x2, y2, 68, rgb, intensity);
            return;
        }
        for (int i = 0; i < count; i++) {
            double t = count == 1 ? 0.5 : (i + 0.5) / count;
            lighting.addLight(x1 + (x2 - x1) * t, y1 + (y2 - y1) * t, 110, rgb, intensity);
        }
    }

    /** Emisores metálicos en los dos extremos (oscurecidos por la luz ambiente). */
    void renderScene(Graphics2D g, Rectangle2D.Double view) {
        if (!bounds.intersects(view)) {
            return;
        }
        renderEmitter(g, x1, y1);
        renderEmitter(g, x2, y2);
    }

    /** Haz láser o línea de aviso (brilla sobre la oscuridad en pixel art 2×2). */
    void renderEmissive(Graphics2D g, Rectangle2D.Double view) {
        if (!bounds.intersects(view)) {
            return;
        }
        HazardCycle.Phase p = cycle.phase();
        int gx1 = PixelDraw.cell(x1);
        int gy1 = PixelDraw.cell(y1);
        int gx2 = PixelDraw.cell(x2);
        int gy2 = PixelDraw.cell(y2);

        if (p == HazardCycle.Phase.OFF) {
            g.setColor(LED_OFF);
            PixelDraw.block(g, gx1, gy1, 2);
            PixelDraw.block(g, gx2, gy2, 2);
            return;
        }

        if (p == HazardCycle.Phase.WARNING) {
            double wp = cycle.warnProgress();
            boolean blink = ((int) (cycle.time() * (10 + wp * 16))) % 2 == 0;
            g.setColor(blink ? WARN_BRIGHT : WARN_COLOR);
            PixelDraw.cross(g, gx1, gy1, blink ? 2 : 1);
            PixelDraw.cross(g, gx2, gy2, blink ? 2 : 1);
            // Línea discontinua pixel art 2×2 como lectura clara del recorrido antes de encenderse.
            double len = Math.hypot(x2 - x1, y2 - y1);
            int dashes = Math.max(2, (int) (len / 20));
            for (int d = 0; d < dashes; d++) {
                if ((d + (blink ? 1 : 0)) % 2 != 0) {
                    continue;
                }
                double t0 = d / (double) dashes;
                double t1 = Math.min(1, (d + 0.55) / dashes);
                PixelDraw.line(g, x1 + (x2 - x1) * t0, y1 + (y2 - y1) * t0,
                        x1 + (x2 - x1) * t1, y1 + (y2 - y1) * t1, 1);
            }
            return;
        }

        // Activo: haz multicapa 2×2 nítido (halo carmín + cuerpo rojo vivo + núcleo blanco).
        boolean pulse = ((int) (cycle.time() * 24)) % 2 == 0;
        g.setColor(BEAM_OUTER);
        PixelDraw.lineCells(g, gx1, gy1, gx2, gy2, pulse ? 4 : 3);
        g.setColor(BEAM_MID);
        PixelDraw.lineCells(g, gx1, gy1, gx2, gy2, 2);
        g.setColor(BEAM_CORE);
        PixelDraw.lineCells(g, gx1, gy1, gx2, gy2, 1);

        // Destellos en las bocas de los emisores.
        g.setColor(BEAM_MID);
        PixelDraw.cross(g, gx1, gy1, 2);
        PixelDraw.cross(g, gx2, gy2, 2);
        g.setColor(BEAM_CORE);
        PixelDraw.cross(g, gx1, gy1, 1);
        PixelDraw.cross(g, gx2, gy2, 1);
    }

    private void renderEmitter(Graphics2D g, double cx, double cy) {
        int s = PixelDraw.G;
        int x = PixelDraw.snap(cx) - s * 3;
        int y = PixelDraw.snap(cy) - s * 3;
        g.setColor(HOUSING_DARK);
        g.fillRect(x, y, s * 6, s * 6);
        g.setColor(HOUSING_MID);
        g.fillRect(x + s, y + s, s * 4, s * 4);
        g.setColor(HOUSING_LIGHT);
        g.fillRect(x + s, y + s, s * 4, s);
        g.fillRect(x + s, y + s, s, s * 4);
    }
}
