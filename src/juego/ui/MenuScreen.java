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
 * Menú de entrada: título, opciones «Jugar» y «Salir» y los glifos de
 * control según el dispositivo activo. El juego arranca en este menú, no
 * directamente en la partida.
 */
public final class MenuScreen {

    /** Lo que decidió el jugador en este menú. */
    public enum Result { PLAY, QUIT, NONE }

    private static final String TITLE = "JUEGO";
    private static final String[] OPTIONS = { "Jugar", "Salir" };

    private static final Color BACKGROUND = new Color(20, 20, 30);
    private static final Color TEXT = new Color(235, 235, 235);
    private static final Color DIM = new Color(120, 120, 130);

    private final int width;
    private final int height;
    private final MenuNav nav = new MenuNav(OPTIONS.length);
    private int record;

    public MenuScreen(int width, int height) {
        this.width = width;
        this.height = height;
    }

    /** Rondas máximas alcanzadas, para mostrarlas bajo el título. */
    public void setRecord(int record) {
        this.record = record;
    }

    /** Avanza la navegación un paso y dice qué decidió el jugador. */
    public Result update(PlayerInput input, Keyboard keyboard, double dt) {
        if (input.wasPressed(Action.EXIT)) {
            return Result.QUIT; // ESC o START salen directo, sin navegar.
        }
        if (nav.update(input, keyboard, dt)) {
            return nav.selected() == 0 ? Result.PLAY : Result.QUIT;
        }
        return Result.NONE;
    }

    /** Dibuja el menú: título, opciones y los glifos del dispositivo activo. */
    public void render(Graphics2D g, DeviceType device) {
        g.setColor(BACKGROUND);
        g.fillRect(0, 0, width, height);

        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setColor(TEXT);
            copy.setFont(copy.getFont().deriveFont(Font.BOLD, 96f));
            drawCentered(copy, TITLE, height / 2 - 190);

            // El récord persistente, debajo del título.
            copy.setFont(copy.getFont().deriveFont(Font.PLAIN, 26f));
            copy.setColor(DIM);
            drawCentered(copy, "Récord: " + record, height / 2 - 140);

            copy.setColor(TEXT);
            copy.setFont(copy.getFont().deriveFont(Font.BOLD, 40f));
            for (int i = 0; i < OPTIONS.length; i++) {
                boolean selected = i == nav.selected();
                copy.setColor(selected ? TEXT : DIM);
                drawCentered(copy, (selected ? "▶ " : "") + OPTIONS[i], height / 2 + i * 64);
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
        Glyphs.drawPrompt(g, Action.EXIT, "Salir", device, x, y, size);
    }

    /** Texto centrado horizontalmente, con su base a la y dada. */
    private void drawCentered(Graphics2D g, String text, int baselineY) {
        FontMetrics metrics = g.getFontMetrics();
        g.drawString(text, (width - metrics.stringWidth(text)) / 2, baselineY);
    }
}