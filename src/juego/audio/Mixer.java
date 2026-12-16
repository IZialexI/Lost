package juego.audio;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ThreadLocalRandom;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.UnsupportedAudioFileException;

/**
 * Mezclador de sonido hecho a mano: suma todo lo que está sonando y lo manda a
 * la tarjeta en bloques pequeños, desde su propio hilo.
 * <p>
 * Se hace a mano, y no con los {@code Clip} de Java, por la <b>cámara lenta</b>:
 * un sonido es una lista de muestras y aquí se decide a qué velocidad se
 * recorre. A menos velocidad dura más y suena más grave, como un disco que se
 * frena. La velocidad no salta de golpe, se desliza, y por eso se oye caer el
 * tono de lo que ya estaba sonando. Además, un filtro quita los agudos para
 * que todo suene apagado, como bajo el agua.
 */
public final class Mixer implements SoundPlayer {

    static final int SAMPLE_RATE = 44_100;
    /** Muestras por bloque (10 ms): cuanto más pequeño, antes suena lo que se pide. */
    static final int BLOCK = SAMPLE_RATE / 100;
    /** Bloques que guarda la tarjeta por delante: con menos hay cortes; con más, retraso. */
    private static final int BUFFERED_BLOCKS = 4;
    private static final int CHANNELS = 2;
    private static final int BYTES_PER_SAMPLE = 2;

    /** A esta velocidad o menos, el sonido está apagado del todo; de aquí a la normal, en proporción. */
    private static final double MUFFLED_SPEED = 0.4;
    /**
     * Si el tiempo llega a pararse, el sonido se desvanece entre estas dos
     * velocidades: una muestra parada no es silencio, y al cortarla chasquearía.
     */
    private static final double FADE_SPEED = 0.3;
    private static final double SILENT_SPEED = 0.08;
    /** Segundos que tarda, más o menos, en deslizarse de una velocidad a la otra. */
    private static final double GLIDE_TIME = 0.05;
    private static final double GLIDE = 1 - Math.exp(-1 / (GLIDE_TIME * SAMPLE_RATE));
    /** En cámara lenta se van los sonidos más agudos que esto (en Hz). */
    private static final double MUFFLE_CUTOFF = 2000;
    private static final double MUFFLE = 1 - Math.exp(-2 * Math.PI * MUFFLE_CUTOFF / SAMPLE_RATE);

    /** Cada vez que suena algo, su tono varía al azar hasta este tanto: no hay dos golpes idénticos. */
    private static final double PITCH_VARIATION = 0.06;
    /**
     * El mismo efecto no se repite antes de esto (30 ms). Un tajo que da a tres
     * enemigos pide tres golpes a la vez, y sumados sonarían el triple de fuerte.
     */
    private static final long MIN_REPEAT = SAMPLE_RATE * 30 / 1000;

    /** Un efecto que está sonando. */
    private static final class Voice {
        final Sound sound;
        final float[] samples;
        final double pitch;
        /** Por dónde va. Con decimales, porque casi nunca avanza de uno en uno. */
        double position;

        Voice(Sound sound, float[] samples, double pitch) {
            this.sound = sound;
            this.samples = samples;
            this.pitch = pitch;
        }
    }

    private final Map<Sound, float[][]> recordings = new EnumMap<>(Sound.class);

    // Lo único que tocan los dos hilos: el del juego escribe y el del sonido lee.
    private final Queue<Sound> requests = new ConcurrentLinkedQueue<>();
    private volatile double targetSpeed = 1;
    private volatile boolean cutRequested;
    private volatile boolean running;

    // A partir de aquí, solo del hilo del sonido.
    private final List<Voice> voices = new ArrayList<>();
    private final Map<Sound, Long> lastStart = new EnumMap<>(Sound.class);
    /** Muestras mezcladas desde el principio: es el reloj del mezclador. */
    private long clock;
    private double speed = 1;
    private double muffled;
    private double muffledTwice;
    private final double[] speeds = new double[BLOCK];
    private final float[] world = new float[BLOCK];

    /** Carga todas las grabaciones en memoria: son cortas y así nunca se lee del disco jugando. */
    public Mixer() {
        for (Sound sound : Sound.values()) {
            float[][] variants = new float[sound.variants][];
            for (int i = 0; i < variants.length; i++) {
                variants[i] = load("/sonido/" + sound.file + (variants.length > 1 ? i + 1 : "") + ".wav");
            }
            recordings.put(sound, variants);
        }
    }

    /** Abre la tarjeta de sonido y empieza a sonar. Si no hay, el juego sigue, pero mudo. */
    public void start() {
        AudioFormat format = new AudioFormat(SAMPLE_RATE, BYTES_PER_SAMPLE * 8, CHANNELS, true, false);
        try {
            SourceDataLine line = AudioSystem.getSourceDataLine(format);
            line.open(format, BLOCK * BUFFERED_BLOCKS * format.getFrameSize());
            running = true;
            Thread thread = new Thread(() -> run(line), "sound");
            thread.setDaemon(true); // Que nunca impida cerrar el juego.
            thread.start();
        } catch (LineUnavailableException | IllegalArgumentException e) {
            System.err.println("Sin sonido: " + e.getMessage());
        }
    }

    public void stop() {
        running = false;
    }

    @Override
    public void play(Sound sound) {
        if (running) {
            requests.add(sound);
        }
    }

    /** Velocidad a la que debe ir el sonido: 1 es la normal y 0, parado. Se llega deslizándose. */
    public void setSpeed(double speed) {
        targetSpeed = speed;
    }

    /**
     * Corta todo lo que suena y vuelve a la velocidad normal de golpe. Es para
     * cuando el tiempo se ha parado: si no, los sonidos a medias revivirían en
     * la pantalla siguiente.
     */
    public void cut() {
        targetSpeed = 1;
        cutRequested = true;
    }

    private void run(SourceDataLine line) {
        float[] block = new float[BLOCK];
        byte[] bytes = new byte[BLOCK * CHANNELS * BYTES_PER_SAMPLE];
        line.start();
        while (running) {
            for (Sound sound = requests.poll(); sound != null; sound = requests.poll()) {
                begin(sound);
            }
            mix(block);
            encode(block, bytes);
            line.write(bytes, 0, bytes.length); // Espera a que haya sitio: es lo que marca el ritmo.
        }
        line.close();
    }

    /** Empieza un efecto, salvo que acabe de empezar ese mismo. */
    void begin(Sound sound) {
        Long last = lastStart.get(sound);
        if (last != null && clock - last < MIN_REPEAT) {
            return;
        }
        lastStart.put(sound, clock);
        ThreadLocalRandom random = ThreadLocalRandom.current();
        float[][] variants = recordings.get(sound);
        double pitch = sound.slowable ? 1 + random.nextDouble(-PITCH_VARIATION, PITCH_VARIATION) : 1;
        voices.add(new Voice(sound, variants[random.nextInt(variants.length)], pitch));
    }

    /** Rellena un bloque con la suma de todo lo que suena. */
    void mix(float[] block) {
        if (cutRequested) {
            cutRequested = false;
            voices.clear();
            speed = 1;
        }
        double target = targetSpeed;
        for (int i = 0; i < BLOCK; i++) {
            speed += (target - speed) * GLIDE;
            speeds[i] = speed;
        }

        // Lo que se frena va aparte, para poder apagarlo sin tocar lo demás.
        Arrays.fill(world, 0);
        Arrays.fill(block, 0);
        voices.removeIf(voice -> !advance(voice, voice.sound.slowable ? world : block));

        for (int i = 0; i < BLOCK; i++) {
            // Filtro sencillo: cada muestra se acerca poco a poco a la nueva, así
            // los cambios rápidos (los agudos) no llegan. Dos veces, más apagado.
            muffled += (world[i] - muffled) * MUFFLE;
            muffledTwice += (muffled - muffledTwice) * MUFFLE;
            double slowness = Math.min(1, (1 - speeds[i]) / (1 - MUFFLED_SPEED)); // 0 a velocidad normal, 1 apagado.
            double fade = Math.clamp((speeds[i] - SILENT_SPEED) / (FADE_SPEED - SILENT_SPEED), 0, 1);
            double sample = block[i] + (world[i] * (1 - slowness) + muffledTwice * slowness) * fade;
            // tanh redondea los picos: muchos sonidos a la vez saturan suave, sin chasquidos.
            block[i] = (float) Math.tanh(sample);
        }
        clock += BLOCK;
    }

    /**
     * Suma a {@code output} el siguiente bloque de un efecto.
     *
     * @return si le queda algo por sonar.
     */
    private boolean advance(Voice voice, float[] output) {
        float[] samples = voice.samples;
        for (int i = 0; i < BLOCK; i++) {
            int index = (int) voice.position;
            if (index + 1 >= samples.length) {
                return false;
            }
            // Entre dos muestras se toma el punto intermedio que toque.
            double between = voice.position - index;
            double sample = samples[index] + (samples[index + 1] - samples[index]) * between;
            output[i] += (float) (sample * voice.sound.volume);
            voice.position += voice.sound.slowable ? voice.pitch * speeds[i] : voice.pitch;
        }
        return true;
    }

    /** Pasa el bloque a bytes: enteros de 16 bits, el menos significativo primero, igual en los dos altavoces. */
    private static void encode(float[] block, byte[] bytes) {
        int at = 0;
        for (float sample : block) {
            int value = (int) (sample * Short.MAX_VALUE);
            for (int channel = 0; channel < CHANNELS; channel++) {
                bytes[at++] = (byte) value;
                bytes[at++] = (byte) (value >> 8);
            }
        }
    }

    /** Lee un WAV de {@code res/}: siempre mono, 16 bits y {@link #SAMPLE_RATE}. */
    private static float[] load(String path) {
        try (InputStream file = Mixer.class.getResourceAsStream(path)) {
            if (file == null) {
                throw new IllegalStateException("Falta el sonido " + path);
            }
            try (AudioInputStream audio = AudioSystem.getAudioInputStream(new BufferedInputStream(file))) {
                byte[] bytes = audio.readAllBytes();
                float[] samples = new float[bytes.length / BYTES_PER_SAMPLE];
                for (int i = 0; i < samples.length; i++) {
                    int low = bytes[i * 2] & 0xFF;
                    int high = bytes[i * 2 + 1]; // Con signo: es el que dice si es negativo.
                    samples[i] = (high << 8 | low) / 32768f;
                }
                return samples;
            }
        } catch (IOException | UnsupportedAudioFileException e) {
            throw new IllegalStateException("No se puede leer el sonido " + path, e);
        }
    }
}
