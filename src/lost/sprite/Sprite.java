package lost.sprite;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Pinta en el mundo los fotogramas de una {@link Animation}. */
public final class Sprite {

    /** Escala por defecto: cada píxel del dibujo ocupa este cuadrado en pantalla (tiras antiguas). */
    public static final int SCALE = 2;

    private static final String SPRITES_PREFIX = "/sprites/";
    private static final String SCALE_FILE = "/escala";
    /** Centinela para recordar que un fotograma no tiene punta eléctrica (IdentityHashMap no guarda null con computeIfAbsent). */
    private static final Point2D.Double NO_TIP = new Point2D.Double(Double.NaN, Double.NaN);

    /**
     * Escala de pantalla por carpeta de personaje (p. ej. {@code "jugador"} → 1 ó 2). Permite que convivan
     * personajes antiguos a escala 2 con personajes nuevos a resolución nativa (escala 1) durante la transición.
     */
    private static final Map<String, Integer> CHARACTER_SCALES = new ConcurrentHashMap<>();

    /** De qué personaje salió cada fotograma cargado, para que {@link #draw} aplique su escala sin cambiar a quien pinta. */
    private static final Map<BufferedImage, String> FRAME_CHARACTER = new IdentityHashMap<>();

    /**
     * Acento de Eclipse (violeta: antifaz, hebilla, filo de la katana...) y su sustituto naranja para el
     * jugador 2. Son los colores exactos {@code E_ACC} y {@code E_BLADE} de {@code .sim/sprites/make.py}: si
     * se cambian allí, hay que cambiarlos aquí. Formato 0xRRGGBB.
     */
    private static final int[][] RECOLOR_P2 = {
        {0xC45CFF, 0xFF9628}, {0x9640D6, 0xD66C18}, {0x682A9E, 0x9E480E},
        {0xECCEFF, 0xFFE0AA}, {0xC48CF6, 0xFFB05C}, {0x9660CC, 0xCE7C2E},
    };

    /** Copias ya recoloradas: un fotograma se recolorea una vez, no en cada pintado. */
    private static final Map<BufferedImage, BufferedImage> RECOLORED = new IdentityHashMap<>();

    /**
     * Los tonos de la punta de la porra eléctrica: los exactos de {@code ELEC} en {@code .sim/sprites/make.py}
     * (si se cambian allí, hay que cambiarlos aquí). Ningún otro dibujo los usa. Formato 0xRRGGBB.
     */
    private static final int[] ELECTRIC = { 0xFFFABE, 0xFFD650, 0xC88C1E };

    /** La punta eléctrica de cada fotograma en píxeles de arte; {@link #NO_TIP} si no se ve. */
    private static final Map<BufferedImage, Point2D.Double> ELECTRIC_TIPS = new IdentityHashMap<>();

    private Sprite() {
    }

    /**
     * Cuántos píxeles de pantalla ocupa cada píxel de arte de ese personaje o tira.
     * <p>
     * Acepta tanto el nombre del personaje ({@code "jugador"}) como el de una tira ({@code "jugador/ataque1"}).
     * Si en {@code /sprites/<personaje>/escala} hay un entero positivo, lo usa; si no, {@link #SCALE}.
     * Es la única fuente de verdad de la escala: la usan {@link #draw}, {@link Animation} y las pistas
     * {@code .arma}/{@code .cuerpo}.
     */
    public static int scaleOf(String name) {
        String character = characterOf(name);
        if (character.isEmpty()) {
            return SCALE;
        }
        return CHARACTER_SCALES.computeIfAbsent(character, Sprite::readScale);
    }

    /**
     * Fija en memoria la escala de un personaje (útil para pruebas o personajes registrados en ejecución).
     *
     * @param name  personaje o tira (se toma la carpeta del personaje).
     * @param scale entero positivo (1 para resolución nativa, 2 para las tiras antiguas).
     */
    public static void setScale(String name, int scale) {
        if (scale <= 0) {
            throw new IllegalArgumentException("La escala tiene que ser positiva: " + scale);
        }
        String character = characterOf(name);
        if (character.isEmpty()) {
            throw new IllegalArgumentException("Falta el nombre del personaje");
        }
        CHARACTER_SCALES.put(character, scale);
    }

    /** Borra el ajuste en memoria de ese personaje para volver a leer {@code escala} o usar {@link #SCALE}. */
    public static void clearScale(String name) {
        String character = characterOf(name);
        if (!character.isEmpty()) {
            CHARACTER_SCALES.remove(character);
        }
    }

    /** Asocia un fotograma a su personaje para que {@link #draw} aplique la escala que le corresponde. */
    static void tag(BufferedImage frame, String name) {
        String character = characterOf(name);
        if (frame != null && !character.isEmpty()) {
            FRAME_CHARACTER.put(frame, character);
        }
    }

    private static int scaleFor(BufferedImage frame) {
        String character = FRAME_CHARACTER.get(frame);
        return character == null ? SCALE : scaleOf(character);
    }

    private static String characterOf(String name) {
        if (name == null) {
            return "";
        }
        String clean = name.strip();
        if (clean.startsWith(SPRITES_PREFIX)) {
            clean = clean.substring(SPRITES_PREFIX.length());
        } else if (clean.startsWith("/")) {
            clean = clean.substring(1);
        }
        int slash = clean.indexOf('/');
        return slash >= 0 ? clean.substring(0, slash) : clean;
    }

    private static int readScale(String character) {
        try (InputStream file = Sprite.class.getResourceAsStream(SPRITES_PREFIX + character + SCALE_FILE)) {
            if (file == null) {
                return SCALE;
            }
            int parsed = Integer.parseInt(new String(file.readAllBytes(), StandardCharsets.UTF_8).strip());
            if (parsed <= 0) {
                throw new IllegalStateException("Escala no válida en " + character + ": " + parsed);
            }
            return parsed;
        } catch (IOException | NumberFormatException e) {
            throw new IllegalStateException("No se puede leer la escala de " + character, e);
        }
    }

    /**
     * Dónde brilla la porra eléctrica en ese fotograma: el centro de sus píxeles, en pantalla y medido desde los
     * pies (x hacia delante, y hacia abajo), o {@code null} si no se ve. Sale del propio dibujo, así que sirve
     * para cualquier animación, también las que no tienen recorrido del arma ({@link WeaponTrack}).
     */
    public static Point2D.Double electricTip(BufferedImage frame) {
        Point2D.Double art = ELECTRIC_TIPS.computeIfAbsent(frame, Sprite::findElectricTip);
        if (art == NO_TIP) {
            return null;
        }
        int scale = scaleFor(frame);
        return new Point2D.Double(art.x * scale, art.y * scale);
    }

    private static Point2D.Double findElectricTip(BufferedImage frame) {
        double sumX = 0;
        double sumY = 0;
        int count = 0;
        for (int y = 0; y < frame.getHeight(); y++) {
            for (int x = 0; x < frame.getWidth(); x++) {
                int argb = frame.getRGB(x, y);
                for (int tone : ELECTRIC) {
                    if ((argb >>> 24) != 0 && (argb & 0xFFFFFF) == tone) {
                        sumX += x + 0.5;
                        sumY += y + 0.5;
                        count++;
                    }
                }
            }
        }
        return count == 0 ? NO_TIP : new Point2D.Double(sumX / count - frame.getWidth() / 2.0,
                sumY / count - frame.getHeight());
    }

    /** El fotograma con el acento del jugador 2 (naranja) en lugar del de Eclipse; el resto, igual. */
    public static BufferedImage secondPlayer(BufferedImage frame) {
        return RECOLORED.computeIfAbsent(frame, f -> {
            BufferedImage copy = new BufferedImage(f.getWidth(), f.getHeight(), BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < f.getHeight(); y++) {
                for (int x = 0; x < f.getWidth(); x++) {
                    int argb = f.getRGB(x, y);
                    for (int[] swap : RECOLOR_P2) {
                        if ((argb & 0xFFFFFF) == swap[0] && (argb >>> 24) != 0) {
                            argb = (argb & 0xFF000000) | swap[1];
                            break;
                        }
                    }
                    copy.setRGB(x, y, argb);
                }
            }
            String owner = FRAME_CHARACTER.get(f);
            if (owner != null) {
                FRAME_CHARACTER.put(copy, owner);
            }
            return copy;
        });
    }

    /**
     * Pinta un fotograma con el centro de su borde de abajo en ese punto, que
     * en un personaje son los pies. Así da igual el tamaño del dibujo o que
     * el cuerpo se agache: siempre pisa el suelo.
     * <p>
     * Aplica la escala del personaje del que proviene el fotograma (o {@link #SCALE} si no se cargó por {@link Animation}).
     *
     * @param facing hacia dónde mira: los dibujos miran a la derecha (1); con -1 se pinta en espejo.
     * @param tint   color que se le echa por encima, más fuerte cuanto más opaco; {@code null}, ninguno.
     */
    public static void draw(Graphics2D g, BufferedImage frame, double centerX, double bottomY, int facing, Color tint) {
        draw(g, frame, centerX, bottomY, facing, tint, scaleFor(frame));
    }

    /** Variante de {@link #draw} con escala explícita (píxeles de pantalla por píxel de arte). */
    public static void draw(Graphics2D g, BufferedImage frame, double centerX, double bottomY, int facing, Color tint,
            int scale) {
        if (scale <= 0) {
            throw new IllegalArgumentException("La escala tiene que ser positiva: " + scale);
        }
        BufferedImage image = tint == null ? frame : tinted(frame, tint);
        int width = frame.getWidth() * scale;
        int height = frame.getHeight() * scale;
        int left = (int) Math.round(centerX) - facing * width / 2;
        // Sin suavizar: al ampliar, los píxeles tienen que quedar cuadrados y nítidos.
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        // Con el ancho negativo, Java pinta la imagen en espejo.
        g.drawImage(image, left, (int) Math.round(bottomY) - height, facing * width, height, null);
    }

    /** Copia del fotograma con el color por encima, solo donde hay dibujo. */
    private static BufferedImage tinted(BufferedImage frame, Color tint) {
        BufferedImage copy = new BufferedImage(frame.getWidth(), frame.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = copy.createGraphics();
        g.drawImage(frame, 0, 0, null);
        g.setComposite(AlphaComposite.SrcAtop); // Respeta lo transparente.
        g.setColor(tint);
        g.fillRect(0, 0, copy.getWidth(), copy.getHeight());
        g.dispose();
        return copy;
    }
}
