package juego.core;

import java.awt.Canvas;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferStrategy;
import java.util.function.Consumer;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;

import juego.input.Keyboard;

/**
 * Ventana del juego. Dibuja con <em>renderizado activo</em>: en lugar de
 * esperar a que Swing decida cuándo repintar, el bucle del juego pinta cada
 * fotograma cuando le toca.
 */
public class Window {

    private final JFrame frame;
    private final Canvas canvas;
    private final BufferStrategy buffer;

    /**
     * @param onClose qué hacer cuando el usuario cierra la ventana con la X.
     *                La ventana no se cierra sola: avisa al juego para que
     *                termine su bucle de forma ordenada.
     */
    public Window(String title, int width, int height, Keyboard keyboard, Runnable onClose) {
        canvas = new Canvas();
        canvas.setPreferredSize(new Dimension(width, height));
        canvas.setIgnoreRepaint(true); // Pintamos nosotros, no Swing.
        canvas.addKeyListener(keyboard);
        canvas.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                keyboard.setMouseButton(e.getButton(), true);
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                keyboard.setMouseButton(e.getButton(), false);
            }
        });
        canvas.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                // Al cambiar de ventana no llega el "tecla soltada": sin esto,
                // una tecla pulsada se quedaría pulsada para siempre.
                keyboard.releaseAll();
            }
        });

        frame = new JFrame(title);
        frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                onClose.run();
            }
        });
        frame.setResizable(false);
        frame.add(canvas);
        frame.pack(); // Ajusta el marco al tamaño del lienzo.
        frame.setLocationRelativeTo(null); // Centrada en la pantalla.
        frame.setVisible(true);

        // Doble búfer: se dibuja en una imagen oculta y luego se muestra de
        // golpe, así no se ve el fotograma a medio pintar (parpadeo).
        // Solo puede crearse cuando la ventana ya es visible.
        canvas.createBufferStrategy(2);
        buffer = canvas.getBufferStrategy();
        canvas.requestFocus();
    }

    /**
     * Dibuja un fotograma completo.
     *
     * @param painter código que pinta el fotograma sobre el {@link Graphics2D}.
     */
    public void render(Consumer<Graphics2D> painter) {
        // Los dos bucles son el patrón recomendado por Java: el sistema puede
        // perder o restaurar la memoria del búfer en cualquier momento, y en
        // ese caso hay que repetir el dibujo.
        do {
            do {
                Graphics2D g = (Graphics2D) buffer.getDrawGraphics();
                // Suaviza los bordes de formas y texto (antialiasing).
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                try {
                    painter.accept(g);
                } finally {
                    g.dispose(); // Libera recursos del sistema gráfico.
                }
            } while (buffer.contentsRestored());
            buffer.show();
        } while (buffer.contentsLost());

        // En Linux, sin esto el fotograma puede quedarse esperando en una
        // cola y el movimiento se ve a tirones.
        Toolkit.getDefaultToolkit().sync();
    }

    /** Cierra la ventana. Se hace en el hilo de Swing, como exige la librería. */
    public void close() {
        SwingUtilities.invokeLater(frame::dispose);
    }
}
