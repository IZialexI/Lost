package lost.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;

/**
 * La banda inclinada translúcida de la opción marcada: un paralelogramo con
 * borde cian y un marcador dibujado (Jersey 10 no tiene «▶»). Al cambiar de
 * opción se desliza hasta la fila elegida en 0,08 s; la primera vez aparece
 * ya puesta, sin deslizarse al abrir el menú.
 */
final class SelectionBand {

    /** Segundos que tarda la banda en recorrer una fila entera. */
    private static final double SLIDE_TIME = 0.08;
    /** Inclinación de los lados, px. */
    private static final int SKEW = 26;
    /** Margen a cada lado de la pantalla. */
    private static final int MARGIN = 48;

    private final int spacing;
    /** Línea base de la primera fila; -1 hasta el primer dibujo. */
    private int firstBaselineY = -1;
    private int row;
    /** Centro vertical actual de la banda; NaN hasta el primer dibujo. */
    private double y = Double.NaN;

    SelectionBand(int spacing) {
        this.spacing = spacing;
    }

    /** La fila marcada. */
    void select(int row) {
        this.row = row;
    }

    /** Desliza la banda hacia la fila marcada. */
    void animate(double dt) {
        if (Double.isNaN(y) || firstBaselineY < 0) {
            return;
        }
        double delta = target() - y;
        double step = spacing / SLIDE_TIME * dt; // Una fila entera en SLIDE_TIME.
        y = Math.abs(delta) <= step ? target() : y + Math.signum(delta) * step;
    }

    /** Dibuja la banda; con la primera fila (o si el diseño cambia), la coloca sin deslizar. */
    void layoutAndDraw(Graphics2D g, int width, int firstBaselineY) {
        if (this.firstBaselineY != firstBaselineY) {
            this.firstBaselineY = firstBaselineY;
            y = Double.NaN;
        }
        if (Double.isNaN(y)) {
            y = target();
        }
        int cy = (int) Math.round(y);
        int height = Math.min(56, spacing - 6);
        int top = cy - height / 2;
        int bottom = cy + height / 2;
        int left = MARGIN;
        int right = width - MARGIN;
        int[] xs = { left + SKEW, right + SKEW, right - SKEW, left - SKEW };
        int[] ys = { top, top, bottom, bottom };
        Graphics2D copy = (Graphics2D) g.create();
        copy.setColor(new Color(0x40, 0xF0, 0xFF, 24));
        copy.fillPolygon(xs, ys, 4);
        copy.setColor(new Color(0x40, 0xF0, 0xFF, 110));
        copy.setStroke(new BasicStroke(2f));
        copy.drawPolygon(xs, ys, 4);
        copy.setStroke(new BasicStroke());
        copy.setColor(MenuPainter.CYAN);
        MenuPainter.arrow(copy, left + 28, cy, 22, 1);
        copy.dispose();
    }

    /** El centro de la banda en la fila marcada: su línea base menos la mitad visual del texto. */
    private double target() {
        return firstBaselineY + row * spacing - 14;
    }
}