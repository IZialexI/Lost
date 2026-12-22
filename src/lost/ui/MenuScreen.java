package lost.ui;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

import lost.audio.SoundPlayer;
import lost.input.Action;
import lost.input.DeviceType;
import lost.input.Keyboard;
import lost.input.PlayerInput;

/**
 * Portada y menú principal: ilustración de Eclipse (desde {@code res/portada.png}
 * cuando exista, o composición cyberpunk provisional por código), logotipo
 * propio «LOST», insignia de récord y las cinco opciones en carril izquierdo
 * para lucir la portada a la derecha y mantener legibilidad en 8".
 */
public final class MenuScreen {

    /** Lo que decidió el jugador en este menú. */
    public enum Result { STORY, SURVIVAL, TRAINING, OPTIONS, QUIT, NONE }

    private static final String[] LABELS = { "Modo Historia", "Supervivencia", "Entrenamiento", "Opciones", "Salir" };
    private static final boolean[] ENABLED = { true, true, true, true, true };
    private static final Result[] RESULTS = { Result.STORY, Result.SURVIVAL, Result.TRAINING, Result.OPTIONS, Result.QUIT };

    /** Carril izquierdo: deja libre toda la mitad derecha para la portada de Eclipse. */
    private static final int RAIL_X = 68;
    private static final int RAIL_WIDTH = 440;
    private static final int LOGO_Y = 74;
    private static final int RECORD_Y = 208;
    private static final int LIST_FIRST_Y = 316;

    private final int width;
    private final int height;
    private final MenuList list;
    private final TitleArtwork artwork;
    /** Segundos desde que se abrió: mueven el destello, la lluvia y el fallo de señal. */
    private double time;
    private int record;

    public MenuScreen(int width, int height, SoundPlayer sounds) {
        this.width = width;
        this.height = height;
        this.list = new MenuList(sounds, LABELS, ENABLED, "", 62);
        this.artwork = new TitleArtwork(width, height);
    }

    /** Rondas máximas alcanzadas, para mostrarlas bajo el logotipo. */
    public void setRecord(int record) {
        this.record = record;
    }

    /** Si la portada está pintando la ilustración externa {@code res/portada.png}. */
    public boolean hasCustomArtwork() {
        return artwork.hasCustomImage();
    }

    /** Avanza la navegación un paso y dice qué decidió el jugador. */
    public Result update(PlayerInput input, Keyboard keyboard, double dt) {
        time += dt;
        if (input.wasPressed(Action.EXIT)) {
            return Result.QUIT; // ESC o START salen directo, sin navegar.
        }
        int chosen = list.update(input, keyboard, dt);
        return chosen < 0 ? Result.NONE : RESULTS[chosen];
    }

    /** Dibuja la portada, el logotipo propio, la insignia de récord, la lista y la ayuda. */
    public void render(Graphics2D g, DeviceType device) {
        artwork.render(g, time);
        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            LostLogo.draw(copy, RAIL_X - 8, LOGO_Y, 0.96, time);
            renderRecordBadge(copy);
            list.renderLeft(copy, RAIL_X, RAIL_WIDTH, LIST_FIRST_Y);
        } finally {
            copy.dispose();
        }
        MenuPainter.hints(g, width, height, device, "Salir", false);
    }

    /** Insignia compacta de récord bajo el logotipo, con contraste alto para pantallas de 8". */
    private void renderRecordBadge(Graphics2D g) {
        g.setFont(Fonts.text(26f));
        String label = "RÉCORD SUPERVIVENCIA";
        String value = String.valueOf(record);
        int labelW = g.getFontMetrics().stringWidth(label);
        int valueW = g.getFontMetrics().stringWidth(value);
        int badgeH = 38;
        int badgeW = Math.max(290, labelW + valueW + 56);
        MenuPainter.chamferPanel(g, RAIL_X, RECORD_Y, badgeW, badgeH, 9,
                new Color(0x0A, 0x0E, 0x1D, 218), MenuPainter.BORDER_VIOLET);
        g.setColor(MenuPainter.VIOLET);
        g.fillRect(RAIL_X + 2, RECORD_Y + 6, 4, badgeH - 12);
        g.setColor(MenuPainter.IDLE);
        g.drawString(label, RAIL_X + 18, RECORD_Y + 27);
        int divX = RAIL_X + labelW + 30;
        g.setColor(new Color(0xA8, 0x55, 0xFF, 120));
        g.fillRect(divX, RECORD_Y + 9, 2, badgeH - 18);
        g.setColor(MenuPainter.CYAN);
        g.drawString(value, badgeW + RAIL_X - valueW - 16, RECORD_Y + 27);
    }
}
