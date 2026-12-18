package juego.ui;

import java.awt.Font;
import java.awt.Graphics2D;

import juego.audio.Sound;
import juego.audio.SoundPlayer;
import juego.input.Action;
import juego.input.DeviceType;
import juego.input.Keyboard;
import juego.input.PlayerInput;

/**
 * Fin de la demo: sale al terminar la última pantalla hecha. Solo un mensaje
 * y «Pulsa [glifo] para volver al menú», con el glifo de confirmar del
 * dispositivo que se esté usando.
 */
public final class DemoEndScreen {

    private final int width;
    private final int height;
    private final SoundPlayer sounds;

    public DemoEndScreen(int width, int height, SoundPlayer sounds) {
        this.width = width;
        this.height = height;
        this.sounds = sounds;
    }

    /**
     * @return si se ha pulsado confirmar (o salir): toca volver al menú.
     */
    public boolean update(PlayerInput input, Keyboard keyboard, double dt) {
        boolean done = input.wasPressed(Action.JUMP) || input.wasPressed(Action.EXIT)
                || keyboard.wasPressed(java.awt.event.KeyEvent.VK_ENTER);
        if (done) {
            sounds.play(Sound.PARRY);
        }
        return done;
    }

    public void render(Graphics2D g, DeviceType device) {
        MenuPainter.background(g, width, height);
        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setColor(MenuPainter.TEXT);
            copy.setFont(copy.getFont().deriveFont(Font.BOLD, 64f));
            MenuPainter.centered(copy, width, "FIN DE LA DEMO", 250);

            copy.setFont(copy.getFont().deriveFont(Font.PLAIN, 30f));
            copy.setColor(MenuPainter.IDLE);
            MenuPainter.centered(copy, width, "Eclipse sube al siguiente piso de la torre…", 320);
            MenuPainter.centered(copy, width, "Gracias por jugar.", 370);

            // «Pulsa [glifo] para volver al menú», centrado: se mide con el glifo dentro.
            int size = 36;
            copy.setFont(copy.getFont().deriveFont(Font.PLAIN, 30f));
            String before = "Pulsa ";
            String after = " para volver al menú";
            int glyph = Glyphs.draw(copy, Action.JUMP, device, -10_000, 0, size);
            int total = copy.getFontMetrics().stringWidth(before) + glyph + copy.getFontMetrics().stringWidth(after);
            int x = (width - total) / 2;
            int baseline = 500;
            copy.setColor(MenuPainter.TEXT);
            copy.drawString(before, x, baseline);
            x += copy.getFontMetrics().stringWidth(before);
            Glyphs.draw(copy, Action.JUMP, device, x, baseline - size + 8, size);
            x += glyph;
            copy.setColor(MenuPainter.TEXT);
            copy.drawString(after, x, baseline);
        } finally {
            copy.dispose();
        }
    }
}
