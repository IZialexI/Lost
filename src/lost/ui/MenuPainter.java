package lost.ui;

import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics2D;

import lost.input.Action;
import lost.input.DeviceType;

/**
 * Lo que dibujan igual todas las pantallas de menú: el fondo, el texto
 * centrado y la fila de glifos de ayuda. Está aparte para que cada pantalla
 * solo se ocupe de lo suyo.
 */
final class MenuPainter {

    static final Color BACKGROUND = new Color(20, 20, 30);
    static final Color TEXT = new Color(235, 235, 235);
    /** Opción que se puede elegir pero no está marcada. */
    static final Color IDLE = new Color(175, 175, 190);
    /** Texto secundario y opciones deshabilitadas. */
    static final Color DIM = new Color(95, 95, 108);

    private MenuPainter() {
        // Solo métodos estáticos.
    }

    static void background(Graphics2D g, int width, int height) {
        g.setColor(BACKGROUND);
        g.fillRect(0, 0, width, height);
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
