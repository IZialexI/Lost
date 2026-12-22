package lost.ui;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

import lost.audio.SoundPlayer;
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
    private static final String NO_SAVE_SUFFIX = "  (sin partida)";
    private static final int CONTINUE_INDEX = 0;
    private static final int NEW_GAME_INDEX = 1;

    private final int width;
    private final int height;
    private final SoundPlayer sounds;
    /** Dónde se quedó la partida guardada, o {@code null} si no hay ninguna. */
    private final String savedAt;
    private final MenuList list;

    public StoryMenuScreen(int width, int height, SoundPlayer sounds, String savedAt) {
        this.width = width;
        this.height = height;
        this.sounds = sounds;
        this.savedAt = savedAt;
        boolean[] enabled = { true, true, true, true };
        if (savedAt == null) {
            enabled[CONTINUE_INDEX] = false;
        }
        this.list = new MenuList(sounds, LABELS, enabled, NO_SAVE_SUFFIX, 64);
        if (savedAt == null) {
            list.select(NEW_GAME_INDEX); // Empezar de cero es lo primero que se puede confirmar.
        }
    }

    /** Avanza la navegación un paso y dice qué decidió el jugador. */
    public Result update(PlayerInput input, Keyboard keyboard, double dt) {
        if (MenuNav.isBack(input, keyboard, sounds)) {
            return Result.BACK; // Esc, Start o B/Círculo vuelven al menú principal.
        }
        int chosen = list.update(input, keyboard, dt);
        return chosen < 0 ? Result.NONE : RESULTS[chosen];
    }

    /** Dibuja el menú con tarjeta de estado de la partida guardada y panel de opciones. */
    public void render(Graphics2D g, DeviceType device) {
        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            MenuPainter.title(copy, width, "Modo Historia", 52f, 134);

            // Tarjeta de progreso guardado.
            int cardW = 700;
            int cardX = (width - cardW) / 2;
            int cardY = 178;
            int cardH = 66;
            boolean hasSave = savedAt != null;
            MenuPainter.chamferPanel(copy, cardX, cardY, cardW, cardH, 11,
                    MenuPainter.SURFACE_DARK, hasSave ? MenuPainter.BORDER_VIOLET : new Color(0x50, 0x58, 0x72, 110));
            copy.setColor(hasSave ? MenuPainter.VIOLET : MenuPainter.DIM);
            copy.fillRect(cardX + 2, cardY + 8, 4, cardH - 16);

            copy.setFont(Fonts.text(22f));
            copy.setColor(hasSave ? MenuPainter.CYAN : MenuPainter.DIM);
            copy.drawString(hasSave ? "PARTIDA GUARDADA" : "ESTADO", cardX + 20, cardY + 24);
            copy.setFont(Fonts.text(32f));
            copy.setColor(hasSave ? MenuPainter.TEXT : MenuPainter.DIM);
            copy.drawString(hasSave ? savedAt : "Sin partida guardada todavía", cardX + 20, cardY + 54);

            // Panel contenedor de las opciones.
            int panelW = 700;
            int panelX = (width - panelW) / 2;
            int panelY = 274;
            int panelH = 304;
            MenuPainter.chamferPanel(copy, panelX, panelY, panelW, panelH, 14);
            list.renderCentered(copy, panelX + 24, panelW - 48, panelY + 62);
        } finally {
            copy.dispose();
        }
        MenuPainter.hints(g, width, height, device, "Volver", true);
    }
}
