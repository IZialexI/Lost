package juego.core;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.time.Duration;

import juego.input.Action;
import juego.input.DeviceType;
import juego.input.Input;
import juego.input.Keyboard;
import juego.ui.Glyphs;

/**
 * Corazón del juego: contiene el bucle principal y reparte el trabajo de
 * cada vuelta en dos fases.
 * <ul>
 *   <li>{@link #update()}: avanza la lógica (movimiento, colisiones...).</li>
 *   <li>{@link #render(Graphics2D)}: dibuja el estado actual en pantalla.</li>
 * </ul>
 */
public final class Game implements Runnable {

    public static final String TITLE = "JUEGO";
    public static final int WIDTH = 1280;
    public static final int HEIGHT = 720;

    /**
     * La lógica se actualiza un número fijo de veces por segundo. Así el juego
     * va a la misma velocidad en cualquier ordenador, sea rápido o lento.
     */
    private static final int UPDATES_PER_SECOND = 60;
    private static final long NANOS_PER_UPDATE = 1_000_000_000L / UPDATES_PER_SECOND;

    /**
     * Retraso máximo que intentamos recuperar. Sin este límite, tras una
     * pausa larga (un punto de ruptura del depurador, por ejemplo) el juego
     * haría cientos de actualizaciones seguidas para ponerse al día.
     */
    private static final long MAX_LAG = NANOS_PER_UPDATE * 5;

    private static final Color BACKGROUND = new Color(20, 20, 30);
    private static final Color TEXT = new Color(235, 235, 235);

    private final Keyboard keyboard = new Keyboard();
    private final Input input = new Input(keyboard);
    private final Window window;

    // volatile: se escribe desde el hilo de Swing (al cerrar la ventana) y se
    // lee desde el hilo del bucle. Sin volatile, el bucle podría no enterarse.
    private volatile boolean running;

    public Game() {
        window = new Window(TITLE, WIDTH, HEIGHT, keyboard, this::stop);
    }

    /** Arranca el bucle en un hilo propio para no bloquear el de Swing. */
    public void start() {
        running = true;
        new Thread(this, "game-loop").start();
    }

    /** Pide que el bucle termine al acabar la vuelta en curso. */
    public void stop() {
        running = false;
    }

    /**
     * Bucle de paso fijo. Se acumula el tiempo real transcurrido en
     * {@code lag} y se gasta en trozos exactos de {@link #NANOS_PER_UPDATE}:
     * una actualización por trozo. Después se dibuja y se duerme hasta que
     * toque la siguiente actualización, para no gastar CPU de más.
     */
    @Override
    public void run() {
        // SDL se arranca aquí y no en el constructor: debe usarse siempre
        // desde el mismo hilo, y este es el hilo del bucle.
        input.start();

        long previous = System.nanoTime();
        long lag = 0;

        while (running) {
            long now = System.nanoTime();
            lag = Math.min(lag + (now - previous), MAX_LAG);
            previous = now;

            while (lag >= NANOS_PER_UPDATE) {
                update();
                lag -= NANOS_PER_UPDATE;
            }

            window.render(this::render);
            sleep(NANOS_PER_UPDATE - lag);
        }

        input.stop();
        window.close();
    }

    /** Avanza la lógica del juego un paso fijo. */
    private void update() {
        input.poll();

        // Mientras no haya menús, "Atrás" en la pantalla principal es salir.
        if (input.wasPressed(Action.BACK)) {
            stop();
        }
    }

    /** Dibuja el estado actual. No debe cambiar nada del juego, solo pintarlo. */
    private void render(Graphics2D g) {
        g.setColor(BACKGROUND);
        g.fillRect(0, 0, WIDTH, HEIGHT);

        // Pantalla de prueba de la entrada: cambia sola al usar otro dispositivo.
        DeviceType device = input.getActiveDevice();
        g.setColor(TEXT);
        g.setFont(g.getFont().deriveFont(Font.PLAIN, 28f));
        g.drawString("Dispositivo: " + device.getLabel(), 40, 60);

        int x = 40;
        for (Action action : Action.values()) {
            x += Glyphs.drawPrompt(g, action, device, x, 90, 48) + 40;
        }
    }

    private void sleep(long nanos) {
        if (nanos <= 0) {
            return;
        }
        try {
            Thread.sleep(Duration.ofNanos(nanos));
        } catch (InterruptedException e) {
            // Si alguien interrumpe el hilo, lo tomamos como orden de parar.
            Thread.currentThread().interrupt();
            stop();
        }
    }
}
