package juego.sprite;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/** Pinta en el mundo los fotogramas de una {@link Animation}. */
public final class Sprite {

    /** Cada píxel del dibujo ocupa este cuadrado en pantalla: el grano del pixel art. */
    public static final int SCALE = 2;

    private Sprite() {
    }

    /**
     * Pinta un fotograma con el centro de su borde de abajo en ese punto, que
     * en un personaje son los pies. Así da igual el tamaño del dibujo o que
     * el cuerpo se agache: siempre pisa el suelo.
     *
     * @param facing hacia dónde mira: los dibujos miran a la derecha (1); con -1 se pinta en espejo.
     * @param tint   color que se le echa por encima, más fuerte cuanto más opaco; {@code null}, ninguno.
     */
    public static void draw(Graphics2D g, BufferedImage frame, double centerX, double bottomY, int facing, Color tint) {
        BufferedImage image = tint == null ? frame : tinted(frame, tint);
        int size = frame.getWidth() * SCALE;
        int left = (int) Math.round(centerX) - facing * size / 2;
        // Sin suavizar: al ampliar, los píxeles tienen que quedar cuadrados y nítidos.
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        // Con el ancho negativo, Java pinta la imagen en espejo.
        g.drawImage(image, left, (int) Math.round(bottomY) - size, facing * size, size, null);
    }

    /** Copia del fotograma con el color por encima, solo donde hay dibujo. */
    private static BufferedImage tinted(BufferedImage frame, Color tint) {
        BufferedImage copy = new BufferedImage(frame.getWidth(), frame.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = copy.createGraphics();
        g.drawImage(frame, 0, 0, null);
        g.setComposite(AlphaComposite.SrcAtop); // Respeta lo transparente.
        g.setColor(tint);
        g.fillRect(0, 0, copy.getWidth(), copy.getHeight());
        g.dispose();
        return copy;
    }
}
