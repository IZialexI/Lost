package lost.ui;

import java.awt.BasicStroke;
import java.awt.FontMetrics;
import java.awt.Graphics2D;

import lost.audio.SoundPlayer;
import lost.input.Action;
import lost.input.DeviceType;
import lost.input.Keyboard;
import lost.input.PlayerInput;

/**
 * Fin de partida en Historia: «Reintentar» desde el último punto de control
 * o volver al «Menú». Mismo estilo y navegación que la de Supervivencia,
 * pero sin rondas ni récord.
 */
public final class StoryOverScreen {

    /** Lo que decidió el jugador en esta pantalla. */
    public enum Result { RETRY, MENU, NONE }

    private static final String[] OPTIONS = { "Reintentar", "Menú" };

    private final int width;
    private final int height;
    /** Nombre del tramo donde se reaparece, para que se sepa desde dónde se vuelve. */
    private final String checkpointName;
    private final MenuList list;

    public StoryOverScreen(int width, int height, String checkpointName, SoundPlayer sounds) {
        this.width = width;
        this.height = height;
        this.checkpointName = checkpointName;
        this.list = new MenuList(sounds, OPTIONS);
    }

    /** Avanza la navegación un paso y dice qué decidió el jugador. */
    public Result update(PlayerInput input, Keyboard keyboard, double dt) {
        if (input.wasPressed(Action.EXIT)) {
            return Result.MENU; // ESC o START vuelven al menú.
        }
        int chosen = list.update(input, keyboard, dt);
        if (chosen < 0) {
            return Result.NONE;
        }
        return chosen == 0 ? Result.RETRY : Result.MENU;
    }

    public void render(Graphics2D g, DeviceType device) {
        Graphics2D copy = (Graphics2D) g.create();
        try {
            renderTitle(copy);

            MenuPainter.panel(copy, width / 2 - 390, 232, 780, 60);
            copy.setFont(Fonts.text(40f));
            copy.setColor(MenuPainter.IDLE);
            MenuPainter.centered(copy, width, "Último punto de control: " + checkpointName, 270);

            list.render(copy, width, 420);
        } finally {
            copy.dispose();
        }
        MenuPainter.hints(g, height, device, "Menú");
    }

    /**
     * «HAS CAÍDO» a mano: la Press Start 2P dibuja la «Í» como si fuera
     * minúscula, así que se escribe la I mayúscula normal y se le pinta la
     * tilde encima. Mismo estilo que {@link MenuPainter#title}: cian con
     * sombra magenta desplazada 4 px.
     */
    private void renderTitle(Graphics2D g) {
        float size = 56f;
        g.setFont(Fonts.title(size));
        FontMetrics fm = g.getFontMetrics();
        String prefix = "HAS CA";
        String rest = "DO";
        int x = (width - fm.stringWidth(prefix + "I" + rest)) / 2;
        int iX = x + fm.stringWidth(prefix);
        int iWidth = fm.charWidth('I');
        int baseline = 170;
        for (int pass = 0; pass < 2; pass++) {
            int dx = pass * 4; // La sombra magenta va desplazada, como en los títulos.
            g.setColor(pass == 0 ? MenuPainter.MAGENTA : MenuPainter.CYAN);
            g.drawString(prefix, x + dx, baseline + dx);
            g.drawString("I", iX + dx, baseline + dx);
            g.drawString(rest, iX + iWidth + dx, baseline + dx);
        }
        // La tilde, un zigzag pixel por encima de la I (el glyph ocupa todo
        // el alto tipográfico, así que se apoya con un hueco justo sobre él).
        g.setColor(MenuPainter.CYAN);
        g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        int mid = iX + iWidth / 2;
        int top = baseline - (int) size - 12;
        g.drawLine(mid - 9, top + 5, mid - 3, top);
        g.drawLine(mid - 3, top, mid + 3, top + 5);
        g.drawLine(mid + 3, top + 5, mid + 9, top);
        g.setStroke(new BasicStroke());
    }
}
