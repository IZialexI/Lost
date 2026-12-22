package lost.world;

import java.awt.Graphics2D;

import lost.sprite.Sprite;

/**
 * Primitivas de dibujo en pixel art estricto alineadas al grano único del juego
 * ({@link Sprite#SCALE}, 2×2 píxeles de pantalla por píxel de arte).
 * <p>
 * Solo usa {@code fillRect} en múltiplos enteros del grano: sin {@code BasicStroke},
 * sin líneas diagonales suavizadas, sin óvalos vectoriales y sin reservar objetos
 * por fotograma.
 */
final class PixelDraw {

    /** Tamaño en píxeles de pantalla de un píxel de arte (2×2). */
    static final int G = Sprite.SCALE;

    private PixelDraw() {
    }

    /** Coordenada de celda en la rejilla de arte (admite valores negativos sin sesgo hacia 0). */
    static int cell(double worldCoord) {
        return Math.floorDiv((int) Math.floor(worldCoord), G);
    }

    /** Ajusta una coordenada de pantalla/mundo al múltiplo inferior de {@link #G}. */
    static int snap(double worldCoord) {
        return cell(worldCoord) * G;
    }

    /** Pinta un bloque cuadrado de {@code sizeCells × sizeCells} píxeles de arte centrado en la celda ({@code gx}, {@code gy}). */
    static void block(Graphics2D g, int gx, int gy, int sizeCells) {
        int half = sizeCells / 2;
        int px = sizeCells * G;
        g.fillRect((gx - half) * G, (gy - half) * G, px, px);
    }

    /**
     * Pinta una cruz/rombo pixel art nítida centrada en la celda ({@code gx}, {@code gy}).
     * Con {@code radiusCells == 1} dibuja un «+» de 3×3 píxeles de arte; con {@code 2}, un rombo de 5×5.
     */
    static void cross(Graphics2D g, int gx, int gy, int radiusCells) {
        if (radiusCells <= 0) {
            g.fillRect(gx * G, gy * G, G, G);
            return;
        }
        int span = (radiusCells * 2 + 1) * G;
        g.fillRect((gx - radiusCells) * G, gy * G, span, G);
        g.fillRect(gx * G, (gy - radiusCells) * G, G, span);
        if (radiusCells >= 2) {
            int inner = (radiusCells * 2 - 1) * G;
            g.fillRect((gx - radiusCells + 1) * G, (gy - radiusCells + 1) * G, inner, inner);
        }
    }

    /**
     * Segmento discreto estilo Bresenham en celdas de {@link #G}×{@link #G}.
     * Cada celda del trazo se pinta con un bloque cuadrado de {@code thicknessCells} píxeles de arte.
     */
    static void line(Graphics2D g, double x0, double y0, double x1, double y1, int thicknessCells) {
        lineCells(g, cell(x0), cell(y0), cell(x1), cell(y1), thicknessCells);
    }

    /** Bresenham entero en coordenadas de celda, agrupando tramos horizontales o verticales cuando es posible. */
    static void lineCells(Graphics2D g, int x0, int y0, int x1, int y1, int thicknessCells) {
        int half = thicknessCells / 2;
        int px = thicknessCells * G;
        if (y0 == y1) {
            int minX = Math.min(x0, x1);
            int len = Math.abs(x1 - x0) + thicknessCells;
            g.fillRect((minX - half) * G, (y0 - half) * G, len * G, px);
            return;
        }
        if (x0 == x1) {
            int minY = Math.min(y0, y1);
            int len = Math.abs(y1 - y0) + thicknessCells;
            g.fillRect((x0 - half) * G, (minY - half) * G, px, len * G);
            return;
        }
        int dx = Math.abs(x1 - x0);
        int dy = Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        int err = dx - dy;
        int x = x0;
        int y = y0;
        while (true) {
            g.fillRect((x - half) * G, (y - half) * G, px, px);
            if (x == x1 && y == y1) {
                break;
            }
            int e2 = err * 2;
            if (e2 > -dy) {
                err -= dy;
                x += sx;
            }
            if (e2 < dx) {
                err += dx;
                y += sy;
            }
        }
    }
}
