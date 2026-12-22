package lost.ui;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

import lost.audio.SoundPlayer;
import lost.input.DeviceType;
import lost.input.Keyboard;
import lost.input.PlayerInput;

/**
 * Pantalla de fin de partida en Supervivencia: tarjeta de resultados con las
 * rondas sobrevividas y el récord, y las opciones «Otra vez» y «Menú».
 */
public final class GameOverScreen {

    /** Lo que decidió el jugador en esta pantalla. */
    public enum Result { RETRY, MENU, NONE }

    private static final String[] OPTIONS = { "Otra vez", "Menú" };

    private final int width;
    private final int height;
    private final SoundPlayer sounds;
    private final int roundsSurvived;
    private final int record;
    private final MenuList list;

    public GameOverScreen(int width, int height, int roundsSurvived, int record, SoundPlayer sounds) {
        this.width = width;
        this.height = height;
        this.sounds = sounds;
        this.roundsSurvived = roundsSurvived;
        this.record = record;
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

    /** Dibuja la tarjeta de resultados y las opciones con los glifos del dispositivo activo. */
    public void render(Graphics2D g, DeviceType device) {
        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int cardW = 780;
            int cardH = 496;
            int cardX = (width - cardW) / 2;
            int cardY = 82;
            MenuPainter.chamferPanel(copy, cardX, cardY, cardW, cardH, 16,
                    MenuPainter.SURFACE_DARK, new Color(0xF0, 0x46, 0x5A, 155));

            // Franja superior carmesí-magenta de alerta.
            copy.setPaint(new GradientPaint(cardX + 24, cardY, MenuPainter.CRIMSON,
                    cardX + cardW - 24, cardY, MenuPainter.MAGENTA));
            copy.fillRect(cardX + 24, cardY + 2, cardW - 48, 4);

            MenuPainter.title(copy, width, "FIN DE LA PARTIDA", 42f, cardY + 84);

            // Dos cajas de estadísticas bien contrastadas para 8".
            int gap = 24;
            int statW = (cardW - 88 - gap) / 2;
            int statH = 122;
            int statY = cardY + 130;
            int leftX = cardX + 44;
            renderStatTile(copy, leftX, statY, statW, statH, "RONDAS SOBREVIVIDAS",
                    String.valueOf(roundsSurvived), MenuPainter.CYAN);
            renderStatTile(copy, leftX + statW + gap, statY, statW, statH, "RÉCORD HISTÓRICO",
                    String.valueOf(record), MenuPainter.VIOLET);

            list.renderCentered(copy, cardX + 64, cardW - 128, cardY + 344);
        } finally {
            copy.dispose();
        }
        MenuPainter.hints(g, width, height, device, "Menú", true);
    }

    private static void renderStatTile(Graphics2D g, int x, int y, int w, int h, String label, String value, Color accent) {
        MenuPainter.chamferPanel(g, x, y, w, h, 10,
                new Color(0x0C, 0x10, 0x20, 220), new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 120));
        g.setColor(accent);
        g.fillRect(x + 2, y + 10, 4, h - 20);
        g.setFont(Fonts.text(24f));
        g.setColor(MenuPainter.IDLE);
        int lw = g.getFontMetrics().stringWidth(label);
        g.drawString(label, x + (w - lw) / 2, y + 36);
        g.setFont(Fonts.title(42f));
        g.setColor(accent);
        int vw = g.getFontMetrics().stringWidth(value);
        g.drawString(value, x + (w - vw) / 2, y + 96);
    }
}
