package lost.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Shape;

import lost.input.Action;
import lost.input.DeviceType;

/**
 * Lo que dibujan igual todas las pantallas de menú: el fondo, el texto
 * centrado y la fila de glifos de ayuda. Está aparte para que cada pantalla
 * solo se ocupe de lo suyo.
 */
final class MenuPainter {

    /** Colores del juego (los neones de los niveles), aquí centralizados: cian, magenta y el fondo casi negro azulado. */
    static final Color CYAN = new Color(0x40, 0xF0, 0xFF);
    static final Color MAGENTA = new Color(0xFF, 0x40, 0xC0);
    static final Color BACKGROUND = new Color(0x0A, 0x0C, 0x14);
    static final Color TEXT = new Color(0xEB, 0xEB, 0xEB);
    /** Opción que se puede elegir pero no está marcada. */
    static final Color IDLE = new Color(175, 175, 190);
    /** Texto secundario y opciones deshabilitadas. */
    static final Color DIM = new Color(95, 95, 108);

    private MenuPainter() {
        // Solo métodos estáticos.
    }

    /**
     * Triángulo relleno como marcador o flecha (dir 1 a la derecha, -1 a la izquierda), centrado
     * verticalmente en {@code centerY}: «Jersey 10» no trae «▶» ni «◀» y saldrían como cuadrado.
     */
    static void arrow(Graphics2D g, int x, int centerY, int size, int dir) {
        int half = size / 2;
        if (dir > 0) {
            g.fillPolygon(new int[] { x, x, x + size }, new int[] { centerY - half, centerY + half, centerY }, 3);
        } else {
            g.fillPolygon(new int[] { x + size, x + size, x }, new int[] { centerY - half, centerY + half, centerY }, 3);
        }
    }

    /**
     * Título con el estilo del juego: grande (Press Start 2P), cian, con una
     * sombra magenta desplazada 4 px.
     */
    static void title(Graphics2D g, int width, String text, float size, int baseline) {
        g.setFont(Fonts.title(size));
        FontMetrics fm = g.getFontMetrics();
        int x = (width - fm.stringWidth(text)) / 2;
        g.setColor(MAGENTA);
        g.drawString(text, x + 4, baseline + 4);
        g.setColor(CYAN);
        g.drawString(text, x, baseline);
    }

    /** Panel translúcido con borde cian tenue, detrás de un bloque de texto. */
    static void panel(Graphics2D g, int x, int y, int width, int height) {
        g.setColor(new Color(0x06, 0x0A, 0x12, 170));
        g.fillRoundRect(x, y, width, height, 14, 14);
        g.setColor(new Color(0x40, 0xF0, 0xFF, 70));
        g.setStroke(new BasicStroke(1.5f));
        g.drawRoundRect(x, y, width, height, 14, 14);
        g.setStroke(new BasicStroke());
    }

    /** Texto centrado horizontalmente, con su base a la y dada. */
    static void centered(Graphics2D g, int width, String text, int baselineY) {
        FontMetrics metrics = g.getFontMetrics();
        g.drawString(text, (width - metrics.stringWidth(text)) / 2, baselineY);
    }

    /**
     * Fila de ayuda abajo a la izquierda: mover, confirmar y lo que haga «salir» en esa pantalla.
     *
     * @return la x donde termina la fila, para poder seguir dibujando a su derecha.
     */
    static int hints(Graphics2D g, int height, DeviceType device, String exitLabel) {
        int size = 28;
        int y = height - 70;
        int x = 24;
        x += Glyphs.drawPrompt(g, Action.MOVE_UP, "Mover", device, x, y, size) + 24;
        x += Glyphs.drawPrompt(g, Action.JUMP, "Confirmar", device, x, y, size) + 24;
        return x + Glyphs.drawPrompt(g, Action.EXIT, exitLabel, device, x, y, size);
    }

    /** Detrás de la fila de ayuda (que acaba en {@code end}): izquierda y derecha, y qué cambian. */
    static void adjustHint(Graphics2D g, int height, DeviceType device, String label, int end) {
        int size = 28;
        int y = height - 70;
        int x = end + 24;
        x += Glyphs.draw(g, Action.MOVE_LEFT, device, x, y, size) + size / 4;
        Glyphs.drawPrompt(g, Action.MOVE_RIGHT, label, device, x, y, size);
    }
}
