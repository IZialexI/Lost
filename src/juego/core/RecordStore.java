package juego.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * El récord de rondas alcanzadas, guardado como un entero en un fichero de
 * texto plano. La ruta se inyecta para poder probarlo contra un directorio
 * temporal; la real vive en los datos del usuario.
 */
public final class RecordStore {

    private final Path file;

    public RecordStore(Path file) {
        this.file = file;
    }

    /** El store de verdad: {@code ~/.local/share/juego/record}. */
    public static RecordStore defaults() {
        return new RecordStore(Path.of(System.getProperty("user.home"), ".local", "share", "juego", "record"));
    }

    /**
     * El récord guardado, o 0 si aún no hay ninguno. Un fichero ilegible o
     * corrupto también vale 0: el récord no puede romper el arranque.
     */
    public int load() {
        try {
            return Integer.parseInt(Files.readString(file).trim());
        } catch (IOException e) {
            return 0;
        } catch (NumberFormatException e) {
            System.err.println("Récord ilegible en " + file + ": se empieza de cero.");
            return 0;
        }
    }

    /** Guarda el récord, creando el directorio si todavía no existe. */
    public void save(int record) {
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            Files.writeString(file, record + "\n");
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo guardar el récord en " + file, e);
        }
    }
}