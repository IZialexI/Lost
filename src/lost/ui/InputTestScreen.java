package lost.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.List;

import lost.input.Action;
import lost.input.DeviceState;
import lost.input.DeviceType;
import lost.input.PlayerInput;

/**
 * Prueba de entrada: muestra el teclado y cada mando conectado con todas las
 * acciones, iluminadas mientras se mantienen, y la posición del stick de cada
 * mando. Como «Salir» también se está probando, para volver hay que
 * <b>mantenerlo 1 s</b> (con una barra de progreso).
 */
public final class InputTestScreen {

    /** Segundos que hay que mantener Salir para volver. */
    static final double EXIT_HOLD_TIME = 1;
    /** Más dispositivos de estos no caben en la pantalla; el juego solo usa 2 mandos y el teclado. */
    private static final int MAX_DEVICES = 3;

    private static final int ROW_HEIGHT = 28;
    private static final int STICK_RADIUS = 34;
    private static final Color ROW_LIT = new Color(64, 240, 200, 75);
    private static final Color ROW_LIT_BORDER = new Color(64, 240, 255, 220);
    private static final Color ROW_IDLE = new Color(22, 26, 40, 210);
    private static final Color STICK_RING = new Color(85, 95, 124);
    private static final Color STICK_DEADZONE = new Color(85, 95, 124, 90);

    private final int width;
    private final int height;
    /** Segundos que lleva mantenido Salir; se reinicia al soltarlo. */
    private double exitHeld;

    public InputTestScreen(int width, int height) {
        this.width = width;
        this.height = height;
    }

    /**
     * Cuenta cuánto se mantiene Salir.
     *
     * @return si ya se ha mantenido lo bastante y hay que volver.
     */
    public boolean update(PlayerInput input, double dt) {
        exitHeld = input.isDown(Action.EXIT) ? exitHeld + dt : 0;
        return exitHeld >= EXIT_HOLD_TIME;
    }

    /** Fracción de la barra de salida, de 0 a 1. */
    double exitProgress() {
        return Math.min(exitHeld / EXIT_HOLD_TIME, 1);
    }

    public void render(Graphics2D g, DeviceType device, List<DeviceState> devices) {
        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            MenuPainter.title(copy, width, "Prueba de entrada", 42f, 66);

            int shown = Math.min(devices.size(), MAX_DEVICES);
            int columnWidth = (width - 64) / MAX_DEVICES;
            for (int i = 0; i < shown; i++) {
                renderDevice(copy, devices.get(i), 32 + i * columnWidth + 16, 120, columnWidth - 32);
            }
            renderExitBar(copy);
        } finally {
            copy.dispose();
        }
    }

    /** Un dispositivo: su nombre, una fila por acción (iluminada si se mantiene) y su stick. */
    private void renderDevice(Graphics2D g, DeviceState device, int left, int top, int colWidth) {
        int panelHeight = device.hasStick() ? 544 : 452;
        Color accent = device.type() == DeviceType.PLAYSTATION ? MenuPainter.VIOLET
                : device.type() == DeviceType.XBOX ? new Color(96, 210, 110) : MenuPainter.CYAN;
        MenuPainter.chamferPanel(g, left - 12, top - 34, colWidth + 24, panelHeight, 12,
                MenuPainter.SURFACE, new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 120));
        g.setColor(accent);
        g.fillRect(left - 10, top - 24, 4, 24);

        g.setColor(MenuPainter.TEXT);
        g.setFont(Fonts.text(30f));
        g.drawString(device.name(), left + 4, top - 4);

        int y = top + 12;
        for (Action action : Action.values()) {
            boolean lit = device.held().contains(action);
            g.setColor(lit ? ROW_LIT : ROW_IDLE);
            g.fillRoundRect(left, y, colWidth, ROW_HEIGHT - 4, 8, 8);
            if (lit) {
                g.setColor(ROW_LIT_BORDER);
                g.setStroke(new BasicStroke(1.3f));
                g.drawRoundRect(left, y, colWidth, ROW_HEIGHT - 4, 8, 8);
                g.setStroke(new BasicStroke());
            }
            Glyphs.draw(g, action, device.type(), left + 8, y + 3, ROW_HEIGHT - 10, 16f);
            g.setColor(lit ? Color.WHITE : MenuPainter.IDLE);
            g.setFont(Fonts.text(22f));
            g.drawString(action.getLabel(), left + 126, y + ROW_HEIGHT / 2 + 4);
            y += ROW_HEIGHT;
        }
        if (device.hasStick()) {
            renderStick(g, device, left + STICK_RADIUS + 10, y + STICK_RADIUS + 12);
        }
    }

    /** Círculo del recorrido del stick con zona muerta, vector activo y punto. */
    private void renderStick(Graphics2D g, DeviceState device, int centerX, int centerY) {
        g.setColor(STICK_RING);
        g.drawOval(centerX - STICK_RADIUS, centerY - STICK_RADIUS, STICK_RADIUS * 2, STICK_RADIUS * 2);
        int dz = (int) (STICK_RADIUS * 0.25);
        g.setColor(STICK_DEADZONE);
        g.drawOval(centerX - dz, centerY - dz, dz * 2, dz * 2);
        g.drawLine(centerX - STICK_RADIUS, centerY, centerX + STICK_RADIUS, centerY);
        g.drawLine(centerX, centerY - STICK_RADIUS, centerX, centerY + STICK_RADIUS);

        int dotX = centerX + (int) (device.stickX() * STICK_RADIUS);
        int dotY = centerY + (int) (device.stickY() * STICK_RADIUS);
        g.setColor(new Color(0x40, 0xF0, 0xFF, 160));
        g.setStroke(new BasicStroke(2f));
        g.drawLine(centerX, centerY, dotX, dotY);
        g.setStroke(new BasicStroke());
        g.setColor(MenuPainter.CYAN);
        g.fillOval(dotX - 7, dotY - 7, 14, 14);
        g.setColor(Color.WHITE);
        g.fillOval(dotX - 3, dotY - 3, 6, 6);

        g.setColor(MenuPainter.IDLE);
        g.setFont(Fonts.text(22f));
        g.drawString(String.format("Stick  x %+.2f   y %+.2f", device.stickX(), device.stickY()),
                centerX + STICK_RADIUS + 16, centerY + 6);
    }

    private void renderExitBar(Graphics2D g) {
        MenuPainter.hintBar(g, width, height);
        g.setColor(MenuPainter.TEXT);
        g.setFont(Fonts.text(26f));
        MenuPainter.centered(g, width, "Mantén Salir (Esc / Start) 1 s para volver", height - 30);
        int barWidth = 380;
        int left = (width - barWidth) / 2;
        int barY = height - 18;
        g.setColor(ROW_IDLE);
        g.fillRect(left, barY, barWidth, 10);
        g.setColor(MenuPainter.AMBER);
        g.fillRect(left, barY, (int) (barWidth * exitProgress()), 10);
        g.setColor(new Color(0x40, 0xF0, 0xFF, 90));
        g.drawRect(left, barY, barWidth, 10);
    }
}
