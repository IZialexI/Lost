package lost.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Shape;

import lost.audio.SoundPlayer;
import lost.input.Action;
import lost.input.DeviceType;
import lost.input.Keyboard;
import lost.input.PlayerInput;

/**
 * Menú principal: título, récord y las cinco opciones del juego completo.
 * Funcionan Modo Historia, Supervivencia, Entrenamiento, Opciones y Salir.
 * <p>
 * El título «LOST» lleva el estilo del juego: cian con sombra magenta, el
 * eclipse detrás (un disco negro con un aro de luz) y, cada pocos segundos,
 * un fallo de señal muy breve con el texto partido en franjas desviadas.
 */
public final class MenuScreen {

    /** Lo que decidió el jugador en este menú. */
    public enum Result { STORY, SURVIVAL, TRAINING, OPTIONS, QUIT, NONE }

    private static final String TITLE = "LOST";
    private static final String[] LABELS = { "Modo Historia", "Supervivencia", "Entrenamiento", "Opciones", "Salir" };
    private static final boolean[] ENABLED = { true, true, true, true, true };
    private static final Result[] RESULTS = { Result.STORY, Result.SURVIVAL, Result.TRAINING, Result.OPTIONS, Result.QUIT };
    /** Cada esteos, el título falla la señal durante {@link #GLITCH_TIME} segundos. */
    private static final double GLITCH_PERIOD = 4.0;
    private static final double GLITCH_TIME = 0.1;
    private static final int TITLE_BASELINE = 190;

    private final int width;
    private final int height;
    private final MenuList list;
    /** Segundos desde que se abrió: mueven el fallo de señal. */
    private double time;
    private int record;

    public MenuScreen(int width, int height, SoundPlayer sounds) {
        this.width = width;
        this.height = height;
        this.list = new MenuList(sounds, LABELS, ENABLED);
    }

    /** Rondas máximas alcanzadas, para mostrarlas bajo el título. */
    public void setRecord(int record) {
        this.record = record;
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

    /** Dibuja el menú: título, récord, opciones y los glifos del dispositivo activo. */
    public void render(Graphics2D g, DeviceType device) {
        Graphics2D copy = (Graphics2D) g.create();
        try {
            drawEclipse(copy);
            drawTitle(copy);
            copy.setFont(Fonts.text(32f));
            copy.setColor(MenuPainter.DIM);
            MenuPainter.centered(copy, width, "Récord: " + record, 240);
            list.render(copy, width, 340);
        } finally {
            copy.dispose();
        }
        MenuPainter.hints(g, height, device, "Salir");
    }

    /** El eclipse del juego detrás del título: un disco negro con un aro de luz cian. */
    private void drawEclipse(Graphics2D g) {
        int cx = width / 2;
        int cy = 118;
        int r = 72;
        g.setColor(new Color(0x40, 0xF0, 0xFF, 22)); // Halo tenue.
        g.fillOval(cx - r - 12, cy - r - 12, 2 * (r + 12), 2 * (r + 12));
        g.setColor(new Color(0x40, 0xF0, 0xFF, 60));
        g.setStroke(new BasicStroke(6f));
        g.drawOval(cx - r - 3, cy - r - 3, 2 * (r + 3), 2 * (r + 3));
        g.setColor(new Color(0x40, 0xF0, 0xFF, 190));
        g.setStroke(new BasicStroke(2.5f));
        g.drawOval(cx - r - 1, cy - r - 1, 2 * (r + 1), 2 * (r + 1));
        g.setColor(new Color(0x02, 0x03, 0x06)); // El disco, negro.
        g.fillOval(cx - r, cy - r, 2 * r, 2 * r);
        g.setStroke(new BasicStroke());
    }

    /** «LOST»: cian con sombra magenta desplazada 4 px y, a ratos, franjas desviadas. */
    private void drawTitle(Graphics2D g) {
        g.setFont(Fonts.title(96f));
        FontMetrics fm = g.getFontMetrics();
        int x = (width - fm.stringWidth(TITLE)) / 2;
        g.setColor(MenuPainter.MAGENTA);
        g.drawString(TITLE, x + 4, TITLE_BASELINE + 4);
        if (time % GLITCH_PERIOD >= GLITCH_TIME) {
            g.setColor(MenuPainter.CYAN);
            g.drawString(TITLE, x, TITLE_BASELINE);
            return;
        }
        // Fallo de señal: el texto se parte en franjas horizontales desviadas.
        Shape clip = g.getClip();
        int top = TITLE_BASELINE - fm.getAscent();
        int stripe = Math.max(1, fm.getHeight() / 4);
        for (int i = 0; i < 4; i++) {
            g.setClip(x - 30, top + i * stripe, fm.stringWidth(TITLE) + 60, stripe);
            int shift = (i % 2 == 0 ? 1 : -1) * (10 + (int) (6 * Math.sin(time * 57 + i * 2.3)));
            g.setColor(MenuPainter.MAGENTA);
            g.drawString(TITLE, x + 4 + shift, TITLE_BASELINE + 4);
            g.setColor(MenuPainter.CYAN);
            g.drawString(TITLE, x + shift, TITLE_BASELINE);
        }
        g.setClip(clip);
    }
}
