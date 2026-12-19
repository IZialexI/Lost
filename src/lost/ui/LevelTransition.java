package lost.ui;

import java.awt.Color;
import java.awt.Graphics2D;

/**
 * El paso de una pantalla de Historia a la siguiente: fundido a negro, rótulo
 * con el nombre de la pantalla que llega y fundido desde negro. Solo lleva la
 * cuenta del tiempo y pinta la capa negra con el rótulo; quien la usa
 * ({@code Game}) carga la pantalla nueva en cuanto empieza el rótulo, que es
 * cuando todo está tapado.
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

    /** La capa negra y el rótulo, por encima de lo que haya pintado. */
    public void render(Graphics2D g) {
        double cover = Math.clamp(coverage(), 0, 1);
        g.setColor(new Color(0, 0, 0, (int) Math.round(255 * cover)));
        g.fillRect(0, 0, width, height);
        double into = time - FADE_OUT_TIME;
        if (title.isEmpty() || into < 0 || into > TITLE_TIME) {
            return;
        }
        double alpha = Math.min(Math.min(into, TITLE_TIME - into) / TITLE_FADE, 1);
        int a = (int) Math.round(255 * Math.max(alpha, 0));
        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setFont(Fonts.title(48f));
            java.awt.FontMetrics fm = copy.getFontMetrics();
            int x = (width - fm.stringWidth(title.toUpperCase())) / 2;
            int baseline = height / 2;
            copy.setColor(new Color(0xFF, 0x40, 0xC0, a)); // Sombra magenta, como en los menús.
            copy.drawString(title.toUpperCase(), x + 4, baseline + 4);
            copy.setColor(new Color(0x40, 0xF0, 0xFF, a));
            copy.drawString(title.toUpperCase(), x, baseline);
            if (!subtitle.isEmpty()) {
                copy.setFont(Fonts.text(34f));
                copy.setColor(new Color(0xEB, 0xEB, 0xEB, (int) (a * 0.8f)));
                MenuPainter.centered(copy, width, subtitle, baseline + 50);
            }
        } finally {
            copy.dispose();
        }
    }
}
