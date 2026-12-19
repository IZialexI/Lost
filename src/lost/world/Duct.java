package lost.world;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

import lost.level.Level;
import lost.level.LevelParser;

/**
 * Un conducto de ventilación: sus sólidos (chapa de arriba, suelo, tapas y rejillas), por dónde se entra y se sale y
 * cómo se ve. Solo cabe Eclipse agachada; los enemigos no lo usan.
 * <p>
 * Desde fuera se ve la chapa opaca; con alguien dentro, la cara de delante se vuelve translúcida. El dibujo es
 * {@code res/escenarios/conducto_*.png} y {@code rejilla*.png}, de {@code .sim/escenarios/make.py}.
 */
final class Duct {

    /** Lo translúcida que queda la cara de delante con alguien dentro, y lo que tarda en cambiar. */
    private static final double OPEN_ALPHA = 0.22;
    private static final double FADE_TIME = 0.2;
    /** La luz que dejan pasar las rejillas hacia abajo. */
    private static final double SHAFT_LENGTH = 90;
    /** Los tirantes de los que cuelga cuando no va pegado a lo de arriba. */
    private static final Color ROD = new Color(70, 80, 112);
    private static final Color SHAFT = new Color(150, 220, 255, 46);
    private static final Color SHAFT_END = new Color(150, 220, 255, 0);

    /** Una rejilla: cerrada sostiene a quien esté encima; abierta es un hueco con la tapa colgando. */
    static final class Grate {
        private final double x;
        private final Rectangle2D.Double box;
        private boolean open;

        private Grate(Level.Grate data) {
            x = data.x();
            box = new Rectangle2D.Double(x - LevelParser.GRATE_WIDTH / 2, data.y(), LevelParser.GRATE_WIDTH,
                    LevelParser.DUCT_PLATE);
        }

        double x() {
            return x;
        }

        /** Cara de arriba: el suelo del conducto. */
        double y() {
            return box.y;
        }

        Rectangle2D.Double box() {
            return box;
        }

        boolean isOpen() {
            return open;
        }

        /** La abren del todo: quien la llama quita su sólido del mundo. */
        void open() {
            open = true;
        }
    }

    /** Una boca abierta: su x y hacia dónde queda el interior (1 o -1). */
    record Mouth(double x, int inward, double floorY) {
    }

    private final Level.Duct data;
    private final List<Rectangle2D.Double> plates = new ArrayList<>();
    private final List<Grate> grates = new ArrayList<>();
    private final List<Mouth> mouths = new ArrayList<>();
    /** La y de lo que tiene encima, para los tirantes; si va pegado, la suya. */
    private double ceiling;
    /** Cuánto se ve la cara de delante: 1 opaca. */
    private double alpha = 1;

    Duct(Level.Duct data) {
        this.data = data;
        Rectangle2D.Double b = data.box();
        double t = LevelParser.DUCT_PLATE;
        plates.add(new Rectangle2D.Double(b.x, b.y, b.width, t));
        double from = b.x;
        for (Level.Grate grate : data.grates().stream().sorted((a, c) -> Double.compare(a.x(), c.x())).toList()) {
            Grate made = new Grate(grate);
            grates.add(made);
            plates.add(new Rectangle2D.Double(from, floorY(), made.box.x - from, t));
            from = made.box.getMaxX();
        }
        plates.add(new Rectangle2D.Double(from, floorY(), b.getMaxX() - from, t));
        if (data.closedLeft()) {
            plates.add(new Rectangle2D.Double(b.x, b.y + t, t, b.height - 2 * t));
        } else {
            mouths.add(new Mouth(b.x, 1, floorY()));
        }
        if (data.closedRight()) {
            plates.add(new Rectangle2D.Double(b.getMaxX() - t, b.y + t, t, b.height - 2 * t));
        } else {
            mouths.add(new Mouth(b.getMaxX(), -1, floorY()));
        }
    }

    /** Busca de qué cuelga: lo más bajo que tenga encima, a todo su ancho. */
    void hangFrom(List<Rectangle2D.Double> solids) {
        Rectangle2D.Double b = data.box();
        ceiling = 0;
        for (Rectangle2D.Double solid : solids) {
            if (solid.getMaxY() <= b.y && solid.x < b.getMaxX() && solid.getMaxX() > b.x) {
                ceiling = Math.max(ceiling, solid.getMaxY());
            }
        }
    }

    /** Todo lo sólido del conducto, rejillas cerradas incluidas (las mismas cajas que {@link Grate#box()}). */
    List<Rectangle2D.Double> solids() {
        List<Rectangle2D.Double> all = new ArrayList<>(plates);
        for (Grate grate : grates) {
            if (!grate.open) {
                all.add(grate.box);
            }
        }
        return all;
    }

    Rectangle2D.Double box() {
        return data.box();
    }

    /** El suelo del interior. */
    double floorY() {
        return data.box().getMaxY() - LevelParser.DUCT_PLATE;
    }

    List<Grate> grates() {
        return grates;
    }

    List<Mouth> mouths() {
        return mouths;
    }

    /** ¿Está ese punto en el hueco de dentro? */
    boolean contains(double x, double y) {
        Rectangle2D.Double b = data.box();
        return x >= b.x && x <= b.getMaxX() && y >= b.y + LevelParser.DUCT_PLATE && y <= floorY();
    }

    /** Por dónde se puede salir de él, como puntos a la altura del suelo del conducto: las bocas y las rejillas. */
    List<Point2D.Double> exits() {
        List<Point2D.Double> exits = new ArrayList<>();
        for (Mouth mouth : mouths) {
            // Un poco por fuera de la boca: ahí es donde cae al salir.
            exits.add(new Point2D.Double(mouth.x() - mouth.inward() * 24, floorY()));
        }
        for (Grate grate : grates) {
            exits.add(new Point2D.Double(grate.x, floorY()));
        }
        return exits;
    }

    /** Funde la cara de delante según haya alguien dentro. */
    void update(double dt, boolean occupied) {
        double goal = occupied ? OPEN_ALPHA : 1;
        double step = (1 - OPEN_ALPHA) * dt / FADE_TIME;
        alpha = alpha < goal ? Math.min(goal, alpha + step) : Math.max(goal, alpha - step);
    }

    /** El fondo del tubo y la luz que cae por las rejillas: detrás de los personajes. */
    void renderBack(Graphics2D g) {
        Rectangle2D.Double b = data.box();
        g.setColor(ROD);
        for (double at : new double[] { b.x + 16, b.getCenterX(), b.getMaxX() - 20 }) {
            g.fillRect((int) at, (int) ceiling, 4, (int) (b.y - ceiling));
        }
        tile(g, Scenery.image("conducto_dentro"), (int) b.x, (int) b.y, (int) b.width, (int) b.height);
        for (Grate grate : grates) {
            double top = b.getMaxY();
            Graphics2D shaft = (Graphics2D) g.create();
            shaft.setPaint(new GradientPaint(0, (float) top, SHAFT, 0, (float) (top + SHAFT_LENGTH), SHAFT_END));
            double left = grate.box.x + 6;
            double right = grate.box.getMaxX() - 6;
            shaft.fillPolygon(new int[] { (int) left, (int) right, (int) right + 14, (int) left - 14 },
                    new int[] { (int) top, (int) top, (int) (top + SHAFT_LENGTH), (int) (top + SHAFT_LENGTH) }, 4);
            shaft.dispose();
        }
    }

    /** La chapa de delante, con sus bocas y rejillas: encima de los personajes. */
    void renderFront(Graphics2D g) {
        Rectangle2D.Double b = data.box();
        Graphics2D front = (Graphics2D) g.create();
        front.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) alpha));
        tile(front, Scenery.image("conducto_frente"), (int) b.x, (int) b.y, (int) b.width, (int) b.height);
        front.dispose();

        // La chapa que sostiene se ve siempre: así se sabe dónde está el suelo aunque la cara sea translúcida.
        BufferedImage strip = Scenery.image("conducto_chapa");
        for (Rectangle2D.Double plate : plates) {
            if (plate.height == LevelParser.DUCT_PLATE) {
                tile(g, strip, (int) plate.x, (int) plate.y, (int) plate.width, (int) plate.height);
            }
        }
        for (Grate grate : grates) {
            BufferedImage image = Scenery.image(grate.open ? "rejilla_abierta" : "rejilla");
            g.drawImage(image, (int) grate.box.x, (int) grate.box.y, null);
        }
        BufferedImage frame = Scenery.image("conducto_boca");
        BufferedImage cap = Scenery.image("conducto_tapa");
        g.drawImage(data.closedLeft() ? cap : frame, (int) b.x, (int) b.y, null);
        BufferedImage right = data.closedRight() ? cap : frame;
        g.drawImage(right, (int) b.getMaxX(), (int) b.y, -right.getWidth(), right.getHeight(), null);
    }

    /** Repite el dibujo a lo ancho desde la izquierda, recortado al hueco. */
    private static void tile(Graphics2D g, BufferedImage image, int x, int y, int width, int height) {
        Graphics2D clip = (Graphics2D) g.create();
        clip.clipRect(x, y, width, height);
        for (int at = x; at < x + width; at += image.getWidth()) {
            clip.drawImage(image, at, y, null);
        }
        clip.dispose();
    }
}
