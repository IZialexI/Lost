package juego.ui;

import java.awt.Font;
import java.awt.Graphics2D;

import juego.audio.SoundPlayer;
import juego.input.Action;
import juego.input.DeviceType;
import juego.input.Keyboard;
import juego.input.PlayerInput;

/**
 * Submenú de opciones, el mismo desde el menú principal y desde la pausa.
 * Solo funcionan la prueba de entrada y volver; el resto está a la vista pero
 * en gris.
 */
public final class OptionsScreen {

    /** Lo que decidió el jugador en este submenú. */
    public enum Result { INPUT_TEST, BACK, NONE }

    private static final String[] LABELS = { "Prueba de entrada", "Controles", "Vídeo", "Sonido", "Volver" };
    private static final boolean[] ENABLED = { true, false, false, false, true };
    private static final Result[] RESULTS = { Result.INPUT_TEST, Result.NONE, Result.NONE, Result.NONE, Result.BACK };

    private final int width;
    private final int height;
    private final MenuList list;

    public OptionsScreen(int width, int height, SoundPlayer sounds) {
        this.width = width;
        this.height = height;
        this.list = new MenuList(sounds, LABELS, ENABLED);
    }

    public Result update(PlayerInput input, Keyboard keyboard, double dt) {
        if (input.wasPressed(Action.EXIT)) {
            return Result.BACK;
        }
        int chosen = list.update(input, keyboard, dt);
        return chosen < 0 ? Result.NONE : RESULTS[chosen];
    }

    public void render(Graphics2D g, DeviceType device) {
        MenuPainter.background(g, width, height);
        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setColor(MenuPainter.TEXT);
            copy.setFont(copy.getFont().deriveFont(Font.BOLD, 64f));
            MenuPainter.centered(copy, width, "Opciones", 180);
            list.render(copy, width, 300);
        } finally {
            copy.dispose();
        }
        MenuPainter.hints(g, height, device, "Volver");
    }
}
