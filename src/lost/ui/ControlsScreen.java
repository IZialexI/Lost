package lost.ui;

import java.awt.Color;
import java.awt.Graphics2D;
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
 * <p>
 * Los cambios se aplican al instante: todo el juego lee la asignación con
 * {@link Action#getKey()} / {@link Action#getButton()}, que ahora pasan por
 * {@link Bindings}, y los glifos también. Quien cambió algo avisa con el
 * callback para que se guarde en disco.
 * <p>
 * El mismo clic o botón con el que se confirma la fila no cuenta como la
 * pulsación nueva: la escucha empieza en el fotograma siguiente y solo con
 * pulsaciones (flancos de pulsación, nunca teclas mantenas).
 */
public final class ControlsScreen {

    /** Lo que decidió el jugador en esta pantalla. */
    public enum Result { BACK, NONE }

    private static final String RESET_LABEL = "Restablecer predeterminados";
    private static final int FIRST_ROW_Y = 128;
    private static final int ROW_HEIGHT = 36;
    private static final int GLYPH_SIZE = 26;
    /** El marcador de la banda acaba en x=98; el texto de las filas empieza tras un hueco. */
    private static final int LABEL_X = 110;
    /** La fila que espera pulsación se avisa en dorado, como la barra de la prueba de entrada. */
    private static final Color PENDING = new Color(240, 200, 60);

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
     * (o Esc / Start, que cancelan sin tocar nada); fuera de ella, navega.
     * La entrada es {@link Input} (jugador 1: teclado, ratón y mandos),
     * porque la configuración se hace con el dispositivo que sea.
     */
    public Result update(Input input, Keyboard keyboard, double dt) {
        if (pending != null) {
            return updatePending(input, keyboard);
        }
        // Fuera de la espera, Esc / Start vuelve a Opciones.
        if (input.wasPressed(Action.EXIT)) {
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
        // Esc / Start cancelan la espera: la fila queda como estaba.
        if (input.wasPressed(Action.EXIT)) {
            pending = null;
            return Result.NONE;
        }
        // Manda el teclado y el ratón; si no, cualquier botón del mando.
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
            // Orden de capas: panel, luego la banda y al final los textos.
            // Al revés la banda quedaba apagada bajo el panel translúcido.
            MenuPainter.panel(g, 24, 96, width - 48, (rows.size() + 1) * ROW_HEIGHT + 40);
            band.layoutAndDraw(copy, width, FIRST_ROW_Y + 26);
            MenuPainter.title(copy, width, "Controles", 44f, 80);

            // El glifo del mando sale con el aspecto del último mando usado;
            // con teclado, Xbox por defecto (el resto de pantallas solo pinta
            // una columna, y aquí hacen falta las dos).
            DeviceType pad = device == DeviceType.PLAYSTATION ? DeviceType.PLAYSTATION : DeviceType.XBOX;
            copy.setFont(Fonts.text(22f));
            copy.setColor(MenuPainter.DIM);
            copy.drawString("Acción", LABEL_X, 118);
            copy.drawString("Teclado y ratón", 460, 118);
            copy.drawString("Mando", 760, 118);

            for (int i = 0; i <= rows.size(); i++) {
                renderRow(copy, i, pad);
            }
            if (pending != null) {
                copy.setColor(PENDING);
                copy.setFont(Fonts.text(30f));
                MenuPainter.centered(copy, width, "Pulsa una tecla o un botón…  ·  Esc para cancelar", height - 44);
            }
        } finally {
            copy.dispose();
        }
        if (pending == null) {
            MenuPainter.hints(g, height, device, "Volver");
        }
    }

    /** Una fila: nombre a la izquierda y los dos glifos; la de restablecer, solo nombre. */
    private void renderRow(Graphics2D g, int index, DeviceType pad) {
        int top = FIRST_ROW_Y + index * ROW_HEIGHT;
        boolean selected = index == nav.selected();
        boolean waiting = pending != null && index < rows.size() && rows.get(index) == pending;
        g.setColor(waiting ? PENDING : selected ? MenuPainter.TEXT : MenuPainter.IDLE);
        g.setFont(Fonts.text(26f));
        String label = index < rows.size() ? rows.get(index).getLabel() : RESET_LABEL;
        g.drawString(label, LABEL_X, top + 26);
        if (index < rows.size()) {
            Action action = rows.get(index);
            Glyphs.draw(g, action, DeviceType.KEYBOARD, 460, top, GLYPH_SIZE);
            Glyphs.draw(g, action, pad, 760, top, GLYPH_SIZE);
        }
    }
}