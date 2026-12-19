package lost.ui;

import java.awt.Color;
import java.awt.Graphics2D;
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

    private static final int ROW_HEIGHT = 29;
    private static final int STICK_RADIUS = 34;
    private static final Color ROW_LIT = new Color(90, 200, 120, 190);
    private static final Color ROW_IDLE = new Color(40, 40, 52);
    private static final Color STICK_RING = new Color(70, 70, 85);
    private static final Color STICK_DOT = new Color(120, 220, 255);
    private static final Color BAR = new Color(240, 200, 60);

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
            MenuPainter.title(copy, width, "Prueba de entrada", 44f, 70);

            int shown = Math.min(devices.size(), MAX_DEVICES);
            int columnWidth = width / MAX_DEVICES;
            for (int i = 0; i < shown; i++) {
                renderDevice(copy, devices.get(i), i * columnWidth + 40, 120);
            }
            renderExitBar(copy);
        } finally {
            copy.dispose();
        }
    }

    /** Un dispositivo: su nombre, una fila por acción (iluminada si se mantiene) y su stick. */
    private void renderDevice(Graphics2D g, DeviceState device, int left, int top) {
        // El panel crece lo justo para que el stick (con el punto hasta el
        // borde del recorrido) quede dentro; sin stick, el de siempre.
        int panelHeight = device.hasStick() ? 566 : 470;
        MenuPainter.panel(g, left - 16, top - 46, width / MAX_DEVICES - 48, panelHeight);
        g.setColor(MenuPainter.TEXT);
        g.setFont(Fonts.text(32f));
        g.drawString(device.name(), left, top);

        int rowWidth = width / MAX_DEVICES - 80;
        int y = top + 14;
        for (Action action : Action.values()) {
            boolean lit = device.held().contains(action);
            g.setColor(lit ? ROW_LIT : ROW_IDLE);
            g.fillRoundRect(left, y, rowWidth, ROW_HEIGHT - 4, 10, 10);
            // Texto mínimo de 16 px: con el glifo de 19 px los nombres de
            // tecla («ESCAPE», «Options»…) salían a ~10 px y no se leían.
            Glyphs.draw(g, action, device.type(), left + 8, y + 3, ROW_HEIGHT - 10, 16f);
            g.setColor(lit ? Color.WHITE : MenuPainter.DIM);
            g.setFont(Fonts.text(22f));
            g.drawString(action.getLabel(), left + 130, y + ROW_HEIGHT / 2 + 3);
            y += ROW_HEIGHT;
        }
        if (device.hasStick()) {
            renderStick(g, device, left + STICK_RADIUS + 8, y + STICK_RADIUS + 14);
        }
    }

    /** Círculo del recorrido del stick con un punto donde está ahora. */
    private void renderStick(Graphics2D g, DeviceState device, int centerX, int centerY) {
        g.setColor(STICK_RING);
        g.drawOval(centerX - STICK_RADIUS, centerY - STICK_RADIUS, STICK_RADIUS * 2, STICK_RADIUS * 2);
        g.drawLine(centerX - STICK_RADIUS, centerY, centerX + STICK_RADIUS, centerY);
        g.drawLine(centerX, centerY - STICK_RADIUS, centerX, centerY + STICK_RADIUS);
        int dotX = centerX + (int) (device.stickX() * STICK_RADIUS);
        int dotY = centerY + (int) (device.stickY() * STICK_RADIUS);
        g.setColor(STICK_DOT);
        g.fillOval(dotX - 8, dotY - 8, 16, 16);
        g.setColor(MenuPainter.DIM);
        g.setFont(Fonts.text(20f));
        g.drawString(String.format("Stick  x %+.2f   y %+.2f", device.stickX(), device.stickY()),
                centerX + STICK_RADIUS + 16, centerY + 5);
    }

    private void renderExitBar(Graphics2D g) {
        g.setColor(MenuPainter.TEXT);
        g.setFont(Fonts.text(30f));
        MenuPainter.centered(g, width, "Mantén Salir para volver", height - 50);
        int barWidth = 360;
        int left = (width - barWidth) / 2;
        g.setColor(ROW_IDLE);
        g.fillRect(left, height - 36, barWidth, 12);
        g.setColor(BAR);
        g.fillRect(left, height - 36, (int) (barWidth * exitProgress()), 12);
    }
}
