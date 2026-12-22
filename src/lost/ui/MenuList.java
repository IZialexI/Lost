package lost.ui;

import java.awt.Graphics2D;
import java.util.Arrays;

import lost.audio.SoundPlayer;
import lost.input.Keyboard;
import lost.input.PlayerInput;

/**
 * Lista vertical de opciones con navegación ({@link MenuNav}) y opciones que
 * pueden estar deshabilitadas: se ven en gris con su sufijo, se pueden
 * marcar, pero confirmarlas no hace nada. Soporta diseño centrado o en
 * columna alineada a la izquierda (para la portada).
 */
final class MenuList {

    private static final String SOON = "  (Próximamente)";
    static final int SPACING = 64;

    private final String[] labels;
    private final boolean[] enabled;
    private final String disabledSuffix;
    private final MenuNav nav;
    private final SelectionBand band;
    private final int spacing;

    MenuList(SoundPlayer sounds, String[] labels, boolean[] enabled) {
        this(sounds, labels, enabled, SOON, SPACING);
    }

    /** Lista con las opciones deshabilitadas marcadas con {@code disabledSuffix} en vez de «Próximamente». */
    MenuList(SoundPlayer sounds, String[] labels, boolean[] enabled, String disabledSuffix) {
        this(sounds, labels, enabled, disabledSuffix, SPACING);
    }

    /** Lista con espaciado vertical configurable. */
    MenuList(SoundPlayer sounds, String[] labels, boolean[] enabled, String disabledSuffix, int spacing) {
        this.labels = labels;
        this.enabled = enabled;
        this.disabledSuffix = disabledSuffix;
        this.spacing = spacing;
        this.nav = new MenuNav(labels.length, sounds);
        this.band = new SelectionBand(spacing);
    }

    /** Lista con todas las opciones habilitadas. */
    MenuList(SoundPlayer sounds, String... labels) {
        this(sounds, labels, allTrue(labels.length), SOON, SPACING);
    }

    void setLabel(int index, String label) {
        labels[index] = label;
    }

    int count() {
        return labels.length;
    }

    int spacing() {
        return spacing;
    }

    int selected() {
        return nav.selected();
    }

    boolean isEnabled(int index) {
        return enabled[index];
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
        int bandWidth = Math.min(760, width - 128);
        renderCentered(g, (width - bandWidth) / 2, bandWidth, firstBaselineY);
    }

    /** Dibuja las opciones centradas dentro de un panel concreto ({@code left}, {@code bandWidth}). */
    void renderCentered(Graphics2D g, int left, int bandWidth, int firstBaselineY) {
        band.layoutAndDraw(g, left, bandWidth, firstBaselineY);
        g.setFont(Fonts.text(48f));
        for (int i = 0; i < labels.length; i++) {
            boolean selected = i == nav.selected();
            int baseline = firstBaselineY + i * spacing;
            String text = labels[i] + (enabled[i] ? "" : disabledSuffix);
            int x = left + (bandWidth - g.getFontMetrics().stringWidth(text)) / 2;
            g.setColor(!enabled[i] ? MenuPainter.DIM : selected ? MenuPainter.TEXT : MenuPainter.IDLE);
            g.drawString(text, x, baseline);
        }
    }

    /** Dibuja las opciones alineadas a la izquierda dentro de un carril (portada principal). */
    void renderLeft(Graphics2D g, int left, int bandWidth, int firstBaselineY) {
        band.layoutAndDraw(g, left, bandWidth, firstBaselineY);
        g.setFont(Fonts.text(46f));
        int textX = left + 48;
        for (int i = 0; i < labels.length; i++) {
            boolean selected = i == nav.selected();
            int baseline = firstBaselineY + i * spacing;
            String text = labels[i] + (enabled[i] ? "" : disabledSuffix);
            // Ligero desplazamiento hacia delante en la fila enfocada para dar respuesta táctil.
            int x = textX + (selected ? 6 : 0);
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
