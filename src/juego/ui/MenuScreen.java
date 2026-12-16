package juego.ui;

import java.awt.Font;
import java.awt.Graphics2D;

import juego.audio.SoundPlayer;
import juego.input.Action;
import juego.input.DeviceType;
import juego.input.Keyboard;
import juego.input.PlayerInput;

/**
 * Menú principal: título, récord y las cinco opciones del juego completo.
 * Por ahora solo funcionan Supervivencia, Opciones y Salir; Historia y
 * Entrenamiento salen en gris para que se vea ya cómo será el menú entero.
 */
public final class MenuScreen {

    /** Lo que decidió el jugador en este menú. */
    public enum Result { SURVIVAL, OPTIONS, QUIT, NONE }

    private static final String TITLE = "JUEGO";
    private static final String[] LABELS = { "Historia", "Supervivencia", "Entrenamiento", "Opciones", "Salir" };
    private static final boolean[] ENABLED = { false, true, false, true, true };
    private static final Result[] RESULTS = { Result.NONE, Result.SURVIVAL, Result.NONE, Result.OPTIONS, Result.QUIT };

    private final int width;
    private final int height;
    private final MenuList list;
    private int record;

    public MenuScreen(int width, int height, SoundPlayer sounds) {
        this.width = width;
        this.height = height;
        this.list = new MenuList(sounds, LABELS, ENABLED);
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
        int chosen = list.update(input, keyboard, dt);
        return chosen < 0 ? Result.NONE : RESULTS[chosen];
    }

    /** Dibuja el menú: título, récord, opciones y los glifos del dispositivo activo. */
    public void render(Graphics2D g, DeviceType device) {
        MenuPainter.background(g, width, height);
        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setColor(MenuPainter.TEXT);
            copy.setFont(copy.getFont().deriveFont(Font.BOLD, 96f));
            MenuPainter.centered(copy, width, TITLE, 190);

            copy.setFont(copy.getFont().deriveFont(Font.PLAIN, 26f));
            copy.setColor(MenuPainter.DIM);
            MenuPainter.centered(copy, width, "Récord: " + record, 240);

            list.render(copy, width, 340);
        } finally {
            copy.dispose();
        }
        MenuPainter.hints(g, height, device, "Salir");
    }
}
