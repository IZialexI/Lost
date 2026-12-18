package lost.ui;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;

import lost.audio.AudioOptions;
import lost.audio.Sound;
import lost.audio.SoundPlayer;
import lost.input.Action;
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

    private static final int FIRST_ROW_Y = 330;
    private static final int ROW_SPACING = 70;
    /** Barra de volumen: un tramo por punto. */
    private static final int NOTCH_WIDTH = 22;
    private static final int NOTCH_GAP = 6;
    private static final int NOTCH_HEIGHT = 26;
    private static final Color NOTCH_ON = new Color(150, 110, 255);
    private static final Color NOTCH_OFF = new Color(50, 45, 75);

    private final int width;
    private final int height;
    private final SoundPlayer sounds;
    private final MenuNav nav;
    private final MenuAdjust adjust = new MenuAdjust();

    public SoundScreen(int width, int height, SoundPlayer sounds) {
        this.width = width;
        this.height = height;
        this.sounds = sounds;
        this.nav = new MenuNav(LABELS.length, sounds);
    }

    public Result update(PlayerInput input, Keyboard keyboard, double dt) {
        boolean confirmed = nav.update(input, keyboard, dt);
        if (input.wasPressed(Action.EXIT) || confirmed && nav.selected() == BACK_ROW) {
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
        MenuPainter.background(g, width, height);
        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setColor(MenuPainter.TEXT);
            copy.setFont(copy.getFont().deriveFont(Font.BOLD, 64f));
            MenuPainter.centered(copy, width, "Sonido", 180);
            copy.setFont(copy.getFont().deriveFont(Font.BOLD, 40f));
            for (int row = 0; row < LABELS.length; row++) {
                renderRow(copy, row);
            }
        } finally {
            copy.dispose();
        }
        int end = MenuPainter.hints(g, height, device, "Volver");
        MenuPainter.adjustHint(g, height, device, "Volumen", end);
    }

    /** Nombre, barra y número; en «Volver», solo el nombre. */
    private void renderRow(Graphics2D g, int row) {
        boolean selected = row == nav.selected();
        int baseline = FIRST_ROW_Y + row * ROW_SPACING;
        int left = width / 2 - 320;
        g.setColor(selected ? MenuPainter.TEXT : MenuPainter.IDLE);
        if (selected) {
            g.drawString("▶", left - 50, baseline);
        }
        g.drawString(LABELS[row], left, baseline);
        if (row == BACK_ROW) {
            return;
        }
        int barLeft = width / 2 - 60;
        g.drawString(String.valueOf(volume(row)), barLeft + AudioOptions.MAX * (NOTCH_WIDTH + NOTCH_GAP) + 20, baseline);
        for (int i = 0; i < AudioOptions.MAX; i++) {
            g.setColor(i < volume(row) ? NOTCH_ON : NOTCH_OFF);
            g.fillRect(barLeft + i * (NOTCH_WIDTH + NOTCH_GAP), baseline - NOTCH_HEIGHT - 1, NOTCH_WIDTH, NOTCH_HEIGHT);
        }
    }
}
