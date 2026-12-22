package lost.ui;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.EnumMap;
import java.util.Map;

import lost.audio.Sound;
import lost.audio.SoundPlayer;
import lost.input.Action;
import lost.input.DeviceType;
import lost.input.Keyboard;
import lost.input.PlayerInput;
import lost.level.Level;

/**
 * Menú de enemigos del modo Entrenamiento, en tarjeta centrada encima de la
 * partida congelada. Cada fila de enemigo guarda una cantidad (0 a
 * {@link #MAX_COUNT}) que se cambia con izquierda/derecha; «Generar» los pide
 * todos de una vez y cierra.
 */
public final class TrainingScreen {

    /** Lo que decidió el jugador en este menú. */
    public enum Result { SPAWN, CLOSE, NONE }

    /** Las filas de enemigo, en el orden de sus cantidades. */
    private static final String[] LABELS = { "Guardia pesado", "Guardia ligero", "Ninja", "Dron", "Generar", "Volver" };
    /** Colores de acento por tipo de enemigo (coherentes con el juego). */
    private static final Color[] TYPE_COLORS = {
        MenuPainter.AMBER, MenuPainter.AMBER, MenuPainter.CRIMSON, MenuPainter.CYAN
    };
    private static final int ENEMY_ROWS = 4;
    private static final int SPAWN_ROW = 4;
    private static final int MAX_COUNT = 6;
    private static final int[] DEFAULT_COUNTS = { 1, 1, 0, 0 };
    private static final int ROW_SPACING = 54;
    private static final Color VEIL = new Color(0x05, 0x07, 0x12, 185);

    private final int width;
    private final int height;
    private final SoundPlayer sounds;
    private final MenuList list;
    private final MenuAdjust adjust = new MenuAdjust();
    private final SelectionBand band = new SelectionBand(ROW_SPACING);
    /** Cantidad de cada fila de enemigo: pesado, ligero, ninja y dron. */
    private final int[] counts = DEFAULT_COUNTS.clone();

    public TrainingScreen(int width, int height, SoundPlayer sounds) {
        this.width = width;
        this.height = height;
        this.sounds = sounds;
        this.list = new MenuList(sounds, LABELS, new boolean[] { true, true, true, true, true, true }, "", ROW_SPACING);
    }

    /** Avanza la navegación un paso y dice qué decidió el jugador. */
    public Result update(PlayerInput input, Keyboard keyboard, double dt) {
        if (MenuNav.isBack(input, keyboard, sounds) || input.wasPressed(Action.ENEMY_MENU)) {
            return Result.CLOSE; // Esc, Start, B/Círculo o el botón del menú cierran.
        }
        int chosen = list.update(input, keyboard, dt);
        band.select(list.selected());
        band.animate(dt);
        if (chosen >= 0) {
            if (chosen < ENEMY_ROWS) {
                return Result.NONE; // Confirmar una fila de enemigo no hace nada: ahí se cuenta.
            }
            if (chosen == SPAWN_ROW) {
                return total() == 0 ? Result.NONE : Result.SPAWN; // Generar con todo a 0 no genera.
            }
            return Result.CLOSE;
        }
        adjustSelectedRow(input, keyboard, dt);
        return Result.NONE;
    }

    /** Las cantidades elegidas, por tipo de enemigo. */
    public Map<Level.EnemyType, Integer> counts() {
        Map<Level.EnemyType, Integer> map = new EnumMap<>(Level.EnemyType.class);
        map.put(Level.EnemyType.HEAVY_GUARD, counts[0]);
        map.put(Level.EnemyType.LIGHT_GUARD, counts[1]);
        map.put(Level.EnemyType.NINJA, counts[2]);
        map.put(Level.EnemyType.DRONE, counts[3]);
        return map;
    }

    /** Izquierda/derecha cambian la cantidad de la fila marcada, si es de enemigo y aún puede cambiar. */
    private void adjustSelectedRow(PlayerInput input, Keyboard keyboard, double dt) {
        int row = list.selected();
        if (row >= ENEMY_ROWS) {
            return;
        }
        int delta = adjust.update(input, keyboard, dt);
        if (delta == 0) {
            return;
        }
        int next = Math.clamp(counts[row] + delta, 0, MAX_COUNT);
        if (next == counts[row]) {
            return;
        }
        counts[row] = next;
        sounds.play(Sound.DASH);
    }

    private int total() {
        return counts[0] + counts[1] + counts[2] + counts[3];
    }

    /** Dibuja el velo, la tarjeta de enemigos y la barra inferior de ayuda. */
    public void render(Graphics2D g, DeviceType device) {
        g.setColor(VEIL);
        g.fillRect(0, 0, width, height);
        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int cardW = 720;
            int cardH = 510;
            int cardX = (width - cardW) / 2;
            int cardY = (height - MenuPainter.HINT_BAR_HEIGHT - cardH) / 2;

            MenuPainter.chamferPanel(copy, cardX, cardY, cardW, cardH, 16,
                    MenuPainter.SURFACE_DARK, MenuPainter.BORDER_CYAN);
            copy.setPaint(new GradientPaint(cardX + 20, cardY, MenuPainter.CYAN,
                    cardX + cardW - 20, cardY, MenuPainter.VIOLET));
            copy.fillRect(cardX + 24, cardY + 2, cardW - 48, 3);

            MenuPainter.title(copy, width, "ENEMIGOS", 46f, cardY + 78);

            // Insignia con el total pedido en la esquina superior derecha de la tarjeta.
            copy.setFont(Fonts.text(24f));
            MenuPainter.badge(copy, cardX + cardW - 142, cardY + 26, 116, 32,
                    "TOTAL: " + total(), total() > 0 ? MenuPainter.CYAN : MenuPainter.DIM, total() > 0);

            int firstRowY = cardY + 162;
            band.layoutAndDraw(copy, cardX + 24, cardW - 48, firstRowY);
            renderRows(copy, cardX, cardW, firstRowY);
        } finally {
            copy.dispose();
        }
        int end = MenuPainter.hints(g, width, height, device, "Volver", true);
        MenuPainter.adjustHint(g, height, device, "Cantidad", end);
    }

    private void renderRows(Graphics2D g, int cardX, int cardW, int firstRowY) {
        int nameX = cardX + 86;
        int controlRight = cardX + cardW - 58;
        int countW = 66;
        int countX = controlRight - countW - 28;

        for (int row = 0; row < LABELS.length; row++) {
            boolean selected = row == list.selected();
            int y = firstRowY + row * ROW_SPACING;
            boolean disabledSpawn = row == SPAWN_ROW && total() == 0;
            g.setFont(Fonts.text(40f));
            if (row < ENEMY_ROWS) {
                g.setColor(TYPE_COLORS[row]);
                g.fillRect(nameX - 18, y - 22, 6, 20);
                g.setColor(selected ? MenuPainter.TEXT : MenuPainter.IDLE);
                g.drawString(LABELS[row], nameX, y);

                // Selector ◀  xN  ▶
                g.setColor(selected && counts[row] > 0 ? MenuPainter.CYAN : MenuPainter.DIM);
                MenuPainter.arrow(g, countX - 24, y - 12, 14, -1);

                g.setFont(Fonts.text(30f));
                MenuPainter.badge(g, countX, y - 29, countW, 34, "x" + counts[row],
                        counts[row] > 0 ? MenuPainter.CYAN : MenuPainter.DIM, counts[row] > 0);

                g.setColor(selected && counts[row] < MAX_COUNT ? MenuPainter.CYAN : MenuPainter.DIM);
                MenuPainter.arrow(g, countX + countW + 10, y - 12, 14, 1);
            } else {
                g.setColor(disabledSpawn ? MenuPainter.DIM : selected ? MenuPainter.TEXT : MenuPainter.IDLE);
                int tx = cardX + (cardW - g.getFontMetrics().stringWidth(LABELS[row])) / 2;
                g.drawString(LABELS[row], tx, y);
            }
        }
    }
}
