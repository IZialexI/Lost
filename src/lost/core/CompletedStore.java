package lost.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Properties;
import java.util.Set;

/**
 * Qué pantallas de Historia se han terminado, en un fichero aparte del de la
 * partida ({@link ProgressStore}): «Nueva partida» y el fin de la demo no lo
 * tocan, así el selector siempre sabe qué se ha completado aunque la partida
 * se haya borrado. Mismo estilo que {@link ProgressStore}: la ruta se
 * inyecta para probarlo con un fichero temporal y ningún método lanza — un
 * disco lleno o un fichero corrupto no pueden tirar el menú: {@link #load()}
 * devuelve el conjunto vacío y {@link #add} avisa por {@code System.err} y
 * sigue.
 */
public final class CompletedStore {

    private final Path file;

    public CompletedStore(Path file) {
        this.file = file;
    }

    /** El store de verdad: {@code ~/.local/share/lost/terminadas}. */
    public static CompletedStore defaults() {
        return new CompletedStore(Path.of(System.getProperty("user.home"), ".local", "share", "lost", "terminadas"));
    }

    /**
     * Las pantallas terminadas, o el conjunto vacío si no hay fichero o está
     * corrupto: entonces se empieza sin ninguna. Nunca lanza.
     */
    public Set<String> load() {
        Properties props = new Properties();
        try (var reader = Files.newBufferedReader(file)) {
            props.load(reader);
        } catch (IOException | IllegalArgumentException e) {
            return Set.of(); // Sin fichero o corrupto: ninguna terminada.
        }
        return new LinkedHashSet<>(props.stringPropertyNames());
    }

    /**
     * Marca una pantalla como terminada y guarda al momento (cada final de
     * pantalla cuenta, hasta el de la demo). Si la escritura falla se avisa y
     * se sigue: un fallo de disco no puede tirar el fin de la pantalla.
     */
    public void add(String level) {
        Set<String> levels = new LinkedHashSet<>(load()); // Copia: load() puede devolver un conjunto inmutable.
        levels.add(level);
        Properties props = new Properties();
        for (String name : levels) {
            props.setProperty(name, "1"); // El nombre de la pantalla basta como clave; el valor no importa.
        }
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            try (var writer = Files.newBufferedWriter(file)) {
                props.store(writer, "Pantallas terminadas de Historia de Lost");
            }
        } catch (IOException e) {
            System.err.println("No se pudo guardar las pantallas terminadas en " + file + ": " + e.getMessage());
        }
    }
}