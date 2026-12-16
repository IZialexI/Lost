package juego.ui;

import java.awt.Font;
import java.awt.Graphics2D;

import juego.audio.SoundPlayer;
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

    private final int width;
    private final int height;
    private final int roundsSurvived;
    private final int record;
    private final MenuList list;

    public GameOverScreen(int width, int height, int roundsSurvived, int record, SoundPlayer sounds) {
        this.width = width;
        this.height = height;
        this.roundsSurvived = roundsSurvived;
        this.record = record;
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

    /** Dibuja las cifras y las opciones con los glifos del dispositivo activo. */
    public void render(Graphics2D g, DeviceType device) {
        MenuPainter.background(g, width, height);
        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setColor(MenuPainter.TEXT);
            copy.setFont(copy.getFont().deriveFont(Font.BOLD, 64f));
            MenuPainter.centered(copy, width, "FIN DE LA PARTIDA", 170);

            copy.setFont(copy.getFont().deriveFont(Font.PLAIN, 32f));
            MenuPainter.centered(copy, width, "Rondas sobrevividas: " + roundsSurvived, 260);
            MenuPainter.centered(copy, width, "Récord: " + record, 310);

            list.render(copy, width, 420);
        } finally {
            copy.dispose();
        }
        MenuPainter.hints(g, height, device, "Menú");
    }
}
