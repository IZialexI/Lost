package lost.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;

/**
 * Logotipo propio de «LOST» dibujado con geometría cyberpunk (no una fuente
 * sin más): trazos angulares cortados a bisel, la «O» convertida en el
 * eclipse del juego atravesado por un tajo diagonal, desplazamiento cromático
 * magenta, destello periódico y fallo de señal breve cada pocos segundos.
 */
final class LostLogo {

    /** Ancho y alto base del logotipo a escala 1.0, px. */
    static final int BASE_WIDTH = 440;
    static final int BASE_HEIGHT = 112;

    private static final double GLITCH_PERIOD = 4.6;
    private static final double GLITCH_TIME = 0.11;

    private LostLogo() {
        // Solo métodos estáticos.
    }

    /**
     * Dibuja el logotipo con su esquina superior izquierda en ({@code x}, {@code y}).
     *
     * @param scale factor de tamaño (1.0 = 440×112 px).
     * @param time  segundos acumulados, para el destello y el fallo de señal.
     */
    static void draw(Graphics2D g, int x, int y, double scale, double time) {
        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            copy.translate(x, y);
            copy.scale(scale, scale);

            boolean glitch = (time % GLITCH_PERIOD) < GLITCH_TIME;
            if (!glitch) {
                drawLetters(copy, time, 0);
            } else {
                // Fallo de señal: el logotipo se parte en cuatro franjas horizontales desviadas.
                Shape prevClip = copy.getClip();
                int stripeH = BASE_HEIGHT / 4;
                for (int i = 0; i < 4; i++) {
                    int shift = (i % 2 == 0 ? 1 : -1) * (8 + (int) (6 * Math.sin(time * 63 + i * 2.1)));
                    copy.setClip(-30, i * stripeH, BASE_WIDTH + 60, stripeH + 1);
                    drawLetters(copy, time, shift);
                }
                copy.setClip(prevClip);
            }

            // Línea de acento técnico bajo las letras.
            drawUnderline(copy, time);
        } finally {
            copy.dispose();
        }
    }

    private static void drawLetters(Graphics2D g, double time, int shiftX) {
        AffineTransform base = g.getTransform();
        g.translate(shiftX, 0);

        Shape letterL = buildL();
        Shape letterS = buildS();
        Shape letterT = buildT();
        Shape ringO = buildEclipseO();
        Shape slash = buildSlash();

        // Resplandor exterior violeta-cian alrededor del eclipse y las letras.
        g.setColor(new Color(0x40, 0xF0, 0xFF, 28));
        g.setStroke(new BasicStroke(8f, BasicStroke.CAP_SQUARE, BasicStroke.JOIN_MITER));
        g.draw(letterL);
        g.draw(ringO);
        g.draw(letterS);
        g.draw(letterT);
        g.setStroke(new BasicStroke());

        // Sombra cromática magenta desplazada.
        AffineTransform beforeShadow = g.getTransform();
        g.translate(4, 3);
        g.setColor(new Color(0xFF, 0x40, 0xC0, 210));
        g.fill(letterL);
        g.fill(ringO);
        g.fill(letterS);
        g.fill(letterT);
        g.setTransform(beforeShadow);

        // Disco negro del eclipse en el interior de la «O».
        g.setColor(new Color(0x04, 0x05, 0x0C));
        g.fill(new Ellipse2D.Double(132, 18, 76, 76));
        g.setColor(new Color(0x9E, 0x40, 0xFF, 70));
        g.setStroke(new BasicStroke(3f));
        g.draw(new Ellipse2D.Double(124, 10, 92, 92));
        g.setStroke(new BasicStroke());

        // Relleno principal con degradado metálico de blanco-cian a cian eléctrico.
        g.setPaint(new GradientPaint(0, 10, new Color(0xD8, 0xFC, 0xFF), 0, 102, MenuPainter.CYAN));
        g.fill(letterL);
        g.fill(ringO);
        g.fill(letterS);
        g.fill(letterT);

        // Borde superior luminoso para dar filo a las letras.
        g.setColor(new Color(255, 255, 255, 165));
        g.setStroke(new BasicStroke(1.5f));
        g.draw(letterL);
        g.draw(letterS);
        g.draw(letterT);
        g.setStroke(new BasicStroke());

        // Tajo luminoso de katana cruzando el eclipse («O»).
        g.setColor(new Color(0xA8, 0x55, 0xFF, 150));
        g.fill(slash);
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(2f));
        g.drawLine(120, 94, 220, 14);
        g.setStroke(new BasicStroke());

        // Destello diagonal que recorre el logotipo cada pocos segundos.
        double sweep = (time % 3.8) / 0.65;
        if (sweep <= 1.0) {
            Shape prev = g.getClip();
            Area union = new Area(letterL);
            union.add(new Area(ringO));
            union.add(new Area(letterS));
            union.add(new Area(letterT));
            g.clip(union);
            int sx = (int) (-80 + sweep * (BASE_WIDTH + 160));
            Polygon glint = new Polygon(
                    new int[] { sx, sx + 38, sx + 12, sx - 26 },
                    new int[] { 0, 0, BASE_HEIGHT, BASE_HEIGHT }, 4);
            g.setColor(new Color(255, 255, 255, 115));
            g.fillPolygon(glint);
            g.setClip(prev);
        }

        g.setTransform(base);
    }

    /** Letra L: fuste vertical biselado y base cortada en ángulo de hoja. */
    private static Shape buildL() {
        return new Polygon(
                new int[] { 12, 34, 34, 96, 84, 12 },
                new int[] { 14, 14, 80, 80, 100, 100 }, 6);
    }

    /** Letra O: anillo del eclipse con un corte diagonal limpio en el paso de la katana. */
    private static Shape buildEclipseO() {
        Area outer = new Area(new Ellipse2D.Double(120, 10, 100, 92));
        Area inner = new Area(new Ellipse2D.Double(137, 24, 66, 64));
        outer.subtract(inner);
        // Hendidura fina que separa el anillo a lo largo del tajo.
        Polygon cut = new Polygon(
                new int[] { 116, 224, 224, 116 },
                new int[] { 98, 12, 18, 104 }, 4);
        outer.subtract(new Area(cut));
        return outer;
    }

    /** Estela luminosa del corte diagonal en la «O». */
    private static Shape buildSlash() {
        return new Polygon(
                new int[] { 114, 226, 218, 122 },
                new int[] { 99, 10, 20, 95 }, 4);
    }

    /** Letra S: geometría angular cyberpunk en doble quiebro con cantos en chaflán. */
    private static Shape buildS() {
        return new Polygon(
                new int[] { 254, 326, 316, 266, 266, 314, 328, 328, 314, 240, 250, 304, 304, 256, 242, 242 },
                new int[] { 14, 14, 32, 32, 47, 47, 60, 86, 100, 100, 82, 82, 65, 65, 52, 26 }, 16);
    }

    /** Letra T: travesaño ancho a modo de guarda con muesca superior y hoja vertical afinada. */
    private static Shape buildT() {
        return new Polygon(
                new int[] { 340, 434, 424, 396, 396, 374, 374, 350 },
                new int[] { 14, 14, 33, 33, 100, 100, 33, 33 }, 8);
    }

    private static void drawUnderline(Graphics2D g, double time) {
        int y = BASE_HEIGHT + 4;
        g.setPaint(new GradientPaint(12, y, MenuPainter.CYAN, BASE_WIDTH - 10, y, new Color(0xA8, 0x55, 0xFF, 0)));
        g.fillRect(12, y, BASE_WIDTH - 22, 2);
        // Rombo luminoso de acento.
        int dx = 170;
        g.setColor(MenuPainter.VIOLET);
        g.fillPolygon(new int[] { dx, dx + 6, dx, dx - 6 }, new int[] { y - 4, y + 1, y + 6, y + 1 }, 4);
        int pulse = (int) (140 + 90 * (0.5 + 0.5 * Math.sin(time * 3.0)));
        g.setColor(new Color(0x40, 0xF0, 0xFF, pulse));
        g.fillRect(12, y - 1, 44, 4);
    }
}
