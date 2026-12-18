package juego.world;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;

/**
 * La salida al aire libre (el helipuerto): una zona pintada en el suelo con
 * balizas rojas mientras queden enemigos en su tramo y verdes, con una flecha
 * encima, cuando se puede salir. Entrar en ella basta.
 * <p>
 * Como {@link Elevator}, solo es lógica y su dibujo: qué pasa al entrar lo
 * decide {@link StoryRules}.
 */
final class RooftopExit {

    private static final Color LOCKED = new Color(255, 50, 90);
    private static final Color OPEN = new Color(60, 255, 170);
    private static final Color PAINT = new Color(150, 140, 120);
    private static final int BEACONS = 5;

    private final Rectangle2D.Double area;
    private boolean open;

    RooftopExit(Rectangle2D.Double area) {
        this.area = area;
    }

    void open() {
        open = true;
    }

    boolean isOpen() {
        return open;
    }

    /** ¿Está el jugador dentro, de pie en el suelo? */
    boolean contains(Player player) {
        return player.onGround && area.intersects(player.bounds());
    }

    Rectangle2D.Double area() {
        return area;
    }

    void collectLights(Lighting lighting, double clock) {
        int rgb = open ? 0x3CFFAA : 0xFF325A;
        double pulse = 0.75 + 0.25 * Math.sin(clock * 6);
        lighting.addLight(area.getCenterX(), area.getMaxY() - 10, area.width * 0.9, rgb, (open ? 0.8 : 0.5) * pulse);
    }

    void render(Graphics2D g, double clock) {
        int x = (int) area.x;
        int floor = (int) area.getMaxY();
        int w = (int) area.width;
        // La marca del helipuerto vista de canto: una franja con muescas.
        g.setColor(PAINT);
        g.fillRect(x, floor, w, 4);
        for (int i = 0; i < BEACONS; i++) {
            int bx = x + i * (w - 8) / (BEACONS - 1);
            // Se encienden en cadena, de fuera adentro y vuelta.
            boolean lit = ((int) (clock * 6) + i) % BEACONS != 0;
            Color light = open ? OPEN : LOCKED;
            g.setColor(lit ? light : light.darker().darker());
            g.fillRect(bx, floor - 6, 8, 6);
        }
        if (!open) {
            return;
        }
        // Flecha hacia abajo: basta con ponerse ahí.
        int ax = (int) area.getCenterX();
        int ay = floor - 150 + (int) (Math.sin(clock * 5) * 6);
        g.setColor(OPEN);
        g.fillRect(ax - 4, ay, 10, 14);
        for (int row = 0; row < 12; row += 2) {
            g.fillRect(ax - 10 + row, ay + 14 + row, 22 - row * 2, 2);
        }
    }
}
