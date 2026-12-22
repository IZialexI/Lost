package lost.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Polygon;

/**
 * La banda de foco de la opción marcada: franja cyberpunk con esquinas en
 * chaflán, barra luminosa cian en el borde izquierdo y marcador triangular
 * animado. Al cambiar de opción se desliza hasta la fila elegida en 0,08 s;
 * la primera vez aparece ya puesta, sin deslizarse al abrir el menú.
 */
final class SelectionBand {

    /** Segundos que tarda la banda en recorrer una fila entera. */
    private static final double SLIDE_TIME = 0.08;
    /** Margen horizontal por defecto cuando la banda va a pantalla completa. */
    private static final int DEFAULT_MARGIN = 64;

    private final int spacing;
    /** Línea base de la primera fila; -1 hasta el primer dibujo. */
    private int firstBaselineY = -1;
    private int row;
    /** Centro vertical actual de la banda; NaN hasta el primer dibujo. */
    private double y = Double.NaN;
    /** Reloj ligero para pulsar el marcador de foco. */
    private double pulse;

    SelectionBand(int spacing) {
        this.spacing = spacing;
    }

    /** La fila marcada. */
    void select(int row) {
        this.row = row;
    }

    /** Desliza la banda hacia la fila marcada y anima el pulso del foco. */
    void animate(double dt) {
        pulse += dt;
        if (Double.isNaN(y) || firstBaselineY < 0) {
            return;
        }
        double delta = target() - y;
        double step = spacing / SLIDE_TIME * dt; // Una fila entera en SLIDE_TIME.
        y = Math.abs(delta) <= step ? target() : y + Math.signum(delta) * step;
    }

    /** Dibuja la banda a ancho completo con márgenes estándar. */
    void layoutAndDraw(Graphics2D g, int width, int firstBaselineY) {
        layoutAndDraw(g, DEFAULT_MARGIN, width - DEFAULT_MARGIN * 2, firstBaselineY);
    }

    /**
     * Dibuja la banda acotada a una columna o panel ({@code left}, {@code bandWidth}),
     * evitando que sobresalga de su contenedor.
     */
    void layoutAndDraw(Graphics2D g, int left, int bandWidth, int firstBaselineY) {
        if (this.firstBaselineY != firstBaselineY) {
            this.firstBaselineY = firstBaselineY;
            y = Double.NaN;
        }
        if (Double.isNaN(y)) {
            y = target();
        }
        int cy = (int) Math.round(y);
        int height = Math.min(54, Math.max(30, spacing - 8));
        int top = cy - height / 2;
        int cut = Math.min(12, height / 3);
        Polygon shape = MenuPainter.chamferRect(left, top, bandWidth, height, cut);

        Graphics2D copy = (Graphics2D) g.create();
        try {
            // Relleno degradado de cian tenue a violeta tenue para marcar foco sin tapar el texto.
            copy.setPaint(new GradientPaint(left, cy, new Color(0x40, 0xF0, 0xFF, 44),
                    left + bandWidth, cy, new Color(0xA8, 0x55, 0xFF, 20)));
            copy.fillPolygon(shape);

            // Borde luminoso del foco.
            copy.setColor(new Color(0x40, 0xF0, 0xFF, 165));
            copy.setStroke(new BasicStroke(1.8f));
            copy.drawPolygon(shape);
            copy.setStroke(new BasicStroke());

            // Barra vertical de acento cian en el flanco izquierdo.
            copy.setColor(MenuPainter.CYAN);
            copy.fillRect(left + 2, top + cut / 2, 4, height - cut);

            // Marcador triangular con ligero latido horizontal.
            int nudge = (int) Math.round(2 * Math.sin(pulse * 5.0));
            int arrowSize = Math.min(18, Math.max(12, height / 3));
            copy.setColor(MenuPainter.CYAN);
            MenuPainter.arrow(copy, left + 18 + nudge, cy, arrowSize, 1);
        } finally {
            copy.dispose();
        }
    }

    /** El centro de la banda en la fila marcada: su línea base menos la mitad visual del texto. */
    private double target() {
        return firstBaselineY + row * spacing - 13;
    }
}
