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
 * Controles abre la pantalla de reasignación; el sonido sigue en gris: aún
 * no se puede cambiar.
 */
public final class OptionsScreen {

    /** Lo que decidió el jugador en este submenú. */
    public enum Result { INPUT_TEST, CONTROLS, FULLSCREEN, BLOOD, BACK, NONE }

    private static final String[] LABELS = { "Prueba de entrada", "Controles", "Pantalla completa", "Sangre", "Sonido", "Volver" };
    private static final boolean[] ENABLED = { true, true, true, true, false, true };
    private static final Result[] RESULTS = { Result.INPUT_TEST, Result.CONTROLS, Result.FULLSCREEN, Result.BLOOD, Result.NONE, Result.BACK };
    private static final int FULLSCREEN_INDEX = 2;
    private static final int BLOOD_INDEX = 3;

    private final int width;
    private final int height;
    private final MenuList list;

    public OptionsScreen(int width, int height, SoundPlayer sounds) {
        this.width = width;
        this.height = height;
        this.list = new MenuList(sounds, LABELS.clone(), ENABLED);
    }

    public Result update(PlayerInput input, Keyboard keyboard, double dt) {
        if (input.wasPressed(Action.EXIT)) {
            return Result.BACK;
        }
        int chosen = list.update(input, keyboard, dt);
        return chosen < 0 ? Result.NONE : RESULTS[chosen];
    }

    /** @param fullscreen cómo está la pantalla ahora: también cambia con F11, sin pasar por aquí. */
    public void render(Graphics2D g, DeviceType device, boolean fullscreen) {
        render(g, device, fullscreen, true);
    }

    /** @param blood si los golpes sacan sangre (si no, chispas). */
    public void render(Graphics2D g, DeviceType device, boolean fullscreen, boolean blood) {
        list.setLabel(FULLSCREEN_INDEX, LABELS[FULLSCREEN_INDEX] + (fullscreen ? ": sí" : ": no"));
        list.setLabel(BLOOD_INDEX, LABELS[BLOOD_INDEX] + (blood ? ": sí" : ": no"));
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
