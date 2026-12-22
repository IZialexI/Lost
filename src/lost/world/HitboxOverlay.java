package lost.world;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.util.List;

import lost.sprite.SegmentTrack.Segment;

/**
 * Vista de depuración (tecla {@code F3}): pinta sobre los sprites las cápsulas
 * de cuerpo ({@code .cuerpo}), los segmentos de arma ({@code .arma}) con su
 * barrido entre fotogramas y el trazo de colisión de las balas.
 */
final class HitboxOverlay {

    private static final Color BODY_FILL = new Color(50, 235, 165, 95);
    private static final Color BODY_AXIS = new Color(110, 255, 200, 220);
    private static final Color SWEEP_FILL = new Color(255, 165, 45, 90);
    private static final Color WEAPON_FILL = new Color(255, 55, 85, 145);
    private static final Color WEAPON_AXIS = new Color(255, 240, 130, 245);
    private static final Color BULLET_COLOR = new Color(255, 220, 60, 220);

    private static final BasicStroke AXIS_STROKE = new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND);

    private HitboxOverlay() {
    }

    /** Pinta cuerpos, armas barridas y balas en coordenadas de mundo. */
    static void render(Graphics2D g, List<Player> players, List<Enemy> enemies, List<Bullet> bullets) {
        Graphics2D copy = (Graphics2D) g.create();
        for (Enemy enemy : enemies) {
            if (!enemy.isAlive()) {
                continue;
            }
            drawBody(copy, enemy.bodySegments());
            drawSweep(copy, enemy.weaponSweep());
        }
        for (Player player : players) {
            if (!player.isAlive() || player.isHidden()) {
                continue;
            }
            drawBody(copy, player.bodySegments());
            drawSweep(copy, player.weaponSweep());
        }
        for (Bullet bullet : bullets) {
            if (bullet.isAlive()) {
                drawCapsule(copy, bullet.bodySegment(), BULLET_COLOR, WEAPON_AXIS);
            }
        }
        copy.dispose();
    }

    /** Dibuja las cápsulas del cuerpo de un personaje. */
    static void drawBody(Graphics2D g, List<Segment> body) {
        for (Segment s : body) {
            drawCapsule(g, s, BODY_FILL, BODY_AXIS);
        }
    }

    /** Dibuja el área barrida entre estados consecutivos y los segmentos activos actuales. */
    static void drawSweep(Graphics2D g, HitGeometry.Sweep sweep) {
        if (sweep.isEmpty()) {
            return;
        }
        List<List<Segment>> chain = sweep.chain();
        for (int link = 0; link < chain.size() - 1; link++) {
            List<Segment> prev = chain.get(link);
            List<Segment> next = chain.get(link + 1);
            int paired = Math.min(prev.size(), next.size());
            for (int i = 0; i < paired; i++) {
                drawSweptQuad(g, prev.get(i), next.get(i));
            }
        }
        for (Segment s : sweep.current()) {
            drawCapsule(g, s, WEAPON_FILL, WEAPON_AXIS);
        }
    }

    private static void drawSweptQuad(Graphics2D g, Segment a, Segment b) {
        Path2D.Double quad = new Path2D.Double();
        quad.moveTo(a.x0(), a.y0());
        quad.lineTo(a.x1(), a.y1());
        quad.lineTo(b.x1(), b.y1());
        quad.lineTo(b.x0(), b.y0());
        quad.closePath();
        g.setColor(SWEEP_FILL);
        g.fill(quad);
        drawCapsule(g, a, SWEEP_FILL, null);
    }

    private static void drawCapsule(Graphics2D g, Segment s, Color fill, Color axis) {
        float width = (float) Math.max(2.0, s.radius() * 2.0);
        Line2D.Double line = new Line2D.Double(s.x0(), s.y0(), s.x1(), s.y1());
        g.setColor(fill);
        g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(line);
        if (axis != null) {
            g.setColor(axis);
            g.setStroke(AXIS_STROKE);
            g.draw(line);
        }
    }
}
