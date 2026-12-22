package lost.ui;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.List;

import lost.audio.Sound;
import lost.audio.SoundPlayer;
import lost.input.Action;
import lost.input.Bindings;
import lost.input.Button;
import lost.input.DeviceType;
import lost.input.Input;
import lost.input.Keyboard;

/**
 * Configuración de controles: una fila por acción (todas menos Salir, que
 * siempre sirve para volver y pausar) con su nombre, el glifo de teclado o
 * ratón y el glifo del mando. Al confirmar una fila se espera la siguiente
 * pulsación: tecla o botón de ratón reasignan la tecla; botón o gatillo del
 * mando, el botón. La última fila restablece los predeterminados.
 */
public final class ControlsScreen {

    /** Lo que decidió el jugador en esta pantalla. */
    public enum Result { BACK, NONE }

    private static final String RESET_LABEL = "Restablecer predeterminados";
    private static final int PANEL_X = 40;
    private static final int PANEL_Y = 98;
    private static final int FIRST_ROW_Y = 136;
    private static final int ROW_HEIGHT = 35;
    private static final int GLYPH_SIZE = 25;
    private static final int LABEL_X = 114;
    private static final int KBD_COL_X = 520;
    private static final int PAD_COL_X = 850;
    /** La fila que espera pulsación se avisa en ámbar luminoso. */
    private static final Color PENDING = MenuPainter.AMBER;

    private final int width;
    private final int height;
    private final SoundPlayer sounds;
    private final Runnable onChange;
    private final MenuNav nav;
    private final SelectionBand band = new SelectionBand(ROW_HEIGHT);
    /** Filas reasignables (las acciones menos EXIT); la fila de restablecer va después. */
    private final List<Action> rows = new ArrayList<>();
    /** Acción a la que se le espera la pulsación; null si no se espera ninguna. */
    private Action pending;

    public ControlsScreen(int width, int height, SoundPlayer sounds, Runnable onChange) {
        this.width = width;
        this.height = height;
        this.sounds = sounds;
        this.onChange = onChange;
        for (Action action : Action.values()) {
            if (action != Action.EXIT) {
                rows.add(action);
            }
        }
        this.nav = new MenuNav(rows.size() + 1, sounds);
    }

    /**
     * Avanza un paso. En la espera de pulsación solo atiende esa pulsación
     * (o Esc / Start, que cancelan sin tocar nada); fuera de ella, navega y
     * Esc / Start / B vuelven a Opciones.
     */
    public Result update(Input input, Keyboard keyboard, double dt) {
        if (pending != null) {
            return updatePending(input, keyboard);
        }
        if (MenuNav.isBack(input, keyboard, sounds)) {
            return Result.BACK;
        }
        band.select(nav.selected());
        band.animate(dt);
        if (nav.update(input, keyboard, dt)) {
            band.select(nav.selected());
            int chosen = nav.selected();
            if (chosen == rows.size()) {
                Bindings.resetDefaults();
                sounds.play(Sound.DASH);
                onChange.run();
            } else {
                pending = rows.get(chosen);
            }
        }
        return Result.NONE;
    }

    /** Escucha la pulsación que reasigna la acción pendiente. */
    private Result updatePending(Input input, Keyboard keyboard) {
        // Solo Esc / Start cancelan la espera: B / Círculo debe poder reasignarse.
        if (input.wasPressed(Action.EXIT)) {
            pending = null;
            return Result.NONE;
        }
        int keyCode = keyboard.anyPressedCode();
        if (keyCode != -1) {
            Bindings.setKey(pending, keyCode);
            finishRebind();
            return Result.NONE;
        }
        Button button = input.justPressedButton();
        if (button != null) {
            Bindings.setButton(pending, button);
            finishRebind();
        }
        return Result.NONE;
    }

    private void finishRebind() {
        sounds.play(Sound.DASH);
        onChange.run();
        pending = null;
    }

    public void render(Graphics2D g, DeviceType device) {
        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            MenuPainter.title(copy, width, "Controles", 42f, 70);

            int panelW = width - PANEL_X * 2;
            int panelH = (rows.size() + 1) * ROW_HEIGHT + 52;
            MenuPainter.chamferPanel(copy, PANEL_X, PANEL_Y, panelW, panelH, 14);

            // Cabecera de columnas con separador fino.
            copy.setFont(Fonts.text(24f));
            copy.setColor(MenuPainter.CYAN);
            copy.drawString("ACCIÓN", LABEL_X, PANEL_Y + 26);
            copy.drawString("TECLADO Y RATÓN", KBD_COL_X, PANEL_Y + 26);
            copy.drawString("MANDO", PAD_COL_X, PANEL_Y + 26);
            copy.setColor(new Color(0x40, 0xF0, 0xFF, 60));
            copy.fillRect(PANEL_X + 18, PANEL_Y + 34, panelW - 36, 1);

            // Sombreado alterno sutil por fila para seguir las columnas de un vistazo.
            for (int i = 0; i <= rows.size(); i += 2) {
                int ry = FIRST_ROW_Y + i * ROW_HEIGHT - 2;
                copy.setColor(new Color(0x40, 0xF0, 0xFF, 10));
                copy.fillRect(PANEL_X + 18, ry, panelW - 36, ROW_HEIGHT - 2);
            }

            // Banda acotada dentro del panel para que nunca sobresalga por los bordes.
            band.layoutAndDraw(copy, PANEL_X + 16, panelW - 32, FIRST_ROW_Y + 29);

            DeviceType pad = device == DeviceType.PLAYSTATION ? DeviceType.PLAYSTATION : DeviceType.XBOX;
            for (int i = 0; i <= rows.size(); i++) {
                renderRow(copy, i, pad);
            }

            if (pending != null) {
                renderPendingBanner(copy);
            }
        } finally {
            copy.dispose();
        }
        if (pending == null) {
            MenuPainter.hints(g, width, height, device, "Volver", true);
        }
    }

    /** Una fila: nombre a la izquierda y los dos glifos; la de restablecer, solo nombre. */
    private void renderRow(Graphics2D g, int index, DeviceType pad) {
        int top = FIRST_ROW_Y + index * ROW_HEIGHT;
        boolean selected = index == nav.selected();
        boolean waiting = pending != null && index < rows.size() && rows.get(index) == pending;
        g.setColor(waiting ? PENDING : selected ? MenuPainter.TEXT : MenuPainter.IDLE);
        g.setFont(Fonts.text(28f));
        String label = index < rows.size() ? rows.get(index).getLabel() : RESET_LABEL;
        g.drawString(label, LABEL_X, top + 24);
        if (index < rows.size()) {
            Action action = rows.get(index);
            if (waiting) {
                g.setFont(Fonts.text(24f));
                g.setColor(PENDING);
                g.drawString("Esperando pulsación…", KBD_COL_X, top + 23);
            } else {
                Glyphs.draw(g, action, DeviceType.KEYBOARD, KBD_COL_X, top + 3, GLYPH_SIZE, 16f);
                Glyphs.draw(g, action, pad, PAD_COL_X, top + 3, GLYPH_SIZE, 16f);
            }
        }
    }

    /** Franja ámbar inferior durante la espera de reasignación. */
    private void renderPendingBanner(Graphics2D g) {
        MenuPainter.hintBar(g, width, height);
        g.setColor(PENDING);
        g.setFont(Fonts.text(30f));
        MenuPainter.centered(g, width, "Pulsa una tecla o un botón del mando…   ·   Esc / Start para cancelar", height - 18);
    }
}
