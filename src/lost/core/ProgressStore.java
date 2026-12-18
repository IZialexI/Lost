package lost.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import lost.level.LevelParser;

/**
 * Dónde se quedó la partida de Historia, guardado como {@code Properties}
 * (una línea por dato: {@code pantalla=pantalla2}, {@code control=3}). La
 * ruta se inyecta para probarlo con un fichero temporal; la real vive en los
 * datos del usuario, junto a las opciones, los controles y el récord.
 * <p>
 * A diferencia de {@link OptionsStore}, ningún método lanza: un disco lleno
 * o un fichero corrupto no pueden tirar la partida. {@link #load()} devuelve
 * {@code null} si no hay partida válida y {@link #save} / {@link #clear}
 * avisan por {@code System.err} y siguen.
 */
public final class ProgressStore {

    private final Path file;

    /** La partida guardada: pantalla (fichero, sin extensión) y tramo del punto de control. */
    public record Progress(String level, int checkpoint) {
    }

    public ProgressStore(Path file) {
        this.file = file;
    }

    /** El store de verdad: {@code ~/.local/share/lost/historia}. */
    public static ProgressStore defaults() {
        return new ProgressStore(Path.of(System.getProperty("user.home"), ".local", "share", "lost", "historia"));
    }

    /**
     * La partida guardada, o {@code null} si no hay ninguna de la que fiarse:
     * fichero que falte o ilegible, control que no sea un entero no negativo,
     * o una pantalla que ya no existe (un nombre vacío tampoco). Nunca lanza.
     */
    public Progress load() {
        Properties props = new Properties();
        try (var reader = Files.newBufferedReader(file)) {
            props.load(reader);
        } catch (IOException | IllegalArgumentException e) {
            return null; // Sin fichero o corrupto: se empieza de cero.
        }
        int checkpoint;
        try {
            checkpoint = Integer.parseInt(props.getProperty("control", "").trim());
        } catch (NumberFormatException e) {
            return null;
        }
        if (checkpoint < 0) {
            return null;
        }
        String level = props.getProperty("pantalla", "").trim();
        if (!LevelParser.exists(level)) { // Un nombre vacío también falla aquí: el sitio ya no existe.
            return null;
        }
        return new Progress(level, checkpoint);
    }

    /**
     * Guarda la partida, creando el directorio si hace falta. Si la escritura
     * falla (disco lleno, permisos) se avisa y se sigue: un fallo de disco no
     * puede tirar la partida a mitad.
     */
    public void save(Progress progress) {
        Properties props = new Properties();
        props.setProperty("pantalla", progress.level());
        props.setProperty("control", Integer.toString(progress.checkpoint()));
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            try (var writer = Files.newBufferedWriter(file)) {
                props.store(writer, "Progreso de Historia de Lost");
            }
        } catch (IOException e) {
            System.err.println("No se pudo guardar el progreso en " + file + ": " + e.getMessage());
        }
    }

    /** Borra la partida guardada si existe; si falla, avisa y sigue. */
    public void clear() {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            System.err.println("No se pudo borrar el progreso de " + file + ": " + e.getMessage());
        }
    }
}