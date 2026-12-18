package juego.world;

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

import juego.level.Level;

/**
 * El escenario de un nivel en tres capas, de atrás adelante:
 * <ol>
 *   <li><b>Fondo lejano</b> (parallax 0,15 en horizontal y 0,1 en vertical):
 *       la ciudad de noche, con vehículos aéreos que cruzan.</li>
 *   <li><b>Fondo medio</b> (parallax 0,5): el interior de la torre, con un
 *       tema por tramo del nivel (oficinas, servidores...). Se recorta al
 *       tramo: lo que se ve detrás de cada sala es lo de esa sala.</li>
 *   <li><b>Capa de juego</b> (1,0): los sólidos con su textura, con tiras de
 *       neón en los bordes que se pueden agarrar (gris si no), y el decorado
 *       sin colisión.</li>
 * </ol>
 * Los dibujos son pixel art de {@code res/escenarios/} (los genera
 * {@code .sim/escenarios/make.py}) y se amplían ×2 una sola vez al cargarlos,
 * a imágenes compatibles con la pantalla: dibujar cada fotograma es solo
 * copiar lo que se ve.
 */
final class Scenery {

    /** Cada píxel de arte son 2×2 de pantalla, como en los personajes. */
    private static final int SCALE = 2;
    private static final double FAR_PARALLAX_X = 0.15;
    private static final double FAR_PARALLAX_Y = 0.1;
    private static final double MID_PARALLAX = 0.5;
    /** Lo que se ve de suelo bajo los pies en una pantalla fija (la franja del HUD de botones). */
    private static final int FLOOR_BAND = 60;
    /** Alto de la franja de superficie de los suelos (la chapa de arriba). */
    private static final int SURFACE_HEIGHT = 32;

    /** Color del cielo de arriba: rellena lo que el fondo lejano no tapa. */
    private static final Color SKY = new Color(7, 6, 18);
    private static final Color NEON = new Color(80, 240, 255);
    private static final Color NEON_WALL = new Color(255, 70, 200);
    private static final Color NEON_GLOW = new Color(80, 240, 255, 38);
    private static final Color NEON_WALL_GLOW = new Color(255, 70, 200, 34);
    /** Borde que no se agarra: acero apagado, sin neón. */
    private static final Color STEEL = new Color(120, 118, 150);
    private static final Color VEHICLE = new Color(255, 210, 150);
    private static final Color VEHICLE_TAIL = new Color(255, 70, 120);

    /** Vehículos aéreos del fondo: altura (fracción del fondo lejano), velocidad (px/s) y desfase. */
    private static final double[][] VEHICLES = {
        { 0.42, 60, 0 }, { 0.48, -45, 500 }, { 0.36, 80, 900 }, { 0.55, -70, 1400 }, { 0.30, 35, 300 },
    };

    private static final Map<String, BufferedImage> CACHE = new HashMap<>();

    private final Level level;
    private final int viewWidth;
    private final int viewHeight;
    private final BufferedImage far;
    private final BufferedImage[] mids;
    private final BufferedImage floor = load("tex_suelo");
    private final BufferedImage fill = load("tex_relleno");
    private final BufferedImage wall = load("tex_pared");
    private final BufferedImage platform = load("tex_plataforma");
    private final BufferedImage ceiling = load("tex_techo");
    private final BufferedImage[] decor;
    /** Qué bordes de cada sólido quedan al aire (no pegados a otro): se calcula la primera vez que se ve. */
    private final Map<Rectangle2D.Double, boolean[]> exposed = new IdentityHashMap<>();

    Scenery(Level level, int viewWidth, int viewHeight) {
        this.level = level;
        this.viewWidth = viewWidth;
        this.viewHeight = viewHeight;
        this.far = load("lejano_" + level.far());
        this.mids = new BufferedImage[level.backdrops().size()];
        for (int i = 0; i < mids.length; i++) {
            mids[i] = load("medio_" + level.backdrops().get(i).theme());
        }
        this.decor = new BufferedImage[level.decor().size()];
        for (int i = 0; i < decor.length; i++) {
            decor[i] = load("deco_" + level.decor().get(i).type());
        }
    }

    /**
     * Las dos capas de fondo, en coordenadas de pantalla.
     *
     * @param camX   esquina de la vista en el nivel.
     * @param shakeX temblor: el fondo tiembla con el resto del mundo.
     * @param clock  segundos de juego, para lo que se mueve solo (los vehículos).
     */
    void renderBackground(Graphics2D g, int camX, int camY, int shakeX, int shakeY, double clock) {
        int margin = (int) Math.ceil(ScreenShake.MAX_OFFSET);
        g.setColor(SKY);
        g.fillRect(-margin, -margin, viewWidth + 2 * margin, viewHeight + 2 * margin);

        // Lejano: abajo del todo cuando la cámara está abajo del nivel, y sube muy poco con ella.
        double maxCamY = Math.max(0, level.height() - viewHeight);
        int farY = (int) (viewHeight - far.getHeight() + (maxCamY - camY) * FAR_PARALLAX_Y) + shakeY;
        int farX = -Math.floorMod((int) (camX * FAR_PARALLAX_X), far.getWidth()) + shakeX;
        for (int x = farX - far.getWidth(); x < viewWidth + margin; x += far.getWidth()) {
            g.drawImage(far, x, farY, null);
        }
        renderVehicles(g, camX, farY, shakeX, clock);

        // Medio: un tema por tramo, recortado a lo que ese tramo ocupa en pantalla.
        for (int i = 0; i < mids.length; i++) {
            Level.Backdrop backdrop = level.backdrops().get(i);
            int left = (int) Math.max(-margin, backdrop.fromX() - camX + shakeX);
            int right = (int) Math.min(viewWidth + margin, backdrop.toX() - camX + shakeX);
            if (right <= left) {
                continue;
            }
            BufferedImage mid = mids[i];
            Graphics2D clip = (Graphics2D) g.create();
            clip.clipRect(left, -margin, right - left, viewHeight + 2 * margin);
            int midX = -Math.floorMod((int) (camX * MID_PARALLAX), mid.getWidth()) + shakeX;
            int midY = midTop(backdrop, mid, camY) + shakeY;
            for (int y = midY - mid.getHeight(); y < viewHeight + margin; y += mid.getHeight()) {
                for (int x = midX - mid.getWidth(); x < viewWidth + margin; x += mid.getWidth()) {
                    if (x + mid.getWidth() > left && x < right) {
                        clip.drawImage(mid, x, y, null);
                    }
                }
            }
            clip.dispose();
        }
    }

    /**
     * Dónde empieza (arriba) la primera repetición del fondo medio. Se
     * repite en vertical, alineado para que, con el suelo del tramo abajo de
     * la pantalla, una planta del fondo apoye en él; con la cámara más arriba
     * o más abajo, se desplaza a la mitad de velocidad (parallax).
     */
    private int midTop(Level.Backdrop backdrop, BufferedImage mid, int camY) {
        double restingCamY = backdrop.floorY() - (viewHeight - FLOOR_BAND);
        double top = viewHeight - FLOOR_BAND - mid.getHeight() + (restingCamY - camY) * MID_PARALLAX;
        return -Math.floorMod((int) -top, mid.getHeight());
    }

    /** Lucecitas que cruzan la ciudad a lo lejos, con su piloto de cola. Van con el fondo lejano. */
    private void renderVehicles(Graphics2D g, int camX, int farY, int shakeX, double clock) {
        int span = viewWidth + 200;
        for (double[] vehicle : VEHICLES) {
            int x = Math.floorMod((int) (vehicle[2] + vehicle[1] * clock - camX * FAR_PARALLAX_X), span) - 100 + shakeX;
            int y = farY + (int) (far.getHeight() * vehicle[0]);
            int back = vehicle[1] > 0 ? -1 : 1;
            g.setColor(VEHICLE_TAIL);
            g.fillRect(x + back * 4, y, 2, 2);
            g.setColor(VEHICLE);
            g.fillRect(x, y, 2, 2);
        }
    }

    /**
     * Los sólidos con su textura y sus bordes, en coordenadas del nivel (la
     * cámara ya está aplicada). Solo los que se ven.
     *
     * @param materials material de cada sólido del nivel; los que no estén (añadidos a mano) se deducen de su forma.
     */
    void renderSolids(Graphics2D g, List<Rectangle2D.Double> solids, Map<Rectangle2D.Double, Level.Material> materials,
            World world, Camera camera) {
        int margin = (int) Math.ceil(ScreenShake.MAX_OFFSET);
        for (Rectangle2D.Double solid : solids) {
            Level.Material material = materials.getOrDefault(solid, guess(solid));
            if (material == Level.Material.INVISIBLE || !camera.sees(solid, margin)) {
                continue;
            }
            // Lo que toca el borde del nivel se alarga por fuera: al temblar no se ve el hueco.
            Rectangle area = new Rectangle(
                    solid.x <= 0 ? -margin : (int) solid.x,
                    solid.y <= 0 ? -margin : (int) solid.y, 0, 0);
            area.width = (solid.getMaxX() >= level.width() ? (int) level.width() + margin : (int) solid.getMaxX()) - area.x;
            area.height = (solid.getMaxY() >= level.height() ? (int) level.height() + margin : (int) solid.getMaxY()) - area.y;
            paintBody(g, solid, area, material);
            paintEdges(g, solid, material, world.isGrabbable(solid), solids);
        }
    }

    /** La textura, anclada a la rejilla del nivel (o al borde de arriba, la superficie) para que todo case. */
    private void paintBody(Graphics2D g, Rectangle2D.Double solid, Rectangle area, Level.Material material) {
        switch (material) {
            case FLOOR -> {
                fillTexture(g, fill, area, 0, 0);
                fillTexture(g, floor, new Rectangle(area.x, (int) solid.y, area.width, Math.min(SURFACE_HEIGHT, area.height)),
                        0, (int) solid.y);
            }
            case WALL -> {
                fillTexture(g, wall, area, (int) solid.x, 0);
                if (solid.width > 2 * wall.getWidth()) {
                    // Una pared ancha también se pisa: arriba lleva la chapa del suelo.
                    fillTexture(g, floor, new Rectangle(area.x, (int) solid.y, area.width, SURFACE_HEIGHT), 0, (int) solid.y);
                }
            }
            case PLATFORM -> fillTexture(g, platform, area, 0, (int) solid.y);
            case CEILING -> fillTexture(g, ceiling, area, 0, 0);
            case INVISIBLE -> {
            }
        }
    }

    private static void fillTexture(Graphics2D g, BufferedImage texture, Rectangle area, int anchorX, int anchorY) {
        g.setPaint(new TexturePaint(texture, new Rectangle(anchorX, anchorY, texture.getWidth(), texture.getHeight())));
        g.fill(area);
    }

    /**
     * Bordes al aire: arriba (se pisa) en cian, las caras de las paredes en
     * magenta, el de abajo de los techos en cian apagado. Si el sólido no se
     * agarra, acero sin brillo: así se sabe a qué se puede lanzar el gancho.
     */
    private void paintEdges(Graphics2D g, Rectangle2D.Double solid, Level.Material material, boolean grabbable,
            List<Rectangle2D.Double> solids) {
        boolean[] open = exposed.computeIfAbsent(solid, s -> exposure(s, solids));
        int x = (int) solid.x;
        int y = (int) solid.y;
        int w = (int) solid.width;
        int h = (int) solid.height;
        if (open[0] && material != Level.Material.CEILING) {
            edge(g, x, y, w, 2, grabbable ? NEON : STEEL, grabbable ? NEON_GLOW : null, x, y - 4, w, 4);
        }
        if (open[1]) {
            Color color = material == Level.Material.CEILING ? NEON.darker() : NEON.darker().darker();
            edge(g, x, y + h - 2, w, 2, grabbable ? color : STEEL, null, 0, 0, 0, 0);
        }
        if (material == Level.Material.WALL) {
            if (open[2]) {
                edge(g, x, y, 2, h, grabbable ? NEON_WALL : STEEL, grabbable ? NEON_WALL_GLOW : null, x - 4, y, 4, h);
            }
            if (open[3]) {
                edge(g, x + w - 2, y, 2, h, grabbable ? NEON_WALL : STEEL, grabbable ? NEON_WALL_GLOW : null, x + w, y, 4, h);
            }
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

    /** El decorado de la capa de juego, con los pies donde dice el nivel. */
    void renderDecor(Graphics2D g, Camera camera) {
        for (int i = 0; i < decor.length; i++) {
            Level.Decor item = level.decor().get(i);
            BufferedImage image = decor[i];
            Rectangle2D.Double box = new Rectangle2D.Double(item.x() - image.getWidth() / 2.0, item.feetY() - image.getHeight(),
                    image.getWidth(), image.getHeight());
            if (camera.sees(box, 0)) {
                g.drawImage(image, (int) box.x, (int) box.y, null);
            }
        }
    }

    /** Material de un sólido que no viene del nivel, por su forma (como hace el lector de niveles). */
    private static Level.Material guess(Rectangle2D.Double solid) {
        return solid.height >= World.WALL_MIN_HEIGHT ? Level.Material.WALL
                : solid.height <= 24 ? Level.Material.PLATFORM : Level.Material.FLOOR;
    }

    /** Un dibujo suelto de {@code res/escenarios/}, ya ampliado: las cinemáticas usan los suyos. */
    static BufferedImage image(String name) {
        return load(name);
    }

    /** Carga {@code res/escenarios/<name>.png} ampliado ×2 en una imagen compatible. Se lee una vez. */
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
            BufferedImage scaled = compatible(art.getWidth() * SCALE, art.getHeight() * SCALE);
            Graphics2D g = scaled.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.drawImage(art, 0, 0, scaled.getWidth(), scaled.getHeight(), null);
            g.dispose();
            return scaled;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Imagen en el formato de la pantalla (se copia sin convertir); sin pantalla (las pruebas), una normal. */
    private static BufferedImage compatible(int width, int height) {
        if (GraphicsEnvironment.isHeadless()) {
            return new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        }
        return GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration()
                .createCompatibleImage(width, height, Transparency.TRANSLUCENT);
    }
}
