package lost.world;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import lost.audio.Sound;
import lost.audio.SoundPlayer;
import lost.input.Action;
import lost.input.PlayerInput;
import lost.sprite.Animation;
import lost.sprite.SegmentTrack.Segment;
import lost.sprite.Sprite;

/**
 * El personaje del jugador.
 * <p>
 * Funciona como una <em>máquina de estados</em>: en cada momento está en
 * uno solo ({@link State}) y cada estado decide qué se puede hacer. Así no
 * hay combinaciones raras. La excepción son los canceles deliberados:
 * atacar o pulsar el especial cortan el dash (también el especial) al
 * instante, y saltar cancela el deslizamiento y el dash en tierra, en los
 * tres casos la acción nueva pasa a gestionar la velocidad y la que sale
 * la arrastra tal cual.
 * <p>
 * Defensas, de más fácil a más difícil:
 * <ul>
 *   <li><b>Deslizarse</b> (agachado + dash, o agacharse al caer): el cuerpo
 *       se hace bajo y pasa por debajo de las balas.</li>
 *   <li><b>Agacharse</b> (mantener): también baja el cuerpo, pero el tirador
 *       lo ve y apunta más abajo: solo sirve si ya ha fijado el disparo.</li>
 *   <li><b>Dash</b>: invulnerable mientras dura y atraviesa a los enemigos
 *       sin hacerles daño. Sin dirección se hace en el sitio.</li>
 *   <li><b>Dash especial</b> (cargar y soltar): como un dash, pero llega al
 *       doble de lejos, devuelve las balas y hiere a los enemigos que
 *       atraviesa. Al tocar el suelo con él: onda expansiva (abajo recto) o
 *       deslizamiento que daña (con agacharse mantenido).</li>
 *   <li><b>Parry</b>: atacar justo cuando llega un golpe o una bala.</li>
 *   <li><b>Esquiva perfecta</b>: que el golpe llegue al principio del dash.
 *       El tiempo se ralentiza 0,5 s y se puede contraatacar (golpear,
 *       rebotar o lanzar al enemigo). Desde ese mismo momento se puede
 *       dashar otra vez: para huir rápido o encadenar otra esquiva
 *       perfecta.</li>
 * </ul>
 * <b>Combo de ataques</b>: encadenar hasta 3 golpes pulsando atacar a
 * tiempo; el 2.º hace ×1,25 y el 3.º ×1,5.
 * <b>Parry encadenable</b>: tras un parry, el siguiente ataque puede
 * encadenarse al instante, sin esperar a que el golpe anterior termine.
 * <b>Barra de poder</b>: se llena golpeando y, mucho más, con parrys y
 * esquivas perfectas. Se gasta en el dash especial y en curarse; la vida no
 * se recupera de ninguna otra forma.
 * <b>Gancho</b>: tira hacia un borde o un enemigo (ver {@link Hook}); al
 * enemigo llega dando una patada.
 * <b>Barra de lanzamiento</b>: se llena a la vez y con lo mismo; la gasta
 * lanzar a un enemigo.
 */
final class Player extends Entity {

    static final double MAX_HEALTH = 6;
    static final double MAX_POWER = 100;
    /** Barra que gasta el dash especial. */
    static final double SPECIAL_COST = 40;
    static final double MAX_THROW_POWER = 100;
    /** Barra de lanzamiento que gasta lanzar: algo menos que el especial de la suya. */
    static final double THROW_COST = 30;
    /** Segundos que tarda en recargarse la onda expansiva del dash normal. */
    static final double SHOCKWAVE_COOLDOWN = 5;
    /** Segundos que tarda en recargarse la curación. */
    static final double HEAL_COOLDOWN = 8;

    private static final double WIDTH = 36;
    private static final double HEIGHT = 64;
    private static final double SLIDE_HEIGHT = 28;
    /** Lo justo para que pase por encima una bala que iba al pecho. */
    private static final double CROUCH_HEIGHT = 34;

    // Movimiento.
    private static final double WALK_SPEED = 250;
    private static final double RUN_SPEED = 540;
    private static final double CROUCH_SPEED = 110;
    private static final double GROUND_ACCELERATION = 4000;
    private static final double AIR_ACCELERATION = 2400;
    /**
     * Frenada en el aire cuando se va más rápido que andar o correr (salto
     * desde un dash o un deslizamiento) y no se empuja en contra: la inercia
     * se conserva en vez de perderse con la aceleración de control.
     */
    private static final double AIR_DRAG = 700;
    private static final double JUMP_SPEED = 820;
    /** La voltereta hacia atrás salta más que un salto normal (×1,25). */
    private static final double BACKFLIP_JUMP_SPEED = JUMP_SPEED * 1.25;
    /** Al soltar el salto mientras se sube, la velocidad se multiplica por esto: salto corto. */
    private static final double JUMP_CUT = 0.45;
    /** Margen para saltar justo después de salirse de un borde. */
    private static final double COYOTE_TIME = 0.08;
    /** Un salto pulsado justo antes de tocar el suelo se hace al tocarlo. */
    private static final double JUMP_BUFFER_TIME = 0.1;
    /** Manteniendo abajo en el aire, la gravedad se multiplica por esto: caída rápida. */
    private static final double FAST_FALL_GRAVITY = 2.5;
    private static final double FAST_FALL_MAX_SPEED = 1700;
    /** Cuánto hay que inclinar hacia abajo para la caída rápida (de 0 a 1). */
    private static final double FAST_FALL_INPUT = 0.5;
    /**
     * Segundos manteniendo abajo en el aire antes de que enganche la caída
     * rápida: margen para apuntar hacia abajo un momento sin caer a plomo.
     */
    private static final double FAST_FALL_DELAY = 0.20;

    // Direcciones del dash y de los ataques.
    /** Por debajo de esto no se cuenta como dirección marcada: stick casi en reposo. */
    private static final double AIM_THRESHOLD = 0.3;
    /**
     * Seno de 22,5°. Una dirección es diagonal si sus dos componentes pasan
     * de esto; así las 8 direcciones del stick ocupan sectores iguales.
     */
    static final double DIAGONAL_THRESHOLD = 0.38;

    // Ataque normal y parry. Los fotogramas de corte salen del .arma de cada ataque.
    private static final double ATTACK_TIME = 0.24;
    /**
     * Combo ágil, pero no de aporrear: el 2.º y el 3.er golpe solo se encadenan
     * cuando han pasado estos segundos del golpe anterior...
     */
    private static final double COMBO_CHAIN_MIN = 0.18;
    /** ...y duran más que el primero, que sigue en {@link #ATTACK_TIME}. */
    private static final double COMBO_ATTACK_TIME = 0.3;
    /**
     * Zona de golpe de la katana, pegada al cuerpo hacia donde se ataca: tan
     * larga como esto en la dirección del golpe (64 px antes de la katana;
     * 86 con la primera; 94 al alargar la hoja 4 px de arte, 8 de pantalla)...
     */
    private static final double ATTACK_REACH = 94;
    /** ...y así de ancha de lado. */
    private static final double ATTACK_THICKNESS = 64;
    private static final double ATTACK_DAMAGE = 1;
    private static final double ATTACK_STAMINA_LOSS = 10;
    /**
     * Combo de 3 golpes: el segundo y el tercero hacen más daño. Se
     * encadena pulsando atacar mientras el combo sigue caliente.
     */
    private static final double[] COMBO_MULTIPLIERS = { 1, 1.25, 1.5 };
    /** Segundos extra, además del ataque en curso, para encadenar el siguiente golpe. */
    private static final double COMBO_CHAIN_WINDOW = 0.4;
    /**
     * El ataque normal empuja al jugador hacia donde se ataca, como el dash
     * especial pero mucho menor: un pequeño impulso que le da peso al golpe.
     */
    private static final double LUNGE_SPEED = 260;
    private static final double LUNGE_TIME = 0.1;

    /**
     * Tiempo sin poder atacar (ni, por tanto, hacer parry) tras recibir el
     * parry del espadachín.
     */
    private static final double ATTACK_LOCK_TIME = 0.25;

    // Dash especial (ataque fuerte: cargar y soltar).
    private static final double SPECIAL_DAMAGE = ATTACK_DAMAGE * 2;
    private static final double SPECIAL_STAMINA_LOSS = ATTACK_STAMINA_LOSS * 2;
    /** Cargando este tiempo, el daño se multiplica por 2 (el cuádruple que uno normal). */
    private static final double MAX_CHARGE_TIME = 1;
    /** Al doble de recorrido que el dash normal: 1500 × 0,28 ≈ 420 px. */
    private static final double SPECIAL_DASH_SPEED = 1500;
    private static final double SPECIAL_DASH_TIME = 0.28;
    /** Un dash especial que hace una esquiva perfectas golpea el doble. */
    private static final double SPECIAL_PERFECT_MULTIPLIER = 2;

    // Lo que llena cada acierto, igual en la barra de poder y en la de lanzamiento.
    private static final double POWER_PER_HIT = 4;
    private static final double POWER_PER_PARRY = 10;
    private static final double POWER_PER_PERFECT_DODGE = 12;
    /** Vida que cura gastar la barra llena; con menos barra, la parte proporcional. */
    private static final double HEAL_AT_FULL_POWER = 3;
    /** La curación dura este tiempo con el personaje plantado. */
    private static final double HEAL_TIME = 1;
    private static final double HEAL_FLASH_TIME = 0.3;

    // Dash.
    private static final double DASH_SPEED = 1400;
    private static final double DASH_TIME = 0.15;
    /** Un golpe que llega en este primer tramo del dash es una esquiva perfecta. */
    private static final double PERFECT_DODGE_TIME = 0.1;
    /** También se aplica al acabar el deslizamiento, que es una variante del dash. */
    private static final double DASH_COOLDOWN = 0.35;
    /** Parte de la velocidad que se conserva al acabar, para que no frene en seco. */
    private static final double DASH_END_SPEED_KEPT = 0.35;

    // Deslizamiento.
    private static final double SLIDE_SPEED = 650;
    /**
     * Corriendo por el suelo (540), agacharse desliza; andando (250), no.
     * Este umbral separa los dos casos: por debajo se agacha como siempre.
     */
    private static final double RUN_SLIDE_MIN_SPEED = 400;
    private static final double SLIDE_TIME = 0.42;
    /** Velocidad mínima hacia delante al saltar desde el deslizamiento (si ya iba más rápido, se conserva). */
    private static final double SLIDE_JUMP_SPEED = 1000;
    /** Tras pasar por debajo de un enemigo, saltar en este margen rebota en él. */
    private static final double REBOUND_WINDOW = 0.25;

    // Ataque corriendo: una pirueta con dos tajos hacia delante (sus cortes salen de ataque_carrera.arma).
    private static final double RUN_ATTACK_TIME = 0.48;
    /** Entre los dos tajos: aquí el segundo vuelve a poder dar a quien ya dio el primero. */
    private static final double RUN_SECOND_SLASH = 0.22;

    // Gancho.
    private static final double HOOK_COOLDOWN = 0.8;
    /** Lo que tarda el cable en llegar; mientras, flota. */
    private static final double HOOK_THROW_TIME = 0.07;
    private static final double HOOK_SPEED = 1600;
    /** Tope de seguridad: un tirón que no llega (el enemigo se aleja) se suelta. */
    private static final double HOOK_MAX_TIME = 1;
    /** Saltito al llegar a un borde, para quedar encima y poder seguir. */
    private static final double HOOK_LEDGE_POP = 450;
    private static final double HOOK_LEDGE_PUSH = 220;
    private static final double KICK_STAMINA_LOSS = 20;
    private static final double KICK_PUSH = 450;
    /** Atacar en este margen tras la patada lanza el golpe fuerte (el último del combo). */
    private static final double KICK_FOLLOW_WINDOW = 0.3;
    private static final double KICK_HOP = 220;
    private static final double KICK_DRIFT = 150;
    private static final double KICK_POSE_TIME = 0.25;
    private static final Color HOOK_MARK = new Color(185, 90, 255);
    private static final Color HOOK_CABLE = new Color(205, 190, 235);

    // Paredes.
    /** Subiendo pegado a la pared (arriba + hacia la pared). */
    private static final double WALL_RUN_UP_SPEED = 380;
    /** Bajando pegado a la pared (abajo + hacia la pared). */
    private static final double WALL_RUN_DOWN_SPEED = 520;
    /** Margen tras soltarse de la pared en el que aún se puede saltar de ella. */
    private static final double WALL_COYOTE = 0.1;
    /** Salto de pared en diagonal hacia arriba (neutro, hacia la pared o con arriba). */
    private static final double WALL_JUMP_UP_X = 600;
    private static final double WALL_JUMP_UP_Y = -820;
    /** Salto de pared en diagonal hacia abajo (con abajo). */
    private static final double WALL_JUMP_DOWN_X = 700;
    private static final double WALL_JUMP_DOWN_Y = 500;
    /** Salto de pared horizontal (solo empujando hacia fuera, sin vertical). */
    private static final double WALL_JUMP_SIDE_X = 950;
    private static final double WALL_JUMP_SIDE_Y = -150;

    // Contraataques tras la esquiva perfecta.
    /** Tiempo real (no ralentizado) para elegir contraataque; con él dura la cámara lenta. */
    private static final double COUNTER_WINDOW = 0.5;
    /** Distancia máxima al enemigo para poder contraatacarle. */
    private static final double COUNTER_REACH = 260;
    /** Cuánto empujan más los golpes dados tras una esquiva perfecta. */
    private static final double COUNTER_PUSH_MULTIPLIER = 2;
    /** Durante este tiempo (real) tras la esquiva perfecta, los golpes empujan más. */
    private static final double EMPOWERED_PUSH_TIME = 1;
    private static final double BOUNCE_SPEED = 1250;
    /** El rebote también empuja al enemigo en horizontal (a escala de su tamaño, como los demás empujones). */
    private static final double BOUNCE_PUSH = 600;
    private static final double BOUNCE_STAMINA_LOSS = 25;
    private static final double BOUNCE_DAMAGE = 1;
    private static final double THROW_SPEED = 950;
    /** Componente hacia arriba que se añade al lanzar, para que el enemigo vuele en arco. */
    private static final double THROW_LIFT = 0.35;

    // Daño recibido.
    private static final double HURT_INVULNERABILITY = 0.8;
    private static final double KNOCKBACK_X = 320;
    private static final double KNOCKBACK_Y = 380;

    // Animaciones. Las de andar y correr avanzan con el camino: estos son los píxeles de cada vuelta (dos pasos).
    private static final double WALK_CYCLE = 76;
    private static final double RUN_CYCLE = 136;
    private static final double CROUCH_WALK_CYCLE = 40;
    private static final double WALL_RUN_CYCLE = 90;
    /** Por debajo de esta velocidad se le ve quieto. */
    private static final double STILL_SPEED = 20;
    /** Segundos que tarda en verse agachado del todo; el cuerpo ya lo está desde el principio. */
    private static final double CROUCH_POSE_TIME = 0.08;
    /** Segundos que se ve el gesto de encajar un golpe. */
    private static final double HURT_POSE_TIME = 0.25;
    /** Segundos que se ve el gesto de lanzar a un enemigo. */
    private static final double THROW_POSE_TIME = 0.25;
    /** Segundos que tarda en caer al suelo al quedar abatido. */
    private static final double DOWNED_POSE_TIME = 0.45;

    // Retroceso y giro, al estilo de Hollow Knight: Silksong. Solo cambian hacia dónde mira
    // y el dibujo; la velocidad es la de siempre.
    /**
     * Mirando a un lado y empujando hacia el otro en el suelo, anda hacia atrás
     * este tiempo sin girarse (en guardia, de cara a lo que tenía delante) y
     * luego se da la vuelta. Soltar antes lo deja mirando adonde miraba.
     */
    private static final double BACKPEDAL_TIME = 0.1;
    /** Segundos que se ve el gesto de darse la vuelta. */
    private static final double TURN_POSE_TIME = 0.12;
    /**
     * Saltar mientras retrocede es una voltereta hacia atrás: dura esto (algo
     * más que su subida completa, 0,47 s) y, mientras, sigue
     * mirando hacia delante. Si toca el suelo antes, acaba ahí.
     */
    private static final double BACKFLIP_TIME = 0.55;

    // Colores que se echan por encima del dibujo; el último número es cuánto tapan (de 0 a 255).
    private static final Color DASH_TINT = new Color(120, 205, 255, 150);
    private static final Color SPECIAL_TINT = new Color(255, 190, 50, 190);
    private static final Color HEAL_TINT = new Color(90, 230, 120, 150);
    private static final Color DOWNED_TINT = new Color(70, 70, 85, 150);
    /** El personaje parpadea en este gris mientras tiene el ataque bloqueado. */
    private static final Color LOCKED_TINT = new Color(110, 110, 125, 200);
    private static final Color HEAL_BAR = new Color(90, 230, 120);

    private enum State {
        NORMAL, CROUCH, ATTACK, RUN_ATTACK, CHARGE, SPECIAL_DASH, DASH, SLIDE, WALL, HOOK, HEAL, TAKEDOWN,
        DUCT_PULL, DUCT_DROP, DEAD
    }

    /** Resultado de que un ataque enemigo alcance al jugador. */
    enum HitOutcome { HIT, PERFECT_DODGE, AVOIDED }

    private State state = State.NORMAL;
    /** Segundos que lleva en el estado actual. */
    private double stateTime;
    private double health;
    private double power;
    private double throwPower;
    private double invulnerability;
    private double healFlash;
    /** Segundos que le quedan sin poder atacar; ver {@link #attackParried()}. */
    private double attackLock;

    /** Acaba de tocar el suelo: es el momento de enlazar la caída con un deslizamiento. */
    private boolean justLanded;
    /** Lo rápido que caía al tocar el suelo en este paso (0 si no ha aterrizado ahora). */
    private double landingSpeed;
    /** Agacharse pulsado en este paso (aunque aún no esté agachada: en el aire, al caer). */
    private boolean crouchHeld;
    /** Escondida en un escondite: nadie la ve ni la oye. */
    private boolean hidden;
    /** El conducto en el que está metida, o {@code null}. */
    private Duct duct;
    /** El mundo, para saber si hay sitio para ponerse de pie; {@code null} hasta el primer paso. */
    private World world;
    /** La rejilla por la que se está dejando caer: hasta pasarla, no la sostiene. */
    private Rectangle2D.Double dropping;
    /** Dónde estaba (esquina) la última vez que no estaba en un conducto: desde ahí se mira si la vieron entrar. */
    private double openX;
    private double openY;
    /** La caída sobre un enemigo desde una rejilla: de dónde (esquina y pies) a dónde. */
    private double dropFromX;
    private double dropFromFeet;
    private double dropToX;
    private double dropToFeet;
    /** Salto corto de un lado a otro de una rejilla abierta: segundos que le quedan y de dónde a dónde. */
    private double hopTimer;
    private double hopFrom;
    private double hopTo;
    private double coyoteTimer;
    private double jumpBuffer;
    /** Se está manteniendo el botón del salto que lo empezó (para el salto corto). */
    private boolean jumpHeld;
    /** Tiempo seguido en el aire manteniendo abajo; la caída rápida espera a {@link #FAST_FALL_DELAY}. */
    private double fastFallHold;
    /** Lado de la pared a la que está pegado (o estuvo hace poco): 1 derecha, -1 izquierda. */
    private int wallSide;
    /** Segundos que quedan para saltar de la pared aunque ya se haya soltado. */
    private double wallCoyoteTimer;
    /** El ataque en curso salió estando pegado a la pared: no despega ni cae. */
    private boolean attackFromWall;

    private double dashCooldown;
    /** En el aire solo se puede hacer un dash; se recupera al tocar el suelo o al rebotar. */
    private boolean airDashAvailable = true;
    /** Solo una esquiva perfecta por dash. */
    private boolean perfectDodgeUsed;
    /** Dirección del dash en curso (0, 0 si es en el sitio). */
    private double dashDirX;
    private double dashDirY;
    /** Onda expansiva pendiente de que {@link World} la aplique; {@code null} si no hay. */
    private Shockwave pendingShockwave;
    private double shockwaveCooldown;
    private double healCooldown;

    /** Dirección del ataque en curso. */
    private double attackDirX;
    private double attackDirY;
    /** Paso del combo de ataques en curso: 0, 1 o 2. */
    private int comboStep;
    /** Versión del combo que se dibuja (0 o 1): cada vez que se empieza un combo nuevo tras haber encadenado, toca la otra. */
    private int comboVariant;
    /** En el combo en curso se ha pasado del primer golpe. */
    private boolean comboChained;
    /** Segundos restantes para encadenar el siguiente golpe del combo. */
    private double comboTimer;
    /** El ataque que parseó dejó este extra: el siguiente se encadena al instante. */
    private boolean parryChain;
    /** Barrido del arma del ataque en curso entre el paso anterior y el actual. */
    private final WeaponTracker weaponTracker = new WeaponTracker();
    /** Multiplicador por la carga del dash especial en curso: de 1 a 2. */
    private double chargeMultiplier;
    /** El dash especial hizo una esquiva perfecta: su daño se duplica. */
    private boolean specialDodgeEmpowered;
    /** El deslizamiento viene del dash especial: atraviesa enemigos haciendo daño. */
    private boolean slideDamaging;

    /** Velocidad con la que empezó el deslizamiento: la del dash si salió de él. */
    private double slideSpeed;
    /** Enemigos ya derribados en este deslizamiento. */
    private final Set<Enemy> tripped = new HashSet<>();
    /** El último por debajo del que ha pasado y cuánto queda para rebotar en él. */
    private Enemy reboundTarget;
    private double reboundTimer;

    /** Adónde iría el gancho si se lanzara ahora; {@code null} si no hay agarre. Solo para el círculo. */
    private Hook.Target hookAim;
    /** El agarre del gancho en curso. */
    private Hook.Target hookTarget;
    /** Lado del enemigo por el que se llega: -1 izquierda, 1 derecha. */
    private int hookSide;
    private double hookCooldown;
    private double kickWindow;
    private double kickPose;

    /** Acaba de caer y {@link World} aún no lo ha recogido. */
    private boolean justFell;

    private double counterWindow;
    private Enemy counterTarget;
    /** Segundos (reales) de empuje mejorado tras una esquiva perfecta. */
    private double empoweredPush;
    /** Cura pendiente de aplicar al acabar la canalización. */
    private double healAmount;

    /** Enemigos ya golpeados en este ataque: cada ataque les da una sola vez. */
    private final Set<Enemy> hitThisAttack = new HashSet<>();

    /** Segundos que le quedan al gesto de lanzar. */
    private double throwPose;
    /** Segundos que lleva andando hacia atrás (ver {@link #BACKPEDAL_TIME}); 0 si no retrocede. */
    private double backpedal;
    /** Segundos que le quedan al gesto de girarse. */
    private double turnPose;
    /** Segundos que le quedan a la voltereta hacia atrás; 0 si no está en una. */
    private double backflip;
    /** El dash en curso va hacia su espalda sin girarse: se ve como una pirueta hacia atrás. */
    private boolean backDash;

    /** El jugador 2 lleva el mismo dibujo con el acento naranja ({@link Sprite#secondPlayer}). */
    private final boolean secondPlayer;
    /** Pulsación adelantada de ataque, para que salga en cuanto el personaje pueda atacar. */
    private final AttackBuffer attackBuffer = new AttackBuffer();

    Player(double x, double feetY, boolean secondPlayer, double health, SoundPlayer sounds) {
        super(x, feetY, WIDTH, HEIGHT, sounds);
        this.secondPlayer = secondPlayer;
        this.health = health;
    }

    /**
     * Guarda pulsaciones de ataque y salto durante la parada al impacto, para que
     * congelar el mundo unos milisegundos no se trague entradas del jugador.
     */
    void bufferInput(PlayerInput input) {
        if (input == null || hidden || state == State.DEAD) {
            return;
        }
        if (input.wasPressed(Action.ATTACK)) {
            attackBuffer.press();
        }
        if (input.wasPressed(Action.JUMP)) {
            jumpBuffer = JUMP_BUFFER_TIME;
        }
    }

    void update(PlayerInput input, World world, double dt) {
        stateTime += dt;
        hitReaction.update(dt);
        attackBuffer.update(dt);
        invulnerability -= dt;
        healFlash -= dt;
        attackLock -= dt;
        coyoteTimer -= dt;
        wallCoyoteTimer -= dt;
        jumpBuffer -= dt;
        dashCooldown -= dt;
        if (comboTimer > 0) {
            comboTimer -= dt;
            if (comboTimer <= 0) {
                comboStep = 0; // Se enfrió: el combo empieza de cero.
            }
        }
        shockwaveCooldown -= dt;
        healCooldown -= dt;
        counterWindow -= dt;
        empoweredPush -= dt;
        throwPose -= dt;
        turnPose -= dt;
        backflip -= dt;
        reboundTimer -= dt;
        this.world = world;
        hookCooldown -= dt;
        kickWindow -= dt;
        kickPose -= dt;

        if (hidden) {
            vx = 0;
            vy = 0;
            stateTime = 0; // Dentro del escondite no pasa nada: ni curar, ni gancho, ni nada.
            attackBuffer.clear();
            return;
        }
        if (state == State.DEAD) {
            hookAim = null;
            attackBuffer.clear();
            vx = approach(vx, 0, GROUND_ACCELERATION * dt);
            applyGravity(dt);
            move(world, dt);
            return;
        }

        double moveX = input.moveX();
        double moveY = input.moveY();
        crouchHeld = input.isDown(Action.CROUCH);
        // No se guarda la misma pulsación que acaba de iniciar un remate en este paso (stateTime == dt).
        if (input.wasPressed(Action.ATTACK) && (!isTakingDown() || stateTime > dt * 1.5)) {
            attackBuffer.press();
        }
        if (input.wasPressed(Action.JUMP)) {
            jumpBuffer = JUMP_BUFFER_TIME;
        }
        if (onGround) {
            coyoteTimer = COYOTE_TIME;
            airDashAvailable = true;
            wallCoyoteTimer = 0; // Con suelo debajo manda el salto normal.
        }

        if (hopTimer > 0) {
            updateHop(dt);
            return;
        }
        if (dropping != null && y >= dropping.getMaxY()) {
            dropping = null;
        }
        tryEnterDuct(world, moveX);

        // Si hay contraataque, sustituye a lo que haría ese botón normalmente.
        boolean cramped = isCramped(); // Sin sitio para levantarse no hay contraataques, rebotes ni gancho.
        boolean handled = !isTakingDown() && !cramped && (isCounterAvailable() && tryCounter(input, moveX, moveY)
                || tryRebound(moveX)
                || input.wasPressed(Action.HOOK) && canHook() && startHook(world, moveX, moveY));
        if (!handled) {
            switch (state) {
                case NORMAL -> {
                    if (tryStickToWall(world, moveX)) {
                        updateWall(input, world, moveX, moveY);
                    } else {
                        run(moveX, dt, input);
                        startActions(input, moveX, moveY);
                        if (state == State.NORMAL && onGround && input.isDown(Action.CROUCH)) {
                            int direction = landingDirection(moveX);
                            if (justLanded && direction != 0) {
                                sounds.play(Sound.DASH); // Los que vienen de un dash ya han sonado.
                                startSlide(direction, false);
                            } else if (Math.abs(vx) >= RUN_SLIDE_MIN_SPEED) {
                                // Corriendo: agacharse desliza hacia donde se corría. La
                                // velocidad se guarda antes, porque startSlide la resetea.
                                double carried = Math.abs(vx);
                                startSlide((int) Math.signum(vx), false);
                                slideSpeed = Math.max(carried, SLIDE_SPEED);
                                sounds.play(Sound.DASH);
                            } else {
                                setState(State.CROUCH);
                            }
                        }
                    }
                }
                case CROUCH -> {
                    vx = approach(vx, moveX * CROUCH_SPEED, GROUND_ACCELERATION * dt);
                    if (moveX != 0) {
                        facing = moveX > 0 ? 1 : -1;
                    }
                    // Se puede hacer de todo, pero levantándose: cualquier acción cambia de estado.
                    if (!tryLeaveByGrate(moveY)) {
                        startActions(input, moveX, moveY);
                    }
                    if (state == State.CROUCH && (!onGround || !input.isDown(Action.CROUCH)) && !isCramped()) {
                        setState(State.NORMAL); // Soltó el botón, saltó o se salió del borde.
                    }
                }
                case WALL -> updateWall(input, world, moveX, moveY);
                case ATTACK -> {
                    if (attackFromWall) {
                        // Se ataca pegado: sin impulsillo y sin caer; al acabar
                        // vuelve a pegarse si se sigue empujando hacia la pared.
                        vx = 0;
                        vy = 0;
                    } else if (stateTime < LUNGE_TIME && attackDirX != 0) {
                        vx = attackDirX * LUNGE_SPEED;
                    } else {
                        run(moveX, dt, input);
                    }
                    if (input.wasPressed(Action.DASH)) {
                        startDash(input, moveX, moveY); // El dash cancela el ataque.
                    } else if (attackPressed(input) && (stateTime >= COMBO_CHAIN_MIN || parryChain)) {
                        // Encadena el siguiente golpe del combo; el extra del
                        // parry permite hacerlo sin esperar.
                        parryChain = false;
                        startAttack(moveX, moveY);
                    } else if (stateTime >= attackTime()) {
                        parryChain = false; // Acabó de forma normal: el extra no pasa.
                        setState(State.NORMAL);
                    }
                }
                case RUN_ATTACK -> updateRunAttack(input, moveX, moveY);
                case TAKEDOWN -> {
                    // Plantada tras él: no se mueve ni cae hasta acabar el gesto.
                    vx = 0;
                    vy = 0;
                    if (stateTime >= TAKEDOWN_TIME) {
                        setState(State.NORMAL);
                    }
                }
                case DUCT_PULL -> {
                    vx = 0;
                    vy = 0;
                    if (stateTime >= DuctTakedown.PULL_TIME) {
                        setState(State.CROUCH);
                    }
                }
                case DUCT_DROP -> updateDuctDrop();
                case HOOK -> updateHook(input, world, moveX, moveY, dt);
                case CHARGE -> {
                    // Plantado y flotando: ni se mueve ni cae mientras carga.
                    vx = approach(vx, 0, GROUND_ACCELERATION * dt);
                    if (!onGround) {
                        vy = 0;
                    }
                    if (input.wasPressed(Action.DASH)) {
                        startDash(input, moveX, moveY); // Cancela la carga sin gastar barra.
                    } else if (!input.isDown(Action.SPECIAL)) {
                        releaseSpecial(input, moveX, moveY);
                    }
                }
                case SPECIAL_DASH -> {
                    // Los mismos canceles que en el dash normal.
                    if (attackPressed(input)) {
                        cancelSpecialDash();
                        startAttack(moveX, moveY);
                    } else if (input.wasPressed(Action.SPECIAL)) {
                        cancelSpecialDash();
                        if (power >= SPECIAL_COST) {
                            startCharge();
                        }
                    } else {
                        updateSpecialDash(input);
                    }
                }
                case DASH -> {
                    if (onGround && input.wasPressed(Action.JUMP)) {
                        // Cancele: el salto arrastra la velocidad tal cual
                        // (el dash en el aire no se cancela con salto).
                        cancelDash();
                        jump();
                    } else if (input.wasPressed(Action.DASH) && counterWindow > 0) {
                        startDash(input, moveX, moveY); // Dash encadenado tras una esquiva perfecta.
                    } else if (attackPressed(input)) {
                        // Cancele: el dash se corta y el ataque sale al instante.
                        cancelDash();
                        startAttack(moveX, moveY);
                    } else if (input.wasPressed(Action.SPECIAL)) {
                        // Cancele: con barra sale la carga; sin ella, el dash
                        // simplemente termina.
                        cancelDash();
                        if (power >= SPECIAL_COST) {
                            startCharge();
                        }
                    } else {
                        updateDash(input, world);
                    }
                }
                case SLIDE -> {
                    // Frena poco a poco: sale disparado y termina a media velocidad.
                    vx = facing * (slideSpeed + (SLIDE_SPEED / 2 - slideSpeed) * stateTime / SLIDE_TIME);
                    if (input.wasPressed(Action.JUMP) && !isCramped()) {
                        // Cancele: el salto sale del deslizamiento conservando la velocidad.
                        endSlide();
                        jump();
                        // Sube más que andando pero sin quedarse corto hacia delante,
                        // como pasa con el dash: la inercia del aire lo mantiene.
                        vx = facing * Math.max(Math.abs(vx), SLIDE_JUMP_SPEED);
                    } else if (stateTime >= SLIDE_TIME) {
                        endSlide();
                        if (onGround && input.isDown(Action.CROUCH)) {
                            setState(State.CROUCH); // Sin levantarse entre medias.
                        }
                    }
                }
                case HEAL -> {
                    // Plantado: la curación solo se interrumpe recibiendo un golpe.
                    vx = approach(vx, 0, GROUND_ACCELERATION * dt);
                    if (stateTime >= HEAL_TIME) {
                        health = Math.min(MAX_HEALTH, health + healAmount);
                        healFlash = HEAL_FLASH_TIME;
                        healAmount = 0;
                        setState(State.NORMAL);
                    }
                }
                case DEAD -> {
                    // Ya se ha tratado arriba.
                }
            }
        }

        if (jumpHeld && !input.isDown(Action.JUMP)) {
            jumpHeld = false;
            if (vy < 0) {
                vy *= JUMP_CUT;
            }
        }
        // El dash, el dash especial y la carga van en línea recta o flotan: sin gravedad.
        // Pegado a la pared tampoco cae, ni atacando desde ella.
        boolean noGravity = state == State.DASH || state == State.SPECIAL_DASH || state == State.CHARGE
                || state == State.WALL || isTakingDown() || state == State.HOOK
                || (state == State.ATTACK && attackFromWall);
        if (!noGravity) {
            boolean canFastFall = state == State.NORMAL || state == State.ATTACK;
            // Solo cuenta en el aire y con abajo pulsado; tocar suelo o soltar lo reinicia.
            if (canFastFall && !onGround && moveY > FAST_FALL_INPUT) {
                fastFallHold += dt;
            } else {
                fastFallHold = 0;
            }
            if (fastFallHold >= FAST_FALL_DELAY) {
                vy = Math.min(vy + World.GRAVITY * FAST_FALL_GRAVITY * dt, FAST_FALL_MAX_SPEED);
            } else {
                applyGravity(dt);
            }
        }
        boolean wasOnGround = onGround;
        double fallSpeedBefore = vy; // Al chocar con el suelo vy se pone a 0: el ruido de la caída depende de esto.
        if (state == State.HOOK) {
            onGround = false; // El tirón lo mueve el gancho, sin chocar con nada.
        } else if (state != State.DUCT_PULL && state != State.DUCT_DROP) {
            move(world, dt);
        }
        justLanded = onGround && !wasOnGround;
        landingSpeed = justLanded ? fallSpeedBefore : 0;
        if (justLanded) {
            backflip = 0; // La voltereta acaba al tocar el suelo.
        }
        hookAim = canHook() ? findHook(world, moveX, moveY) : null;
    }

    /**
     * Un ataque enemigo (un porrazo o una bala) alcanza al jugador.
     *
     * @param source enemigo que ataca; si es una esquiva perfecta, será el objetivo del contraataque.
     * @param fromX  de dónde viene el golpe, para empujar al jugador hacia el otro lado.
     * @param damage daño del golpe (los enemigos reforzados por el coop dan más).
     * @param push   multiplica el empujón horizontal que se lleva si le da.
     */
    HitOutcome receiveAttack(Enemy source, double fromX, double damage, double push) {
        if (state == State.DEAD || isTakingDown() || isOutOfReach()) {
            return HitOutcome.AVOIDED; // En pleno remate es invulnerable; escondida o en un conducto, no la alcanza nada.
        }
        if (state == State.DASH || state == State.SPECIAL_DASH) {
            if (!perfectDodgeUsed && stateTime <= PERFECT_DODGE_TIME) {
                perfectDodgeUsed = true;
                counterWindow = COUNTER_WINDOW;
                counterTarget = source;
                gainPower(POWER_PER_PERFECT_DODGE);
                empoweredPush = EMPOWERED_PUSH_TIME;
                // Desde este mismo momento el dash vuelve a estar disponible:
                // para huir rápido o encadenar otra esquiva perfecta.
                dashCooldown = 0;
                airDashAvailable = true;
                if (state == State.SPECIAL_DASH) {
                    // El dash especial que esquiva perfectamente golpea más fuerte.
                    specialDodgeEmpowered = true;
                }
                return HitOutcome.PERFECT_DODGE;
            }
            return HitOutcome.AVOIDED;
        }
        if (invulnerability > 0 || counterWindow > 0) {
            return HitOutcome.AVOIDED;
        }

        // Aquí llega cualquier otro estado: la curación en curso se pierde
        // (la barra ya se gastó al empezar y no vuelve).
        health -= damage;
        sounds.play(Sound.HIT);
        if (state == State.HEAL) {
            sounds.stop(Sound.HEAL);
        }
        invulnerability = HURT_INVULNERABILITY;
        kickWindow = 0; // Y la ocasión de rematar una patada.
        comboStep = 0; // El golpe recibido rompe el combo.
        comboTimer = 0;
        parryChain = false; // Y gasta el extra de encadenado del parry.
        if (state == State.SLIDE) {
            endSlide();
        }
        attackBuffer.clear();
        justFell = health <= 0;
        setHitDirection(centerX() >= fromX ? 1 : -1, -0.35);
        struck(justFell ? Impact.FATAL : Impact.HEAVY);
        setState(justFell ? State.DEAD : State.NORMAL);
        vx = (centerX() >= fromX ? 1 : -1) * KNOCKBACK_X * push;
        vy = -KNOCKBACK_Y;
        return HitOutcome.HIT;
    }

    /**
     * Daño ambiental (láser, suelo electrificado o nodo detonado por un enemigo):
     * respeta invulnerabilidad, remates y ocultación; si {@code dashAvoids} es cierto,
     * el dash atraviesa el peligro sin activar esquiva perfecta ni cámara lenta.
     */
    boolean receiveHazardDamage(double fromX, double damage, double pushX, double pushY, boolean dashAvoids) {
        if (state == State.DEAD || isTakingDown() || isOutOfReach() || invulnerability > 0 || counterWindow > 0) {
            return false;
        }
        if (dashAvoids && (state == State.DASH || state == State.SPECIAL_DASH)) {
            return false;
        }
        health -= damage;
        sounds.play(Sound.HIT);
        if (state == State.HEAL) {
            sounds.stop(Sound.HEAL);
        }
        invulnerability = HURT_INVULNERABILITY;
        kickWindow = 0;
        comboStep = 0;
        comboTimer = 0;
        parryChain = false;
        if (state == State.SLIDE) {
            endSlide();
        }
        attackBuffer.clear();
        justFell = health <= 0;
        setHitDirection(centerX() >= fromX ? 1 : -1, -0.4);
        struck(justFell ? Impact.FATAL : Impact.HEAVY);
        setState(justFell ? State.DEAD : State.NORMAL);
        vx = pushX;
        vy = pushY;
        return true;
    }

    /**
     * Parry: la katana, mientras corta, ha tocado el arma peligrosa de
     * {@code source} o una de sus balas antes de que le diera. {@link World}
     * se encarga de lo que le pasa al enemigo y a la bala; aquí, lo que gana
     * el jugador: poder y encadenar el siguiente ataque al instante.
     */
    void parryWith(Enemy source) {
        if (source.rewardsParry()) {
            gainPower(POWER_PER_PARRY);
            parryChain = true; // El siguiente ataque puede encadenarse al instante.
        }
        sounds.play(Sound.PARRY);
    }

    /**
     * El enemigo le ha hecho parry al ataque: corta el golpe y el combo y le
     * bloquea el ataque un momento. Como parryar es atacar, tampoco puede
     * defenderse así mientras dura.
     */
    void attackParried() {
        sounds.play(Sound.PARRY);
        attackLock = ATTACK_LOCK_TIME;
        attackBuffer.clear();
        if (state == State.ATTACK || state == State.RUN_ATTACK) {
            comboStep = 0;
            comboTimer = 0;
            parryChain = false;
            setState(State.NORMAL);
        }
    }

    /**
     * Le apartan de un empujón sin hacerle daño (el ninja que hace parry
     * colgado de un borde): sale despedido hacia {@code direction}.
     */
    void pushedBack(int direction, double speed) {
        if (state == State.DEAD) {
            return;
        }
        vx = direction * speed;
        vy = Math.min(vy, -KNOCKBACK_Y * 0.5);
    }

    // Remate silencioso (ver World#tryTakedown).
    /** Lo que dura el remate: breve, y ella es invulnerable mientras tanto. */
    static final double TAKEDOWN_TIME = 0.45;
    /** Alcance del remate en el suelo y en el aire (distancia entre centros), en píxeles. */
    static final double TAKEDOWN_REACH = 90;
    static final double TAKEDOWN_AIR_REACH = 130;

    /** Ancho y alto de pie, para que el mundo compruebe si cabe en un sitio. */
    static double standingWidth() {
        return WIDTH;
    }

    static double standingHeight() {
        return HEIGHT;
    }

    /** ¿Puede empezar un remate ahora? De pie, agachada o en el aire, y sin el ataque bloqueado por un parry. */
    boolean canTakeDown() {
        return attackLock <= 0 && !hidden && duct == null && !isCramped() && (state == State.NORMAL || state == State.CROUCH);
    }

    /** Empieza el remate: aparece con los pies en ese sitio, mirando hacia {@code side}, sin moverse. */
    void startTakedown(double centerX, double feetY, int side) {
        attackBuffer.clear();
        setState(State.TAKEDOWN);
        x = centerX - width / 2;
        y = feetY - height;
        vx = 0;
        vy = 0;
        onGround = true;
        facing = side;
        comboTimer = 0;
        comboStep = 0;
    }

    /** ¿Está en pleno remate? */
    boolean isTakingDown() {
        return state == State.TAKEDOWN || state == State.DUCT_PULL || state == State.DUCT_DROP;
    }

    /** ¿Puede rematar desde la rejilla? Agachada y quieta dentro de un conducto. */
    boolean canStrikeFromDuct() {
        return attackLock <= 0 && duct != null && state == State.CROUCH && onGround && hopTimer <= 0;
    }

    /** Se aparta al borde del hueco, del lado en el que está, y tira de él. */
    void startDuctPull(Duct.Grate grate) {
        attackBuffer.clear();
        boolean left = centerX() <= grate.x();
        setState(State.DUCT_PULL);
        x = left ? grate.box().x - width : grate.box().getMaxX();
        facing = left ? 1 : -1;
        vx = 0;
        vy = 0;
        onGround = true;
    }

    /** Atraviesa la rejilla y cae sobre el que tiene debajo: acaba con los pies en el suelo de él. */
    void startDuctDrop(Duct.Grate grate, double targetX, double targetFeet) {
        attackBuffer.clear();
        dropFromX = grate.x() - width / 2;
        dropFromFeet = grate.y();
        dropToX = targetX - width / 2;
        dropToFeet = targetFeet;
        setState(State.DUCT_DROP);
        duct = null; // Ya está fuera: quien mire la ve.
        x = dropFromX;
        y = dropFromFeet - height;
        vx = 0;
        vy = 0;
        onGround = false;
        if (targetX != grate.x()) {
            facing = targetX > grate.x() ? 1 : -1;
        }
    }

    private void updateDuctDrop() {
        double t = Math.min(1, stateTime / DuctTakedown.FALL_TIME);
        x = dropFromX + (dropToX - dropFromX) * t;
        y = dropFromFeet + (dropToFeet - dropFromFeet) * t * t - height;
        vx = 0;
        vy = 0;
        onGround = t >= 1;
        if (stateTime >= DuctTakedown.DROP_TIME) {
            setState(State.CROUCH); // Acaba agachada en la sala (y se levanta si no mantiene el botón).
        }
    }

    // Ruido de Eclipse (ver World#noise): radios en píxeles.
    static final double NOISE_WALK = 140;
    static final double NOISE_RUN = 320;
    static final double NOISE_SLIDE = 140;
    /** Caer al suelo: de 160 a 300 según la velocidad a la que llega. */
    static final double NOISE_LAND_MIN = 160;
    static final double NOISE_LAND_MAX = 300;
    /** Por debajo de esta velocidad de caída (≈ 28 px) no suena; a {@code MAX_FALL_SPEED} suena al máximo. */
    static final double LAND_SPEED_MIN = 350;
    /** Agachada, caer desde menos de esta velocidad (≈ 110 px) no se oye: desde más alto, sí. */
    static final double CROUCH_LAND_SILENT_SPEED = 700;
    /** Más rápido que andar (un 10 % de margen por la aceleración) cuenta como correr. */
    private static final double RUN_NOISE_SPEED = WALK_SPEED * 1.1;
    /** Más lento que esto, parada. */
    private static final double MOVING_SPEED = 30;

    /**
     * Cuánto se la oye en este paso, en píxeles (0 = nada). Andar 140, correr 320, deslizarse 140, caer 160–300 según
     * la velocidad; <b>agachada no se la oye nunca</b> (ni al aterrizar desde poca altura) ni escondida.
     */
    double noiseRadius() {
        if (state == State.DEAD || hidden) {
            return 0;
        }
        if (justLanded && landingSpeed >= LAND_SPEED_MIN && !(crouchHeld && landingSpeed < CROUCH_LAND_SILENT_SPEED)) {
            double t = Math.min(1, (landingSpeed - LAND_SPEED_MIN) / (World.MAX_FALL_SPEED - LAND_SPEED_MIN));
            return NOISE_LAND_MIN + t * (NOISE_LAND_MAX - NOISE_LAND_MIN);
        }
        if (!onGround) {
            return 0;
        }
        return switch (state) {
            case SLIDE -> NOISE_SLIDE;
            case NORMAL, RUN_ATTACK -> Math.abs(vx) > RUN_NOISE_SPEED ? NOISE_RUN : Math.abs(vx) > MOVING_SPEED ? NOISE_WALK : 0;
            default -> 0; // Agachada, quieta atacando, curándose, dash...
        };
    }

    /** El conducto en el que está, o {@code null}. */
    Duct duct() {
        return duct;
    }

    /** Lo dice {@link World} en cada paso, según dónde esté. */
    void enterDuct(Duct now) {
        duct = now;
        if (now == null) {
            openX = x;
            openY = y;
        }
    }

    /** Hace algo con ella puesta donde estaba antes de meterse en el conducto, y la devuelve a su sitio. */
    void atLastOpenSpot(Runnable action) {
        double nowX = x;
        double nowY = y;
        x = openX;
        y = openY;
        action.run();
        x = nowX;
        y = nowY;
    }

    /** ¿No la puede tocar ni ver nadie? (escondida o en un conducto). */
    boolean isOutOfReach() {
        return hidden || duct != null;
    }

    /** ¿Cabe de pie donde tiene los pies? */
    private boolean fits(double newHeight) {
        if (world == null) {
            return true;
        }
        // Medio píxel menos por abajo: el suelo que pisa no cuenta.
        Rectangle2D.Double body = new Rectangle2D.Double(x, y + height - newHeight, width, newHeight - 0.5);
        for (Rectangle2D.Double solid : world.getSolids()) {
            if (!ignores(solid) && solid.intersects(body)) {
                return false;
            }
        }
        return true;
    }

    /** ¿No tiene sitio para levantarse? (dentro de un conducto o de un túnel bajo). */
    boolean isCramped() {
        return height < HEIGHT && !fits(HEIGHT);
    }

    /** Al aparecer en un sitio bajo (junto a un compañero metido en un conducto), aparece ya agachada. */
    void fitInto(World world) {
        this.world = world;
        openX = x;
        openY = y;
        if (!fits(HEIGHT)) {
            setState(State.CROUCH);
        }
    }

    @Override
    protected boolean ignores(Rectangle2D.Double solid) {
        return solid == dropping;
    }

    // Entrar en un conducto: lo que se perdona para no tener que acertar el píxel, en píxeles.
    private static final double MOUTH_REACH = 20;
    private static final double MOUTH_ABOVE = 30;
    private static final double MOUTH_BELOW = 36;
    private static final double MOUTH_LEVEL = 12;
    private static final double MOUTH_CORNER = 24;
    private static final double MOUTH_CORNER_MARGIN = 8;

    /**
     * Junto a una boca, entra agachada: empujando hacia ella desde algo a su altura o, en el aire, empujando o con
     * agacharse pulsado y con los pies más o menos a la altura de su suelo. Alejándose de ella, no.
     */
    private void tryEnterDuct(World world, double moveX) {
        if (duct != null || state != State.NORMAL && state != State.CROUCH) {
            return;
        }
        double feet = y + height;
        for (Duct candidate : world.ducts()) {
            for (Duct.Mouth mouth : candidate.mouths()) {
                int in = mouth.inward();
                double gap = in > 0 ? mouth.x() - (x + width) : x - mouth.x();
                double high = mouth.floorY() - feet; // Positivo: los pies por encima del suelo del conducto.
                boolean push = moveX * in > AIM_THRESHOLD;
                boolean away = moveX * in < -AIM_THRESHOLD || vx * in < -STILL_SPEED;
                // Saltando pegada a la boca se metería por debajo y daría con la cabeza: se la deja fuera.
                double head = y - candidate.box().getMaxY();
                if (!onGround && vy < 0 && (push || crouchHeld) && gap < MOUTH_CORNER_MARGIN && gap >= -MOUTH_CORNER && head >= 0
                        && head <= MOUTH_CORNER) {
                    x += in * (gap - 2); // Dos píxeles fuera: lo que se avanza en un paso desde parada.
                    gap = 2;
                    vx = 0;
                }
                boolean level = onGround ? push && Math.abs(high) <= MOUTH_LEVEL
                        : (push || crouchHeld) && high <= MOUTH_ABOVE && high >= -MOUTH_BELOW;
                if (!away && level && gap <= MOUTH_REACH && gap >= -MOUTH_LEVEL && crouchInto(mouth)) {
                    vx = in * CROUCH_SPEED;
                    return;
                }
            }
        }
    }

    /** La mete agachada justo dentro de esa boca; {@code false} si no hay sitio. */
    private boolean crouchInto(Duct.Mouth mouth) {
        double inside = mouth.inward() > 0 ? mouth.x() + 4 : mouth.x() - 4 - width;
        if (world.collidesWithSolid(new Rectangle2D.Double(inside, mouth.floorY() - CROUCH_HEIGHT, width,
                CROUCH_HEIGHT - 0.5))) {
            return false;
        }
        setState(State.CROUCH);
        x = inside;
        y = mouth.floorY() - height;
        vx = 0;
        vy = 0;
        onGround = true;
        facing = mouth.inward();
        jumpBuffer = 0;
        jumpHeld = false;
        airDashAvailable = true;
        return true;
    }

    /** Lo que se puede apartar de una rejilla (de su centro) para dejarse caer por ella. */
    private static final double GRATE_DROP_RANGE = 34;
    /** Saltar un hueco abierto: desde lo cerca que hay que estar y lo que tarda. */
    private static final double HOP_REACH = 30;
    private static final double HOP_TIME = 0.25;

    /**
     * Dentro de un conducto: abajo + saltar sobre una rejilla deja caer por ella; saltar al borde de una abierta la
     * pasa de un saltito.
     *
     * @return si ha hecho alguna de las dos.
     */
    private boolean tryLeaveByGrate(double moveY) {
        if (duct == null || !onGround || jumpBuffer <= 0) {
            return false;
        }
        for (Duct.Grate grate : duct.grates()) {
            double half = grate.box().width / 2;
            double reach = grate.isOpen() ? half + width / 2 + HOP_REACH : GRATE_DROP_RANGE;
            if (Math.abs(centerX() - grate.x()) > reach) {
                continue;
            }
            if (moveY > FAST_FALL_INPUT) {
                jumpBuffer = 0;
                dropThrough(grate);
                return true;
            }
            if (grate.isOpen() && (grate.x() - centerX()) * facing > 0) {
                jumpBuffer = 0;
                hopFrom = x;
                hopTo = facing > 0 ? grate.box().getMaxX() + 2 : grate.box().x - width - 2;
                hopTimer = HOP_TIME;
                return true;
            }
        }
        return false;
    }

    private void dropThrough(Duct.Grate grate) {
        x = Math.clamp(x, grate.box().x, grate.box().getMaxX() - width);
        vx = 0;
        dropping = grate.isOpen() ? null : grate.box();
        onGround = false;
        coyoteTimer = 0;
        y += 1;
    }

    private void updateHop(double dt) {
        hopTimer -= dt;
        double t = 1 - Math.max(hopTimer, 0) / HOP_TIME;
        x = hopFrom + (hopTo - hopFrom) * t;
        vx = 0;
        vy = 0;
    }

    /** ¿Está escondida? Nadie la ve ni la oye. */
    boolean isHidden() {
        return hidden;
    }

    /** ¿Puede meterse en un escondite ahora? En el suelo, de pie o agachada, sin acciones en curso. */
    boolean canHide() {
        return state != State.DEAD && !hidden && onGround && (state == State.NORMAL || state == State.CROUCH);
    }

    /**
     * Se mete en (o sale de) un escondite. Dentro no se mueve ni cae, no la ven ni la oyen, no le dan balas ni golpes,
     * y no puede curarse ni usar el gancho (no se actualiza). Al meterse deja lo que hacía: quieta y de pie.
     */
    void setHidden(boolean hidden) {
        this.hidden = hidden;
        if (hidden) {
            setState(State.NORMAL);
            vx = 0;
            vy = 0;
            hookAim = null;
            comboTimer = 0;
            comboStep = 0;
        }
    }

    /** ¿Tiene el ataque bloqueado por un parry enemigo? */
    boolean isAttackLocked() {
        return attackLock > 0;
    }

    /**
     * Dirección horizontal (1 o -1) del dash en curso; 0 si no está en un
     * dash normal o es en el sitio. El espadachín la compara con la suya.
     */
    int dashSign() {
        return state == State.DASH ? (int) Math.signum(dashDirX) : 0;
    }

    /** Cápsulas del cuerpo en el fotograma actual (respaldo: {@code quieto.cuerpo} o la caja). */
    List<Segment> bodySegments() {
        Animation.Frame frame = Animation.frameOf(currentFrame());
        if (frame != null) {
            List<Segment> body = frame.animation().bodyAt(frame.index(), centerX(), y + height, facing);
            if (body != null) {
                return body;
            }
        }
        return HitGeometry.boxAsSegments(bounds());
    }

    /** Actualiza el barrido de la katana para este paso de simulación. */
    void sampleWeapon() {
        if (state != State.ATTACK && state != State.RUN_ATTACK) {
            weaponTracker.reset();
            return;
        }
        Animation.Frame frame = Animation.frameOf(currentFrame());
        if (frame == null) {
            weaponTracker.reset();
            return;
        }
        double progress = state == State.ATTACK ? stateTime / attackTime() : stateTime / RUN_ATTACK_TIME;
        weaponTracker.update(frame.animation(), progress, centerX(), y + height, facing);
    }

    /** Barrido de la katana en este paso (vacío fuera de los fotogramas de corte del {@code .arma}). */
    HitGeometry.Sweep weaponSweep() {
        if (state != State.ATTACK && state != State.RUN_ATTACK) {
            return HitGeometry.Sweep.EMPTY;
        }
        HitGeometry.Sweep sweep = weaponTracker.current();
        if (!sweep.isEmpty()) {
            return sweep;
        }
        // Si se consulta antes de sampleWeapon() (p. ej. tras cambiar de estado), se lee el fotograma actual.
        Animation.Frame frame = Animation.frameOf(currentFrame());
        if (frame == null) {
            return HitGeometry.Sweep.EMPTY;
        }
        List<Segment> curr = frame.animation().weaponAt(frame.index(), centerX(), y + height, facing);
        return curr.isEmpty() ? HitGeometry.Sweep.EMPTY : new HitGeometry.Sweep(List.of(curr));
    }

    /** Caja envolvente del arma activa en este paso, o {@code null} si la katana no corta ahora. */
    Rectangle2D.Double attackHitbox() {
        return weaponSweep().bounds();
    }

    /** Por dónde va el tajo que está cortando, de 0 a 1 (para la estela visual); -1 si no corta ahora. */
    private double slashProgress() {
        if (weaponSweep().isEmpty()) {
            return -1;
        }
        if (state == State.ATTACK) {
            double frac = stateTime / attackTime();
            return Math.clamp((frac - 1.0 / 7) / (3.0 / 7), 0, 1);
        }
        if (state == State.RUN_ATTACK) {
            double frac = stateTime / RUN_ATTACK_TIME;
            if (frac < 5.5 / 12) {
                return Math.clamp((frac - 1.0 / 12) / (4.0 / 12), 0, 1);
            }
            return Math.clamp((frac - 6.0 / 12) / (4.0 / 12), 0, 1);
        }
        return -1;
    }

    /** Daño del golpe normal en curso, según el paso del combo (×1, ×1,25 o ×1,5). */
    double attackDamage() {
        return ATTACK_DAMAGE * COMBO_MULTIPLIERS[comboStep];
    }

    /** Estamina que quita el golpe normal en curso. */
    double attackStaminaLoss() {
        return ATTACK_STAMINA_LOSS;
    }

    /** ¿Atraviesa enemigos haciendo daño? (dash especial y su deslizamiento). */
    boolean isPiercing() {
        return state == State.SPECIAL_DASH || (state == State.SLIDE && slideDamaging);
    }

    /** ¿El dash especial está en curso? Solo este devuelve las balas. */
    boolean isSpecialDashing() {
        return state == State.SPECIAL_DASH;
    }

    /** Daño que hace el dash especial (y su deslizamiento) a los que atraviesa. */
    double pierceDamage() {
        double base = SPECIAL_DAMAGE * chargeMultiplier;
        return specialDodgeEmpowered ? base * SPECIAL_PERFECT_MULTIPLIER : base;
    }

    /** Estamina que quita el dash especial. */
    double pierceStaminaLoss() {
        return SPECIAL_STAMINA_LOSS * chargeMultiplier;
    }

    /**
     * Multiplicador de empujón de los golpes del jugador. Tras una esquiva
     * perfecta, cualquier ataque empuja más al enemigo.
     */
    double attackKnockback() {
        return empoweredPush > 0 ? COUNTER_PUSH_MULTIPLIER : 1;
    }

    /**
     * Hacia dónde va el golpe en curso (vector unitario, Y hacia abajo): el tajo apuntado o, en el dash especial,
     * el dash. Lo usa quien sale lanzado en esa dirección (el dron).
     */
    Point2D.Double strikeDirection() {
        double dx = isPiercing() ? (state == State.SLIDE ? facing : dashDirX) : attackDirX;
        double dy = isPiercing() ? (state == State.SLIDE ? 0 : dashDirY) : attackDirY;
        double length = Math.hypot(dx, dy);
        return length == 0 ? new Point2D.Double(facing, 0) : new Point2D.Double(dx / length, dy / length);
    }

    /** ¿El ataque en curso es el último golpe del combo? Su efecto depende del tamaño del enemigo. */
    boolean isFinisher() {
        return state == State.ATTACK && comboStep == COMBO_MULTIPLIERS.length - 1;
    }

    /** ¿El ataque en curso ya ha alcanzado a ese enemigo? */
    boolean hasHit(Enemy enemy) {
        return hitThisAttack.contains(enemy);
    }

    /**
     * Apunta que el ataque actual ha dado a este enemigo. Los ataques
     * normales que aciertan llenan la barra de poder.
     *
     * @return {@code false} si ya le había dado: no se cuenta dos veces.
     */
    boolean registerHit(Enemy enemy) {
        if (!hitThisAttack.add(enemy)) {
            return false;
        }
        if (state == State.ATTACK || state == State.RUN_ATTACK) {
            gainPower(POWER_PER_HIT);
        }
        return true;
    }

    /** ¿Hay una onda expansiva pendiente? {@link World} la recoge una sola vez. */
    Shockwave consumeShockwave() {
        Shockwave wave = pendingShockwave;
        pendingShockwave = null;
        return wave;
    }

    /** ¿Acaba de caer? {@link World} lo recoge una sola vez. */
    boolean consumeFall() {
        boolean fell = justFell;
        justFell = false;
        return fell;
    }

    /**
     * Altura a la que apunta el tirador: el pecho de pie, aunque esté
     * deslizándose. Agachado sí apunta más abajo: si no, quedarse así sería
     * inmunidad gratis contra él.
     */
    double chestY() {
        return state == State.CROUCH ? centerY() : y + height - HEIGHT * 0.7;
    }

    boolean isAlive() {
        return state != State.DEAD;
    }

    /** El dash atraviesa a los enemigos: mientras dura no se le empuja. */
    boolean isDashing() {
        return state == State.DASH;
    }

    /** ¿Hay contraataque disponible? Mientras tanto el mundo va a cámara lenta. */
    boolean isInCounterWindow() {
        return counterWindow > 0;
    }

    /** ¿El objetivo del contraataque sigue vivo y a tiro? */
    boolean isCounterAvailable() {
        return counterWindow > 0 && counterTarget.isAlive() && distanceTo(counterTarget) <= COUNTER_REACH;
    }

    /** Pone las barras con lo que traía de la pantalla anterior ({@link World.Carry}). */
    void restore(double health, double power, double throwPower) {
        this.health = Math.min(MAX_HEALTH, health);
        this.power = Math.min(MAX_POWER, power);
        this.throwPower = Math.min(MAX_THROW_POWER, throwPower);
    }

    double getHealth() {
        return health;
    }

    double getPower() {
        return power;
    }

    double getThrowPower() {
        return throwPower;
    }

    /** ¿Tiene barra para lanzar a un enemigo? */
    boolean canThrow() {
        return throwPower >= THROW_COST;
    }

    /** Segundos de recarga que le quedan a la onda expansiva; 0 si está lista. */
    double getShockwaveCooldown() {
        return Math.max(shockwaveCooldown, 0);
    }

    /** Segundos de recarga que le quedan a la curación; 0 si está lista. */
    double getHealCooldown() {
        return Math.max(healCooldown, 0);
    }

    void render(Graphics2D g) {
        // Parpadea mientras es invulnerable tras recibir daño, salvo durante el destello blanco inicial.
        if (invulnerability > 0 && state != State.DEAD && !hitReaction.isWhiteFlash() && (int) (invulnerability * 20) % 2 == 0) {
            return;
        }
        Sprite.draw(g, secondPlayer ? Sprite.secondPlayer(currentFrame()) : currentFrame(),
                centerX() + hitReaction.offsetX(), y + height + hitReaction.offsetY(), facing,
                hitReaction.tint(currentTint()));

        double slashAt = slashProgress();
        if (slashAt >= 0) {
            Rectangle2D.Double zone = attackZone();
            BufferedImage slash = PlayerAnimations.slash(attackDirX, attackDirY).during(slashAt);
            double bottom = zone.getCenterY() + slash.getHeight() * Sprite.SCALE / 2.0;
            Sprite.draw(g, slash, zone.getCenterX(), bottom, facing, null);
        }
        if (state == State.HEAL) {
            // Barra de progreso de la curación sobre la cabeza.
            int barWidth = 40;
            int left = (int) (centerX() - barWidth / 2);
            int top = (int) y - 12;
            g.setColor(new Color(0, 0, 0, 150));
            g.fillRect(left - 1, top - 1, barWidth + 2, 6);
            g.setColor(HEAL_BAR);
            g.fillRect(left, top, (int) (barWidth * Math.min(stateTime / HEAL_TIME, 1)), 4);
        }
    }

    /** El dibujo que toca ahora mismo, según lo que esté haciendo. */
    private BufferedImage currentFrame() {
        return switch (state) {
            case NORMAL -> freeFrame();
            case CROUCH -> Math.abs(vx) > STILL_SPEED
                    ? PlayerAnimations.CROUCH_WALK.travel(x * facing, CROUCH_WALK_CYCLE)
                    : PlayerAnimations.CROUCH.during(stateTime / CROUCH_POSE_TIME);
            case ATTACK -> PlayerAnimations.attack(comboVariant, comboStep, attackDirX, attackDirY, attackFromWall, onGround)
                    .during(stateTime / attackTime());
            case RUN_ATTACK -> PlayerAnimations.RUN_ATTACK.during(stateTime / RUN_ATTACK_TIME);
            case HOOK -> stateTime < HOOK_THROW_TIME ? PlayerAnimations.HOOK_THROW.during(stateTime / HOOK_THROW_TIME)
                    : PlayerAnimations.HOOK_PULL.loop(stateTime, 12);
            case CHARGE -> PlayerAnimations.CHARGE.loop(stateTime, 10);
            case DASH -> PlayerAnimations.dash(dashDirX, dashDirY, backDash).during(stateTime / DASH_TIME);
            case SPECIAL_DASH -> PlayerAnimations.dash(dashDirX, dashDirY, false).during(stateTime / SPECIAL_DASH_TIME);
            case SLIDE -> PlayerAnimations.SLIDE.during(stateTime / SLIDE_TIME);
            case WALL -> vy < 0 ? PlayerAnimations.WALL_UP.travel(-y, WALL_RUN_CYCLE)
                    : vy > 0 ? PlayerAnimations.WALL_DOWN.loop(stateTime, 10)
                    : PlayerAnimations.WALL.loop(stateTime, 3);
            case HEAL -> PlayerAnimations.HEAL.loop(stateTime, 6);
            case TAKEDOWN -> PlayerAnimations.RUN_ATTACK.during(stateTime / TAKEDOWN_TIME);
            case DUCT_PULL -> PlayerAnimations.DUCT_PULL.during(stateTime / DuctTakedown.PULL_TIME);
            case DUCT_DROP -> stateTime < DuctTakedown.FALL_TIME
                    ? PlayerAnimations.DUCT_FALL.during(stateTime / DuctTakedown.FALL_TIME)
                    : PlayerAnimations.DUCT_LAND.during((stateTime - DuctTakedown.FALL_TIME)
                            / (DuctTakedown.DROP_TIME - DuctTakedown.FALL_TIME));
            case DEAD -> PlayerAnimations.DOWNED.during(stateTime / DOWNED_POSE_TIME);
        };
    }

    /** El dibujo sin ninguna acción en marcha: gestos que acaban de empezar, saltar, caer, andar o estar quieto. */
    private BufferedImage freeFrame() {
        double hurtTime = HURT_INVULNERABILITY - invulnerability;
        if (invulnerability > 0 && hurtTime < HURT_POSE_TIME) {
            return PlayerAnimations.HURT.during(hurtTime / HURT_POSE_TIME);
        }
        if (throwPose > 0) {
            return PlayerAnimations.THROW.during(1 - throwPose / THROW_POSE_TIME);
        }
        if (kickPose > 0) {
            return PlayerAnimations.KICK.during(1 - kickPose / KICK_POSE_TIME);
        }
        if (!onGround) {
            if (backflip > 0) {
                return PlayerAnimations.BACKFLIP.during(1 - backflip / BACKFLIP_TIME);
            }
            // Las posturas siguen a la velocidad: estirado al despegar, encogido arriba y abierto al caer.
            return vy < 0 ? PlayerAnimations.JUMP.during(1 + vy / JUMP_SPEED)
                    : PlayerAnimations.FALL.during(vy / World.MAX_FALL_SPEED);
        }
        if (turnPose > 0) {
            return PlayerAnimations.TURN.during(1 - turnPose / TURN_POSE_TIME);
        }
        double speed = Math.abs(vx);
        if (speed < STILL_SPEED) {
            return PlayerAnimations.IDLE.loop(stateTime, 6);
        }
        if (backpedal > 0) {
            return PlayerAnimations.BACKPEDAL.travel(x * facing, WALK_CYCLE);
        }
        return speed > WALK_SPEED ? PlayerAnimations.RUN.travel(x * facing, RUN_CYCLE)
                : PlayerAnimations.WALK.travel(x * facing, WALK_CYCLE);
    }

    /** Color por encima del dibujo, que avisa del estado; {@code null} si no hay nada que avisar. */
    private Color currentTint() {
        if (attackLock > 0 && state != State.DEAD && (int) (attackLock * 24) % 2 == 0) {
            return LOCKED_TINT;
        }
        return switch (state) {
            case DASH -> DASH_TINT;
            case SPECIAL_DASH -> SPECIAL_TINT;
            case SLIDE -> slideDamaging ? SPECIAL_TINT : DASH_TINT;
            case CHARGE -> chargeTint();
            case HEAL -> HEAL_TINT;
            case DEAD -> DOWNED_TINT;
            default -> healFlash > 0 ? HEAL_TINT : null;
        };
    }

    /** Se va encendiendo con la carga y, al llegar al máximo, parpadea. */
    private Color chargeTint() {
        if (chargeFraction() >= 1 && (int) (stateTime * 12) % 2 == 0) {
            return null;
        }
        return new Color(SPECIAL_TINT.getRed(), SPECIAL_TINT.getGreen(), SPECIAL_TINT.getBlue(),
                (int) (SPECIAL_TINT.getAlpha() * chargeFraction()));
    }

    private void updateDash(PlayerInput input, World world) {
        if (!onGround && dashDirX != 0 && touchesWall(world, dashDirX > 0 ? 1 : -1)) {
            // Choca contra una pared: el dash acaba y, si se empuja hacia
            // ella, el siguiente paso se pega.
            endDash();
        } else if (onGround && isStraightDown(dashDirX, dashDirY)) {
            // Dash hacia abajo que llega al suelo: onda expansiva, si está recargada.
            if (shockwaveCooldown <= 0) {
                pendingShockwave = Shockwave.NORMAL;
                shockwaveCooldown = SHOCKWAVE_COOLDOWN;
            }
            endDash();
        } else if (onGround && dashDirX != 0 && input.isDown(Action.CROUCH)) {
            // Agacharse en pleno dash (o al tocar el suelo con él): se desliza ya,
            // con la velocidad que llevaba, para cubrir más en menos tiempo.
            double carried = Math.abs(vx);
            startSlide(dashDirX > 0 ? 1 : -1, false);
            slideSpeed = Math.max(carried, SLIDE_SPEED);
        } else if (stateTime >= DASH_TIME) {
            endDash();
        }
    }

    private void updateSpecialDash(PlayerInput input) {
        if (onGround && isStraightDown(dashDirX, dashDirY)) {
            // Al tocar el suelo abajo recto: onda expansiva más ancha y fuerte.
            pendingShockwave = Shockwave.SPECIAL;
            endSpecialDash();
        } else if (justLanded && dashDirX != 0 && input.isDown(Action.CROUCH)) {
            // Toca el suelo con agacharse mantenido: se convierte en un
            // deslizamiento que daña a lo que atraviesa.
            endSpecialDash();
            startSlide(dashDirX > 0 ? 1 : -1, true);
        } else if (stateTime >= SPECIAL_DASH_TIME) {
            endSpecialDash();
        }
    }

    /**
     * Se anda o se corre según se mantenga pulsado el botón de dash: una pulsación dispara el dash y, si se
     * sigue manteniendo, se corre desde ese momento hasta soltarlo.
     */
    private void run(double moveX, double dt, PlayerInput input) {
        double speed = input.isDown(Action.DASH) ? RUN_SPEED : WALK_SPEED;
        double acceleration = onGround ? GROUND_ACCELERATION : AIR_ACCELERATION;
        // Inercia: en el aire, yendo más rápido que andar o correr y sin empujar
        // en contra, se frena poco a poco. Empujando en contra, manda el control.
        if (!onGround && state == State.NORMAL && Math.abs(vx) > speed && moveX * vx >= 0) {
            acceleration = AIR_DRAG;
        }
        vx = approach(vx, moveX * speed, acceleration * dt);
        // Atacando no se gira: el golpe sale hacia donde empezó.
        if (moveX != 0 && state == State.NORMAL) {
            faceToward(moveX > 0 ? 1 : -1, input, dt);
        } else {
            backpedal = 0;
        }
    }

    /**
     * Se vuelve hacia donde se empuja. En el suelo y andando, no de golpe:
     * primero retrocede {@link #BACKPEDAL_TIME} y luego gira. Corriendo o en
     * el aire gira al instante, como siempre; en la voltereta, no gira hasta
     * acabarla.
     */
    private void faceToward(int wanted, PlayerInput input, double dt) {
        if (wanted == facing) {
            backpedal = 0;
            return;
        }
        if (backflip > 0) {
            return;
        }
        // Corriendo de verdad: el botón ya estaba pulsado. Si se acaba de pulsar es un dash, y el
        // dash hacia la espalda necesita saber que retrocedía.
        boolean running = input.isDown(Action.DASH) && !input.wasPressed(Action.DASH);
        if (!onGround || running) {
            facing = wanted;
            backpedal = 0;
            return;
        }
        backpedal += dt;
        if (backpedal >= BACKPEDAL_TIME) {
            facing = wanted;
            backpedal = 0;
            turnPose = TURN_POSE_TIME;
        }
    }

    private void startActions(PlayerInput input, double moveX, double moveY) {
        if (isCramped()) {
            // Sin sitio para levantarse no se salta, ni se ataca, ni se carga, ni se cura: como mucho, deslizarse.
            if (input.wasPressed(Action.DASH)) {
                startDash(input, moveX, moveY);
            }
            return;
        }
        if (jumpBuffer > 0 && coyoteTimer > 0) {
            boolean flip = backpedal > 0; // Saltar retrocediendo: voltereta hacia atrás.
            jump();
            if (flip) {
                vy = -BACKFLIP_JUMP_SPEED;
                backflip = BACKFLIP_TIME;
                backpedal = 0;
            }
        } else if (jumpBuffer > 0 && wallCoyoteTimer > 0) {
            wallJump(moveX, moveY); // Se acaba de soltar de la pared.
        } else if (input.wasPressed(Action.DASH)) {
            startDash(input, moveX, moveY);
        } else if (attackPressed(input)) {
            if (isRunning(input, moveY) && kickWindow <= 0) {
                startRunAttack();
            } else {
                startAttack(moveX, moveY);
            }
        } else if (input.wasPressed(Action.SPECIAL) && power >= SPECIAL_COST) {
            startCharge();
        } else if (input.wasPressed(Action.HEAL)) {
            startHeal();
        }
    }

    private void jump() {
        vy = -JUMP_SPEED;
        onGround = false;
        jumpBuffer = 0;
        coyoteTimer = 0;
        jumpHeld = true;
    }

    /** ¿Hay un ataque pedido (o guardado en ventana) y se puede atacar? El bloqueo por parry enemigo lo impide. */
    private boolean attackPressed(PlayerInput input) {
        return attackLock <= 0 && !isCramped() && attackBuffer.isBuffered();
    }

    /** Duración del golpe en curso: el primero del combo es el rápido; los encadenados, más largos. */
    private double attackTime() {
        return comboStep == 0 ? ATTACK_TIME : COMBO_ATTACK_TIME;
    }

    /** ¿Está pegado a la pared, o atacando desde ella? Entonces sus acciones salen hacia fuera. */
    private boolean isClingingToWall() {
        return state == State.WALL || (state == State.ATTACK && attackFromWall);
    }

    /**
     * Se pega a la pared si está en el aire, la toca y empuja hacia ella. Al
     * pegarse recarga el dash, que es lo que da juego a las paredes.
     *
     * @return si se ha pegado.
     */
    private boolean tryStickToWall(World world, double moveX) {
        if (onGround || Math.abs(moveX) <= AIM_THRESHOLD) {
            return false;
        }
        int side = moveX > 0 ? 1 : -1;
        if (!touchesWall(world, side)) {
            return false;
        }
        wallSide = side;
        vx = 0;
        vy = 0;
        facing = -side;
        airDashAvailable = true;
        dashCooldown = 0;
        setState(State.WALL);
        return true;
    }

    /**
     * Pegado a la pared: saltar, dashar y atacar salen hacia fuera; arriba y
     * abajo hacen correr por ella; dejar de empujar hacia ella, o llegar al
     * suelo, suelta.
     */
    private void updateWall(PlayerInput input, World world, double moveX, double moveY) {
        wallCoyoteTimer = WALL_COYOTE;
        facing = -wallSide;
        vx = 0;
        if (onGround || !touchesWall(world, wallSide)) {
            setState(State.NORMAL); // Llegó al suelo o la pared se acabó.
            return;
        }
        if (jumpBuffer > 0) {
            wallJump(moveX, moveY);
            return;
        }
        if (moveX * wallSide <= AIM_THRESHOLD) {
            setState(State.NORMAL); // Dejó de empujar: se suelta y cae.
            return;
        }
        if (input.wasPressed(Action.DASH)) {
            startDash(input, moveX, moveY);
        } else if (attackPressed(input)) {
            startAttack(moveX, moveY);
        }
        if (state == State.WALL) {
            vy = moveY < -AIM_THRESHOLD ? -WALL_RUN_UP_SPEED : moveY > AIM_THRESHOLD ? WALL_RUN_DOWN_SPEED : 0;
        }
    }

    /**
     * Salto de pared: sale despedido hacia fuera. Con abajo, en diagonal
     * hacia abajo; solo empujando hacia fuera, horizontal; en cualquier otro
     * caso (neutro, hacia la pared o con arriba), en diagonal hacia arriba.
     * La velocidad horizontal la gestiona luego la inercia del aire.
     */
    private void wallJump(double moveX, double moveY) {
        int out = -wallSide;
        boolean down = moveY > AIM_THRESHOLD;
        boolean up = moveY < -AIM_THRESHOLD;
        boolean pushingOut = moveX * out > AIM_THRESHOLD;
        if (down) {
            vx = out * WALL_JUMP_DOWN_X;
            vy = WALL_JUMP_DOWN_Y;
        } else if (pushingOut && !up) {
            vx = out * WALL_JUMP_SIDE_X;
            vy = WALL_JUMP_SIDE_Y;
        } else {
            vx = out * WALL_JUMP_UP_X;
            vy = WALL_JUMP_UP_Y;
        }
        facing = out;
        onGround = false;
        jumpBuffer = 0;
        coyoteTimer = 0;
        wallCoyoteTimer = 0;
        jumpHeld = false; // Salto completo: los valores ya son los buscados.
        setState(State.NORMAL);
    }

    private void startAttack(double moveX, double moveY) {
        attackBuffer.clear();
        // Con el combo caliente se encadena el siguiente golpe; si no, empieza de cero.
        comboStep = comboTimer > 0 ? (comboStep + 1) % COMBO_MULTIPLIERS.length : 0;
        if (kickWindow > 0) {
            comboStep = COMBO_MULTIPLIERS.length - 1; // Tras la patada sale directamente el golpe fuerte.
            kickWindow = 0;
        }
        if (comboStep == 0 && comboChained) {
            comboVariant = 1 - comboVariant;
        }
        comboChained = comboStep > 0;
        comboTimer = attackTime() + COMBO_CHAIN_WINDOW;
        attackFromWall = isClingingToWall(); // Antes de apuntar: espeja el ataque.
        if (attackFromWall) {
            vy = 0; // Que no arrastre la velocidad de correr por la pared.
        }
        aimAttack(moveX, moveY);
        hitThisAttack.clear();
        weaponTracker.reset();
        sounds.play(Sound.SWING); // Siempre, acierte o no: si da, suena además el golpe.
        setState(State.ATTACK);
    }

    /** ¿Va corriendo por el suelo? El dash recién pulsado aún no es correr. */
    private boolean isRunning(PlayerInput input, double moveY) {
        return onGround && input.isDown(Action.DASH) && !input.wasPressed(Action.DASH)
                && Math.abs(vx) > WALK_SPEED && Math.abs(moveY) < FAST_FALL_INPUT;
    }

    private void startRunAttack() {
        attackBuffer.clear();
        facing = vx > 0 ? 1 : -1;
        attackDirX = facing;
        attackDirY = 0;
        attackFromWall = false;
        comboStep = 0; // El daño de cada tajo es el de los dos primeros golpes del combo.
        comboTimer = 0;
        hitThisAttack.clear();
        weaponTracker.reset();
        sounds.play(Sound.SWING);
        setState(State.RUN_ATTACK);
    }

    /** Avanza frenando poco a poco mientras gira; solo el dash lo corta. */
    private void updateRunAttack(PlayerInput input, double moveX, double moveY) {
        vx = facing * RUN_SPEED * (1 - 0.5 * stateTime / RUN_ATTACK_TIME);
        if (input.wasPressed(Action.DASH)) {
            startDash(input, moveX, moveY);
        }
        if (state != State.RUN_ATTACK) {
            return;
        }
        if (comboStep == 0 && stateTime >= RUN_SECOND_SLASH) {
            comboStep = 1;
            hitThisAttack.clear();
            weaponTracker.reset();
            sounds.play(Sound.SWING);
        }
        if (stateTime >= RUN_ATTACK_TIME) {
            comboStep = 0;
            setState(State.NORMAL);
        }
    }

    /** El gancho sale de pie, agachado o desde la pared, y con la recarga lista. */
    private boolean canHook() {
        return hookCooldown <= 0 && !isCramped() && (state == State.NORMAL || state == State.CROUCH || state == State.WALL);
    }

    /** El agarre hacia donde se apunta; sin marcar nada, en diagonal hacia delante y arriba. */
    private Hook.Target findHook(World world, double moveX, double moveY) {
        boolean aiming = Math.hypot(moveX, moveY) >= AIM_THRESHOLD;
        return Hook.find(world.getSolids(), world::isGrabbable, world.enemies(), world.ducts(), centerX(), centerY(),
                aiming ? moveX : facing, aiming ? moveY : -1, width, height);
    }

    /** @return si había dónde agarrarse; si no, el botón no hace nada. */
    private boolean startHook(World world, double moveX, double moveY) {
        Hook.Target target = findHook(world, moveX, moveY);
        if (target == null) {
            return false;
        }
        hookTarget = target;
        hookSide = centerX() <= target.x() ? -1 : 1;
        facing = -hookSide;
        hookCooldown = HOOK_COOLDOWN;
        vx = 0;
        vy = 0;
        jumpHeld = false;
        jumpBuffer = 0;
        coyoteTimer = 0;
        wallCoyoteTimer = 0;
        sounds.play(Sound.HOOK);
        setState(State.HOOK);
        return true;
    }

    /** Tira en línea recta hasta el agarre. El dash y el ataque lo cancelan. */
    private void updateHook(PlayerInput input, World world, double moveX, double moveY, double dt) {
        // Pasando ya por la boca de un conducto no se puede cortar el tirón: de pie se quedaría dentro de la chapa.
        boolean threading = hookTarget.mouth() != null && !fits(HEIGHT);
        if (input.wasPressed(Action.DASH) && !threading) {
            startDash(input, moveX, moveY);
            if (state != State.HOOK) {
                return;
            }
        }
        if (attackPressed(input) && !threading) {
            vx *= DASH_END_SPEED_KEPT;
            vy *= DASH_END_SPEED_KEPT;
            startAttack(moveX, moveY);
            return;
        }
        Enemy enemy = hookTarget.enemy();
        if (stateTime >= HOOK_MAX_TIME || (enemy != null && (!enemy.isAlive() || enemy.isThrown()))) {
            setState(State.NORMAL);
            return;
        }
        if (stateTime < HOOK_THROW_TIME) {
            return;
        }
        // Donde tiene que acabar: a caballo del borde, o pegado al costado del enemigo y a su altura.
        Duct.Mouth mouth = hookTarget.mouth();
        double goalX = mouth != null ? mouth.x() + mouth.inward() * (width / 2 + 4) - width / 2
                : enemy == null ? hookTarget.x() - width / 2
                : hookSide < 0 ? enemy.x - width : enemy.x + enemy.width;
        double goalY = mouth != null ? mouth.floorY() - height
                : enemy == null ? hookTarget.y() - height : enemy.y + enemy.height - height;
        double distance = Math.hypot(goalX - x, goalY - y);
        boolean touching = enemy != null && bounds().intersects(enemy.bounds());
        if (distance > HOOK_SPEED * dt && !touching) {
            vx = (goalX - x) / distance * HOOK_SPEED;
            vy = (goalY - y) / distance * HOOK_SPEED;
            x += vx * dt;
            y += vy * dt;
            return;
        }
        x = goalX;
        y = goalY;
        airDashAvailable = true;
        dashCooldown = 0;
        setState(State.NORMAL);
        if (mouth != null) {
            crouchInto(mouth);
        } else if (enemy == null) {
            vx = hookTarget.inward() * HOOK_LEDGE_PUSH;
            vy = -HOOK_LEDGE_POP;
        } else {
            facing = -hookSide;
            enemy.kicked(facing, KICK_STAMINA_LOSS, KICK_PUSH);
            vx = facing * KICK_DRIFT;
            vy = -KICK_HOP;
            comboTimer = 0;
            kickWindow = KICK_FOLLOW_WINDOW;
            kickPose = KICK_POSE_TIME;
        }
    }

    /** Punto del agarre ahora mismo: el enemigo se mueve y el cable lo sigue. */
    private double hookPointX(Hook.Target target) {
        return target.enemy() == null ? target.x() : target.enemy().centerX();
    }

    private double hookPointY(Hook.Target target) {
        return target.enemy() == null ? target.y() : target.enemy().centerY();
    }

    /** El cable mientras tira y, si no, el círculo sobre lo que se está apuntando (el apuntado no se dibuja). */
    void renderHook(Graphics2D g) {
        if (state == State.HOOK) {
            double reach = Math.min(stateTime / HOOK_THROW_TIME, 1);
            double fromX = centerX() + facing * 8;
            double fromY = y + 22;
            g.setColor(HOOK_CABLE);
            g.setStroke(new BasicStroke(2));
            g.drawLine((int) fromX, (int) fromY, (int) (fromX + (hookPointX(hookTarget) - fromX) * reach),
                    (int) (fromY + (hookPointY(hookTarget) - fromY) * reach));
        } else if (hookAim != null && state != State.DEAD) {
            int cx = (int) hookPointX(hookAim);
            int cy = (int) hookPointY(hookAim);
            g.setColor(HOOK_MARK);
            g.setStroke(new BasicStroke(3));
            g.drawOval(cx - 9, cy - 9, 18, 18);
            g.fillOval(cx - 3, cy - 3, 6, 6);
        }
        g.setStroke(new BasicStroke());
    }

    /** Saltar justo después de pasar por debajo de un enemigo: rebota en él y lo vuelve a tumbar. */
    private boolean tryRebound(double moveX) {
        boolean able = state == State.SLIDE || state == State.NORMAL || state == State.CROUCH;
        if (jumpBuffer <= 0 || reboundTimer <= 0 || !able || !reboundTarget.isAlive() || reboundTarget.isThrown()
                || distanceTo(reboundTarget) > COUNTER_REACH) {
            return false;
        }
        leaveCurrentState();
        reboundTimer = 0;
        reboundTarget.trip(0);
        bounceOn(reboundTarget, moveX);
        return true;
    }

    /** Se sube encima del enemigo, lo empuja y sale disparado hacia arriba con el dash del aire. */
    private void bounceOn(Enemy target, double moveX) {
        // Empuja hacia donde marca el stick o, sin marcar nada, hacia donde mira.
        target.knockBack(Math.abs(moveX) > AIM_THRESHOLD ? (int) Math.signum(moveX) : facing, BOUNCE_PUSH);
        x = target.centerX() - width / 2;
        y = target.y - height;
        vx = moveX * RUN_SPEED;
        // No usa jump(): el rebote siempre es completo, aunque se suelte el botón.
        vy = -BOUNCE_SPEED;
        onGround = false;
        jumpBuffer = 0;
        airDashAvailable = true;
        dashCooldown = 0;
    }

    /** ¿Va deslizándose? Entonces pasa por debajo de los enemigos y los tumba. */
    boolean isSliding() {
        return state == State.SLIDE;
    }

    /** ¿Va colgado del cable? Atraviesa lo que haya por el camino. */
    boolean isHooking() {
        return state == State.HOOK;
    }

    /**
     * El deslizamiento está pasando por debajo de {@code enemy}: queda la
     * opción de rebotar en él.
     *
     * @return si toca tumbarlo (una vez por deslizamiento).
     */
    boolean passUnder(Enemy enemy) {
        reboundTarget = enemy;
        reboundTimer = REBOUND_WINDOW;
        return tripped.add(enemy);
    }

    /**
     * Suelta la carga: gasta la barra y sale el dash especial hacia donde se
     * apunte. En el suelo y con agacharse mantenido es un deslizamiento dañino.
     */
    private void releaseSpecial(PlayerInput input, double moveX, double moveY) {
        sounds.play(Sound.DASH);
        chargeMultiplier = 1 + chargeFraction();
        power -= SPECIAL_COST;
        aimAttack(moveX, moveY);
        hitThisAttack.clear();
        specialDodgeEmpowered = false;

        double dirX = attackDirX;
        double dirY = attackDirY;
        if (onGround && input.isDown(Action.CROUCH)) {
            startSlide(facing, true); // aimAttack ya lo ha girado hacia donde se apunta.
            return;
        }
        if (onGround && dirY > 0) {
            dirX = alongGround(dirX);
            dirY = 0;
        }
        dashDirX = dirX;
        dashDirY = dirY;
        if (dirX != 0) {
            facing = dirX > 0 ? 1 : -1;
        }
        vx = dirX * SPECIAL_DASH_SPEED;
        vy = dirY * SPECIAL_DASH_SPEED;
        jumpHeld = false;
        perfectDodgeUsed = false;
        setState(State.SPECIAL_DASH);
    }

    /** Dirección del ataque: la que se marca o, sin marcar nada, hacia delante. */
    private void aimAttack(double moveX, double moveY) {
        double length = Math.hypot(moveX, moveY);
        if (length < AIM_THRESHOLD) {
            attackDirX = facing;
            attackDirY = 0;
        } else {
            attackDirX = moveX / length;
            attackDirY = moveY / length;
        }
        if (isClingingToWall() && attackDirX * wallSide > 0) {
            attackDirX = -attackDirX; // En la pared se ataca hacia fuera, nunca contra ella.
        }
        // Arriba o abajo rectos no cambian hacia dónde mira.
        if (Math.abs(attackDirX) >= DIAGONAL_THRESHOLD) {
            facing = attackDirX > 0 ? 1 : -1;
        }
    }

    /**
     * Zona de golpe de la katana, pegada al cuerpo en la dirección del ataque:
     * larga ({@link #ATTACK_REACH}) hacia donde se golpea y más estrecha
     * ({@link #ATTACK_THICKNESS}) de lado. En diagonal, cada lado mezcla las
     * dos medidas según lo inclinado que vaya. Su centro se aleja del centro
     * del cuerpo lo que mide el cuerpo hasta su borde en esa dirección, más
     * medio alcance.
     */
    private Rectangle2D.Double attackZone() {
        double ax = Math.abs(attackDirX);
        double ay = Math.abs(attackDirY);
        double zoneWidth = ATTACK_THICKNESS + (ATTACK_REACH - ATTACK_THICKNESS) * ax;
        double zoneHeight = ATTACK_THICKNESS + (ATTACK_REACH - ATTACK_THICKNESS) * ay;
        double reach = ax * width / 2 + ay * height / 2 + ATTACK_REACH / 2;
        double centerX = centerX() + attackDirX * reach;
        double centerY = centerY() + attackDirY * reach;
        return new Rectangle2D.Double(centerX - zoneWidth / 2, centerY - zoneHeight / 2, zoneWidth, zoneHeight);
    }

    /**
     * Empieza la curación: 1 s con el personaje plantado. La barra se gasta
     * al iniciar y la cura se aplica al acabar; si un golpe interrumpe, la
     * curación se pierde y la barra no vuelve.
     */
    private void startHeal() {
        if (healCooldown > 0 || power <= 0 || health >= MAX_HEALTH) {
            return;
        }
        attackBuffer.clear();
        healAmount = HEAL_AT_FULL_POWER * power / MAX_POWER;
        power = 0;
        healCooldown = HEAL_COOLDOWN;
        sounds.play(Sound.HEAL);
        setState(State.HEAL);
    }

    /** Un acierto llena a la vez las dos barras, la de poder y la de lanzamiento. */
    private void gainPower(double amount) {
        power = Math.min(MAX_POWER, power + amount);
        throwPower = Math.min(MAX_THROW_POWER, throwPower + amount);
    }

    /**
     * Dash en la dirección que se marca (8 direcciones o analógica). Sin
     * dirección se queda en el sitio, solo invulnerable. En el suelo y con
     * agacharse mantenido es un deslizamiento hacia donde se marque o se mire.
     */
    private void startDash(PlayerInput input, double moveX, double moveY) {
        if (dashCooldown > 0 || !(onGround || airDashAvailable)) {
            return;
        }
        attackBuffer.clear();
        double length = Math.hypot(moveX, moveY);
        if (isCramped()) {
            if (onGround) { // Aquí el dash, con agacharse o sin él, es un deslizamiento.
                sounds.play(Sound.DASH);
                startSlide(Math.abs(moveX) > AIM_THRESHOLD ? (int) Math.signum(moveX) : facing, false);
            }
            return;
        }
        sounds.play(Sound.DASH);
        double dirX = length < AIM_THRESHOLD ? 0 : moveX / length;
        double dirY = length < AIM_THRESHOLD ? 0 : moveY / length;
        if (isClingingToWall() && dirX * wallSide > 0) {
            dirX = -dirX; // Desde la pared el dash sale hacia fuera.
        }

        if (onGround && input.isDown(Action.CROUCH)) {
            startSlide(Math.abs(dirX) >= DIAGONAL_THRESHOLD ? (int) Math.signum(dirX) : facing, false);
            return;
        }
        if (onGround && dirY > 0) {
            dirX = alongGround(dirX);
            dirY = 0;
        }

        if (!onGround) {
            airDashAvailable = false;
        }
        // Hacia la espalda mientras retrocede (o en la voltereta): pirueta sin girarse.
        backDash = (backpedal > 0 || backflip > 0) && dirX * facing < 0 && Math.abs(dirY) < DIAGONAL_THRESHOLD;
        if (dirX != 0 && !backDash) {
            facing = dirX > 0 ? 1 : -1;
        }
        dashDirX = dirX;
        dashDirY = dirY;
        vx = dirX * DASH_SPEED;
        vy = dirY * DASH_SPEED;
        jumpHeld = false;
        perfectDodgeUsed = false;
        setState(State.DASH);
    }

    private void endDash() {
        vx *= DASH_END_SPEED_KEPT;
        vy *= DASH_END_SPEED_KEPT;
        // Tras una esquiva perfecta el dash queda listo ya: se puede encadenar.
        dashCooldown = counterWindow > 0 ? 0 : DASH_COOLDOWN;
        setState(State.NORMAL);
    }

    private void endSpecialDash() {
        vx *= DASH_END_SPEED_KEPT;
        vy *= DASH_END_SPEED_KEPT;
        setState(State.NORMAL);
    }

    /**
     * Corta el dash porque otro botón lo cancela: la acción que empieza
     * pasa a gestionar la velocidad, así que aquí no se aplica el recorte
     * de fin de dash. El dash sí cuenta como gastado (mismo cooldown que
     * si hubiera terminado solo).
     */
    private void cancelDash() {
        // Tras una esquiva perfecta el dash queda listo ya: se puede encadenar.
        dashCooldown = counterWindow > 0 ? 0 : DASH_COOLDOWN;
        setState(State.NORMAL);
    }

    /** Igual que {@link #cancelDash()} pero para el dash especial, que no fija cooldown de dash. */
    private void cancelSpecialDash() {
        setState(State.NORMAL);
    }

    /**
     * Empieza la carga del dash especial: plantado y flotando desde este
     * mismo frame; la barra se gasta al soltar.
     */
    private void startCharge() {
        attackBuffer.clear();
        vx = 0;
        if (!onGround) {
            vy = 0; // En el aire, la carga empieza a flotar ya.
        }
        sounds.play(Sound.CHARGE);
        setState(State.CHARGE);
    }

    /**
     * Deslizamiento bajo y rápido. Si {@code damaging} viene del dash
     * especial: atraviesa a los enemigos haciéndoles daño en vez de solo
     * pasar por debajo de las balas.
     */
    private void startSlide(int direction, boolean damaging) {
        facing = direction;
        slideDamaging = damaging;
        slideSpeed = SLIDE_SPEED;
        hitThisAttack.clear();
        tripped.clear();
        setState(State.SLIDE);
    }

    private void endSlide() {
        slideDamaging = false;
        dashCooldown = DASH_COOLDOWN;
        setState(State.NORMAL);
    }

    /** Cambia la altura sin mover los pies. */
    private void setHeight(double newHeight) {
        y += height - newHeight;
        height = newHeight;
    }

    /**
     * Contraataques tras una esquiva perfecta. Cada uno usa un botón:
     * <ul>
     *   <li>Atacar: se planta junto al enemigo y le golpea normal.</li>
     *   <li>Saltar: rebota sobre él (le aturde) y sale disparado hacia arriba
     *       con el dash del aire recuperado.</li>
     *   <li>Lanzar: lo tira en la dirección que se marque; se hace daño al
     *       estrellarse y daña a quien pille por el camino. Gasta barra de
     *       lanzamiento: sin ella no se puede.</li>
     * </ul>
     *
     * @return si se ha hecho alguno.
     */
    private boolean tryCounter(PlayerInput input, double moveX, double moveY) {
        Enemy target = counterTarget;
        if (attackPressed(input)) {
            leaveCurrentState();
            int side = centerX() >= target.centerX() ? 1 : -1;
            x = side > 0 ? target.x + target.width + 2 : target.x - width - 2;
            y = target.y + target.height - height;
            facing = -side;
            vx = 0;
            vy = 0;
            startAttack(0, 0); // Sin dirección: hacia donde mira, que es el enemigo.
        } else if (jumpBuffer > 0) {
            leaveCurrentState();
            target.takeHit(BOUNCE_DAMAGE, 0, 0);
            target.stagger(BOUNCE_STAMINA_LOSS);
            bounceOn(target, moveX);
        } else if (input.wasPressed(Action.THROW) && canThrow()) {
            leaveCurrentState();
            throwPower -= THROW_COST;
            throwPose = THROW_POSE_TIME;
            double length = Math.hypot(moveX, moveY);
            double dirX = length < AIM_THRESHOLD ? facing : moveX / length;
            double dirY = (length < AIM_THRESHOLD ? 0 : Math.min(moveY / length, 0)) - THROW_LIFT;
            double norm = Math.hypot(dirX, dirY);
            target.launch(dirX / norm * THROW_SPEED, dirY / norm * THROW_SPEED);
        } else {
            return false;
        }
        counterWindow = 0;
        counterTarget = null;
        return true;
    }

    /** Sale limpiamente del estado actual (dash, deslizamiento, carga...) antes de un contraataque. */
    private void leaveCurrentState() {
        if (state == State.SLIDE) {
            endSlide();
        }
        vx = 0;
        vy = 0;
        setState(State.NORMAL);
    }

    /** Carga del dash especial: de 0 a 1. */
    private double chargeFraction() {
        return Math.min(stateTime / MAX_CHARGE_TIME, 1);
    }

    /**
     * Hacia dónde se desliza al caer agachado: adonde se empuja o, sin empujar,
     * adonde lo lleva la inercia. 0 si cae a plomo: entonces solo se agacha.
     */
    private int landingDirection(double moveX) {
        if (Math.abs(moveX) > AIM_THRESHOLD) {
            return (int) Math.signum(moveX);
        }
        return Math.abs(vx) >= WALK_SPEED ? (int) Math.signum(vx) : 0;
    }

    /**
     * Componente horizontal de un dash que apunta hacia el suelo estando ya en
     * él: en diagonal va recto a toda velocidad y hacia abajo se queda en el sitio.
     */
    private static double alongGround(double dirX) {
        return Math.abs(dirX) < DIAGONAL_THRESHOLD ? 0 : Math.signum(dirX);
    }

    private static boolean isStraightDown(double dirX, double dirY) {
        return dirY >= DIAGONAL_THRESHOLD && Math.abs(dirX) < DIAGONAL_THRESHOLD;
    }

    /** Cambia de estado. La altura del cuerpo depende solo de él, así que se ajusta aquí. */
    private void setState(State next) {
        if (next != State.NORMAL) {
            // Cualquier acción corta el retroceso, la voltereta y el giro: ya los ha leído quien los necesitaba.
            backpedal = 0;
            backflip = 0;
            turnPose = 0;
        }
        if (state == State.CHARGE && next != State.CHARGE) {
            sounds.stop(Sound.CHARGE); // Soltada, cancelada o interrumpida: deja de subir.
        }
        if (next != State.ATTACK && next != State.RUN_ATTACK) {
            weaponTracker.reset();
        }
        state = next;
        stateTime = 0;
        double wanted = switch (next) {
            case SLIDE -> SLIDE_HEIGHT;
            case CROUCH, DUCT_PULL, DUCT_DROP -> CROUCH_HEIGHT;
            default -> HEIGHT;
        };
        // La regla general: si no hay sitio para levantarse, no se levanta. Lo que la dejaría de pie (acabar un
        // deslizamiento, un golpe, caer abatida) la deja agachada.
        if (wanted > height && !fits(wanted)) {
            wanted = CROUCH_HEIGHT;
            if (next == State.NORMAL) {
                state = State.CROUCH;
            }
        }
        setHeight(wanted);
    }
}