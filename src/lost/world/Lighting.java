package lost.world;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.GraphicsDevice;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import lost.level.Level;

/**
 * La capa de luz: una oscuridad ambiente por zona, a la que las luces le
 * <b>quitan</b> oscuridad (se suman: dos luces juntas iluminan más) y le
 * dejan un velo de su color. Se pinta encima del mundo y debajo del HUD.
 * <p>
 * Para que cueste poco, la capa es un único lienzo a <b>un tercio de resolución</b>
 * (cada píxel suyo son 3×3 de pantalla: más fino no cabe en el presupuesto de 2 ms) y
 * cada luz es un sprite pre-calculado que se estira: nada de recorrer píxeles
 * en cada fotograma.
 *
 * <h2>API para otros sistemas</h2>
 * Cualquier sistema (el destello de un disparo, una chispa, el cono de visión
 * de un enemigo...) puede dar luz <b>en ese fotograma</b> llamando, antes de
 * que se pinte, a:
 * <ul>
 * <li>{@link #addLight}: un foco redondo en coordenadas de mundo.
 * <li>{@link #addCone}: un cono con vértice en un punto, dirección y apertura
 *     cualesquiera (hacia abajo = {@code Math.PI / 2}). El cono de visión
 *     horizontal de un enemigo es {@code angle = 0} (o {@code Math.PI}) y la
 *     mitad de su apertura como {@code halfAngle}. Con un recorte, la luz no
 *     sale de esa forma: así los sólidos tapan el cono de visión.
 * </ul>
 * Las luces dinámicas se olvidan al pintar: hay que repetirlas cada fotograma.
 * {@link World#lighting()} da la instancia; en {@code World.update} cada
 * sistema añade las suyas en {@code collectLights}.
 */
final class Lighting {

    /** Cada píxel de la capa son 3×3 de pantalla (con 2×2 la luz costaba más de 2 ms). */
    private static final int SCALE = 3;
    /** Lado del sprite de una luz (se estira al tamaño pedido). */
    private static final int SPRITE = 128;
    private static final int MAX_DYNAMIC = 96;
    /** Tiras en que se reparte el último paso (ver {@link #blit}). */
    private static final int STRIPS = 8;
    /** Lo que dura el degradado entre dos zonas de ambiente (px de mundo). */
    private static final double ZONE_BLEND = 240;
    /** Fuerza del velo de color que deja una luz sobre la escena. */
    private static final double TINT = 0.32;
    /** Brillo mínimo alrededor de los jugadores: se leen siempre. */
    static final int PLAYER_GLOW_RGB = 0xB8E0FF;
    private static final AlphaComposite[] STRENGTH = new AlphaComposite[33];
    private static final AlphaComposite[] TINT_STRENGTH = new AlphaComposite[33];

    static {
        for (int i = 0; i < STRENGTH.length; i++) {
            STRENGTH[i] = AlphaComposite.getInstance(AlphaComposite.DST_OUT, i / 32f);
            TINT_STRENGTH[i] = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) (i / 32f * TINT));
        }
    }

    private final Level level;
    private final int viewWidth;
    private final int viewHeight;
    private final BufferedImage map;
    private final List<Level.Ambient> zones;
    private final List<Level.Light> fixed;
    private final Map<Integer, BufferedImage> radialSprites = new HashMap<>();
    private final Map<Integer, BufferedImage> coneSprites = new HashMap<>();

    // Luces dinámicas de este fotograma, en arrays para no crear objetos.
    private final double[] dx = new double[MAX_DYNAMIC];
    private final double[] dy = new double[MAX_DYNAMIC];
    private final double[] dRadius = new double[MAX_DYNAMIC];
    private final double[] dAngle = new double[MAX_DYNAMIC];
    private final double[] dHalf = new double[MAX_DYNAMIC];
    private final double[] dIntensity = new double[MAX_DYNAMIC];
    private final int[] dRgb = new int[MAX_DYNAMIC];
    private final boolean[] dCone = new boolean[MAX_DYNAMIC];
    /** Forma (en el mundo) de la que esa luz no puede salir, o {@code null}. */
    private final Shape[] dClip = new Shape[MAX_DYNAMIC];
    private int dynamic;

    private final AffineTransform transform = new AffineTransform();

    Lighting(Level level, int viewWidth, int viewHeight) {
        this.level = level;
        this.viewWidth = viewWidth;
        this.viewHeight = viewHeight;
        this.map = new BufferedImage((viewWidth + SCALE - 1) / SCALE, (viewHeight + SCALE - 1) / SCALE, BufferedImage.TYPE_INT_ARGB_PRE);
        List<Level.Ambient> sorted = new ArrayList<>(level.ambients());
        sorted.sort(Comparator.comparingDouble(Level.Ambient::fromX));
        this.zones = sorted;
        this.fixed = level.lights();
    }

    /** ¿Hay algo que pintar? Un nivel sin ambiente ni luces se queda como estaba. */
    boolean isActive() {
        return !zones.isEmpty() || !fixed.isEmpty();
    }

    /** Un foco redondo este fotograma. {@code intensity} de 0 a 1. */
    void addLight(double x, double y, double radius, int rgb, double intensity) {
        if (dynamic >= MAX_DYNAMIC || intensity <= 0) {
            return;
        }
        dClip[dynamic] = null;
        set(dynamic++, x, y, radius, 0, 0, rgb, intensity, false);
    }

    /**
     * Un cono este fotograma.
     *
     * @param angle     hacia dónde apunta (radianes; 0 = derecha, π/2 = abajo).
     * @param halfAngle mitad de su apertura (radianes, menos de π/2).
     */
    void addCone(double x, double y, double length, double angle, double halfAngle, int rgb, double intensity) {
        addCone(x, y, length, angle, halfAngle, rgb, intensity, null);
    }

    /**
     * Como el otro cono, pero sin salirse de {@code clip} (en coordenadas de mundo).
     * Las demás luces atraviesan los sólidos; esta no, si el recorte ya los tiene en cuenta.
     */
    void addCone(double x, double y, double length, double angle, double halfAngle, int rgb, double intensity, Shape clip) {
        if (dynamic >= MAX_DYNAMIC || intensity <= 0) {
            return;
        }
        dClip[dynamic] = clip;
        set(dynamic++, x, y, length, angle, halfAngle, rgb, intensity, true);
    }

    private void set(int i, double x, double y, double radius, double angle, double half, int rgb, double intensity, boolean cone) {
        dx[i] = x;
        dy[i] = y;
        dRadius[i] = radius;
        dAngle[i] = angle;
        dHalf[i] = half;
        dRgb[i] = rgb;
        dIntensity[i] = Math.min(1, intensity);
        dCone[i] = cone;
    }

    /** Las luces del fichero del nivel entran como cualquier otra, con su parpadeo. */
    void addFixedLights(double clock, Rectangle2D.Double view) {
        for (int i = 0; i < fixed.size(); i++) {
            Level.Light light = fixed.get(i);
            double reach = light.radius();
            if (light.x() + reach < view.x || light.x() - reach > view.getMaxX()
                    || light.y() + reach < view.y || light.y() - reach > view.getMaxY()) {
                continue;
            }
            double intensity = light.intensity() * flicker(light.flicker(), clock, i);
            if (light.type() == Level.LightType.CEILING) {
                addCone(light.x(), light.y(), light.radius(), Math.PI / 2, Math.toRadians(38), light.rgb(), intensity);
                // Y un charco de luz redondo y pequeño en la propia lámpara.
                addLight(light.x(), light.y(), 56, light.rgb(), intensity * 0.6);
            } else {
                addLight(light.x(), light.y(), light.radius(), light.rgb(), intensity);
            }
        }
    }

    /** Multiplicador de 0 a 1: el neón titila de vez en cuando; la avería se apaga a rachas. */
    static double flicker(Level.Flicker type, double clock, int seed) {
        return switch (type) {
            case NONE -> 1;
            case NEON -> hash((int) (clock * 14) + seed * 31) % 19 == 0 ? 0.35 : 0.92 + 0.08 * Math.sin(clock * 9 + seed);
            case FAILURE -> hash((int) (clock * 7) + seed * 31) % 3 == 0 ? 0.04 : 1;
        };
    }

    private static int hash(int n) {
        int h = n * 0x9E3779B1;
        h ^= h >>> 15;
        h *= 0x85EBCA6B;
        h ^= h >>> 13;
        return h & 0x7FFFFFFF;
    }

    /** Oscuridad ambiente en una x del mundo (para pruebas y para el HUD de depuración). */
    double darknessAt(double worldX) {
        double[] result = ambientAt(worldX);
        return result[0];
    }

    private double[] ambientAt(double worldX) {
        if (zones.isEmpty()) {
            return new double[] { 0, 0 };
        }
        Level.Ambient current = zones.get(0);
        for (Level.Ambient zone : zones) {
            if (worldX >= zone.fromX()) {
                current = zone;
            }
        }
        return new double[] { current.darkness(), current.rgb() };
    }

    /**
     * Pinta la capa sobre {@code g} (coordenadas de pantalla) y olvida las luces dinámicas.
     *
     * @param shakeX desplazamiento del temblor, igual que el del mundo.
     */
    void render(Graphics2D g, int viewX, int viewY, int shakeX, int shakeY) {
        Graphics2D m = map.createGraphics();
        try {
            fillAmbient(m, viewX);
            // 1.º todas las luces quitan oscuridad, 2.º dejan su velo de color.
            for (int pass = 0; pass < 2; pass++) {
                for (int i = 0; i < dynamic; i++) {
                    if (dCone[i]) {
                        drawCone(m, i, viewX - shakeX, viewY - shakeY, pass);
                    } else {
                        drawRadial(m, i, viewX - shakeX, viewY - shakeY, pass);
                    }
                }
            }
        } finally {
            m.dispose();
        }
        dynamic = 0;
        blit(g);
    }

    /**
     * Estira la capa sobre la pantalla. Mezclar con transparencia 1280×720 píxeles
     * es lo más caro de la luz (~2 ms con el pintado por software), así que, si el
     * destino es una imagen en memoria (pintado por software), se reparte en
     * tiras que se mezclan a la vez: franjas disjuntas, sin pisarse. Con una
     * ventana (superficie del sistema, que ya acelera la mezcla) se hace de una vez.
     */
    private void blit(Graphics2D g) {
        boolean software = g.getDeviceConfiguration().getDevice().getType() == GraphicsDevice.TYPE_IMAGE_BUFFER;
        if (!software) {
            g.drawImage(map, 0, 0, map.getWidth() * SCALE, map.getHeight() * SCALE, null);
            return;
        }
        int stripHeight = viewHeight / STRIPS;
        Graphics2D[] parts = new Graphics2D[STRIPS];
        for (int i = 0; i < STRIPS; i++) {
            parts[i] = (Graphics2D) g.create();
            parts[i].clipRect(0, i * stripHeight, viewWidth, i == STRIPS - 1 ? viewHeight - i * stripHeight : stripHeight);
        }
        IntStream.range(0, STRIPS).parallel().forEach(i -> parts[i].drawImage(map, 0, 0, map.getWidth() * SCALE, map.getHeight() * SCALE, null));
        for (Graphics2D part : parts) {
            part.dispose();
        }
    }

    /** Rellena el ambiente: cada zona su color y, entre zonas, un degradado. */
    private void fillAmbient(Graphics2D m, int viewX) {
        m.setComposite(AlphaComposite.Src);
        if (zones.isEmpty()) {
            m.setColor(new Color(0, 0, 0, 0));
            m.fillRect(0, 0, map.getWidth(), map.getHeight());
            return;
        }
        int w = map.getWidth();
        int h = map.getHeight();
        for (int i = 0; i < zones.size(); i++) {
            Level.Ambient zone = zones.get(i);
            double from = i == 0 ? Double.NEGATIVE_INFINITY : zone.fromX() + ZONE_BLEND / 2;
            double to = i == zones.size() - 1 ? Double.POSITIVE_INFINITY : zones.get(i + 1).fromX() - ZONE_BLEND / 2;
            int x0 = (int) Math.max(0, Math.floor((from - viewX) / SCALE));
            int x1 = (int) Math.min(w, Math.ceil((to - viewX) / SCALE));
            if (x1 > x0) {
                m.setColor(ambientColor(zone));
                m.fillRect(x0, 0, x1 - x0, h);
            }
            if (i + 1 < zones.size()) {
                Level.Ambient next = zones.get(i + 1);
                double edge = next.fromX();
                float gx0 = (float) ((edge - ZONE_BLEND / 2 - viewX) / SCALE);
                float gx1 = (float) ((edge + ZONE_BLEND / 2 - viewX) / SCALE);
                if (gx1 > 0 && gx0 < w) {
                    m.setPaint(new GradientPaint(gx0, 0, ambientColor(zone), gx1, 0, ambientColor(next)));
                    m.fillRect((int) Math.max(0, gx0), 0, (int) (Math.min(w, gx1) - Math.max(0, gx0)) + 1, h);
                }
            }
        }
    }

    private static Color ambientColor(Level.Ambient zone) {
        return new Color((zone.rgb() >> 16) & 255, (zone.rgb() >> 8) & 255, zone.rgb() & 255,
                (int) Math.round(Math.clamp(zone.darkness(), 0, 1) * 255));
    }

    private void drawRadial(Graphics2D m, int i, int camX, int camY, int pass) {
        double r = dRadius[i] / SCALE;
        double cx = (dx[i] - camX) / SCALE;
        double cy = (dy[i] - camY) / SCALE;
        if (cx + r < 0 || cx - r > map.getWidth() || cy + r < 0 || cy - r > map.getHeight()) {
            return;
        }
        m.setComposite(pass == 0 ? STRENGTH[(int) Math.round(dIntensity[i] * 32)] : TINT_STRENGTH[(int) Math.round(dIntensity[i] * 32)]);
        BufferedImage sprite = radialSprites.computeIfAbsent(quantize(dRgb[i]), Lighting::radialSprite);
        m.drawImage(sprite, (int) (cx - r), (int) (cy - r), (int) (r * 2), (int) (r * 2), null);
    }

    private void drawCone(Graphics2D m, int i, int camX, int camY, int pass) {
        double length = dRadius[i] / SCALE;
        double cx = (dx[i] - camX) / SCALE;
        double cy = (dy[i] - camY) / SCALE;
        if (cx + length < 0 || cx - length > map.getWidth() || cy + length < 0 || cy - length > map.getHeight()) {
            return;
        }
        m.setComposite(pass == 0 ? STRENGTH[(int) Math.round(dIntensity[i] * 32)] : TINT_STRENGTH[(int) Math.round(dIntensity[i] * 32)]);
        BufferedImage sprite = coneSprites.computeIfAbsent(quantize(dRgb[i]), Lighting::coneSprite);
        if (dClip[i] != null) {
            transform.setToScale(1.0 / SCALE, 1.0 / SCALE);
            transform.translate(-camX, -camY);
            m.setClip(transform.createTransformedShape(dClip[i]));
        }
        // El sprite apunta a +x con el vértice en el medio del borde izquierdo y ancho completo = alto.
        transform.setToTranslation(cx, cy);
        transform.rotate(dAngle[i]);
        transform.scale(length / SPRITE, length * Math.tan(dHalf[i]) * 2 / SPRITE);
        transform.translate(0, -SPRITE / 2.0);
        m.drawImage(sprite, transform, null);
        m.setClip(null);
    }

    /** Colores parecidos comparten sprite (4 bits por canal): el caché no crece con cada luz nueva. */
    private static int quantize(int rgb) {
        return rgb & 0xF0F0F0;
    }

    /** Un círculo con el color y la opacidad cayendo suave hacia el borde. */
    private static BufferedImage radialSprite(int rgb) {
        BufferedImage image = new BufferedImage(SPRITE, SPRITE, BufferedImage.TYPE_INT_ARGB_PRE);
        for (int y = 0; y < SPRITE; y++) {
            for (int x = 0; x < SPRITE; x++) {
                double d = Math.hypot(x + 0.5 - SPRITE / 2.0, y + 0.5 - SPRITE / 2.0) / (SPRITE / 2.0);
                image.setRGB(x, y, premultiplied(rgb, falloff(d)));
            }
        }
        return image;
    }

    /** Un cono hacia +x: ancho completo en el borde derecho, suave en los lados y al final. */
    private static BufferedImage coneSprite(int rgb) {
        BufferedImage image = new BufferedImage(SPRITE, SPRITE, BufferedImage.TYPE_INT_ARGB_PRE);
        for (int y = 0; y < SPRITE; y++) {
            for (int x = 0; x < SPRITE; x++) {
                double u = (x + 0.5) / SPRITE;
                double v = Math.abs((y + 0.5) / SPRITE * 2 - 1);
                double edge = 1 - v / Math.max(u, 0.04);
                double side = Math.clamp(edge / 0.45, 0, 1);
                double alpha = falloff(u) * side * side * (3 - 2 * side) * Math.min(1, u * 10);
                image.setRGB(x, y, premultiplied(rgb, alpha));
            }
        }
        return image;
    }

    /** 1 en el centro y 0 en el borde, con una curva suave. */
    private static double falloff(double distance) {
        double t = Math.clamp(1 - distance, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static int premultiplied(int rgb, double alpha) {
        int a = (int) Math.round(Math.clamp(alpha, 0, 1) * 255);
        int r = ((rgb >> 16) & 255) * a / 255;
        int g = ((rgb >> 8) & 255) * a / 255;
        int b = (rgb & 255) * a / 255;
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    /** Las lámparas de techo se ven con carcasa acorde a la zona y su tubo reacciona al parpadeo. */
    void renderFixtures(Graphics2D g, Rectangle2D.Double view, double clock) {
        for (int i = 0; i < fixed.size(); i++) {
            Level.Light light = fixed.get(i);
            if (light.type() != Level.LightType.CEILING || light.x() < view.x - 50 || light.x() > view.getMaxX() + 50
                    || light.y() < view.y - 24 || light.y() > view.getMaxY() + 24) {
                continue;
            }
            SceneryTheme.FixtureStyle style = SceneryTheme.at(level, light.x()).fixtureStyle();
            double power = flicker(light.flicker(), clock, i);
            Color baseCol = new Color(light.rgb());
            int r = (int) Math.min(255, baseCol.getRed() * (0.25 + 0.9 * power));
            int gr = (int) Math.min(255, baseCol.getGreen() * (0.25 + 0.9 * power));
            int b = (int) Math.min(255, baseCol.getBlue() * (0.25 + 0.9 * power));
            Color tube = new Color(r, gr, b);
            int cx = (int) light.x();
            int y = (int) light.y() - 6;

            switch (style) {
                case INDUSTRIAL -> {
                    // Pantalla industrial con soporte, capota y rejilla protectora
                    g.setColor(new Color(34, 34, 44));
                    g.fillRect(cx - 22, y - 3, 44, 6);
                    g.setColor(new Color(62, 60, 74));
                    g.fillRect(cx - 20, y - 3, 40, 2);
                    g.fillRect(cx - 24, y + 1, 48, 3);
                    g.setColor(tube);
                    g.fillRect(cx - 18, y + 4, 36, 3);
                    g.setColor(new Color(28, 28, 36));
                    for (int bx = cx - 14; bx <= cx + 14; bx += 7) {
                        g.fillRect(bx, y + 4, 1, 3);
                    }
                }
                case EXECUTIVE -> {
                    // Foco empotrado con marco de latón y difusor cálido
                    g.setColor(new Color(44, 32, 36));
                    g.fillRect(cx - 22, y - 2, 44, 7);
                    g.setColor(new Color(148, 118, 76));
                    g.fillRect(cx - 22, y + 3, 44, 2);
                    g.setColor(tube);
                    g.fillRect(cx - 16, y + 4, 32, 3);
                }
                case HAZARD -> {
                    // Baliza blindada con aletas laterales y carcasa oscura
                    g.setColor(new Color(30, 24, 38));
                    g.fillRect(cx - 20, y - 3, 40, 8);
                    g.setColor(new Color(68, 56, 82));
                    g.fillRect(cx - 20, y - 3, 4, 8);
                    g.fillRect(cx + 16, y - 3, 4, 8);
                    g.setColor(tube);
                    g.fillRect(cx - 14, y + 4, 28, 3);
                }
                case LAB -> {
                    // Luminaria limpia de acero frío con doble difusor
                    g.setColor(new Color(44, 52, 68));
                    g.fillRect(cx - 24, y - 2, 48, 7);
                    g.setColor(new Color(88, 102, 126));
                    g.fillRect(cx - 24, y - 2, 48, 1);
                    g.setColor(tube);
                    g.fillRect(cx - 20, y + 4, 18, 3);
                    g.fillRect(cx + 2, y + 4, 18, 3);
                }
                default -> {
                    // Corporativa: barra fina biselada con difusor continuo
                    g.setColor(new Color(38, 40, 62));
                    g.fillRect(cx - 22, y - 2, 44, 7);
                    g.setColor(new Color(74, 78, 112));
                    g.fillRect(cx - 22, y - 2, 44, 1);
                    g.setColor(tube);
                    g.fillRect(cx - 18, y + 4, 36, 3);
                }
            }
        }
    }
}
