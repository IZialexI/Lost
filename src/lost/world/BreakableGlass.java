package lost.world;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;

import lost.audio.Sound;
import lost.level.Level;

/**
 * Panel de cristal rompible: bloquea el paso y las balas mientras está entero,
 * pero deja pasar la vista (los enemigos ven a través). Se rompe de un tajo,
 * dash, onda expansiva, golpe enemigo, enemigo lanzado o bala, emitiendo ruido
 * de distracción y esquirlas en pixel art {@code 2×2}.
 * <p>
 * Al reiniciar nivel o punto de control se vuelve a crear desde {@link Level},
 * por lo que reaparece entero automáticamente.
 */
final class BreakableGlass {

    /** Radio del ruido de distracción que provoca al hacerse añicos. */
    static final double SHATTER_NOISE = 380;

    private static final Color FRAME_DARK = new Color(24, 32, 44);
    private static final Color FRAME_LIGHT = new Color(84, 102, 128);
    private static final Color GLASS_FILL = new Color(72, 188, 226, 115);
    private static final Color GLASS_EDGE = new Color(148, 234, 255);
    private static final Color GLASS_SHEEN = new Color(224, 250, 255);
    private static final Color GLASS_DARK_EDGE = new Color(36, 112, 146);

    private final Rectangle2D.Double box;
    private final boolean horizontal;
    private boolean broken;

    BreakableGlass(Level.Glass data) {
        this.box = (Rectangle2D.Double) data.box().clone();
        this.horizontal = box.width > box.height;
    }

    Rectangle2D.Double box() {
        return box;
    }

    boolean isBroken() {
        return broken;
    }

    /**
     * Rompe el cristal una sola vez: libera el sólido del mundo, avisa con ruido,
     * lanza esquirlas pixel art 2×2 y dispara sensación táctil ligera.
     *
     * @param dirX dirección del impacto (para proyectar las esquirlas).
     */
    boolean shatter(World world, LevelInteractive interactive, double dirX, double dirY, int playerIndex) {
        if (broken) {
            return false;
        }
        broken = true;
        world.removeSolid(box);
        double cx = box.getCenterX();
        double cy = box.getCenterY();
        world.sounds().play(Sound.PARRY);
        world.screenShake().shake(2.5, 0.12);
        world.feedback().onGlassBreak(cx, cy, dirX, dirY, playerIndex);
        interactive.spawnGlassShards(box, dirX, dirY);
        world.noise(cx, cy, SHATTER_NOISE, NoiseKind.DISTRACTION);
        return true;
    }

    void render(Graphics2D g, Rectangle2D.Double view) {
        if (box.getMaxX() < view.x - 16 || box.x > view.getMaxX() + 16
                || box.getMaxY() < view.y - 16 || box.y > view.getMaxY() + 16) {
            return;
        }
        int s = PixelDraw.G;
        int x = PixelDraw.snap(box.x);
        int y = PixelDraw.snap(box.y);
        int w = Math.max(s * 4, PixelDraw.snap(box.width));
        int h = Math.max(s * 4, PixelDraw.snap(box.height));

        if (broken) {
            renderBroken(g, x, y, w, h, s);
            return;
        }

        // Vidrio translúcido con bordes nítidos de 1 celda de arte (2×2).
        g.setColor(GLASS_FILL);
        g.fillRect(x + s, y + s, w - s * 2, h - s * 2);

        g.setColor(GLASS_DARK_EDGE);
        g.fillRect(x, y, w, s);
        g.fillRect(x, y + h - s, w, s);
        g.fillRect(x, y, s, h);
        g.fillRect(x + w - s, y, s, h);

        g.setColor(GLASS_EDGE);
        g.fillRect(x + s, y + s, s, h - s * 2);
        if (w >= s * 6) {
            g.fillRect(x + w - s * 2, y + s, s, h - s * 2);
        }

        // Brillos diagonales escalonados en rejilla 2×2 (lectura inmediata de cristal).
        g.setColor(GLASS_SHEEN);
        int span = horizontal ? w : h;
        int cross = horizontal ? h : w;
        for (int offset = s * 4; offset < span - s * 6; offset += s * 12) {
            int steps = Math.min(4, Math.max(2, (cross - s * 2) / s));
            for (int k = 0; k < steps; k++) {
                int px = horizontal ? x + offset + k * s : x + s + (k % Math.max(1, (w - s * 2) / s)) * s;
                int py = horizontal ? y + s + k * s : y + offset + k * s;
                if (px >= x + s && px + s <= x + w - s && py >= y + s && py + s <= y + h - s) {
                    g.fillRect(px, py, s, s);
                }
            }
        }

        renderMounts(g, x, y, w, h, s);
    }

    /** Marco metálico en los extremos con restos dentados 2×2 tras romperse. */
    private void renderBroken(Graphics2D g, int x, int y, int w, int h, int s) {
        renderMounts(g, x, y, w, h, s);
        g.setColor(GLASS_EDGE);
        if (horizontal) {
            g.fillRect(x + s * 3, y + s, s * 2, s);
            g.fillRect(x + s * 3, y + h - s * 2, s, s);
            g.fillRect(x + w - s * 5, y + s, s, s);
            g.fillRect(x + w - s * 5, y + h - s * 2, s * 2, s);
        } else {
            g.fillRect(x + s, y + s * 3, s, s * 2);
            g.fillRect(x + w - s * 2, y + s * 3, s, s);
            g.fillRect(x + s, y + h - s * 5, s, s);
            g.fillRect(x + w - s * 2, y + h - s * 5, s, s * 2);
        }
    }

    /** Anclajes metálicos arriba/abajo (vertical) o izquierda/derecha (horizontal). */
    private void renderMounts(Graphics2D g, int x, int y, int w, int h, int s) {
        if (horizontal) {
            g.setColor(FRAME_DARK);
            g.fillRect(x - s, y - s, s * 4, h + s * 2);
            g.fillRect(x + w - s * 3, y - s, s * 4, h + s * 2);
            g.setColor(FRAME_LIGHT);
            g.fillRect(x, y, s * 2, h);
            g.fillRect(x + w - s * 2, y, s * 2, h);
        } else {
            g.setColor(FRAME_DARK);
            g.fillRect(x - s, y - s, w + s * 2, s * 4);
            g.fillRect(x - s, y + h - s * 3, w + s * 2, s * 4);
            g.setColor(FRAME_LIGHT);
            g.fillRect(x, y, w, s * 2);
            g.fillRect(x, y + h - s * 2, w, s * 2);
        }
    }
}
