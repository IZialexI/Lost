package lost.ui;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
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
 * Menú de enemigos del modo Entrenamiento, encima de la partida congelada.
 * Cada fila de enemigo guarda una cantidad (0 a {@link #MAX_COUNT}) que se
 * cambia con izquierda/derecha; «Generar» los pide todos de una vez y
 * cierra. Mismo aspecto que la pausa: velo y franja opaca abajo.
 * <p>
 * Se conserva entre reintentos del modo: quien llama la guarda y la reutiliza.
 */
public final class TrainingScreen {

    /** Lo que decidió el jugador en este menú. */
    public enum Result { SPAWN, CLOSE, NONE }

    /** Las filas de enemigo, en el orden de sus cantidades. */
    private static final String[] LABELS = { "Guardia pesado", "Guardia ligero", "Ninja", "Generar", "Volver" };
    /** Las tres primeras filas son de enemigo; las demás son acciones. */
    private static final int ENEMY_ROWS = 3;
    private static final int SPAWN_ROW = 3;
    /** Máximo por tipo: más que no caben en la arena o se amontonan. */
    private static final int MAX_COUNT = 6;
    /** Al empezar: un pesado y un ligero; los ninjas, a petición. */
    private static final int[] DEFAULT_COUNTS = { 1, 1, 0 };
    private static final int ROW_SPACING = 64;
    private static final int FIRST_ROW_Y = 350;
    /** Velo oscuro para que la partida congelada se vea pero no distraiga. */
    private static final Color VEIL = new Color(0, 0, 0, 170);
    /** Franja opaca de abajo: tapa los controles del HUD para que no se pisen con la ayuda del menú. */
    private static final int FOOTER_HEIGHT = 80;

    private final int width;
    private final int height;
    private final SoundPlayer sounds;
    private final MenuList list;
    private final MenuAdjust adjust = new MenuAdjust();
    /** Cantidad de cada fila de enemigo: pesado, ligero y ninja. */
    private final int[] counts = DEFAULT_COUNTS.clone();
    /** Columnas fijas: nombres a la izquierda y cantidades alineadas entre sí. */
    private final int nameX;
    private final int countLeftX;
    private final int countX;
    private final int countRightX;

    public TrainingScreen(int width, int height, SoundPlayer sounds) {
        this.width = width;
        this.height = height;
        this.sounds = sounds;
        this.list = new MenuList(sounds, LABELS);
        this.nameX = width / 2 - 300;
        this.countLeftX = width / 2 + 60;
        this.countX = width / 2 + 110;
        this.countRightX = width / 2 + 190;
    }

    /** Avanza la navegación un paso y dice qué decidió el jugador. */
    public Result update(PlayerInput input, Keyboard keyboard, double dt) {
        if (input.wasPressed(Action.EXIT) || input.wasPressed(Action.ENEMY_MENU)) {
            return Result.CLOSE; // ESC, Start o el propio botón del menú cierran.
        }
        int chosen = list.update(input, keyboard, dt);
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
            return; // Ya se estaba en el extremo: el cambio no es real y no suena.
        }
        counts[row] = next;
        sounds.play(Sound.DASH);
    }

    private int total() {
        return counts[0] + counts[1] + counts[2];
    }

    /** Dibuja el velo, el menú y la ayuda sobre lo que ya haya pintado (la partida). */
    public void render(Graphics2D g, DeviceType device) {
        g.setColor(VEIL);
        g.fillRect(0, 0, width, height);
        g.setColor(MenuPainter.BACKGROUND);
        g.fillRect(0, height - FOOTER_HEIGHT, width, FOOTER_HEIGHT);
        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setColor(MenuPainter.TEXT);
            copy.setFont(copy.getFont().deriveFont(Font.BOLD, 72f));
            MenuPainter.centered(copy, width, "ENEMIGOS", 230);
            renderRows(copy);
        } finally {
            copy.dispose();
        }
        int size = 28;
        int y = height - 70;
        int x = MenuPainter.hints(g, height, device, "Volver");
        // A su derecha, el aviso de cambiar cantidad con izquierda/derecha.
        x += 24;
        x += Glyphs.draw(g, Action.MOVE_LEFT, device, x, y, size) + size / 4;
        x += Glyphs.draw(g, Action.MOVE_RIGHT, device, x, y, size) + size / 4;
        Glyphs.drawPromptText(g, "Cantidad", x, y, size);
    }

    /** Nombres en su columna y cantidades alineadas entre sí; no cada texto centrado por su lado. */
    private void renderRows(Graphics2D g) {
        g.setFont(g.getFont().deriveFont(Font.BOLD, 36f));
        for (int row = 0; row < LABELS.length; row++) {
            boolean selected = row == list.selected();
            int y = FIRST_ROW_Y + row * ROW_SPACING;
            if (selected) {
                g.setColor(MenuPainter.TEXT);
                g.drawString("▶", nameX - 44, y);
            }
            g.setColor(selected ? MenuPainter.TEXT : MenuPainter.IDLE);
            g.drawString(LABELS[row], nameX, y);
            if (row < ENEMY_ROWS) {
                g.setColor(MenuPainter.IDLE);
                g.drawString("◀", countLeftX, y);
                g.drawString("x" + counts[row], countX, y);
                g.drawString("▶", countRightX, y);
            }
        }
    }
}