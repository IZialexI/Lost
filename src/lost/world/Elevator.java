package lost.world;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;

/**
 * El ascensor que termina una pantalla. Empieza cerrado (luz roja); cuando
 * su zona queda limpia de enemigos se abre: la luz pasa a verde, las puertas
 * se separan y una flecha sube y baja encima. Dentro y pulsando arriba, se
 * entra y la pantalla termina.
 * <p>
 * Solo es lógica y su dibujo; quién lo abre y qué pasa al entrar lo decide
 * {@link StoryRules}.
 */
final class Elevator {

    /** Lo que tarda en abrirse la puerta, por la animación. */
    private static final double OPEN_TIME = 0.6;
    /** Pulsar arriba con el stick: hace falta inclinarlo al menos esto. */
    static final double UP_THRESHOLD = 0.6;

    private static final Color FRAME = new Color(44, 40, 70);
    private static final Color FRAME_EDGE = new Color(90, 80, 140);
    private static final Color INSIDE = new Color(14, 12, 26);
    private static final Color DOOR = new Color(62, 58, 96);
    private static final Color DOOR_LINE = new Color(38, 34, 62);
    private static final Color LOCKED = new Color(255, 50, 90);
    private static final Color OPEN = new Color(60, 255, 170);

    private final Rectangle2D.Double area;
    /** Si invita a entrar con una flecha: en la arena de Entrenamiento los enemigos salen de ella y no hace falta. */
    private final boolean entrance;
    private boolean open;
    /** Cuánto lleva la puerta de abierta (0 cerrada, OPEN_TIME del todo abierta); al cerrar, baja con la misma animación al revés. */
    private double openTime;

    Elevator(Rectangle2D.Double area) {
        this(area, true);
    }

    /** @param entrance si la flecha que invita a entrar se dibuja o no. */
    Elevator(Rectangle2D.Double area, boolean entrance) {
        this.area = area;
        this.entrance = entrance;
    }

    void open() {
        open = true;
    }

    /** Cierra la puerta: la animación sigue desde donde estaba, sin saltos. */
    void close() {
        open = false;
    }

    boolean isOpen() {
        return open;
    }

    void update(double dt) {
        if (open) {
            openTime = Math.min(OPEN_TIME, openTime + dt);
        } else if (openTime > 0) {
            openTime = Math.max(0, openTime - dt);
        }
    }

    /** ¿Está el jugador dentro (con los pies en la cabina)? */
    boolean contains(Player player) {
        return area.contains(player.centerX(), player.y + player.height - 1);
    }

    Rectangle2D.Double area() {
        return area;
    }

    /**
     * La luz del ascensor: roja y fija cerrado; verde que late abierto. Además de
     * un foco grande sobre la puerta, otro suelo adentro que sale por el hueco.
     */
    void collectLights(Lighting lighting, double clock) {
        int rgb = open ? 0x3CFFAA : 0xFF325A;
        double pulse = open ? 0.8 + 0.2 * Math.sin(clock * 6) : 1;
        double cx = area.getCenterX();
        lighting.addLight(cx, area.y - 30, 300, rgb, 0.9 * pulse);
        lighting.addLight(cx, area.getCenterY(), 200, rgb, 0.7 * pulse);
        if (open) {
            // Un haz que sale por la puerta abierta hacia el suelo de delante.
            lighting.addCone(cx, area.y + 10, 340, Math.PI / 2, Math.toRadians(50), rgb, 0.6 * pulse);
        }
    }

    /** Marco, puertas que se abren, luz roja o verde arriba y, abierto, una flecha que invita a entrar. */
    void render(Graphics2D g, double clock) {
        int x = (int) area.x;
        int y = (int) area.y;
        int w = (int) area.width;
        int h = (int) area.height;
        int frame = 14;
        // Marco blindado exterior con biseles, remaches y cabecera de señalización
        g.setColor(new Color(22, 20, 36));
        g.fillRect(x - frame - 2, y - frame - 24, w + 2 * frame + 4, h + frame + 24);
        g.setColor(FRAME);
        g.fillRect(x - frame, y - frame - 22, w + 2 * frame, h + frame + 22);
        g.setColor(FRAME_EDGE);
        g.fillRect(x - frame, y - frame - 22, w + 2 * frame, 2);
        g.fillRect(x - frame, y - frame - 22, 2, h + frame + 22);
        g.setColor(DOOR_LINE);
        g.fillRect(x + w + frame - 2, y - frame - 22, 2, h + frame + 22);
        // Pilares laterales con ranuras de guía y panel de llamada
        for (int py = y + 12; py < y + h - 8; py += 28) {
            g.setColor(DOOR_LINE);
            g.fillRect(x - frame + 4, py, 6, 12);
            g.fillRect(x + w + 4, py, 6, 12);
        }
        // Interior de la cabina con profundidad y luz de techo interior
        g.setColor(INSIDE);
        g.fillRect(x, y, w, h);
        g.setColor(new Color(24, 24, 42));
        g.fillRect(x + 12, y + 10, w - 24, h - 18);
        g.setColor(new Color(38, 42, 68));
        g.fillRect(x + 12, y + 10, w - 24, 2);
        g.fillRect(x + 16, y + h - 36, w - 32, 3); // Pasamanos interior

        // Las dos hojas de la puerta se separan desde el centro con paneles cepillados y mirilla estrecha.
        double opening = Math.min(1, openTime / OPEN_TIME);
        int leaf = (int) (w / 2.0 * (1 - opening));
        if (leaf > 0) {
            g.setColor(DOOR);
            g.fillRect(x, y, leaf, h);
            g.fillRect(x + w - leaf, y, leaf, h);
            g.setColor(new Color(82, 78, 124));
            g.fillRect(x, y, leaf, 2);
            g.fillRect(x + w - leaf, y, leaf, 2);
            if (leaf > 6) {
                g.fillRect(x + leaf - 2, y, 2, h);
                g.fillRect(x + w - leaf, y, 2, h);
            }
            g.setColor(DOOR_LINE);
            for (int line = y + 20; line < y + h; line += 28) {
                g.fillRect(x, line, leaf, 2);
                g.fillRect(x + w - leaf, line, leaf, 2);
            }
            if (leaf > 16) {
                g.setColor(new Color(26, 36, 58));
                g.fillRect(x + leaf - 12, y + 24, 6, 44);
                g.fillRect(x + w - leaf + 6, y + 24, 6, 44);
            }
        }

        // Luz de estado en la cabecera: roja fija cerrado; verde que late abierto.
        Color light = open ? OPEN : LOCKED;
        int alpha = open ? (int) (175 + 80 * Math.sin(clock * 6)) : 255;
        g.setColor(new Color(18, 16, 30));
        g.fillRect(x + w / 2 - 28, y - frame - 16, 56, 12);
        g.setColor(new Color(light.getRed(), light.getGreen(), light.getBlue(), alpha));
        g.fillRect(x + w / 2 - 24, y - frame - 13, 48, 6);
        // Piloto en la jamba derecha
        g.fillRect(x + w + 5, y + h / 2, 4, 8);
        // Umbral del suelo iluminado suavemente
        g.setColor(new Color(light.getRed(), light.getGreen(), light.getBlue(), 42));
        g.fillRect(x - frame, y - frame - 22, w + 2 * frame, h + frame + 22);
        g.setColor(new Color(light.getRed(), light.getGreen(), light.getBlue(), 120));
        g.fillRect(x, y + h - 2, w, 2);
        if (!open || !entrance) {
            return;
        }
        // Flecha hacia arriba sobre la puerta: aquí se entra pulsando arriba.
        int bob = (int) (Math.sin(clock * 5) * 6);
        int ax = x + w / 2;
        int ay = y - frame - 56 + bob;
        g.setColor(OPEN);
        for (int row = 0; row < 12; row += 2) {
            g.fillRect(ax - row, ay + row, row * 2 + 2, 2);
        }
        g.fillRect(ax - 4, ay + 12, 10, 14);
    }
}
