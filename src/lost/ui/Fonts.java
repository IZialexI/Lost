package lost.ui;

import java.awt.Font;
import java.awt.FontFormatException;
import java.io.IOException;
import java.io.InputStream;

/**
 * Las tipografías del juego, cargadas una vez de {@code res/fuentes/}:
 * «Press Start 2P» solo para títulos y «Jersey 10» para todo lo demás.
 * <p>
 * Si un fichero falta o está roto se avisa por {@code System.err} y se usa
 * una fuente de reserva del sistema: los menús se ven feos, pero el juego
 * sigue en pie. Los créditos de cada fuente están en
 * {@code res/fuentes/CREDITOS.md}.
 */
public final class Fonts {

    private static final Font TITLE = load("fuentes/PressStart2P-Regular.ttf");
    private static final Font TEXT = load("fuentes/Jersey10-Regular.ttf");

    private Fonts() {
        // Solo métodos estáticos.
    }

    /** Fuente de títulos (ancha mucho: los títulos largos miden antes de usarla). */
    public static Font title(float size) {
        return TITLE.deriveFont(size);
    }

    /** Fuente del resto del texto: estrecha y pequeña, pide tamaños generosos. */
    public static Font text(float size) {
        return TEXT.deriveFont(size);
    }

    /** ¿Estas dos fuentes cubren todo el texto? Si no, {@link java.awt.Font#canDisplayUpTo} dice dónde falta un glifo. */
    public static boolean covers(Font font, String text) {
        return font.canDisplayUpTo(text) == -1;
    }

    private static Font load(String path) {
        try (InputStream in = Fonts.class.getResourceAsStream("/" + path)) {
            if (in == null) {
                throw new IOException("no existe en el classpath");
            }
            return Font.createFont(Font.TRUETYPE_FONT, in);
        } catch (FontFormatException | IOException e) {
            System.err.println("Fuentes: no se pudo cargar «" + path + "» (" + e.getMessage() + "); se usa la de reserva.");
            return new Font(Font.SANS_SERIF, Font.PLAIN, 1);
        }
    }
}