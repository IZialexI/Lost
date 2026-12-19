package lost.world;

import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Por dónde pueden ir los enemigos: un grafo simple sobre los sólidos del nivel.
 * <p>
 * Los <b>nodos</b> son las caras de arriba de los sólidos con sitio encima para
 * estar de pie ({@link Surface}): el suelo, cada plataforma, lo alto de una
 * pared. Las caras que se tocan a la misma altura son una sola, y lo que hay
 * apoyado encima (una pared sobre el suelo) la corta. Las <b>aristas</b>
 * ({@link Link}) son las formas de pasar de una a otra: dejarse caer por un
 * borde, saltar un hueco, subir un borde agarrándose o, si sabe, escalar una
 * pared. Cuáles hay depende de lo que sabe hacer cada enemigo
 * ({@link Mobility}), así que se calculan una vez por cada tipo y se guardan.
 * <p>
 * El grafo se hace una vez por nivel (los sólidos no cambian en partida); la
 * ruta la pide cada enemigo de vez en cuando, no en cada fotograma.
 */
final class NavGraph {

    /** Hueco libre que hace falta encima de una cara para contarla como suelo. */
    private static final double HEADROOM = 60;
    /** Las caras más estrechas no sirven para estar de pie. */
    private static final double MIN_WIDTH = 24;
    /** Separación del borde para colocarse bajo él o para dejarse caer. */
    private static final double EDGE_STEP = 4;
    /** Altura extra por encima de lo más alto del salto, para el arco. */
    static final double JUMP_ARC = 40;
    /**
     * Al saltar un hueco hacia arriba se sube algo menos que agarrándose al
     * borde parado. Con 0,95 el ninja y el ligero llegan a la plataforma alta
     * de la arena de Supervivencia (160 px más arriba y a 130 de las bajas).
     */
    private static final double JUMP_RISE_FRACTION = 0.95;
    /** Una cara de este alto o más hacia abajo es una pared que se puede escalar. */
    private static final double WALL_FACE = World.WALL_MIN_HEIGHT;

    /** Una cara de arriba de un sólido donde se puede estar de pie: de {@code left} a {@code right}, a la altura {@code y}. */
    record Surface(int id, double left, double right, double y) {
        boolean spans(double x, double margin) {
            return x >= left - margin && x <= right + margin;
        }
    }

    enum Move { DROP, JUMP, CLIMB, WALL_CLIMB }

    /**
     * Una forma de pasar de {@code from} a {@code to}. {@code startX} es dónde
     * hay que tener el centro de los pies para empezar, {@code endX} dónde se
     * acaba y {@code side} hacia dónde se va (1 o -1).
     */
    record Link(Surface from, Surface to, Move move, double startX, double endX, int side) {
    }

    /**
     * Lo que sabe hacer un enemigo para moverse: hasta qué altura sube un borde,
     * qué hueco salta, si escala paredes, y el tamaño de su cuerpo.
     */
    record Mobility(double climbHeight, double jumpGap, boolean wallClimb, double width, double height) {
    }

    private final List<Rectangle2D.Double> solids;
    private final List<Surface> surfaces = new ArrayList<>();
    private final Map<Mobility, List<List<Link>>> links = new HashMap<>();

    /** Sólidos que estorban pero no sirven de suelo (los conductos): no salen caras de ellos. */
    private final Set<Rectangle2D.Double> noFooting;

    NavGraph(List<Rectangle2D.Double> solids) {
        this(solids, Set.of());
    }

    NavGraph(List<Rectangle2D.Double> solids, Set<Rectangle2D.Double> noFooting) {
        this.solids = List.copyOf(solids);
        this.noFooting = noFooting;
        buildSurfaces();
    }

    List<Surface> surfaces() {
        return surfaces;
    }

    /** Las aristas que salen de cada cara para alguien con esa movilidad. */
    List<Link> linksFrom(Surface from, Mobility mobility) {
        return links.computeIfAbsent(mobility, this::buildLinks).get(from.id());
    }

    /**
     * La cara sobre la que está (o sobre la que caerá) un cuerpo con los pies
     * en ({@code centerX}, {@code feetY}): la más alta de las que tiene debajo.
     */
    Surface under(double centerX, double feetY, double halfWidth) {
        Surface best = null;
        for (Surface s : surfaces) {
            if (s.y() >= feetY - 4 && s.spans(centerX, halfWidth) && (best == null || s.y() < best.y())) {
                best = s;
            }
        }
        return best;
    }

    /**
     * La primera arista de la ruta más corta de {@code from} a {@code to}. Si no
     * se puede llegar, la de la ruta hacia la cara alcanzable más cercana al
     * objetivo: así el enemigo se acerca todo lo que puede en vez de quedarse
     * quieto. {@code null} si ya está en la mejor cara.
     */
    Link firstLink(Surface from, double fromX, Surface to, double toX, Mobility mobility) {
        List<List<Link>> out = links.computeIfAbsent(mobility, this::buildLinks);
        int n = surfaces.size();
        double[] cost = new double[n];
        double[] entryX = new double[n];
        Link[] via = new Link[n];
        boolean[] done = new boolean[n];
        Arrays.fill(cost, Double.POSITIVE_INFINITY);
        cost[from.id()] = 0;
        entryX[from.id()] = fromX;
        // Dijkstra sencillo: hay pocas caras (decenas), no hace falta cola de prioridad.
        for (int round = 0; round < n; round++) {
            int u = -1;
            for (int i = 0; i < n; i++) {
                if (!done[i] && cost[i] < Double.POSITIVE_INFINITY && (u < 0 || cost[i] < cost[u])) {
                    u = i;
                }
            }
            if (u < 0) {
                break;
            }
            done[u] = true;
            for (Link link : out.get(u)) {
                double c = cost[u] + Math.abs(entryX[u] - link.startX()) + moveCost(link);
                int v = link.to().id();
                if (c < cost[v]) {
                    cost[v] = c;
                    entryX[v] = link.endX();
                    via[v] = link;
                }
            }
        }
        int goal = to.id();
        if (cost[goal] == Double.POSITIVE_INFINITY) {
            // No se llega: a la cara alcanzable que quede más cerca del objetivo.
            double best = Double.POSITIVE_INFINITY;
            for (int i = 0; i < n; i++) {
                if (cost[i] < Double.POSITIVE_INFINITY) {
                    double d = distance(surfaces.get(i), toX, to.y());
                    if (d < best - 1) {
                        best = d;
                        goal = i;
                    }
                }
            }
        }
        if (goal == from.id() || via[goal] == null) {
            return null;
        }
        Link step = via[goal];
        while (step.from().id() != from.id()) {
            step = via[step.from().id()];
        }
        return step;
    }

    /** Lo que cuesta un movimiento, además de andar hasta él: subir cuesta más que bajar. */
    private static double moveCost(Link link) {
        double rise = link.from().y() - link.to().y();
        return switch (link.move()) {
            case DROP -> 40 + Math.abs(rise) * 0.3;
            case JUMP -> 60 + Math.abs(link.endX() - link.startX()) + Math.max(rise, 0);
            case CLIMB -> 80 + rise * 1.5;
            case WALL_CLIMB -> 80 + rise * 2;
        };
    }

    private static double distance(Surface s, double x, double y) {
        double dx = x < s.left() ? s.left() - x : x > s.right() ? x - s.right() : 0;
        return dx + Math.abs(s.y() - y);
    }

    // --- Construcción ------------------------------------------------------

    /** Las caras de arriba, recortadas por lo que tienen encima y unidas si se tocan a la misma altura. */
    private void buildSurfaces() {
        List<double[]> pieces = new ArrayList<>(); // left, right, y
        for (Rectangle2D.Double solid : solids) {
            if (noFooting.contains(solid)) {
                continue;
            }
            List<double[]> free = new ArrayList<>();
            free.add(new double[] { solid.x, solid.getMaxX() });
            for (Rectangle2D.Double other : solids) {
                // Lo que ocupa la franja justo encima de esta cara la tapa.
                if (other != solid && other.y < solid.y && other.getMaxY() > solid.y - HEADROOM) {
                    free = cut(free, other.x, other.getMaxX());
                }
            }
            for (double[] f : free) {
                pieces.add(new double[] { f[0], f[1], solid.y });
            }
        }
        pieces.sort((a, b) -> a[2] != b[2] ? Double.compare(a[2], b[2]) : Double.compare(a[0], b[0]));
        List<double[]> merged = new ArrayList<>();
        for (double[] p : pieces) {
            double[] last = merged.isEmpty() ? null : merged.get(merged.size() - 1);
            if (last != null && last[2] == p[2] && p[0] <= last[1] + 1) {
                last[1] = Math.max(last[1], p[1]);
            } else {
                merged.add(p.clone());
            }
        }
        for (double[] m : merged) {
            if (m[1] - m[0] >= MIN_WIDTH) {
                surfaces.add(new Surface(surfaces.size(), m[0], m[1], m[2]));
            }
        }
    }

    /** Quita el tramo [a, b] de los tramos libres. */
    private static List<double[]> cut(List<double[]> free, double a, double b) {
        List<double[]> out = new ArrayList<>();
        for (double[] f : free) {
            if (b <= f[0] || a >= f[1]) {
                out.add(f);
                continue;
            }
            if (a > f[0]) {
                out.add(new double[] { f[0], a });
            }
            if (b < f[1]) {
                out.add(new double[] { b, f[1] });
            }
        }
        return out;
    }

    private List<List<Link>> buildLinks(Mobility m) {
        List<List<Link>> out = new ArrayList<>();
        for (Surface a : surfaces) {
            List<Link> from = new ArrayList<>();
            for (Surface b : surfaces) {
                if (a != b) {
                    addLinks(a, b, m, from);
                }
            }
            out.add(from);
        }
        return out;
    }

    private void addLinks(Surface a, Surface b, Mobility m, List<Link> out) {
        double half = m.width() / 2;
        for (int side = -1; side <= 1; side += 2) {
            if (b.y() < a.y()) {
                // Subir: la esquina de B por este lado, con A debajo de ella.
                double corner = side < 0 ? b.left() : b.right();
                double stand = corner + side * (half + EDGE_STEP);
                double end = corner - side * (half + 2);
                double rise = a.y() - b.y();
                if (a.spans(stand, 1)) {
                    boolean wall = m.wallClimb() && isWallFace(corner, side, b.y(), a.y());
                    if ((rise <= m.climbHeight() || wall) && free(stand, b.y() - m.height() - 4, a.y() - 1, half)
                            && free(end, b.y() - m.height(), b.y() - 1, half)) {
                        out.add(new Link(a, b, rise <= m.climbHeight() ? Move.CLIMB : Move.WALL_CLIMB, stand, end, -side));
                    }
                }
            } else if (b.y() > a.y()) {
                // Bajar: dejarse caer por el borde de A si B está justo debajo.
                double edge = side < 0 ? a.left() : a.right();
                double drop = edge + side * (half + EDGE_STEP);
                if (b.spans(drop, 0) && under(drop, a.y() + 1, 0) == b && free(drop, a.y() - m.height(), b.y() - 1, half)) {
                    out.add(new Link(a, b, Move.DROP, edge - side * (half - 2), drop + side * half, side));
                }
            }
            addJump(a, b, side, m, out);
        }
    }

    /** Saltar un hueco hacia el lado {@code side}: de la punta de A a la de B, que está más allá. */
    private void addJump(Surface a, Surface b, int side, Mobility m, List<Link> out) {
        double from = side > 0 ? a.right() : a.left();
        double to = side > 0 ? b.left() : b.right();
        double gap = (to - from) * side;
        double rise = a.y() - b.y();
        if (gap <= 0 || gap > m.jumpGap() || rise > m.climbHeight() * JUMP_RISE_FRACTION) {
            return;
        }
        double half = m.width() / 2;
        double startX = from - side * half;
        double endX = to + side * (half + 2);
        // El cuerpo tiene que caber a lo largo de todo el arco.
        for (int i = 1; i < 10; i++) {
            double t = i / 10.0;
            double x = startX + (endX - startX) * t;
            double feet = jumpFeetY(t, a.y(), b.y());
            if (!free(x, feet - m.height() + 2, feet - 2, half - 2)) {
                return;
            }
        }
        out.add(new Link(a, b, Move.JUMP, startX, endX, side));
    }

    /** Altura de los pies a lo largo de un salto (de 0 a 1): un arco por encima de lo más alto de los dos lados. */
    static double jumpFeetY(double t, double fromY, double toY) {
        double top = Math.min(fromY, toY) - JUMP_ARC;
        // Parábola que pasa por los dos extremos y toca la altura más alta en medio.
        double lift = (fromY + toY) / 2 - top;
        return fromY + (toY - fromY) * t - 4 * lift * t * (1 - t);
    }

    /**
     * ¿Hay una pared (un sólido alto) cuya cara llega desde la esquina hasta
     * abajo, por el lado por el que se sube?
     */
    private boolean isWallFace(double corner, int side, double top, double bottom) {
        for (Rectangle2D.Double s : solids) {
            double face = side < 0 ? s.x : s.getMaxX();
            if (Math.abs(face - corner) < 1 && s.height >= WALL_FACE && s.y <= top + 1 && s.getMaxY() >= bottom - 8) {
                return true;
            }
        }
        return false;
    }

    /** ¿Cabe un cuerpo de medio ancho {@code half}, centrado en {@code x}, entre esas dos alturas? */
    private boolean free(double x, double top, double bottom, double half) {
        if (bottom <= top) {
            return true;
        }
        Rectangle2D.Double box = new Rectangle2D.Double(x - half, top, half * 2, bottom - top);
        for (Rectangle2D.Double s : solids) {
            if (s.intersects(box)) {
                return false;
            }
        }
        return true;
    }
}
