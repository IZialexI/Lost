package juego;

import javax.swing.SwingUtilities;

import juego.core.Game;

/**
 * Punto de entrada del programa.
 */
public class Main {

    public static void main(String[] args) {
        // Swing exige que las ventanas se creen en su propio hilo (el EDT,
        // Event Dispatch Thread). Desde ahí, el juego lanza después su hilo
        // de bucle, que es el que hace todo el trabajo.
        SwingUtilities.invokeLater(() -> new Game().start());
    }
}
