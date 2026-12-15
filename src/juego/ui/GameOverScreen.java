package juego.ui;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;

import juego.input.Action;
import juego.input.DeviceType;
import juego.input.Keyboard;
import juego.input.PlayerInput;

/**
 * Pantalla de fin de partida: las cifras de la partida (rondas
 * sobrevividas y récord) y las opciones «Otra vez» y «Menú», con la misma
 * navegación que el menú de entrada.
 */
public final class GameOverScreen {

    /** Lo que decidió el jugador en esta pantalla. */
    public enum Result { RETRY, MENU, NONE }

    private static final String[] OPTIONS = { "Otra vez", "Menú" };

    private static final Color BACKGROUND = new Color(20, 20, 30);
    private static final Color TEXT = new Color(235, 235, 235);
    private static final Color DIM = new Color(120, 120, 130);

    private final int width;
    private final int height;
    private final int roundsSurvived;
    private final int record;
    private final MenuNav nav = new MenuNav(OPTIONS.length);

    public GameOverScreen(int width, int height, int roundsSurvived, int record) {
        this.width = width;
        this.height = height;
        this.roundsSurvived = roundsSurvived;
        this.record = record;
    }

    /** Avanza la navegación un paso y dice qué decidió el jugador. */
    public Result update(PlayerInput input, Keyboard keyboard, double dt) {
        if (input.wasPressed(Action.EXIT)) {
            return Result.MENU; // ESC o START vuelven al menú.
        }
        if (nav.update(input, keyboard, dt)) {
            return nav.selected() == 0 ? Result.RETRY : Result.MENU;
        }
        return Result.NONE;
    }

    /** Dibuja las cifras y las opciones con los glifos del dispositivo activo. */
    public void render(Graphics2D g, DeviceType device) {
        g.setColor(BACKGROUND);
        g.fillRect(0, 0, width, height);

        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setColor(TEXT);
            copy.setFont(copy.getFont().deriveFont(Font.BOLD, 64f));
            drawCentered(copy, "FIN DE LA PARTIDA", 170);

            copy.setFont(copy.getFont().deriveFont(Font.PLAIN, 32f));
            drawCentered(copy, "Rondas sobrevividas: " + roundsSurvived, 260);
            drawCentered(copy, "Récord: " + record, 310);

            copy.setFont(copy.getFont().deriveFont(Font.BOLD, 40f));
            for (int i = 0; i < OPTIONS.length; i++) {
                boolean selected = i == nav.selected();
                copy.setColor(selected ? TEXT : DIM);
                drawCentered(copy, (selected ? "▶ " : "") + OPTIONS[i], 420 + i * 64);
            }
        } finally {
            copy.dispose();
        }
        renderHints(g, device);
    }

    /** Glifos de control actuales, según el dispositivo usado por última vez. */
    private void renderHints(Graphics2D g, DeviceType device) {
        int size = 28;
        int y = height - 70;
        int x = 24;
        x += Glyphs.drawPrompt(g, Action.MOVE_UP, "Mover", device, x, y, size) + 24;
        x += Glyphs.drawPrompt(g, Action.JUMP, "Confirmar", device, x, y, size) + 24;
        Glyphs.drawPrompt(g, Action.EXIT, "Menú", device, x, y, size);
    }

    /** Texto centrado horizontalmente, con su base a la y dada. */
    private void drawCentered(Graphics2D g, String text, int baselineY) {
        FontMetrics metrics = g.getFontMetrics();
        g.drawString(text, (width - metrics.stringWidth(text)) / 2, baselineY);
    }
}