package lost.sprite;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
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

    /** Identifica a qué animación y fotograma pertenece una imagen devuelta por {@link Animation}. */
    public record Frame(Animation animation, int index) {
    }

    private static final String FOLDER = "/sprites/";
    private static final String EXTENSION = ".png";

    /** Las ya leídas: cada enemigo que aparece pide las suyas, pero el fichero se lee una vez. */
    private static final Map<String, Animation> LOADED = new HashMap<>();
    /** Tiras opcionales que se comprobó que aún no existen (evita rebuscar en el classpath). */
    private static final java.util.Set<String> MISSING = new java.util.HashSet<>();

    /** Mapa inverso de cada subimagen a su animación y fotograma, para alinear {@code .cuerpo} y {@code .arma}. */
    private static final Map<BufferedImage, Frame> FRAMES = new IdentityHashMap<>();

    private final String name;
    private final BufferedImage[] frames;
    private boolean bodyLoaded;
    private SegmentTrack bodyTrack;
    private boolean weaponLoaded;
    private SegmentTrack weaponTrack;

    private Animation(String name, BufferedImage strip) {
        this.name = name;
        int size = strip.getHeight();
        frames = new BufferedImage[strip.getWidth() / size];
        for (int i = 0; i < frames.length; i++) {
            frames[i] = strip.getSubimage(i * size, 0, size, size);
            Sprite.tag(frames[i], name);
            FRAMES.put(frames[i], new Frame(this, i));
        }
    }

    /** @param name carpeta del personaje y nombre de la tira, como {@code "jugador/correr"}. */
    public static Animation load(String name) {
        return LOADED.computeIfAbsent(name, key -> new Animation(key, read(FOLDER + key + EXTENSION)));
    }

    /**
     * Como {@link #load}, pero devuelve {@code null} si la tira aún no existe en {@code res/sprites/}.
     * Sirve para dejar enganchadas animaciones opcionales (p. ej. {@code abatido_espalda}, {@code aterrizar})
     * que se activarán solas en cuanto existan sus PNG.
     */
    public static Animation loadOptional(String name) {
        Animation cached = LOADED.get(name);
        if (cached != null) {
            return cached;
        }
        if (MISSING.contains(name)) {
            return null;
        }
        String path = FOLDER + name + EXTENSION;
        try (InputStream file = Animation.class.getResourceAsStream(path)) {
            if (file == null) {
                MISSING.add(name);
                return null;
            }
            Animation anim = new Animation(name, ImageIO.read(file));
            LOADED.put(name, anim);
            return anim;
        } catch (IOException e) {
            throw new IllegalStateException("No se puede leer la tira " + path, e);
        }
    }

    /**
     * Crea una animación desde una tira ya cargada en memoria, asociada a ese personaje para su escala.
     * No entra en la caché global {@link #LOADED}.
     */
    public static Animation fromStrip(String owner, BufferedImage strip) {
        return new Animation(owner, strip);
    }

    /** Identifica la animación y el índice de fotograma de una imagen devuelta por esta clase, o {@code null}. */
    public static Frame frameOf(BufferedImage image) {
        return FRAMES.get(image);
    }

    /**
     * Escala de píxeles de arte a píxeles de pantalla para esa tira. Centralizada aquí delegando en
     * {@link Sprite#scaleOf(String)} para que combate, pistas y pintado compartan siempre la misma escala.
     */
    public static double scaleFor(String name) {
        return Sprite.scaleOf(name);
    }

    /** Nombre de la tira, como {@code "jugador/correr"}. */
    public String name() {
        return name;
    }

    /** Número de fotogramas de la tira. */
    public int frameCount() {
        return frames.length;
    }

    /** Escala de píxeles de arte a pantalla de esta tira. */
    public int scale() {
        return Sprite.scaleOf(name);
    }

    /** Pista de cuerpo ({@code .cuerpo}) con respaldo en {@code quieto.cuerpo}, o {@code null} si falta todo. */
    public SegmentTrack body() {
        if (!bodyLoaded) {
            bodyTrack = SegmentTrack.loadBody(name);
            bodyLoaded = true;
        }
        return bodyTrack;
    }

    /** Pista de arma ({@code .arma}) de esta tira, o {@code null} si no es un ataque. */
    public SegmentTrack weapon() {
        if (!weaponLoaded) {
            weaponTrack = SegmentTrack.loadWeaponOptional(name);
            weaponLoaded = true;
        }
        return weaponTrack;
    }

    /**
     * Cápsulas de cuerpo en ese fotograma, en coordenadas de mundo, o {@code null}
     * si el personaje no tiene ninguna pista {@code .cuerpo}.
     */
    public List<SegmentTrack.Segment> bodyAt(int frameIndex, double centerX, double feetY, int facing) {
        SegmentTrack track = body();
        return track == null ? null : track.atFrame(frameIndex, centerX, feetY, facing, scale());
    }

    /** Segmentos de arma en ese fotograma, en coordenadas de mundo (vacía si no hace daño). */
    public List<SegmentTrack.Segment> weaponAt(int frameIndex, double centerX, double feetY, int facing) {
        SegmentTrack track = weapon();
        return track == null ? List.of() : track.atFrame(frameIndex, centerX, feetY, facing, scale());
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
