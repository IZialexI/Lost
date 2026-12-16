package juego.ui;

import java.awt.Font;
import java.awt.Graphics2D;
import java.util.Arrays;

import juego.audio.SoundPlayer;
import juego.input.Keyboard;
import juego.input.PlayerInput;

/**
 * Lista vertical de opciones con navegación ({@link MenuNav}) y opciones que
 * pueden estar deshabilitadas: se ven en gris con «Próximamente», se pueden
 * marcar, pero confirmarlas no hace nada.
 */
final class MenuList {

    private static final String SOON = "  (Próximamente)";
    private static final int SPACING = 56;

    private final String[] labels;
    private final boolean[] enabled;
    private final MenuNav nav;

    MenuList(SoundPlayer sounds, String[] labels, boolean[] enabled) {
        this.labels = labels;
        this.enabled = enabled;
        this.nav = new MenuNav(labels.length, sounds);
    }

    /** Lista con todas las opciones habilitadas. */
    MenuList(SoundPlayer sounds, String... labels) {
        this(sounds, labels, allTrue(labels.length));
    }

    void setLabel(int index, String label) {
        labels[index] = label;
    }

    int selected() {
        return nav.selected();
    }

    /**
     * Avanza la navegación un paso.
     *
     * @return el índice de la opción confirmada, o -1 si no se confirmó
     *         ninguna (o se confirmó una deshabilitada, que no hace nada).
     */
    int update(PlayerInput input, Keyboard keyboard, double dt) {
        boolean confirmed = nav.update(input, keyboard, dt);
        return confirmed && enabled[nav.selected()] ? nav.selected() : -1;
    }

    /** Dibuja las opciones centradas; la primera con su base en {@code firstBaselineY}. */
    void render(Graphics2D g, int width, int firstBaselineY) {
        g.setFont(g.getFont().deriveFont(Font.BOLD, 40f));
        for (int i = 0; i < labels.length; i++) {
            boolean selected = i == nav.selected();
            g.setColor(!enabled[i] ? MenuPainter.DIM : selected ? MenuPainter.TEXT : MenuPainter.IDLE);
            String text = (selected ? "▶ " : "") + labels[i] + (enabled[i] ? "" : SOON);
            MenuPainter.centered(g, width, text, firstBaselineY + i * SPACING);
        }
    }

    private static boolean[] allTrue(int count) {
        boolean[] all = new boolean[count];
        Arrays.fill(all, true);
        return all;
    }
}
