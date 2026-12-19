package lost.core;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * El nombre de la última pantalla jugada (el fichero del nivel, sin
 * extensión), para que el fondo de los menús sea donde dejaron los jugadores.
 * Mismo estilo que {@link OptionsStore}: un fichero de texto único en los
 * datos del usuario. Un fichero que falte, esté vacío o no parezca un nombre
 * de nivel no rompe nada: {@link #load} devuelve null y quien lo usa decide la
 * reserva.
 */
public final class LastLevelStore {

    private final Path file;

    public LastLevelStore(Path file) {
        this.file = file;
    }

    /** El store de verdad: {@code ~/.local/share/lost/ultima}. */
    public static LastLevelStore defaults() {
        return new LastLevelStore(Path.of(System.getProperty("user.home"), ".local", "share", "lost", "ultima"));
    }

    /** El nombre guardado, o null si no hay fichero, está vacío o no parece un nombre de nivel. */
    public String load() {
        try {
            String line = Files.readString(file).trim();
            boolean malformado = line.isEmpty() || line.indexOf('/') >= 0 || line.indexOf(File.separatorChar) >= 0
                    || line.indexOf('\n') >= 0 || line.contains("..");
            return malformado ? null : line;
        } catch (IOException e) {
            return null; // Falta o ilegible: la reserva la pone quien pregunta.
        }
    }

    /**
     * Guarda el nombre, creando el directorio si hace falta. Si no se puede,
     * solo avisa: el fondo de los menús no vale para tirar una partida.
     */
    public void save(String levelFile) {
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            Files.writeString(file, levelFile + System.lineSeparator());
        } catch (IOException e) {
            System.err.println("UltimaPantalla: no se pudo guardar en " + file + " (" + e.getMessage() + ").");
        }
    }
}