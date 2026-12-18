package lost.ui;

import java.awt.Font;
import java.awt.Graphics2D;

import lost.audio.SoundPlayer;
import lost.input.Action;
import lost.input.DeviceType;
import lost.input.Keyboard;
import lost.input.PlayerInput;

/**
 * Menú del Modo Historia: continuar la partida guardada, empezar de cero o
 * elegir pantalla en el selector. Sin partida guardada, «Continuar» sale
 * deshabilitado y la selección empieza en «Nueva partida».
 */
public final class StoryMenuScreen {

    /** Lo que decidió el jugador en este menú. */
    public enum Result { CONTINUE, NEW_GAME, LEVEL_SELECT, BACK, NONE }

    private static final String[] LABELS = { "Continuar", "Nueva partida", "Selector de niveles", "Volver" };
    private static final Result[] RESULTS = { Result.CONTINUE, Result.NEW_GAME, Result.LEVEL_SELECT, Result.BACK };
    /** Sin partida, «Continuar» no puede decir «Próximamente»: dice por qué no se puede. */
    private static final String NO_SAVE_SUFFIX = "  (sin partida)";
    private static final int CONTINUE_INDEX = 0;
    private static final int NEW_GAME_INDEX = 1;

    private final int width;
    private final int height;
    /** Dónde se quedó la partida guardada, o {@code null} si no hay ninguna. */
    private final String savedAt;
    private final MenuList list;

    public StoryMenuScreen(int width, int height, SoundPlayer sounds, String savedAt) {
        this.width = width;
        this.height = height;
        this.savedAt = savedAt;
        boolean[] enabled = { true, true, true, true };
        if (savedAt == null) {
            enabled[CONTINUE_INDEX] = false;
        }
        this.list = new MenuList(sounds, LABELS, enabled, NO_SAVE_SUFFIX);
        if (savedAt == null) {
            list.select(NEW_GAME_INDEX); // Empezar de cero es lo primero que se puede confirmar.
        }
    }

    /** Avanza la navegación un paso y dice qué decidió el jugador. */
    public Result update(PlayerInput input, Keyboard keyboard, double dt) {
        if (input.wasPressed(Action.EXIT)) {
            return Result.BACK; // ESC o START vuelven al menú principal.
        }
        int chosen = list.update(input, keyboard, dt);
        return chosen < 0 ? Result.NONE : RESULTS[chosen];
    }

    /** Dibuja el menú; con partida guardada, dónde se quedó, en pequeño bajo el título. */
    public void render(Graphics2D g, DeviceType device) {
        MenuPainter.background(g, width, height);
        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setColor(MenuPainter.TEXT);
            copy.setFont(copy.getFont().deriveFont(Font.BOLD, 64f));
            MenuPainter.centered(copy, width, "Modo Historia", 180);

            if (savedAt != null) {
                copy.setFont(copy.getFont().deriveFont(Font.PLAIN, 26f));
                copy.setColor(MenuPainter.DIM);
                MenuPainter.centered(copy, width, savedAt, 235);
            }

            list.render(copy, width, 330);
        } finally {
            copy.dispose();
        }
        MenuPainter.hints(g, height, device, "Volver");
    }
}