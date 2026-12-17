package juego.sprite;

import java.awt.geom.Line2D;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Dónde está el arma de un personaje en cada fotograma de una animación de
 * golpe: un segmento con grosor. Sirve para que la katana del jugador pueda
 * tocar el arma enemiga (parry), así que tiene que seguir al dibujo.
 * <p>
 * Va en un fichero de texto al lado de la tira ({@code bruto/porrazo.arma}
 * junto a {@code bruto/porrazo.png}), con una línea por fotograma: los dos
 * extremos del arma y su grosor, en píxeles de arte, con x hacia delante
 * desde el centro y y hacia arriba desde los pies. Lo genera el mismo
 * programa que dibuja las tiras; si se cambia el dibujo, hay que rehacerlo.
 */
public final class WeaponTrack {

    private static final String FOLDER = "/sprites/";
    private static final String EXTENSION = ".arma";
    private static final Map<String, WeaponTrack> LOADED = new HashMap<>();

    /** Por fotograma: x0, y0, x1, y1 y grosor. */
    private final double[][] frames;

    private WeaponTrack(double[][] frames) {
        this.frames = frames;
    }

    /** @param name carpeta del personaje y nombre de la animación, como {@code "bruto/porrazo"}. */
    public static WeaponTrack load(String name) {
        return LOADED.computeIfAbsent(name, key -> new WeaponTrack(read(FOLDER + key + EXTENSION)));
    }

    /**
     * El arma en pantalla, repartida en la acción igual que {@link Animation#during}.
     *
     * @param progress de 0 a 1, el mismo que se le pasa a la animación.
     * @param centerX  centro del personaje; {@code feetY}, sus pies.
     * @param facing   1 si mira a la derecha, -1 a la izquierda.
     */
    public Line2D.Double at(double progress, double centerX, double feetY, int facing) {
        double[] f = frame(progress);
        return new Line2D.Double(centerX + facing * f[0] * Sprite.SCALE, feetY - f[1] * Sprite.SCALE,
                centerX + facing * f[2] * Sprite.SCALE, feetY - f[3] * Sprite.SCALE);
    }

    /** Medio grosor del arma en ese momento, en píxeles de pantalla. */
    public double radius(double progress) {
        return frame(progress)[4] * Sprite.SCALE;
    }

    private double[] frame(double progress) {
        return frames[Math.clamp((int) (progress * frames.length), 0, frames.length - 1)];
    }

    private static double[][] read(String path) {
        try (InputStream file = WeaponTrack.class.getResourceAsStream(path)) {
            if (file == null) {
                throw new IllegalStateException("Falta el arma " + path);
            }
            String[] lines = new String(file.readAllBytes(), StandardCharsets.UTF_8).strip().split("\n");
            double[][] frames = new double[lines.length][];
            for (int i = 0; i < lines.length; i++) {
                String[] parts = lines[i].strip().split("\\s+");
                frames[i] = new double[parts.length];
                for (int j = 0; j < parts.length; j++) {
                    frames[i][j] = Double.parseDouble(parts[j]);
                }
            }
            return frames;
        } catch (IOException e) {
            throw new IllegalStateException("No se puede leer el arma " + path, e);
        }
    }
}
