package lost.ui;

import java.awt.Graphics2D;

import lost.audio.SoundPlayer;
import lost.input.Action;
import lost.input.DeviceType;
import lost.input.Keyboard;
import lost.input.PlayerInput;

/**
 * Submenú de opciones, el mismo desde el menú principal y desde la pausa.
 * Controles abre la pantalla de reasignación y Sonido, la de los volúmenes.
 */
public final class OptionsScreen {

    /** Lo que decidió el jugador en este submenú. */
    public enum Result { INPUT_TEST, CONTROLS, FULLSCREEN, BLOOD, VIBRATION, SOUND, BACK, NONE }

    private static final String[] LABELS = {
        "Prueba de entrada", "Controles", "Pantalla completa", "Sangre", "Vibración", "Sonido", "Volver"
    };
    private static final Result[] RESULTS = {
        Result.INPUT_TEST, Result.CONTROLS, Result.FULLSCREEN, Result.BLOOD, Result.VIBRATION, Result.SOUND, Result.BACK
    };
    private static final int FULLSCREEN_INDEX = 2;
    private static final int BLOOD_INDEX = 3;
    private static final int VIBRATION_INDEX = 4;

    private final int width;
    private final int height;
    private final MenuList list;

    public OptionsScreen(int width, int height, SoundPlayer sounds) {
        this.width = width;
        this.height = height;
        this.list = new MenuList(sounds, LABELS.clone());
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
        render(g, device, fullscreen, true, true);
    }

    /** @param blood si los golpes sacan sangre (si no, chispas). */
    public void render(Graphics2D g, DeviceType device, boolean fullscreen, boolean blood) {
        render(g, device, fullscreen, blood, true);
    }

    /** @param vibration si el mando vibra con los impactos. */
    public void render(Graphics2D g, DeviceType device, boolean fullscreen, boolean blood, boolean vibration) {
        list.setLabel(FULLSCREEN_INDEX, LABELS[FULLSCREEN_INDEX] + (fullscreen ? ": sí" : ": no"));
        list.setLabel(BLOOD_INDEX, LABELS[BLOOD_INDEX] + (blood ? ": sí" : ": no"));
        list.setLabel(VIBRATION_INDEX, LABELS[VIBRATION_INDEX] + (vibration ? ": sí" : ": no"));
        Graphics2D copy = (Graphics2D) g.create();
        try {
            MenuPainter.title(copy, width, "Opciones", 56f, 180);
            list.render(copy, width, 280);
        } finally {
            copy.dispose();
        }
        MenuPainter.hints(g, height, device, "Volver");
    }
}
