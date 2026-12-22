package lost.ui;

import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

import lost.audio.SoundPlayer;
import lost.input.DeviceType;
import lost.input.Keyboard;
import lost.input.PlayerInput;

/**
 * Fin de partida en Historia: tarjeta de caída con el último punto de control
 * y las opciones «Reintentar» o volver al «Menú».
 */
public final class StoryOverScreen {

    /** Lo que decidió el jugador en esta pantalla. */
    public enum Result { RETRY, MENU, NONE }

    private static final String[] OPTIONS = { "Reintentar", "Menú" };

    private final int width;
    private final int height;
    private final SoundPlayer sounds;
    /** Nombre del tramo donde se reaparece, para que se sepa desde dónde se vuelve. */
    private final String checkpointName;
    private final MenuList list;

    public StoryOverScreen(int width, int height, String checkpointName, SoundPlayer sounds) {
        this.width = width;
        this.height = height;
        this.sounds = sounds;
        this.checkpointName = checkpointName;
        this.list = new MenuList(sounds, OPTIONS);
    }

    /** Avanza la navegación un paso y dice qué decidió el jugador. */
    public Result update(PlayerInput input, Keyboard keyboard, double dt) {
        if (MenuNav.isBack(input, keyboard, sounds)) {
            return Result.MENU; // Esc, Start o B/Círculo vuelven al menú.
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
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int cardW = 780;
            int cardH = 480;
            int cardX = (width - cardW) / 2;
            int cardY = 88;
            MenuPainter.chamferPanel(copy, cardX, cardY, cardW, cardH, 16,
                    MenuPainter.SURFACE_DARK, new Color(0xF0, 0x46, 0x5A, 155));

            copy.setPaint(new GradientPaint(cardX + 24, cardY, MenuPainter.CRIMSON,
                    cardX + cardW - 24, cardY, MenuPainter.MAGENTA));
            copy.fillRect(cardX + 24, cardY + 2, cardW - 48, 4);

            renderTitle(copy, cardY + 96);

            // Caja del punto de control.
            int boxW = cardW - 104;
            int boxX = cardX + 52;
            int boxY = cardY + 148;
            int boxH = 92;
            MenuPainter.chamferPanel(copy, boxX, boxY, boxW, boxH, 10,
                    new Color(0x0C, 0x10, 0x20, 220), MenuPainter.BORDER_CYAN);
            copy.setColor(MenuPainter.CYAN);
            copy.fillRect(boxX + 2, boxY + 10, 4, boxH - 20);
            copy.setFont(Fonts.text(24f));
            copy.setColor(MenuPainter.CYAN);
            MenuPainter.centered(copy, width, "ÚLTIMO PUNTO DE CONTROL", boxY + 30);
            copy.setFont(Fonts.text(42f));
            copy.setColor(MenuPainter.TEXT);
            MenuPainter.centered(copy, width, checkpointName, boxY + 74);

            list.renderCentered(copy, cardX + 64, cardW - 128, cardY + 328);
        } finally {
            copy.dispose();
        }
        MenuPainter.hints(g, width, height, device, "Menú", true);
    }

    /**
     * «HAS CAÍDO» a mano: la Press Start 2P dibuja la «Í» como si fuera
     * minúscula, así que se escribe la I mayúscula normal y se le pinta la
     * tilde encima. Mismo estilo que {@link MenuPainter#title}: cian con
     * sombra magenta desplazada 4 px.
     */
    private void renderTitle(Graphics2D g, int baseline) {
        float size = 50f;
        g.setFont(Fonts.title(size));
        FontMetrics fm = g.getFontMetrics();
        String prefix = "HAS CA";
        String rest = "DO";
        int fullW = fm.stringWidth(prefix + "I" + rest);
        int x = (width - fullW) / 2;
        int iX = x + fm.stringWidth(prefix);
        int iWidth = fm.charWidth('I');
        int block = Math.round(size / 8);
        int mid = iX + iWidth / 2 - block / 2;
        int top = baseline - (int) size - 3 * block;
        for (int pass = 0; pass < 2; pass++) {
            int dx = pass == 0 ? 4 : 0;
            g.setColor(pass == 0 ? MenuPainter.MAGENTA : MenuPainter.CYAN);
            g.drawString(prefix, x + dx, baseline + dx);
            g.drawString("I", iX + dx, baseline + dx);
            g.drawString(rest, iX + iWidth + dx, baseline + dx);
            g.fillRect(mid + dx, top + block + dx, block, block);
            g.fillRect(mid + block + dx, top + dx, block, block);
        }
        MenuPainter.accentRule(g, width / 2, baseline + 18, Math.max(320, fullW + 40), MenuPainter.CRIMSON, MenuPainter.MAGENTA);
    }
}
