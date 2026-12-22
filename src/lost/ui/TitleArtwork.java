package lost.ui;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;

import javax.imageio.ImageIO;

/**
 * Ilustración de portada del menú principal en pixel art estricto a escala 2
 * (lienzos de arte de 640×360 pintados en bloques exactos de 2×2 píxeles de
 * pantalla hasta 1280×720, con {@code NEAREST_NEIGHBOR} y sin antialiasing).
 * <p>
 * Carga {@code res/portada.png} (generada por {@code .sim/ui/portada_pixel.py})
 * si existe; si faltara, pinta una composición provisional por código al mismo
 * grano 2×2 (Eclipse con dos espadas, ciudad y eclipse). La lluvia y las
 * chispas animadas van siempre alineadas a bloques de 2×2 píxeles.
 */
final class TitleArtwork {

    /** Ruta dentro de {@code res/}: imagen de 640×360 píxeles de arte opacos. */
    static final String RESOURCE_PATH = "/portada.png";

    /** Grano único del juego: cada píxel de arte ocupa 2×2 píxeles de pantalla. */
    private static final int PIXEL = 2;
    private static final int ART_W = 640;
    private static final int ART_H = 360;

    private static final int RAIN_COUNT = 54;
    private static final int EMBER_COUNT = 18;

    // Paleta opaca cerrada para lluvia, chispas y composición provisional (sin degradados ni alfa parcial).
    private static final Color SKY_0 = new Color(0x06, 0x09, 0x11);
    private static final Color SKY_1 = new Color(0x0B, 0x10, 0x1D);
    private static final Color SKY_2 = new Color(0x11, 0x19, 0x2B);
    private static final Color SKY_3 = new Color(0x1A, 0x25, 0x3C);
    private static final Color BLDG_FAR = new Color(0x14, 0x18, 0x24);
    private static final Color BLDG_MID = new Color(0x09, 0x0B, 0x12);
    private static final Color ROOF_TOP = new Color(0x27, 0x2F, 0x42);
    private static final Color ROOF_BODY = new Color(0x18, 0x1D, 0x2A);
    private static final Color RAIN_DIM = new Color(0x3C, 0x5E, 0x78);
    private static final Color RAIN_MID = new Color(0x58, 0x7F, 0x98);
    private static final Color RAIN_BRIGHT = new Color(0x9A, 0xF2, 0xFF);
    private static final Color VIOLET_DARK = new Color(0x58, 0x1F, 0x91);
    private static final Color VIOLET_MID = new Color(0xB4, 0x52, 0xF2);
    private static final Color VIOLET_LIGHT = new Color(0xED, 0xC5, 0xFF);
    private static final Color CYAN_MID = new Color(0x1D, 0x85, 0xA6);
    private static final Color CYAN_BRIGHT = new Color(0x35, 0xC8, 0xE8);
    private static final Color MAGENTA_NEON = new Color(0xC2, 0x32, 0x94);
    private static final Color AMBER_WIN = new Color(0xD6, 0x94, 0x50);
    private static final Color HAIR_WHITE = new Color(0xF2, 0xF6, 0xFF);
    private static final Color SKIN_MID = new Color(0xC9, 0x92, 0x80);
    private static final Color SUIT_DARK = new Color(0x14, 0x18, 0x24);
    private static final Color SUIT_MID = new Color(0x21, 0x27, 0x39);
    private static final Color SUIT_HI = new Color(0x49, 0x54, 0x70);

    private final int width;
    private final int height;
    /** Si se cargó {@code res/portada.png} desde recursos. */
    private final boolean customImage;
    /** Capa de arte a 640×360 pre-pintada una vez (se escala ×2 con NEAREST_NEIGHBOR). */
    private final BufferedImage artLayer;

    TitleArtwork(int width, int height) {
        this.width = width;
        this.height = height;
        BufferedImage loaded = loadCoverImage();
        this.customImage = loaded != null;
        this.artLayer = customImage ? normalizeToArtGrid(loaded) : paintProceduralArt();
    }

    /** Si la portada está usando el fichero {@code res/portada.png} en lugar de la composición provisional. */
    boolean hasCustomImage() {
        return customImage;
    }

    /** Dibuja la portada a bloques exactos 2×2 junto con lluvia y chispas en la misma rejilla. */
    void render(Graphics2D g, double time) {
        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            copy.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            copy.drawImage(artLayer, 0, 0, width, height, null);
            if (!customImage) {
                drawProvisionalEclipse(copy, time);
            }
            drawPixelRain(copy, time);
            drawPixelEmbers(copy, time);
        } finally {
            copy.dispose();
        }
    }

    private static BufferedImage loadCoverImage() {
        try (InputStream in = TitleArtwork.class.getResourceAsStream(RESOURCE_PATH)) {
            return in == null ? null : ImageIO.read(in);
        } catch (IOException e) {
            System.err.println("Portada: no se pudo leer «" + RESOURCE_PATH + "» (" + e.getMessage() + "); se usa la composición provisional.");
            return null;
        }
    }

    /** Garantiza un lienzo RGB opaco de 640×360 (sin suavizado si llegase otra medida). */
    private static BufferedImage normalizeToArtGrid(BufferedImage source) {
        if (source.getWidth() == ART_W && source.getHeight() == ART_H && source.getType() == BufferedImage.TYPE_INT_RGB) {
            return source;
        }
        BufferedImage out = new BufferedImage(ART_W, ART_H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.setColor(SKY_0);
        g.fillRect(0, 0, ART_W, ART_H);
        double scale = Math.max((double) ART_W / source.getWidth(), (double) ART_H / source.getHeight());
        int drawW = (int) Math.round(source.getWidth() * scale);
        int drawH = (int) Math.round(source.getHeight() * scale);
        int drawX = ART_W - drawW + (drawW - ART_W) / 4;
        int drawY = (ART_H - drawH) / 2;
        g.drawImage(source, drawX, drawY, drawW, drawH, null);
        g.dispose();
        return out;
    }

    /**
     * Composición provisional en pixel art estricto (640×360, sin antialiasing
     * ni degradados suaves): cielo en bandas con dithering Bayer, eclipse en
     * píxel, megatorres con ventanas nítidas y azotea en primer plano.
     */
    private static BufferedImage paintProceduralArt() {
        BufferedImage img = new BufferedImage(ART_W, ART_H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);

        // Bandas planas de cielo nocturno con transición en damero 2×2 (dithering ordenado).
        Color[] bands = { SKY_0, SKY_1, SKY_2, SKY_3 };
        int[] bandY = { 0, 96, 176, 250, ART_H };
        for (int b = 0; b < bands.length; b++) {
            g.setColor(bands[b]);
            g.fillRect(0, bandY[b], ART_W, bandY[b + 1] - bandY[b]);
            if (b > 0) {
                g.setColor(bands[b - 1]);
                int y0 = bandY[b];
                for (int dy = 0; dy < 12; dy++) {
                    for (int x = 0; x < ART_W; x++) {
                        if ((dy < 4 && ((x + dy) & 1) == 0) || (dy >= 4 && (x & 3) == (dy & 3))) {
                            g.fillRect(x, y0 + dy, 1, 1);
                        }
                    }
                }
            }
        }

        // Eclipse pixelado en el cuadrante superior derecho.
        int ex = 472;
        int ey = 102;
        int er = 52;
        drawPixelCircleRing(g, ex, ey, er + 4, er + 1, VIOLET_DARK);
        drawPixelCircleRing(g, ex, ey, er + 2, er, CYAN_BRIGHT);
        drawPixelCircle(g, ex, ey, er, SKY_0);

        // Plano lejano de rascacielos.
        paintPixelSkyline(g, 232, BLDG_FAR, CYAN_MID,
                new int[] { 12, 58, 108, 162, 224, 282, 344, 410, 478, 542, 594 },
                new int[] { 40, 46, 44, 54, 48, 56, 60, 62, 56, 48, 44 },
                new int[] { 104, 148, 120, 166, 132, 176, 152, 186, 142, 170, 126 }, 11);

        // Plano medio con ventanas y carteles de neón opacos.
        paintPixelSkyline(g, 284, BLDG_MID, VIOLET_DARK,
                new int[] { 0, 66, 136, 204, 268, 326, 390, 466, 536, 588 },
                new int[] { 56, 60, 58, 54, 52, 56, 68, 62, 48, 56 },
                new int[] { 86, 122, 98, 112, 136, 106, 132, 146, 116, 140 }, 29);

        // Azotea derecha en primer plano (bloques duros sin antialiasing).
        Polygon roof = new Polygon(new int[] { 350, ART_W, ART_W, 330 }, new int[] { 288, 272, ART_H, ART_H }, 4);
        g.setColor(ROOF_BODY);
        g.fillPolygon(roof);
        Polygon edge = new Polygon(new int[] { 350, ART_W, ART_W, 348 }, new int[] { 288, 272, 279, 295 }, 4);
        g.setColor(ROOF_TOP);
        g.fillPolygon(edge);
        g.setColor(CYAN_BRIGHT);
        drawSteppedLine(g, 350, 288, ART_W - 1, 272, 1);

        g.dispose();
        return img;
    }

    private static void paintPixelSkyline(Graphics2D g, int baseY, Color fill, Color rim,
            int[] xs, int[] ws, int[] hs, int seed) {
        for (int i = 0; i < xs.length; i++) {
            int x = xs[i];
            int w = ws[i];
            int h = hs[i];
            int top = baseY - h + 78;
            g.setColor(fill);
            g.fillRect(x, top, w, ART_H - top);
            if ((i + seed) % 3 == 0) {
                g.fillRect(x + w / 4, top - 8, w / 2, 8);
                g.fillRect(x + w / 2 - 1, top - 24, 2, 16);
                g.setColor(MAGENTA_NEON);
                g.fillRect(x + w / 2 - 1, top - 26, 2, 2);
            }
            g.setColor(rim);
            g.fillRect(x + w - 1, top, 1, Math.min(h, 110));
            g.fillRect(x, top, w, 1);
            for (int wy = top + 7; wy < ART_H - 42; wy += 7) {
                for (int wx = x + 5; wx < x + w - 6; wx += 7) {
                    int hash = (wx * 31 + wy * 17 + seed * 13) & 255;
                    if (hash < 40) {
                        g.setColor(hash < 15 ? CYAN_BRIGHT : hash < 28 ? VIOLET_MID : AMBER_WIN);
                        g.fillRect(wx, wy, 3, 2);
                    }
                }
            }
            if (i % 2 == 1 && x > 240) {
                g.setColor(i % 4 == 1 ? MAGENTA_NEON : CYAN_BRIGHT);
                g.fillRect(x + 3, top + 14, 3, 28);
            }
        }
    }

    /** Silueta provisional de Eclipse pintada en bloques exactos 2×2 (solo si falta res/portada.png). */
    private static void drawProvisionalEclipse(Graphics2D g, double time) {
        int sway = (int) Math.round(Math.sin(time * 2.6) * 4);
        int bx = 472;
        int by = 286;

        // Capa ondeando en bloques 2×2.
        fillArtPoly(g,
                new int[] { bx - 9, bx + 12, bx + 54 + sway, bx + 68 + sway, bx + 38 + sway / 2, bx - 18 },
                new int[] { by - 114, by - 112, by - 48, by - 8, by + 2, by - 18 }, SUIT_DARK);
        // Piernas y torso tácticos.
        fillArtPoly(g, new int[] { bx - 13, bx - 2, bx - 14, bx - 28 },
                new int[] { by - 62, by - 62, by, by }, SUIT_MID);
        fillArtPoly(g, new int[] { bx + 2, bx + 14, bx + 26, bx + 12 },
                new int[] { by - 62, by - 62, by - 2, by - 2 }, SUIT_MID);
        fillArtPoly(g, new int[] { bx - 15, bx + 14, bx + 10, bx - 12 },
                new int[] { by - 112, by - 110, by - 60, by - 60 }, SUIT_DARK);
        fillArtRect(g, bx - 13, by - 66, 25, 5, SUIT_HI);
        fillArtRect(g, bx - 4, by - 65, 7, 3, CYAN_BRIGHT);

        // Capucha, pelo blanco, rostro y visor violeta.
        fillArtPoly(g, new int[] { bx - 15, bx - 9, bx + 6, bx + 16, bx + 12, bx - 12 },
                new int[] { by - 126, by - 146, by - 148, by - 134, by - 116, by - 118 }, SUIT_MID);
        fillArtRect(g, bx - 12, by - 136, 15, 16, SKY_0);
        fillArtRect(g, bx - 11, by - 128, 9, 8, SKIN_MID);
        fillArtRect(g, bx - 13, by - 139, 12, 5, HAIR_WHITE);
        fillArtRect(g, bx - 12, by - 134, 4, 10, HAIR_WHITE);
        fillArtRect(g, bx - 12, by - 132, 11, 4, VIOLET_MID);
        fillArtRect(g, bx - 10, by - 131, 6, 2, VIOLET_LIGHT);

        // Dos katanas violetas en píxel exacto.
        drawArtKatana(g, bx - 22, by - 84, bx - 104, by - 122);
        drawArtKatana(g, bx + 20, by - 78, bx + 106, by - 26);
    }

    private static void drawArtKatana(Graphics2D g, int x0, int y0, int x1, int y1) {
        g.setColor(VIOLET_DARK);
        drawSteppedScreenLine(g, x0, y0 - 1, x1, y1 - 1);
        drawSteppedScreenLine(g, x0, y0 + 1, x1, y1 + 1);
        g.setColor(VIOLET_MID);
        drawSteppedScreenLine(g, x0, y0, x1, y1);
        g.setColor(VIOLET_LIGHT);
        drawSteppedScreenLine(g, (x0 + x1) / 2, (y0 + y1) / 2, x1, y1);
    }

    /**
     * Lluvia diagonal animada pintada estrictamente en bloques 2×2 alineados a
     * coordenadas pares (escalera pixel art sin antialiasing ni líneas finas).
     */
    private void drawPixelRain(Graphics2D g, double time) {
        for (int i = 0; i < RAIN_COUNT; i++) {
            double speed = 260 + (i % 5) * 48; // En píxeles de arte/s.
            int artX = (int) (((i * 107 + 23) % (ART_W + 60)) - 20);
            int artY = (int) (((i * 67 + time * speed) % (ART_H + 40)) - 20);
            int steps = 5 + (i % 4) * 2;
            Color color = i % 3 == 0 ? RAIN_BRIGHT : i % 3 == 1 ? RAIN_MID : RAIN_DIM;
            g.setColor(color);
            for (int s = 0; s < steps; s++) {
                // Pendiente 1:3 en píxeles de arte -> paso limpio de lluvia pixel art.
                int px = (artX - s / 3) * PIXEL;
                int py = (artY + s) * PIXEL;
                if (px >= 0 && px < width && py >= 0 && py < height) {
                    g.fillRect(px, py, PIXEL, PIXEL);
                }
            }
        }
    }

    /** Chispas de neón en bloques cuadrados 2×2 alineados a la rejilla de arte. */
    private void drawPixelEmbers(Graphics2D g, double time) {
        for (int i = 0; i < EMBER_COUNT; i++) {
            int artX = (int) (260 + ((i * 53 + Math.round(Math.sin(time * 0.9 + i) * 14)) % (ART_W - 270)));
            int artY = (int) (ART_H - ((i * 37 + time * (10 + (i % 4) * 4)) % (ART_H - 36)));
            boolean bright = Math.sin(time * 3.0 + i * 1.9) > 0.15;
            if (i % 2 == 0) {
                g.setColor(bright ? VIOLET_LIGHT : VIOLET_MID);
            } else {
                g.setColor(bright ? RAIN_BRIGHT : CYAN_BRIGHT);
            }
            int size = (i % 5 == 0) ? PIXEL * 2 : PIXEL;
            g.fillRect(artX * PIXEL, artY * PIXEL, size, size);
        }
    }

    private static void fillArtRect(Graphics2D g, int ax, int ay, int aw, int ah, Color color) {
        g.setColor(color);
        g.fillRect(ax * PIXEL, ay * PIXEL, aw * PIXEL, ah * PIXEL);
    }

    private static void fillArtPoly(Graphics2D g, int[] axs, int[] ays, Color color) {
        int[] xs = new int[axs.length];
        int[] ys = new int[ays.length];
        for (int i = 0; i < axs.length; i++) {
            xs[i] = axs[i] * PIXEL;
            ys[i] = ays[i] * PIXEL;
        }
        g.setColor(color);
        g.fillPolygon(xs, ys, xs.length);
    }

    /** Línea de Bresenham en píxeles de arte (1×1 en la imagen de arte). */
    private static void drawSteppedLine(Graphics2D g, int x0, int y0, int x1, int y1, int block) {
        int dx = Math.abs(x1 - x0);
        int dy = Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        int err = dx - dy;
        while (true) {
            g.fillRect(x0 * block, y0 * block, block, block);
            if (x0 == x1 && y0 == y1) {
                break;
            }
            int e2 = 2 * err;
            if (e2 > -dy) {
                err -= dy;
                x0 += sx;
            }
            if (e2 < dx) {
                err += dx;
                y0 += sy;
            }
        }
    }

    /** Línea de Bresenham en bloques exactos 2×2 sobre pantalla. */
    private static void drawSteppedScreenLine(Graphics2D g, int ax0, int ay0, int ax1, int ay1) {
        drawSteppedLine(g, ax0, ay0, ax1, ay1, PIXEL);
    }

    private static void drawPixelCircle(Graphics2D g, int cx, int cy, int r, Color color) {
        g.setColor(color);
        int r2 = r * r;
        for (int dy = -r; dy <= r; dy++) {
            int dx = (int) Math.sqrt(r2 - dy * dy);
            g.fillRect(cx - dx, cy + dy, dx * 2 + 1, 1);
        }
    }

    private static void drawPixelCircleRing(Graphics2D g, int cx, int cy, int rOut, int rIn, Color color) {
        g.setColor(color);
        int o2 = rOut * rOut;
        int i2 = rIn * rIn;
        for (int dy = -rOut; dy <= rOut; dy++) {
            for (int dx = -rOut; dx <= rOut; dx++) {
                int d2 = dx * dx + dy * dy;
                if (d2 <= o2 && d2 >= i2) {
                    g.fillRect(cx + dx, cy + dy, 1, 1);
                }
            }
        }
    }
}
