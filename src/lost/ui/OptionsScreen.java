package lost.ui;

import java.awt.Graphics2D;
import java.awt.RenderingHints;

import lost.audio.SoundPlayer;
import lost.input.DeviceType;
import lost.input.Keyboard;
import lost.input.PlayerInput;

/**
 * Submenú de opciones, el mismo desde el menú principal y desde la pausa.
 * Controles abre la pantalla de reasignación y Sonido, la de los volúmenes.
 * <p>
 * Las opciones booleanas (Pantalla completa, Sangre, y cualquier otra como
 * Vibración que se añada) se pintan con la misma pastilla «SÍ / NO» mediante
 * {@link #drawToggle} para mantener el diseño uniforme.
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
    private static final int BACK_INDEX = 6;
    private static final int ROW_SPACING = 62;

    private final int width;
    private final int height;
    private final SoundPlayer sounds;
    private final MenuList list;
    private final SelectionBand band = new SelectionBand(ROW_SPACING);

    public OptionsScreen(int width, int height, SoundPlayer sounds) {
        this.width = width;
        this.height = height;
        this.sounds = sounds;
        this.list = new MenuList(sounds, LABELS.clone(), new boolean[] { true, true, true, true, true, true, true }, "", ROW_SPACING);
    }

    public Result update(PlayerInput input, Keyboard keyboard, double dt) {
        if (MenuNav.isBack(input, keyboard, sounds)) {
            return Result.BACK;
        }
        int chosen = list.update(input, keyboard, dt);
        band.select(list.selected());
        band.animate(dt);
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
        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            MenuPainter.title(copy, width, "Opciones", 52f, 130);

            int panelW = 740;
            int panelX = (width - panelW) / 2;
            int panelY = 178;
            int panelH = LABELS.length * ROW_SPACING + 58;
            MenuPainter.chamferPanel(copy, panelX, panelY, panelW, panelH, 14);

            int firstBaseline = panelY + 62;
            band.layoutAndDraw(copy, panelX + 20, panelW - 40, firstBaseline);

            int labelX = panelX + 70;
            int rightEdge = panelX + panelW - 44;
            for (int i = 0; i < LABELS.length; i++) {
                boolean selected = i == list.selected();
                int baseline = firstBaseline + i * ROW_SPACING;
                copy.setFont(Fonts.text(44f));
                copy.setColor(selected ? MenuPainter.TEXT : MenuPainter.IDLE);
                copy.drawString(LABELS[i], labelX + (selected ? 4 : 0), baseline);

                if (i == FULLSCREEN_INDEX) {
                    drawToggle(copy, rightEdge, baseline, fullscreen);
                } else if (i == BLOOD_INDEX) {
                    drawToggle(copy, rightEdge, baseline, blood);
                } else if (i == VIBRATION_INDEX) {
                    drawToggle(copy, rightEdge, baseline, vibration);
                } else if (i != BACK_INDEX) {
                    // Indicador discreto de subpantalla.
                    copy.setColor(selected ? MenuPainter.CYAN : MenuPainter.DIM);
                    MenuPainter.arrow(copy, rightEdge - 18, baseline - 12, 12, 1);
                }
            }
        } finally {
            copy.dispose();
        }
        MenuPainter.hints(g, width, height, device, "Volver", true);
    }

    /** Pastilla SÍ / NO alineada al margen derecho del panel de opciones. */
    static void drawToggle(Graphics2D g, int rightEdge, int baseline, boolean on) {
        int pillW = 86;
        int pillH = 34;
        g.setFont(Fonts.text(28f));
        MenuPainter.badge(g, rightEdge - pillW, baseline - 28, pillW, pillH, on ? "SÍ" : "NO",
                on ? MenuPainter.CYAN : MenuPainter.DIM, on);
    }
}
