package lost.world;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;

/**
 * La salida al aire libre (el helipuerto): una zona pintada en el suelo con
 * marcas de pista y balizas enjauladas rojas mientras queden enemigos en su
 * tramo y verdes, con una flecha encima, cuando se puede salir. Entrar basta.
 * <p>
 * Como {@link Elevator}, solo es lógica y su dibujo: qué pasa al entrar lo
 * decide {@link StoryRules}.
 */
final class RooftopExit {

    private static final Color LOCKED = new Color(255, 50, 90);
    private static final Color OPEN = new Color(60, 255, 170);
    private static final Color PAINT = new Color(185, 168, 128);
    private static final Color PAINT_DARK = new Color(92, 84, 70);
    private static final Color HOUSING = new Color(48, 50, 74);
    private static final Color HOUSING_HI = new Color(90, 94, 128);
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
        int x = ((int) area.x) & ~1;
        int floor = ((int) area.getMaxY()) & ~1;
        int w = ((int) area.width) & ~1;
        // Marca de pista de helipuerto en bloques de 2×2
        g.setColor(PAINT_DARK);
        g.fillRect(x - 4, floor, w + 8, 6);
        g.setColor(PAINT);
        g.fillRect(x, floor + 2, w, 2);
        g.setColor(new Color(44, 46, 62));
        for (int sx = x + 16; sx < x + w - 12; sx += 24) {
            g.fillRect(sx, floor + 2, 6, 2);
        }
        // Balizas perimetrales enjauladas (múltiplos de 2 px)
        Color light = open ? OPEN : LOCKED;
        Color dimLight = light.darker().darker();
        for (int i = 0; i < BEACONS; i++) {
            int bx = (x + i * (w - 12) / (BEACONS - 1)) & ~1;
            boolean lit = ((int) (clock * 6) + i) % BEACONS != 0;
            g.setColor(HOUSING);
            g.fillRect(bx, floor - 4, 12, 4);
            g.setColor(HOUSING_HI);
            g.fillRect(bx + 2, floor - 4, 8, 2);
            g.setColor(lit ? light : dimLight);
            g.fillRect(bx + 2, floor - 10, 8, 6);
            if (lit) {
                g.setColor(new Color(255, 255, 255, 180));
                g.fillRect(bx + 4, floor - 8, 4, 2);
                g.setColor(new Color(light.getRed(), light.getGreen(), light.getBlue(), 44));
                g.fillRect(bx - 2, floor - 12, 16, 12);
            }
            g.setColor(HOUSING_HI);
            g.fillRect(bx, floor - 10, 12, 2);
            g.fillRect(bx, floor - 10, 2, 6);
            g.fillRect(bx + 10, floor - 10, 2, 6);
        }
        if (!open) {
            return;
        }
        int ax = ((int) area.getCenterX()) & ~1;
        int ay = (floor - 150 + (((int) (Math.sin(clock * 5) * 6)) & ~1)) & ~1;
        g.setColor(OPEN);
        g.fillRect(ax - 4, ay, 10, 14);
        for (int row = 0; row < 12; row += 2) {
            g.fillRect(ax - 10 + row, ay + 14 + row, 22 - row * 2, 2);
        }
    }
}
