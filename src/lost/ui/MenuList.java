package lost.ui;

import java.awt.Graphics2D;
import java.util.Arrays;

import lost.audio.SoundPlayer;
import lost.input.Keyboard;
import lost.input.PlayerInput;

/**
 * Lista vertical de opciones con navegación ({@link MenuNav}) y opciones que
 * pueden estar deshabilitadas: se ven en gris con «Próximamente», se pueden
 * marcar, pero confirmarlas no hace nada.
 */
final class MenuList {

    private static final String SOON = "  (Próximamente)";
    private static final int SPACING = 68;

    private final String[] labels;
    private final boolean[] enabled;
    private final String disabledSuffix;
    private final MenuNav nav;
    private final SelectionBand band = new SelectionBand(SPACING);

    MenuList(SoundPlayer sounds, String[] labels, boolean[] enabled) {
        this(sounds, labels, enabled, SOON);
    }

    /** Lista con las opciones deshabilitadas marcadas con {@code disabledSuffix} en vez de «Próximamente». */
    MenuList(SoundPlayer sounds, String[] labels, boolean[] enabled, String disabledSuffix) {
        this.labels = labels;
        this.enabled = enabled;
        this.disabledSuffix = disabledSuffix;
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

    /** Marca esa opción sin sonar: para fijar la selección inicial de un menú. */
    void select(int index) {
        nav.select(index);
        band.select(index);
    }

    /**
     * Avanza la navegación un paso.
     *
     * @return el índice de la opción confirmada, o -1 si no se confirmó
     *         ninguna (o se confirmó una deshabilitada, que no hace nada).
     */
    int update(PlayerInput input, Keyboard keyboard, double dt) {
        boolean confirmed = nav.update(input, keyboard, dt);
        band.select(nav.selected());
        band.animate(dt);
        return confirmed && enabled[nav.selected()] ? nav.selected() : -1;
    }

    /** Dibuja las opciones centradas; la primera con su base en {@code firstBaselineY}. */
    void render(Graphics2D g, int width, int firstBaselineY) {
        band.layoutAndDraw(g, width, firstBaselineY);
        g.setFont(Fonts.text(50f));
        for (int i = 0; i < labels.length; i++) {
            boolean selected = i == nav.selected();
            int baseline = firstBaselineY + i * SPACING;
            String text = labels[i] + (enabled[i] ? "" : disabledSuffix);
            int x = (width - g.getFontMetrics().stringWidth(text)) / 2;
            g.setColor(!enabled[i] ? MenuPainter.DIM : selected ? MenuPainter.TEXT : MenuPainter.IDLE);
            g.drawString(text, x, baseline);
        }
    }

    private static boolean[] allTrue(int count) {
        boolean[] all = new boolean[count];
        Arrays.fill(all, true);
        return all;
    }
}
