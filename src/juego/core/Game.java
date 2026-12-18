package juego.core;

import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.time.Duration;

import juego.audio.Mixer;
import juego.audio.Sound;
import juego.input.Action;
import juego.input.DeviceType;
import juego.input.Input;
import juego.input.Keyboard;
import juego.level.LevelParser;
import juego.ui.ControlsScreen;
import juego.ui.DemoEndScreen;
import juego.ui.GameOverScreen;
import juego.ui.InputTestScreen;
import juego.ui.MenuScreen;
import juego.ui.OptionsScreen;
import juego.ui.PauseScreen;
import juego.ui.StoryOverScreen;
import juego.world.GameOptions;
import juego.world.World;

/**
 * Corazón del juego: la máquina de estados de la partida completa
 * (menú → opciones → jugando → pausa → fin) y el bucle principal que reparte el trabajo de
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

    /**
     * Estados de la sesión completa: el juego empieza en el menú. Cada pantalla
     * es una clase de {@code juego.ui}; aquí solo se decide a cuál se pasa.
     */
    private enum State { MENU, OPTIONS, CONTROLS, INPUT_TEST, PLAYING, PAUSED, GAMEOVER, STORY_OVER, DEMO_END }

    /** Primera pantalla de Historia; las demás se encadenan con «siguiente» en cada fichero. */
    private static final String FIRST_STORY_LEVEL = "pantalla1";
    /** Variable de entorno para probar: Historia empieza en esa pantalla (nombre del fichero, sin extensión). */
    private static final String LEVEL_VARIABLE = "JUEGO_PANTALLA";

    private final Keyboard keyboard = new Keyboard();
    private final Input input = new Input(keyboard);
    private final Mixer mixer = new Mixer();
    private final RecordStore records = RecordStore.defaults();
    private final BindingsStore bindings = BindingsStore.defaults();
    private final OptionsStore optionsStore = OptionsStore.defaults();
    private final MenuScreen menu = new MenuScreen(WIDTH, HEIGHT, mixer);
    private final Window window;

    /** Rondas máximas alcanzadas en cualquier partida de siempre. */
    private int record;

    /** Solo existe mientras se juega o se muestra el fin de esa partida. */
    private World world;
    /** Qué enseñar cuando caen todos: lo decide el modo de juego al empezar la partida. */
    private Runnable endScreen;
    private GameOverScreen gameOver;
    private StoryOverScreen storyOver;
    private DemoEndScreen demoEnd;
    /** Pantalla de Historia en juego, para reintentarla desde su punto de control. */
    private String storyLevel;
    /** Pantallas que se crean al abrirlas, para que empiecen sin selección ni cuentas a medias. */
    private PauseScreen pause;
    private OptionsScreen options;
    private ControlsScreen controls;
    private InputTestScreen inputTest;
    /** Desde dónde se abrieron las opciones (menú o pausa): a donde se vuelve con «Volver». */
    private State optionsReturn = State.MENU;
    private State state = State.MENU;

    // volatile: se escribe desde el hilo de Swing (al cerrar la ventana) y se
    // lee desde el hilo del bucle. Sin volatile, el bucle podría no enterarse.
    private volatile boolean running;

    public Game() {
        window = new Window(TITLE, WIDTH, HEIGHT, keyboard, this::stop);
        record = records.load(); // El récord se muestra ya en el menú.
        menu.setRecord(record);
        bindings.load(); // Los controles guardados, si los hay; si no, los predeterminados.
        optionsStore.load(); // Opciones guardadas (sangre...).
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
        mixer.start();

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
        mixer.stop();
        window.close();
    }

    /** Avanza la lógica del estado actual un paso fijo. */
    private void update() {
        input.poll();
        if (state != State.INPUT_TEST && input.wasPressed(Action.EXIT)) {
            // Esc / Start abre la pausa o vuelve atrás: suena como confirmar. En la
            // prueba de entrada no hace nada hasta mantenerlo.
            mixer.play(Sound.PARRY);
        }
        switch (state) {
            case MENU -> updateMenu();
            case OPTIONS -> updateOptions();
            case CONTROLS -> updateControls();
            case INPUT_TEST -> updateInputTest();
            case PLAYING -> updatePlaying();
            case PAUSED -> updatePaused();
            case GAMEOVER -> updateGameOver();
            case STORY_OVER -> updateStoryOver();
            case DEMO_END -> updateDemoEnd();
        }
        // Solo jugando: en la pausa los menús suenan normales aunque el mundo esté a cámara lenta.
        mixer.setSpeed(state == State.PLAYING ? world.soundSpeed() : 1);
    }

    /** El menú decide: «Supervivencia» empieza una partida; «Opciones» las abre; «Salir» termina el juego. */
    private void updateMenu() {
        switch (menu.update(input, keyboard, SECONDS_PER_UPDATE)) {
            case STORY -> startStory(firstStoryLevel(System.getenv(LEVEL_VARIABLE)), 0);
            case SURVIVAL -> startSurvival();
            case OPTIONS -> openOptions(State.MENU);
            case QUIT -> stop();
            case NONE -> {
            }
        }
    }

    private void openOptions(State from) {
        optionsReturn = from;
        options = new OptionsScreen(WIDTH, HEIGHT, mixer);
        state = State.OPTIONS;
    }

    private void updateOptions() {
        switch (options.update(input, keyboard, SECONDS_PER_UPDATE)) {
            case INPUT_TEST -> {
                inputTest = new InputTestScreen(WIDTH, HEIGHT);
                state = State.INPUT_TEST;
            }
            case CONTROLS -> {
                // Cada cambio se guarda en el acto: si se sale de la pantalla,
                // la configuración no se puede perder.
                controls = new ControlsScreen(WIDTH, HEIGHT, mixer, bindings::save);
                state = State.CONTROLS;
            }
            case FULLSCREEN -> window.toggleFullscreen();
            case BLOOD -> {
                GameOptions.setBlood(!GameOptions.blood());
                optionsStore.save();
            }
            case BACK -> state = optionsReturn;
            case NONE -> {
            }
        }
    }

    private void updateControls() {
        if (controls.update(input, keyboard, SECONDS_PER_UPDATE) == ControlsScreen.Result.BACK) {
            state = State.OPTIONS;
        }
    }

    private void updateInputTest() {
        if (inputTest.update(input, SECONDS_PER_UPDATE)) {
            mixer.play(Sound.PARRY);
            state = State.OPTIONS; // Tras mantener Salir 1 s se vuelve a las opciones.
        }
    }

    private void updatePlaying() {
        if (world.isCutscene() && keyboard.wasPressed(KeyEvent.VK_ENTER)) {
            world.skipCutscene(); // Intro también confirma en los menús; saltar y Start los mira la propia escena.
        }
        if (input.wasPressed(Action.EXIT) && !world.isCutscene()) {
            // Esc / Start de cualquier jugador: pausa. El mundo no se toca, así queda congelado.
            pause = new PauseScreen(WIDTH, HEIGHT, mixer);
            state = State.PAUSED;
            return;
        }
        tryJoinSecondPlayer();
        // En coop, el mando del jugador 2 deja de contar para el 1.
        world.update(world.hasSecondPlayer() ? input.firstPlayerInput() : input, SECONDS_PER_UPDATE);
        if (world.hasStopped()) {
            mixer.cut();
            endScreen.run();
        } else if (world.isComplete()) {
            finishStoryLevel();
        }
    }

    /** Pantalla de Historia terminada: la siguiente o, si era la última hecha, el fin de la demo. */
    private void finishStoryLevel() {
        String next = world.nextLevel();
        if (next != null) {
            startStory(next, 0);
            return;
        }
        mixer.cut();
        world = null;
        demoEnd = new DemoEndScreen(WIDTH, HEIGHT, mixer);
        state = State.DEMO_END;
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

    private void updatePaused() {
        switch (pause.update(input, keyboard, SECONDS_PER_UPDATE)) {
            case CONTINUE -> state = State.PLAYING;
            case OPTIONS -> openOptions(State.PAUSED);
            case MAIN_MENU -> {
                world = null; // Se abandona la partida.
                state = State.MENU;
            }
            case NONE -> {
            }
        }
    }

    private void updateGameOver() {
        GameOverScreen.Result result = gameOver.update(input, keyboard, SECONDS_PER_UPDATE);
        if (result == GameOverScreen.Result.RETRY) {
            startSurvival();
        } else if (result == GameOverScreen.Result.MENU) {
            state = State.MENU;
        }
    }

    private void updateStoryOver() {
        StoryOverScreen.Result result = storyOver.update(input, keyboard, SECONDS_PER_UPDATE);
        if (result == StoryOverScreen.Result.RETRY) {
            startStory(storyLevel, world.checkpoint());
        } else if (result == StoryOverScreen.Result.MENU) {
            world = null;
            state = State.MENU;
        }
    }

    private void updateDemoEnd() {
        if (demoEnd.update(input, keyboard, SECONDS_PER_UPDATE)) {
            state = State.MENU;
        }
    }

    private void startSurvival() {
        startGame(new World(WIDTH, HEIGHT, mixer), this::showSurvivalEnd);
    }

    /** Empieza una pantalla de Historia desde un tramo (0, o el punto de control al reintentar). */
    private void startStory(String level, int checkpoint) {
        storyLevel = level;
        startGame(World.story(WIDTH, HEIGHT, level, checkpoint, mixer), this::showStoryEnd);
    }

    /**
     * Por dónde empieza Historia: la primera pantalla o, probando, la que diga
     * {@code JUEGO_PANTALLA}. Si no existe se avisa y se empieza por la
     * primera: un nombre mal escrito no debe tirar el juego al confirmar.
     */
    static String firstStoryLevel(String requested) {
        if (requested == null || requested.isBlank()) {
            return FIRST_STORY_LEVEL;
        }
        if (!LevelParser.exists(requested)) {
            System.err.println(LEVEL_VARIABLE + ": no existe la pantalla «" + requested + "»; se empieza por " + FIRST_STORY_LEVEL);
            return FIRST_STORY_LEVEL;
        }
        return requested;
    }

    /** Fin en Historia: reintentar desde el último punto de control o volver al menú. */
    private void showStoryEnd() {
        storyOver = new StoryOverScreen(WIDTH, HEIGHT, world.checkpointName(), mixer);
        state = State.STORY_OVER;
    }

    /**
     * Cada partida empieza con un mundo nuevo: sin restos de la anterior.
     *
     * @param endScreen pantalla del modo de juego para cuando caen todos.
     */
    private void startGame(World world, Runnable endScreen) {
        this.endScreen = endScreen;
        this.world = world;
        state = State.PLAYING;
    }

    /** Fin de Supervivencia: guarda el récord si se ha superado y enseña las rondas. */
    private void showSurvivalEnd() {
        int reached = world.getRound(); // La ronda en la que cayó es la alcanzada.
        if (reached > record) {
            record = reached;
            records.save(record);
        }
        // Se sobreviven las rondas completadas: la última no se llegó a cerrar.
        gameOver = new GameOverScreen(WIDTH, HEIGHT, reached - 1, record, mixer);
        menu.setRecord(record);
        state = State.GAMEOVER;
    }

    /** Dibuja el estado actual. No debe cambiar nada del juego, solo pintarlo. */
    private void render(Graphics2D g) {
        DeviceType device = input.getActiveDevice();
        switch (state) {
            case MENU -> menu.render(g, device);
            case OPTIONS -> options.render(g, device, window.isFullscreen(), GameOptions.blood());
            case CONTROLS -> controls.render(g, device);
            case INPUT_TEST -> inputTest.render(g, device, input.deviceStates());
            case PLAYING -> world.render(g, device);
            case PAUSED -> {
                world.render(g, device);
                pause.render(g, device);
            }
            case GAMEOVER -> gameOver.render(g, device);
            case STORY_OVER -> storyOver.render(g, device);
            case DEMO_END -> demoEnd.render(g, device);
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