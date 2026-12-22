package lost.ui;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;

import lost.audio.AudioOptions;
import lost.audio.Sound;
import lost.audio.SoundPlayer;
import lost.input.DeviceType;
import lost.input.Keyboard;
import lost.input.PlayerInput;

/**
 * Opciones → Sonido: el volumen de la música y el de los efectos, que se
 * cambian con izquierda/derecha y se oyen al momento (la música ya suena y
 * cada cambio de los efectos suena con el volumen nuevo).
 */
public final class SoundScreen {

    /** Lo que ha pasado en este paso; con {@code CHANGED} toca guardar las opciones. */
    public enum Result { CHANGED, BACK, NONE }

    private static final String[] LABELS = { "Música", "Efectos", "Volver" };
    private static final int MUSIC_ROW = 0;
    private static final int BACK_ROW = 2;

    private static final int ROW_SPACING = 76;
    /** Barra de volumen segmentada estilo LED cyberpunk. */
    private static final int NOTCH_WIDTH = 24;
    private static final int NOTCH_GAP = 7;
    private static final int NOTCH_HEIGHT = 28;
    private static final Color NOTCH_OFF = new Color(36, 40, 62);

    private final int width;
    private final int height;
    private final SoundPlayer sounds;
    private final MenuNav nav;
    private final MenuAdjust adjust = new MenuAdjust();
    private final SelectionBand band = new SelectionBand(ROW_SPACING);

    public SoundScreen(int width, int height, SoundPlayer sounds) {
        this.width = width;
        this.height = height;
        this.sounds = sounds;
        this.nav = new MenuNav(LABELS.length, sounds);
    }

    public Result update(PlayerInput input, Keyboard keyboard, double dt) {
        boolean confirmed = nav.update(input, keyboard, dt);
        band.select(nav.selected());
        band.animate(dt);
        if (MenuNav.isBack(input, keyboard, sounds) || confirmed && nav.selected() == BACK_ROW) {
            return Result.BACK;
        }
        int delta = adjust.update(input, keyboard, dt);
        if (delta == 0 || nav.selected() == BACK_ROW) {
            return Result.NONE;
        }
        int before = volume(nav.selected());
        if (nav.selected() == MUSIC_ROW) {
            AudioOptions.setMusic(before + delta);
        } else {
            AudioOptions.setEffects(before + delta);
        }
        if (volume(nav.selected()) == before) {
            return Result.NONE; // Ya estaba en el extremo.
        }
        sounds.play(Sound.DASH);
        return Result.CHANGED;
    }

    private static int volume(int row) {
        return row == MUSIC_ROW ? AudioOptions.music() : AudioOptions.effects();
    }

    public void render(Graphics2D g, DeviceType device) {
        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            MenuPainter.title(copy, width, "Sonido", 52f, 150);

            int panelW = 840;
            int panelX = (width - panelW) / 2;
            int panelY = 216;
            int panelH = LABELS.length * ROW_SPACING + 66;
            MenuPainter.chamferPanel(copy, panelX, panelY, panelW, panelH, 14);

            int firstRowY = panelY + 70;
            band.layoutAndDraw(copy, panelX + 20, panelW - 40, firstRowY);

            for (int row = 0; row < LABELS.length; row++) {
                renderRow(copy, row, panelX, panelW, firstRowY + row * ROW_SPACING);
            }
        } finally {
            copy.dispose();
        }
        int end = MenuPainter.hints(g, width, height, device, "Volver", true);
        MenuPainter.adjustHint(g, height, device, "Volumen", end);
    }

    /** Nombre, barra segmentada con degradado cian-violeta y lectura numérica. */
    private void renderRow(Graphics2D g, int row, int panelX, int panelW, int baseline) {
        boolean selected = row == nav.selected();
        g.setFont(Fonts.text(46f));
        g.setColor(selected ? MenuPainter.TEXT : MenuPainter.IDLE);
        if (row == BACK_ROW) {
            int bx = panelX + (panelW - g.getFontMetrics().stringWidth(LABELS[row])) / 2;
            g.drawString(LABELS[row], bx, baseline);
            return;
        }
        g.drawString(LABELS[row], panelX + 74, baseline);

        int vol = volume(row);
        int barLeft = panelX + 300;
        if (selected) {
            g.setColor(vol > 0 ? MenuPainter.CYAN : MenuPainter.DIM);
            MenuPainter.arrow(g, barLeft - 28, baseline - 14, 14, -1);
        }
        for (int i = 0; i < AudioOptions.MAX; i++) {
            int nx = barLeft + i * (NOTCH_WIDTH + NOTCH_GAP);
            int ny = baseline - NOTCH_HEIGHT - 1;
            Polygon seg = MenuPainter.chamferRect(nx, ny, NOTCH_WIDTH, NOTCH_HEIGHT, 4);
            if (i < vol) {
                float t = i / (float) Math.max(1, AudioOptions.MAX - 1);
                g.setColor(blend(MenuPainter.CYAN, MenuPainter.VIOLET, t));
            } else {
                g.setColor(NOTCH_OFF);
            }
            g.fillPolygon(seg);
        }
        int barRight = barLeft + AudioOptions.MAX * (NOTCH_WIDTH + NOTCH_GAP);
        if (selected) {
            g.setColor(vol < AudioOptions.MAX ? MenuPainter.CYAN : MenuPainter.DIM);
            MenuPainter.arrow(g, barRight + 6, baseline - 14, 14, 1);
        }
        g.setFont(Fonts.text(36f));
        g.setColor(selected ? MenuPainter.CYAN : MenuPainter.IDLE);
        g.drawString(vol + " / " + AudioOptions.MAX, barRight + 32, baseline - 2);
    }

    private static Color blend(Color a, Color b, float t) {
        int r = (int) (a.getRed() + (b.getRed() - a.getRed()) * t);
        int g = (int) (a.getGreen() + (b.getGreen() - a.getGreen()) * t);
        int bl = (int) (a.getBlue() + (b.getBlue() - a.getBlue()) * t);
        return new Color(r, g, bl);
    }
}
