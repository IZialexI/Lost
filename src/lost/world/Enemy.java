package lost.world;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import lost.audio.Sound;
import lost.audio.SoundPlayer;
import lost.sprite.Animation;
import lost.sprite.SegmentTrack.Segment;
import lost.sprite.Sprite;

/**
 * Lo que comparten todos los enemigos: vida, estamina, aturdimiento y el
 * estado de "lanzado" tras una esquiva perfecta. Cada tipo de enemigo decide
 * en {@link #think} cómo se mueve y ataca.
 * <p>
 * <b>Estamina</b> (como la postura de un souls-like): hace de escudo.
 * Mientras le quede, cada golpe le quita sobre todo estamina y muy poca
 * vida. Baja con los golpes y mucho más con los parrys, y se recupera sola
 * si se le deja tranquilo un rato; la vida no se recupera nunca. Si la
 * estamina llega a cero, el enemigo queda <em>roto</em>: aturdido mucho más
 * tiempo y recibiendo el doble de daño.
 * <p>
 * Cada tipo aguanta la estamina distinto ({@code staminaWeakness}): el
 * tirador la pierde rápido y el bruto cuesta más romperlo.
 * <p>
 * Los golpes normales no interrumpen sus ataques: para cortarlos hay que
 * hacerle parry. Así el parry tiene sentido y no basta con aporrear el botón.
 * La excepción es el último golpe del combo, cuyo efecto depende del
 * {@link Size tamaño} (ver {@link #takeFinisher}).
 */
abstract class Enemy extends Entity {

    /** Categoría de tamaño: decide qué le hace el último golpe del combo del jugador. */
    enum Size { SMALL, MEDIUM, LARGE }

    /**
     * Si sabe que hay jugadores (sigilo). Sin activar ({@code DORMANT}) no
     * pelea: se queda en su sitio o patrulla, con su campo de visión a la
     * vista. Si ve a un jugador pasa a {@code NOTICING} (el «!» de aviso) y a
     * los {@link #NOTICE_TIME} entra en combate ({@code ALERT}). Un golpe que
     * no lo mata (derribo, onda, patada) lo pone en combate al momento.
     * Si al acabar ese tiempo ya no la ve ni la oye, no entra en combate: pasa a
     * {@code SEARCHING} (va al sitio, mira alrededor y vuelve a su ronda; el «?»).
     * Mientras no está en combate no tiene barras y <b>muere de un golpe</b>.
     */
    enum Awareness { DORMANT, NOTICING, SEARCHING, ALERT }

    /** Las fases de {@code SEARCHING}: ir al sitio, mirar alrededor y volver a donde estaba. */
    private enum Search { GOING, LOOKING, RETURNING }

    /** Cuánto tiempo sigue «oyendo» un ruido de pasos desde la última vez que sonó. */
    private static final double HEARD_MEMORY = 0.3;
    /** Andando a mirar un ruido, o volviendo: más deprisa que de ronda, sin correr. */
    private static final double SEARCH_SPEED = 120;
    /** Lo que mira alrededor al llegar, y cada cuánto se gira. */
    static final double LOOK_TIME = 3;
    private static final double LOOK_TURN_TIME = 1;
    /** Tope de cada trayecto (ir o volver): si no llega, lo deja y sigue con lo suyo. */
    static final double SEARCH_TRAVEL_LIMIT = 10;
    /** Andando a esperar fuera de un escondite: casi como perseguir. */
    private static final double STAKEOUT_SPEED = 170;
    /** Al salir ella de su escondite, lo que tardan en atacar la primera vez: que no sea una trampa injusta. */
    static final double STAKEOUT_GRACE = 0.4;
    /** Lo que se queda mirando una rejilla abierta. */
    static final double GRATE_STARE = 2;
    /** El «!» se queda un momento al entrar en combate. */
    private static final double EXCLAIM_TIME = 0.5;
    // Campo de visión sin activar: un cono hacia donde mira, que tapan los sólidos.
    static final double VISION_RANGE = 520;
    static final double VISION_HALF_ANGLE = Math.toRadians(32);
    /** Los ojos, a esta parte del alto desde arriba. */
    private static final double EYE_HEIGHT = 0.15;
    /** Rayos con los que se dibuja el cono (cada uno se corta en el primer sólido). */
    private static final int VISION_RAYS = 28;
    private static final Color VISION_LIGHT = new Color(255, 236, 170, 34);
    private static final Color VISION_NOTICING = new Color(255, 120, 60, 60);
    /**
     * La luz del cono en la capa de luz. Se pide más larga y abierta de lo que ve y se recorta a lo que ve:
     * así llega con fuerza hasta los bordes en vez de apagarse justo donde aún te pueden ver.
     */
    private static final double VISION_GLOW_LENGTH_FACTOR = 1.3;
    private static final double VISION_GLOW_EXTRA_ANGLE = Math.toRadians(13);
    private static final double VISION_GLOW = 0.6;
    private static final double VISION_GLOW_NOTICING = 0.85;
    private static final Color EXCLAIM_COLOR = new Color(255, 70, 50);
    private static final Color SEARCH_COLOR = new Color(255, 190, 40);
    /** Patrulla sin activar: despacio, y se para un momento en cada punta antes de girarse. */
    private static final double PATROL_SPEED = 70;
    private static final double PATROL_PAUSE = 1.2;

    private static final double MAX_STAMINA = 100;
    /**
     * El buff coop (entra el jugador 2) multiplica vida y estamina por esto...
     * Se aplica como estado ({@code buffed}), no copiando valores sueltos.
     */
    static final double COOP_BUFF_SCALE = 1.5;
    /**
     * ...y el daño solo por esto: con el daño nuevo (3 el porrazo y la bala),
     * a ×1,5 un solo combo del guardia pesado mataba de una vez a un jugador
     * con la vida llena. Dos jugadores ya reparten la atención de los enemigos.
     */
    static final double COOP_DAMAGE_SCALE = 1.25;
    private static final double PARRY_STAMINA_LOSS = 35;
    /** Parte del daño que llega a la vida mientras queda estamina. */
    private static final double SHIELDED_DAMAGE = 0.25;
    private static final double STAMINA_REGEN_PER_SECOND = 25;
    /** Segundos sin perder estamina antes de que empiece a recuperarse. */
    private static final double STAMINA_REGEN_DELAY = 1.5;

    /** Para los efectos: sangre y chispas del último golpe, hasta que {@link World} las recoge. */
    private double blood;
    private boolean guarded;
    private boolean loudKill;
    private int hitDirection = 1;

    private static final double PARRY_STUN = 0.25;
    private static final double BROKEN_STUN = 1.6;
    private static final double BROKEN_DAMAGE_MULTIPLIER = 2;

    /**
     * Golpe al estrellarse tras ser lanzado, y al enemigo contra el que choque.
     * Sirve para romper la guardia, no para matar: quita algo más de estamina que
     * el especial a plena carga (40), pero la mitad de vida que un golpe normal.
     */
    private static final double THROW_IMPACT_DAMAGE = 0.5;
    private static final double THROW_IMPACT_STAMINA_LOSS = 45;
    private static final double THROW_LANDING_STUN = 0.6;

    private static final double HIT_KNOCKBACK = 200;

    // Navegación (ver NavGraph y Traversal).
    /** Cada cuánto recalcula la ruta hacia el jugador: no hace falta en cada fotograma. */
    private static final double REPLAN_TIME = 0.4;
    /** Ya ha llegado al sitio donde empieza un movimiento si está a menos de esto. */
    private static final double ARRIVE_DISTANCE = 8;
    /** Velocidad mínima de caída al tocar suelo para levantar polvo 2×2. */
    private static final double LAND_DUST_SPEED = 380;
    /** Velocidad corriendo pared arriba (el ninja), y lo que tarda luego en pasar por encima. */
    private static final double WALL_RUN_SPEED = 700;
    private static final double WALL_PULL_TIME = 0.2;
    /**
     * Estamina que pierde al caer al suelo si le han tirado mientras escalaba
     * (con su debilidad): se ha llevado el golpe sin guardia y además el porrazo contra el suelo.
     */
    static final double CLIMB_FALL_STAMINA = 30;
    /** Segundos tumbado tras un derribo, incluido lo que tarda en levantarse. */
    static final double KNOCKDOWN_TIME = 0.8;
    /** Cuánto mira por delante de los pies para no bajarse de un borde. */
    private static final double LEDGE_PROBE = 6;

    // Último golpe del combo, según el tamaño. Los empujes son velocidades
    // reales, sin escalar por área: así uno grande roto vuela como uno mediano.
    private static final double FINISHER_PUSH = 480;
    private static final double FINISHER_FAR_PUSH = 1100;
    /** A los medianos les quita más estamina, pero no los rompe de golpe. */
    private static final double FINISHER_MEDIUM_STAMINA = 2.5;
    /** A los grandes solo les hace más daño, tanto a la vida como a la estamina. */
    private static final double FINISHER_LARGE_DAMAGE = 1.5;

    /**
     * Área del tirador. Un enemigo así de grande recibe los empujes tal cual;
     * uno más grande, menos, en proporción a su área: el bruto, casi la mitad.
     */
    private static final double PUSH_REFERENCE_AREA = 40 * 62;
    /**
     * Lo rápido que cambia de velocidad. Se frena con esto tras un empujón y
     * arranca con esto al andar, así los empujones se notan y se pasan solos.
     */
    private static final double ACCELERATION = 1500;
    private static final double HURT_FLASH_TIME = 0.12;

    private static final Color HURT_TINT = new Color(255, 60, 70, 190);
    /** Aviso de que va a golpear: parpadea en este naranja. */
    protected static final Color WINDUP_TINT = new Color(255, 150, 40, 190);
    private static final Color STUN_COLOR = new Color(255, 225, 90);
    private static final Color HEALTH_COLOR = new Color(220, 60, 60);
    private static final Color STAMINA_COLOR = new Color(240, 200, 60);
    private static final Color BROKEN_COLOR = new Color(255, 120, 30);
    private static final Color BAR_BACKGROUND = new Color(0, 0, 0, 150);

    private final Size size;
    private final String sprites;
    /** Tambaleo al recibir golpes (solo dibujo). */
    private final HitStagger stagger = new HitStagger();
    // Cómo y dónde estaba al morir: decide cómo cae el cuerpo (ver fallen()).
    private boolean diedAirborne;
    private int deathFacing;
    /** Su cuerpo no queda a la vista (se lo llevan por un conducto). */
    private boolean noCorpse;
    private final Animation stunnedAnimation;
    private final Animation thrownAnimation;
    /** Caer, quedarse tumbado y levantarse: una sola tira que dura lo que el derribo. */
    private final Animation knockedAnimation;
    /** Segundos que le quedan tumbado. */
    private double knockdown;
    /** Segundos que lleva en juego: marca el ritmo de las animaciones que se repiten. */
    protected double age;
    private double maxHealth;
    private double health;
    /** Multiplica la estamina que pierde: más de 1 se rompe antes; menos de 1 aguanta más. */
    private final double staminaWeakness;
    /** La estamina máxima real: la base, o ×1,5 con el buff coop. */
    private double maxStamina = MAX_STAMINA;
    /** Multiplica los empujes que recibe; sale de su tamaño. */
    private final double pushScale;
    private double stamina = MAX_STAMINA;
    private double staminaRegenDelay;
    private double stun;
    private boolean broken;
    private boolean thrown;
    private double hurtFlash;
    /** Reforzado por el coop: más daño, vida y estamina (ver {@link #applyCoopBuff}). */
    private boolean buffed;
    private Awareness awareness = Awareness.ALERT;
    /** Segundos que lleva viendo al jugador (en {@code NOTICING}). */
    private double noticeTime;
    /** Cuenta atrás del «!» tras entrar en combate. */
    private double exclaim;
    // Escondites: dónde la vio por última vez (en combate), dónde espera si la vio esconderse y el margen al salir ella.
    private double knownX = Double.NaN;
    private double knownFeetY;
    private double restX = Double.NaN;
    private double restFeetY;
    private Player stakeOwner;
    private double stakeX;
    private double stakeFeetY;
    private double hideoutAt;
    private double graceLeft;
    /** Rejillas abiertas que ya ha mirado, y lo que le queda de mirar la última. */
    private final Set<Object> seenGrates = new HashSet<>();
    private double grateStare;
    /** Segundos que le quedan de seguir oyendo el último ruido de pasos. */
    private double heardTimer;
    /** Dónde la vio o la oyó por última vez (centro de los pies), mientras se da cuenta. */
    private double spotX = Double.NaN;
    private double spotFeetY;
    // Buscando (SEARCHING): adónde va, en qué fase está y cuánto lleva.
    private Search search = Search.GOING;
    private double lookX;
    private double lookFeetY;
    private double searchTimer;
    private double travelTimer;
    /** Donde estaba al salir a mirar: a ese sitio vuelve para retomar su ronda. */
    private double homeX = Double.NaN;
    private double homeFeetY;
    /** Patrulla sin activar: entre estas dos x (centro); {@code NaN} si se queda quieto. */
    private double patrolLeft = Double.NaN;
    private double patrolRight = Double.NaN;
    private double patrolPause;
    /** Retraso antes de empezar la ronda (para desfasarlas). */
    private double idleDelay;
    /** Sin ronda por falta de sitio: se gira de vez en cuando, cada {@code idleTurnEvery} segundos. */
    private boolean turnsInPlace;
    private double idleTurn;
    private double idleTurnEvery;
    /** No anda más allá del borde de lo que pisa (el guardia ligero de una plataforma no se tira). */
    private boolean keepsToLedges;

    /** Segundos que lleva queriendo darse la vuelta (ver {@link #turnToward}). */
    private double turnTimer;

    /** Movimiento en curso para subir un borde o saltar un hueco; {@code null} si anda normal. */
    private Traversal traversal;
    /** El siguiente paso de la ruta hacia el jugador; {@code null} si no hace falta (o no hay). */
    private NavGraph.Link route;
    /** Cuenta atrás para recalcular la ruta; empieza a destiempo para que no la calculen todos a la vez. */
    private double replanTimer = Math.random() * REPLAN_TIME;
    /** Se está dejando caer de un borde a propósito: el que no se baja de su plataforma esta vez sí. */
    private boolean droppingOnPurpose;
    /** Le han tirado mientras escalaba: al tocar el suelo pierde estamina. */
    private boolean fallingFromClimb;
    private final Animation climbAnimation;
    private final Animation jumpAnimation;
    /** Tiras opcionales para saltos con cuerpo; si aún no existen, se reutiliza la postura equivalente de {@code saltar}. */
    private final Animation jumpCrouchAnimation;
    private final Animation jumpLandAnimation;
    /** Barrido del arma entre el paso anterior y el actual, cuando está en fase activa de golpe. */
    private final WeaponTracker weaponTracker = new WeaponTracker();

    /** Velocidad a la que quiere andar; la decide {@link #think}. */
    protected double walkSpeed;

    /**
     * @param sprites carpeta con sus animaciones; los que andan tienen «aturdido», «lanzado», «derribado», «trepar» y
     *                «saltar». {@code null} para quien no las necesita (el dron vuela y cae de un golpe).
     */
    protected Enemy(double x, double feetY, double width, double height, Size size, double maxHealth,
            double staminaWeakness, String sprites, SoundPlayer sounds) {
        super(x, feetY, width, height, sounds);
        this.stunnedAnimation = groundAnimation(sprites, "aturdido");
        this.thrownAnimation = groundAnimation(sprites, "lanzado");
        this.knockedAnimation = groundAnimation(sprites, "derribado");
        this.climbAnimation = groundAnimation(sprites, "trepar");
        this.jumpAnimation = groundAnimation(sprites, "saltar");
        this.jumpCrouchAnimation = optionalAnimation(sprites, "salto_agacharse");
        this.jumpLandAnimation = optionalAnimation(sprites, "aterrizar");
        this.size = size;
        this.sprites = sprites;
        this.maxHealth = maxHealth;
        this.health = maxHealth;
        this.staminaWeakness = staminaWeakness;
        this.pushScale = PUSH_REFERENCE_AREA / (width * height);
    }

    private static Animation groundAnimation(String sprites, String name) {
        return sprites == null ? null : Animation.load(sprites + "/" + name);
    }

    protected static Animation optionalAnimation(String sprites, String name) {
        return sprites == null ? null : Animation.loadOptional(sprites + "/" + name);
    }

    /**
     * El buff coop: daño, vida y estamina a ×1,5. También a los que ya
     * estaban, escalando lo que tienen para no curar de más.
     */
    void applyCoopBuff() {
        if (buffed) {
            return;
        }
        buffed = true;
        maxHealth *= COOP_BUFF_SCALE;
        health *= COOP_BUFF_SCALE;
        maxStamina *= COOP_BUFF_SCALE;
        stamina *= COOP_BUFF_SCALE;
    }

    boolean isBuffed() {
        return buffed;
    }

    /** Lo deja sin activar: quieto (o patrullando) hasta que vea a alguien (ver {@link Awareness}). */
    void sleep() {
        awareness = Awareness.DORMANT;
    }

    /** Sin activar, va y viene entre esas dos x (centro de los pies). */
    void patrol(double left, double right) {
        patrolLeft = left;
        patrolRight = right;
    }

    /**
     * Como {@link #patrol(double, double)}, pero empieza quieto {@code delay} segundos: así no van todos a la vez.
     */
    void patrol(double left, double right, double delay) {
        patrol(left, right);
        idleDelay = delay;
    }

    /** Sin sitio para una ronda: se queda donde está, pero se gira cada {@code every} segundos (la primera, a los {@code first}). */
    void lookAround(double first, double every) {
        turnsInPlace = true;
        idleTurn = first;
        idleTurnEvery = every;
    }

    /** Segundos que tarda en entrar en combate desde que se da cuenta: cada tipo, a lo suyo. */
    protected abstract double noticeTime();

    /** Ha visto a un jugador: en {@link #noticeTime} entra en combate (si sigue viéndolo u oyéndolo). */
    void notice() {
        if (awareness == Awareness.DORMANT || awareness == Awareness.SEARCHING) {
            startNoticing();
        }
    }

    private void startNoticing() {
        awareness = Awareness.NOTICING;
        noticeTime = 0;
        spotX = Double.NaN;
        sounds.play(Sound.ALERT);
    }

    /**
     * Ha oído algo en ({@code x}, {@code feetY}). Un {@code STEP} (pasos) lo gira hacia allí y empieza a darse cuenta,
     * como si la viera; una {@code DISTRACTION} lo manda a mirar. En combate no hace caso.
     */
    void hear(double x, double feetY, NoiseKind kind) {
        if (awareness == Awareness.ALERT || !isAlive() || thrown) {
            return;
        }
        if (kind == NoiseKind.DISTRACTION) {
            if (awareness != Awareness.NOTICING) {
                investigate(x, feetY);
            }
            return;
        }
        heardTimer = HEARD_MEMORY;
        if (awareness != Awareness.NOTICING) {
            startNoticing();
        }
        spotX = x;
        spotFeetY = feetY;
        facing = x >= centerX() ? 1 : -1;
    }

    /**
     * Sale a mirar ese sitio: va andando (por su ruta), mira alrededor {@link #LOOK_TIME} segundos y vuelve a su ronda.
     * Sin armas fuera: no está en combate.
     */
    void investigate(double x, double feetY) {
        if (awareness == Awareness.ALERT) {
            cancelAttack();
        }
        if (Double.isNaN(homeX)) {
            homeX = centerX();
            homeFeetY = y + height;
        }
        awareness = Awareness.SEARCHING;
        search = Search.GOING;
        lookX = x;
        lookFeetY = feetY;
        travelTimer = SEARCH_TRAVEL_LIMIT;
        searchTimer = LOOK_TIME;
        route = null;
        replanTimer = 0;
        heardTimer = 0;
    }

    /**
     * Ha perdido de vista a quien perseguía (se ha escondido sin que lo vieran): sale del combate, va a mirar dónde lo
     * vio por última vez (o, si no lo sabe, a {@code fallbackX}), busca {@link #LOOK_TIME} s con el «?» y vuelve a su
     * ronda. Sin barras y sin recuperar la vida perdida.
     */
    void loseTrack(double fallbackX, double fallbackFeetY) {
        boolean known = !Double.isNaN(knownX);
        cancelAttack();
        if (!Double.isNaN(restX)) {
            homeX = restX;
            homeFeetY = restFeetY;
        }
        investigate(known ? knownX : fallbackX, known ? knownFeetY : fallbackFeetY);
        exclaim = 0;
        stakeOwner = null;
        graceLeft = 0;
        knownX = Double.NaN;
    }

    /** Dónde está «su sitio» (donde nació): a él vuelve tras perder el rastro, para retomar la ronda. */
    void rememberHome(double x, double feetY) {
        restX = x;
        restFeetY = feetY;
    }

    /**
     * Ha visto esconderse a {@code owner} en un escondite de ({@code hideoutX}, {@code feetY}): se acerca y espera fuera,
     * a {@code distance} px de él (cada uno a la suya, para no taparle la salida), sin atacar ni rendirse. Cuando
     * {@code owner} sale, tarda {@link #STAKEOUT_GRACE} s en atacar.
     */
    void stakeOut(Player owner, double hideoutX, double feetY, double distance) {
        cancelAttack();
        stakeOwner = owner;
        int side = centerX() >= hideoutX ? 1 : -1;
        stakeX = hideoutX + side * distance;
        stakeFeetY = feetY;
        hideoutAt = hideoutX;
        route = null;
        replanTimer = 0;
    }

    /** ¿Espera fuera de un escondite? */
    boolean isStakingOut() {
        return stakeOwner != null;
    }

    /** Esperando fuera: va a su sitio (a unos 120-160 px del escondite) y mira hacia él. */
    protected void waitOutside(World world, double dt) {
        walkSpeed = 0;
        if (!walkTo(world, stakeX, stakeFeetY, STAKEOUT_SPEED, dt)) {
            int side = hideoutAt >= centerX() ? 1 : -1;
            turnToward(side, dt);
        }
    }

    /** ¿Vuela? Entonces su ronda automática no sigue el suelo que pisa (ver {@code StoryRules.autoPatrol}). */
    boolean isFlying() {
        return false;
    }

    /** Lo máximo que se aleja a cada lado en la ronda automática. */
    double autoPatrolRange() {
        return 240;
    }

    /** ¿Se le puede hacer el remate silencioso? */
    boolean canBeTakenDown() {
        return true;
    }

    /** ¿Cabe por la rejilla de un conducto si Eclipse tira de él? */
    boolean fitsInDuct() {
        return true;
    }

    /**
     * Pasa bajo una rejilla abierta: si va de ronda o quieto y no la había visto, se para a mirarla (con el «?»)
     * antes de seguir con lo suyo. No cambia su atención: se le puede seguir rematando.
     */
    void noticeOpenGrate(Object grate) {
        if (awareness == Awareness.DORMANT && seenGrates.add(grate)) {
            grateStare = GRATE_STARE;
        }
    }

    boolean isStaringAtGrate() {
        return awareness == Awareness.DORMANT && grateStare > 0;
    }

    BufferedImage standingFrame() {
        return visibleFrame();
    }

    /** Desplomándose: la tira del derribo, hasta {@code progress}. */
    BufferedImage downedFrame(double progress) {
        return knockedAnimation.during(progress);
    }

    /** Cuenta atrás de lo que oyó y del «!» tras entrar en combate. */
    protected final void tickAwareness(double dt) {
        heardTimer -= dt;
        exclaim -= dt;
    }

    /** Lo deja sin vida: para quien se destruye a sí mismo (el dron al explotar). */
    protected final void perish() {
        health = 0;
    }

    /** ¿Es sólido para el jugador? Si se solapan, a él se le aparta. Lo que vuela o sale despedido no estorba. */
    boolean blocksPlayer() {
        return !thrown && knockdown <= 0;
    }

    /** Ya sabe que hay jugadores: piensa y ataca con normalidad. */
    void alert() {
        if (awareness != Awareness.ALERT) {
            awareness = Awareness.ALERT;
            exclaim = EXCLAIM_TIME;
            homeX = Double.NaN;
            spotX = Double.NaN;
        }
    }

    /** ¿En combate? */
    boolean isAlert() {
        return awareness == Awareness.ALERT;
    }

    /** ¿Va a mirar un ruido o busca a quien perdió de vista? (el «?» ámbar) */
    boolean isSearching() {
        return awareness == Awareness.SEARCHING;
    }

    /** ¿Ha visto a alguien y está a punto de entrar en combate? */
    boolean isNoticing() {
        return awareness == Awareness.NOTICING;
    }

    /**
     * ¿Ve a ese jugador? Dentro de su cono de visión (hacia donde mira, hasta
     * {@link #VISION_RANGE}) y sin sólidos en medio: basta con verle la
     * cabeza, el centro o los pies.
     */
    boolean sees(World world, Player player) {
        if (world.isConcealed(player)) {
            return false; // Escondida o recién reaparecida: no la ve nadie.
        }
        return sees(world, (Entity) player);
    }

    /** ¿Ve a ese cuerpo (otro enemigo, por ejemplo)? Mismo cono, mismos sólidos. */
    boolean sees(World world, Entity target) {
        double eyeX = eyeX();
        double eyeY = eyeY();
        double dx = target.centerX() - eyeX;
        for (double ty : new double[] { target.y + 6, target.centerY(), target.y + target.height - 6 }) {
            double dy = ty - eyeY;
            // Dentro del cono: a menos del alcance y a menos de la mitad de la apertura del eje (detrás no ve).
            double turn = Math.atan2(dy, dx) - visionAxis();
            double offAxis = Math.abs(Math.atan2(Math.sin(turn), Math.cos(turn)));
            if (Math.hypot(dx, dy) <= visionRange() && offAxis <= visionHalfAngle()
                    && world.lineOfSight(eyeX, eyeY, target.centerX(), ty)) {
                return true;
            }
        }
        return false;
    }

    // El cono de visión: los de a pie miran hacia donde van; el dron, hacia abajo.
    /** Hacia dónde apunta el cono (radianes; 0 = derecha, π/2 = abajo). */
    protected double visionAxis() {
        return facing > 0 ? 0 : Math.PI;
    }

    protected double visionRange() {
        return VISION_RANGE;
    }

    /** Mitad de la apertura del cono. */
    protected double visionHalfAngle() {
        return VISION_HALF_ANGLE;
    }

    protected double eyeX() {
        return centerX();
    }

    protected double eyeY() {
        return y + height * EYE_HEIGHT;
    }

    /** Color del cono de luz mientras no se ha dado cuenta, y mientras se da cuenta (ver {@link #collectLights}). */
    protected Color visionColor(boolean noticing) {
        return noticing ? VISION_NOTICING : VISION_LIGHT;
    }

    /** Desde ahora no se baja de lo que pisa andando (empujado o lanzado, sí). */
    void keepToLedges() {
        keepsToLedges = true;
    }

    /** Lo que sabe hacer para moverse por el nivel: qué bordes sube, qué huecos salta, si escala paredes. */
    protected abstract NavGraph.Mobility mobility();

    /** Segundos que tarda en subir un borde: cada tipo a su ritmo. */
    protected abstract double climbTime();

    /** Segundos agachado antes de despegar en un salto físico: el ninja es más rápido, el pesado más lento. */
    protected double jumpCrouchTime() {
        return 0.11;
    }

    /** Segundos de recuperación con peso al aterrizar de un salto físico. */
    protected double jumpLandTime() {
        return 0.11;
    }

    /** Polvo 2×2 que levanta al despegar en un salto físico. */
    int takeoffDustCount() {
        return 3;
    }

    /** Polvo 2×2 que levanta al caer al suelo, según su peso y la velocidad de caída. */
    int landingDustCount(double impactVy) {
        int extra = (int) Math.clamp((impactVy - LAND_DUST_SPEED) / 180, 0, 3);
        return 5 + extra;
    }

    /** Fotograma de preparación agachado antes de despegar (tira opcional {@code salto_agacharse} o postura equivalente). */
    protected final BufferedImage jumpCrouchFrame(double progress) {
        return jumpCrouchAnimation != null ? jumpCrouchAnimation.during(progress) : fallbackJumpCrouchFrame(progress);
    }

    /** Respaldo de agacharse para saltar cuando aún no existe la tira {@code salto_agacharse}. */
    protected BufferedImage fallbackJumpCrouchFrame(double progress) {
        return jumpAnimation.during(0.85);
    }

    /** Fotograma de absorción al aterrizar (tira opcional {@code aterrizar} o postura de apoyo de {@code saltar}). */
    protected BufferedImage jumpLandFrame(double progress) {
        return jumpLandAnimation != null ? jumpLandAnimation.during(progress) : jumpAnimation.during(0.95);
    }

    /** Corriendo por la pared (solo el ninja escala paredes); {@code null} si no sabe. */
    protected Animation wallRunAnimation() {
        return null;
    }

    /**
     * ¿Recibe los golpes sin guardia mientras escala? Sí, salvo el ninja, que
     * hace parry también colgado.
     */
    protected boolean vulnerableWhileClimbing() {
        return true;
    }

    /** ¿Sin gravedad en este paso? (el dash del ninja, que va en línea recta en cualquier dirección). */
    protected boolean floats() {
        return false;
    }

    /** IA de cada enemigo: decide {@link #walkSpeed} y ataques. Solo se llama si puede actuar. */
    protected abstract void think(World world, double dt);

    /** Corta el ataque en curso (parry, aturdimiento, lanzamiento...). */
    protected abstract void cancelAttack();

    /** ¿Está preparando o lanzando un ataque? Mientras tanto no retrocede al recibir golpes. */
    protected abstract boolean isAttacking();

    /** El dibujo que toca según lo que esté haciendo. Aturdido, tumbado o lanzado no se pregunta: eso es común a todos. */
    protected abstract BufferedImage currentFrame();

    /** Color por encima del dibujo para avisar de un ataque; {@code null} si no hay nada que avisar. */
    protected Color warningTint() {
        return null;
    }

    /** ¿Está el arma en la parte activa del golpe (puede dañar y se puede parar)? */
    protected boolean weaponActive() {
        return false;
    }

    /** Altura de los pies al alinear las cápsulas de {@code .cuerpo}; el dron suma su balanceo. */
    protected double bodyFeetY() {
        return y + height;
    }

    /** Cápsulas del cuerpo en el fotograma actual (respaldo: {@code quieto.cuerpo} o la caja). */
    List<Segment> bodySegments() {
        Animation.Frame frame = Animation.frameOf(visibleFrame());
        if (frame != null) {
            List<Segment> body = frame.animation().bodyAt(frame.index(), centerX(), bodyFeetY(), drawFacing());
            if (body != null) {
                return body;
            }
        }
        return HitGeometry.boxAsSegments(bounds());
    }

    /** Avance de 0 a 1 dentro de la animación de ataque actual (para barrido continuo de {@code .arma}). */
    protected double weaponProgress() {
        return 0;
    }

    /** Actualiza el barrido del arma para este paso de simulación. */
    void sampleWeapon() {
        if (!isAlive() || isStunned() || !weaponActive()) {
            weaponTracker.reset();
            return;
        }
        Animation.Frame frame = Animation.frameOf(visibleFrame());
        if (frame == null) {
            weaponTracker.reset();
            return;
        }
        weaponTracker.update(frame.animation(), weaponProgress(), centerX(), bodyFeetY(), drawFacing());
    }

    /** Limpia el barrido cuando un golpe se resuelve o se corta. */
    protected final void resetWeaponSweep() {
        weaponTracker.reset();
    }

    /** Barrido del arma en este paso (vacío si no está golpeando). */
    HitGeometry.Sweep weaponSweep() {
        if (!isAlive() || isStunned() || !weaponActive()) {
            return HitGeometry.Sweep.EMPTY;
        }
        HitGeometry.Sweep sweep = weaponTracker.current();
        if (!sweep.isEmpty()) {
            return sweep;
        }
        // Si se consulta antes de sampleWeapon() (p. ej. tras cambiar de fase en una prueba), se lee el fotograma actual.
        Animation.Frame frame = Animation.frameOf(visibleFrame());
        if (frame == null) {
            return HitGeometry.Sweep.EMPTY;
        }
        List<Segment> curr = frame.animation().weaponAt(frame.index(), centerX(), bodyFeetY(), drawFacing());
        return curr.isEmpty() ? HitGeometry.Sweep.EMPTY : new HitGeometry.Sweep(List.of(curr));
    }

    /**
     * Caja envolvente del arma activa en este paso, o {@code null} si no está golpeando.
     */
    Rectangle2D.Double attackHitbox() {
        return weaponSweep().bounds();
    }

    /**
     * Primer segmento del arma mientras es peligrosa (en la parte del golpe que hace daño),
     * o {@code null}. Sigue al dibujo del golpe mediante {@code .arma}.
     */
    Line2D.Double weapon() {
        List<Segment> segs = weaponSweep().current();
        if (segs.isEmpty()) {
            return null;
        }
        Segment s = segs.get(0);
        return new Line2D.Double(s.x0(), s.y0(), s.x1(), s.y1());
    }

    /** Medio grosor del arma de {@link #weapon()}, en píxeles de pantalla. */
    double weaponRadius() {
        List<Segment> segs = weaponSweep().current();
        return segs.isEmpty() ? 0 : segs.get(0).radius();
    }

    /** Daño del ataque cuerpo a cuerpo. */
    double attackDamage() {
        return 0;
    }

    /** El daño real del ataque cuerpo a cuerpo, con el buff coop aplicado. */
    final double attackDamageScaled() {
        return scaledDamage(attackDamage());
    }

    /** Un daño suyo (golpe o bala) con el buff coop, si lo tiene. */
    final double scaledDamage(double damage) {
        return damage * (buffed ? COOP_DAMAGE_SCALE : 1);
    }

    /**
     * ¿Le hace parry a este ataque normal del jugador? Si sí, el golpe no le
     * hace nada. Por defecto ningún enemigo lo hace; el espadachín sí.
     */
    boolean blocksPlayerAttack(Player attacker) {
        return false;
    }

    /**
     * ¿Da recompensa al jugador que le hace parry (poder y encadenado)? Se
     * sobrescribe cuando el parry no le afecta, como en el dash del espadachín.
     */
    boolean rewardsParry() {
        return true;
    }

    /**
     * El jugador ha pasado por su ataque haciendo un dash (esquivándolo, con
     * o sin esquiva perfecta). Por defecto no pasa nada.
     */
    void dashedThrough(Player player, boolean perfectDodge) {
    }

    /** Multiplica el empujón que se lleva el jugador si el ataque cuerpo a cuerpo le da. */
    double attackPush() {
        return 1;
    }

    /** El golpe ya ha alcanzado (o se lo han parado): no debe volver a contar en este ataque. */
    void attackResolved() {
    }

    /** El golpe ha dado de verdad al jugador (no esquivado ni parado). Por defecto, solo se resuelve. */
    void attackLanded() {
        attackResolved();
    }

    /**
     * Segundos que tarda en darse la vuelta cuando el jugador le pasa al otro
     * lado. 0 = al instante; el guardia pesado tarda más.
     */
    protected double turnTime() {
        return 0;
    }

    /**
     * Mira hacia {@code side} (1 o -1), con el retraso de {@link #turnTime}:
     * hasta que se gira sigue mirando adonde miraba.
     */
    protected final void turnToward(int side, double dt) {
        if (side == facing) {
            turnTimer = 0;
            return;
        }
        turnTimer += dt;
        if (turnTimer >= turnTime()) {
            facing = side;
            turnTimer = 0;
        }
    }

    void update(World world, double dt) {
        age += dt;
        hurtFlash -= dt;
        hitReaction.update(dt);
        stagger.update(world, this, dt);
        tickAwareness(dt);

        if (thrown) {
            applyGravity(dt);
            if (move(world, dt)) {
                land();
            }
            return;
        }

        recoverStamina(dt);
        if (stun > 0) {
            stun -= dt;
            if (stun <= 0 && broken) {
                // Al salir de la rotura vuelve con la estamina llena: si no,
                // el siguiente parry lo rompería otra vez al momento.
                broken = false;
                stamina = maxStamina;
            }
        }
        if (knockdown > 0) {
            knockdown -= dt;
        }
        if (traversal != null) {
            traverse(world, dt);
            return; // Subiendo o saltando: sigue su recorrido o su salto físico sin pensar ni atacar.
        }
        if (stun > 0 || knockdown > 0) {
            walkSpeed = 0;
        } else if (awareness == Awareness.DORMANT) {
            if (grateStare > 0) {
                grateStare -= dt;
                walkSpeed = 0; // Mirando una rejilla abierta.
            } else {
                patrol(dt); // Sin activar: ni persigue ni ataca; como mucho, hace su ronda.
            }
        } else if (awareness == Awareness.NOTICING) {
            walkSpeed = 0; // Se queda mirando: el «!» avisa de que va a entrar en combate.
            noticing(world, dt);
        } else if (awareness == Awareness.SEARCHING) {
            search(world, dt);
        } else {
            fight(world, dt);
        }
        if (traversal != null) {
            return; // Acaba de empezar a subir o a saltar.
        }
        if (keepsToLedges && !droppingOnPurpose && onGround && walkSpeed != 0 && !groundAhead(world, walkSpeed > 0 ? 1 : -1)) {
            walkSpeed = 0;
        }
        vx = approach(vx, walkSpeed, ACCELERATION * dt);
        if (!floats()) {
            applyGravity(dt);
        }
        boolean wasOnGround = onGround;
        double fallSpeed = vy;
        move(world, dt);
        if (onGround && !wasOnGround) {
            if (fallSpeed > LAND_DUST_SPEED) {
                world.effects().dust(centerX(), y + height, 0, landingDustCount(fallSpeed));
            }
            if (fallingFromClimb) {
                // Tirado mientras escalaba: el golpe contra el suelo le quita estamina.
                fallingFromClimb = false;
                loseStamina(CLIMB_FALL_STAMINA);
            }
        }
    }

    /**
     * En combate: persigue y ataca ({@link #think}); si todos los jugadores vivos están escondidos y vio a uno meterse,
     * espera fuera; y si acaba de salir, tarda {@link #STAKEOUT_GRACE} en volver a atacar.
     */
    protected final void fight(World world, double dt) {
        Player target = world.nearestLivingPlayer(this);
        if (stakeOwner != null && !stakeOwner.isOutOfReach()) {
            stakeOwner = null; // Ha salido: a pelear, pero con un respiro antes del primer ataque.
            graceLeft = STAKEOUT_GRACE;
            cancelAttack();
        }
        if (target != null) {
            rememberKnown(world, target);
        }
        if (graceLeft > 0) {
            graceLeft -= dt;
            walkSpeed = 0;
            if (target != null) {
                turnToward(target.centerX() >= centerX() ? 1 : -1, dt);
            }
        } else if (target == null && stakeOwner != null) {
            waitOutside(world, dt);
        } else {
            think(world, dt);
        }
    }

    /** Apunta dónde está ahora si lo ve (sin límite de alcance: solo los sólidos tapan), por si lo pierde. */
    private void rememberKnown(World world, Player target) {
        if (world.lineOfSight(centerX(), eyeY(), target.centerX(), target.centerY())) {
            knownX = target.centerX();
            knownFeetY = target.y + target.height;
        }
    }

    /**
     * Dándose cuenta: al acabar el tiempo entra en combate si aún la ve (o la oye); si no, va a mirar el último sitio
     * donde la vio o la oyó (nadie entra en combate por algo que ya no está).
     */
    protected final void noticing(World world, double dt) {
        boolean sees = false;
        for (Player player : world.players()) {
            if (player.isAlive() && sees(world, player)) {
                sees = true;
                spotX = player.centerX();
                spotFeetY = player.y + player.height;
            }
        }
        noticeTime += dt;
        if (noticeTime < noticeTime()) {
            return;
        }
        if (sees || heardTimer > 0) {
            alert();
        } else {
            investigate(Double.isNaN(spotX) ? centerX() : spotX, spotFeetY);
        }
    }

    /** Buscando: va al sitio, mira alrededor y vuelve a donde estaba; con tope de tiempo por si no puede llegar. */
    private void search(World world, double dt) {
        walkSpeed = 0;
        switch (search) {
            case GOING -> {
                travelTimer -= dt;
                if (travelTimer <= 0 || !walkTo(world, lookX, lookFeetY, SEARCH_SPEED, dt)) {
                    search = Search.LOOKING;
                    searchTimer = LOOK_TIME;
                    walkSpeed = 0;
                }
            }
            case LOOKING -> {
                double before = searchTimer;
                searchTimer -= dt;
                if (Math.floor(before / LOOK_TURN_TIME) != Math.floor(searchTimer / LOOK_TURN_TIME)) {
                    facing = -facing; // Mira a un lado y a otro.
                }
                if (searchTimer <= 0) {
                    search = Search.RETURNING;
                    travelTimer = SEARCH_TRAVEL_LIMIT;
                    route = null;
                    replanTimer = 0;
                }
            }
            case RETURNING -> {
                travelTimer -= dt;
                if (Double.isNaN(homeX) || travelTimer <= 0 || !walkTo(world, homeX, homeFeetY, SEARCH_SPEED, dt)) {
                    awareness = Awareness.DORMANT; // De vuelta a su ronda.
                    homeX = Double.NaN;
                    walkSpeed = 0;
                    patrolPause = 0;
                }
            }
        }
    }

    /**
     * Anda hacia ese sitio (por su ruta si está en otra cara del nivel).
     *
     * @return {@code true} mientras va de camino; {@code false} si ha llegado o no hay manera de llegar.
     */
    private boolean walkTo(World world, double targetX, double targetFeetY, double speed, double dt) {
        if (!onGround) {
            return true; // En el aire (cae o salta): ya se verá al tocar suelo.
        }
        if (followRoute(world, targetX, targetFeetY, speed, dt)) {
            return true;
        }
        NavGraph graph = world.navGraph();
        NavGraph.Surface here = graph.under(centerX(), y + height, width / 2);
        NavGraph.Surface there = graph.under(targetX, targetFeetY, width / 2);
        if (here != null && there != null && here != there) {
            return false; // Está en otra cara y no hay ruta: no llega.
        }
        double dx = targetX - centerX();
        if (Math.abs(dx) <= ARRIVE_DISTANCE) {
            return false;
        }
        int side = dx >= 0 ? 1 : -1;
        turnToward(side, dt);
        walkSpeed = facing == side ? side * speed : 0;
        return true;
    }

    /** La ronda sin activar: anda hasta una punta, se para un momento, se gira y vuelve. */
    protected final void patrol(double dt) {
        walkSpeed = 0;
        if (idleDelay > 0) {
            idleDelay -= dt;
            return;
        }
        if (Double.isNaN(patrolLeft)) {
            if (turnsInPlace) {
                idleTurn -= dt;
                if (idleTurn <= 0) {
                    facing = -facing; // Mira hacia el otro lado: un guardia quieto no se queda clavado.
                    idleTurn = idleTurnEvery;
                }
            }
            return;
        }
        if (patrolPause > 0) {
            patrolPause -= dt;
            if (patrolPause <= 0) {
                facing = -facing;
            }
            return;
        }
        if (facing > 0 ? centerX() >= patrolRight : centerX() <= patrolLeft) {
            patrolPause = PATROL_PAUSE;
            return;
        }
        walkSpeed = facing * patrolSpeed();
    }

    /** A qué velocidad hace su ronda sin activar. */
    protected double patrolSpeed() {
        return PATROL_SPEED;
    }

    /** Avanza el movimiento de subir (guiado) o el salto (física real) y, al acabar, devuelve el control a la IA. */
    private void traverse(World world, double dt) {
        if (traversal.isPhysicalJump()) {
            traversal.stepPhysical(this, world, dt);
            if (traversal.isAborted()) {
                traversal = null;
                replanTimer = 0;
                return;
            }
            if (traversal.isDone()) {
                facing = traversal.side();
                traversal = null;
                replanTimer = 0;
            }
            return;
        }
        traversal.advance(dt);
        x = traversal.feetX() - width / 2;
        y = traversal.feetY() - height;
        vx = 0;
        vy = 0;
        if (traversal.isDone()) {
            facing = traversal.side();
            traversal = null;
            onGround = true;
            replanTimer = 0; // Ya arriba (o al otro lado): a ver por dónde sigue.
        }
    }

    /**
     * Sigue la ruta hacia el jugador si está en otra cara del nivel: anda hasta
     * donde empieza el siguiente paso y lo hace (se deja caer, salta o sube).
     * La ruta se recalcula cada {@link #REPLAN_TIME}.
     *
     * @return {@code true} si está ocupado con la ruta; {@code false} si no la
     *         necesita (está en la misma cara, o ya no puede acercarse más) y
     *         toca su comportamiento de siempre.
     */
    protected final boolean followRoute(World world, Player target, double speed, double dt) {
        return followRoute(world, target.centerX(), target.y + target.height, speed, dt);
    }

    /** Como {@link #followRoute(World, Player, double, double)}, hacia un punto cualquiera (centro de los pies). */
    protected final boolean followRoute(World world, double targetX, double targetFeetY, double speed, double dt) {
        if (!onGround) {
            return droppingOnPurpose; // Cayendo de un borde a propósito: sigue cayendo.
        }
        NavGraph graph = world.navGraph();
        NavGraph.Surface here = graph.under(centerX(), y + height, width / 2);
        replanTimer -= dt;
        if (replanTimer <= 0 || (route != null && route.from() != here)) {
            replanTimer = REPLAN_TIME;
            droppingOnPurpose = false;
            route = plan(graph, here, targetX, targetFeetY);
        }
        if (route == null) {
            return false;
        }
        double dx = route.startX() - centerX();
        if (route.move() != NavGraph.Move.DROP && Math.abs(dx) > ARRIVE_DISTANCE
                || route.move() == NavGraph.Move.DROP && dx * route.side() > 0) {
            int side = dx >= 0 ? 1 : -1;
            turnToward(side, dt);
            walkSpeed = facing == side ? side * speed : 0;
            return true;
        }
        if (route.move() == NavGraph.Move.DROP) {
            // Sigue andando hacia el borde y se deja caer.
            facing = route.side();
            walkSpeed = route.side() * speed;
            droppingOnPurpose = true;
            return true;
        }
        startTraversal(world, route);
        route = null;
        return true;
    }

    /** El primer paso de la ruta de aquí a la cara del jugador; {@code null} si ya está en ella. */
    private NavGraph.Link plan(NavGraph graph, NavGraph.Surface here, double targetX, double targetFeetY) {
        NavGraph.Surface there = graph.under(targetX, targetFeetY, width / 2);
        if (here == null || there == null || here == there) {
            return null;
        }
        return graph.firstLink(here, centerX(), there, targetX, mobility());
    }

    private void startTraversal(World world, NavGraph.Link link) {
        if (link.move() == NavGraph.Move.JUMP) {
            traversal = Traversal.physicalJump(world, centerX(), y + height, link.endX(), link.to().y(),
                    width, height, link.side(), jumpCrouchTime(), jumpLandTime());
        } else {
            double duration = link.move() == NavGraph.Move.CLIMB
                    ? climbTime()
                    : (link.from().y() - link.to().y()) / WALL_RUN_SPEED + WALL_PULL_TIME;
            traversal = new Traversal(link.move(), centerX(), y + height, link.endX(), link.to().y(), height, duration, link.side());
        }
        facing = link.side();
        walkSpeed = 0;
    }

    /** ¿Está subiendo un borde o escalando una pared? Entonces no está en guardia (salvo el ninja). */
    boolean isClimbing() {
        return traversal != null && traversal.isClimb();
    }

    /** ¿Está subiendo o saltando por su ruta? */
    boolean isTraversing() {
        return traversal != null;
    }

    /** Fase actual del salto físico ({@code CROUCH}, {@code AIR}, {@code LAND}), o {@code null} si no está saltando. */
    Traversal.JumpPhase jumpPhase() {
        return traversal == null ? null : traversal.jumpPhase();
    }

    /**
     * Corta la subida o el salto sin teletransportar: en el aire conserva su posición
     * y cae con gravedad real; si le han tirado escalando, al llegar al suelo pierde estamina.
     */
    private void dropTraversal() {
        if (traversal == null) {
            return;
        }
        boolean wasClimb = traversal.isClimb();
        boolean wasPhysicalAir = traversal.isPhysicalJump() && traversal.jumpPhase() == Traversal.JumpPhase.AIR;
        fallingFromClimb = wasClimb;
        traversal = null;
        if (wasClimb) {
            onGround = false;
            vx = 0;
            vy = 0;
        } else if (wasPhysicalAir) {
            onGround = false;
            vy = Math.max(vy, -120); // Pierde el impulso ascendente y cae con gravedad normal.
        }
        replanTimer = 0;
    }

    /** ¿Hay suelo justo delante de los pies, hacia ese lado? Si no, andar lo tiraría por el borde. */
    private boolean groundAhead(World world, int side) {
        double probeX = side > 0 ? x + width : x - LEDGE_PROBE;
        for (Rectangle2D.Double solid : world.getSolids()) {
            if (solid.intersects(probeX, y + height, LEDGE_PROBE, 2)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Un golpe directo de Eclipse (tajo, dash especial) que, si el enemigo es de los que caen de uno, lo manda
     * volando hacia donde iba el golpe sin pasar por la vida ni la estamina.
     *
     * @param dirX dirección del golpe (unitaria; X a la derecha).
     * @param dirY dirección del golpe (unitaria; Y hacia abajo).
     * @return si lo ha resuelto él: los demás, no, y {@link World} sigue con {@link #takeHit} o {@link #takeFinisher}.
     */
    boolean strikeAway(double dirX, double dirY) {
        return false;
    }

    /**
     * Le da una bala devuelta por un parry, que va a ({@code speedX}, {@code speedY}). Por defecto, el daño de siempre.
     */
    void takeBullet(double speedX, double speedY) {
        takeHit(Bullet.REFLECTED_DAMAGE, 0, (int) Math.signum(speedX));
    }

    /**
     * Le alcanza una explosión: muere en el acto, con guardia y todo, y sin ruido que avise a nadie (el ruido ya lo
     * ha hecho la explosión). Sale sangre hacia {@code direction}.
     */
    void blast(int direction) {
        if (!isAlive()) {
            return;
        }
        hitDirection = direction;
        setHitDirection(direction, 0);
        rememberDeath(isAirborne());
        health = 0;
        diedAirborne = true; // La onda lo levanta del suelo.
        blood += 3;
        hurtFlash = HURT_FLASH_TIME;
        sounds.play(Sound.KILL);
        struck(Impact.FATAL);
    }

    /**
     * Golpe ambiental o de objeto de combate (nodo, láser, suelo electrificado):
     * daña, reduce estamina, corta el ataque en curso, aturde y empuja. En los que
     * caen de un golpe (dron), los lanza hacia fuera.
     */
    void takeHazardHit(double damage, double staminaLoss, double stunTime, int dir, double push) {
        if (!isAlive()) {
            return;
        }
        int side = dir == 0 ? 1 : dir;
        if (strikeAway(side, -0.35)) {
            setHitDirection(side, -0.35);
            return;
        }
        hitDirection = side;
        setHitDirection(side, -0.2);
        absorb(damage, staminaLoss, damage >= 2.0 || staminaLoss >= 50);
        if (isAlive()) {
            dropTraversal();
            cancelAttack();
            stun = Math.max(stun, stunTime);
            if (push > 0) {
                knockBack(side, push);
            }
        }
    }

    /**
     * Recibe un golpe. Si le queda estamina, el golpe se la quita y a la vida
     * solo le llega una parte; si está roto, recibe el doble.
     *
     * @param direction hacia dónde lo empuja (1 o -1; 0 no lo empuja).
     */
    void takeHit(double damage, double staminaLoss, int direction) {
        takeHit(damage, staminaLoss, direction, 1);
    }

    /**
     * Como {@link #takeHit}, pero el empujón se multiplica por {@code pushMultiplier}.
     * Los golpes dados tras una esquiva perfecta empujan más.
     */
    void takeHit(double damage, double staminaLoss, int direction, double pushMultiplier) {
        hitDirection = direction;
        setHitDirection(direction, 0);
        absorb(damage, staminaLoss, false);
        if (!isAttacking()) {
            knockBack(direction, HIT_KNOCKBACK * pushMultiplier);
        }
    }

    /**
     * Recibe el último golpe del combo, que pesa distinto según el tamaño:
     * <ul>
     * <li>Pequeño: se rompe de golpe y sale empujado lejos.
     * <li>Mediano: se le corta el ataque en curso, pierde más estamina y
     * recibe un empujón normal.
     * <li>Grande: recibe más daño, pero ni se le corta el ataque ni se mueve,
     * salvo que esté sin estamina (también si la pierde con este golpe):
     * entonces sale empujado como uno mediano.
     * </ul>
     */
    void takeFinisher(double damage, double staminaLoss, int direction, double pushMultiplier) {
        hitDirection = direction;
        setHitDirection(direction, 0);
        switch (size) {
            case SMALL -> {
                absorb(damage, staminaLoss, true);
                breakStamina();
                finisherPush(direction, FINISHER_FAR_PUSH * pushMultiplier);
            }
            case MEDIUM -> {
                if (isAttacking()) {
                    cancelAttack();
                }
                absorb(damage, staminaLoss * FINISHER_MEDIUM_STAMINA, true);
                finisherPush(direction, FINISHER_PUSH * pushMultiplier);
            }
            case LARGE -> {
                absorb(damage * FINISHER_LARGE_DAMAGE, staminaLoss * FINISHER_LARGE_DAMAGE, true);
                if (broken) {
                    finisherPush(direction, FINISHER_PUSH * pushMultiplier);
                }
            }
        }
    }

    /**
     * Reparte un golpe entre vida y estamina: con estamina, escudo; roto, el doble de daño.
     *
     * @param heavy es el último golpe del combo o se ha estrellado: la pantalla tiembla más.
     */
    private void absorb(double damage, double staminaLoss, boolean heavy) {
        double before = health;
        boolean airborne = isAirborne(); // Antes de que el golpe lo descuelgue o corte el salto.
        boolean quiet = !isAlert();
        // Escalando tampoco hay guardia: ese golpe también sangra.
        boolean unshielded = broken || isClimbing() && vulnerableWhileClimbing();
        if (!isAlert()) {
            health = 0; // Sin estar en combate no se defiende: muere de un golpe (sigilo).
        } else if (broken) {
            health -= damage * BROKEN_DAMAGE_MULTIPLIER;
        } else if (isClimbing() && vulnerableWhileClimbing()) {
            // Escalando no está en guardia: el golpe va entero a la vida, como sin estamina, y lo tira.
            health -= damage;
            dropTraversal();
        } else {
            health -= damage * SHIELDED_DAMAGE;
            loseStamina(staminaLoss);
            if (traversal != null && traversal.isPhysicalJump()) {
                dropTraversal(); // Un golpe en el aire corta el salto y cae con gravedad normal.
            }
        }
        if (before > 0 && health <= 0) {
            rememberDeath(airborne);
        }
        stagger.start();
        alert(); // Quien recibe un golpe ya sabe que hay alguien.
        loudKill |= quiet && health <= 0; // Matar de un golpe a quien no pelea hace ruido: avisa a los cercanos.
        // Todo lo que le quita vida pasa por aquí: también el golpe que lo mata.
        sounds.play(isAlive() ? Sound.HIT : Sound.KILL);
        struck(!isAlive() ? Impact.FATAL : heavy ? Impact.HEAVY : Impact.LIGHT);
        hurtFlash = HURT_FLASH_TIME;
        // Para los efectos: con la guardia puesta el golpe suena a metal (chispas); sin ella, o si mata, hay sangre.
        if (unshielded || !isAlive()) {
            blood += Math.max(0, before - health);
        } else {
            guarded = true;
        }
    }

    /**
     * Remate silencioso: muere sin más. Ni sonido, ni aviso a los cercanos, ni sacudida de pantalla; solo un poco de
     * sangre, hacia {@code direction}.
     */
    void takeDown(int direction) {
        if (!isAlive()) {
            return;
        }
        hitDirection = direction;
        setHitDirection(direction, 0);
        rememberDeath(isAirborne());
        health = 0;
        blood += 1;
        hurtFlash = HURT_FLASH_TIME;
    }

    /** ¿Sin los pies en el suelo? Lanzado, saltando, colgado o cayendo. */
    private boolean isAirborne() {
        return thrown || isClimbing() || jumpPhase() == Traversal.JumpPhase.AIR || !onGround && traversal == null;
    }

    private void rememberDeath(boolean airborne) {
        diedAirborne = airborne;
        deathFacing = facing;
    }

    /** Hacia dónde le empujó el golpe que lo mató (1 o -1). */
    private int deathPush() {
        if (hitDirX() != 0) {
            return (int) Math.signum(hitDirX());
        }
        return hitDirection != 0 ? hitDirection : -deathFacing;
    }

    /** Cómo ha muerto: en el aire, por la espalda (el golpe iba hacia donde miraba) o de frente. */
    Fallen.DeathKind deathKind() {
        if (diedAirborne) {
            return Fallen.DeathKind.AIR;
        }
        return deathPush() == deathFacing ? Fallen.DeathKind.BACK : Fallen.DeathKind.FRONT;
    }

    /** Se lo llevan (por un conducto): no deja cuerpo. */
    void leaveNoCorpse() {
        noCorpse = true;
    }

    /** El cuerpo que deja al morir, o {@code null} si no deja (lo que vuela, o se lo han llevado). */
    Fallen fallen() {
        if (sprites == null || noCorpse) {
            return null;
        }
        Fallen.DeathKind kind = deathKind();
        int push = deathPush();
        // De frente sale hacia atrás con impulso; por la espalda se desploma casi en el sitio; en el aire sigue
        // con lo que llevaba.
        double speed = switch (kind) {
            case FRONT -> 220 * Math.min(1, pushScale);
            case BACK -> 70;
            case AIR -> 260 * Math.min(1, pushScale);
        };
        double speedX = push * Math.max(speed, vx * push);
        double speedY = switch (kind) {
            case FRONT -> -160;
            case BACK -> 0;
            case AIR -> Math.min(vy, -260);
        };
        return new Fallen(kind, centerX(), y + height, width, height, deathFacing, push, speedX, speedY, sprites,
                sounds);
    }

    /** ¿Ha muerto de un golpe «ruidoso» sin estar en combate? Lo pone a falso: el mundo avisa a los cercanos una vez. */
    boolean consumeLoudKill() {
        boolean loud = loudKill;
        loudKill = false;
        return loud;
    }

    /** Sangre que ha dejado el golpe de este paso (la vida que ha perdido sin guardia), y la pone a 0. */
    double consumeBlood() {
        double taken = blood;
        blood = 0;
        return taken;
    }

    /** ¿Ha recibido en este paso un golpe contra su guardia (estamina)? Lo pone a falso. */
    boolean consumeGuarded() {
        boolean taken = guarded;
        guarded = false;
        return taken;
    }

    /** Hacia dónde empujó el último golpe (1 o -1): hacia ahí sale la sangre. */
    int hitDirection() {
        return hitDirection;
    }

    /** Como {@link #knockBack}, pero a esa velocidad exacta: el tamaño ya lo ha tenido en cuenta quien llama. */
    private void finisherPush(int direction, double speed) {
        if (!thrown) {
            vx = direction * speed;
        }
    }

    /** Le quita esa fracción de su estamina máxima, sin aplicar su debilidad. Puede romperlo. */
    void drainStamina(double fraction) {
        loseStamina(fraction * maxStamina / staminaWeakness);
    }

    /** ¿Está aturdido, roto o volando? Entonces no puede actuar. */
    boolean isStunned() {
        return stun > 0 || knockdown > 0 || thrown;
    }

    /** ¿Está en el suelo o levantándose? Se le puede golpear, pero no estorba ni actúa. */
    boolean isKnockedDown() {
        return knockdown > 0;
    }

    /** Derribo: le corta lo que hacía y lo deja tumbado un momento. No quita vida, solo estamina. */
    void trip(double staminaLoss) {
        if (thrown) {
            return;
        }
        alert(); // Tumbado sabe que hay alguien, como al recibir cualquier golpe.
        dropTraversal();
        cancelAttack();
        loseStamina(staminaLoss);
        knockdown = KNOCKDOWN_TIME;
        struck(Impact.LIGHT);
    }

    /** Patada al llegar con el gancho: corta su ataque, le quita estamina y lo empuja. */
    void kicked(int direction, double staminaLoss, double push) {
        hitDirection = direction;
        setHitDirection(direction, 0);
        stagger(staminaLoss);
        knockBack(direction, push);
        sounds.play(Sound.HIT);
        struck(Impact.LIGHT);
        flash();
    }

    /** Destello, el mismo de recibir un golpe. */
    protected void flash() {
        hurtFlash = HURT_FLASH_TIME;
    }

    /**
     * Lo empuja con esa velocidad (la de un enemigo del tamaño del tirador),
     * aunque esté atacando. Luego se frena solo.
     */
    void knockBack(int direction, double speed) {
        dropTraversal(); // Un empujón lo descuelga.
        if (!thrown) {
            vx = direction * speed * pushScale;
        }
    }

    /** Le han hecho parry: se queda aturdido un instante y pierde estamina. */
    void parried() {
        stagger(PARRY_STAMINA_LOSS);
    }

    /** Corta su ataque, lo aturde un instante y le quita estamina. Lo usan el parry, el rebote y las ondas expansivas. */
    void stagger(double staminaLoss) {
        alert();
        dropTraversal();
        cancelAttack();
        stun = Math.max(stun, PARRY_STUN);
        loseStamina(staminaLoss);
    }

    /** Le alcanza una onda expansiva: aturdido y empujado, sin perder vida. */
    void shockwave(Shockwave wave, int direction) {
        boolean wasBroken = broken;
        stagger(wave.staminaLoss);
        stun = Math.max(stun, wave.stun);
        knockBack(direction, wasBroken ? wave.brokenPush : wave.push);
        vy = -wave.lift * pushScale;
    }

    /** Sale despedido con esa velocidad hasta que choque con algo. */
    void launch(double speedX, double speedY) {
        dropTraversal();
        cancelAttack();
        thrown = true;
        stun = 0;
        knockdown = 0;
        vx = speedX;
        vy = speedY;
    }

    /** Un enemigo lanzado ha chocado con este: los dos se llevan el golpe. */
    void hitByThrown(Enemy projectile) {
        takeHit(THROW_IMPACT_DAMAGE, THROW_IMPACT_STAMINA_LOSS, (int) Math.signum(projectile.vx));
        stun = Math.max(stun, THROW_LANDING_STUN);
        cancelAttack();
        projectile.land();
    }

    boolean isAlive() {
        return health > 0;
    }

    boolean isThrown() {
        return thrown;
    }

    boolean isBroken() {
        return broken;
    }

    void render(Graphics2D g) {
        // Atacando no se dobla: el dibujo tiene que coincidir con el arma que hace daño.
        boolean bent = stagger.isActive() && !isAttacking() && !thrown && knockdown <= 0;
        int lean = bent ? stagger.lean() : jumpLean();
        HitStagger.drawBent(g, visibleFrame(), centerX() + hitReaction.offsetX(), y + height + hitReaction.offsetY(),
                drawFacing(), hitReaction.tint(hurtFlash > 0 ? HURT_TINT : warningTint()), height, lean,
                bent ? stagger.squash() : 0);

        if (stun > 0 && !thrown) {
            // Estrellitas girando sobre la cabeza: aturdido.
            g.setColor(broken ? BROKEN_COLOR : STUN_COLOR);
            double angle = age * 10;
            for (int i = 0; i < 3; i++) {
                double a = angle + i * 2 * Math.PI / 3;
                int sx = (int) (centerX() + Math.cos(a) * 18);
                int sy = (int) (y - 14 + Math.sin(a) * 5);
                g.fillOval(sx - 4, sy - 4, 8, 8);
            }
        }
    }

    /** Lo que es información y no mundo (barras, «!»): se pinta sobre la luz, para leerlo también a oscuras. */
    void renderOverlay(Graphics2D g) {
        if (isAlert()) {
            renderBars(g); // Sin activar no hay barras: muere de un golpe.
        }
        renderExclaim(g);
    }

    /** El fotograma que se ve ahora mismo. */
    protected final BufferedImage visibleFrame() {
        return traversal != null ? traversalFrame()
                : thrown ? thrownAnimation.loop(age, 14)
                : knockdown > 0 ? knockedAnimation.during(1 - knockdown / KNOCKDOWN_TIME)
                : stun > 0 ? stunnedAnimation.loop(age, 6) : currentFrame();
    }

    /** Hacia dónde se pinta: corriendo pared arriba, de espaldas a la pared, como el jugador pegado a ella. */
    protected final int drawFacing() {
        return traversal != null && traversal.isWallRunning() ? -traversal.side() : facing;
    }

    /** Las luces que da en este fotograma: sin activar, su cono de visión (recortado por los sólidos, como la vista). */
    void collectLights(World world, Lighting lighting) {
        if (isAlert() || !isAlive()) {
            return;
        }
        boolean noticing = awareness == Awareness.NOTICING;
        Color color = visionColor(noticing);
        lighting.addCone(eyeX(), eyeY(), visionRange() * VISION_GLOW_LENGTH_FACTOR, visionAxis(),
                visionHalfAngle() + VISION_GLOW_EXTRA_ANGLE, color.getRGB() & 0xFFFFFF,
                noticing ? VISION_GLOW_NOTICING : VISION_GLOW, visionShape(world));
    }

    /** El «!» sobre la cabeza: crece mientras se da cuenta y se queda un momento al entrar en combate. */
    protected final void renderExclaim(Graphics2D g) {
        boolean searching = awareness == Awareness.SEARCHING || isStaringAtGrate();
        double grow = awareness == Awareness.NOTICING ? 0.6 + 0.4 * Math.min(1, noticeTime / noticeTime())
                : searching || exclaim > 0 ? 1 : 0;
        if (grow <= 0) {
            return;
        }
        String mark = searching ? "?" : "!";
        g.setFont(lost.ui.Fonts.text((float) (38 * grow))); // Sin negrita: en una fuente de píxeles se emborrona.
        int w = g.getFontMetrics().stringWidth(mark);
        int baseline = (int) y - 12;
        g.setColor(Color.BLACK);
        g.drawString(mark, (int) centerX() - w / 2 + 2, baseline + 2);
        g.setColor(searching ? SEARCH_COLOR : EXCLAIM_COLOR);
        g.drawString(mark, (int) centerX() - w / 2, baseline);
    }

    /**
     * El campo de visión sin activar: una luz tenue en cono hacia donde mira,
     * cortada por los sólidos (lo que tapa la vista también tapa la luz).
     * Se pinta antes que los personajes.
     */
    void renderVision(Graphics2D g, World world) {
        if (isAlert() || !isAlive()) {
            return;
        }
        Color light = visionColor(awareness == Awareness.NOTICING);
        // Más intensa cerca de los ojos y apagándose hacia el final del alcance.
        g.setPaint(new java.awt.RadialGradientPaint((float) eyeX(), (float) eyeY(), (float) visionRange(),
                new float[] { 0, 1 }, new Color[] { light, new Color(light.getRed(), light.getGreen(), light.getBlue(), 0) }));
        g.fill(visionShape(world));
    }

    /** Lo que ve, como forma: el cono con cada rayo cortado en el primer sólido. */
    private java.awt.geom.Path2D.Double visionShape(World world) {
        double eyeX = eyeX();
        double eyeY = eyeY();
        java.awt.geom.Path2D.Double cone = new java.awt.geom.Path2D.Double();
        cone.moveTo(eyeX, eyeY);
        for (int i = 0; i <= VISION_RAYS; i++) {
            double angle = visionAxis() - visionHalfAngle() + 2 * visionHalfAngle() * i / VISION_RAYS;
            double dx = Math.cos(angle);
            double dy = Math.sin(angle);
            double reach = world.rayLength(eyeX, eyeY, dx, dy, visionRange());
            cone.lineTo(eyeX + dx * reach, eyeY + dy * reach);
        }
        cone.closePath();
        return cone;
    }

    /** El dibujo de subir (o correr por la pared) y del salto físico (agacharse, arco según vy y aterrizaje). */
    private BufferedImage traversalFrame() {
        if (traversal.isWallRunning() && wallRunAnimation() != null) {
            return wallRunAnimation().loop(age, 14);
        }
        if (traversal.isClimb()) {
            return climbAnimation.during(traversal.pullProgress());
        }
        if (traversal.isPhysicalJump()) {
            return switch (traversal.jumpPhase()) {
                case CROUCH -> jumpCrouchFrame(traversal.phaseProgress());
                case AIR -> jumpAirFrame();
                case LAND -> jumpLandFrame(traversal.phaseProgress());
            };
        }
        return jumpAnimation.during(traversal.progress());
    }

    /** El peso en el aire: el cuerpo se echa hacia donde salta, más al subir que al caer. */
    private int jumpLean() {
        return jumpPhase() == Traversal.JumpPhase.AIR && vx != 0 ? (int) Math.signum(vx) * (vy < 0 ? 8 : 4) : 0;
    }

    /** Tambaleo en curso (para las comprobaciones). */
    HitStagger stagger() {
        return stagger;
    }

    Size size() {
        return size;
    }

    /** En pleno vuelo, el fotograma sigue a la velocidad vertical real (impulso, cima encogido, caída). */
    private BufferedImage jumpAirFrame() {
        double progress = vy < -180 ? 0.1 : vy <= 180 ? 0.35 : 0.62;
        return jumpAnimation.during(progress);
    }

    private void renderBars(Graphics2D g) {
        int barWidth = (int) Math.max(width, 50);
        int left = (int) (centerX() - barWidth / 2.0);
        int top = (int) y - 34;

        g.setColor(BAR_BACKGROUND);
        g.fillRect(left - 1, top - 1, barWidth + 2, 12);
        g.setColor(HEALTH_COLOR);
        g.fillRect(left, top, (int) (barWidth * Math.max(health, 0) / maxHealth), 5);
        g.setColor(broken ? BROKEN_COLOR : STAMINA_COLOR);
        g.fillRect(left, top + 6, (int) (barWidth * stamina / maxStamina), 4);
    }

    /** Si se queda sin estamina, se rompe. Estando roto no pierde más: si no, se le podría tener roto para siempre. */
    private void loseStamina(double amount) {
        if (broken) {
            return;
        }
        stamina -= amount * staminaWeakness;
        stagger.start();
        staminaRegenDelay = STAMINA_REGEN_DELAY;
        if (stamina <= 0) {
            breakStamina();
        }
    }

    /** Lo deja sin estamina y roto. Si ya lo estaba, no alarga el aturdimiento. */
    private void breakStamina() {
        if (broken) {
            return;
        }
        stamina = 0;
        broken = true;
        stun = BROKEN_STUN;
        cancelAttack();
    }

    private void recoverStamina(double dt) {
        if (broken) {
            return;
        }
        if (staminaRegenDelay > 0) {
            staminaRegenDelay -= dt;
        } else {
            stamina = Math.min(maxStamina, stamina + STAMINA_REGEN_PER_SECOND * dt);
        }
    }

    /** Fin del vuelo: se estrella, se hace daño y queda aturdido un momento. */
    void land() {
        vx = 0;
        absorb(THROW_IMPACT_DAMAGE, THROW_IMPACT_STAMINA_LOSS, true); // Sin empujón: ya se ha parado.
        thrown = false; // Después: si este golpe lo mata, muere en el aire.
        stun = Math.max(stun, THROW_LANDING_STUN);
    }
}
