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
 * Menú de pausa. Se dibuja como una tarjeta cyberpunk centrada encima de la
 * partida congelada ({@code Game} deja de actualizar el {@code World}). Salir
 * (Esc / Start) o B / Círculo equivalen a Continuar.
 */
public final class PauseScreen {

    /** Lo que decidió el jugador en la pausa. */
    public enum Result { CONTINUE, OPTIONS, MAIN_MENU, NONE }

    private static final String[] LABELS = { "Continuar", "Opciones", "Menú principal" };
    private static final Result[] RESULTS = { Result.CONTINUE, Result.OPTIONS, Result.MAIN_MENU };
    /** Velo oscuro azulado para separar la tarjeta de la partida congelada. */
    private static final Color VEIL = new Color(0x05, 0x07, 0x12, 185);

    private final int width;
    private final int height;
    private final SoundPlayer sounds;
    private final MenuList list;

    public PauseScreen(int width, int height, SoundPlayer sounds) {
        this.width = width;
        this.height = height;
        this.sounds = sounds;
        this.list = new MenuList(sounds, LABELS);
    }

    public Result update(PlayerInput input, Keyboard keyboard, double dt) {
        if (MenuNav.isBack(input, keyboard, sounds)) {
            return Result.CONTINUE;
        }
        int chosen = list.update(input, keyboard, dt);
        return chosen < 0 ? Result.NONE : RESULTS[chosen];
    }

    /** Dibuja el velo, la tarjeta de pausa y la barra inferior de ayuda sobre la partida. */
    public void render(Graphics2D g, DeviceType device) {
        g.setColor(VEIL);
        g.fillRect(0, 0, width, height);
        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int cardW = 560;
            int cardH = 382;
            int cardX = (width - cardW) / 2;
            int cardY = (height - MenuPainter.HINT_BAR_HEIGHT - cardH) / 2;

            MenuPainter.chamferPanel(copy, cardX, cardY, cardW, cardH, 16,
                    MenuPainter.SURFACE_DARK, MenuPainter.BORDER_CYAN);
            // Barra luminosa superior violeta-cian.
            copy.setPaint(new GradientPaint(cardX + 20, cardY, MenuPainter.CYAN,
                    cardX + cardW - 20, cardY, MenuPainter.VIOLET));
            copy.fillRect(cardX + 24, cardY + 2, cardW - 48, 3);

            MenuPainter.title(copy, width, "PAUSA", 48f, cardY + 84);
            list.renderCentered(copy, cardX + 28, cardW - 56, cardY + 186);
        } finally {
            copy.dispose();
        }
        MenuPainter.hints(g, width, height, device, "Continuar", true);
    }
}
