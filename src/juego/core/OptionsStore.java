package juego.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import juego.world.GameOptions;

/**
 * Las opciones de juego del jugador (por ahora, la sangre), guardadas como
 * {@code Properties} (una línea por opción: {@code sangre=si}). La ruta se
 * inyecta para probarlo con un fichero temporal; la real vive en los datos
 * del usuario, junto a los controles y el récord.
 * <p>
 * Un fichero que falte o esté corrupto no rompe el arranque: se queda con
 * lo predeterminado (sangre activada).
 */
public final class OptionsStore {

    private final Path file;

    public OptionsStore(Path file) {
        this.file = file;
    }

    /** El store de verdad: {@code ~/.local/share/juego/opciones}. */
    public static OptionsStore defaults() {
        return new OptionsStore(Path.of(System.getProperty("user.home"), ".local", "share", "juego", "opciones"));
    }

    /** Aplica el fichero a {@link GameOptions}; sin fichero o ilegible, los valores por defecto. */
    public void load() {
        GameOptions.setBlood(true);
        Properties props = new Properties();
        try (var reader = Files.newBufferedReader(file)) {
            props.load(reader);
        } catch (IOException | IllegalArgumentException e) {
            return;
        }
        GameOptions.setBlood(!"no".equals(props.getProperty("sangre", "si").trim()));
    }

    /** Guarda las opciones actuales, creando el directorio si hace falta. */
    public void save() {
        Properties props = new Properties();
        props.setProperty("sangre", GameOptions.blood() ? "si" : "no");
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            try (var writer = Files.newBufferedWriter(file)) {
                props.store(writer, "Opciones de JUEGO");
            }
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudieron guardar las opciones en " + file, e);
        }
    }
}
