package juego.core;

import java.awt.Graphics2D;
import java.time.Duration;

import juego.input.Action;
import juego.input.DeviceType;
import juego.input.Input;
import juego.input.Keyboard;
import juego.ui.GameOverScreen;
import juego.ui.MenuScreen;
import juego.world.World;

/**
 * Corazón del juego: la máquina de estados de la partida completa
 * (menú → jugando → fin) y el bucle principal que reparte el trabajo de
 * cada vuelta en dos fases.
 * <ul>
 *   <li>{@link #update()}: avanza la lógica (movimiento, colisiones...).</li>
 *   <li>{@link #render(Graphics2D)}: dibuja el estado actual en pantalla.</li>
 * </ul>
 * El juego arranca en el menú de entrada y cada partida empieza con un
 * {@link World} nuevo.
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
    /** Duración de un paso en segundos: lo que avanza la lógica en cada update. */
    private static final double SECONDS_PER_UPDATE = 1.0 / UPDATES_PER_SECOND;

    /**
     * Retraso máximo que intentamos recuperar. Sin este límite, tras una
     * pausa larga (un punto de ruptura del depurador, por ejemplo) el juego
     * haría cientos de actualizaciones seguidas para ponerse al día.
     */
    private static final long MAX_LAG = NANOS_PER_UPDATE * 5;

    /** Estados de la sesión completa: el juego empieza en el menú. */
    private enum State { MENU, PLAYING, GAMEOVER }

    private final Keyboard keyboard = new Keyboard();
    private final Input input = new Input(keyboard);
    private final RecordStore records = RecordStore.defaults();
    private final MenuScreen menu = new MenuScreen(WIDTH, HEIGHT);
    private final Window window;

    /** Rondas máximas alcanzadas en cualquier partida de siempre. */
    private int record;

    /** Solo existe mientras se juega o se muestra el fin de esa partida. */
    private World world;
    private GameOverScreen gameOver;
    private State state = State.MENU;

    // volatile: se escribe desde el hilo de Swing (al cerrar la ventana) y se
    // lee desde el hilo del bucle. Sin volatile, el bucle podría no enterarse.
    private volatile boolean running;

    public Game() {
        window = new Window(TITLE, WIDTH, HEIGHT, keyboard, this::stop);
        record = records.load(); // El récord se muestra ya en el menú.
        menu.setRecord(record);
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

    /** Avanza la lógica del estado actual un paso fijo. */
    private void update() {
        input.poll();
        switch (state) {
            case MENU -> updateMenu();
            case PLAYING -> updatePlaying();
            case GAMEOVER -> updateGameOver();
        }
    }

    /** El menú decide: «Jugar» empieza una partida nueva; «Salir», termina el juego. */
    private void updateMenu() {
        MenuScreen.Result result = menu.update(input, keyboard, SECONDS_PER_UPDATE);
        if (result == MenuScreen.Result.PLAY) {
            startGame();
        } else if (result == MenuScreen.Result.QUIT) {
            stop();
        }
    }

    private void updatePlaying() {
        if (input.wasPressed(Action.EXIT)) {
            state = State.MENU; // ESC vuelve al menú; desde el menú se sale.
            return;
        }
        tryJoinSecondPlayer();
        world.update(input, SECONDS_PER_UPDATE);
        if (world.allPlayersDead()) {
            enterGameOver();
        }
    }

    /**
     * Coop drop-in: habiendo un segundo mando conectado, cualquier botón de
     * cara (A/B/X/Y) del segundo mando mete al jugador 2 en la partida en
     * curso, con su propio mando.
     */
    private void tryJoinSecondPlayer() {
        if (world.hasSecondPlayer() || !input.hasSecondGamepad() || !input.secondGamepadFaceButtonPressed()) {
            return;
        }
        world.addSecondPlayer(input.secondPlayerInput());
    }

    private void updateGameOver() {
        GameOverScreen.Result result = gameOver.update(input, keyboard, SECONDS_PER_UPDATE);
        if (result == GameOverScreen.Result.RETRY) {
            startGame();
        } else if (result == GameOverScreen.Result.MENU) {
            state = State.MENU;
        }
    }

    /** Cada partida empieza con un mundo nuevo: sin restos de la anterior. */
    private void startGame() {
        world = new World(WIDTH, HEIGHT);
        state = State.PLAYING;
    }

    private void enterGameOver() {
        int reached = world.getRound(); // La ronda en la que cayó es la alcanzada.
        if (reached > record) {
            record = reached;
            records.save(record);
        }
        // Se sobreviven las rondas completadas: la última no se llegó a cerrar.
        gameOver = new GameOverScreen(WIDTH, HEIGHT, reached - 1, record);
        menu.setRecord(record);
        state = State.GAMEOVER;
    }

    /** Dibuja el estado actual. No debe cambiar nada del juego, solo pintarlo. */
    private void render(Graphics2D g) {
        DeviceType device = input.getActiveDevice();
        switch (state) {
            case MENU -> menu.render(g, device);
            case PLAYING -> world.render(g, device);
            case GAMEOVER -> gameOver.render(g, device);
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