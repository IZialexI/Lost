package lost.world;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import lost.level.Level;
import lost.sprite.SegmentTrack.Segment;

/**
 * Coordina todas las piezas interactivas de escenario del nivel: coberturas
 * bajas ({@link Cover}), cristales rompibles ({@link BreakableGlass}), objetos
 * de combate ({@link CombatProp}) y, en la siguiente fase, los peligros cíclicos.
 * <p>
 * Mantiene {@link World} ligero: si el nivel no declara ninguna pieza
 * interactiva, {@link #empty} evita cualquier trabajo adicional por fotograma.
 * Incluye un pool fijo de esquirlas de cristal y aros de descarga en pixel art
 * {@code 2×2} (sin reservas por fotograma).
 */
final class LevelInteractive {

    private static final int SHARD_CAPACITY = 64;
    private static final int RING_CAPACITY = 12;
    private static final double SHARD_GRAVITY = 1400;
    private static final double RING_TIME = 0.34;

    private static final Color[] SHARD_COLORS = {
        new Color(148, 234, 255),
        new Color(224, 250, 255),
        new Color(72, 188, 226)
    };
    private static final Color ENERGY_RING_OUTER = new Color(255, 146, 48);
    private static final Color ENERGY_RING_CORE = new Color(255, 240, 176);
    private static final Color PULSE_RING_OUTER = new Color(68, 212, 255);
    private static final Color PULSE_RING_CORE = new Color(224, 250, 255);

    private final List<Cover> covers = new ArrayList<>();
    private final List<BreakableGlass> glasses = new ArrayList<>();
    private final List<CombatProp> props = new ArrayList<>();
    private final List<LaserHazard> lasers = new ArrayList<>();
    private final List<ElectricFloor> electricFloors = new ArrayList<>();
    private final List<SteamJet> steamJets = new ArrayList<>();
    private final boolean empty;

    // Pool fijo de esquirlas de cristal pixel art 2×2.
    private final double[] sx = new double[SHARD_CAPACITY];
    private final double[] sy = new double[SHARD_CAPACITY];
    private final double[] svx = new double[SHARD_CAPACITY];
    private final double[] svy = new double[SHARD_CAPACITY];
    private final double[] sLife = new double[SHARD_CAPACITY];
    private final byte[] sColor = new byte[SHARD_CAPACITY];
    private final byte[] sSize = new byte[SHARD_CAPACITY];
    private int shardCursor;

    // Pool fijo de ondas de descarga de los nodos de combate.
    private final double[] rx = new double[RING_CAPACITY];
    private final double[] ry = new double[RING_CAPACITY];
    private final double[] rRadius = new double[RING_CAPACITY];
    private final double[] rAge = new double[RING_CAPACITY];
    private final boolean[] rPulse = new boolean[RING_CAPACITY];
    private int ringCursor;

    private final Random random = new Random(20261222L);

    LevelInteractive(Level level, List<Rectangle2D.Double> solids,
            Map<Rectangle2D.Double, Level.Material> materials,
            Set<Rectangle2D.Double> notGrabbable,
            Set<Rectangle2D.Double> transparentSolids) {
        for (Level.Cover data : level.covers()) {
            Cover cover = new Cover(data);
            covers.add(cover);
            solids.add(cover.box());
            materials.put(cover.box(), Level.Material.INVISIBLE);
            notGrabbable.add(cover.box());
        }
        for (Level.Glass data : level.glasses()) {
            BreakableGlass glass = new BreakableGlass(data);
            glasses.add(glass);
            solids.add(glass.box());
            materials.put(glass.box(), Level.Material.INVISIBLE);
            notGrabbable.add(glass.box());
            transparentSolids.add(glass.box());
        }
        for (Level.CombatNode data : level.nodes()) {
            CombatProp prop = new CombatProp(data);
            props.add(prop);
            solids.add(prop.box());
            materials.put(prop.box(), Level.Material.INVISIBLE);
            notGrabbable.add(prop.box());
        }
        for (Level.Laser data : level.lasers()) {
            lasers.add(new LaserHazard(data));
        }
        for (Level.ElectricFloor data : level.electricFloors()) {
            electricFloors.add(new ElectricFloor(data));
        }
        for (Level.SteamJet data : level.steamJets()) {
            steamJets.add(new SteamJet(data));
        }
        this.empty = covers.isEmpty() && glasses.isEmpty() && props.isEmpty()
                && lasers.isEmpty() && electricFloors.isEmpty() && steamJets.isEmpty();
    }

    boolean isEmpty() {
        return empty;
    }

    List<Cover> covers() {
        return covers;
    }

    List<BreakableGlass> glasses() {
        return glasses;
    }

    List<CombatProp> props() {
        return props;
    }

    List<LaserHazard> lasers() {
        return lasers;
    }

    List<ElectricFloor> electricFloors() {
        return electricFloors;
    }

    List<SteamJet> steamJets() {
        return steamJets;
    }

    /** ¿Algún chorro de vapor activo corta la línea de visión entre dos puntos? */
    boolean blocksSight(double x1, double y1, double x2, double y2) {
        if (steamJets.isEmpty()) {
            return false;
        }
        for (SteamJet jet : steamJets) {
            if (jet.isActive() && jet.plume().intersectsLine(x1, y1, x2, y2)) {
                return true;
            }
        }
        return false;
    }

    /** Acorta un rayo de visión (conos enemigos) contra chorros de vapor activos. */
    double clipRayLength(double x, double y, double dx, double dy, double best) {
        if (steamJets.isEmpty()) {
            return best;
        }
        for (SteamJet jet : steamJets) {
            if (!jet.isActive()) {
                continue;
            }
            Rectangle2D.Double s = jet.plume();
            if (s.x > x + best || s.x + s.width < x - best || s.y > y + best || s.y + s.height < y - best) {
                continue;
            }
            double tMin = 0;
            double tMax = best;
            double[][] axes = { { x, dx, s.x, s.getMaxX() }, { y, dy, s.y, s.getMaxY() } };
            boolean misses = false;
            for (double[] a : axes) {
                if (Math.abs(a[1]) < 1e-9) {
                    if (a[0] < a[2] || a[0] > a[3]) {
                        misses = true;
                    }
                    continue;
                }
                double t1 = (a[2] - a[0]) / a[1];
                double t2 = (a[3] - a[0]) / a[1];
                tMin = Math.max(tMin, Math.min(t1, t2));
                tMax = Math.min(tMax, Math.max(t1, t2));
            }
            if (!misses && tMin <= tMax) {
                best = tMin;
            }
        }
        return best;
    }

    /**
     * Antes de mover a los jugadores: si alguien está haciendo dash (normal o especial)
     * hacia un cristal rompible, lo rompe en el instante del contacto para atravesarlo
     * sin perder impulso.
     */
    void beforePlayersUpdate(World world, List<Player> players, double dt) {
        if (empty || glasses.isEmpty()) {
            return;
        }
        for (int i = 0; i < players.size(); i++) {
            Player player = players.get(i);
            if (!player.isAlive() || (!player.isDashing() && !player.isSpecialDashing())) {
                continue;
            }
            double nextX = player.x + player.vx * dt;
            double nextY = player.y + player.vy * dt;
            double minX = Math.min(player.x, nextX) - 4;
            double minY = Math.min(player.y, nextY) - 2;
            double maxX = Math.max(player.x + player.width, nextX + player.width) + 4;
            double maxY = Math.max(player.y + player.height, nextY + player.height) + 2;
            Rectangle2D.Double probe = new Rectangle2D.Double(minX, minY, maxX - minX, maxY - minY);
            double speed = Math.hypot(player.vx, player.vy);
            double dirX = speed > 1 ? player.vx / speed : player.facing;
            double dirY = speed > 1 ? player.vy / speed : 0;
            for (BreakableGlass glass : glasses) {
                if (!glass.isBroken() && probe.intersects(glass.box())) {
                    glass.shatter(world, this, dirX, dirY, i);
                }
            }
        }
    }

    /**
     * Barrido de una bala contra cristales, nodos y coberturas: evita que una bala
     * rápida atraviese paneles delgados y dispara sus reacciones específicas.
     *
     * @return {@code true} si la bala chocó con una pieza interactiva y debe destruirse.
     */
    boolean hitBullet(World world, Bullet bullet) {
        if (empty) {
            return false;
        }
        double x0 = bullet.prevX();
        double y0 = bullet.prevY();
        double x1 = bullet.getX();
        double y1 = bullet.getY();
        double speed = Math.hypot(bullet.speedX(), bullet.speedY());
        double dirX = speed > 0 ? bullet.speedX() / speed : 1;
        double dirY = speed > 0 ? bullet.speedY() / speed : 0;

        for (BreakableGlass glass : glasses) {
            if (!glass.isBroken() && segmentHitsBox(x0, y0, x1, y1, glass.box())) {
                glass.shatter(world, this, dirX, dirY, bullet.isReflected() ? 0 : -1);
                return true;
            }
        }
        for (CombatProp prop : props) {
            if (!prop.isSpent() && segmentHitsBox(x0, y0, x1, y1, prop.box())) {
                prop.detonate(world, bullet.isReflected(), bullet.isReflected() ? 0 : -1, props, this);
                return true;
            }
        }
        for (Cover cover : covers) {
            if (segmentHitsBox(x0, y0, x1, y1, cover.box())) {
                cover.onBulletHit((y0 + y1) * 0.5);
                world.effects().impact(x1, y1, bullet.angle());
                return true;
            }
        }
        return false;
    }

    /** La onda expansiva rompe cristales y detona nodos dentro de su área. */
    void onShockwave(World world, Rectangle2D.Double area, int playerIndex) {
        if (empty) {
            return;
        }
        for (BreakableGlass glass : glasses) {
            if (!glass.isBroken() && area.intersects(glass.box())) {
                glass.shatter(world, this, glass.box().getCenterX() >= area.getCenterX() ? 1 : -1, -0.3, playerIndex);
            }
        }
        for (CombatProp prop : props) {
            if (!prop.isSpent() && area.intersects(prop.box())) {
                prop.detonate(world, true, playerIndex, props, this);
            }
        }
    }

    /** Resuelve golpes de jugadores/enemigos contra cristales y nodos, y actualiza partículas/anillos. */
    void update(World world, List<Player> players, List<Enemy> enemies, double dt) {
        if (empty) {
            return;
        }
        for (Cover cover : covers) {
            cover.update(dt);
        }
        resolvePlayerHits(world, players);
        resolveEnemyHits(world, enemies);
        for (CombatProp prop : props) {
            prop.update(world, dt, props, this);
        }
        for (LaserHazard laser : lasers) {
            laser.update(world, players, enemies, dt);
        }
        for (ElectricFloor floor : electricFloors) {
            floor.update(world, players, enemies, dt);
        }
        for (SteamJet jet : steamJets) {
            jet.update(players, enemies, dt);
        }
        updateShards(dt);
        updateRings(dt);
    }

    private void resolvePlayerHits(World world, List<Player> players) {
        for (int i = 0; i < players.size(); i++) {
            Player player = players.get(i);
            if (!player.isAlive()) {
                continue;
            }
            HitGeometry.Sweep weapon = player.weaponSweep();
            boolean piercing = player.isPiercing();
            if (weapon.isEmpty() && !piercing) {
                continue;
            }
            Rectangle2D.Double pBounds = piercing ? expanded(player.bounds(), 6) : null;
            for (BreakableGlass glass : glasses) {
                if (glass.isBroken()) {
                    continue;
                }
                List<Segment> target = HitGeometry.boxAsSegments(glass.box());
                HitGeometry.Contact hit = !weapon.isEmpty()
                        ? HitGeometry.sweepHitsBody(weapon, target, player.facing, 0) : null;
                if (hit != null) {
                    glass.shatter(world, this, hit.dirX(), hit.dirY(), i);
                } else if (pBounds != null && pBounds.intersects(glass.box())) {
                    glass.shatter(world, this, player.facing, 0, i);
                }
            }
            for (CombatProp prop : props) {
                if (prop.isSpent()) {
                    continue;
                }
                List<Segment> target = HitGeometry.boxAsSegments(prop.box());
                HitGeometry.Contact hit = !weapon.isEmpty()
                        ? HitGeometry.sweepHitsBody(weapon, target, player.facing, 0) : null;
                if (hit != null || (pBounds != null && pBounds.intersects(prop.box()))) {
                    prop.detonate(world, true, i, props, this);
                }
            }
        }
    }

    private void resolveEnemyHits(World world, List<Enemy> enemies) {
        for (Enemy enemy : enemies) {
            if (!enemy.isAlive()) {
                continue;
            }
            HitGeometry.Sweep weapon = enemy.weaponSweep();
            boolean thrown = enemy.isThrown();
            if (weapon.isEmpty() && !thrown) {
                continue;
            }
            Rectangle2D.Double eBounds = thrown ? expanded(enemy.bounds(), 6) : null;
            for (BreakableGlass glass : glasses) {
                if (glass.isBroken()) {
                    continue;
                }
                List<Segment> target = HitGeometry.boxAsSegments(glass.box());
                boolean hit = !weapon.isEmpty()
                        && HitGeometry.sweepHitsBody(weapon, target, enemy.facing, 0) != null;
                if (hit || (eBounds != null && eBounds.intersects(glass.box()))) {
                    glass.shatter(world, this, enemy.facing, 0, -1);
                }
            }
            for (CombatProp prop : props) {
                if (prop.isSpent()) {
                    continue;
                }
                List<Segment> target = HitGeometry.boxAsSegments(prop.box());
                boolean hit = !weapon.isEmpty()
                        && HitGeometry.sweepHitsBody(weapon, target, enemy.facing, 0) != null;
                if (hit || (eBounds != null && eBounds.intersects(prop.box()))) {
                    prop.detonate(world, false, -1, props, this);
                }
            }
        }
    }

    void spawnGlassShards(Rectangle2D.Double box, double dirX, double dirY) {
        double baseX = Math.abs(dirX) < 0.1 && Math.abs(dirY) < 0.1 ? 1 : dirX;
        int count = Math.clamp((int) ((box.width + box.height) / 10), 10, 22);
        for (int n = 0; n < count; n++) {
            int i = shardCursor++ % SHARD_CAPACITY;
            sx[i] = box.x + random.nextDouble() * box.width;
            sy[i] = box.y + random.nextDouble() * box.height;
            double speed = 120 + random.nextDouble() * 300;
            svx[i] = baseX * speed + (random.nextDouble() - 0.5) * 180;
            svy[i] = dirY * speed - 90 - random.nextDouble() * 190;
            sLife[i] = 0.45 + random.nextDouble() * 0.4;
            sColor[i] = (byte) random.nextInt(SHARD_COLORS.length);
            sSize[i] = (byte) (1 + random.nextInt(2));
        }
    }

    void spawnBlastRing(double x, double y, double radius, boolean pulse) {
        int i = ringCursor++ % RING_CAPACITY;
        rx[i] = x;
        ry[i] = y;
        rRadius[i] = radius;
        rAge[i] = 0.0001;
        rPulse[i] = pulse;
    }

    private void updateShards(double dt) {
        for (int i = 0; i < SHARD_CAPACITY; i++) {
            if (sLife[i] <= 0) {
                continue;
            }
            sLife[i] -= dt;
            svy[i] += SHARD_GRAVITY * dt;
            sx[i] += svx[i] * dt;
            sy[i] += svy[i] * dt;
        }
    }

    private void updateRings(double dt) {
        for (int i = 0; i < RING_CAPACITY; i++) {
            if (rAge[i] <= 0) {
                continue;
            }
            rAge[i] += dt;
            if (rAge[i] >= RING_TIME) {
                rAge[i] = 0;
            }
        }
    }

    void renderScene(Graphics2D g, Rectangle2D.Double view, double clock) {
        if (empty) {
            return;
        }
        for (Cover cover : covers) {
            cover.render(g, view);
        }
        for (BreakableGlass glass : glasses) {
            glass.render(g, view);
        }
        for (CombatProp prop : props) {
            prop.render(g, view, clock);
        }
        for (LaserHazard laser : lasers) {
            laser.renderScene(g, view);
        }
        for (ElectricFloor floor : electricFloors) {
            floor.renderScene(g, view);
        }
        for (SteamJet jet : steamJets) {
            jet.renderScene(g, view);
        }
    }

    void renderEmissive(Graphics2D g, Rectangle2D.Double view) {
        if (empty) {
            return;
        }
        for (LaserHazard laser : lasers) {
            laser.renderEmissive(g, view);
        }
        for (ElectricFloor floor : electricFloors) {
            floor.renderEmissive(g, view);
        }
        for (SteamJet jet : steamJets) {
            jet.renderEmissive(g, view);
        }
        // Esquirlas brillantes de cristal en bloques 2×2.
        for (int i = 0; i < SHARD_CAPACITY; i++) {
            if (sLife[i] <= 0 || sx[i] < view.x - 20 || sx[i] > view.getMaxX() + 20
                    || sy[i] < view.y - 20 || sy[i] > view.getMaxY() + 20) {
                continue;
            }
            g.setColor(SHARD_COLORS[sColor[i]]);
            PixelDraw.block(g, PixelDraw.cell(sx[i]), PixelDraw.cell(sy[i]), sSize[i]);
        }
        // Aros de descarga de los nodos de combate: octógono escalonado en pixel art 2×2.
        for (int i = 0; i < RING_CAPACITY; i++) {
            if (rAge[i] <= 0) {
                continue;
            }
            double t = rAge[i] / RING_TIME;
            double rad = rRadius[i] * Math.min(1, t * 1.45);
            if (rx[i] + rad < view.x || rx[i] - rad > view.getMaxX()
                    || ry[i] + rad < view.y || ry[i] - rad > view.getMaxY()) {
                continue;
            }
            Color outer = rPulse[i] ? PULSE_RING_OUTER : ENERGY_RING_OUTER;
            Color core = rPulse[i] ? PULSE_RING_CORE : ENERGY_RING_CORE;
            drawPixelRing(g, rx[i], ry[i], rad, outer, t < 0.55 ? 2 : 1);
            if (t < 0.45) {
                drawPixelRing(g, rx[i], ry[i], rad * 0.72, core, 1);
                PixelDraw.cross(g, PixelDraw.cell(rx[i]), PixelDraw.cell(ry[i]), t < 0.2 ? 3 : 2);
            }
        }
    }

    void collectLights(Lighting lighting, Rectangle2D.Double view, double clock) {
        if (empty) {
            return;
        }
        for (CombatProp prop : props) {
            prop.collectLights(lighting, view, clock);
        }
        for (LaserHazard laser : lasers) {
            laser.collectLights(lighting, view);
        }
        for (ElectricFloor floor : electricFloors) {
            floor.collectLights(lighting, view);
        }
        for (SteamJet jet : steamJets) {
            jet.collectLights(lighting, view);
        }
        for (int i = 0; i < RING_CAPACITY; i++) {
            if (rAge[i] > 0) {
                double life = Math.max(0, 1 - rAge[i] / RING_TIME);
                int rgb = rPulse[i] ? 0x48DCFF : 0xFFA03C;
                lighting.addLight(rx[i], ry[i], rRadius[i] * 1.8, rgb, life);
            }
        }
    }

    /** Dibuja un anillo pixel art 2×2 (sin drawOval) mediante 16 segmentos discretos Bresenham. */
    private static void drawPixelRing(Graphics2D g, double cx, double cy, double radius, Color color, int thicknessCells) {
        g.setColor(color);
        int segs = 16;
        double prevX = cx + radius;
        double prevY = cy;
        for (int k = 1; k <= segs; k++) {
            double a = k * (Math.PI * 2 / segs);
            double nx = cx + Math.cos(a) * radius;
            double ny = cy + Math.sin(a) * radius;
            PixelDraw.line(g, prevX, prevY, nx, ny, thicknessCells);
            prevX = nx;
            prevY = ny;
        }
    }

    private static boolean segmentHitsBox(double x0, double y0, double x1, double y1, Rectangle2D.Double box) {
        return box.intersectsLine(x0, y0, x1, y1) || box.contains(x1, y1);
    }

    private static Rectangle2D.Double expanded(Rectangle2D.Double r, double pad) {
        return new Rectangle2D.Double(r.x - pad, r.y - pad, r.width + pad * 2, r.height + pad * 2);
    }
}
