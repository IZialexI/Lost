package juego.sprite;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.IdentityHashMap;
import java.util.Map;

/** Pinta en el mundo los fotogramas de una {@link Animation}. */
public final class Sprite {

    /** Cada píxel del dibujo ocupa este cuadrado en pantalla: el grano del pixel art. */
    public static final int SCALE = 2;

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

    /** La punta eléctrica de cada fotograma, ya buscada; {@code null} si no se ve. */
    private static final Map<BufferedImage, Point2D.Double> ELECTRIC_TIPS = new IdentityHashMap<>();

    private Sprite() {
    }

    /**
     * Dónde brilla la porra eléctrica en ese fotograma: el centro de sus píxeles, en pantalla y medido desde los
     * pies (x hacia delante, y hacia abajo), o {@code null} si no se ve. Sale del propio dibujo, así que sirve
     * para cualquier animación, también las que no tienen recorrido del arma ({@link WeaponTrack}).
     */
    public static Point2D.Double electricTip(BufferedImage frame) {
        return ELECTRIC_TIPS.computeIfAbsent(frame, Sprite::findElectricTip);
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
        return count == 0 ? null : new Point2D.Double((sumX / count - frame.getWidth() / 2.0) * SCALE,
                (sumY / count - frame.getHeight()) * SCALE);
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
            return copy;
        });
    }

    /**
     * Pinta un fotograma con el centro de su borde de abajo en ese punto, que
     * en un personaje son los pies. Así da igual el tamaño del dibujo o que
     * el cuerpo se agache: siempre pisa el suelo.
     *
     * @param facing hacia dónde mira: los dibujos miran a la derecha (1); con -1 se pinta en espejo.
     * @param tint   color que se le echa por encima, más fuerte cuanto más opaco; {@code null}, ninguno.
     */
    public static void draw(Graphics2D g, BufferedImage frame, double centerX, double bottomY, int facing, Color tint) {
        BufferedImage image = tint == null ? frame : tinted(frame, tint);
        int size = frame.getWidth() * SCALE;
        int left = (int) Math.round(centerX) - facing * size / 2;
        // Sin suavizar: al ampliar, los píxeles tienen que quedar cuadrados y nítidos.
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        // Con el ancho negativo, Java pinta la imagen en espejo.
        g.drawImage(image, left, (int) Math.round(bottomY) - size, facing * size, size, null);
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
