package lost.world;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;

import lost.level.Level;

/**
 * Cobertura baja táctica: bloque sólido bajo (típico 36–40 px de alto) detrás
 * del cual Eclipse queda cubierta al agacharse (34 px) frente a balas y conos
 * de visión, y al que puede saltar encima.
 * <p>
 * Se pinta en pixel art estricto a grano {@code 2×2} ({@link PixelDraw}) como
 * un parapeto balístico metálico con remaches, franja de peligro ámbar y borde
 * superior cian para distinguirse al instante de un sólido normal.
 */
final class Cover {

    private static final double HIT_FLASH_TIME = 0.14;

    private static final Color OUTLINE = new Color(14, 18, 28);
    private static final Color BODY = new Color(46, 56, 74);
    private static final Color BODY_SHADOW = new Color(30, 38, 52);
    private static final Color BODY_LIGHT = new Color(76, 92, 118);
    private static final Color TRIM_CYAN = new Color(88, 224, 248);
    private static final Color TRIM_CYAN_DARK = new Color(40, 128, 164);
    private static final Color STRIPE_AMBER = new Color(224, 162, 52);
    private static final Color STRIPE_DARK = new Color(26, 30, 40);
    private static final Color RIVET = new Color(118, 138, 168);
    private static final Color HIT_FLASH = new Color(220, 250, 255);

    private final Rectangle2D.Double box;
    private double hitFlash;
    private double hitY;

    Cover(Level.Cover data) {
        this.box = (Rectangle2D.Double) data.box().clone();
    }

    Rectangle2D.Double box() {
        return box;
    }

    /** Marca un impacto de bala en la cobertura para encender el borde balístico un instante. */
    void onBulletHit(double y) {
        hitFlash = HIT_FLASH_TIME;
        hitY = Math.clamp(y, box.y + 4, box.getMaxY() - 4);
    }

    void update(double dt) {
        if (hitFlash > 0) {
            hitFlash = Math.max(0, hitFlash - dt);
        }
    }

    void render(Graphics2D g, Rectangle2D.Double view) {
        if (box.getMaxX() < view.x - 16 || box.x > view.getMaxX() + 16
                || box.getMaxY() < view.y - 16 || box.y > view.getMaxY() + 16) {
            return;
        }
        int s = PixelDraw.G;
        int x = PixelDraw.snap(box.x);
        int y = PixelDraw.snap(box.y);
        int w = Math.max(s * 6, PixelDraw.snap(box.width));
        int h = Math.max(s * 6, PixelDraw.snap(box.height));

        // Contorno exterior biselado (esquinas superiores recortadas 2×2).
        g.setColor(OUTLINE);
        g.fillRect(x + s, y, w - s * 2, s);
        g.fillRect(x, y + s, w, h - s);

        // Cuerpo principal blindado.
        g.setColor(BODY);
        g.fillRect(x + s, y + s, w - s * 2, h - s * 2);

        // Base anclada más oscura (zoclo inferior de 2 celdas).
        g.setColor(BODY_SHADOW);
        g.fillRect(x + s, y + h - s * 3, w - s * 2, s * 2);
        // Sombra vertical en el costado derecho para dar volumen.
        g.fillRect(x + w - s * 3, y + s * 3, s * 2, h - s * 5);

        // Borde superior balístico cian (señal clara de cobertura utilizable).
        g.setColor(hitFlash > 0 ? HIT_FLASH : TRIM_CYAN);
        g.fillRect(x + s * 2, y + s, w - s * 4, s);
        g.setColor(TRIM_CYAN_DARK);
        g.fillRect(x + s, y + s * 2, w - s * 2, s);

        // Franja de advertencia táctica ámbar/oscuro en la parte media-alta.
        int stripeY = y + s * 4;
        if (stripeY + s * 2 < y + h - s * 3) {
            g.setColor(STRIPE_DARK);
            g.fillRect(x + s * 2, stripeY, w - s * 4, s * 2);
            g.setColor(STRIPE_AMBER);
            for (int sx = x + s * 2; sx < x + w - s * 3; sx += s * 4) {
                int sw = Math.min(s * 2, x + w - s * 2 - sx);
                g.fillRect(sx, stripeY, sw, s);
                int sx2 = sx + s;
                if (sx2 < x + w - s * 2) {
                    g.fillRect(sx2, stripeY + s, Math.min(s * 2, x + w - s * 2 - sx2), s);
                }
            }
        }

        // Placas verticales interiores y remaches.
        int plateTop = stripeY + s * 3;
        int plateBottom = y + h - s * 3;
        if (plateBottom - plateTop >= s * 2) {
            g.setColor(BODY_LIGHT);
            g.fillRect(x + s * 2, plateTop, w - s * 4, s);
            g.setColor(OUTLINE);
            for (int px = x + s * 8; px < x + w - s * 6; px += s * 8) {
                g.fillRect(px, plateTop, s, plateBottom - plateTop);
            }
        }
        g.setColor(RIVET);
        g.fillRect(x + s * 2, y + h - s * 2, s, s);
        g.fillRect(x + w - s * 3, y + h - s * 2, s, s);
        if (w >= s * 16) {
            g.fillRect(x + (w / (s * 2)) * s, y + h - s * 2, s, s);
        }

        // Destello breve en el costado al absorber una bala.
        if (hitFlash > 0) {
            int hy = PixelDraw.snap(hitY);
            g.setColor(HIT_FLASH);
            g.fillRect(x + s, Math.max(y + s, hy - s * 2), w - s * 2, s);
        }
    }
}
