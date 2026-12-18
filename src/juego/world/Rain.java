package juego.world;

import java.awt.Color;
import java.awt.Graphics2D;
import java.util.List;

import juego.level.Level;

/**
 * La lluvia de los tramos a la intemperie ({@code lluvia} en el nivel),
 * inclinada por el viento. Es solo dibujo: cada gota es una cuenta a partir
 * del reloj y de su número, así que no hay nada que guardar ni que mover.
 * <p>
 * Dos capas, como el resto del escenario: las gotas lejanas, más tenues y
 * lentas, acompañan a la cámara menos que las cercanas.
 */
final class Rain {

    /** Gotas por capa en toda la pantalla. */
    private static final int DROPS = 110;
    /** Por capa: velocidad de caída (px/s), largo del trazo, parallax y color. */
    private static final double[] FALL = { 900, 1350 };
    private static final int[] LENGTH = { 12, 24 };
    private static final double[] PARALLAX = { 0.6, 1 };
    private static final Color[] COLORS = { new Color(150, 170, 220, 60), new Color(185, 200, 240, 95) };
    /** Lo que el viento la echa a un lado por cada píxel que cae. */
    private static final double WIND = -0.28;
    /** Alto de cada escalón del trazo. */
    private static final int SEGMENT = 6;

    private final List<Level.Rain> zones;
    private final int viewWidth;
    private final int viewHeight;

    Rain(List<Level.Rain> zones, int viewWidth, int viewHeight) {
        this.zones = zones;
        this.viewWidth = viewWidth;
        this.viewHeight = viewHeight;
    }

    /** Pinta la lluvia de los tramos que se ven, en coordenadas de pantalla. */
    void render(Graphics2D g, int camX, int camY, double clock) {
        for (Level.Rain zone : zones) {
            int left = (int) Math.max(0, zone.fromX() - camX);
            int right = (int) Math.min(viewWidth, zone.toX() - camX);
            if (right > left) {
                Graphics2D clip = (Graphics2D) g.create();
                clip.clipRect(left, 0, right - left, viewHeight);
                renderDrops(clip, camX, camY, clock);
                clip.dispose();
            }
        }
    }

    /** Las gotas de toda la pantalla, sin mirar tramos (para un plano de cinemática). */
    void renderDrops(Graphics2D g, int camX, int camY, double clock) {
        for (int layer = 0; layer < FALL.length; layer++) {
            g.setColor(COLORS[layer]);
            int length = LENGTH[layer];
            int spanX = viewWidth + 2 * length;
            int spanY = viewHeight + 2 * length;
            for (int i = 0; i < DROPS; i++) {
                // Números primos: repartidas sin que se note el patrón.
                double fallen = i * 7919 % spanY + FALL[layer] * (1 + i % 5 * 0.05) * clock;
                double x = i * 5171 % spanX + fallen * WIND - camX * PARALLAX[layer];
                double y = fallen - camY * PARALLAX[layer];
                int sx = (int) (x - Math.floor(x / spanX) * spanX) - length;
                int sy = (int) (y - Math.floor(y / spanY) * spanY) - length;
                // En escalones de pixel art; además, rellenar rectángulos cuesta mucho menos que trazar líneas.
                for (int k = 0; k < length; k += SEGMENT) {
                    g.fillRect((int) (sx + k * WIND) & ~1, (sy & ~1) + k, 2, SEGMENT);
                }
            }
        }
    }
}
