package lost.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import lost.audio.AudioOptions;
import lost.world.GameOptions;

/**
 * Las opciones del jugador (la sangre y los volúmenes), guardadas como
 * {@code Properties} (una línea por opción: {@code sangre=si}). La ruta se
 * inyecta para probarlo con un fichero temporal; la real vive en los datos
 * del usuario, junto a los controles y el récord.
 * <p>
 * Un fichero que falte o esté corrupto no rompe el arranque: se queda con
 * lo predeterminado.
 */
public final class OptionsStore {

    private final Path file;

    public OptionsStore(Path file) {
        this.file = file;
    }

    /** El store de verdad: {@code ~/.local/share/lost/opciones}. */
    public static OptionsStore defaults() {
        return new OptionsStore(Path.of(System.getProperty("user.home"), ".local", "share", "lost", "opciones"));
    }

    /** Aplica el fichero a {@link GameOptions} y {@link AudioOptions}; sin fichero o ilegible, los valores por defecto. */
    public void load() {
        GameOptions.setBlood(true);
        GameOptions.setVibration(true);
        AudioOptions.setMusic(AudioOptions.DEFAULT_MUSIC);
        AudioOptions.setEffects(AudioOptions.DEFAULT_EFFECTS);
        Properties props = new Properties();
        try (var reader = Files.newBufferedReader(file)) {
            props.load(reader);
        } catch (IOException | IllegalArgumentException e) {
            return;
        }
        GameOptions.setBlood(!"no".equals(props.getProperty("sangre", "si").trim()));
        GameOptions.setVibration(!"no".equals(props.getProperty("vibracion", "si").trim()));
        AudioOptions.setMusic(volume(props, "musica", AudioOptions.DEFAULT_MUSIC));
        AudioOptions.setEffects(volume(props, "efectos", AudioOptions.DEFAULT_EFFECTS));
    }

    private static int volume(Properties props, String key, int fallback) {
        try {
            return Integer.parseInt(props.getProperty(key, "").trim());
        } catch (NumberFormatException e) {
            return fallback; // Falta (fichero de antes) o no es un número.
        }
    }

    /** Guarda las opciones actuales, creando el directorio si hace falta. */
    public void save() {
        Properties props = new Properties();
        props.setProperty("sangre", GameOptions.blood() ? "si" : "no");
        props.setProperty("vibracion", GameOptions.vibration() ? "si" : "no");
        props.setProperty("musica", String.valueOf(AudioOptions.music()));
        props.setProperty("efectos", String.valueOf(AudioOptions.effects()));
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            try (var writer = Files.newBufferedWriter(file)) {
                props.store(writer, "Opciones de Lost");
            }
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudieron guardar las opciones en " + file, e);
        }
    }
}
