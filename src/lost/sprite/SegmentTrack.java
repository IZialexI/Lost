package lost.sprite;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Pista de segmentos con grosor (cápsulas) por fotograma de una tira de
 * sprites: sirve tanto para armas ({@code .arma}) como para cuerpos
 * ({@code .cuerpo}).
 * <p>
 * Formato: una línea por fotograma. En cada línea, cero o más segmentos
 * separados por {@code |}, cada uno {@code x0 y0 x1 y1 grosor} en píxeles de
 * arte (x hacia delante desde el centro, y hacia arriba desde los pies). Una
 * línea {@code -} indica un fotograma sin segmentos (sin daño).
 */
public final class SegmentTrack {

    /** Un segmento con grosor (cápsula) en coordenadas de mundo/pantalla. */
    public record Segment(double x0, double y0, double x1, double y1, double radius) {

        public double minX() {
            return Math.min(x0, x1) - radius;
        }

        public double maxX() {
            return Math.max(x0, x1) + radius;
        }

        public double minY() {
            return Math.min(y0, y1) - radius;
        }

        public double maxY() {
            return Math.max(y0, y1) + radius;
        }
    }

    private static final String FOLDER = "/sprites/";
    private static final String WEAPON_EXTENSION = ".arma";
    private static final String BODY_EXTENSION = ".cuerpo";
    private static final String FALLBACK_ANIMATION = "quieto";

    /** Centinela para cachear las pistas que no existen sin volver a buscarlas en disco. */
    private static final SegmentTrack MISSING = new SegmentTrack(new double[0][][]);

    private static final Map<String, SegmentTrack> WEAPONS = new HashMap<>();
    private static final Map<String, SegmentTrack> BODIES = new HashMap<>();

    /** Por fotograma, lista de segmentos; cada segmento es {x0, y0, x1, y1, grosor} en px de arte. */
    private final double[][][] frames;

    private SegmentTrack(double[][][] frames) {
        this.frames = frames;
    }

    /** @param name carpeta del personaje y nombre de la animación, como {@code "bruto/porrazo"}. */
    public static SegmentTrack loadWeapon(String name) {
        SegmentTrack track = loadWeaponOptional(name);
        if (track == null) {
            throw new IllegalStateException("Falta el arma " + FOLDER + name + WEAPON_EXTENSION);
        }
        return track;
    }

    /** Como {@link #loadWeapon}, pero devuelve {@code null} si la tira no tiene {@code .arma}. */
    public static SegmentTrack loadWeaponOptional(String name) {
        SegmentTrack cached = WEAPONS.computeIfAbsent(name, key -> readOptional(FOLDER + key + WEAPON_EXTENSION));
        return cached == MISSING ? null : cached;
    }

    /**
     * Pista de cuerpo ({@code .cuerpo}) de la tira. Si falta, intenta usar
     * {@code quieto.cuerpo} del mismo personaje; si tampoco existe, devuelve
     * {@code null} para que el combate caiga a la caja de siempre.
     */
    public static SegmentTrack loadBody(String name) {
        SegmentTrack cached = BODIES.computeIfAbsent(name, SegmentTrack::readBodyWithFallback);
        return cached == MISSING ? null : cached;
    }

    /**
     * Interpreta una pista desde texto (útil en pruebas). Acepta líneas de un
     * segmento, varios separados por {@code |}, o {@code -} para fotogramas
     * vacíos.
     */
    public static SegmentTrack parse(String text) {
        String trimmed = text.strip();
        if (trimmed.isEmpty()) {
            return new SegmentTrack(new double[0][][]);
        }
        String[] lines = trimmed.split("\\R");
        double[][][] frames = new double[lines.length][][];
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].strip();
            if (line.isEmpty() || line.equals("-")) {
                frames[i] = new double[0][];
                continue;
            }
            String[] entries = line.split("\\|");
            double[][] segments = new double[entries.length][5];
            for (int j = 0; j < entries.length; j++) {
                String[] parts = entries[j].strip().split("\\s+");
                if (parts.length != 5) {
                    throw new IllegalArgumentException("Segmento mal formado en línea " + (i + 1) + ": " + entries[j]);
                }
                for (int k = 0; k < 5; k++) {
                    segments[j][k] = Double.parseDouble(parts[k]);
                }
            }
            frames[i] = segments;
        }
        return new SegmentTrack(frames);
    }

    /** Número de fotogramas de la pista. */
    public int frameCount() {
        return frames.length;
    }

    /** Cuántos segmentos tiene ese fotograma (0 si era {@code -}). */
    public int segmentCount(int frameIndex) {
        if (frames.length == 0) {
            return 0;
        }
        return frames[clampFrame(frameIndex)].length;
    }

    /** Índice de fotograma correspondiente a un avance de 0 a 1 (igual que {@link Animation#during}). */
    public int frameIndex(double progress) {
        return clampFrame((int) (progress * frames.length));
    }

    /**
     * Los segmentos de ese fotograma en coordenadas de mundo, reflejados si
     * {@code facing} es -1 y escalados por {@code scale}.
     */
    public List<Segment> atFrame(int frameIndex, double centerX, double feetY, int facing, double scale) {
        if (frames.length == 0) {
            return List.of();
        }
        double[][] raw = frames[clampFrame(frameIndex)];
        if (raw.length == 0) {
            return List.of();
        }
        List<Segment> result = new ArrayList<>(raw.length);
        for (double[] s : raw) {
            result.add(new Segment(centerX + facing * s[0] * scale, feetY - s[1] * scale,
                    centerX + facing * s[2] * scale, feetY - s[3] * scale, s[4] * scale));
        }
        return result;
    }

    /** Los segmentos en ese instante de una acción (0 a 1), escalados por {@code scale}. */
    public List<Segment> at(double progress, double centerX, double feetY, int facing, double scale) {
        return atFrame(frameIndex(progress), centerX, feetY, facing, scale);
    }

    private int clampFrame(int index) {
        return Math.clamp(index, 0, frames.length - 1);
    }

    private static SegmentTrack readBodyWithFallback(String name) {
        SegmentTrack direct = readOptional(FOLDER + name + BODY_EXTENSION);
        if (direct != MISSING) {
            return direct;
        }
        int slash = name.indexOf('/');
        if (slash > 0) {
            String fallback = name.substring(0, slash + 1) + FALLBACK_ANIMATION;
            if (!fallback.equals(name)) {
                return readOptional(FOLDER + fallback + BODY_EXTENSION);
            }
        }
        return MISSING;
    }

    private static SegmentTrack readOptional(String path) {
        try (InputStream file = SegmentTrack.class.getResourceAsStream(path)) {
            if (file == null) {
                return MISSING;
            }
            return parse(new String(file.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException("No se puede leer la pista " + path, e);
        }
    }
}
