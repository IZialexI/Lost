package lost.world;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import lost.audio.Sound;
import lost.audio.SoundPlayer;
import lost.input.Action;
import lost.input.DeviceType;
import lost.input.PlayerInput;
import lost.input.Rumble;
import lost.level.Level;
import lost.level.LevelParser;
import lost.ui.Glyphs;

/**
 * La escena de juego: el nivel, los jugadores, los enemigos y las balas.
 * Mueve a todos y resuelve el combate entre ellos.
 * <p>
 * Lo que es de cada modo de juego (las rondas de Supervivencia; en Historia,
 * los enemigos dormidos, los puntos de control y el ascensor) lo llevan sus
 * {@link GameRules}. El escenario sale de un {@link Level} leído de
 * {@code res/niveles/}. Puede haber un segundo jugador (coop drop-in,
 * naranja) con su propia entrada. Cuando TODOS mueren, la partida termina:
 * de eso se encarga {@link lost.core.Game}.
 */
public final class World {

    static final double GRAVITY = 2200;
    static final double MAX_FALL_SPEED = 1100;

    /**
     * Velocidad del tiempo para enemigos y balas durante el contraataque. El
     * jugador sigue a velocidad normal: así tiene tiempo de elegir.
     */
    private static final double COUNTER_TIME_SCALE = 0.2;
    /** En coop, si cae uno y queda otro en pie, el tiempo va a esta velocidad para todos... */
    private static final double DOWNED_TIME_SCALE = 0.3;
    /** ...durante estos segundos, con el aviso en pantalla. */
    private static final double DOWNED_TIME = 0.5;
    /** El aviso tarda esto en desvanecerse después, ya con el tiempo normal: si no, no da tiempo a leerlo. */
    private static final double DOWNED_FADE = 0.7;
    /**
     * Velocidad del sonido en cualquier cámara lenta. Se frena menos que el
     * tiempo: al 20 % los efectos serían tan graves que no se reconocerían.
     */
    private static final double SLOW_SOUND_SPEED = 0.4;
    /** Segundos que tarda el tiempo en detenerse del todo cuando caen todos los jugadores. */
    private static final double DEATH_TIME = 0.75;
    private static final double POPUP_TIME = 0.7;
    /** Un aviso grande («ASCENSOR ACTIVO») se lee este rato y luego se desvanece. */
    private static final double ANNOUNCE_TIME = 2.2;
    private static final double ANNOUNCE_FADE = 0.6;

    private static final double SHOCKWAVE_VISUAL_TIME = 0.3;

    // Temblor de pantalla por golpe acertado: fuerza (px de pantalla) y duración (s reales).
    // Sutil: los golpes normales apenas se notan y lo que pesa (último del combo,
    // muerte, recibir un golpe) algo más. Varios en el mismo paso se suman con tope.
    private static final double SHAKE_HIT = 2.5;
    private static final double SHAKE_HIT_TIME = 0.12;
    private static final double SHAKE_HEAVY = 4.5;
    private static final double SHAKE_HEAVY_TIME = 0.18;
    private static final double SHAKE_KILL = 6;
    private static final double SHAKE_KILL_TIME = 0.22;
    private static final double SHAKE_PLAYER_HIT = 7;
    private static final double SHAKE_PLAYER_HIT_TIME = 0.22;
    private static final double SHAKE_PLAYER_DOWN = 10;
    private static final double SHAKE_PLAYER_DOWN_TIME = 0.35;
    /** Parry: la katana choca con el arma o la bala. Pequeño: es un choque, no un golpe. */
    private static final double SHAKE_PARRY = 3;
    private static final double SHAKE_PARRY_TIME = 0.1;
    /** La explosión del dron: más fuerte que matar a alguien, y larga como una cola de graves. */
    private static final double SHAKE_EXPLOSION = 9;
    private static final double SHAKE_EXPLOSION_TIME = 0.4;
    /** La onda expansiva golpea el suelo: tiembla aunque no pille a nadie. */
    private static final double SHAKE_SHOCKWAVE = 4;
    private static final double SHAKE_SHOCKWAVE_TIME = 0.2;

    /** Margen alrededor de la vista dentro del que las balas siguen vivas. */
    private static final double VIEW_MARGIN = 200;
    /**
     * Un sólido tan alto o más es una pared a la que agarrarse; las plataformas
     * (20 px) y el techo no. Vale para cualquier escenario futuro.
     */
    static final double WALL_MIN_HEIGHT = 120;

    private static final Color BACKGROUND = new Color(20, 20, 30);
    private static final Color COUNTER_TINT = new Color(60, 120, 255, 45);
    private static final Color TEXT = new Color(235, 235, 235);
    private static final Color HEART = new Color(230, 60, 80);
    private static final Color HEART_EMPTY = new Color(80, 80, 90);
    private static final Color POWER = new Color(150, 110, 255);
    private static final Color POWER_EMPTY = new Color(50, 45, 75);
    private static final Color THROW_POWER = new Color(60, 210, 190);
    private static final Color THROW_POWER_EMPTY = new Color(30, 65, 65);
    private static final Color SHOCKWAVE = new Color(255, 230, 150);
    private static final Color ANNOUNCE = new Color(60, 255, 170);
    /** Fichero de la arena de Supervivencia en {@code res/niveles/}. */
    private static final String SURVIVAL_LEVEL = "supervivencia";
    private static final String TRAINING_LEVEL = "entrenamiento";

    /** Texto flotante que sube y se desvanece ("PARRY", "¡ROTO!"...). */
    private record Popup(String text, double x, double y, double createdAt) {
    }

    /** Una explosión reciente, para su destello, su aro y su luz. */
    private record Blast(double x, double y, double radius, double createdAt) {
    }

    /** Chispa en el punto donde la katana ha chocado con un arma o una bala. */
    private record Spark(double x, double y, double createdAt) {
    }

    /** Estamina que quita el derribo al deslizarse por debajo. */
    private static final double TRIP_STAMINA_LOSS = 15;

    private static final double SPARK_TIME = 0.15;
    /** Lo que se ve una explosión (destello, aro y luz). */
    private static final double BLAST_TIME = 0.45;
    private static final Color BLAST_COLOR = new Color(255, 170, 70);
    private static final int BLAST_LIGHT = 0xFF9A3C;
    /** Gotas de sangre: base por golpe que quita vida, más por punto de daño, y multiplicadores del 3.º del combo y la muerte. */
    private static final int BLOOD_BASE = 5;
    private static final double BLOOD_PER_DAMAGE = 5;
    private static final double BLOOD_HEAVY = 1.8;
    private static final double BLOOD_FATAL = 2.6;
    private static final int BLOOD_MAX = 44;
    /** Neón de los bordes agarrables: cada cuántos px una luz, alcance, fuerza y máximo por fotograma. */
    private static final double NEON_SPACING = 260;
    private static final double NEON_RADIUS = 110;
    private static final double NEON_INTENSITY = 0.42;
    private static final double NEON_REACH = 160;
    private static final int MAX_NEON_LIGHTS = 16;
    /** Un enemigo más lejos de la vista que esto (px) no puede iluminarla: su cono de visión es lo que más llega. */
    private static final double ENEMY_LIGHT_REACH = Enemy.VISION_RANGE + 40;
    /** La poca luz que dejan pasar las rejillas de los conductos hacia abajo. */
    private static final double GRATE_LIGHT_RADIUS = 80;
    private static final double GRATE_LIGHT = 0.4;
    /** Brillo mínimo alrededor de cada jugador. */
    private static final double PLAYER_GLOW_RADIUS = 150;
    private static final double PLAYER_GLOW = 0.5;
    private static final Color SPARK = new Color(255, 240, 170);

    private final SoundPlayer sounds;
    /** Tamaño de la vista (la pantalla): el HUD se pinta en él. */
    private final int width;
    private final int height;
    private final Level level;
    private final GameRules rules;
    /** Los escondites del nivel, con quién hay dentro. */
    private final List<Hideout> hideouts = new ArrayList<>();
    /** Los que se están llevando desde un conducto. */
    private final List<DuctTakedown.Victim> victims = new ArrayList<>();
    /** Los conductos de ventilación; sus sólidos están en {@link #solids}. */
    private final List<Duct> ducts = new ArrayList<>();
    /** Sólidos que no sirven de suelo a los enemigos: los de los conductos. */
    private final Set<Rectangle2D.Double> noFooting = Collections.newSetFromMap(new IdentityHashMap<>());
    /** Por jugador: ¿tenía «arriba» pulsado el paso anterior? (para el flanco) y cuánto falta para poder cambiar. */
    private final boolean[] upHeld = new boolean[2];
    private final double[] hideLock = new double[2];
    private final List<Rectangle2D.Double> solids = new ArrayList<>();
    /** Sólidos cuyos bordes no se pueden agarrar con el gancho (por identidad: dos iguales pueden ser distintos). */
    private final Set<Rectangle2D.Double> notGrabbable = Collections.newSetFromMap(new IdentityHashMap<>());
    /** Cómo se ve cada sólido del nivel (por identidad, como el agarre). */
    private final Map<Rectangle2D.Double, Level.Material> materials = new IdentityHashMap<>();
    private final Scenery scenery;
    private NavGraph navGraph;
    /** Cuántos sólidos había al hacer el grafo. */
    private int navSolids;
    private final Effects effects = new Effects();
    private final HitStop hitStop = new HitStop();
    private final HitFeedback feedback = new HitFeedback(hitStop, effects);
    private final Lighting lighting;
    private final Rain rain;
    private final List<Enemy> enemies = new ArrayList<>();
    private final List<Bullet> bullets = new ArrayList<>();
    private final List<Popup> popups = new ArrayList<>();
    private final List<Spark> sparks = new ArrayList<>();
    private final List<Blast> blasts = new ArrayList<>();
    /** Los jugadores en juego: el 1 desde el principio, el 2 si entra al drop-in. */
    private final List<Player> players = new ArrayList<>();
    /**
     * La entrada de cada jugador, en paralelo a {@code players}: la del 1
     * llega en cada {@link #update}; la del 2 se liga a su mando al entrar.
     */
    private final List<PlayerInput> inputs = new ArrayList<>();
    private final ScreenShake screenShake = new ScreenShake();
    private final Camera camera;
    /** Hay jugador 2: los enemigos nacen reforzados (y ya lo estaban los vivos). */
    private boolean coop;

    /** El tiempo va frenado, por lo que sea: sirve para que suene cada cambio una sola vez. */
    private boolean timeSlowed;
    /** Aviso del último jugador abatido y segundos reales desde que cayó. */
    private String downedText;
    private double downedTime = Double.POSITIVE_INFINITY;
    /** Segundos reales desde que cayó el último jugador; hasta entonces, 0. */
    private double deathTime;

    /** Tiempo total de juego. Sirve para la vida de los textos flotantes. */
    private double clock;
    /** Aviso grande del modo de juego y segundos reales desde que salió. */
    private String announceText;
    private double announceTime = Double.POSITIVE_INFINITY;
    /** Última onda expansiva, solo para dibujarla: dónde, cuándo y de qué tipo. */
    private double shockwaveX;
    private double shockwaveY;
    private double shockwaveAt = Double.NEGATIVE_INFINITY;
    private Shockwave lastShockwave;

    /** Partida de Supervivencia en su arena: así empieza cualquier mundo sin más datos. */
    public World(int width, int height, SoundPlayer sounds) {
        this(width, height, LevelParser.load(SURVIVAL_LEVEL), new SurvivalRules(), sounds);
    }

    /** Arena de Entrenamiento: práctica libre de enemigos, sin rondas ni fin. */
    public static World training(int width, int height, SoundPlayer sounds) {
        Level level = LevelParser.load(TRAINING_LEVEL);
        return new World(width, height, level, new TrainingRules(level), sounds);
    }

    /**
     * Enemigos pedidos desde fuera (el menú del modo Entrenamiento). Los demás
     * modos no tienen cola de pedidos: se lo pasan a las reglas y no pasa nada.
     */
    public void requestEnemies(Map<Level.EnemyType, Integer> counts) {
        rules.request(counts);
    }

    /**
     * Una pantalla de Historia.
     *
     * @param levelFile  nombre del fichero en {@code res/niveles/}, sin extensión.
     * @param checkpoint tramo desde el que se empieza: 0, o el último punto de control al reintentar.
     */
    public static World story(int width, int height, String levelFile, int checkpoint, SoundPlayer sounds) {
        return story(width, height, levelFile, checkpoint, sounds, null, null);
    }

    /**
     * Una pantalla de Historia que sigue a otra: los jugadores llegan con lo que traían ({@code carry}).
     *
     * @param carry  estado de la pantalla anterior, o {@code null} si se empieza de cero.
     * @param second entrada del jugador 2 si el compañero estaba en juego y su mando sigue conectado; si no, {@code null}.
     */
    public static World story(int width, int height, String levelFile, int checkpoint, SoundPlayer sounds, Carry carry,
            PlayerInput second) {
        Level level = LevelParser.load(levelFile);
        World world = new World(width, height, level, new StoryRules(level, checkpoint), sounds);
        if (carry != null) {
            if (carry.players().size() > 1 && second != null) {
                world.addSecondPlayer(second);
            }
            for (int i = 0; i < world.players.size() && i < carry.players().size(); i++) {
                Carry.Stats stats = carry.players().get(i);
                world.players.get(i).restore(stats.health(), stats.power(), stats.throwPower());
            }
        }
        return world;
    }

    /**
     * Lo que pasa de una pantalla de Historia a la siguiente, por jugador: vida, poder y barra de
     * lanzamiento. Lo demás (recargas, combo, gancho, estados) empieza de cero.
     */
    public record Carry(List<Stats> players) {

        /** Barras de un jugador. */
        public record Stats(double health, double power, double throwPower) {
        }

        /** El mismo estado, con el jugador 2 dentro si no lo estaba (al reintentar tras haber entrado en coop). */
        public Carry withSecondPlayer() {
            if (players.size() > 1) {
                return this;
            }
            List<Stats> both = new ArrayList<>(players);
            both.add(new Stats(Player.MAX_HEALTH, 0, 0));
            return new Carry(List.copyOf(both));
        }
    }

    /** Fracción mínima de vida con la que se entra a una pantalla: un respiro, no una cura completa. */
    static final double CARRY_MIN_HEALTH = 0.5;

    /**
     * El estado con el que se pasa a la pantalla siguiente. Se conserva la vida (con un mínimo de la mitad,
     * también para quien estaba abatido) y las barras de poder y lanzamiento (a cero si estaba abatido).
     */
    public Carry carry() {
        List<Carry.Stats> stats = new ArrayList<>();
        for (Player player : players) {
            double min = Player.MAX_HEALTH * CARRY_MIN_HEALTH;
            stats.add(player.isAlive()
                    ? new Carry.Stats(Math.max(min, player.getHealth()), player.getPower(), player.getThrowPower())
                    : new Carry.Stats(min, 0, 0));
        }
        return new Carry(List.copyOf(stats));
    }

    World(int width, int height, Level level, GameRules rules, SoundPlayer sounds) {
        this.sounds = sounds;
        this.width = width;
        this.height = height;
        this.level = level;
        this.rules = rules;
        for (Level.Block block : level.blocks()) {
            // Copias: la partida puede cambiarlos sin tocar los datos del nivel.
            Rectangle2D.Double solid = (Rectangle2D.Double) block.box().clone();
            solids.add(solid);
            materials.put(solid, block.material());
            if (!block.grabbable()) {
                notGrabbable.add(solid);
            }
        }
        for (Level.Duct data : level.ducts()) {
            Duct duct = new Duct(data);
            duct.hangFrom(solids);
            ducts.add(duct);
            for (Rectangle2D.Double solid : duct.solids()) {
                solids.add(solid);
                materials.put(solid, Level.Material.INVISIBLE); // Los pinta el conducto, no el escenario.
                notGrabbable.add(solid); // Al gancho se ofrecen las bocas, no sus esquinas.
                noFooting.add(solid);
            }
        }
        List<Camera.FixedZone> zones = new ArrayList<>();
        for (Level.CameraZone zone : level.cameras()) {
            zones.add(new Camera.FixedZone(zone.area(), zone.center()));
        }
        camera = new Camera(width, height, level.width(), level.height(), zones);
        scenery = new Scenery(level, width, height);
        lighting = new Lighting(level, width, height);
        rain = new Rain(level.rains(), width, height);

        for (Level.Hideout hideout : level.hideouts()) {
            hideouts.add(new Hideout(hideout));
        }
        players.add(createPlayer(0, Player.MAX_HEALTH));
        inputs.add(null); // La entrada del jugador 1 llega en update().
        rules.start(this);
        camera.snapTo(getPlayer().centerX(), getPlayer().centerY());
    }

    public void update(PlayerInput input, double realDt) {
        inputs.set(0, input);
        if (allPlayersDead()) {
            hitStop.clear();
            deathTime += realDt;
        } else if (isDownedPause()) {
            hitStop.clear();
        } else if (hitStop.consume(realDt)) {
            // Congelado al impacto: se siguen guardando pulsaciones y el temblor/cámara siguen en tiempo real.
            for (int i = 0; i < players.size(); i++) {
                players.get(i).bufferInput(inputs.get(i));
            }
            screenShake.update(realDt);
            updateCamera(realDt);
            return;
        }
        double dt = realDt * Math.min(deathTimeScale(), isDownedPause() ? DOWNED_TIME_SCALE : 1);
        clock += dt;
        for (int i = 0; i < players.size(); i++) {
            if (!isCutscene()) {
                updateHideout(i, dt);
            }
            if (!isCutscene() && inputs.get(i) != null && inputs.get(i).wasPressed(Action.ATTACK)) {
                // Antes que el ataque normal: si hay remate, no hay tajo.
                if (!tryDuctTakedown(players.get(i), inputs.get(i))) {
                    tryTakedown(players.get(i));
                }
            }
            // En una cinemática cada jugador sigue su guion, no su mando.
            players.get(i).update(isCutscene() ? rules.cutscene().inputOf(i) : inputs.get(i), this, dt);
            if (!players.get(i).isTakingDown()) {
                updateDuctCover(players.get(i)); // Cayendo de un remate ya no está dentro.
            }
        }
        updateVictims(dt);
        watchOpenGrates();
        for (Duct duct : ducts) {
            duct.update(dt, players.stream().anyMatch(p -> p.duct() == duct));
        }
        resolveShockwave();
        makeFootstepNoise();

        // Enemigos y balas a cámara lenta si alguien está en contraataque.
        announceTimeChange();
        double enemyDt = anyCounterWindow() ? dt * COUNTER_TIME_SCALE : dt;
        for (Enemy enemy : enemies) {
            enemy.update(this, enemyDt);
        }
        for (Bullet bullet : bullets) {
            bullet.update(this, enemyDt);
        }

        resolveParries(); // Antes que los golpes enemigos: la katana que llega a tiempo los para.
        if (!isCutscene()) { // Empezada la cinemática ya no se puede caer.
            resolveEnemyAttacks();
            resolveBullets();
        }
        reflectBulletsOnSpecialDash();
        resolvePlayerAttack();
        resolvePiercing();
        resolveThrownEnemies();
        resolveSlideTrips();
        pushPlayerOutOfEnemies();
        resolveImpacts();
        for (int i = 0; i < players.size(); i++) {
            effects.watch(i, players.get(i), dt);
        }
        effects.update(this, dt);
        screenShake.update(realDt);
        updateCamera(realDt);

        for (Enemy enemy : enemies) {
            if (!enemy.isAlive() && enemy.consumeLoudKill()) {
                rules.loudKill(this, enemy); // Matar de un golpe «con ruido»: avisa a los cercanos.
            }
        }
        enemies.removeIf(enemy -> !enemy.isAlive());
        bullets.removeIf(bullet -> !bullet.isAlive());
        popups.removeIf(popup -> clock - popup.createdAt() > POPUP_TIME);
        sparks.removeIf(spark -> clock - spark.createdAt() > SPARK_TIME);
        blasts.removeIf(blast -> clock - blast.createdAt() > BLAST_TIME);
        downedTime += realDt;
        announceTime += realDt;
        resolveFalls();
        rules.update(this, dt);
    }

    /**
     * La cámara sigue al jugador o, en coop, al punto medio de los vivos (si
     * no queda nadie, se queda donde estaba). Va en tiempo real: en la cámara
     * lenta no se arrastra.
     */
    private void updateCamera(double realDt) {
        double sumX = 0;
        double sumY = 0;
        int alive = 0;
        for (Player player : players) {
            if (player.isAlive()) {
                sumX += player.centerX();
                sumY += player.centerY();
                alive++;
            }
        }
        if (alive > 0) {
            camera.update(sumX / alive, sumY / alive, realDt);
        }
    }

    /** La cámara, para cinemáticas (fijarla, moverla y soltarla). */
    Camera camera() {
        return camera;
    }

    /** Velocidad a la que debe sonar el mundo: 1 normal, menos si el tiempo va frenado. */
    public double soundSpeed() {
        return Math.min(deathTimeScale(), anyCounterWindow() || isDownedPause() ? SLOW_SOUND_SPEED : 1);
    }

    /** ¿Han caído todos y el tiempo ya se ha detenido? Toca enseñar la pantalla de fin. */
    public boolean hasStopped() {
        return deathTimeScale() == 0;
    }

    /** Velocidad del tiempo tras caer todos: baja de 1 a 0 a ritmo constante. Con alguien vivo, 1. */
    private double deathTimeScale() {
        return Math.max(0, 1 - deathTime / DEATH_TIME);
    }

    /** El temblor de pantalla: cualquiera que tenga el mundo puede pedir uno. */
    public ScreenShake screenShake() {
        return screenShake;
    }

    /** La parada al impacto (para pruebas y ajustes). */
    HitStop hitStop() {
        return hitStop;
    }

    /** Conecta la vibración de los mandos (o un espía en pruebas). */
    public void setRumble(Rumble rumble) {
        feedback.setRumble(rumble);
    }

    public void render(Graphics2D g, DeviceType device) {
        // Los fondos van en coordenadas de pantalla (cada uno con su parallax), temblando con el mundo.
        scenery.renderBackground(g, camera.viewX(), camera.viewY(), screenShake.offsetX(), screenShake.offsetY(), clock);

        // El mundo se pinta desde la cámara y desplazado por el temblor; el HUD, más abajo, no.
        Graphics2D scene = (Graphics2D) g.create();
        scene.translate(screenShake.offsetX() - camera.viewX(), screenShake.offsetY() - camera.viewY());
        renderScene(scene);
        scene.dispose();

        rain.render(g, camera.viewX(), camera.viewY(), clock);

        // La luz va sobre el mundo y bajo lo que brilla por sí mismo (balas, chispas) y el HUD.
        if (lighting.isActive()) {
            collectLights();
            lighting.render(g, camera.viewX(), camera.viewY(), screenShake.offsetX(), screenShake.offsetY());
        }
        Graphics2D emissive = (Graphics2D) g.create();
        emissive.translate(screenShake.offsetX() - camera.viewX(), screenShake.offsetY() - camera.viewY());
        renderEmissive(emissive);
        emissive.dispose();

        if (anyCounterWindow()) {
            g.setColor(COUNTER_TINT);
            g.fillRect(0, 0, width, height);
        }
        if (isCutscene()) {
            rules.cutscene().renderOverlay(g, device);
            return; // Sin HUD ni avisos.
        }
        renderHud(g, device);
        renderDowned(g);
        renderAnnouncement(g);
    }

    /**
     * Solo el escenario, para el fondo de los menús: parallax, sólidos, decorado,
     * lámparas, lluvia y luz, sin jugadores, enemigos, conos, HUD ni avisos. La
     * vista se centra en ({@code centerX}, {@code centerY}), limitada a los
     * bordes del nivel. No llama a {@link #update} ni cambia nada de la partida.
     *
     * @param time segundos de animación del escenario (lluvia, parpadeos de neón).
     */
    public void renderBackdrop(Graphics2D g, double centerX, double centerY, double time) {
        camera.setCenter(centerX, centerY);
        int viewX = camera.viewX();
        int viewY = camera.viewY();
        scenery.renderBackground(g, viewX, viewY, 0, 0, time);

        Graphics2D scene = (Graphics2D) g.create();
        scene.translate(-viewX, -viewY);
        scenery.renderSolids(scene, solids, materials, this, camera);
        scenery.renderDecor(scene, camera);
        for (Hideout hideout : hideouts) {
            hideout.render(scene); // Son decorado del sitio: sin ellos faltarían muebles en las salas.
        }
        for (Duct duct : ducts) {
            duct.renderBack(scene);
            duct.renderFront(scene);
        }
        lighting.renderFixtures(scene, camera.view());
        scene.dispose();

        rain.render(g, viewX, viewY, time);
        if (lighting.isActive()) {
            // Solo las luces fijas del nivel: aquí no hay nadie que brille.
            lighting.addFixedLights(time, camera.view());
            lighting.render(g, viewX, viewY, 0, 0);
        }
    }

    /** Todo lo que el mundo oscurece con la luz: escenario, sangre, polvo y personajes. */
    private void renderScene(Graphics2D g) {
        scenery.renderSolids(g, solids, materials, this, camera);
        scenery.renderDecor(g, camera);
        for (Hideout hideout : hideouts) {
            hideout.render(g);
        }
        lighting.renderFixtures(g, camera.view());
        effects.renderGround(g, camera.view());
        rules.renderScene(g, clock);
        for (Duct duct : ducts) {
            duct.renderBack(g);
        }
        for (Enemy enemy : enemies) {
            if (!camera.sees(enemy.bounds(), ENEMY_LIGHT_REACH)) {
                continue;
            }
            // Los conos de visión, detrás de todos los personajes.
            Graphics2D copy = (Graphics2D) g.create();
            enemy.renderVision(copy, this);
            copy.dispose();
        }

        // Cada uno dibuja sobre su propia copia del contexto: así el grosor
        // de línea o el color que deje uno no le llegan al siguiente.
        for (Enemy enemy : enemies) {
            Graphics2D copy = (Graphics2D) g.create();
            enemy.render(copy);
            copy.dispose();
        }
        renderVictims(g, false); // Al que le cae encima, por debajo de ella.
        for (int i = 0; i < players.size(); i++) {
            if (isCutscene() && !rules.cutscene().shows(i) || players.get(i).isHidden()) {
                continue; // Escondida, se ve el escondite con ella dentro, no ella.
            }
            Graphics2D copy = (Graphics2D) g.create();
            players.get(i).render(copy);
            copy.dispose();
        }
        renderVictims(g, true); // El que sube, por encima de ella: desaparece tras la chapa.
        for (Duct duct : ducts) {
            duct.renderFront(g);
        }
        renderShockwave(g);
    }

    private void renderVictims(Graphics2D g, boolean pulled) {
        for (DuctTakedown.Victim victim : victims) {
            if (victim.isPulled() == pulled) {
                victim.render(g);
            }
        }
    }

    /** Lo que brilla: balas, chispas, destellos y los textos flotantes. No lo oscurece la luz. */
    private void renderEmissive(Graphics2D g) {
        for (Bullet bullet : bullets) {
            bullet.render(g);
        }
        // El cable y la marca del gancho son guía para el jugador: se ven siempre, aunque la sala esté a oscuras.
        if (isCutscene()) {
            rules.cutscene().renderEmissive(g);
        } else {
            for (Player player : players) {
                Graphics2D copy = (Graphics2D) g.create();
                player.renderHook(copy);
                copy.dispose();
            }
        }
        // Las barras, el «!» y la línea de puntería avisan: tampoco los tapa la oscuridad.
        for (Enemy enemy : enemies) {
            Graphics2D copy = (Graphics2D) g.create();
            enemy.renderOverlay(copy);
            copy.dispose();
        }
        for (Player player : players) {
            DuctTakedown.Option option = isCutscene() ? null : DuctTakedown.find(this, player);
            if (option != null) {
                DuctTakedown.renderMark(g, option.enemy(), clock);
            }
        }
        effects.renderEmissive(g, camera.view());
        renderBlasts(g);
        renderSparks(g);
        renderPopups(g);
    }

    /**
     * Reúne las luces de este fotograma: las del nivel y las de todo lo que
     * brilla (balas, destellos, chispas de choque, el ascensor, los conos de
     * visión y las porras de los enemigos, los neones de los bordes agarrables
     * y un brillo mínimo alrededor de cada jugador).
     */
    private void collectLights() {
        Rectangle2D.Double view = camera.view();
        lighting.addFixedLights(clock, view);
        for (Bullet bullet : bullets) {
            lighting.addLight(bullet.getX(), bullet.getY(), 90, bullet.rgb(), 0.8);
        }
        for (Spark spark : sparks) {
            lighting.addLight(spark.x(), spark.y(), 120, 0xFFF0AA, Math.max(0, 1 - (clock - spark.createdAt()) / SPARK_TIME));
        }
        effects.emitLights(lighting);
        for (Blast blast : blasts) {
            double life = 1 - (clock - blast.createdAt()) / BLAST_TIME;
            lighting.addLight(blast.x(), blast.y(), blast.radius() * 2.2, BLAST_LIGHT, Math.max(0, life));
        }
        rules.collectLights(lighting, clock);
        for (Duct duct : ducts) {
            for (Duct.Grate grate : duct.grates()) {
                lighting.addLight(grate.x(), duct.box().getMaxY() + 20, GRATE_LIGHT_RADIUS, 0x90D8FF, GRATE_LIGHT);
            }
        }
        for (Enemy enemy : enemies) {
            if (camera.sees(enemy.bounds(), ENEMY_LIGHT_REACH)) {
                enemy.collectLights(this, lighting); // Su cono de visión y la porra eléctrica.
            }
        }
        int neon = 0;
        for (Rectangle2D.Double solid : solids) {
            Level.Material material = materials.get(solid);
            if (neon >= MAX_NEON_LIGHTS || !isGrabbable(solid) || !camera.sees(solid, NEON_REACH)
                    || material == Level.Material.INVISIBLE || material == Level.Material.CEILING) {
                continue;
            }
            // Una luz cada tanto a lo largo del borde que brilla: cian arriba de lo que se pisa, magenta en las paredes.
            boolean wall = material == Level.Material.WALL;
            int count = (int) Math.max(1, Math.min(4, (wall ? solid.height : solid.width) / NEON_SPACING));
            for (int i = 0; i < count && neon < MAX_NEON_LIGHTS; i++) {
                double t = (i + 0.5) / count;
                if (wall) {
                    lighting.addLight(solid.x, solid.y + solid.height * t, NEON_RADIUS, 0xFF40C0, NEON_INTENSITY);
                    lighting.addLight(solid.getMaxX(), solid.y + solid.height * t, NEON_RADIUS, 0xFF40C0, NEON_INTENSITY);
                    neon += 2;
                } else {
                    lighting.addLight(solid.x + solid.width * t, solid.y, NEON_RADIUS, 0x40F0FF, NEON_INTENSITY);
                    neon++;
                }
            }
        }
        // Eclipse tiene que leerse siempre, también en la penumbra.
        for (Player player : players) {
            if (player.isAlive() && !player.isHidden()) {
                lighting.addLight(player.centerX(), player.centerY(), PLAYER_GLOW_RADIUS, Lighting.PLAYER_GLOW_RGB, PLAYER_GLOW);
            }
        }
    }

    /** Los efectos del mundo (polvo, sangre, chispas), para quien los emite. */
    Effects effects() {
        return effects;
    }

    /** La capa de luz: otros sistemas le añaden luces cada fotograma (ver {@link Lighting}). */
    Lighting lighting() {
        return lighting;
    }

    /** ¿Se ve este sólido? Los invisibles (límites) no manchan ni se pintan. */
    boolean isVisibleSolid(Rectangle2D.Double solid) {
        return materials.get(solid) != Level.Material.INVISIBLE;
    }

    /** El destello de cada explosión (un disco que se encoge) y el aro que se abre hasta su radio. */
    private void renderBlasts(Graphics2D g) {
        for (Blast blast : blasts) {
            double age = (clock - blast.createdAt()) / BLAST_TIME;
            int alpha = (int) (255 * Math.max(0, 1 - age));
            double ring = blast.radius() * Math.min(1, age * 2.5);
            g.setColor(new Color(BLAST_COLOR.getRed(), BLAST_COLOR.getGreen(), BLAST_COLOR.getBlue(), alpha));
            g.setStroke(new BasicStroke(5));
            g.drawOval((int) (blast.x() - ring), (int) (blast.y() - ring), (int) (ring * 2), (int) (ring * 2));
            if (age < 0.4) {
                double disc = blast.radius() * 0.6 * (1 - age / 0.4);
                g.setColor(new Color(255, 245, 210, (int) (255 * (1 - age / 0.4))));
                g.fillOval((int) (blast.x() - disc), (int) (blast.y() - disc), (int) (disc * 2), (int) (disc * 2));
            }
        }
        g.setStroke(new BasicStroke());
    }

    /** Rayos cortos que salen del choque, se alargan y se apagan. */
    private void renderSparks(Graphics2D g) {
        g.setStroke(new BasicStroke(3));
        for (Spark spark : sparks) {
            double age = (clock - spark.createdAt()) / SPARK_TIME;
            g.setColor(new Color(SPARK.getRed(), SPARK.getGreen(), SPARK.getBlue(), (int) (255 * Math.max(0, 1 - age))));
            for (int i = 0; i < 8; i++) {
                double angle = i * Math.PI / 4 + 0.4;
                double inner = 4 + 10 * age;
                double outer = inner + 10 * (1 - age) + 4;
                g.drawLine((int) (spark.x() + Math.cos(angle) * inner), (int) (spark.y() + Math.sin(angle) * inner),
                        (int) (spark.x() + Math.cos(angle) * outer), (int) (spark.y() + Math.sin(angle) * outer));
            }
        }
        g.setStroke(new BasicStroke());
    }

    /**
     * El grafo de navegación de los enemigos. Se hace la primera vez que se
     * pide y se rehace si cambian los sólidos (solo pasa en las pruebas).
     */
    NavGraph navGraph() {
        if (navGraph == null || navSolids != solids.size()) {
            navGraph = new NavGraph(solids, noFooting);
            navSolids = solids.size();
        }
        return navGraph;
    }

    /**
     * Remate silencioso: con el botón de atacar y un enemigo que no pelea a {@link Player#TAKEDOWN_REACH} (a
     * {@link Player#TAKEDOWN_AIR_REACH} desde el aire), Eclipse aparece justo detrás de él (o delante, si detrás no
     * cabe) y lo elimina sin ruido. Solo lo ven los enemigos que miran al muerto o a ella: esos empiezan a darse cuenta.
     *
     * @return si ha habido remate.
     */
    boolean tryTakedown(Player player) {
        if (!player.isAlive() || !player.canTakeDown()) {
            return false;
        }
        double reach = player.onGround ? Player.TAKEDOWN_REACH : Player.TAKEDOWN_AIR_REACH;
        Enemy target = null;
        Point2D.Double spot = null;
        double best = Double.MAX_VALUE;
        for (Enemy enemy : enemies) {
            if (!enemy.isAlive() || enemy.isAlert() || enemy.isThrown() || !enemy.canBeTakenDown()) {
                continue;
            }
            double dx = enemy.centerX() - player.centerX();
            double dy = enemy.centerY() - player.centerY();
            double distance = Math.hypot(dx, dy);
            // En el suelo, además, a su altura: un enemigo de otra planta no cuenta por estar cerca en línea recta.
            if (distance > reach || distance >= best || player.onGround && Math.abs(dy) > TAKEDOWN_FLOOR_TOLERANCE
                    || !lineOfSight(player.centerX(), player.centerY(), enemy.centerX(), enemy.centerY())) {
                continue;
            }
            Point2D.Double where = takedownSpot(enemy);
            if (where != null) {
                target = enemy;
                spot = where;
                best = distance;
            }
        }
        if (target == null) {
            return false;
        }
        int side = target.centerX() >= spot.x ? 1 : -1;
        player.startTakedown(spot.x, spot.y, side);
        target.takeDown(side);
        effects.blood(target.centerX(), target.centerY() - 6, side, BLOOD_BASE);
        alertWitnesses(player, target);
        return true;
    }

    /** La regla de los remates: quien mira al que cae o a ella ha visto algo; el resto no se entera. */
    private void alertWitnesses(Player player, Enemy target) {
        for (Enemy witness : enemies) {
            // Quien mira al muerto o a ella ha visto algo; el resto no se entera.
            if (witness != target && witness.isAlive() && !witness.isAlert() && !witness.isNoticing()
                    && (witness.sees(this, player) || witness.sees(this, (Entity) target))) {
                witness.notice();
            }
        }
    }

    /**
     * Remate desde un conducto (ver {@link DuctTakedown}): atacar sube al de abajo; abajo + atacar le cae encima.
     *
     * @return si ha habido remate.
     */
    boolean tryDuctTakedown(Player player, PlayerInput input) {
        DuctTakedown.Option option = player.isAlive() ? DuctTakedown.find(this, player) : null;
        if (option == null) {
            return false;
        }
        boolean drop = input.moveY() > DOWN_STRIKE;
        if (!drop && !option.canPull()) {
            return false; // Un pesado, o una rejilla ya usada: solo se le puede caer encima.
        }
        Enemy target = option.enemy();
        DuctTakedown.Victim victim = new DuctTakedown.Victim(option, !drop);
        if (drop) {
            double feet = target.y + target.height;
            player.startDuctDrop(option.grate(), target.centerX(), feet);
            // Los testigos la miran donde va a caer.
            double x = player.x;
            double y = player.y;
            player.x = target.centerX() - player.width / 2;
            player.y = feet - Player.standingHeight();
            alertWitnesses(player, target);
            player.x = x;
            player.y = y;
        } else {
            alertWitnesses(player, target);
            player.startDuctPull(option.grate());
            openGrate(option.grate());
        }
        target.takeDown(target.centerX() >= option.grate().x() ? 1 : -1);
        victims.add(victim);
        return true;
    }

    /** Cuánto hay que marcar hacia abajo para que atacar sea caer encima. */
    private static final double DOWN_STRIKE = 0.5;

    private void openGrate(Duct.Grate grate) {
        grate.open();
        solids.removeIf(solid -> solid == grate.box());
    }

    /** Los que se están llevando desde un conducto: el golpe llega a su tiempo. */
    private void updateVictims(double dt) {
        for (DuctTakedown.Victim victim : victims) {
            if (!victim.update(dt)) {
                continue;
            }
            effects.blood(victim.x(), victim.chestY(), 0, victim.isPulled() ? BLOOD_BASE : BLOOD_BASE * 3);
            if (!victim.isPulled()) {
                sounds.play(Sound.HIT); // Golpe sordo.
                screenShake.shake(SHAKE_HEAVY, SHAKE_HEAVY_TIME);
                feedback.onDuctDropImpact(victim.x(), victim.feet());
                effects.dust(victim.x(), victim.feet(), 1, 5);
                effects.dust(victim.x(), victim.feet(), -1, 5);
                noise(victim.x(), victim.feet(), DuctTakedown.DROP_NOISE, NoiseKind.DISTRACTION);
            }
        }
        victims.removeIf(DuctTakedown.Victim::isDone);
    }

    /** Quien pasa bajo una rejilla abierta y la tiene a la vista se para a mirarla. */
    private void watchOpenGrates() {
        for (Duct duct : ducts) {
            for (Duct.Grate grate : duct.grates()) {
                if (!grate.isOpen()) {
                    continue;
                }
                for (Enemy enemy : enemies) {
                    double below = enemy.y - grate.y();
                    if (enemy.isAlive() && !enemy.isFlying() && Math.abs(enemy.centerX() - grate.x()) < UNDER_GRATE
                            && below > 0 && below < DuctTakedown.REACH_DOWN
                            && lineOfSight(grate.x(), grate.box().getMaxY() + 1, enemy.centerX(), enemy.y + 4)) {
                        enemy.noticeOpenGrate(grate);
                    }
                }
            }
        }
    }

    private static final double UNDER_GRATE = 16;

    /**
     * Dónde se planta Eclipse para rematarlo: justo detrás de él, o delante si detrás no cabe (sólido) ni tiene suelo.
     * Pies sobre la misma superficie que él. {@code null} si no cabe en ningún lado.
     */
    private Point2D.Double takedownSpot(Enemy enemy) {
        double gap = enemy.width / 2 + Player.standingWidth() / 2 + TAKEDOWN_GAP;
        double feet = enemy.y + enemy.height;
        for (int side : new int[] { -enemy.facing, enemy.facing }) {
            double cx = enemy.centerX() + side * gap;
            Rectangle2D.Double body = new Rectangle2D.Double(cx - Player.standingWidth() / 2, feet - Player.standingHeight(),
                    Player.standingWidth(), Player.standingHeight() - 1);
            Rectangle2D.Double ground = new Rectangle2D.Double(cx - 4, feet, 8, 3);
            if (!collidesWithSolid(body) && collidesWithSolid(ground)) {
                return new Point2D.Double(cx, feet);
            }
        }
        return null;
    }

    /** Hueco entre ella y el enemigo tras aparecer detrás de él. */
    private static final double TAKEDOWN_GAP = 6;
    /** En el suelo, lo que puede haber de diferencia de altura entre los centros para rematar. */
    private static final double TAKEDOWN_FLOOR_TOLERANCE = 48;

    /**
     * Esconderse y salir (ver {@link Hideout}). Entrar: en el suelo, delante de un escondite libre, pulsar arriba (el
     * flanco, como en el ascensor). Salir: arriba otra vez, saltar o atacar (si hay alguien a alcance de remate, se
     * le remata, ver {@link #tryTakedown}).
     */
    private void updateHideout(int index, double dt) {
        Player player = players.get(index);
        PlayerInput input = inputs.get(index);
        hideLock[index] -= dt;
        boolean up = input != null && input.moveY() < -Hideout.UP_THRESHOLD;
        boolean upPressed = up && !upHeld[index];
        upHeld[index] = up;
        if (input == null || hideouts.isEmpty()) {
            return;
        }
        if (player.isHidden()) {
            boolean leave = upPressed && hideLock[index] <= 0 || input.wasPressed(Action.JUMP) || input.wasPressed(Action.ATTACK);
            if (leave) {
                Hideout hideout = hideoutOf(player);
                if (hideout != null) {
                    hideout.leave();
                }
                player.setHidden(false);
                hideLock[index] = Hideout.SWITCH_LOCK;
            }
            return;
        }
        if (!upPressed || hideLock[index] > 0 || !player.canHide()) {
            return;
        }
        for (Hideout hideout : hideouts) {
            if (hideout.isFree() && hideout.isInFront(player)) {
                // Antes de entrar: así se sabe quién la ve esconderse.
                rules.playerHid(this, player, List.of(new Point2D.Double(hideout.x(), hideout.feetY())));
                hideout.enter(player);
                player.setHidden(true);
                hideLock[index] = Hideout.SWITCH_LOCK;
                return;
            }
        }
    }

    /** El escondite en el que está ese jugador, o {@code null}. */
    private Hideout hideoutOf(Player player) {
        for (Hideout hideout : hideouts) {
            if (hideout.occupant() == player) {
                return hideout;
            }
        }
        return null;
    }

    /** Los avisos de «Esconderse» y «Salir» sobre los escondites. */
    private void renderHideoutPrompts(Graphics2D g, DeviceType device) {
        for (Player player : players) {
            if (!player.isAlive() || isCutscene()) {
                continue;
            }
            for (Hideout hideout : hideouts) {
                boolean mine = hideout.occupant() == player;
                if (mine || hideout.isFree() && !player.isHidden() && hideout.isInFront(player)) {
                    int x = (int) hideout.x() - camera.viewX() - 54;
                    int y = (int) hideout.feetY() - camera.viewY() - 120;
                    Glyphs.drawPrompt(g, Action.MOVE_UP, mine ? "Salir" : "Esconderse", device, x, y, 26);
                }
            }
        }
    }

    /** Los glifos de los dos remates, encima del conducto. */
    private void renderDuctPrompts(Graphics2D g, DeviceType device) {
        for (Player player : players) {
            DuctTakedown.Option option = isCutscene() || !player.isAlive() ? null : DuctTakedown.find(this, player);
            if (option == null) {
                continue;
            }
            int x = (int) option.grate().x() - camera.viewX() - 110;
            int y = (int) option.duct().box().y - camera.viewY() - 34;
            if (option.canPull()) {
                x += Glyphs.drawPrompt(g, Action.ATTACK, "Subirlo", device, x, y, 26) + 22;
            }
            x += Glyphs.draw(g, Action.MOVE_DOWN, device, x, y, 26) + 4;
            Glyphs.drawPrompt(g, Action.ATTACK, "Caer encima", device, x, y, 26);
        }
    }

    /** Los pasos, carreras y caídas de cada jugador vivo suenan (ver {@link Player#noiseRadius}). */
    private void makeFootstepNoise() {
        for (Player player : players) {
            double radius = player.isAlive() ? player.noiseRadius() : 0;
            if (radius > 0) {
                noise(player.centerX(), player.y + player.height, radius, NoiseKind.STEP);
            }
        }
    }

    /** Un ruido a ras de suelo se «emite» un poco por encima, para que el propio suelo no lo tape. */
    private static final double NOISE_LIFT = 20;

    /** ¿Está donde nadie la ve (escondida, o recién reaparecida en un punto de control)? */
    boolean isConcealed(Player player) {
        return player.isOutOfReach() || rules.isConcealed(player);
    }

    /**
     * Hace un ruido en ({@code x}, {@code y}) que llega a {@code radius} px; con un sólido en medio, la mitad. Lo oyen
     * los enemigos que no están en combate (ver {@link Enemy#hear}). ({@code x}, {@code y}) es el sitio del sonido:
     * para pasos, los pies; los que van a mirar buscan la cara del nivel que hay justo debajo.
     */
    public void noise(double x, double y, double radius, NoiseKind kind) {
        for (Enemy enemy : enemies) {
            if (!enemy.isAlive() || enemy.isAlert()) {
                continue;
            }
            double distance = Math.hypot(enemy.centerX() - x, enemy.centerY() - y);
            double reach = lineOfSight(x, y - NOISE_LIFT, enemy.centerX(), enemy.centerY()) ? radius : radius / 2;
            if (distance <= reach) {
                enemy.hear(x, y, kind);
            }
        }
    }

    /** ¿Se ve de un punto a otro sin que lo tape ningún sólido? */
    boolean lineOfSight(double x1, double y1, double x2, double y2) {
        for (Rectangle2D.Double solid : solids) {
            if (solid.intersectsLine(x1, y1, x2, y2)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Hasta dónde llega un rayo desde ({@code x}, {@code y}) en la dirección
     * ({@code dx}, {@code dy}) (unitaria) antes de chocar con un sólido, como
     * mucho {@code max}. Para el cono de visión de los enemigos.
     */
    double rayLength(double x, double y, double dx, double dy, double max) {
        double best = max;
        for (Rectangle2D.Double s : solids) {
            // Lo que queda más lejos que el rayo no puede cortarlo: con los pisos hay muchos sólidos y muchos rayos.
            if (s.x > x + best || s.x + s.width < x - best || s.y > y + best || s.y + s.height < y - best) {
                continue;
            }
            // Método de las franjas: entrada y salida del rayo en cada eje.
            double tMin = 0;
            double tMax = best;
            double[][] axes = { { x, dx, s.x, s.getMaxX() }, { y, dy, s.y, s.getMaxY() } };
            boolean misses = false;
            for (double[] a : axes) {
                if (Math.abs(a[1]) < 1e-9) {
                    if (a[0] < a[2] || a[0] > a[3]) {
                        misses = true;
                    }
                    continue;
                }
                double t1 = (a[2] - a[0]) / a[1];
                double t2 = (a[3] - a[0]) / a[1];
                tMin = Math.max(tMin, Math.min(t1, t2));
                tMax = Math.min(tMax, Math.max(t1, t2));
            }
            if (!misses && tMin <= tMax) {
                best = tMin;
            }
        }
        return best;
    }

    /** Todo lo sólido del nivel actual. */
    List<Rectangle2D.Double> getSolids() {
        return solids;
    }

    /**
     * ¿Se pueden agarrar los bordes de este sólido con el gancho? Por
     * defecto sí; el nivel marca los que no ({@code noagarre}).
     */
    boolean isGrabbable(Rectangle2D.Double solid) {
        return !notGrabbable.contains(solid);
    }

    /** Los datos del nivel: límites, salas, tramos... Para la IA y las reglas del modo. */
    public Level level() {
        return level;
    }

    /** Las reglas del modo de juego en curso. */
    GameRules rules() {
        return rules;
    }

    List<Enemy> enemies() {
        return enemies;
    }

    List<Player> players() {
        return players;
    }

    /** La entrada del jugador {@code index} en este paso. */
    PlayerInput inputOf(int index) {
        return inputs.get(index);
    }

    SoundPlayer sounds() {
        return sounds;
    }

    /** Entra un enemigo en juego; con el jugador 2 dentro, nace reforzado. */
    void addEnemy(Enemy enemy) {
        if (coop) {
            enemy.applyCoopBuff();
        }
        enemies.add(enemy);
    }

    /** Vuelve el jugador {@code index}, como recién llegado a ese sitio (pies) y con esa vida. */
    void revive(int index, double centerX, double feetY, double health) {
        players.set(index, createPlayer(index, centerX, feetY, health));
    }

    /** Aviso grande en el centro de la pantalla, que se lee un rato y se va. */
    void announce(String text) {
        announceText = text;
        announceTime = 0;
        sounds.play(Sound.PARRY);
    }

    /** Empieza la cinemática final, con la salida en esa zona. */
    EscapeCutscene createEscape(Rectangle2D.Double exit) {
        return new EscapeCutscene(this, exit, width, height);
    }

    /** Fuera enemigos y balas, sin más: lo que viene ahora es una cinemática. */
    void clearCombat() {
        enemies.clear();
        bullets.clear();
    }

    /** ¿Hay una cinemática en marcha? Entonces Salir no pausa: la salta. */
    public boolean isCutscene() {
        return rules.cutscene() != null;
    }

    /** Salta la cinemática en marcha, si la hay. */
    public void skipCutscene() {
        if (isCutscene()) {
            rules.cutscene().skip();
        }
    }

    /** ¿Ha terminado la pantalla (el ascensor, en Historia)? */
    public boolean isComplete() {
        return rules.isComplete();
    }

    /** Tramo del último punto de control: desde ahí se reintenta en Historia. */
    public int checkpoint() {
        return rules.checkpoint();
    }

    /** Nombre del tramo del último punto de control (el del nivel, si no tiene tramos). */
    public String checkpointName() {
        return level.sections().isEmpty() ? level.name()
                : level.sections().get(rules.checkpoint()).name().replace('_', ' ');
    }

    /** Fichero de la pantalla siguiente, o {@code null} si esta es la última hecha. */
    public String nextLevel() {
        return level.next();
    }

    boolean collidesWithSolid(Rectangle2D.Double box) {
        for (Rectangle2D.Double solid : solids) {
            if (solid.intersects(box)) {
                return true;
            }
        }
        return false;
    }

    /**
     * ¿Está a la vista de la cámara, con un margen? Lo que sale (una bala que
     * se pierde) ya no vuelve. El margen deja vivir a la bala de un tirador
     * que dispara desde justo fuera de la vista.
     */
    boolean isOnScreen(Rectangle2D.Double box) {
        return camera.sees(box, VIEW_MARGIN);
    }

    /** El jugador 1; los demás solo existen si entra el coop drop-in. */
    Player getPlayer() {
        return players.get(0);
    }

    /**
     * El jugador vivo más cercano a {@code from}, o {@code null} si todos
     * caen (o están escondidos o en un conducto): los enemigos van a por el que más tienen delante.
     */
    Player nearestLivingPlayer(Entity from) {
        Player nearest = null;
        for (Player player : players) {
            if (player.isAlive() && !player.isOutOfReach() && (nearest == null || from.distanceTo(player) < from.distanceTo(nearest))) {
                nearest = player;
            }
        }
        return nearest;
    }

    /**
     * ¿Está ese jugador dentro de un conducto? Al meterse, las reglas deciden quién lo ha visto (con ella donde aún
     * estaba fuera): los que sí esperan en las salidas; si nadie, la pierden.
     */
    private void updateDuctCover(Player player) {
        Duct now = null;
        for (Duct duct : ducts) {
            if (duct.contains(player.centerX(), player.y + player.height / 2)) {
                now = duct;
            }
        }
        if (now != null && player.duct() == null) {
            List<Point2D.Double> exits = floorBelow(now.exits());
            player.atLastOpenSpot(() -> rules.playerHid(this, player, exits));
        }
        player.enterDuct(now);
    }

    /** Lleva cada salida hasta el suelo que tiene debajo, sin contar los conductos: ahí se espera. */
    private List<Point2D.Double> floorBelow(List<Point2D.Double> exits) {
        List<Point2D.Double> floors = new ArrayList<>();
        for (Point2D.Double exit : exits) {
            double floor = level.height();
            for (Rectangle2D.Double solid : solids) {
                if (!noFooting.contains(solid) && solid.x <= exit.x && solid.getMaxX() >= exit.x && solid.y >= exit.y
                        && solid.y < floor) {
                    floor = solid.y;
                }
            }
            floors.add(new Point2D.Double(exit.x, floor));
        }
        return floors;
    }

    List<Duct> ducts() {
        return ducts;
    }

    /** La ronda en curso, empezando en 1 (0 en los modos sin rondas). */
    public int getRound() {
        return rules.round();
    }

    /** ¿Está muerto todo el mundo? Entonces el tiempo empieza a detenerse. */
    boolean allPlayersDead() {
        for (Player player : players) {
            if (player.isAlive()) {
                return false;
            }
        }
        return true;
    }

    /** ¿Ya está el segundo jugador en la partida? */
    public boolean hasSecondPlayer() {
        return players.size() > 1;
    }

    /**
     * Entra el jugador 2 (coop drop-in): mismo personaje en naranja, con su
     * propia vida, estamina y poder, ligados a su mando vía {@code input}.
     * Todos los enemigos presentes se refuerzan ×1,5 (daño, vida y
     * estamina) y los que nazcan también.
     */
    public void addSecondPlayer(PlayerInput input) {
        if (coop || allPlayersDead() || isCutscene()) {
            return; // Ya está dentro, o la partida (o la pantalla) se está acabando.
        }
        inputs.add(input);
        players.add(createPlayer(1, Player.MAX_HEALTH));
        coop = true;
        for (Enemy enemy : enemies) {
            enemy.applyCoopBuff();
        }
    }

    /**
     * Una explosión en ({@code x}, {@code y}): mata a todo enemigo que alcance a {@code radius} px (también en combate
     * y con estamina; menos a {@code source}), sin atravesar paredes, y no toca a ningún jugador. Hace ruido de
     * distracción a 700 px: los que no pelean van a mirar, pero no entran en combate por oírla.
     */
    void explode(Enemy source, double x, double y, double radius) {
        blasts.add(new Blast(x, y, radius, clock));
        effects.explosion(x, y);
        sounds.play(Sound.EXPLOSION);
        screenShake.shake(SHAKE_EXPLOSION, SHAKE_EXPLOSION_TIME);
        feedback.onExplosion();
        for (Enemy enemy : enemies) {
            if (enemy == source || !enemy.isAlive() || !reachedByBlast(enemy, x, y, radius)) {
                continue;
            }
            enemy.blast(enemy.centerX() >= x ? 1 : -1);
        }
        noise(x, y, EXPLOSION_NOISE, NoiseKind.DISTRACTION);
    }

    /** Hasta dónde se oye una explosión. */
    private static final double EXPLOSION_NOISE = 700;
    /** Distancia (px) a la que un disparo se nota con un pulso corto en el mando. */
    static final double NEARBY_SHOT_RADIUS = 420;

    /**
     * ¿Llega la explosión a ese cuerpo? A menos de {@code radius} del punto más cercano de su caja y sin un sólido
     * entre la explosión y su cabeza, su centro o sus pies.
     */
    private boolean reachedByBlast(Enemy enemy, double x, double y, double radius) {
        Rectangle2D.Double body = enemy.bounds();
        double nearX = Math.clamp(x, body.x, body.getMaxX());
        double nearY = Math.clamp(y, body.y, body.getMaxY());
        if (Math.hypot(nearX - x, nearY - y) > radius) {
            return false;
        }
        for (double ty : new double[] { body.y + 6, body.getCenterY(), body.getMaxY() - 6 }) {
            if (lineOfSight(x, y, enemy.centerX(), ty)) {
                return true;
            }
        }
        return false;
    }

    /** Entra en juego una bala recién disparada. */
    void addBullet(Bullet bullet) {
        bullets.add(bullet);
        effects.muzzle(bullet.getX(), bullet.getY(), bullet.angle(), bullet.getShooter() instanceof Drone);
        sounds.play(Sound.SHOT);
        for (int i = 0; i < players.size(); i++) {
            Player player = players.get(i);
            if (player.isAlive() && Math.hypot(player.centerX() - bullet.getX(), player.centerY() - bullet.getY()) <= NEARBY_SHOT_RADIUS) {
                feedback.onNearbyShot(i);
            }
        }
    }

    /** Porrazos de los enemigos contra los jugadores: alcanza a quien esté en la zona. */
    private void resolveEnemyAttacks() {
        for (Enemy enemy : enemies) {
            Rectangle2D.Double hitbox = enemy.attackHitbox();
            if (hitbox == null) {
                continue;
            }
            for (Player player : players) {
                if (player.isOutOfReach() || !hitbox.intersects(player.bounds())) {
                    continue;
                }
                Player.HitOutcome outcome = player.receiveAttack(enemy, enemy.centerX(), enemy.attackDamageScaled(),
                        enemy.attackPush());
                switch (outcome) {
                    case PERFECT_DODGE -> {
                        enemy.attackResolved();
                        popup("¡ESQUIVA PERFECTA!", player);
                        enemy.dashedThrough(player, true);
                    }
                    case HIT -> enemy.attackLanded();
                    case AVOIDED -> {
                        // Se esquiva solo mientras dura el dash: si el golpe sigue
                        // activo cuando acaba, aún puede dar.
                        enemy.dashedThrough(player, false);
                    }
                }
            }
        }
    }

    /**
     * Parry: la zona de la katana, mientras corta, toca un arma enemiga
     * peligrosa (porra, espada) o una bala. El golpe enemigo ya no da
     * (cuenta como resuelto) y la bala sale devuelta hacia su tirador; el
     * jugador gana poder y puede encadenar. El tajo sigue: si además toca el
     * cuerpo, también le da, en {@link #resolvePlayerAttack}.
     */
    private void resolveParries() {
        for (int i = 0; i < players.size(); i++) {
            Player player = players.get(i);
            Rectangle2D.Double zone = player.attackHitbox();
            if (zone == null) {
                continue;
            }
            for (Enemy enemy : enemies) {
                Line2D.Double weapon = enemy.weapon();
                if (weapon == null || !touches(zone, weapon, enemy.weaponRadius())) {
                    continue;
                }
                player.parryWith(enemy);
                enemy.attackResolved();
                parry(enemy);
                clash(closestPoint(weapon, zone.getCenterX(), zone.getCenterY()), awayFrom(player, enemy), 0, false, i);
            }
            for (Bullet bullet : bullets) {
                if (bullet.isAlive() && !bullet.isReflected() && zone.intersects(bullet.bounds())) {
                    bullet.reflect();
                    player.parryWith(bullet.getShooter());
                    popup("PARRY", player);
                    clash(new Point2D.Double(bullet.getX(), bullet.bounds().getCenterY()), bullet.speedX(), bullet.speedY(), true, i);
                }
            }
        }
    }

    /** ¿El arma (un segmento con grosor) toca la zona? Se ensancha la zona con el grosor: basta para esto. */
    private static boolean touches(Rectangle2D.Double zone, Line2D.Double weapon, double radius) {
        return new Rectangle2D.Double(zone.x - radius, zone.y - radius, zone.width + 2 * radius, zone.height + 2 * radius)
                .intersectsLine(weapon);
    }

    /** El punto del segmento más cercano a (x, y): ahí salta la chispa. */
    private static Point2D.Double closestPoint(Line2D.Double line, double x, double y) {
        double dx = line.x2 - line.x1;
        double dy = line.y2 - line.y1;
        double length2 = dx * dx + dy * dy;
        double t = length2 == 0 ? 0 : Math.clamp(((x - line.x1) * dx + (y - line.y1) * dy) / length2, 0, 1);
        return new Point2D.Double(line.x1 + t * dx, line.y1 + t * dy);
    }

    /** Chispa, temblor pequeño y parada táctil en el punto del choque. */
    private void clash(Point2D.Double where, double dirX, double dirY, boolean bullet, int playerIndex) {
        sparks.add(new Spark(where.x, where.y, clock));
        screenShake.shake(SHAKE_PARRY, SHAKE_PARRY_TIME);
        feedback.onParry(where.x, where.y, dirX, dirY, bullet, playerIndex);
    }

    private void resolveBullets() {
        for (Bullet bullet : bullets) {
            if (!bullet.isAlive()) {
                continue;
            }
            if (bullet.isReflected()) {
                for (Enemy enemy : enemies) {
                    if (enemy.isAlive() && bullet.bounds().intersects(enemy.bounds())) {
                        bullet.destroy();
                        enemy.takeBullet(bullet.speedX(), bullet.speedY());
                        enemy.setHitDirection(bullet.speedX(), bullet.speedY());
                        feedback.onBulletHitCharacter(bullet.getX(), bullet.getY(), bullet.speedX(), bullet.speedY());
                        parry(enemy);
                        break;
                    }
                }
            } else {
                // Una bala solo puede alcanzar a un jugador: al primero que la toca.
                for (Player player : players) {
                    if (!player.isAlive() || player.isOutOfReach() || !bullet.bounds().intersects(player.bounds())) {
                        continue;
                    }
                    switch (player.receiveAttack(bullet.getShooter(), bullet.getX(), bullet.getDamage(), 1)) {
                        case PERFECT_DODGE -> popup("¡ESQUIVA PERFECTA!", player);
                        case HIT -> {
                            player.setHitDirection(bullet.speedX(), bullet.speedY());
                            feedback.onBulletHitCharacter(bullet.getX(), bullet.getY(), bullet.speedX(), bullet.speedY());
                            bullet.destroy();
                        }
                        case AVOIDED -> {
                            // La bala sigue su camino.
                        }
                    }
                    break;
                }
            }
        }
    }

    private void resolvePlayerAttack() {
        for (int i = 0; i < players.size(); i++) {
            Player player = players.get(i);
            Rectangle2D.Double hitbox = player.attackHitbox();
            if (hitbox == null) {
                continue;
            }
            for (Enemy enemy : enemies) {
                // Un golpe que ya le ha dado no se puede parryar a mitad: la zona de golpe dura varios pasos.
                if (enemy.isAlive() && hitbox.intersects(enemy.bounds()) && !player.hasHit(enemy)
                        && enemy.blocksPlayerAttack(player)) {
                    // El enemigo le hace parry: el golpe no cuenta y el jugador se queda sin atacar un rato.
                    player.attackParried();
                    popup("PARRY", enemy);
                    break;
                }
                if (enemy.isAlive() && hitbox.intersects(enemy.bounds()) && player.registerHit(enemy)) {
                    Point2D.Double strike = player.strikeDirection();
                    enemy.setLastAttacker(i);
                    if (enemy.strikeAway(strike.x, strike.y)) {
                        enemy.setHitDirection(strike.x, strike.y);
                        continue; // Cae de un golpe hacia donde iba (el dron): sin vida ni estamina.
                    }
                    boolean wasBroken = enemy.isBroken();
                    int direction = awayFrom(player, enemy);
                    if (player.isFinisher()) {
                        enemy.takeFinisher(player.attackDamage(), player.attackStaminaLoss(), direction, player.attackKnockback());
                    } else {
                        enemy.takeHit(player.attackDamage(), player.attackStaminaLoss(), direction, player.attackKnockback());
                    }
                    enemy.setHitDirection(strike.x, strike.y);
                    announceBreak(enemy, wasBroken);
                }
            }
        }
    }

    /**
     * Onda expansiva de un dash hacia abajo: aturde y empuja a los enemigos
     * cercanos, sin quitar vida. La del dash especial es más ancha y fuerte.
     */
    private void resolveShockwave() {
        for (int i = 0; i < players.size(); i++) {
            Player player = players.get(i);
            Shockwave wave = player.consumeShockwave();
            if (wave == null) {
                continue;
            }
            shockwaveX = player.centerX();
            shockwaveY = player.y + player.height;
            shockwaveAt = clock;
            lastShockwave = wave;
            screenShake.shake(SHAKE_SHOCKWAVE, SHAKE_SHOCKWAVE_TIME);
            feedback.onShockwave(i);
            sounds.play(Sound.SHOCKWAVE);
            effects.dust(shockwaveX, shockwaveY, 1, 7);
            effects.dust(shockwaveX, shockwaveY, -1, 7);

            Rectangle2D.Double area = new Rectangle2D.Double(
                    shockwaveX - wave.width / 2, shockwaveY - Shockwave.HEIGHT, wave.width, Shockwave.HEIGHT);
            for (Enemy enemy : enemies) {
                if (!enemy.isThrown() && area.intersects(enemy.bounds())) {
                    boolean wasBroken = enemy.isBroken();
                    enemy.shockwave(wave, awayFrom(player, enemy));
                    announceBreak(enemy, wasBroken);
                }
            }
        }
    }

    /**
     * El dash especial (y su deslizamiento dañino) atraviesa enemigos
     * hirientes: a cada uno solo le puede dar una vez por pasada.
     */
    private void resolvePiercing() {
        for (int i = 0; i < players.size(); i++) {
            Player player = players.get(i);
            if (!player.isPiercing()) {
                continue;
            }
            for (Enemy enemy : enemies) {
                if (enemy.isAlive() && player.bounds().intersects(enemy.bounds()) && player.registerHit(enemy)) {
                    Point2D.Double strike = player.strikeDirection();
                    enemy.setLastAttacker(i);
                    if (enemy.strikeAway(strike.x, strike.y)) {
                        enemy.setHitDirection(strike.x, strike.y);
                        continue;
                    }
                    boolean wasBroken = enemy.isBroken();
                    enemy.takeHit(player.pierceDamage(), player.pierceStaminaLoss(), awayFrom(player, enemy), player.attackKnockback());
                    enemy.setHitDirection(strike.x, strike.y);
                    announceBreak(enemy, wasBroken);
                }
            }
        }
    }

    /**
     * Recoge los golpes que se han llevado jugadores y enemigos en este paso
     * y hace temblar la pantalla según lo fuertes que han sido. Va antes de
     * quitar a los muertos, para no perderse el golpe que los mata.
     */
    private void resolveImpacts() {
        for (int i = 0; i < players.size(); i++) {
            Player player = players.get(i);
            Entity.Impact impact = player.consumeImpact();
            switch (impact) {
                case NONE, LIGHT -> {
                }
                case HEAVY -> {
                    screenShake.shake(SHAKE_PLAYER_HIT, SHAKE_PLAYER_HIT_TIME);
                    effects.blood(player.centerX(), player.centerY() - 6, (int) Math.signum(player.vx), BLOOD_BASE + 4);
                    feedback.onPlayerHit(player, player.centerX(), player.centerY() - 6, player.hitDirX(), player.hitDirY(), impact, i);
                }
                case FATAL -> {
                    screenShake.shake(SHAKE_PLAYER_DOWN, SHAKE_PLAYER_DOWN_TIME);
                    effects.blood(player.centerX(), player.centerY() - 6, (int) Math.signum(player.vx), BLOOD_MAX);
                    feedback.onPlayerHit(player, player.centerX(), player.centerY() - 6, player.hitDirX(), player.hitDirY(), impact, i);
                }
            }
        }
        for (Enemy enemy : enemies) {
            Entity.Impact impact = enemy.consumeImpact();
            boolean guarded = bleed(enemy, impact);
            if (impact != Entity.Impact.NONE) {
                int attacker = enemy.lastAttacker();
                feedback.onEnemyHit(enemy, enemy.centerX(), enemy.centerY() - 6, enemy.hitDirX(), enemy.hitDirY(), impact, guarded,
                        attacker >= 0 ? attacker : 0);
            }
            switch (impact) {
                case NONE -> {
                }
                case LIGHT -> screenShake.shake(SHAKE_HIT, SHAKE_HIT_TIME);
                case HEAVY -> screenShake.shake(SHAKE_HEAVY, SHAKE_HEAVY_TIME);
                case FATAL -> screenShake.shake(SHAKE_KILL, SHAKE_KILL_TIME);
            }
        }
    }

    /**
     * Sangre o chispas de un golpe a un enemigo: sangre si le ha quitado vida sin
     * guardia (más cuanto más daño; mucha en el 3.º del combo, que es HEAVY, y en
     * la muerte), chispas si lo ha parado la estamina. Con el parry no pasa nada
     * aquí: ya lo cubre el choque.
     */
    private boolean bleed(Enemy enemy, Entity.Impact impact) {
        double lost = enemy.consumeBlood();
        boolean guarded = enemy.consumeGuarded();
        if (impact == Entity.Impact.NONE) {
            return false;
        }
        int dir = enemy.hitDirection();
        if (lost > 0) {
            int count = BLOOD_BASE + (int) Math.round(lost * BLOOD_PER_DAMAGE);
            if (impact == Entity.Impact.HEAVY) {
                count = (int) (count * BLOOD_HEAVY);
            } else if (impact == Entity.Impact.FATAL) {
                count = (int) (count * BLOOD_FATAL);
            }
            effects.blood(enemy.centerX(), enemy.centerY() - 6, dir, Math.min(BLOOD_MAX, count));
        } else if (guarded) {
            effects.sparks(enemy.centerX() - dir * 14, enemy.centerY() - 10, -dir, 5);
        }
        return guarded;
    }

    /** El dash especial devuelve las balas que toca, como un parry. */
    private void reflectBulletsOnSpecialDash() {
        for (int i = 0; i < players.size(); i++) {
            Player player = players.get(i);
            if (!player.isSpecialDashing()) {
                continue;
            }
            for (Bullet bullet : bullets) {
                if (bullet.isAlive() && !bullet.isReflected() && bullet.bounds().intersects(player.bounds())) {
                    bullet.reflect();
                    sounds.play(Sound.PARRY);
                    popup("DEVUELTA", player);
                    feedback.onParry(bullet.getX(), bullet.getY(), bullet.speedX(), bullet.speedY(), true, i);
                }
            }
        }
    }

    /** Un enemigo lanzado que choca con otro les hace daño a los dos. */
    private void resolveThrownEnemies() {
        for (Enemy projectile : enemies) {
            if (!projectile.isThrown()) {
                continue;
            }
            for (Enemy other : enemies) {
                if (other != projectile && other.isAlive() && projectile.bounds().intersects(other.bounds())) {
                    other.hitByThrown(projectile);
                    break;
                }
            }
        }
    }

    /** Quien se desliza pasa por debajo de los enemigos y los tumba. */
    private void resolveSlideTrips() {
        for (Player player : players) {
            if (!player.isSliding()) {
                continue;
            }
            for (Enemy enemy : enemies) {
                if (enemy.isAlive() && !enemy.isThrown() && player.bounds().intersects(enemy.bounds())
                        && player.passUnder(enemy)) {
                    boolean wasBroken = enemy.isBroken();
                    enemy.trip(TRIP_STAMINA_LOSS);
                    announceBreak(enemy, wasBroken);
                }
            }
        }
    }

    /**
     * Los enemigos son sólidos para el jugador: si se solapan, se le aparta
     * hacia su lado. No, mientras atraviesa: el dash normal y todo lo que
     * perfora (dash especial), se desliza o va con el gancho. Los tumbados no
     * estorban.
     */
    private void pushPlayerOutOfEnemies() {
        for (Player player : players) {
            if (player.isDashing() || player.isPiercing() || player.isSliding() || player.isHooking()
                    || !player.isAlive() || player.isOutOfReach()) {
                continue;
            }
            for (Enemy enemy : enemies) {
                if (!enemy.blocksPlayer() || !player.bounds().intersects(enemy.bounds())) {
                    continue;
                }
                double oldX = player.x;
                player.x = player.centerX() < enemy.centerX() ? enemy.x - player.width : enemy.x + enemy.width;
                // Contra una pared no cabe por ese lado: se le deja donde estaba.
                if (collidesWithSolid(player.bounds())) {
                    player.x = oldX;
                }
            }
        }
    }

    /**
     * Mira quién acaba de caer. Si queda alguien en pie, se avisa y el tiempo
     * se frena un momento; si no queda nadie, no hay aviso: es el final.
     */
    private void resolveFalls() {
        for (int i = 0; i < players.size(); i++) {
            if (players.get(i).consumeFall() && !allPlayersDead()) {
                // El jugador 2 aún no tiene personaje propio: es la misma Eclipse en naranja.
                downedText = (i == 0 ? "Eclipse" : "Jugador " + (i + 1)) + " ha caído";
                downedTime = 0;
            }
        }
    }

    /** ¿Está el tiempo frenado porque acaba de caer un compañero? */
    private boolean isDownedPause() {
        return downedTime < DOWNED_TIME;
    }

    /** Hace sonar el momento en que el tiempo se frena y el momento en que se suelta. */
    private void announceTimeChange() {
        boolean slow = anyCounterWindow() || isDownedPause() || allPlayersDead();
        if (slow != timeSlowed) {
            timeSlowed = slow;
            sounds.play(slow ? Sound.TIME_SLOWS : Sound.TIME_RESUMES);
        }
    }

    /** ¿Algún jugador en contraataque? Entonces el mundo va a cámara lenta. */
    private boolean anyCounterWindow() {
        for (Player player : players) {
            if (player.isInCounterWindow()) {
                return true;
            }
        }
        return false;
    }

    /** Hacia dónde empujar a {@code target} para alejarlo de {@code from}: 1 o -1. */
    private static int awayFrom(Entity from, Entity target) {
        return target.centerX() >= from.centerX() ? 1 : -1;
    }

    /** Avisa con un texto si el enemigo se acaba de quedar sin estamina. */
    private void announceBreak(Enemy enemy, boolean wasBroken) {
        if (!wasBroken && enemy.isBroken()) {
            popup("¡ROTO!", enemy);
        }
    }

    /** Efecto común de cualquier parry: aturde al enemigo y le quita estamina. */
    private void parry(Enemy enemy) {
        enemy.parried();
        popup(enemy.isBroken() ? "¡ROTO!" : "PARRY", enemy);
    }

    private Player createPlayer(int index, double health) {
        Point2D.Double at = rules.spawnPoint(this, index);
        return createPlayer(index, at.x, at.y, health);
    }

    private Player createPlayer(int index, double centerX, double feetY, double health) {
        Player player = new Player(centerX, feetY, index == 1, health, sounds);
        player.x -= player.width / 2; // Los sitios de salida son el centro de los pies.
        player.fitInto(this); // Junto a un compañero metido en un conducto, sale ya agachado.
        return player;
    }

    void popup(String text, Entity where) {
        popups.add(new Popup(text, where.centerX(), where.y - 50, clock));
    }

    private void renderPopups(Graphics2D g) {
        g.setFont(g.getFont().deriveFont(Font.BOLD, 22f));
        for (Popup popup : popups) {
            double age = (clock - popup.createdAt()) / POPUP_TIME;
            int alpha = (int) (255 * (1 - age));
            g.setColor(new Color(255, 255, 255, Math.max(alpha, 0)));
            int textWidth = g.getFontMetrics().stringWidth(popup.text());
            g.drawString(popup.text(), (int) (popup.x() - textWidth / 2.0), (int) (popup.y() - age * 30));
        }
    }

    /** Anillo que se abre desde los pies del jugador y se desvanece. */
    private void renderShockwave(Graphics2D g) {
        double age = (clock - shockwaveAt) / SHOCKWAVE_VISUAL_TIME;
        if (age >= 1 || lastShockwave == null) {
            return;
        }
        int radiusX = (int) (lastShockwave.width / 2 * age);
        int radiusY = (int) (Shockwave.HEIGHT * age);
        g.setColor(new Color(SHOCKWAVE.getRed(), SHOCKWAVE.getGreen(), SHOCKWAVE.getBlue(), (int) (255 * (1 - age))));
        g.setStroke(new BasicStroke(4));
        g.drawArc((int) shockwaveX - radiusX, (int) shockwaveY - radiusY, radiusX * 2, radiusY * 2, 0, 180);
        g.setStroke(new BasicStroke());
    }

    /** Aviso grande de quién ha caído («Eclipse ha caído»): fijo mientras el tiempo va frenado y luego se desvanece. */
    private void renderDowned(Graphics2D g) {
        double opacity = Math.min(1, 1 - (downedTime - DOWNED_TIME) / DOWNED_FADE);
        if (opacity <= 0) {
            return;
        }
        int alpha = (int) (255 * opacity);
        g.setFont(g.getFont().deriveFont(Font.BOLD, 56f));
        int left = (width - g.getFontMetrics().stringWidth(downedText)) / 2;
        int baseline = height / 3;
        g.setColor(new Color(0, 0, 0, alpha)); // Sombra: que se lea encima de cualquier cosa.
        g.drawString(downedText, left + 3, baseline + 3);
        g.setColor(new Color(HEART.getRed(), HEART.getGreen(), HEART.getBlue(), alpha));
        g.drawString(downedText, left, baseline);
    }

    /** Aviso del modo de juego («ASCENSOR ACTIVO»), arriba en el centro, que se desvanece. */
    private void renderAnnouncement(Graphics2D g) {
        double opacity = Math.min(1, 1 - (announceTime - ANNOUNCE_TIME) / ANNOUNCE_FADE);
        if (announceText == null || opacity <= 0) {
            return;
        }
        int alpha = (int) (255 * opacity);
        g.setFont(g.getFont().deriveFont(Font.BOLD, 40f));
        int left = (width - g.getFontMetrics().stringWidth(announceText)) / 2;
        int baseline = height / 4;
        g.setColor(new Color(0, 0, 0, alpha));
        g.drawString(announceText, left + 3, baseline + 3);
        g.setColor(new Color(ANNOUNCE.getRed(), ANNOUNCE.getGreen(), ANNOUNCE.getBlue(), alpha));
        g.drawString(announceText, left, baseline);
    }

    private void renderHud(Graphics2D g, DeviceType device) {
        // Ronda actual, arriba a la derecha, con el mismo estilo de texto
        // del resto del HUD (18 px, para que se lea sin esfuerzo).
        g.setColor(TEXT);
        g.setFont(g.getFont().deriveFont(Font.PLAIN, 18f));
        String roundText = rules.hudText();
        g.drawString(roundText, width - g.getFontMetrics().stringWidth(roundText) - 24, 32);
        rules.renderHud(g, device, width);

        // Un bloque de HUD por jugador (corazones + barras + iconos),
        // apilados: con el jugador 2, el suyo va debajo.
        int rowHeight = 108;
        for (int i = 0; i < players.size(); i++) {
            renderPlayerHud(g, players.get(i), device, i * rowHeight);
        }
        renderHideoutPrompts(g, device);
        renderDuctPrompts(g, device);

        // Abajo, en la franja del suelo: botones y, encima, las combinaciones.
        int size = 24;
        int x = 24;
        int y = height - 31;
        Action[] shown = { Action.JUMP, Action.ATTACK, Action.DASH, Action.CROUCH, Action.SPECIAL, Action.HEAL, Action.HOOK, Action.EXIT };
        for (Action action : shown) {
            x += Glyphs.drawPrompt(g, action, action == Action.EXIT ? "Pausa" : action.getLabel(), device, x, y, size) + 20;
        }
        g.setColor(TEXT);
        // A 18 px la ayuda no cabe en una línea: va partida en dos, por
        // encima de la fila de glifos (cuyo borde superior queda en y - 24).
        g.setFont(g.getFont().deriveFont(Font.PLAIN, 18f));
        String move = device == DeviceType.KEYBOARD ? "WASD" : "stick o cruceta";
        g.drawString("Moverse: " + move + "   ·   Correr: mantener Dash"
                + "   ·   Deslizarse: agachado + Dash, al agacharse corriendo o al agacharse al caer", 24, y - 57);
        g.drawString("Caer rápido: abajo en el aire   ·   Onda: Dash abajo en el aire"
                + "   ·   Especial: mantener y soltar", 24, y - 33);
    }

    /**
     * El bloque de HUD de un jugador: corazones, barras de poder y de
     * lanzamiento, iconos de recarga y, en el contraataque, los
     * controles disponibles encima del personaje.
     *
     * @param top desplazamiento vertical: el jugador 2 se apila debajo.
     */
    private void renderPlayerHud(Graphics2D g, Player player, DeviceType device, int top) {
        // Vida en corazones (cuadrados, por ahora). Un corazón a medias se
        // rellena solo en parte: la cura puede devolver fracciones.
        for (int i = 0; i < Player.MAX_HEALTH; i++) {
            int left = 24 + i * 34;
            double fill = Math.clamp(player.getHealth() - i, 0, 1);
            g.setColor(HEART_EMPTY);
            g.fillRoundRect(left, 20 + top, 26, 26, 8, 8);
            g.setColor(HEART);
            g.fillRoundRect(left, 20 + top, (int) (26 * fill), 26, 8, 8);
        }

        // Poder (con una marca por cada dash especial que cabe) y lanzamiento (una por cada uno).
        drawBar(g, 54 + top, 12, player.getPower(), Player.MAX_POWER, Player.SPECIAL_COST, POWER, POWER_EMPTY);
        drawBar(g, 70 + top, 8, player.getThrowPower(), Player.MAX_THROW_POWER, Player.THROW_COST,
                THROW_POWER, THROW_POWER_EMPTY);
        renderCooldownIcons(g, player, top);

        // Controles abajo. En el contraataque, encima del jugador, solo los
        // que se pueden usar y con lo que hacen en ese momento.
        if (player.isCounterAvailable()) {
            int size = 30;
            int x = (int) Math.clamp(player.centerX() - camera.viewX() - 230, 10, width - 480);
            int y = (int) player.y - camera.viewY() - 100;
            x += Glyphs.drawPrompt(g, Action.ATTACK, "Golpear", device, x, y, size) + 24;
            x += Glyphs.drawPrompt(g, Action.JUMP, "Rebotar", device, x, y, size) + 24;
            if (player.canThrow()) {
                Glyphs.drawPrompt(g, Action.THROW, "Lanzar", device, x, y, size);
            }
        }
    }

    /** Barra del ancho de los corazones, con una marca por cada uso ({@code cost}) que cabe en ella. */
    private static void drawBar(Graphics2D g, int y, int barHeight, double value, double max, double cost,
            Color full, Color empty) {
        int barWidth = (int) (Player.MAX_HEALTH * 34 - 8);
        g.setColor(empty);
        g.fillRect(24, y, barWidth, barHeight);
        g.setColor(full);
        g.fillRect(24, y, (int) (barWidth * value / max), barHeight);
        g.setColor(BACKGROUND);
        for (double mark = cost; mark < max; mark += cost) {
            g.fillRect(24 + (int) (barWidth * mark / max) - 1, y, 2, barHeight);
        }
    }

    /**
     * Iconos de recarga debajo de las barras, estilo Cyberpunk 2077:
     * solo se ven mientras se recargan; cuando están listos, desaparecen.
     */
    private void renderCooldownIcons(Graphics2D g, Player player, int top) {
        int size = 22;
        int y = 84 + top;
        int x = 24;
        x = drawCooldownIcon(g, x, y, size, "onda", player.getShockwaveCooldown(), Player.SHOCKWAVE_COOLDOWN);
        drawCooldownIcon(g, x, y, size, "cura", player.getHealCooldown(), Player.HEAL_COOLDOWN);
    }

    /**
     * Dibuja un icono de habilidad en recarga: cuadrado oscuro con el borde
     * rellenando según falta poco para estar lista, y el nombre debajo.
     *
     * @return la x donde dejar sitio al siguiente icono.
     */
    private int drawCooldownIcon(Graphics2D g, int x, int y, int size, String name, double remaining, double total) {
        if (remaining <= 0) {
            return x + size + 8; // Lista: no se muestra.
        }
        double fraction = 1 - remaining / total; // De 0 (empezando) a 1 (lista).
        g.setColor(POWER_EMPTY);
        g.fillRect(x, y, size, size);
        // Relleno que sube desde abajo a medida que se recarga.
        int fillHeight = (int) (size * fraction);
        g.setColor(new Color(POWER.getRed(), POWER.getGreen(), POWER.getBlue(), 160));
        g.fillRect(x, y + size - fillHeight, size, fillHeight);
        g.setColor(TEXT);
        // A 14 px el número sigue cabiendo en el cuadrado de 22 px.
        g.setFont(g.getFont().deriveFont(Font.PLAIN, 14f));
        g.drawString(String.format("%.1f", remaining), x + 2, y + size - 3);
        return x + size + 8;
    }
}
