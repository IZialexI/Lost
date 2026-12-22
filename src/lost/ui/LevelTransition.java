package lost.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Point2D;

/**
 * El paso de una pantalla de Historia a la siguiente: fundido a negro, tarjeta
 * cinematográfica de capítulo con el nombre de la pantalla que llega y su
 * subtítulo, y fundido desde negro. Quien la usa ({@code Game}) carga la
 * pantalla nueva en cuanto empieza el rótulo, con todo tapado.
 */
public final class LevelTransition {

    /** Tramos del paso, en orden. */
    public enum Phase { FADE_OUT, TITLE, FADE_IN, DONE }

    /** Segundos de cada tramo (*propuesta*). */
    static final double FADE_OUT_TIME = 0.8;
    static final double TITLE_TIME = 2.2;
    static final double FADE_IN_TIME = 0.8;
    /** El rótulo entra y sale de negro en este tiempo. */
    private static final double TITLE_FADE = 0.4;

    private final int width;
    private final int height;
    private double time;
    private String title = "";
    private String subtitle = "";

    public LevelTransition(int width, int height) {
        this.width = width;
        this.height = height;
    }

    public void update(double dt) {
        time += dt;
    }

    public Phase phase() {
        if (time < FADE_OUT_TIME) {
            return Phase.FADE_OUT;
        }
        if (time < FADE_OUT_TIME + TITLE_TIME) {
            return Phase.TITLE;
        }
        return time < FADE_OUT_TIME + TITLE_TIME + FADE_IN_TIME ? Phase.FADE_IN : Phase.DONE;
    }

    /** Qué rótulo enseñar: el nombre de la pantalla que llega y, debajo, su subtítulo (puede ir vacío). */
    public void setTitle(String title, String subtitle) {
        this.title = title;
        this.subtitle = subtitle;
    }

    /** Cuánto tapa el negro ahora, de 0 (nada) a 1 (todo). */
    double coverage() {
        return switch (phase()) {
            case FADE_OUT -> time / FADE_OUT_TIME;
            case TITLE -> 1;
            case FADE_IN -> 1 - (time - FADE_OUT_TIME - TITLE_TIME) / FADE_IN_TIME;
            case DONE -> 0;
        };
    }

    /** La capa negra y la tarjeta de inicio de pantalla, por encima de lo que haya pintado. */
    public void render(Graphics2D g) {
        double cover = Math.clamp(coverage(), 0, 1);
        g.setColor(new Color(0x04, 0x06, 0x0D, (int) Math.round(255 * cover)));
        g.fillRect(0, 0, width, height);
        double into = time - FADE_OUT_TIME;
        if (title.isEmpty() || into < 0 || into > TITLE_TIME) {
            return;
        }
        double alpha = Math.min(Math.min(into, TITLE_TIME - into) / TITLE_FADE, 1);
        double expand = Math.min(1, into / 0.45);
        double easedExpand = 1 - Math.pow(1 - expand, 3);
        int a = (int) Math.round(255 * Math.max(alpha, 0));

        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            // Resplandor ambiental violeta-cian muy sutil detrás de la tarjeta.
            copy.setPaint(new RadialGradientPaint(new Point2D.Float(width / 2f, height / 2f), 460f,
                    new float[] { 0f, 0.6f, 1f },
                    new Color[] {
                        new Color(0x6E, 0x2E, 0xDC, (int) (48 * alpha)),
                        new Color(0x20, 0x90, 0xB8, (int) (22 * alpha)),
                        new Color(0x04, 0x06, 0x0D, 0)
                    }));
            copy.fillRect(0, 0, width, height);

            // Tarjeta central con corchetes de esquina y reglas luminosas que se expanden.
            int cardW = 860;
            int cardH = subtitle.isEmpty() ? 160 : 210;
            int cardX = (width - cardW) / 2;
            int cardY = (height - cardH) / 2;
            MenuPainter.chamferPanel(copy, cardX, cardY, cardW, cardH, 16,
                    new Color(0x08, 0x0C, 0x18, (int) (210 * alpha)),
                    new Color(0x40, 0xF0, 0xFF, (int) (130 * alpha)));

            int ruleW = (int) (cardW * 0.78 * easedExpand);
            int cx = width / 2;
            copy.setPaint(new GradientPaint(cx - ruleW / 2, cardY + 26, new Color(0x40, 0xF0, 0xFF, 0),
                    cx, cardY + 26, new Color(0x40, 0xF0, 0xFF, (int) (200 * alpha))));
            copy.fillRect(cx - ruleW / 2, cardY + 26, ruleW / 2, 2);
            copy.setPaint(new GradientPaint(cx, cardY + 26, new Color(0xA8, 0x55, 0xFF, (int) (200 * alpha)),
                    cx + ruleW / 2, cardY + 26, new Color(0xA8, 0x55, 0xFF, 0)));
            copy.fillRect(cx, cardY + 26, ruleW / 2, 2);

            // Título en mayúsculas con sombra magenta.
            String upper = title.toUpperCase();
            copy.setFont(Fonts.title(46f));
            FontMetrics fm = copy.getFontMetrics();
            int tx = (width - fm.stringWidth(upper)) / 2;
            int baseline = subtitle.isEmpty() ? height / 2 + 16 : height / 2 - 4;
            copy.setColor(new Color(0xFF, 0x40, 0xC0, a));
            copy.drawString(upper, tx + 4, baseline + 4);
            copy.setColor(new Color(0x40, 0xF0, 0xFF, a));
            copy.drawString(upper, tx, baseline);

            if (!subtitle.isEmpty()) {
                copy.setFont(Fonts.text(36f));
                copy.setColor(new Color(0xEB, 0xF0, 0xFA, (int) (a * 0.9)));
                MenuPainter.centered(copy, width, subtitle, baseline + 54);
            }

            // Regla inferior simétrica.
            copy.setColor(new Color(0xA8, 0x55, 0xFF, (int) (140 * alpha)));
            copy.setStroke(new BasicStroke(1.5f));
            copy.drawLine(cx - ruleW / 3, cardY + cardH - 22, cx + ruleW / 3, cardY + cardH - 22);
            copy.setStroke(new BasicStroke());
        } finally {
            copy.dispose();
        }
    }
}
