package lost.core;

import java.awt.Canvas;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferStrategy;
import java.awt.image.BufferedImage;
import java.lang.reflect.InvocationTargetException;
import java.util.function.Consumer;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;

import lost.input.Keyboard;

/**
 * Ventana del juego. Dibuja con <em>renderizado activo</em>: en lugar de
 * esperar a que Swing decida cuándo repintar, el bucle del juego pinta cada
 * fotograma cuando le toca.
 * <p>
 * El juego dibuja siempre en un lienzo del mismo tamaño y aquí se amplía a lo
 * que mida la ventana, sin deformarlo: si la pantalla no tiene la misma
 * proporción, sobran franjas negras. Empieza a pantalla completa y F11 la
 * quita y la pone.
 */
public class Window {

    private static final int FULLSCREEN_KEY = KeyEvent.VK_F11;
    /**
     * En Windows basta una ventana sin marco del tamaño de la pantalla: tapa la
     * barra de tareas y se sale de ella con Alt+Tab sin parpadeos. En Linux,
     * además, hay que pedirle al escritorio el modo de pantalla completa.
     */
    private static final boolean IS_WINDOWS = System.getProperty("os.name").startsWith("Windows");
    /** Una imagen vacía: es la forma de no ver el cursor. */
    private static final Cursor INVISIBLE_CURSOR = Toolkit.getDefaultToolkit().createCustomCursor(
            new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), new Point(), "invisible");

    /** Tamaño del lienzo en el que dibuja el juego. */
    private final int width;
    private final int height;
    private final JFrame frame;
    private final Canvas canvas;
    /** Se crea de nuevo en cada cambio de modo: pertenece a la ventana que había. */
    private BufferStrategy buffer;
    private boolean fullscreen;

    // volatile: se pide desde el hilo de Swing y se atiende en el del bucle.
    private volatile boolean toggleRequested;

    /**
     * @param onClose qué hacer cuando el usuario cierra la ventana con la X.
     *                La ventana no se cierra sola: avisa al juego para que
     *                termine su bucle de forma ordenada.
     */
    public Window(String title, int width, int height, Keyboard keyboard, Runnable onClose) {
        this.width = width;
        this.height = height;
        canvas = new Canvas();
        canvas.setPreferredSize(new Dimension(width, height));
        canvas.setIgnoreRepaint(true); // Pintamos nosotros, no Swing.
        // Tab dispara el menú de enemigos (Action.ENEMY_MENU): sin esto, Swing se
        // lo queda para mover el foco entre componentes y la tecla no llegaría al juego.
        canvas.setFocusTraversalKeysEnabled(false);
        canvas.addKeyListener(keyboard);
        canvas.addKeyListener(new KeyAdapter() {
            @Override
            public void keyReleased(KeyEvent e) {
                // Al soltar y no al pulsar: la tecla mantenida se repite, y la
                // ventana estaría cambiando de modo sin parar.
                if (e.getKeyCode() == FULLSCREEN_KEY) {
                    toggleFullscreen();
                }
            }
        });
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
        frame.getContentPane().setBackground(Color.BLACK);
        frame.add(canvas);
        show(true);
    }

    public boolean isFullscreen() {
        return fullscreen;
    }

    /**
     * Pide pasar de pantalla completa a ventana, o al revés. El cambio se hace
     * antes del siguiente fotograma: a mitad de uno se quedaría sin búfer.
     */
    public void toggleFullscreen() {
        toggleRequested = true;
    }

    /** Muestra la ventana en ese modo. Se llama en el hilo de Swing. */
    private void show(boolean full) {
        fullscreen = full;
        GraphicsConfiguration screen = frame.getGraphicsConfiguration(); // La pantalla en la que está.
        GraphicsDevice device = screen.getDevice();
        if (device.getFullScreenWindow() == frame) {
            device.setFullScreenWindow(null);
        }
        frame.dispose(); // El marco solo se puede quitar o poner con la ventana cerrada.
        frame.setUndecorated(full);
        if (full) {
            frame.setBounds(screen.getBounds());
            if (!IS_WINDOWS) {
                device.setFullScreenWindow(frame);
            }
        } else {
            frame.pack(); // Ajusta el marco al tamaño del lienzo.
            frame.setLocationRelativeTo(null); // Centrada en la pantalla.
        }
        // El ratón no apunta a nada: a pantalla completa, el cursor solo estorba.
        canvas.setCursor(full ? INVISIBLE_CURSOR : Cursor.getDefaultCursor());
        frame.setVisible(true);

        // Doble búfer: se dibuja en una imagen oculta y luego se muestra de
        // golpe, así no se ve el fotograma a medio pintar (parpadeo).
        // Solo puede crearse cuando la ventana ya es visible.
        canvas.createBufferStrategy(2);
        buffer = canvas.getBufferStrategy();
        canvas.requestFocus();
    }

    /** Cambia de modo en el hilo de Swing y espera a que termine. */
    private void applyToggle() {
        toggleRequested = false;
        try {
            SwingUtilities.invokeAndWait(() -> show(!fullscreen));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("No se pudo cambiar el modo de la ventana", e.getCause());
        }
    }

    /**
     * Dibuja un fotograma completo.
     *
     * @param painter código que pinta el fotograma sobre el {@link Graphics2D}.
     */
    public void render(Consumer<Graphics2D> painter) {
        if (toggleRequested) {
            applyToggle();
        }
        // Los dos bucles son el patrón recomendado por Java: el sistema puede
        // perder o restaurar la memoria del búfer en cualquier momento, y en
        // ese caso hay que repetir el dibujo.
        do {
            do {
                Graphics2D g = (Graphics2D) buffer.getDrawGraphics();
                // Suaviza los bordes de formas y texto (antialiasing).
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                fitToWindow(g);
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

    /** Amplía el lienzo todo lo que quepa sin deformarse, lo centra y deja en negro lo que sobra. */
    private void fitToWindow(Graphics2D g) {
        int windowWidth = canvas.getWidth();
        int windowHeight = canvas.getHeight();
        g.setColor(Color.BLACK);
        g.fillRect(0, 0, windowWidth, windowHeight);
        double scale = Math.min((double) windowWidth / width, (double) windowHeight / height);
        g.translate((windowWidth - width * scale) / 2, (windowHeight - height * scale) / 2);
        g.scale(scale, scale);
        g.clipRect(0, 0, width, height); // Que nada asome por las franjas.
    }

    /** Cierra la ventana. Se hace en el hilo de Swing, como exige la librería. */
    public void close() {
        SwingUtilities.invokeLater(frame::dispose);
    }
}
