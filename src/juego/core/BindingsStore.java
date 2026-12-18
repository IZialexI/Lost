package juego.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import juego.input.Action;
import juego.input.Bindings;
import juego.input.Button;

/**
 * La asignación de controles del jugador, guardada como {@code Properties}
 * (una línea por acción: {@code ATTACK.key=...} y {@code ATTACK.button=...}).
 * La ruta se inyecta para poder probarla contra un fichero temporal; la real
 * vive en los datos del usuario, al lado del récord.
 * <p>
 * Un fichero que falte o esté corrupto no puede romper el arranque: se queda
 * con los valores por defecto. Sí avisa de lo que no entiende, porque
 * entonces conviene saberlo.
 */
public final class BindingsStore {

    private final Path file;

    public BindingsStore(Path file) {
        this.file = file;
    }

    /** El store de verdad: {@code ~/.local/share/juego/controles}. */
    public static BindingsStore defaults() {
        return new BindingsStore(Path.of(System.getProperty("user.home"), ".local", "share", "juego", "controles"));
    }

    /**
     * Aplica el fichero a {@link Bindings}. Si falta o no se puede leer, deja
     * los valores por defecto; cada línea con un valor que no se entiende se
     * ignora (y se avisa) sin perder el resto.
     */
    public void load() {
        Bindings.resetDefaults();
        Properties props = new Properties();
        try (var reader = Files.newBufferedReader(file)) {
            props.load(reader);
        } catch (IOException e) {
            return; // Sin fichero (o ilegible): controles por defecto, sin falla.
        } catch (IllegalArgumentException e) {
            System.err.println("Controles corruptos en " + file + ": se usan los predeterminados.");
            return;
        }
        for (Action action : Action.values()) {
            String key = props.getProperty(action.name() + ".key");
            if (key != null) {
                try {
                    Bindings.setKey(action, Integer.parseInt(key.trim()));
                } catch (NumberFormatException e) {
                    System.err.println("Tecla desconocida de " + action + " en " + file + ": se ignora.");
                }
            }
            String button = props.getProperty(action.name() + ".button");
            if (button != null) {
                try {
                    Bindings.setButton(action, Button.valueOf(button.trim()));
                } catch (IllegalArgumentException e) {
                    System.err.println("Botón desconocido de " + action + " en " + file + ": se ignora.");
                }
            }
        }
    }

    /** Guarda toda la asignación actual, creando el directorio si hace falta. */
    public void save() {
        Properties props = new Properties();
        for (Action action : Action.values()) {
            props.setProperty(action.name() + ".key", String.valueOf(Bindings.keyOf(action)));
            props.setProperty(action.name() + ".button", Bindings.buttonOf(action).name());
        }
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            try (var writer = Files.newBufferedWriter(file)) {
                props.store(writer, "Controles de JUEGO");
            }
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudieron guardar los controles en " + file, e);
        }
    }
}