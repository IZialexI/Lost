package lost.ui;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import lost.level.Level;
import lost.level.LevelParser;
import lost.world.World;

/**
 * El fondo de los menús: una pantalla jugada (la última, o la primera)
 * pintada solo con escenario y con la vista recorriéndola despacio de un
 * extremo al otro y vuelta, como el fondo del menú inicial de *Minecraft*.
 * <p>
 * El camino pasa por la salida del jugador y los puntos de reaparición de los
 * tramos, interpolando la altura entre ellos para que siempre se vea el suelo.
 * En una arena de una sola pantalla, la vista hace un vaivén de pocos píxeles.
 * Encima va un velo pre-pintado (azulado oscuro, viñeta y líneas de monitor)
 * para que el texto se lea siempre.
 * <p>
 * El mundo se crea una vez con sonido mudo y {@link #advance} no lo actualiza:
 * {@link World#renderBackdrop} pinta el escenario sin tocar la partida. El
 * fondo lo tiene {@code Game}, que lo avanza y lo dibuja en todos los menús.
 */
public final class MenuBackdrop {

    /** Velocidad del recorrido por el nivel, px/s. */
    private static final double SPEED = 45;
    /** La vista se mantiene esto por encima de los pies del punto recorrido, como la cámara del juego. */
    private static final double LIFT = 110;
    /** Amplitud del vaivén en una arena de una sola pantalla, px. */
    private static final double WOBBLE = 8;
    /** Periodo del vaivén, segundos. */
    private static final double WOBBLE_PERIOD = 9;

    private final World world;
    private final int width;
    private final int height;
    /** Puntos de vista (pies), de izquierda a derecha: la salida del jugador y los reaparecimientos. */
    private final List<Point2D.Double> path = new ArrayList<>();
    /** Longitud del camino; 0 en una arena de una sola pantalla. */
    private final double length;
    /** Recorrido del vaivén: 0 a 1 la ida, 1 a 2 la vuelta. */
    private double progress;
    /** Segundos de animación del escenario (lluvia, neones que titilan). */
    private double time;
    /** El velo azulado, la viñeta y las líneas de monitor, pintados una sola vez. */
    private final BufferedImage veil;

    public MenuBackdrop(String levelFile, int width, int height) {
        this.width = width;
        this.height = height;
        Level level = LevelParser.load(levelFile);
        world = World.story(width, height, levelFile, 0, sound -> { }); // Sonido mudo: el fondo no suena.
        if (level.start() != null) {
            add(level.start().x, level.start().y);
        }
        for (Level.Section section : level.sections()) {
            if (section.respawn() != null) {
                add(section.respawn().x, section.respawn().y);
            }
        }
        path.sort(Comparator.comparingDouble(p -> p.x));
        double total = 0;
        for (int i = 1; i < path.size(); i++) {
            total += path.get(i - 1).distance(path.get(i));
        }
        length = total;
        veil = paintVeil(width, height);
    }

    private void add(double x, double y) {
        for (Point2D.Double p : path) {
            if (Math.abs(p.x - x) < 120) {
                return; // Tramos pegados: basta con el primero.
            }
        }
        path.add(new Point2D.Double(x, y));
    }

    /** Avanza el recorrido (y la animación del escenario) un paso. No pinta nada. */
    public void advance(double dt) {
        time += dt;
        if (length <= 0 || path.size() < 2) {
            return; // Arena de una pantalla: el vaivén lo pone viewCenter().
        }
        // 0 a 2: la ida y la vuelta. En los extremos el recorrido frena y arranca
        // suave (suavizado cúbico), en el medio va a SPEED de media.
        progress += dt * SPEED / length;
        if (progress >= 2) {
            progress -= 2;
        }
    }

    /** Pinta el fondo completo: escenario de la pantalla, velo y viñeta. */
    public void render(Graphics2D g) {
        Point2D.Double center = viewCenter();
        world.renderBackdrop(g, center.x, center.y, time);
        g.drawImage(veil, 0, 0, null);
    }

    /** El centro de la vista ahora: sobre el camino, o el vaivén de la arena. */
    private Point2D.Double viewCenter() {
        if (path.isEmpty()) {
            return new Point2D.Double(world.level().width() / 2, world.level().height() / 2);
        }
        double wobbleX = WOBBLE * Math.sin(2 * Math.PI * time / WOBBLE_PERIOD);
        double wobbleY = WOBBLE / 2 * Math.cos(2 * Math.PI * time / WOBBLE_PERIOD);
        if (length <= 0 || path.size() < 2) {
            Point2D.Double home = path.get(0);
            return new Point2D.Double(home.x + wobbleX, home.y - LIFT + wobbleY);
        }
        double round = progress <= 1 ? progress : 2 - progress; // Ida y vuelta.
        double eased = round * round * (3 - 2 * round); // Frena al llegar a los extremos.
        return pointAt(eased * length);
    }

    /** El punto del camino a una distancia dada, interpolando entre los dos más cercanos. */
    private Point2D.Double pointAt(double d) {
        double left = 0;
        for (int i = 1; i < path.size(); i++) {
            Point2D.Double a = path.get(i - 1);
            Point2D.Double b = path.get(i);
            double segment = a.distance(b);
            if (d <= left + segment || i == path.size() - 1) {
                double t = segment <= 0 ? 0 : Math.clamp((d - left) / segment, 0, 1);
                return new Point2D.Double(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t);
            }
            left += segment;
        }
        return path.get(path.size() - 1);
    }

    /**
     * El velo que se pinta una vez y se reutiliza cada fotograma: oscuro
     * azulado para que el texto se lea siempre, líneas de monitor muy tenues y
     * una viñeta para enmarcar.
     */
    private static BufferedImage paintVeil(int width, int height) {
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(8, 12, 24, 150));
        g.fillRect(0, 0, width, height);
        g.setColor(new Color(0, 0, 0, 14));
        for (int y = 0; y < height; y += 3) {
            g.fillRect(0, y, width, 1);
        }
        g.setPaint(new RadialGradientPaint(new Point2D.Float(width / 2f, height / 2f),
                (float) Math.hypot(width / 2f, height / 2f), new float[] { 0f, 1f },
                new Color[] { new Color(0, 0, 10, 0), new Color(0, 0, 10, 150) }));
        g.fillRect(0, 0, width, height);
        g.dispose();
        return img;
    }
}