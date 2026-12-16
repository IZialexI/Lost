package juego.ui;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;

import juego.audio.SoundPlayer;
import juego.input.Action;
import juego.input.DeviceType;
import juego.input.Keyboard;
import juego.input.PlayerInput;

/**
 * Menú de pausa. Se dibuja encima de la partida, que {@code Game} deja
 * congelada (sin actualizarla) mientras esté abierto. Salir (Esc / Start)
 * equivale a Continuar.
 */
public final class PauseScreen {

    /** Lo que decidió el jugador en la pausa. */
    public enum Result { CONTINUE, OPTIONS, MAIN_MENU, NONE }

    private static final String[] LABELS = { "Continuar", "Opciones", "Menú principal" };
    private static final Result[] RESULTS = { Result.CONTINUE, Result.OPTIONS, Result.MAIN_MENU };
    /** Velo oscuro para que la partida congelada se vea pero no distraiga. */
    private static final Color VEIL = new Color(0, 0, 0, 170);

    /** Franja opaca de abajo: tapa los controles del HUD para que no se pisen con la ayuda del menú. */
    private static final int FOOTER_HEIGHT = 80;

    private final int width;
    private final int height;
    private final MenuList list;

    public PauseScreen(int width, int height, SoundPlayer sounds) {
        this.width = width;
        this.height = height;
        this.list = new MenuList(sounds, LABELS);
    }

    public Result update(PlayerInput input, Keyboard keyboard, double dt) {
        if (input.wasPressed(Action.EXIT)) {
            return Result.CONTINUE;
        }
        int chosen = list.update(input, keyboard, dt);
        return chosen < 0 ? Result.NONE : RESULTS[chosen];
    }

    /** Dibuja el velo y el menú sobre lo que ya haya pintado (la partida). */
    public void render(Graphics2D g, DeviceType device) {
        g.setColor(VEIL);
        g.fillRect(0, 0, width, height);
        g.setColor(MenuPainter.BACKGROUND);
        g.fillRect(0, height - FOOTER_HEIGHT, width, FOOTER_HEIGHT);
        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setColor(MenuPainter.TEXT);
            copy.setFont(copy.getFont().deriveFont(Font.BOLD, 72f));
            MenuPainter.centered(copy, width, "PAUSA", 230);
            list.render(copy, width, 340);
        } finally {
            copy.dispose();
        }
        MenuPainter.hints(g, height, device, "Continuar");
    }
}
