package lost.ui;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.Polygon;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;

import javax.imageio.ImageIO;

/**
 * Ilustración de portada del menú principal.
 * <p>
 * Si existe {@code res/portada.png} en el classpath, se carga una vez y se
 * encuadra con un velo lateral suave para mantener legible el menú. Mientras
 * no exista, se compone por código una escena cyberpunk equivalente: silueta
 * de Eclipse con sus dos espadas en una azotea, horizonte de megatorres,
 * eclipse en el cielo y lluvia animada.
 */
final class TitleArtwork {

    /** Ruta dentro de {@code res/}: basta con copiar {@code portada.png} ahí para activarla. */
    static final String RESOURCE_PATH = "/portada.png";

    private static final int RAIN_COUNT = 68;
    private static final int EMBER_COUNT = 22;

    private final int width;
    private final int height;
    /** Si se cargó la ilustración externa {@code res/portada.png}. */
    private final boolean customImage;
    /** Capa estática pre-pintada una vez (imagen externa o horizonte cyberpunk), para no costar ms por fotograma. */
    private final BufferedImage staticLayer;

    TitleArtwork(int width, int height) {
        this.width = width;
        this.height = height;
        BufferedImage loaded = loadCoverImage();
        this.customImage = loaded != null;
        this.staticLayer = customImage ? composeImageLayer(loaded, width, height) : paintProceduralBackdrop(width, height);
    }

    /** Si la portada está usando el fichero {@code res/portada.png} en lugar de la composición por código. */
    boolean hasCustomImage() {
        return customImage;
    }

    /** Dibuja la portada completa: fondo estático, silueta animada (si es provisional), lluvia y atmósfera. */
    void render(Graphics2D g, double time) {
        g.drawImage(staticLayer, 0, 0, null);
        Graphics2D copy = (Graphics2D) g.create();
        try {
            copy.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            if (!customImage) {
                drawEclipsePulse(copy, time);
                drawProvisionalEclipse(copy, time);
            }
            drawRain(copy, time);
            drawEmbers(copy, time);
            drawScanlinesAndScrim(copy);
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

    /** Encuadra la ilustración externa cubriendo el lienzo sin deformarla y oscurece suavemente el carril izquierdo. */
    private static BufferedImage composeImageLayer(BufferedImage source, int width, int height) {
        BufferedImage out = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setColor(MenuPainter.BACKGROUND);
        g.fillRect(0, 0, width, height);

        double scale = Math.max((double) width / source.getWidth(), (double) height / source.getHeight());
        int drawW = (int) Math.round(source.getWidth() * scale);
        int drawH = (int) Math.round(source.getHeight() * scale);
        // Se ancla ligeramente hacia la derecha para que el personaje quede libre del menú izquierdo.
        int drawX = width - drawW + (drawW - width) / 4;
        int drawY = (height - drawH) / 2;
        g.drawImage(source, drawX, drawY, drawW, drawH, null);
        g.dispose();
        return out;
    }

    /**
     * Composición provisional por código: noche cyberpunk con cielo índigo,
     * eclipse solar, tres planos de rascacielos con neones y una azotea en
     * primer plano a la derecha donde se alza Eclipse.
     */
    private static BufferedImage paintProceduralBackdrop(int width, int height) {
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // Cielo nocturno con bruma violeta-cian hacia el horizonte.
        g.setPaint(new LinearGradientPaint(0, 0, 0, height,
                new float[] { 0f, 0.45f, 0.78f, 1f },
                new Color[] {
                    new Color(0x05, 0x07, 0x10),
                    new Color(0x0B, 0x0E, 0x20),
                    new Color(0x16, 0x12, 0x2E),
                    new Color(0x08, 0x0A, 0x14)
                }));
        g.fillRect(0, 0, width, height);

        // Resplandor atmosférico de la ciudad abajo a la derecha.
        g.setPaint(new RadialGradientPaint(new Point2D.Float(width * 0.76f, height * 0.52f), 540f,
                new float[] { 0f, 0.55f, 1f },
                new Color[] {
                    new Color(0x6C, 0x2B, 0xD9, 95),
                    new Color(0x20, 0x70, 0x9C, 42),
                    new Color(0x05, 0x07, 0x10, 0)
                }));
        g.fillRect(0, 0, width, height);

        // Haces diagonales de focos de la ciudad (detrás del eclipse y de los edificios medios).
        paintSearchlight(g, 560, height, 690, 90, 52, new Color(0x40, 0xF0, 0xFF, 18));
        paintSearchlight(g, 1140, height, 1020, 60, 58, new Color(0xA8, 0x55, 0xFF, 20));

        // Disco estático del eclipse en el cuadrante superior derecho.
        int ex = (int) (width * 0.74);
        int ey = (int) (height * 0.28);
        int er = 104;
        g.setPaint(new RadialGradientPaint(new Point2D.Float(ex, ey), er * 2.4f,
                new float[] { 0f, 0.36f, 0.55f, 1f },
                new Color[] {
                    new Color(0x40, 0xF0, 0xFF, 110),
                    new Color(0x9E, 0x40, 0xFF, 90),
                    new Color(0x40, 0xF0, 0xFF, 28),
                    new Color(0x05, 0x07, 0x10, 0)
                }));
        g.fillOval(ex - er * 3, ey - er * 3, er * 6, er * 6);
        g.setColor(new Color(0x04, 0x05, 0x0B));
        g.fillOval(ex - er, ey - er, er * 2, er * 2);
        g.setColor(new Color(0x40, 0xF0, 0xFF, 210));
        g.setStroke(new BasicStroke(2.5f));
        g.drawOval(ex - er, ey - er, er * 2, er * 2);
        g.setStroke(new BasicStroke());

        // Plano lejano de megatorres.
        paintSkylineLayer(g, width, height, 430, new Color(0x0D, 0x11, 0x22), new Color(0x40, 0xF0, 0xFF, 45),
                new int[] { 20, 110, 210, 320, 440, 560, 680, 810, 950, 1080, 1190 },
                new int[] { 78, 92, 86, 105, 96, 110, 118, 125, 112, 95, 86 },
                new int[] { 210, 290, 240, 330, 260, 350, 310, 370, 280, 340, 250 }, 11);

        // Bruma intermedia para separar planos.
        g.setPaint(new GradientPaint(0, 340, new Color(0x14, 0x10, 0x28, 0), 0, 600, new Color(0x14, 0x16, 0x2E, 145)));
        g.fillRect(0, 340, width, 260);

        // Plano medio de edificios con ventanas de neón y carteles verticales.
        paintSkylineLayer(g, width, height, 520, new Color(0x0A, 0x0D, 0x1A), new Color(0xA8, 0x55, 0xFF, 70),
                new int[] { 0, 130, 270, 405, 530, 650, 775, 930, 1070, 1175 },
                new int[] { 112, 120, 115, 108, 105, 112, 136, 122, 96, 115 },
                new int[] { 170, 240, 195, 220, 270, 210, 260, 290, 230, 280 }, 29);

        // Azotea en primer plano a la derecha, sobre la que se recorta Eclipse.
        paintRooftop(g, width, height);

        g.dispose();
        return img;
    }

    private static void paintSkylineLayer(Graphics2D g, int width, int height, int baseY, Color fill, Color rim,
            int[] xs, int[] ws, int[] hs, int seed) {
        for (int i = 0; i < xs.length; i++) {
            int x = xs[i];
            int w = ws[i];
            int h = hs[i];
            int top = baseY - h + (height - 560);
            g.setColor(fill);
            g.fillRect(x, top, w, height - top);

            // Remate superior de antena o cornisa.
            if ((i + seed) % 3 == 0) {
                g.fillRect(x + w / 4, top - 16, w / 2, 16);
                g.fillRect(x + w / 2 - 2, top - 52, 3, 36);
                g.setColor(new Color(0xFF, 0x38, 0x70, 190));
                g.fillOval(x + w / 2 - 3, top - 56, 6, 6);
            }
            // Borde luminoso sutil del lado del eclipse.
            g.setColor(rim);
            g.fillRect(x + w - 2, top, 2, Math.min(h, 220));
            g.fillRect(x, top, w, 2);

            // Rejilla de ventanas encendidas determinista.
            for (int wy = top + 14; wy < height - 90; wy += 14) {
                for (int wx = x + 10; wx < x + w - 12; wx += 14) {
                    int hash = (wx * 31 + wy * 17 + seed * 13) & 255;
                    if (hash < 42) {
                        Color win = hash < 16 ? new Color(0x40, 0xF0, 0xFF, 115)
                                : hash < 30 ? new Color(0xA8, 0x55, 0xFF, 110)
                                : new Color(0xFF, 0xB8, 0x50, 95);
                        g.setColor(win);
                        g.fillRect(wx, wy, 7, 4);
                    }
                }
            }
            // Cartel vertical holográfico en edificios alternos.
            if (i % 2 == 1 && x > 480) {
                Color sign = i % 4 == 1 ? new Color(0xFF, 0x40, 0xC0, 130) : new Color(0x40, 0xF0, 0xFF, 130);
                g.setColor(sign);
                g.fillRect(x + 6, top + 28, 5, 58);
                g.setColor(new Color(sign.getRed(), sign.getGreen(), sign.getBlue(), 45));
                g.fillRect(x + 2, top + 24, 13, 66);
            }
        }
    }

    private static void paintSearchlight(Graphics2D g, int x0, int y0, int x1, int y1, int spread, Color color) {
        Polygon beam = new Polygon(
                new int[] { x0 - 8, x0 + 8, x1 + spread, x1 - spread },
                new int[] { y0, y0, y1, y1 }, 4);
        g.setColor(color);
        g.fillPolygon(beam);
    }

    private static void paintRooftop(Graphics2D g, int width, int height) {
        // Cornisa inclinada en perspectiva hacia el ángulo inferior derecho.
        Polygon roof = new Polygon(
                new int[] { 700, width, width, 660 },
                new int[] { 575, 545, height, height }, 4);
        g.setPaint(new GradientPaint(700, 550, new Color(0x10, 0x13, 0x22), width, height, new Color(0x06, 0x08, 0x10)));
        g.fillPolygon(roof);

        // Canto metálico iluminado por la ciudad.
        g.setColor(new Color(0x40, 0xF0, 0xFF, 140));
        g.setStroke(new BasicStroke(2.5f));
        g.drawLine(700, 575, width, 545);
        g.setColor(new Color(0xA8, 0x55, 0xFF, 60));
        g.setStroke(new BasicStroke(6f));
        g.drawLine(700, 578, width, 548);
        g.setStroke(new BasicStroke());

        // Reflejos húmedos en la superficie de la azotea.
        g.setColor(new Color(0xA8, 0x55, 0xFF, 40));
        g.fillRoundRect(820, 595, 190, 12, 8, 8);
        g.setColor(new Color(0x40, 0xF0, 0xFF, 36));
        g.fillRoundRect(930, 622, 220, 10, 8, 8);

        // Barandilla técnica a la derecha.
        g.setColor(new Color(0x18, 0x1E, 0x30));
        g.setStroke(new BasicStroke(3f));
        g.drawLine(1080, 555, 1080, 488);
        g.drawLine(1175, 550, 1175, 482);
        g.drawLine(1260, 546, 1260, 478);
        g.drawLine(1080, 488, width, 478);
        g.drawLine(1080, 518, width, 508);
        g.setStroke(new BasicStroke());
    }

    /** Pulso suave de la corona del eclipse en el cielo. */
    private void drawEclipsePulse(Graphics2D g, double time) {
        int ex = (int) (width * 0.74);
        int ey = (int) (height * 0.28);
        int er = 104;
        float pulse = (float) (0.5 + 0.5 * Math.sin(time * 1.4));
        g.setColor(new Color(0x40, 0xF0, 0xFF, (int) (26 + 24 * pulse)));
        g.setStroke(new BasicStroke(7f + 3f * pulse));
        g.drawOval(ex - er - 3, ey - er - 3, (er + 3) * 2, (er + 3) * 2);
        g.setColor(new Color(0xA8, 0x55, 0xFF, (int) (40 + 35 * pulse)));
        g.setStroke(new BasicStroke(2.5f));
        g.drawOval(ex - er - 11, ey - er - 11, (er + 11) * 2, (er + 11) * 2);
        g.setStroke(new BasicStroke());
    }

    /**
     * Silueta estilizada de Eclipse en la azotea derecha: capucha, capa con
     * viento, pelo blanco, visor violeta y sus dos espadas con filo luminoso
     * (en guardia y de revés), coherente con la lámina del personaje.
     */
    private void drawProvisionalEclipse(Graphics2D g, double time) {
        double breathe = Math.sin(time * 2.1) * 2.5;
        double wind = Math.sin(time * 2.8) * 14 + Math.sin(time * 5.3) * 5;
        int feetX = 945;
        int feetY = 576;
        int hipY = (int) (feetY - 125 + breathe * 0.5);
        int shoulderY = (int) (feetY - 224 + breathe);
        int headY = (int) (feetY - 266 + breathe);

        // Capa trasera ondeando hacia la derecha con el viento de la azotea.
        Polygon backCape = new Polygon(
                new int[] {
                    feetX - 18, feetX + 26,
                    (int) (feetX + 118 + wind), (int) (feetX + 148 + wind * 1.3),
                    (int) (feetX + 86 + wind * 0.8), (int) (feetX + 38 + wind * 0.4),
                    feetX - 42
                },
                new int[] {
                    shoulderY - 12, shoulderY - 8,
                    hipY + 25, feetY - 18,
                    feetY + 6, feetY - 24,
                    feetY - 36
                }, 7);
        g.setPaint(new GradientPaint(feetX, shoulderY, new Color(0x16, 0x19, 0x28),
                feetX + 130, feetY, new Color(0x0B, 0x0C, 0x16)));
        g.fillPolygon(backCape);
        g.setColor(new Color(0xA8, 0x55, 0xFF, 115));
        g.setStroke(new BasicStroke(2f));
        g.drawPolyline(
                new int[] { feetX + 26, (int) (feetX + 118 + wind), (int) (feetX + 148 + wind * 1.3) },
                new int[] { shoulderY - 8, hipY + 25, feetY - 18 }, 3);

        // Espada trasera (mano izquierda, apuntando en diagonal hacia arriba-izquierda).
        drawKatana(g, feetX - 46, shoulderY + 54, feetX - 210, shoulderY - 22, time, 0.0);

        // Piernas y botas tácticas sobre la cornisa.
        g.setColor(new Color(0x0E, 0x11, 0x1C));
        // Pierna adelantada (izquierda).
        g.fillPolygon(new int[] { feetX - 26, feetX - 4, feetX - 28, feetX - 58 },
                new int[] { hipY, hipY, feetY + 2, feetY + 2 }, 4);
        // Pierna retrasada (derecha).
        g.fillPolygon(new int[] { feetX + 2, feetX + 28, feetX + 54, feetX + 26 },
                new int[] { hipY, hipY, feetY - 4, feetY - 4 }, 4);
        // Rodilleras y fundas de pistolas en los muslos (silueta con luz de borde).
        g.setColor(new Color(0x28, 0x2F, 0x46));
        g.fillRoundRect(feetX - 42, hipY + 46, 16, 20, 6, 6);
        g.fillRoundRect(feetX + 18, hipY + 44, 16, 20, 6, 6);
        g.fillRect(feetX - 36, hipY + 14, 12, 22);
        g.fillRect(feetX + 16, hipY + 12, 12, 22);

        // Torso ajustado con placas de armadura.
        Polygon torso = new Polygon(
                new int[] { feetX - 30, feetX + 28, feetX + 20, feetX - 24 },
                new int[] { shoulderY, shoulderY + 4, hipY + 4, hipY + 4 }, 4);
        g.setColor(new Color(0x12, 0x15, 0x24));
        g.fillPolygon(torso);
        // Cinturón táctico.
        g.setColor(new Color(0x24, 0x2B, 0x42));
        g.fillRect(feetX - 26, hipY - 8, 50, 11);
        g.setColor(new Color(0x40, 0xF0, 0xFF, 150));
        g.fillRect(feetX - 8, hipY - 6, 14, 7);

        // Brazo izquierdo (sostiene la katana adelantada).
        g.setColor(new Color(0x14, 0x18, 0x28));
        g.fillPolygon(new int[] { feetX - 28, feetX - 12, feetX - 36, feetX - 54 },
                new int[] { shoulderY + 6, shoulderY + 14, shoulderY + 62, shoulderY + 52 }, 4);

        // Bufanda / cuello de la capa.
        g.setColor(new Color(0x1C, 0x20, 0x33));
        g.fillRoundRect(feetX - 28, shoulderY - 14, 56, 20, 12, 12);

        // Capucha estilizada de perfil mirando hacia la izquierda, con luz de borde cian.
        Polygon hood = new Polygon(
                new int[] { feetX - 32, feetX - 20, feetX + 4, feetX + 28, feetX + 34, feetX + 18, feetX - 24 },
                new int[] { headY + 14, headY - 26, headY - 30, headY - 14, headY + 16, headY + 34, headY + 30 }, 7);
        g.setColor(new Color(0x16, 0x1A, 0x2B));
        g.fillPolygon(hood);
        g.setColor(new Color(0x40, 0xF0, 0xFF, 190));
        g.setStroke(new BasicStroke(2f));
        g.drawPolyline(new int[] { feetX - 32, feetX - 20, feetX + 4, feetX + 28 },
                new int[] { headY + 14, headY - 26, headY - 30, headY - 14 }, 4);
        g.setStroke(new BasicStroke());

        // Interior sombreado de la capucha, perfil del rostro y mechones de pelo blanco afilados.
        g.setColor(new Color(0x07, 0x09, 0x12));
        g.fillOval(feetX - 25, headY - 14, 34, 42);
        // Perfil facial tenue.
        g.setColor(new Color(0xD8, 0xC8, 0xCC));
        g.fillPolygon(new int[] { feetX - 23, feetX - 8, feetX - 10, feetX - 21 },
                new int[] { headY + 8, headY + 8, headY + 24, headY + 21 }, 4);
        // Mechones blancos cayendo por la frente y la mejilla.
        g.setColor(new Color(0xEE, 0xF2, 0xFC));
        g.fillPolygon(new int[] { feetX - 26, feetX - 6, feetX - 14, feetX - 28 },
                new int[] { headY - 8, headY - 14, headY + 6, headY + 12 }, 4);
        g.fillPolygon(new int[] { feetX - 11, feetX + 4, feetX + 2, feetX - 12 },
                new int[] { headY - 8, headY - 10, headY + 22, headY + 28 }, 4);

        // Antifaz / visor violeta afilado (rasgo icónico de Eclipse).
        g.setColor(new Color(0xC0, 0x58, 0xFF, 95));
        g.fillRoundRect(feetX - 27, headY - 2, 26, 12, 8, 8);
        g.setColor(new Color(0xD4, 0x7A, 0xFF));
        g.fillPolygon(new int[] { feetX - 24, feetX - 5, feetX - 8, feetX - 22 },
                new int[] { headY + 1, headY, headY + 8, headY + 7 }, 4);
        g.setColor(Color.WHITE);
        g.fillRect(feetX - 20, headY + 2, 10, 2);

        // Brazo derecho (empuña la segunda katana hacia abajo-derecha, de revés).
        g.setColor(new Color(0x16, 0x1B, 0x2C));
        g.fillPolygon(new int[] { feetX + 18, feetX + 34, feetX + 54, feetX + 36 },
                new int[] { shoulderY + 10, shoulderY + 14, shoulderY + 72, shoulderY + 72 }, 4);
        // Luz de borde violeta en el hombro.
        g.setColor(new Color(0xA8, 0x55, 0xFF, 165));
        g.setStroke(new BasicStroke(2f));
        g.drawLine(feetX - 28, shoulderY + 2, feetX - 52, shoulderY + 50);
        g.drawLine(feetX - 26, hipY, feetX - 56, feetY);
        g.setStroke(new BasicStroke());

        // Espada delantera (mano derecha, empuñadura de revés apuntando abajo-derecha).
        drawKatana(g, feetX + 44, shoulderY + 68, feetX + 218, shoulderY + 172, time, 1.8);
    }

    /** Katana con halo violeta, hoja acerada y destello periódico a lo largo del filo. */
    private static void drawKatana(Graphics2D g, int hx, int hy, int tx, int ty, double time, double phase) {
        double dx = tx - hx;
        double dy = ty - hy;
        double len = Math.hypot(dx, dy);
        double ux = dx / len;
        double uy = dy / len;

        // Empuñadura hacia atrás.
        int gx = (int) (hx - ux * 36);
        int gy = (int) (hy - uy * 36);
        g.setColor(new Color(0x18, 0x1C, 0x2C));
        g.setStroke(new BasicStroke(6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine(gx, gy, hx, hy);
        // Guarda (tsuba).
        g.setColor(new Color(0x40, 0xF0, 0xFF, 200));
        g.setStroke(new BasicStroke(3f));
        g.drawLine((int) (hx - uy * 10), (int) (hy + ux * 10), (int) (hx + uy * 10), (int) (hy - ux * 10));

        // Halo violeta de la hoja.
        g.setColor(new Color(0xB4, 0x4C, 0xFF, 60));
        g.setStroke(new BasicStroke(11f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine(hx, hy, tx, ty);
        g.setColor(new Color(0xC8, 0x70, 0xFF, 150));
        g.setStroke(new BasicStroke(5.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine(hx, hy, tx, ty);
        // Núcleo brillante del filo.
        g.setColor(new Color(0xF4, 0xEC, 0xFF));
        g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine(hx, hy, tx, ty);

        // Destello que recorre la hoja periódicamente.
        double cycle = ((time * 0.55 + phase) % 3.0);
        if (cycle < 0.7) {
            double p = cycle / 0.7;
            int sx = (int) (hx + dx * p);
            int sy = (int) (hy + dy * p);
            g.setColor(new Color(0x40, 0xF0, 0xFF, 210));
            g.fillOval(sx - 5, sy - 5, 10, 10);
            g.setColor(Color.WHITE);
            g.fillOval(sx - 2, sy - 2, 4, 4);
        }
        g.setStroke(new BasicStroke());
    }

    /** Lluvia diagonal determinista y ligera. */
    private void drawRain(Graphics2D g, double time) {
        g.setStroke(new BasicStroke(1.2f));
        for (int i = 0; i < RAIN_COUNT; i++) {
            double speed = 520 + (i % 5) * 95;
            double x0 = ((i * 197 + 43) % (width + 200)) - 100;
            double y0 = ((i * 113 + time * speed) % (height + 120)) - 60;
            double len = 18 + (i % 4) * 7;
            double slant = len * 0.22;
            int alpha = 28 + (i % 3) * 18;
            g.setColor(new Color(0x80, 0xD8, 0xFF, alpha));
            g.drawLine((int) x0, (int) y0, (int) (x0 - slant), (int) (y0 + len));
        }
        g.setStroke(new BasicStroke());
    }

    /** Chispas de neón que flotan despacio en el aire húmedo. */
    private void drawEmbers(Graphics2D g, double time) {
        for (int i = 0; i < EMBER_COUNT; i++) {
            double x = width * 0.45 + ((i * 89 + Math.sin(time * 0.7 + i) * 32) % (width * 0.55));
            double y = height - ((i * 67 + time * (18 + (i % 4) * 8)) % (height * 0.85));
            int size = 2 + (i % 3);
            int alpha = (int) (60 + 80 * (0.5 + 0.5 * Math.sin(time * 2.5 + i * 1.7)));
            g.setColor(i % 2 == 0
                    ? new Color(0xA8, 0x55, 0xFF, alpha)
                    : new Color(0x40, 0xF0, 0xFF, alpha));
            g.fillOval((int) x, (int) y, size, size);
        }
    }

    /** Velo lateral izquierdo para legibilidad del menú y líneas de monitor muy tenues. */
    private void drawScanlinesAndScrim(Graphics2D g) {
        g.setPaint(new LinearGradientPaint(0, 0, width * 0.62f, 0,
                new float[] { 0f, 0.58f, 1f },
                new Color[] {
                    new Color(0x05, 0x07, 0x10, 232),
                    new Color(0x07, 0x0A, 0x16, 175),
                    new Color(0x07, 0x0A, 0x16, 0)
                }));
        g.fillRect(0, 0, (int) (width * 0.65), height);

        // Viñeta inferior suave para anclar la barra de ayuda.
        g.setPaint(new GradientPaint(0, height - 120, new Color(0x05, 0x07, 0x10, 0),
                0, height, new Color(0x05, 0x07, 0x10, 195)));
        g.fillRect(0, height - 120, width, 120);

        Composite old = g.getComposite();
        g.setComposite(AlphaComposite.SrcOver);
        g.setColor(new Color(0, 0, 0, 18));
        for (int y = 0; y < height; y += 3) {
            g.fillRect(0, y, width, 1);
        }
        g.setComposite(old);
    }
}
