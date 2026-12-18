package lost.audio;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Una pista de música en bucle ({@code res/musica/<nombre>.wav}), que se
 * descomprime sobre la marcha.
 * <p>
 * Java solo lee WAV sin comprimir, y un par de minutos así ocupan 10 MB. Por
 * eso van en <b>IMA ADPCM</b>, que cabe en la cuarta parte y se descomprime con
 * unas pocas sumas: en vez de cada muestra guarda, en 4 bits, cuánto cambia
 * respecto a la anterior. Lo que vale cada paso se adapta: crece cuando el
 * sonido cambia deprisa y encoge cuando está tranquilo.
 * <p>
 * Cada bloque empieza con una muestra entera y el tamaño del paso, así que
 * se puede volver al principio sin arrastrar nada.
 */
final class MusicTrack {

    private static final String FOLDER = "/musica/";
    /** Formato 17 de WAV: IMA ADPCM. */
    private static final int IMA_ADPCM = 0x11;
    /** Cabecera de cada bloque: muestra inicial (2 bytes), paso (1) y uno sin usar. */
    private static final int BLOCK_HEADER = 4;

    /** Tamaños de paso del estándar: cada uno, un 10 % mayor que el anterior. */
    private static final int[] STEPS = {
        7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45, 50, 55, 60, 66, 73, 80, 88, 97, 107, 118,
        130, 143, 157, 173, 190, 209, 230, 253, 279, 307, 337, 371, 408, 449, 494, 544, 598, 658, 724, 796, 876, 963, 1060,
        1166, 1282, 1411, 1552, 1707, 1878, 2066, 2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484,
        7132, 7845, 8630, 9493, 10442, 11487, 12635, 13899, 15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767 };
    /** Cuánto se mueve en la tabla según el cambio leído: los pequeños encogen el paso; los grandes lo disparan. */
    private static final int[] STEP_CHANGE = { -1, -1, -1, -1, 2, 4, 6, 8 };

    private final String name;
    private final byte[] data;
    private final int blockSize;

    /** Por dónde va: medio byte a medio byte. */
    private int nibble;
    private int predictor;
    private int stepIndex;
    /** Las dos muestras entre las que está el punto de lectura, y a qué altura (de 0 a 1). */
    private float current;
    private float following;
    private double between;

    private MusicTrack(String name, byte[] data, int blockSize) {
        this.name = name;
        this.data = data;
        this.blockSize = blockSize;
        current = decode();
        following = decode();
    }

    /** Lee la pista entera (comprimida) en memoria: así no se toca el disco mientras suena. */
    static MusicTrack load(String name) {
        String path = FOLDER + name + ".wav";
        try (InputStream file = MusicTrack.class.getResourceAsStream(path)) {
            if (file == null) {
                throw new IllegalStateException("Falta la música " + path);
            }
            return parse(name, ByteBuffer.wrap(file.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN));
        } catch (IOException e) {
            throw new IllegalStateException("No se puede leer la música " + path, e);
        }
    }

    /** Recorre los trozos del WAV hasta dar con los datos; del formato solo interesa el tamaño de bloque. */
    private static MusicTrack parse(String name, ByteBuffer wav) {
        int blockSize = 0;
        wav.position(12); // «RIFF», tamaño y «WAVE».
        while (wav.remaining() >= 8) {
            int id = wav.getInt();
            int size = wav.getInt();
            int start = wav.position();
            if (id == chunkId("fmt ")) {
                if (wav.getShort(start) != IMA_ADPCM || wav.getShort(start + 2) != 1 || wav.getInt(start + 4) != Mixer.SAMPLE_RATE) {
                    throw new IllegalStateException("La música «" + name + "» no es IMA ADPCM mono a " + Mixer.SAMPLE_RATE + " Hz");
                }
                blockSize = wav.getShort(start + 12);
            } else if (id == chunkId("data")) {
                // Solo bloques enteros: uno a medias sonaría a chasquido.
                byte[] data = new byte[size - size % blockSize];
                wav.get(data);
                return new MusicTrack(name, data, blockSize);
            }
            wav.position(start + size + size % 2); // Los trozos van alineados a número par.
        }
        throw new IllegalStateException("La música «" + name + "» no tiene datos");
    }

    private static int chunkId(String id) {
        return id.charAt(0) | id.charAt(1) << 8 | id.charAt(2) << 16 | id.charAt(3) << 24;
    }

    String name() {
        return name;
    }

    /** Muestras de una vuelta entera. */
    int length() {
        return data.length / blockSize * ((blockSize - BLOCK_HEADER) * 2 + 1);
    }

    /** La siguiente muestra (de -1 a 1), avanzando a esa velocidad: a menos de 1 suena más lenta y grave. */
    float next(double speed) {
        float sample = (float) (current + (following - current) * between);
        between += speed;
        while (between >= 1) {
            between--;
            current = following;
            following = decode();
        }
        return sample;
    }

    /** Descomprime una muestra más; al acabar la pista vuelve al principio. */
    private float decode() {
        int at = nibble / 2;
        if (at >= data.length) {
            nibble = 0;
            at = 0;
        }
        if (nibble % (blockSize * 2) == 0) {
            predictor = (short) (data[at] & 0xFF | data[at + 1] << 8);
            stepIndex = data[at + 2];
            nibble += BLOCK_HEADER * 2;
            return predictor / 32768f;
        }
        int code = nibble % 2 == 0 ? data[at] & 0x0F : data[at] >> 4 & 0x0F;
        nibble++;
        // Los tres bits bajos dicen cuántos octavos del paso cambia (más medio); el cuarto, el signo.
        int step = STEPS[stepIndex];
        int change = step >> 3;
        if ((code & 4) != 0) {
            change += step;
        }
        if ((code & 2) != 0) {
            change += step >> 1;
        }
        if ((code & 1) != 0) {
            change += step >> 2;
        }
        predictor = Math.clamp((code & 8) != 0 ? predictor - change : predictor + change, Short.MIN_VALUE, Short.MAX_VALUE);
        stepIndex = Math.clamp(stepIndex + STEP_CHANGE[code & 7], 0, STEPS.length - 1);
        return predictor / 32768f;
    }
}
