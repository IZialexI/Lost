package lost.world;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.List;

import lost.level.Level;
import lost.level.LevelParser;

/**
 * Chorro de vapor intermitente ({@code vapor <x> <y> <arriba|abajo|izq|der> <largo> <encendido> <apagado> [fase]}).
 * <p>
 * Cicla {@code apagado → aviso (0,50 s) → encendido}. No quita vida: al activarse
 * empuja a Eclipse (corriente ascendente hacia arriba para saltos con ritmo o
 * ráfaga lateral) y a enemigos terrestres, y además <b>bloquea la línea de visión</b>
 * mientras dura el chorro, creando cortinas de sigilo intermitentes.
 * <p>
 * Pintado en pixel art estricto {@code 2×2} ({@link PixelDraw}): boquilla industrial
 * con indicador de presión y columna de bloques discretos gris-cian.
 */
final class SteamJet {

    static final double JET_WIDTH = 40;
    private static final double UP_ACCEL = 3800;
    private static final double UP_MAX_SPEED = 520;
    private static final double DOWN_ACCEL = 1800;
    private static final double SIDE_ACCEL = 5400;
    private static final double SIDE_MAX_SPEED = 420;
    private static final double ENEMY_SIDE_ACCEL = 2200;

    private static final Color NOZZLE_DARK = new Color(24, 30, 40);
    private static final Color NOZZLE_METAL = new Color(68, 78, 94);
    private static final Color NOZZLE_LIGHT = new Color(114, 128, 148);
    private static final Color GAUGE_OFF = new Color(46, 78, 86);
    private static final Color GAUGE_WARN = new Color(248, 186, 68);
    private static final Color GAUGE_ON = new Color(152, 240, 255);

    private static final Color STEAM_SHADOW = new Color(76, 108, 124);
    private static final Color STEAM_OUTER = new Color(118, 158, 174);
    private static final Color STEAM_MID = new Color(172, 212, 224);
    private static final Color STEAM_CORE = new Color(228, 246, 250);

    private final double x;
    private final double y;
    private final Level.Direction dir;
    private final double length;
    private final Rectangle2D.Double plume;
    private final Rectangle2D.Double renderBounds;
    private final HazardCycle cycle;

    SteamJet(Level.SteamJet data) {
        this.x = data.x();
        this.y = data.y();
        this.dir = data.direction();
        this.length = data.length();
        this.plume = buildPlume(x, y, dir, length);
        this.renderBounds = new Rectangle2D.Double(
                Math.min(plume.x, x - 14) - 8,
                Math.min(plume.y, y - 14) - 8,
                Math.max(plume.getMaxX(), x + 14) - Math.min(plume.x, x - 14) + 16,
                Math.max(plume.getMaxY(), y + 14) - Math.min(plume.y, y - 14) + 16);
        this.cycle = new HazardCycle(data.onTime(), data.offTime(), LevelParser.STEAM_WARN_TIME, data.phase());
    }

    private static Rectangle2D.Double buildPlume(double x, double y, Level.Direction dir, double length) {
        double half = JET_WIDTH * 0.5;
        return switch (dir) {
            case UP -> new Rectangle2D.Double(x - half, y - length, JET_WIDTH, length);
            case DOWN -> new Rectangle2D.Double(x - half, y, JET_WIDTH, length);
            case LEFT -> new Rectangle2D.Double(x - length, y - half, length, JET_WIDTH);
            case RIGHT -> new Rectangle2D.Double(x, y - half, length, JET_WIDTH);
        };
    }

    HazardCycle.Phase phase() {
        return cycle.phase();
    }

    boolean isActive() {
        return cycle.isActive();
    }

    /** Caja del chorro mientras está activo (bloquea la vista y empuja). */
    Rectangle2D.Double plume() {
        return plume;
    }

    void update(List<Player> players, List<Enemy> enemies, double dt) {
        cycle.update(dt);
        if (!cycle.isActive()) {
            return;
        }
        for (Player player : players) {
            if (!player.isAlive() || player.isOutOfReach() || player.isTakingDown()
                    || player.isDashing() || player.isSpecialDashing()) {
                continue;
            }
            if (!plume.intersects(player.bounds())) {
                continue;
            }
            switch (dir) {
                case UP -> {
                    player.vy = Math.max(player.vy - UP_ACCEL * dt, -UP_MAX_SPEED);
                    player.onGround = false;
                }
                case DOWN -> player.vy = Math.min(player.vy + DOWN_ACCEL * dt, World.MAX_FALL_SPEED);
                case LEFT -> player.vx = Math.max(player.vx - SIDE_ACCEL * dt, -SIDE_MAX_SPEED);
                case RIGHT -> player.vx = Math.min(player.vx + SIDE_ACCEL * dt, SIDE_MAX_SPEED);
            }
        }
        for (Enemy enemy : enemies) {
            if (!enemy.isAlive() || enemy.isFlying() || enemy.isThrown() || !plume.intersects(enemy.bounds())) {
                continue;
            }
            switch (dir) {
                case UP -> {
                    enemy.vy = Math.max(enemy.vy - UP_ACCEL * 0.85 * dt, -UP_MAX_SPEED * 0.75);
                    enemy.onGround = false;
                }
                case DOWN -> enemy.vy = Math.min(enemy.vy + DOWN_ACCEL * dt, World.MAX_FALL_SPEED);
                case LEFT -> enemy.vx = Math.max(enemy.vx - ENEMY_SIDE_ACCEL * dt, -260);
                case RIGHT -> enemy.vx = Math.min(enemy.vx + ENEMY_SIDE_ACCEL * dt, 260);
            }
        }
    }

    void collectLights(Lighting lighting, Rectangle2D.Double view) {
        if (!renderBounds.intersects(view) || !cycle.isActive()) {
            return;
        }
        lighting.addLight(x + dir.dx() * 28, y + dir.dy() * 28, 96, 0x9ED8E8, 0.45);
        if (length >= 120) {
            lighting.addLight(x + dir.dx() * (length * 0.55), y + dir.dy() * (length * 0.55), 110, 0x9ED8E8, 0.36);
        }
    }

    /** Boquilla industrial y chorro de vapor (en la capa de escena, detrás de los personajes para no tapar a Eclipse). */
    void renderScene(Graphics2D g, Rectangle2D.Double view) {
        if (!renderBounds.intersects(view)) {
            return;
        }
        renderPlume(g);
        renderNozzle(g);
    }

    /** Solo el destello de aviso de la boquilla brilla por encima de la oscuridad. */
    void renderEmissive(Graphics2D g, Rectangle2D.Double view) {
        if (!renderBounds.intersects(view)) {
            return;
        }
        if (cycle.isWarning() && ((int) (cycle.time() * (10 + cycle.warnProgress() * 14))) % 2 == 0) {
            g.setColor(GAUGE_WARN);
            PixelDraw.cross(g, PixelDraw.cell(x), PixelDraw.cell(y), 2);
        }
    }

    private void renderNozzle(Graphics2D g) {
        int s = PixelDraw.G;
        int jitter = cycle.isWarning() && ((int) (cycle.time() * 26)) % 2 == 0 ? s : 0;
        int cx = PixelDraw.snap(x) + (dir.dy() != 0 ? jitter : 0);
        int cy = PixelDraw.snap(y) + (dir.dx() != 0 ? jitter : 0);

        boolean vertical = dir == Level.Direction.UP || dir == Level.Direction.DOWN;
        int w = vertical ? s * 10 : s * 6;
        int h = vertical ? s * 6 : s * 10;
        int bx = cx - w / 2;
        int by = cy - h / 2;

        g.setColor(NOZZLE_DARK);
        g.fillRect(bx, by, w, h);
        g.setColor(NOZZLE_METAL);
        g.fillRect(bx + s, by + s, w - s * 2, h - s * 2);
        g.setColor(NOZZLE_LIGHT);
        g.fillRect(bx + s, by + s, w - s * 2, s);

        // Ranuras de salida orientadas hacia el chorro.
        g.setColor(NOZZLE_DARK);
        if (vertical) {
            int slotY = dir == Level.Direction.UP ? by : by + h - s;
            g.fillRect(bx + s * 2, slotY, w - s * 4, s);
        } else {
            int slotX = dir == Level.Direction.LEFT ? bx : bx + w - s;
            g.fillRect(slotX, by + s * 2, s, h - s * 4);
        }

        // Indicador luminoso de presión.
        HazardCycle.Phase p = cycle.phase();
        g.setColor(p == HazardCycle.Phase.ACTIVE ? GAUGE_ON
                : p == HazardCycle.Phase.WARNING ? GAUGE_WARN : GAUGE_OFF);
        g.fillRect(cx - s, cy - s, s * 2, s * 2);
    }

    /** Chorro o soplos de aviso en nubes escalonadas 2×2 gris-cian. */
    private void renderPlume(Graphics2D g) {
        HazardCycle.Phase p = cycle.phase();
        if (p == HazardCycle.Phase.OFF) {
            return;
        }
        int s = PixelDraw.G;
        double t = cycle.time();
        boolean vertical = dir == Level.Direction.UP || dir == Level.Direction.DOWN;

        if (p == HazardCycle.Phase.WARNING) {
            double wp = cycle.warnProgress();
            int puffs = 4 + (int) (wp * 4);
            for (int k = 0; k < puffs; k++) {
                double frac = ((t * 2.4 + k / (double) puffs) % 1.0);
                double dist = 10 + frac * (22 + wp * 22);
                double lateral = Math.sin(k * 2.3 + t * 14) * (5 + frac * 7);
                int cx = PixelDraw.snap(x + dir.dx() * dist + (vertical ? lateral : 0));
                int cy = PixelDraw.snap(y + dir.dy() * dist + (!vertical ? lateral : 0));
                int w = (frac < 0.5 ? 4 : 3) * s;
                int h = (frac < 0.5 ? 3 : 2) * s;
                g.setColor(STEAM_OUTER);
                g.fillRect(cx - w / 2 - s, cy - h / 2, w + s * 2, h);
                g.setColor(frac < 0.55 ? STEAM_CORE : STEAM_MID);
                g.fillRect(cx - w / 2, cy - h / 2, w, h);
            }
            return;
        }

        // Activo: columna densa y cohesionada de vapor en bloques 2×2 superpuestos con borde, cuerpo y núcleo.
        int bands = Math.clamp((int) (length / 10), 6, 32);
        double step = length / bands;
        double scroll = (t * 240.0) % step;

        // 1.ª pasada: silueta exterior gris-cian oscura (forma una columna continua y legible).
        g.setColor(STEAM_SHADOW);
        for (int b = 0; b <= bands; b++) {
            double dist = Math.min(length - 4, b * step + scroll);
            double norm = dist / length;
            double halfSpan = (JET_WIDTH * 0.30) + Math.sin(norm * Math.PI * 0.85) * (JET_WIDTH * 0.24);
            double sway = Math.sin(b * 0.9 - t * 12.0) * 4.0 * norm;
            int px = PixelDraw.snap(x + dir.dx() * dist + (vertical ? sway : 0));
            int py = PixelDraw.snap(y + dir.dy() * dist + (!vertical ? sway : 0));
            int cross = Math.max(s * 6, PixelDraw.snap(halfSpan * 2));
            int along = Math.max(s * 6, PixelDraw.snap(step * 1.45));
            if (vertical) {
                g.fillRect(px - cross / 2, py - along / 2, cross, along);
            } else {
                g.fillRect(px - along / 2, py - cross / 2, along, cross);
            }
        }

        // 2.ª pasada: cuerpo principal gris-cian medio con lóbulos escalonados 2×2.
        for (int b = 0; b <= bands; b++) {
            double dist = Math.min(length - 6, b * step + scroll);
            double norm = dist / length;
            double halfSpan = (JET_WIDTH * 0.24) + Math.sin(norm * Math.PI * 0.85) * (JET_WIDTH * 0.18);
            double sway = Math.sin(b * 0.9 - t * 12.0) * 4.0 * norm;
            int px = PixelDraw.snap(x + dir.dx() * dist + (vertical ? sway : 0));
            int py = PixelDraw.snap(y + dir.dy() * dist + (!vertical ? sway : 0));
            int cross = Math.max(s * 4, PixelDraw.snap(halfSpan * 2));
            int along = Math.max(s * 5, PixelDraw.snap(step * 1.25));
            g.setColor(norm < 0.72 ? STEAM_MID : STEAM_OUTER);
            if (vertical) {
                g.fillRect(px - cross / 2, py - along / 2, cross, along);
            } else {
                g.fillRect(px - along / 2, py - cross / 2, along, cross);
            }
        }

        // 3.ª pasada: venas internas brillantes de presión saliendo de la boquilla.
        g.setColor(STEAM_CORE);
        for (int b = 0; b < bands; b++) {
            double dist = ((b * step + scroll * 1.6) % (length * 0.88));
            double norm = dist / length;
            double offset = (((b % 3) - 1) * 4.0) * (0.4 + norm * 0.7);
            int px = PixelDraw.snap(x + dir.dx() * dist + (vertical ? offset : 0));
            int py = PixelDraw.snap(y + dir.dy() * dist + (!vertical ? offset : 0));
            int cross = (norm < 0.4 ? 3 : 2) * s;
            int along = (norm < 0.5 ? 5 : 4) * s;
            if (vertical) {
                g.fillRect(px - cross / 2, py - along / 2, cross, along);
            } else {
                g.fillRect(px - along / 2, py - cross / 2, along, cross);
            }
        }
    }
}
