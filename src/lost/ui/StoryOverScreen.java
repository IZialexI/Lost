package lost.ui;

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
            MenuPainter.title(copy, width, "HAS CAÍDO", 56f, 170);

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
}
