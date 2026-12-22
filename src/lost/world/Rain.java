package lost.world;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

import lost.level.Level;

/**
 * La lluvia de los tramos a la intemperie ({@code lluvia} en el nivel),
 * inclinada por el viento. Es solo dibujo: cada gota y cada salpicadura salen
 * de una cuenta a partir del reloj y de su índice, sin guardar estado.
 * <p>
 * Tres capas de profundidad (neblina lejana fina, lluvia media y gotas cercanas)
 * más pequeñas salpicaduras sobre los bordes superiores expuestos de los sólidos
 * bajo la lluvia.
 */
final class Rain {

    /** Gotas por capa en toda la pantalla. */
    private static final int[] DROPS = { 80, 90, 70 };
    /** Por capa: velocidad de caída (px/s), largo del trazo, ancho, parallax y color. */
    private static final double[] FALL = { 680, 960, 1420 };
    private static final int[] LENGTH = { 10, 16, 26 };
    private static final int[] WIDTH = { 1, 1, 2 };
    private static final double[] PARALLAX = { 0.42, 0.72, 1.0 };
    private static final Color[] COLORS = {
        new Color(145, 165, 215, 42),
        new Color(170, 190, 232, 68),
        new Color(200, 216, 248, 96),
    };
    private static final Color SPLASH_BRIGHT = new Color(210, 226, 255, 130);
    private static final Color SPLASH_FADE = new Color(170, 195, 238, 70);
    /** Lo que el viento la echa a un lado por cada píxel que cae. */
    private static final double WIND = -0.28;
    /** Alto de cada escalón del trazo. */
    private static final int SEGMENT = 6;

    /** Franja horizontal bajo la lluvia donde rebotan salpicaduras (coordenadas de mundo). */
    private record SplashEdge(int x0, int x1, int y) {
    }

    private final List<Level.Rain> zones;
    private final List<SplashEdge> splashEdges;
    private final int viewWidth;
    private final int viewHeight;

    Rain(List<Level.Rain> zones, int viewWidth, int viewHeight) {
        this(zones, List.of(), viewWidth, viewHeight);
    }

    Rain(List<Level.Rain> zones, List<Level.Block> blocks, int viewWidth, int viewHeight) {
        this.zones = zones;
        this.viewWidth = viewWidth;
        this.viewHeight = viewHeight;
        this.splashEdges = collectSplashEdges(zones, blocks);
    }

    /** Precalcula qué caras superiores de suelos y plataformas quedan bajo la lluvia. */
    private static List<SplashEdge> collectSplashEdges(List<Level.Rain> zones, List<Level.Block> blocks) {
        if (zones.isEmpty() || blocks.isEmpty()) {
            return List.of();
        }
        List<SplashEdge> edges = new ArrayList<>();
        for (Level.Block b : blocks) {
            if (b.material() == Level.Material.INVISIBLE || b.material() == Level.Material.CEILING) {
                continue;
            }
            Rectangle2D.Double r = b.box();
            if (r.width < 32) {
                continue;
            }
            for (Level.Rain z : zones) {
                int x0 = (int) Math.max(r.x + 4, z.fromX());
                int x1 = (int) Math.min(r.getMaxX() - 4, z.toX());
                if (x1 - x0 >= 24) {
                    edges.add(new SplashEdge(x0, x1, (int) r.y));
                }
            }
        }
        return edges;
    }

    /** Pinta la lluvia de los tramos que se ven, en coordenadas de pantalla. */
    void render(Graphics2D g, int camX, int camY, double clock) {
        for (Level.Rain zone : zones) {
            int left = (int) Math.max(0, zone.fromX() - camX);
            int right = (int) Math.min(viewWidth, zone.toX() - camX);
            if (right > left) {
                Graphics2D clip = (Graphics2D) g.create();
                clip.clipRect(left, 0, right - left, viewHeight);
                renderDrops(clip, camX, camY, clock);
                renderSplashes(clip, camX, camY, clock);
                clip.dispose();
            }
        }
    }

    /** Las gotas de toda la pantalla, sin mirar tramos (para un plano de cinemática). */
    void renderDrops(Graphics2D g, int camX, int camY, double clock) {
        for (int layer = 0; layer < FALL.length; layer++) {
            g.setColor(COLORS[layer]);
            int length = LENGTH[layer];
            int w = WIDTH[layer];
            int drops = DROPS[layer];
            int spanX = viewWidth + 2 * length;
            int spanY = viewHeight + 2 * length;
            for (int i = 0; i < drops; i++) {
                // Números primos: repartidas sin que se note el patrón.
                double fallen = (i * 7919 + layer * 313) % spanY + FALL[layer] * (1 + i % 5 * 0.05) * clock;
                double x = (i * 5171 + layer * 977) % spanX + fallen * WIND - camX * PARALLAX[layer];
                double y = fallen - camY * PARALLAX[layer];
                int sx = (int) (x - Math.floor(x / spanX) * spanX) - length;
                int sy = (int) (y - Math.floor(y / spanY) * spanY) - length;
                // Escalones nítidos de pixel art; fillRect cuesta mucho menos que drawLine.
                for (int k = 0; k < length; k += SEGMENT) {
                    g.fillRect((int) (sx + k * WIND), sy + k, w, SEGMENT);
                }
            }
        }
    }

    /** Pequeñas salpicaduras sobre plataformas y suelos expuestos a la lluvia. */
    private void renderSplashes(Graphics2D g, int camX, int camY, double clock) {
        if (splashEdges.isEmpty()) {
            return;
        }
        int tick = (int) (clock * 14);
        for (int e = 0; e < splashEdges.size(); e++) {
            SplashEdge edge = splashEdges.get(e);
            int sy = edge.y - camY;
            if (sy < 0 || sy > viewHeight + 6) {
                continue;
            }
            int vx0 = Math.max(0, edge.x0 - camX);
            int vx1 = Math.min(viewWidth, edge.x1 - camX);
            if (vx1 - vx0 < 20) {
                continue;
            }
            // Una salpicadura determinista cada ~96 px de superficie visible.
            int slots = Math.max(1, (edge.x1 - edge.x0) / 96);
            for (int s = 0; s < slots; s++) {
                int phase = (tick + e * 7 + s * 13) % 9;
                if (phase > 2) {
                    continue;
                }
                int hash = Math.abs((e * 3571 + s * 1997 + (tick / 9) * 811) % Math.max(1, edge.x1 - edge.x0 - 8));
                int sx = edge.x0 + 4 + hash - camX;
                if (sx < vx0 || sx > vx1) {
                    continue;
                }
                if (phase == 0) {
                    g.setColor(SPLASH_BRIGHT);
                    g.fillRect(sx, sy - 2, 2, 2);
                } else if (phase == 1) {
                    g.setColor(SPLASH_BRIGHT);
                    g.fillRect(sx - 2, sy - 3, 2, 2);
                    g.fillRect(sx + 2, sy - 3, 2, 2);
                } else {
                    g.setColor(SPLASH_FADE);
                    g.fillRect(sx - 4, sy - 2, 2, 1);
                    g.fillRect(sx + 4, sy - 2, 2, 1);
                }
            }
        }
    }
}
