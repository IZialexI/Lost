package lost.sprite;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import javax.imageio.ImageIO;

/**
 * Los fotogramas de una animación, sacados de una tira: una imagen con todos
 * en fila, de izquierda a derecha.
 * <p>
 * Cada fotograma es un <b>cuadrado</b> del alto de la tira, así que el número
 * de fotogramas sale del tamaño de la imagen. Para cambiar un dibujo, o el
 * número de fotogramas, basta con sustituir el PNG: el código no lo nota.
 * <p>
 * Una animación no lleva la cuenta de por dónde va: quien la usa le dice en
 * qué momento está y ella devuelve la imagen que toca. Hay tres maneras de
 * decírselo, según lo que mueva el dibujo: el tiempo ({@link #loop}), el
 * avance de una acción ({@link #during}) o el camino recorrido
 * ({@link #travel}).
 */
public final class Animation {

    private static final String FOLDER = "/sprites/";
    private static final String EXTENSION = ".png";

    /** Las ya leídas: cada enemigo que aparece pide las suyas, pero el fichero se lee una vez. */
    private static final Map<String, Animation> LOADED = new HashMap<>();

    private final String owner;
    private final BufferedImage[] frames;

    private Animation(String owner, BufferedImage strip) {
        this.owner = owner;
        int size = strip.getHeight();
        frames = new BufferedImage[strip.getWidth() / size];
        for (int i = 0; i < frames.length; i++) {
            frames[i] = strip.getSubimage(i * size, 0, size, size);
            Sprite.tag(frames[i], owner);
        }
    }

    /** @param name carpeta del personaje y nombre de la tira, como {@code "jugador/correr"}. */
    public static Animation load(String name) {
        return LOADED.computeIfAbsent(name, key -> new Animation(key, read(FOLDER + key + EXTENSION)));
    }

    /**
     * Crea una animación desde una tira ya cargada en memoria, asociada a ese personaje para su escala.
     * No entra en la caché global {@link #LOADED}.
     */
    public static Animation fromStrip(String owner, BufferedImage strip) {
        return new Animation(owner, strip);
    }

    /** Escala de pantalla de los fotogramas de esta animación (consulta {@link Sprite#scaleOf}). */
    public int scale() {
        return Sprite.scaleOf(owner);
    }

    /** Se repite sin parar a ese ritmo: respirar, estar aturdido... */
    public BufferedImage loop(double time, double framesPerSecond) {
        return repeated((int) Math.floor(time * framesPerSecond));
    }

    /**
     * Se ve una vez, repartida en lo que dura una acción, y se queda en el
     * último fotograma.
     *
     * @param progress de 0 (empieza) a 1 (acaba).
     */
    public BufferedImage during(double progress) {
        return frames[Math.clamp((int) (progress * frames.length), 0, frames.length - 1)];
    }

    /**
     * Avanza con el camino recorrido y no con el tiempo: así los pies van al
     * ritmo del suelo a cualquier velocidad y, si se camina de espaldas, la
     * animación va hacia atrás sola.
     *
     * @param cycleLength píxeles que se recorren en una vuelta completa (dos pasos).
     */
    public BufferedImage travel(double distance, double cycleLength) {
        return repeated((int) Math.floor(distance / cycleLength * frames.length));
    }

    /** floorMod, y no %, porque la cuenta puede ser negativa al ir hacia atrás. */
    private BufferedImage repeated(int count) {
        return frames[Math.floorMod(count, frames.length)];
    }

    private static BufferedImage read(String path) {
        try (InputStream file = Animation.class.getResourceAsStream(path)) {
            if (file == null) {
                throw new IllegalStateException("Falta la tira " + path);
            }
            return ImageIO.read(file);
        } catch (IOException e) {
            throw new IllegalStateException("No se puede leer la tira " + path, e);
        }
    }
}
