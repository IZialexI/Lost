package lost.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

import lost.audio.Sound;
import lost.audio.SoundPlayer;
import lost.input.Action;
import lost.input.DeviceType;
import lost.input.Keyboard;
import lost.input.PlayerInput;

/**
 * Fin de la demo: tarjeta de cierre al terminar la última pantalla hecha, con
 * el emblema del eclipse, mensaje de agradecimiento y el glifo de confirmar
 * del dispositivo activo para volver al menú.
 */
public final class DemoEndScreen {

    private final int width;
    private final int height;
    private final SoundPlayer sounds;
    private double time;

    public DemoEndScreen(int width, int height, SoundPlayer sounds) {
        this.width = width;
        this.height = height;
        this.sounds = sounds;
    }

    /**
     * @return si se ha pulsado confirmar o volver (Esc / Start / B): toca volver al menú.
     */
    public boolean update(PlayerInput input, Keyboard keyboard, double dt) {
        time += dt;
        boolean done = input.wasPressed(Action.JUMP)
                || input.wasPressed(Action.EXIT)
                || MenuNav.isGamepadBack(input, keyboard)
                || keyboard.wasPressed(java.awt.event.KeyEvent.VK_ENTER);
        if (done) {
            sounds.play(Sound.PARRY);
        }
        return done;
    }

    public void render(Graphics2D g, DeviceType device) {
        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int cardW = 820;
            int cardH = 470;
            int cardX = (width - cardW) / 2;
            int cardY = (height - cardH) / 2;

            MenuPainter.chamferPanel(copy, cardX, cardY, cardW, cardH, 18,
                    MenuPainter.SURFACE_DARK, MenuPainter.BORDER_CYAN);
            copy.setPaint(new GradientPaint(cardX + 24, cardY, MenuPainter.CYAN,
                    cardX + cardW - 24, cardY, MenuPainter.VIOLET));
            copy.fillRect(cardX + 24, cardY + 2, cardW - 48, 4);

            // Emblema compacto del eclipse encima del título.
            int ex = width / 2;
            int ey = cardY + 74;
            int er = 28;
            copy.setColor(new Color(0xA8, 0x55, 0xFF, 65));
            copy.fillOval(ex - er - 8, ey - er - 8, (er + 8) * 2, (er + 8) * 2);
            copy.setColor(new Color(0x04, 0x05, 0x0B));
            copy.fillOval(ex - er, ey - er, er * 2, er * 2);
            copy.setColor(MenuPainter.CYAN);
            copy.setStroke(new BasicStroke(2.2f));
            copy.drawOval(ex - er, ey - er, er * 2, er * 2);
            copy.setColor(Color.WHITE);
            copy.drawLine(ex - er - 8, ey + er - 4, ex + er + 8, ey - er + 4);
            copy.setStroke(new BasicStroke());

            MenuPainter.title(copy, width, "FIN DE LA DEMO", 48f, cardY + 186);

            // Mensaje central enmarcado.
            int msgW = 580;
            int msgX = (width - msgW) / 2;
            int msgY = cardY + 232;
            MenuPainter.chamferPanel(copy, msgX, msgY, msgW, 76, 10,
                    new Color(0x0C, 0x10, 0x20, 215), MenuPainter.BORDER_VIOLET);
            copy.setFont(Fonts.text(38f));
            copy.setColor(MenuPainter.TEXT);
            MenuPainter.centered(copy, width, "Gracias por jugar a Lost.", msgY + 50);

            // Pastilla inferior con pulso suave para «Pulsa [glifo] para volver al menú».
            int size = 34;
            copy.setFont(Fonts.text(34f));
            String before = "Pulsa ";
            String after = " para volver al menú";
            int glyph = Glyphs.draw(copy, Action.JUMP, device, -10_000, 0, size);
            int total = copy.getFontMetrics().stringWidth(before) + glyph + copy.getFontMetrics().stringWidth(after);
            int pillW = total + 54;
            int pillH = 56;
            int pillX = (width - pillW) / 2;
            int pillY = cardY + 356;
            int pulse = (int) (130 + 75 * (0.5 + 0.5 * Math.sin(time * 3.5)));
            MenuPainter.chamferPanel(copy, pillX, pillY, pillW, pillH, 10,
                    new Color(0x40, 0xF0, 0xFF, 24), new Color(0x40, 0xF0, 0xFF, pulse));

            int x = (width - total) / 2;
            int baseline = pillY + 38;
            copy.setColor(MenuPainter.TEXT);
            copy.drawString(before, x, baseline);
            x += copy.getFontMetrics().stringWidth(before);
            Glyphs.draw(copy, Action.JUMP, device, x, pillY + (pillH - size) / 2, size);
            x += glyph;
            copy.setColor(MenuPainter.TEXT);
            copy.drawString(after, x, baseline);
        } finally {
            copy.dispose();
        }
    }
}
