package lost.world;

import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

import lost.sprite.SegmentTrack.Segment;

/**
 * Geometría de combate por segmentos con grosor (cápsulas) y barrido entre
 * fotogramas: descarte rápido por caja envolvente (AABB) seguido de distancia
 * exacta entre segmentos, devolviendo punto de contacto y dirección del golpe.
 */
final class HitGeometry {

    /**
     * Resultado de un impacto: punto de contacto en coordenadas de mundo y
     * dirección unitaria del golpe (para chispas, sangre y retroceso).
     */
    record Contact(double x, double y, double dirX, double dirY) {
    }

    /**
     * Recorrido de un arma durante un paso de simulación: una cadena de estados
     * (normalmente 1 en el primer fotograma activo, o 2: paso anterior y actual;
     * más si un golpe rápido saltó fotogramas intermedios). Cada estado tiene
     * uno o varios segmentos (p. ej., dos espadas).
     */
    static final class Sweep {

        static final Sweep EMPTY = new Sweep(List.of());

        private final List<List<Segment>> chain;
        private final double minX;
        private final double minY;
        private final double maxX;
        private final double maxY;
        private final boolean empty;

        Sweep(List<List<Segment>> chain) {
            this.chain = chain;
            double x0 = Double.POSITIVE_INFINITY;
            double y0 = Double.POSITIVE_INFINITY;
            double x1 = Double.NEGATIVE_INFINITY;
            double y1 = Double.NEGATIVE_INFINITY;
            boolean any = false;
            for (List<Segment> frame : chain) {
                for (Segment s : frame) {
                    x0 = Math.min(x0, s.minX());
                    y0 = Math.min(y0, s.minY());
                    x1 = Math.max(x1, s.maxX());
                    y1 = Math.max(y1, s.maxY());
                    any = true;
                }
            }
            this.empty = !any;
            this.minX = x0;
            this.minY = y0;
            this.maxX = x1;
            this.maxY = y1;
        }

        boolean isEmpty() {
            return empty;
        }

        /** Estados sucesivos que cubre este barrido (de más antiguo a actual). */
        List<List<Segment>> chain() {
            return chain;
        }

        /** Segmentos del instante actual (último eslabón de la cadena). */
        List<Segment> current() {
            return chain.isEmpty() ? List.of() : chain.get(chain.size() - 1);
        }

        /** Caja envolvente del barrido completo, o {@code null} si está vacío. */
        Rectangle2D.Double bounds() {
            return empty ? null : new Rectangle2D.Double(minX, minY, maxX - minX, maxY - minY);
        }

        boolean overlapsBox(double bx0, double by0, double bx1, double by1) {
            return !empty && maxX >= bx0 && minX <= bx1 && maxY >= by0 && minY <= by1;
        }
    }

    /** Límite de subpasos de interpolación por transición de segmento para acotar el coste. */
    private static final int MAX_SWEEP_STEPS = 16;

    private HitGeometry() {
    }

    /**
     * Comprueba si el barrido de un arma toca alguna cápsula del cuerpo objetivo.
     * Descarta primero por cajas envolventes y luego barre entre estados sucesivos.
     */
    static Contact sweepHitsBody(Sweep weapon, List<Segment> body, double fallbackDirX, double fallbackDirY) {
        if (weapon.isEmpty() || body.isEmpty()) {
            return null;
        }
        double bx0 = Double.POSITIVE_INFINITY;
        double by0 = Double.POSITIVE_INFINITY;
        double bx1 = Double.NEGATIVE_INFINITY;
        double by1 = Double.NEGATIVE_INFINITY;
        for (Segment s : body) {
            bx0 = Math.min(bx0, s.minX());
            by0 = Math.min(by0, s.minY());
            bx1 = Math.max(bx1, s.maxX());
            by1 = Math.max(by1, s.maxY());
        }
        if (!weapon.overlapsBox(bx0, by0, bx1, by1)) {
            return null;
        }

        List<List<Segment>> chain = weapon.chain();
        if (chain.size() == 1) {
            return listHitsBody(chain.get(0), body, fallbackDirX, fallbackDirY);
        }
        for (int link = 0; link < chain.size() - 1; link++) {
            List<Segment> prev = chain.get(link);
            List<Segment> next = chain.get(link + 1);
            int paired = Math.min(prev.size(), next.size());
            for (int i = 0; i < paired; i++) {
                Contact hit = sweptPairHitsList(prev.get(i), next.get(i), body, fallbackDirX, fallbackDirY);
                if (hit != null) {
                    return hit;
                }
            }
            for (int i = paired; i < prev.size(); i++) {
                Contact hit = segmentHitsList(prev.get(i), body, fallbackDirX, fallbackDirY);
                if (hit != null) {
                    return hit;
                }
            }
            for (int i = paired; i < next.size(); i++) {
                Contact hit = segmentHitsList(next.get(i), body, fallbackDirX, fallbackDirY);
                if (hit != null) {
                    return hit;
                }
            }
        }
        return null;
    }

    /** Holgura extra (px de pantalla) al enfrentar dos hojas finas en un parry; el daño al cuerpo usa el grosor exacto. */
    private static final double PARRY_CLASH_MARGIN = 4.0;

    /** Comprueba si el barrido de un arma choca con el barrido de otra arma (parry). */
    static Contact sweepHitsSweep(Sweep a, Sweep b, double fallbackDirX, double fallbackDirY) {
        if (a.isEmpty() || b.isEmpty()) {
            return null;
        }
        if (!a.overlapsBox(b.minX - PARRY_CLASH_MARGIN, b.minY - PARRY_CLASH_MARGIN,
                b.maxX + PARRY_CLASH_MARGIN, b.maxY + PARRY_CLASH_MARGIN)) {
            return null;
        }
        // Recoge las muestras del arma B (con interpolación y margen de choque de hojas) y barre A contra ellas.
        List<Segment> bSamples = sampleSweep(b, PARRY_CLASH_MARGIN);
        return sweepHitsBody(a, bSamples, fallbackDirX, fallbackDirY);
    }

    /** Comprueba si el barrido de un arma toca un segmento (p. ej., el recorrido de una bala). */
    static Contact sweepHitsSegment(Sweep weapon, Segment target, double fallbackDirX, double fallbackDirY) {
        if (weapon.isEmpty() || !weapon.overlapsBox(target.minX(), target.minY(), target.maxX(), target.maxY())) {
            return null;
        }
        return sweepHitsBody(weapon, List.of(target), fallbackDirX, fallbackDirY);
    }

    /**
     * Comprueba si un segmento (p. ej., una bala barrida desde el paso anterior)
     * toca alguna cápsula del cuerpo, devolviendo el primer impacto a lo largo
     * del segmento con la dirección de movimiento.
     */
    static Contact segmentHitsBody(Segment projectile, List<Segment> body, double dirX, double dirY) {
        if (body.isEmpty()) {
            return null;
        }
        double px0 = projectile.minX();
        double py0 = projectile.minY();
        double px1 = projectile.maxX();
        double py1 = projectile.maxY();
        double bestT = Double.POSITIVE_INFINITY;
        Contact best = null;
        double[] out = new double[3];
        for (Segment part : body) {
            if (px1 < part.minX() || px0 > part.maxX() || py1 < part.minY() || py0 > part.maxY()) {
                continue;
            }
            if (capsulesIntersect(projectile, part, out) && out[2] < bestT) {
                bestT = out[2];
                best = normalizedContact(out[0], out[1], dirX, dirY);
            }
        }
        return best;
    }

    /**
     * Convierte una caja en una cápsula vertical equivalente: respaldo cuando
     * un personaje no tiene ninguna pista {@code .cuerpo}.
     */
    static List<Segment> boxAsSegments(Rectangle2D.Double box) {
        double radius = Math.min(box.width, box.height) / 2.0;
        double cx = box.getCenterX();
        double cy = box.getCenterY();
        if (box.height >= box.width) {
            double half = box.height / 2.0 - radius;
            return List.of(new Segment(cx, cy - half, cx, cy + half, radius));
        }
        double half = box.width / 2.0 - radius;
        return List.of(new Segment(cx - half, cy, cx + half, cy, radius));
    }

    private static List<Segment> sampleSweep(Sweep sweep, double extraRadius) {
        List<List<Segment>> chain = sweep.chain();
        if (chain.size() == 1) {
            if (extraRadius == 0) {
                return chain.get(0);
            }
            List<Segment> padded = new ArrayList<>(chain.get(0).size());
            for (Segment s : chain.get(0)) {
                padded.add(pad(s, extraRadius));
            }
            return padded;
        }
        List<Segment> samples = new ArrayList<>();
        for (int link = 0; link < chain.size() - 1; link++) {
            List<Segment> prev = chain.get(link);
            List<Segment> next = chain.get(link + 1);
            int paired = Math.min(prev.size(), next.size());
            for (int i = 0; i < paired; i++) {
                Segment a = prev.get(i);
                Segment b = next.get(i);
                int steps = sweepSteps(a, b);
                for (int s = 0; s <= steps; s++) {
                    samples.add(pad(lerp(a, b, s / (double) steps), extraRadius));
                }
            }
            for (int i = paired; i < prev.size(); i++) {
                samples.add(pad(prev.get(i), extraRadius));
            }
            for (int i = paired; i < next.size(); i++) {
                samples.add(pad(next.get(i), extraRadius));
            }
        }
        return samples;
    }

    private static Segment pad(Segment s, double extraRadius) {
        return extraRadius == 0 ? s : new Segment(s.x0(), s.y0(), s.x1(), s.y1(), s.radius() + extraRadius);
    }

    private static Contact listHitsBody(List<Segment> segments, List<Segment> body, double fallbackDirX, double fallbackDirY) {
        for (Segment seg : segments) {
            Contact hit = segmentHitsList(seg, body, fallbackDirX, fallbackDirY);
            if (hit != null) {
                return hit;
            }
        }
        return null;
    }

    private static Contact sweptPairHitsList(Segment a, Segment b, List<Segment> body, double fallbackDirX, double fallbackDirY) {
        int steps = sweepSteps(a, b);
        double[] out = new double[3];
        for (int s = 0; s <= steps; s++) {
            double t = s / (double) steps;
            Segment sample = lerp(a, b, t);
            double sx0 = sample.minX();
            double sy0 = sample.minY();
            double sx1 = sample.maxX();
            double sy1 = sample.maxY();
            for (Segment part : body) {
                if (sx1 < part.minX() || sx0 > part.maxX() || sy1 < part.minY() || sy0 > part.maxY()) {
                    continue;
                }
                if (capsulesIntersect(sample, part, out)) {
                    // Dirección del barrido en el punto concreto de la hoja donde tocó (u = out[2]).
                    double u = out[2];
                    double moveX = (b.x0() - a.x0()) * (1 - u) + (b.x1() - a.x1()) * u;
                    double moveY = (b.y0() - a.y0()) * (1 - u) + (b.y1() - a.y1()) * u;
                    if (Math.hypot(moveX, moveY) > 1e-3) {
                        return normalizedContact(out[0], out[1], moveX, moveY);
                    }
                    return normalizedContact(out[0], out[1], fallbackDirX, fallbackDirY);
                }
            }
        }
        return null;
    }

    private static Contact segmentHitsList(Segment seg, List<Segment> body, double fallbackDirX, double fallbackDirY) {
        double sx0 = seg.minX();
        double sy0 = seg.minY();
        double sx1 = seg.maxX();
        double sy1 = seg.maxY();
        double[] out = new double[3];
        for (Segment part : body) {
            if (sx1 < part.minX() || sx0 > part.maxX() || sy1 < part.minY() || sy0 > part.maxY()) {
                continue;
            }
            if (capsulesIntersect(seg, part, out)) {
                return normalizedContact(out[0], out[1], fallbackDirX, fallbackDirY);
            }
        }
        return null;
    }

    private static int sweepSteps(Segment a, Segment b) {
        double d0 = Math.hypot(b.x0() - a.x0(), b.y0() - a.y0());
        double d1 = Math.hypot(b.x1() - a.x1(), b.y1() - a.y1());
        double travel = Math.max(d0, d1);
        if (travel <= 1e-3) {
            return 1;
        }
        double stepSize = Math.max(Math.min(a.radius(), b.radius()), 4.0);
        return Math.clamp((int) Math.ceil(travel / stepSize), 1, MAX_SWEEP_STEPS);
    }

    private static Segment lerp(Segment a, Segment b, double t) {
        if (t <= 0) {
            return a;
        }
        if (t >= 1) {
            return b;
        }
        return new Segment(a.x0() + (b.x0() - a.x0()) * t, a.y0() + (b.y0() - a.y0()) * t,
                a.x1() + (b.x1() - a.x1()) * t, a.y1() + (b.y1() - a.y1()) * t,
                a.radius() + (b.radius() - a.radius()) * t);
    }

    private static Contact normalizedContact(double x, double y, double dx, double dy) {
        double len = Math.hypot(dx, dy);
        return len > 1e-6 ? new Contact(x, y, dx / len, dy / len) : new Contact(x, y, 1, 0);
    }

    /**
     * Distancia mínima entre dos cápsulas. Si se tocan, escribe en {@code out}
     * el punto de contacto ({@code out[0]}, {@code out[1]}) y el parámetro
     * {@code s} en [0, 1] a lo largo de {@code a} ({@code out[2]}).
     */
    private static boolean capsulesIntersect(Segment a, Segment b, double[] out) {
        double d1x = a.x1() - a.x0();
        double d1y = a.y1() - a.y0();
        double d2x = b.x1() - b.x0();
        double d2y = b.y1() - b.y0();
        double rx = a.x0() - b.x0();
        double ry = a.y0() - b.y0();

        double aa = d1x * d1x + d1y * d1y;
        double ee = d2x * d2x + d2y * d2y;
        double ff = d2x * rx + d2y * ry;

        double s;
        double t;
        final double eps = 1e-9;

        if (aa <= eps && ee <= eps) {
            s = 0;
            t = 0;
        } else if (aa <= eps) {
            s = 0;
            t = Math.clamp(ff / ee, 0, 1);
        } else {
            double c = d1x * rx + d1y * ry;
            if (ee <= eps) {
                t = 0;
                s = Math.clamp(-c / aa, 0, 1);
            } else {
                double bb = d1x * d2x + d1y * d2y;
                double denom = aa * ee - bb * bb;
                s = denom != 0 ? Math.clamp((bb * ff - c * ee) / denom, 0, 1) : 0;
                t = (bb * s + ff) / ee;
                if (t < 0) {
                    t = 0;
                    s = Math.clamp(-c / aa, 0, 1);
                } else if (t > 1) {
                    t = 1;
                    s = Math.clamp((bb - c) / aa, 0, 1);
                }
            }
        }

        double ax = a.x0() + d1x * s;
        double ay = a.y0() + d1y * s;
        double bx = b.x0() + d2x * t;
        double by = b.y0() + d2y * t;
        double dx = bx - ax;
        double dy = by - ay;
        double sumR = a.radius() + b.radius();
        if (dx * dx + dy * dy > sumR * sumR) {
            return false;
        }
        double weight = sumR > 0 ? a.radius() / sumR : 0.5;
        out[0] = ax + dx * weight;
        out[1] = ay + dy * weight;
        out[2] = s;
        return true;
    }
}
