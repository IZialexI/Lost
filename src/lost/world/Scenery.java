package lost.world;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.TexturePaint;
import java.awt.Transparency;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import lost.level.Level;

/**
 * El escenario de un nivel en cuatro capas, de atrás adelante:
 * <ol>
 *   <li><b>Fondo lejano</b> (parallax 0,15 en horizontal y 0,10 en vertical):
 *       la ciudad de noche o la cima sobre las nubes, con dos carriles de tráfico aéreo.</li>
 *   <li><b>Fondo profundo</b> (parallax 0,30 en horizontal y 0,25 en vertical, opcional por tramo):
 *       arquitectura interior lejana (pasarelas, filas de racks, estanterías, torres vecinas).</li>
 *   <li><b>Fondo medio</b> (parallax 0,50): la estructura de cada tramo con identidad propia.
 *       Se recorta al tramo: lo que se ve detrás de cada sala es lo de esa sala.</li>
 *   <li><b>Capa de juego</b> (1,0): sólidos con texturas propias de su zona, remates metálicos,
 *       tiras de neón segmentadas en bordes agarrables (acero si no), y decorado sin colisión.</li>
 * </ol>
 * Los dibujos son pixel art estricto a escala 2 ({@code SCALE = 2}: cada píxel de arte son
 * 2×2 de pantalla, el mismo grano que los personajes y efectos) de {@code res/escenarios/},
 * ampliados ×2 con vecino más cercano una sola vez al cargarlos en formato rápido.
 */
final class Scenery {

    /** Grano único del juego: 1 píxel de arte = 2×2 píxeles de pantalla. */
    static final int SCALE = 2;
    private static final double FAR_PARALLAX_X = 0.15;
    private static final double FAR_PARALLAX_Y = 0.10;
    private static final double DEEP_PARALLAX_X = 0.30;
    private static final double DEEP_PARALLAX_Y = 0.25;
    private static final double MID_PARALLAX = 0.50;
    /** Lo que se ve de suelo bajo los pies en una pantalla fija (la franja del HUD de botones). */
    private static final int FLOOR_BAND = 60;
    /** Alto de la franja de superficie de los suelos (la chapa de arriba). */
    private static final int SURFACE_HEIGHT = 32;

    /** Color del cielo de arriba: rellena lo que el fondo lejano no tapa. */
    private static final Color SKY = new Color(8, 10, 22);
    private static final Color NEON = new Color(80, 240, 255);
    private static final Color NEON_WALL = new Color(255, 70, 200);
    private static final Color NEON_GLOW = new Color(80, 240, 255, 34);
    private static final Color NEON_WALL_GLOW = new Color(255, 70, 200, 30);
    private static final Color NEON_DARK = new Color(36, 130, 152);
    private static final Color NEON_DIM = new Color(24, 82, 102);
    /** Borde que no se agarra: acero apagado, sin neón. */
    private static final Color STEEL = new Color(118, 124, 148);
    private static final Color STEEL_DARK = new Color(64, 68, 86);
    private static final Color DECK_SHADOW = new Color(10, 12, 22);
    private static final Color VEHICLE = new Color(255, 214, 156);
    private static final Color VEHICLE_TAIL = new Color(255, 74, 122);
    private static final Color VEHICLE_FAR = new Color(165, 204, 240);
    private static final Color VEHICLE_FAR_TAIL = new Color(80, 185, 220);

    /** Vehículos aéreos del fondo: altura (fracción), velocidad (px/s), desfase y carril (0 lejano, 1 medio). */
    private static final double[][] VEHICLES = {
        { 0.30,  34,  300, 0 }, { 0.37, -42, 1100, 0 }, { 0.44,  52, 1700, 0 },
        { 0.42,  68,    0, 1 }, { 0.49, -54,  520, 1 }, { 0.36,  86,  940, 1 }, { 0.56, -74, 1420, 1 },
    };

    private static final Map<String, BufferedImage> CACHE = new HashMap<>();
    private static final Map<String, TileSet> TILE_CACHE = new HashMap<>();

    /** Juego completo de texturas de los sólidos para una familia de zona. */
    private record TileSet(BufferedImage floor, BufferedImage fill, BufferedImage wall,
            BufferedImage platform, BufferedImage ceiling) {
    }

    private final Level level;
    private final int viewWidth;
    private final int viewHeight;
    private final BufferedImage far;
    private final String[] resolvedThemes;
    private final BufferedImage[] deeps;
    private final boolean[] deepOpaque;
    private final BufferedImage[] mids;
    private final BufferedImage[] decor;
    /** Qué bordes de cada sólido quedan al aire: se calcula la primera vez que se ve. */
    private final Map<Rectangle2D.Double, boolean[]> exposed = new IdentityHashMap<>();
    /** Tema y texturas asignados a cada sólido según su posición en el nivel. */
    private final Map<Rectangle2D.Double, SceneryTheme> solidThemes = new IdentityHashMap<>();
    private final Map<Rectangle2D.Double, TileSet> solidTiles = new IdentityHashMap<>();

    Scenery(Level level, int viewWidth, int viewHeight) {
        this.level = level;
        this.viewWidth = viewWidth;
        this.viewHeight = viewHeight;
        this.far = load("lejano_" + level.far());
        int n = level.backdrops().size();
        this.resolvedThemes = new String[n];
        this.deeps = new BufferedImage[n];
        this.deepOpaque = new boolean[n];
        this.mids = new BufferedImage[n];
        for (int i = 0; i < n; i++) {
            String theme = SceneryTheme.resolveTheme(level, level.backdrops().get(i).theme());
            resolvedThemes[i] = theme;
            mids[i] = hasResource("medio_" + theme) ? load("medio_" + theme)
                    : load("medio_" + level.backdrops().get(i).theme());
            if (hasResource("profundo_" + theme)) {
                deeps[i] = load("profundo_" + theme);
                deepOpaque[i] = !deeps[i].getColorModel().hasAlpha();
            }
        }
        this.decor = new BufferedImage[level.decor().size()];
        for (int i = 0; i < decor.length; i++) {
            decor[i] = load("deco_" + level.decor().get(i).type());
        }
    }

    /** Tema resuelto del tramo {@code i} (útil para pruebas de cobertura). */
    String resolvedTheme(int backdropIndex) {
        return resolvedThemes[backdropIndex];
    }

    /** ¿Tiene capa profunda de parallax el tramo {@code i}? */
    boolean hasDeepLayer(int backdropIndex) {
        return deeps[backdropIndex] != null;
    }

    /**
     * Las capas de fondo (lejano, profundo y medio), en coordenadas de pantalla,
     * alineadas a la rejilla de 2×2 para que el grano sea uniforme.
     */
    void renderBackground(Graphics2D g, int camX, int camY, int shakeX, int shakeY, double clock) {
        int margin = ((int) Math.ceil(ScreenShake.MAX_OFFSET) + 1) & ~1;
        int leftBound = -margin;
        int rightBound = viewWidth + margin;
        int sx = shakeX & ~1;
        int sy = shakeY & ~1;

        if (!fullyCoveredByOpaqueDeep(camX, sx, leftBound, rightBound)) {
            g.setColor(SKY);
            g.fillRect(leftBound, -margin, viewWidth + 2 * margin, viewHeight + 2 * margin);

            double maxCamY = Math.max(0, level.height() - viewHeight);
            int farY = (((int) (viewHeight - far.getHeight() + (maxCamY - camY) * FAR_PARALLAX_Y)) & ~1) + sy;
            int farX = (-Math.floorMod(((int) (camX * FAR_PARALLAX_X)) & ~1, far.getWidth())) + sx;
            for (int x = farX - far.getWidth(); x < rightBound; x += far.getWidth()) {
                g.drawImage(far, x, farY, null);
            }
            renderVehicles(g, camX, farY, sx, clock);
        }

        // Profundo (0,30x) y medio (0,50x): un tema por tramo, recortados a lo que ocupa ese tramo en pantalla.
        for (int i = 0; i < mids.length; i++) {
            Level.Backdrop backdrop = level.backdrops().get(i);
            int left = (int) Math.max(leftBound, backdrop.fromX() - camX + sx);
            int right = (int) Math.min(rightBound, backdrop.toX() - camX + sx);
            if (right <= left) {
                continue;
            }
            Graphics2D clip = (Graphics2D) g.create();
            clip.clipRect(left, -margin, right - left, viewHeight + 2 * margin);
            BufferedImage deep = deeps[i];
            if (deep != null) {
                tileLayer(clip, deep, left, right, margin, camX, camY, sx, sy,
                        backdrop, DEEP_PARALLAX_X, DEEP_PARALLAX_Y);
            }
            tileLayer(clip, mids[i], left, right, margin, camX, camY, sx, sy,
                    backdrop, MID_PARALLAX, MID_PARALLAX);
            clip.dispose();
        }
    }

    private boolean fullyCoveredByOpaqueDeep(int camX, int shakeX, int leftBound, int rightBound) {
        for (int i = 0; i < mids.length; i++) {
            if (!deepOpaque[i]) {
                continue;
            }
            Level.Backdrop b = level.backdrops().get(i);
            if (b.fromX() - camX + shakeX <= leftBound && b.toX() - camX + shakeX >= rightBound) {
                return true;
            }
        }
        return false;
    }

    private void tileLayer(Graphics2D g, BufferedImage layer, int left, int right, int margin,
            int camX, int camY, int shakeX, int shakeY, Level.Backdrop backdrop, double px, double py) {
        int lw = layer.getWidth();
        int lh = layer.getHeight();
        int ox = -Math.floorMod(((int) (camX * px)) & ~1, lw) + shakeX;
        int oy = (layerTop(backdrop, lh, camY, py) & ~1) + shakeY;
        for (int y = oy - lh; y < viewHeight + margin; y += lh) {
            if (y + lh <= -margin) {
                continue;
            }
            for (int x = ox - lw; x < right; x += lw) {
                if (x + lw > left) {
                    g.drawImage(layer, x, y, null);
                }
            }
        }
    }

    /** Dónde empieza (arriba) la primera repetición de una capa de fondo, apoyada en el suelo del tramo. */
    private int layerTop(Level.Backdrop backdrop, int layerHeight, int camY, double parallaxY) {
        double restingCamY = backdrop.floorY() - (viewHeight - FLOOR_BAND);
        double top = viewHeight - FLOOR_BAND - layerHeight + (restingCamY - camY) * parallaxY;
        return -Math.floorMod((int) -top, layerHeight);
    }

    /** Lucecitas que cruzan la ciudad en dos profundidades, en bloques de 2×2. */
    private void renderVehicles(Graphics2D g, int camX, int farY, int shakeX, double clock) {
        int span = viewWidth + 240;
        for (double[] vehicle : VEHICLES) {
            boolean nearLane = vehicle[3] > 0.5;
            double parallax = nearLane ? FAR_PARALLAX_X * 1.15 : FAR_PARALLAX_X * 0.9;
            int x = (Math.floorMod((int) (vehicle[2] + vehicle[1] * clock - camX * parallax), span) - 120 + shakeX) & ~1;
            int y = (farY + (int) (far.getHeight() * vehicle[0])) & ~1;
            int back = vehicle[1] > 0 ? -1 : 1;
            if (nearLane) {
                g.setColor(VEHICLE_TAIL);
                g.fillRect(x + back * 6, y, 4, 2);
                g.setColor(VEHICLE);
                g.fillRect(x, y, 4, 2);
            } else {
                g.setColor(VEHICLE_FAR_TAIL);
                g.fillRect(x + back * 4, y, 2, 2);
                g.setColor(VEHICLE_FAR);
                g.fillRect(x, y, 2, 2);
            }
        }
    }

    /**
     * Los sólidos con la textura de su zona y sus remates/bordes, en coordenadas del nivel.
     * Solo los que se ven.
     */
    void renderSolids(Graphics2D g, List<Rectangle2D.Double> solids, Map<Rectangle2D.Double, Level.Material> materials,
            World world, Camera camera) {
        int margin = ((int) Math.ceil(ScreenShake.MAX_OFFSET) + 1) & ~1;
        for (Rectangle2D.Double solid : solids) {
            Level.Material material = materials.getOrDefault(solid, guess(solid));
            if (material == Level.Material.INVISIBLE || !camera.sees(solid, margin)) {
                continue;
            }
            SceneryTheme theme = solidThemes.computeIfAbsent(solid, s -> SceneryTheme.at(level, s.getCenterX()));
            TileSet tiles = solidTiles.computeIfAbsent(solid, s -> tilesFor(theme.textureFamily()));
            Rectangle area = new Rectangle(
                    solid.x <= 0 ? -margin : (int) solid.x,
                    solid.y <= 0 ? -margin : (int) solid.y, 0, 0);
            area.width = (solid.getMaxX() >= level.width() ? (int) level.width() + margin : (int) solid.getMaxX()) - area.x;
            area.height = (solid.getMaxY() >= level.height() ? (int) level.height() + margin : (int) solid.getMaxY()) - area.y;
            paintBody(g, solid, area, material, tiles);
            paintEdges(g, solid, material, world.isGrabbable(solid), solids, theme);
        }
    }

    /** La textura, anclada a la rejilla del nivel (o al borde de arriba, la superficie) para que todo case. */
    private void paintBody(Graphics2D g, Rectangle2D.Double solid, Rectangle area, Level.Material material, TileSet tiles) {
        switch (material) {
            case FLOOR -> {
                fillTexture(g, tiles.fill, area, 0, 0);
                int surfaceH = Math.min(SURFACE_HEIGHT, area.height);
                fillTexture(g, tiles.floor, new Rectangle(area.x, (int) solid.y, area.width, surfaceH), 0, (int) solid.y);
                if (area.height > SURFACE_HEIGHT + 4) {
                    g.setColor(DECK_SHADOW);
                    g.fillRect(area.x, (int) solid.y + SURFACE_HEIGHT, area.width, 4);
                }
            }
            case WALL -> {
                fillTexture(g, tiles.wall, area, (int) solid.x, 0);
                if (solid.width > 2 * tiles.wall.getWidth()) {
                    fillTexture(g, tiles.floor, new Rectangle(area.x, (int) solid.y, area.width, Math.min(SURFACE_HEIGHT, area.height)),
                            0, (int) solid.y);
                    if (area.height > SURFACE_HEIGHT + 4) {
                        g.setColor(DECK_SHADOW);
                        g.fillRect(area.x, (int) solid.y + SURFACE_HEIGHT, area.width, 4);
                    }
                }
            }
            case PLATFORM -> fillTexture(g, tiles.platform, area, 0, (int) solid.y);
            case CEILING -> fillTexture(g, tiles.ceiling, area, 0, 0);
            case INVISIBLE -> {
            }
        }
    }

    private static void fillTexture(Graphics2D g, BufferedImage texture, Rectangle area, int anchorX, int anchorY) {
        g.setPaint(new TexturePaint(texture, new Rectangle(anchorX, anchorY, texture.getWidth(), texture.getHeight())));
        g.fill(area);
    }

    /** Bordes al aire y remates arquitectónicos en múltiplos de 2 px (grano 2×2). */
    private void paintEdges(Graphics2D g, Rectangle2D.Double solid, Level.Material material, boolean grabbable,
            List<Rectangle2D.Double> solids, SceneryTheme theme) {
        boolean[] open = exposed.computeIfAbsent(solid, s -> exposure(s, solids));
        int x = (int) solid.x;
        int y = (int) solid.y;
        int w = (int) solid.width;
        int h = (int) solid.height;

        if (material == Level.Material.PLATFORM) {
            paintPlatformTrim(g, x, y, w, h, open, theme);
        }

        if (open[0] && material != Level.Material.CEILING) {
            edge(g, x, y, w, 2, grabbable ? NEON : STEEL, grabbable ? NEON_GLOW : null, x, y - 4, w, 4);
            g.setColor(theme.bracketHighlight());
            g.fillRect(x, y + 2, w, 2);
        }
        if (open[1]) {
            Color color = material == Level.Material.CEILING ? NEON_DARK : NEON_DIM;
            edge(g, x, y + h - 2, w, 2, grabbable ? color : STEEL_DARK, null, 0, 0, 0, 0);
        }
        if (material == Level.Material.WALL) {
            if (open[2]) {
                edge(g, x, y, 2, h, grabbable ? NEON_WALL : STEEL, grabbable ? NEON_WALL_GLOW : null, x - 4, y, 4, h);
                paintWallBrackets(g, x, y, h, theme);
            }
            if (open[3]) {
                edge(g, x + w - 2, y, 2, h, grabbable ? NEON_WALL : STEEL, grabbable ? NEON_WALL_GLOW : null, x + w, y, 4, h);
                paintWallBrackets(g, x + w - 2, y, h, theme);
            }
        }
    }

    /** Escuadras en los extremos y costillas en el canto inferior de las plataformas (rejilla 2×2). */
    private static void paintPlatformTrim(Graphics2D g, int x, int y, int w, int h, boolean[] open, SceneryTheme theme) {
        if (w < 24 || h < 12) {
            return;
        }
        if (open[2]) {
            g.setColor(theme.bracketColor());
            g.fillRect(x, y + 2, 6, h - 2);
            g.setColor(theme.bracketHighlight());
            g.fillRect(x, y + 2, 2, h - 2);
            g.fillRect(x + 2, y + 6, 2, 2);
            g.fillRect(x + 2, y + h - 6, 2, 2);
        }
        if (open[3]) {
            g.setColor(theme.bracketColor());
            g.fillRect(x + w - 6, y + 2, 6, h - 2);
            g.setColor(theme.bracketHighlight());
            g.fillRect(x + w - 2, y + 2, 2, h - 2);
            g.fillRect(x + w - 4, y + 6, 2, 2);
            g.fillRect(x + w - 4, y + h - 6, 2, 2);
        }
        if (open[1]) {
            g.setColor(theme.undersideColor());
            g.fillRect(x + 4, y + h, Math.max(0, w - 8), 2);
            g.setColor(theme.bracketColor());
            for (int rx = x + 28; rx < x + w - 24; rx += 64) {
                g.fillRect(rx, y + h, 8, 4);
                g.setColor(theme.bracketHighlight());
                g.fillRect(rx + 2, y + h, 4, 2);
                g.setColor(theme.bracketColor());
            }
        }
    }

    /** Grapas metálicas sobre las tiras de pared (bloques 2×6). */
    private static void paintWallBrackets(Graphics2D g, int x, int y, int h, SceneryTheme theme) {
        g.setColor(theme.bracketColor());
        for (int by = y + 28; by < y + h - 20; by += 64) {
            g.fillRect(x, by, 2, 6);
        }
    }

    private static void edge(Graphics2D g, int x, int y, int w, int h, Color line, Color glow,
            int gx, int gy, int gw, int gh) {
        if (glow != null) {
            g.setColor(glow);
            g.fillRect(gx, gy, gw, gh);
        }
        g.setColor(line);
        g.fillRect(x, y, w, h);
    }

    /** Arriba, abajo, izquierda y derecha: ¿queda al aire el centro de ese borde, o lo tapa otro sólido? */
    private static boolean[] exposure(Rectangle2D.Double solid, List<Rectangle2D.Double> solids) {
        double cx = solid.getCenterX();
        double cy = solid.getCenterY();
        return new boolean[] {
            free(solid, cx, solid.y - 1, solids),
            free(solid, cx, solid.getMaxY() + 1, solids),
            free(solid, solid.x - 1, cy, solids),
            free(solid, solid.getMaxX() + 1, cy, solids),
        };
    }

    private static boolean free(Rectangle2D.Double self, double x, double y, List<Rectangle2D.Double> solids) {
        for (Rectangle2D.Double other : solids) {
            if (other != self && other.contains(x, y)) {
                return false;
            }
        }
        return true;
    }

    /** El decorado de la capa de juego, alineado a la rejilla de 2×2. */
    void renderDecor(Graphics2D g, Camera camera) {
        for (int i = 0; i < decor.length; i++) {
            Level.Decor item = level.decor().get(i);
            BufferedImage image = decor[i];
            Rectangle2D.Double box = new Rectangle2D.Double(item.x() - image.getWidth() / 2.0, item.feetY() - image.getHeight(),
                    image.getWidth(), image.getHeight());
            if (camera.sees(box, 0)) {
                g.drawImage(image, ((int) box.x) & ~1, ((int) box.y) & ~1, null);
            }
        }
    }

    /** Material de un sólido que no viene del nivel, por su forma (como hace el lector de niveles). */
    private static Level.Material guess(Rectangle2D.Double solid) {
        return solid.height >= World.WALL_MIN_HEIGHT ? Level.Material.WALL
                : solid.height <= 24 ? Level.Material.PLATFORM : Level.Material.FLOOR;
    }

    /** Juego de texturas para una familia, cayendo al base si alguna no existe aún. */
    private static TileSet tilesFor(String family) {
        return TILE_CACHE.computeIfAbsent(family, fam -> new TileSet(
                loadMaterial(fam, "suelo"),
                loadMaterial(fam, "relleno"),
                loadMaterial(fam, "pared"),
                loadMaterial(fam, "plataforma"),
                loadMaterial(fam, "techo")));
    }

    private static BufferedImage loadMaterial(String family, String material) {
        if (!"base".equals(family)) {
            String specific = "tex_" + family + "_" + material;
            if (hasResource(specific)) {
                return load(specific);
            }
        }
        return load("tex_" + material);
    }

    /** Un dibujo suelto de {@code res/escenarios/}, ya ampliado ×2: cinemáticas, escondites y conductos. */
    static BufferedImage image(String name) {
        return load(name);
    }

    /** Comprueba si existe {@code res/escenarios/<name>.png} en el classpath. */
    static boolean hasResource(String name) {
        return Scenery.class.getResource("/escenarios/" + name + ".png") != null;
    }

    /** Carga {@code res/escenarios/<name>.png} ampliado ×2 con vecino más cercano en formato rápido. */
    private static BufferedImage load(String name) {
        return CACHE.computeIfAbsent(name, Scenery::read);
    }

    private static BufferedImage read(String name) {
        String path = "/escenarios/" + name + ".png";
        try (InputStream in = Scenery.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalArgumentException("No existe " + path);
            }
            BufferedImage art = ImageIO.read(in);
            boolean opaque = !art.getColorModel().hasAlpha();
            BufferedImage out = compatible(art.getWidth() * SCALE, art.getHeight() * SCALE, opaque);
            Graphics2D g = out.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.drawImage(art, 0, 0, out.getWidth(), out.getHeight(), null);
            g.dispose();
            return out;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Imagen en el formato más rápido: en pantalla, compatible con la GPU; sin pantalla
     * (pruebas / render en memoria), RGB si es opaca (copia directa sin mezcla) y ARGB
     * premultiplicada si lleva transparencia (mucho más rápida al mezclar por software).
     */
    private static BufferedImage compatible(int width, int height, boolean opaque) {
        if (GraphicsEnvironment.isHeadless()) {
            return new BufferedImage(width, height, opaque ? BufferedImage.TYPE_INT_RGB : BufferedImage.TYPE_INT_ARGB_PRE);
        }
        return GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration()
                .createCompatibleImage(width, height, opaque ? Transparency.OPAQUE : Transparency.TRANSLUCENT);
    }
}
