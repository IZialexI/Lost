package lost.core;

import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import lost.audio.Mixer;
import lost.audio.Sound;
import lost.input.Action;
import lost.input.DeviceType;
import lost.input.Input;
import lost.input.Keyboard;
import lost.input.PlayerInput;
import lost.level.Level;
import lost.level.LevelParser;
import lost.ui.ControlsScreen;
import lost.ui.DemoEndScreen;
import lost.ui.Fonts;
import lost.ui.GameOverScreen;
import lost.ui.InputTestScreen;
import lost.ui.LevelSelectScreen;
import lost.ui.MenuBackdrop;
import lost.ui.LevelTransition;
import lost.ui.MenuScreen;
import lost.ui.MenuTransition;
import lost.ui.OptionsScreen;
import lost.ui.PauseScreen;
import lost.ui.SoundScreen;
import lost.ui.StoryMenuScreen;
import lost.ui.StoryOverScreen;
import lost.ui.TrainingScreen;
import lost.world.GameOptions;
import lost.world.World;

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

    public static final String TITLE = "Lost";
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
     * es una clase de {@code lost.ui}; aquí solo se decide a cuál se pasa.
     */
    private enum State { MENU, OPTIONS, CONTROLS, INPUT_TEST, PLAYING, TRANSITION, PAUSED, GAMEOVER, STORY_OVER, DEMO_END,
            STORY_MENU, LEVEL_SELECT, TRAINING_MENU, SOUND }

    /** Primera pantalla de Historia; las demás se encadenan con «siguiente» en cada fichero. */
    private static final String FIRST_STORY_LEVEL = "pantalla1";
    /** Pista del título y los menús, en {@code res/musica/}. */
    private static final String MENU_MUSIC = "menu";
    /** Variable de entorno para probar: Historia empieza en esa pantalla (nombre del fichero, sin extensión). */
    private static final String LEVEL_VARIABLE = "LOST_PANTALLA";

    private final Keyboard keyboard = new Keyboard();
    private final Input input = new Input(keyboard);
    private final Mixer mixer = new Mixer();
    private final RecordStore records = RecordStore.defaults();
    private final BindingsStore bindings = BindingsStore.defaults();
    private final OptionsStore optionsStore = OptionsStore.defaults();
    private final ProgressStore progressStore = ProgressStore.defaults();
    /** Qué pantallas se han terminado: aparte de la partida, para que el selector las recuerde. */
    private final CompletedStore completedStore = CompletedStore.defaults();
    /** La última pantalla jugada: el fondo de los menús es esa pantalla al volver de una partida. */
    private final LastLevelStore lastLevelStore = LastLevelStore.defaults();
    /** El fondo en movimiento de todos los menús (la última pantalla jugada); lo avanza y lo pinta {@code Game}. */
    private MenuBackdrop backdrop;
    /** Transiciones cortas entre menús y hacia la partida (≤ 0,3 s, sin retrasar nunca la entrada). */
    private MenuTransition menuTransition = new MenuTransition();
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
    /** Con qué estado se entró a esa pantalla ({@code null}: de cero): al reintentar se vuelve a él. */
    private World.Carry storyEntry;
    /** El paso entre pantallas en curso (fundido, rótulo, fundido), o {@code null}. */
    private LevelTransition transition;
    /** Pantalla siguiente y estado que lleva, mientras el fundido a negro la tapa. */
    private String transitionTo;
    private World.Carry transitionCarry;
    /** Pantallas que se crean al abrirlas, para que empiecen sin selección ni cuentas a medias. */
    private PauseScreen pause;
    private OptionsScreen options;
    private ControlsScreen controls;
    private InputTestScreen inputTest;
    private SoundScreen soundScreen;
    /** Desde dónde se abrieron las opciones (menú o pausa): a donde se vuelve con «Volver». */
    private State optionsReturn = State.MENU;
    /** Pantallas de la cadena de Historia que se pueden elegir, con su etiqueta; se rellenan al abrir el menú de historia. */
    private List<String> storyLevelFiles;
    private List<String> storyLevelLabels;
    private StoryMenuScreen storyMenu;
    private LevelSelectScreen levelSelect;
    /** Menú de enemigos del Entrenamiento: se conserva entre reintentos para no perder las cantidades. */
    private TrainingScreen trainingScreen;
    /** Si la partida en curso es de Historia: en Supervivencia no hay progreso que guardar. */
    private boolean inStory;
    /** Si la partida en curso es de Entrenamiento: su botón de menú de enemigos solo funciona ahí. */
    private boolean inTraining;
    /** Punto de control guardado la última vez; el siguiente guardado es el que cambie respecto a este. */
    private int savedCheckpoint = -1;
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
        backdrop = new MenuBackdrop(lastLevel(), WIDTH, HEIGHT);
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

    /** La última pantalla jugada, o la primera si no hay registro o su fichero ya no existe. */
    private String lastLevel() {
        String file = lastLevelStore.load();
        return file != null && LevelParser.exists(file) ? file : FIRST_STORY_LEVEL;
    }

    /**
     * Se guarda al empezar cualquier partida (Historia, Supervivencia o
     * Entrenamiento): el fondo de los menús pasa a ser esa pantalla al volver.
     */
    private void rememberLevel(String levelFile) {
        lastLevelStore.save(levelFile);
        backdrop = new MenuBackdrop(levelFile, WIDTH, HEIGHT);
    }

    /** Los estados que se ven sobre el fondo de los menús. En la pausa y el menú de enemigos se ve la partida congelada debajo. */
    private boolean onBackdrop(State state) {
        return switch (state) {
            case MENU, STORY_MENU, LEVEL_SELECT, OPTIONS, CONTROLS, INPUT_TEST, SOUND, GAMEOVER, STORY_OVER, DEMO_END -> true;
            default -> false;
        };
    }

    /** Avanza la lógica del estado actual un paso fijo. */
    private void update() {
        input.poll();
        if (state != State.INPUT_TEST && input.wasPressed(Action.EXIT)) {
            // Esc / Start abre la pausa o vuelve atrás: suena como confirmar. En la
            // prueba de entrada no hace nada hasta mantenerlo.
            mixer.play(Sound.PARRY);
        }
        if (onBackdrop(state)) {
            backdrop.advance(SECONDS_PER_UPDATE); // El fondo se mueve en todos los menús, sin saltos entre ellos.
        }
        transitionFX().update(SECONDS_PER_UPDATE);
        State before = state;
        switch (state) {
            case MENU -> updateMenu();
            case OPTIONS -> updateOptions();
            case CONTROLS -> updateControls();
            case INPUT_TEST -> updateInputTest();
            case PLAYING -> updatePlaying();
            case TRAINING_MENU -> updateTrainingMenu();
            case SOUND -> updateSound();
            case TRANSITION -> updateTransition();
            case PAUSED -> updatePaused();
            case GAMEOVER -> updateGameOver();
            case STORY_OVER -> updateStoryOver();
            case DEMO_END -> updateDemoEnd();
            case STORY_MENU -> updateStoryMenu();
            case LEVEL_SELECT -> updateLevelSelect();
        }
        triggerMenuTransition(before, state);
        mixer.playMusic(currentMusic());
        mixer.duckMusic(state == State.PAUSED || state == State.TRAINING_MENU);
        // Solo jugando: en la pausa los menús suenan normales aunque el mundo esté a cámara lenta.
        mixer.setSpeed(state == State.PLAYING ? world.soundSpeed() : 1);
    }

    /** La pista de ahora: la de la pantalla en curso (también en sus pausas y finales) o, en los menús, la del título. */
    private String currentMusic() {
        boolean overGame = switch (state) {
            case PLAYING, TRANSITION, PAUSED, TRAINING_MENU, GAMEOVER, STORY_OVER -> true;
            case OPTIONS, CONTROLS, INPUT_TEST, SOUND -> optionsReturn == State.PAUSED;
            default -> false;
        };
        return overGame ? world.level().music() : MENU_MUSIC;
    }

    /** El menú decide: «Modo Historia» abre su menú (o entra directo, probando); «Supervivencia» empieza una partida; «Opciones» las abre; «Salir» termina el juego. */
    private void updateMenu() {
        switch (menu.update(input, keyboard, SECONDS_PER_UPDATE)) {
            case STORY -> {
                String requested = System.getenv(LEVEL_VARIABLE);
                if (requested != null && !requested.isBlank()) {
                    startStory(firstStoryLevel(requested), 0, null); // Probando: directo a esa pantalla.
                } else {
                    openStoryMenu();
                }
            }
            case SURVIVAL -> startSurvival();
            case TRAINING -> startTraining();
            case OPTIONS -> openOptions(State.MENU);
            case QUIT -> stop();
            case NONE -> {
            }
        }
    }

    /**
     * Abre el menú del Modo Historia. Aquí, no en cada fotograma, se calcula la
     * lista de pantallas siguiendo la cadena «siguiente» (sin repetir, por si un
     * fichero se apunta a sí mismo) y el texto de dónde se quedó la partida.
     */
    private void openStoryMenu() {
        storyLevelFiles = new ArrayList<>();
        storyLevelLabels = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        String file = FIRST_STORY_LEVEL;
        while (file != null && LevelParser.exists(file) && seen.add(file)) {
            Level level = LevelParser.load(file);
            storyLevelFiles.add(file);
            storyLevelLabels.add(storyLabel(level));
            file = level.next();
        }
        // load() ya garantiza que la pantalla guardada existe: cargarla para su etiqueta no falla.
        ProgressStore.Progress progress = progressStore.load();
        storyMenu = new StoryMenuScreen(WIDTH, HEIGHT, mixer,
                progress == null ? null : storyLabel(LevelParser.load(progress.level())));
        state = State.STORY_MENU;
    }

    /** Etiqueta de una pantalla en los menús: su nombre y, si lo tiene, su subtítulo. */
    private static String storyLabel(Level level) {
        return level.subtitle().isEmpty() ? level.name() : level.name() + " · " + level.subtitle();
    }

    private void updateStoryMenu() {
        switch (storyMenu.update(input, keyboard, SECONDS_PER_UPDATE)) {
            case CONTINUE -> {
                // El botón solo se puede confirmar con partida guardada; se vuelve a leer por si el fichero cambió.
                ProgressStore.Progress progress = progressStore.load();
                if (progress != null) {
                    startStory(progress.level(), progress.checkpoint(), null);
                }
            }
            case NEW_GAME -> {
                progressStore.clear(); // Empezar de cero manda sobre lo guardado.
                startStory(FIRST_STORY_LEVEL, 0, null);
            }
            case LEVEL_SELECT -> {
                // Solo se puede elegir una pantalla que ya se ha terminado alguna vez.
                Set<String> completed = completedStore.load();
                List<Boolean> unlocked = new ArrayList<>();
                for (String file : storyLevelFiles) {
                    unlocked.add(completed.contains(file));
                }
                levelSelect = new LevelSelectScreen(WIDTH, HEIGHT, mixer, storyLevelLabels, unlocked);
                state = State.LEVEL_SELECT;
            }
            case BACK -> state = State.MENU;
            case NONE -> {
            }
        }
    }

    private void updateLevelSelect() {
        int chosen = levelSelect.update(input, keyboard, SECONDS_PER_UPDATE);
        if (chosen >= 0) {
            startStory(storyLevelFiles.get(chosen), 0, null); // La pantalla elegida, de cero.
        } else if (chosen == LevelSelectScreen.BACK) {
            state = State.STORY_MENU;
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
            case SOUND -> {
                soundScreen = new SoundScreen(WIDTH, HEIGHT, mixer);
                state = State.SOUND;
            }
            case FULLSCREEN -> window.toggleFullscreen();
            case BLOOD -> {
                GameOptions.setBlood(!GameOptions.blood());
                optionsStore.save();
            }
            case VIBRATION -> {
                GameOptions.setVibration(!GameOptions.vibration());
                optionsStore.save();
                if (!GameOptions.vibration()) {
                    input.stopAll();
                }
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

    private void updateSound() {
        switch (soundScreen.update(input, keyboard, SECONDS_PER_UPDATE)) {
            case CHANGED -> optionsStore.save(); // En el acto, como los controles.
            case BACK -> state = State.OPTIONS;
            case NONE -> {
            }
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
        if (keyboard.wasPressed(KeyEvent.VK_F3)) {
            world.toggleHitboxDebug(); // Vista de depuración: pinta armas (.arma) y cuerpos (.cuerpo) sobre los sprites.
        }
        if (input.wasPressed(Action.EXIT) && !world.isCutscene()) {
            // Esc / Start de cualquier jugador: pausa. El mundo no se toca, así queda congelado.
            input.stopAll();
            pause = new PauseScreen(WIDTH, HEIGHT, mixer);
            state = State.PAUSED;
            return;
        }
        if (inTraining && input.wasPressed(Action.ENEMY_MENU)) {
            // El menú de enemigos solo existe en Entrenamiento; la partida queda congelada debajo.
            state = State.TRAINING_MENU;
            return;
        }
        advanceTransition();
        tryJoinSecondPlayer();
        // En coop, el mando del jugador 2 deja de contar para el 1.
        world.update(world.hasSecondPlayer() ? input.firstPlayerInput() : input, SECONDS_PER_UPDATE);
        saveStoryProgress();
        if (world.hasStopped()) {
            mixer.cut();
            endScreen.run();
        } else if (world.isComplete()) {
            finishStoryLevel();
        }
    }

    /**
     * Pantalla de Historia terminada: la siguiente (con fundido y rótulo) o, si era la última hecha o
     * su fichero no existe todavía, el fin de la demo.
     */
    private void finishStoryLevel() {
        completedStore.add(storyLevel); // Terminada, sea cual sea: vale para cualquier pantalla, también la última.
        String next = world.nextLevel();
        if (next != null && LevelParser.exists(next)) {
            transitionTo = next;
            transitionCarry = world.carry();
            transition = new LevelTransition(WIDTH, HEIGHT);
            state = State.TRANSITION;
            return;
        }
        mixer.cut();
        world = null;
        progressStore.clear(); // Fin de la demo: ya no hay partida que continuar.
        demoEnd = new DemoEndScreen(WIDTH, HEIGHT, mixer);
        state = State.DEMO_END;
    }

    /**
     * Fundido a negro con el mundo congelado; al empezar el rótulo, con todo tapado, se carga la pantalla
     * siguiente (con lo que traían los jugadores) y se pone su nombre. Cuando el rótulo acaba, se juega
     * ya mientras se funde desde negro ({@link #advanceTransition}).
     */
    private void updateTransition() {
        transition.update(SECONDS_PER_UPDATE);
        LevelTransition.Phase phase = transition.phase();
        if (phase == LevelTransition.Phase.FADE_OUT) {
            return;
        }
        if (transitionTo != null) {
            mixer.cut();
            LevelTransition running = transition;
            startStory(transitionTo, 0, transitionCarry);
            transition = running; // startStory limpia el fundido; este sigue.
            transition.setTitle(world.level().name(), world.level().subtitle());
            transitionTo = null;
            transitionCarry = null;
        }
        // startStory deja el estado en PLAYING: durante el rótulo el mundo aún no corre.
        state = phase == LevelTransition.Phase.TITLE ? State.TRANSITION : State.PLAYING;
    }

    /** Ya jugando, deja acabar el fundido desde negro. */
    private void advanceTransition() {
        if (transition == null) {
            return;
        }
        transition.update(SECONDS_PER_UPDATE);
        if (transition.phase() == LevelTransition.Phase.DONE) {
            transition = null;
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

    private void updatePaused() {
        switch (pause.update(input, keyboard, SECONDS_PER_UPDATE)) {
            case CONTINUE -> state = State.PLAYING;
            case OPTIONS -> openOptions(State.PAUSED);
            case MAIN_MENU -> {
                world = null; // Se abandona la partida.
                trainingScreen = null; // Al volver a entrar en Entrenamiento, cantidades por defecto.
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
            // Se vuelve con lo que se traía al entrar a la pantalla; si el compañero entró después, sigue en juego.
            World.Carry carry = storyEntry != null && world.hasSecondPlayer() ? storyEntry.withSecondPlayer() : storyEntry;
            startStory(storyLevel, world.checkpoint(), carry);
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

    /**
     * Menú de enemigos encima del Entrenamiento congelado: «Generar» pide los
     * enemigos elegidos y ambos estados vuelven a la partida.
     */
    private void updateTrainingMenu() {
        switch (trainingScreen.update(input, keyboard, SECONDS_PER_UPDATE)) {
            case SPAWN -> {
                world.requestEnemies(trainingScreen.counts());
                state = State.PLAYING;
            }
            case CLOSE -> state = State.PLAYING;
            case NONE -> {
            }
        }
    }

    /**
     * Entrenamiento: arena de práctica sin fin. Al caer todos se empieza
     * otra vez directamente; el menú de enemigos se conserva entre reintentos
     * para que las cantidades elegidas no se pierdan.
     */
    private void startTraining() {
        inStory = false;
        inTraining = true;
        rememberLevel("entrenamiento");
        if (trainingScreen == null) {
            trainingScreen = new TrainingScreen(WIDTH, HEIGHT, mixer); // Entrando desde el menú principal: cantidades por defecto.
        }
        startGame(World.training(WIDTH, HEIGHT, mixer), this::startTraining);
    }

    private void startSurvival() {
        inStory = false; // En Supervivencia no hay progreso que guardar.
        inTraining = false;
        rememberLevel("supervivencia");
        startGame(new World(WIDTH, HEIGHT, mixer), this::showSurvivalEnd);
    }

    /**
     * Empieza una pantalla de Historia desde un tramo (0, o el punto de control al reintentar).
     *
     * @param carry lo que traen los jugadores de la pantalla anterior, o {@code null} si se empieza de cero.
     */
    private void startStory(String level, int checkpoint, World.Carry carry) {
        storyLevel = level;
        storyEntry = carry;
        rememberLevel(level);
        transition = null; // Un reintento o una pantalla nueva no heredan un fundido a medias.
        inStory = true;
        inTraining = false;
        savedCheckpoint = -1; // Pantalla nueva: sea cual sea su punto de partida, hay que guardarlo.
        // El compañero sigue si estaba y su mando está conectado; si no, entra luego como siempre.
        PlayerInput second = carry != null && input.hasSecondGamepad() ? input.secondPlayerInput() : null;
        startGame(World.story(WIDTH, HEIGHT, level, checkpoint, mixer, carry, second), this::showStoryEnd);
        saveStoryProgress(); // Al empezar ya se guarda: si el juego se cierra luego, «Continuar» trae esto.
    }

    /**
     * Guarda el punto de control de la pantalla en curso, solo si cambió
     * respecto al último guardado: no vale escribir el fichero en cada paso.
     * Solo en Historia ({@link #inStory}); Supervivencia no tiene progreso.
     */
    private void saveStoryProgress() {
        if (!inStory || world == null) {
            return;
        }
        int checkpoint = world.checkpoint();
        if (checkpoint == savedCheckpoint) {
            return;
        }
        progressStore.save(new ProgressStore.Progress(storyLevel, checkpoint));
        savedCheckpoint = checkpoint;
    }

    /**
     * Por dónde empieza Historia: la primera pantalla o, probando, la que diga
     * {@code LOST_PANTALLA}. Si no existe se avisa y se empieza por la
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
        world.setRumble(input);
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

    /** Dispara la transición visual corta al cambiar de pantalla, sin interferir con el fundido entre niveles. */
    private void triggerMenuTransition(State from, State to) {
        if (from == to || to == State.TRANSITION || from == State.TRANSITION) {
            return;
        }
        if (to == State.PLAYING) {
            // Al reanudar pausa/entrenamiento o arrancar partida desde un menú: destello ágil sin frenar el control.
            if (from != State.PAUSED && from != State.TRAINING_MENU) {
                transitionFX().triggerToGame();
            }
        } else {
            transitionFX().triggerMenuSwap();
        }
    }

    /** Acceso seguro incluso si las pruebas instancian {@code Game} sin constructor. */
    private MenuTransition transitionFX() {
        if (menuTransition == null) {
            menuTransition = new MenuTransition();
        }
        return menuTransition;
    }

    /** Dibuja el estado actual. No debe cambiar nada del juego, solo pintarlo. */
    private void render(Graphics2D g) {
        g.setFont(Fonts.text(16)); // La fuente del juego: el HUD y quien no ponga fuente propia heredan esta.
        DeviceType device = input.getActiveDevice();
        if (onBackdrop(state) && state != State.MENU) {
            backdrop.render(g); // Detrás de cada submenú: la última pantalla en movimiento. En MENU manda la portada.
        }
        MenuTransition fx = transitionFX();
        double slideX = state == State.PLAYING || state == State.TRANSITION ? 0 : fx.slideOffsetX();
        Graphics2D ui = slideX == 0 ? g : (Graphics2D) g.create();
        if (slideX != 0) {
            ui.translate(slideX, 0);
        }
        try {
            switch (state) {
                case MENU -> menu.render(ui, device);
                case OPTIONS -> options.render(ui, device, window.isFullscreen(), GameOptions.blood(), GameOptions.vibration());
                case CONTROLS -> controls.render(ui, device);
                case SOUND -> soundScreen.render(ui, device);
                case INPUT_TEST -> inputTest.render(ui, device, input.deviceStates());
                case PLAYING -> {
                    world.render(g, device);
                    if (transition != null) {
                        transition.render(g); // El fundido desde negro.
                    }
                }
                case TRAINING_MENU -> {
                    world.render(g, device);
                    trainingScreen.render(ui, device);
                }
                case TRANSITION -> {
                    world.render(g, device);
                    transition.render(g);
                }
                case PAUSED -> {
                    world.render(g, device);
                    pause.render(ui, device);
                }
                case GAMEOVER -> gameOver.render(ui, device);
                case STORY_OVER -> storyOver.render(ui, device);
                case DEMO_END -> demoEnd.render(ui, device);
                case STORY_MENU -> storyMenu.render(ui, device);
                case LEVEL_SELECT -> levelSelect.render(ui, device);
            }
        } finally {
            if (ui != g) {
                ui.dispose();
            }
        }
        fx.renderOverlay(g, WIDTH, HEIGHT);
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