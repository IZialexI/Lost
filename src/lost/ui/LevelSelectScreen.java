package lost.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.List;

import lost.audio.SoundPlayer;
import lost.input.DeviceType;
import lost.input.Keyboard;
import lost.input.PlayerInput;

/**
 * Selector de pantallas de Historia: tarjetas por pantalla con índice, nombre,
 * subtítulo e insignia de estado (desbloqueada o bloqueada), más «Volver» al
 * final. Solo se puede confirmar una pantalla ya terminada alguna vez.
 */
public final class LevelSelectScreen {

    /** «Volver» (también con Esc, Start o B/Círculo): de vuelta al menú de historia. */
    public static final int BACK = -2;
    /** Nada confirmado en este paso. */
    private static final int NONE = -1;

    private static final String UNFINISHED_SUFFIX = "  (sin terminar)";
    private static final int ROW_SPACING = 76;

    private final int width;
    private final int height;
    private final SoundPlayer sounds;
    /** Etiquetas originales de cada pantalla. */
    private final List<String> names;
    private final boolean[] unlocked;
    /** «Volver» es la última opción: confirmar esa cuenta como volver. */
    private final int options;
    private final MenuList list;
    private final SelectionBand band = new SelectionBand(ROW_SPACING);

    public LevelSelectScreen(int width, int height, SoundPlayer sounds, List<String> names, List<Boolean> unlocked) {
        this.width = width;
        this.height = height;
        this.sounds = sounds;
        this.names = List.copyOf(names);
        this.options = names.size() + 1;
        this.unlocked = new boolean[names.size()];
        String[] labels = new String[options];
        names.toArray(labels);
        labels[options - 1] = "Volver";
        boolean[] enabled = new boolean[options];
        for (int i = 0; i < names.size(); i++) {
            this.unlocked[i] = unlocked.get(i);
            enabled[i] = unlocked.get(i);
        }
        enabled[options - 1] = true; // «Volver» siempre se puede.
        this.list = new MenuList(sounds, labels, enabled, UNFINISHED_SUFFIX, ROW_SPACING);
        int first = -1;
        for (int i = 0; i < names.size(); i++) {
            if (enabled[i]) {
                first = i;
                break;
            }
        }
        int initial = first >= 0 ? first : options - 1;
        list.select(initial); // Sin ninguna abierta, lo de siempre: volver.
        band.select(initial);
    }

    /**
     * Avanza la navegación un paso y dice qué eligió el jugador.
     *
     * @return el índice de la pantalla elegida, {@link #BACK} si se vuelve,
     *         o -1 si no se confirmó ninguna.
     */
    public int update(PlayerInput input, Keyboard keyboard, double dt) {
        if (MenuNav.isBack(input, keyboard, sounds)) {
            return BACK;
        }
        int chosen = list.update(input, keyboard, dt);
        band.select(list.selected());
        band.animate(dt);
        return chosen < 0 ? NONE : chosen == options - 1 ? BACK : chosen;
    }

    /** Dibuja el selector: panel contenedor con una fila-tarjeta por pantalla y «Volver». */
    public void render(Graphics2D g, DeviceType device) {
        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            MenuPainter.title(copy, width, "Selector de niveles", 46f, 128);

            int panelW = 940;
            int panelX = (width - panelW) / 2;
            int panelY = 178;
            int panelH = Math.min(454, options * ROW_SPACING + 58);
            MenuPainter.chamferPanel(copy, panelX, panelY, panelW, panelH, 14);

            int firstBaseline = panelY + 66;
            band.layoutAndDraw(copy, panelX + 20, panelW - 40, firstBaseline);

            for (int i = 0; i < options; i++) {
                int baseline = firstBaseline + i * ROW_SPACING;
                boolean selected = i == list.selected();
                if (i < names.size()) {
                    renderLevelRow(copy, i, panelX, panelW, baseline, selected);
                } else {
                    copy.setFont(Fonts.text(44f));
                    copy.setColor(selected ? MenuPainter.TEXT : MenuPainter.IDLE);
                    String back = "Volver";
                    int bx = panelX + (panelW - copy.getFontMetrics().stringWidth(back)) / 2;
                    copy.drawString(back, bx, baseline);
                }
            }
        } finally {
            copy.dispose();
        }
        MenuPainter.hints(g, width, height, device, "Volver", true);
    }

    private void renderLevelRow(Graphics2D g, int index, int panelX, int panelW, int baseline, boolean selected) {
        boolean open = unlocked[index];
        int numX = panelX + 66;
        // Etiqueta de número («01», «02»...).
        g.setFont(Fonts.text(28f));
        MenuPainter.badge(g, numX, baseline - 30, 50, 34, String.format("%02d", index + 1),
                open ? MenuPainter.CYAN : MenuPainter.DIM, open);

        // Nombre y subtítulo (si viene separado por « · »).
        String full = names.get(index);
        int textX = numX + 68;
        g.setFont(Fonts.text(38f));
        g.setColor(!open ? MenuPainter.DIM : selected ? MenuPainter.TEXT : MenuPainter.IDLE);
        g.drawString(full, textX, baseline);

        // Insignia de estado alineada a la derecha.
        int badgeW = 166;
        int badgeX = panelX + panelW - badgeW - 38;
        g.setFont(Fonts.text(24f));
        if (open) {
            MenuPainter.badge(g, badgeX, baseline - 30, badgeW, 34, "DISPONIBLE", MenuPainter.CYAN, true);
        } else {
            MenuPainter.badge(g, badgeX, baseline - 30, badgeW, 34, "SIN TERMINAR", MenuPainter.DIM, false);
            drawPadlock(g, badgeX - 28, baseline - 22, MenuPainter.DIM);
        }
    }

    /** Pequeño candado vectorial junto a las pantallas aún bloqueadas. */
    private static void drawPadlock(Graphics2D g, int x, int y, Color color) {
        g.setColor(color);
        g.setStroke(new BasicStroke(2f));
        g.drawArc(x + 3, y, 10, 10, 0, 180);
        g.fillRoundRect(x + 1, y + 6, 14, 11, 3, 3);
        g.setStroke(new BasicStroke());
    }
}
