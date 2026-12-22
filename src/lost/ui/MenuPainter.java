package lost.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Polygon;

import lost.input.Action;
import lost.input.DeviceType;

/**
 * Lenguaje visual compartido por todos los menús, tarjetas y el HUD: paleta
 * cyberpunk centralizada, paneles con esquinas en chaflán, insignias, títulos
 * y la barra inferior de glifos de ayuda.
 */
public final class MenuPainter {

    /** Paleta cyberpunk del juego: cian eléctrico, violeta de Eclipse, magenta, ámbar y fondo nocturno. */
    public static final Color CYAN = new Color(0x40, 0xF0, 0xFF);
    public static final Color MAGENTA = new Color(0xFF, 0x40, 0xC0);
    public static final Color VIOLET = new Color(0xA8, 0x55, 0xFF);
    public static final Color AMBER = new Color(0xFF, 0xB8, 0x40);
    public static final Color CRIMSON = new Color(0xF0, 0x46, 0x5A);
    public static final Color BACKGROUND = new Color(0x08, 0x0B, 0x14);
    public static final Color SURFACE = new Color(0x09, 0x0D, 0x1A, 205);
    public static final Color SURFACE_DARK = new Color(0x05, 0x08, 0x12, 224);
    public static final Color BORDER_CYAN = new Color(0x40, 0xF0, 0xFF, 110);
    public static final Color BORDER_VIOLET = new Color(0xA8, 0x55, 0xFF, 125);
    public static final Color TEXT = new Color(0xF0, 0xF4, 0xFA);
    /** Opción que se puede elegir pero no está marcada. */
    public static final Color IDLE = new Color(184, 192, 212);
    /** Texto secundario y opciones deshabilitadas. */
    public static final Color DIM = new Color(108, 114, 134);

    /** Alto de la barra inferior de ayuda en los menús. */
    static final int HINT_BAR_HEIGHT = 54;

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
     * Título con el estilo del juego: Press Start 2P en cian con sombra
     * magenta desplazada 4 px y una regla fina luminosa debajo.
     */
    static void title(Graphics2D g, int width, String text, float size, int baseline) {
        g.setFont(Fonts.title(size));
        FontMetrics fm = g.getFontMetrics();
        int textW = fm.stringWidth(text);
        int x = (width - textW) / 2;
        g.setColor(MAGENTA);
        g.drawString(text, x + 4, baseline + 4);
        g.setColor(CYAN);
        g.drawString(text, x, baseline);
        accentRule(g, width / 2, baseline + 16, Math.min(width - 140, Math.max(260, textW + 40)), CYAN, VIOLET);
    }

    /** Línea horizontal simétrica de acento técnico con un rombo central. */
    static void accentRule(Graphics2D g, int centerX, int y, int ruleWidth, Color leftColor, Color rightColor) {
        int half = ruleWidth / 2;
        g.setPaint(new GradientPaint(centerX - half, y, new Color(leftColor.getRed(), leftColor.getGreen(), leftColor.getBlue(), 0),
                centerX, y, new Color(leftColor.getRed(), leftColor.getGreen(), leftColor.getBlue(), 190)));
        g.fillRect(centerX - half, y, half, 2);
        g.setPaint(new GradientPaint(centerX, y, new Color(rightColor.getRed(), rightColor.getGreen(), rightColor.getBlue(), 190),
                centerX + half, y, new Color(rightColor.getRed(), rightColor.getGreen(), rightColor.getBlue(), 0)));
        g.fillRect(centerX, y, half, 2);
        g.setColor(CYAN);
        g.fillPolygon(new int[] { centerX, centerX + 5, centerX, centerX - 5 },
                new int[] { y - 4, y + 1, y + 6, y + 1 }, 4);
    }

    /** Panel cyberpunk con esquinas cortadas en chaflán, fondo oscuro translúcido y remates de esquina. */
    public static void chamferPanel(Graphics2D g, int x, int y, int width, int height, int cut) {
        chamferPanel(g, x, y, width, height, cut, SURFACE, BORDER_CYAN);
    }

    /** Variante con colores propios (para tarjetas de alerta, HUD o acentos violeta/carmesí). */
    public static void chamferPanel(Graphics2D g, int x, int y, int width, int height, int cut, Color fill, Color border) {
        int c = Math.max(4, Math.min(cut, Math.min(width, height) / 3));
        Polygon shape = chamferRect(x, y, width, height, c);
        g.setColor(fill);
        g.fillPolygon(shape);
        g.setColor(border);
        g.setStroke(new BasicStroke(1.5f));
        g.drawPolygon(shape);
        // Pequeños acentos brillantes en las esquinas superior izquierda e inferior derecha.
        int tick = Math.min(18, Math.max(8, c));
        g.setColor(new Color(border.getRed(), border.getGreen(), border.getBlue(), Math.min(255, border.getAlpha() + 110)));
        g.setStroke(new BasicStroke(2.2f));
        g.drawLine(x + c, y, x + c + tick, y);
        g.drawLine(x, y + c, x, y + c + tick);
        g.drawLine(x + width - c - tick, y + height, x + width - c, y + height);
        g.drawLine(x + width, y + height - c - tick, x + width, y + height - c);
        g.setStroke(new BasicStroke());
    }

    /** Polígono rectangular con las cuatro esquinas cortadas en chaflán. */
    public static Polygon chamferRect(int x, int y, int w, int h, int c) {
        return new Polygon(
                new int[] { x + c, x + w - c, x + w, x + w, x + w - c, x + c, x, x },
                new int[] { y, y, y + c, y + h - c, y + h, y + h, y + h - c, y + c }, 8);
    }

    /** Panel translúcido con borde cian tenue, detrás de un bloque de texto. */
    static void panel(Graphics2D g, int x, int y, int width, int height) {
        chamferPanel(g, x, y, width, height, 14);
    }

    /** Pastilla / insignia compacta con texto centrado (p. ej. «SÍ», «NO», «RÉCORD», «BLOQUEADA»). */
    static void badge(Graphics2D g, int x, int y, int w, int h, String text, Color accent, boolean lit) {
        Polygon pill = chamferRect(x, y, w, h, Math.min(7, h / 3));
        g.setColor(lit
                ? new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 46)
                : new Color(0x0E, 0x12, 0x20, 210));
        g.fillPolygon(pill);
        g.setColor(lit
                ? new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 210)
                : new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 85));
        g.setStroke(new BasicStroke(1.5f));
        g.drawPolygon(pill);
        g.setStroke(new BasicStroke());
        g.setColor(lit ? TEXT : DIM);
        FontMetrics fm = g.getFontMetrics();
        int tx = x + (w - fm.stringWidth(text)) / 2;
        int ty = y + (h - fm.getHeight()) / 2 + fm.getAscent();
        g.drawString(text, tx, ty);
    }

    /** Texto centrado horizontalmente, con su base a la y dada. */
    static void centered(Graphics2D g, int width, String text, int baselineY) {
        FontMetrics metrics = g.getFontMetrics();
        g.drawString(text, (width - metrics.stringWidth(text)) / 2, baselineY);
    }

    /** Franja inferior oscura sobre la que descansan los glifos de ayuda (tapa los del HUD en pausa). */
    static void hintBar(Graphics2D g, int width, int height) {
        int top = height - HINT_BAR_HEIGHT;
        g.setColor(new Color(0x05, 0x07, 0x10, 244));
        g.fillRect(0, top, width, HINT_BAR_HEIGHT);
        g.setPaint(new GradientPaint(0, top, new Color(0x40, 0xF0, 0xFF, 110),
                width, top, new Color(0xA8, 0x55, 0xFF, 60)));
        g.fillRect(0, top, width, 1);
    }

    /**
     * Fila de ayuda abajo a la izquierda, con franja de soporte y glifos del
     * dispositivo activo. Por defecto muestra B / Círculo en mando para volver.
     */
    static int hints(Graphics2D g, int height, DeviceType device, String exitLabel) {
        return hints(g, 1280, height, device, exitLabel, !"Salir".equals(exitLabel));
    }

    /**
     * Fila de ayuda inferior con opción de usar el glifo de «Atrás» (B / ○ / Esc)
     * o el de «Salir» ({@link Action#EXIT}, en la portada principal).
     */
    static int hints(Graphics2D g, int width, int height, DeviceType device, String exitLabel, boolean useBackGlyph) {
        hintBar(g, width, height);
        int size = 30;
        int y = height - HINT_BAR_HEIGHT + (HINT_BAR_HEIGHT - size) / 2;
        int x = 32;
        x += Glyphs.drawPrompt(g, Action.MOVE_UP, "Mover", device, x, y, size) + 30;
        x += Glyphs.drawPrompt(g, Action.JUMP, "Confirmar", device, x, y, size) + 30;
        if (useBackGlyph) {
            return x + Glyphs.drawBackPrompt(g, exitLabel, device, x, y, size);
        }
        return x + Glyphs.drawPrompt(g, Action.EXIT, exitLabel, device, x, y, size);
    }

    /** Detrás de la fila de ayuda (que acaba en {@code end}): izquierda y derecha, y qué cambian. */
    static void adjustHint(Graphics2D g, int height, DeviceType device, String label, int end) {
        int size = 30;
        int y = height - HINT_BAR_HEIGHT + (HINT_BAR_HEIGHT - size) / 2;
        int x = end + 30;
        x += Glyphs.draw(g, Action.MOVE_LEFT, device, x, y, size) + size / 4;
        Glyphs.drawPrompt(g, Action.MOVE_RIGHT, label, device, x, y, size);
    }
}
