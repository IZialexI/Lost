package lost.world;

import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.util.List;
import java.util.function.Predicate;

/**
 * A qué se agarra el gancho. No hace falta puntería: se busca en una franja a
 * lo largo de la dirección de apuntado y gana lo más cercano a su línea.
 * Valen las esquinas de arriba de los sólidos agarrables y los enemigos, con
 * línea de visión. Lo que pasa al tirar es cosa de {@link Player}.
 */
final class Hook {

    /** Alcance máximo del cable. */
    static final double RANGE = 480;
    /** Media franja: en total 120 px, seis veces el grosor de una plataforma. */
    static final double HALF_BAND = 60;
    /** Lo que está más cerca que esto no merece un gancho (ni el borde que se pisa). */
    private static final double MIN_DISTANCE = 40;

    /**
     * Un agarre: la esquina ({@code x}, {@code y}) o, si {@code enemy} no es
     * {@code null}, ese enemigo (con el centro que tenía al encontrarlo).
     *
     * @param inward hacia dónde queda lo alto del sólido desde la esquina: 1 o -1.
     */
    record Target(double x, double y, int inward, Enemy enemy, Duct.Mouth mouth) {
    }

    /** A qué altura sobre el suelo de un conducto se engancha en su boca. */
    private static final double MOUTH_AIM = 18;

    private Hook() {
    }

    /** Como {@link #find(List, Predicate, List, List, double, double, double, double, double, double)} sin conductos. */
    static Target find(List<Rectangle2D.Double> solids, Predicate<Rectangle2D.Double> grabbable, List<Enemy> enemies,
            double fromX, double fromY, double dirX, double dirY, double bodyWidth, double bodyHeight) {
        return find(solids, grabbable, enemies, List.of(), fromX, fromY, dirX, dirY, bodyWidth, bodyHeight);
    }

    /**
     * @param fromX      centro de quien lo lanza.
     * @param dirX       hacia dónde apunta; no hace falta que esté normalizado.
     * @param bodyWidth  cuerpo que tiene que caber encima del borde.
     * @return el mejor agarre, o {@code null} si no hay ninguno.
     */
    static Target find(List<Rectangle2D.Double> solids, Predicate<Rectangle2D.Double> grabbable, List<Enemy> enemies,
            List<Duct> ducts, double fromX, double fromY, double dirX, double dirY, double bodyWidth, double bodyHeight) {
        double length = Math.hypot(dirX, dirY);
        double ux = dirX / length;
        double uy = dirY / length;
        Target best = null;
        double bestOff = Double.POSITIVE_INFINITY;

        for (Rectangle2D.Double solid : solids) {
            if (!grabbable.test(solid)) {
                continue;
            }
            for (int inward = 1; inward >= -1; inward -= 2) {
                double x = inward > 0 ? solid.x : solid.x + solid.width;
                double off = offLine(x - fromX, solid.y - fromY, ux, uy);
                // Sin sitio encima (la esquina contra una pared, las de las propias paredes) no es un borde.
                if (off <= HALF_BAND && off < bestOff
                        && fits(solids, x - bodyWidth / 2, solid.y - bodyHeight, bodyWidth, bodyHeight)
                        && isClear(solids, fromX, fromY, x, solid.y)) {
                    best = new Target(x, solid.y, inward, null, null);
                    bestOff = off;
                }
            }
        }
        // Las bocas de los conductos: se apunta justo delante, y al llegar entra agachada.
        for (Duct duct : ducts) {
            for (Duct.Mouth mouth : duct.mouths()) {
                double x = mouth.x() - mouth.inward() * 4;
                double y = mouth.floorY() - MOUTH_AIM;
                double off = offLine(x - fromX, y - fromY, ux, uy);
                if (off <= HALF_BAND && off < bestOff && isClear(solids, fromX, fromY, x, y)) {
                    best = new Target(x, y, mouth.inward(), null, mouth);
                    bestOff = off;
                }
            }
        }
        for (Enemy enemy : enemies) {
            double off = offLine(enemy.centerX() - fromX, enemy.centerY() - fromY, ux, uy);
            // Vale con que la franja toque el cuerpo, aunque no pase por su centro.
            double halfSide = (Math.abs(uy) * enemy.width + Math.abs(ux) * enemy.height) / 2;
            if (enemy.isAlive() && !enemy.isThrown() && off <= HALF_BAND + halfSide && off < bestOff
                    && isClear(solids, fromX, fromY, enemy.centerX(), enemy.centerY())) {
                best = new Target(enemy.centerX(), enemy.centerY(), 0, enemy, null);
                bestOff = off;
            }
        }
        return best;
    }

    /** Distancia a la línea de apuntado; infinita si queda detrás, demasiado cerca o fuera de alcance. */
    private static double offLine(double dx, double dy, double ux, double uy) {
        double along = dx * ux + dy * uy;
        if (along < MIN_DISTANCE || Math.hypot(dx, dy) > RANGE) {
            return Double.POSITIVE_INFINITY;
        }
        return Math.abs(dx * uy - dy * ux);
    }

    private static boolean fits(List<Rectangle2D.Double> solids, double x, double y, double width, double height) {
        for (Rectangle2D.Double solid : solids) {
            if (solid.intersects(x, y, width, height)) {
                return false;
            }
        }
        return true;
    }

    /** ¿No atraviesa el cable ningún sólido? Se encogen 1 px para que tocar la propia esquina no cuente. */
    private static boolean isClear(List<Rectangle2D.Double> solids, double x1, double y1, double x2, double y2) {
        Line2D.Double cable = new Line2D.Double(x1, y1, x2, y2);
        for (Rectangle2D.Double solid : solids) {
            if (cable.intersects(solid.x + 1, solid.y + 1, solid.width - 2, solid.height - 2)) {
                return false;
            }
        }
        return true;
    }
}
