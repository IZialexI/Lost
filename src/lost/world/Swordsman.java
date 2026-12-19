package lost.world;

import java.awt.Color;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.concurrent.ThreadLocalRandom;

import lost.audio.Sound;
import lost.audio.SoundPlayer;
import lost.sprite.Animation;
import lost.sprite.WeaponTrack;

/**
 * Enemigo cuerpo a cuerpo ágil con espada: más vida que el tirador y menos que
 * el bruto, más alcance que el bruto, tajos rápidos que quitan poco y un dash.
 * <p>
 * Dos avisos distintos: la espada levantada (parpadeo naranja, como el bruto)
 * antes de cada tajo y el cuerpo <em>iluminado</em> (cian) antes del dash.
 * <p>
 * Sabe defenderse: si un ataque normal del jugador le va a dar de frente y no
 * está ocupado, le hace parry; el golpe no le hace nada y el jugador se queda
 * sin poder atacar (ni parryar) un momento. En su dash el parry del jugador
 * lo deja inmune pero no le afecta a él; para pararlo hay que dashar en su
 * misma dirección, que lo aturde (y le baja más estamina con esquiva perfecta).
 */
final class Swordsman extends Enemy {

    /** Carpeta de sus animaciones. */
    private static final String FOLDER = "espadachin";

    private static final double WIDTH = 44;
    private static final double HEIGHT = 70;
    /** Más vida que antes (7; decisión de Zia): el duelo con él dura. */
    private static final double MAX_HEALTH = 10;
    /** Algo más de estamina que antes (1,0): parecida a la del guardia pesado. */
    private static final double STAMINA_WEAKNESS = 0.9;
    /** Más rápido que antes (280): casi corre como el jugador (540) a ratos, nunca le gana. */
    private static final double SPEED = 330;
    /**
     * Sube bordes rápido, de hasta 200 px (salta tan alto como el jugador y se
     * agarra), salta huecos largos y escala paredes de cualquier altura.
     */
    private static final NavGraph.Mobility MOBILITY = new NavGraph.Mobility(200, 280, true, WIDTH, HEIGHT);
    private static final double CLIMB_TIME = 0.28;

    /** Distancia (entre los bordes de los cuerpos) a la que empieza a atacar. */
    private static final double ATTACK_DISTANCE = 90;
    private static final double ATTACK_HEIGHT_TOLERANCE = 90;

    /** Ataca algo más lento que antes (0,35 y 0,16): más fácil de leer, pero ataca más a menudo. */
    private static final double WINDUP_TIME = 0.42;
    /** Entre tajos del combo el aviso es mucho más corto: el combo aprieta. */
    private static final double COMBO_WINDUP_TIME = 0.2;
    private static final double SLASH_TIME = 0.08;
    /** Más agresivo: apenas se para tras un combo (antes 0,4). */
    private static final double RECOVER_TIME = 0.3;
    private static final int COMBO_HITS = 3;
    private static final double SWORD_REACH = 120;
    /** Más daño que antes (1), por tajo y en el dash. */
    private static final double DAMAGE = 1.5;

    // Dash.
    /** Espera entre dashes, al azar entre estos dos valores. */
    private static final double DASH_WAIT_MIN = 2;
    private static final double DASH_WAIT_MAX = 3;
    /** Solo lo hace si el jugador está entre estas dos distancias (horizontales). */
    private static final double DASH_MIN_DISTANCE = 200;
    private static final double DASH_MAX_DISTANCE = 600;
    private static final double DASH_WARNING_TIME = 0.4;
    private static final double DASH_SPEED = 1100;
    private static final double DASH_TIME = 0.3;

    /** Con menos desnivel que este (entre los centros), el dash va recto por el suelo; con más, hacia donde esté. */
    private static final double DASH_LEVEL_TOLERANCE = 40;
    /** Estocada al acabar el dash con el jugador al alcance: aviso corto, pero se ve. */
    private static final double THRUST_WINDUP_TIME = 0.3;

    // Salto: tan alto como el del jugador; cae dando un tajo. También al rebotar en una pared.
    private static final double JUMP_SPEED = 820;
    private static final double JUMP_WARNING_TIME = 0.3;
    private static final double JUMP_MIN_DISTANCE = 130;
    private static final double JUMP_MAX_DISTANCE = 320;
    /** Velocidad horizontal máxima del salto, y la del rebote en una pared. */
    private static final double JUMP_MAX_SPEED = 450;
    private static final double WALL_BOUNCE_SPEED = 600;
    /** Cae a esta distancia del jugador (entre centros). */
    private static final double JUMP_LANDING_GAP = 75;
    private static final double JUMP_WAIT_MIN = 2.5;
    private static final double JUMP_WAIT_MAX = 4;
    /** Alcance del tajo en salto por delante del cuerpo (el cuerpo también cuenta). */
    private static final double JUMP_SLASH_REACH = 80;
    /** La zona que hace daño acaba a esta altura de los pies: así la espada llega antes que el golpe y se puede parar. */
    private static final double JUMP_SLASH_FEET_MARGIN = 30;
    /** Lo que se tarda en bajar la espada al caer (luego se queda abajo). */
    private static final double JUMP_SLASH_TIME = 0.25;

    // Parry al jugador.
    private static final double PARRY_COOLDOWN = 1.5;

    /** Empujón que se lleva el jugador si le hace parry mientras escala. */
    private static final double CLIMB_PARRY_PUSH = 600;

    /** Fracción de su estamina máxima que pierde si el dash del jugador es una esquiva perfecta contra el suyo. */
    private static final double PERFECT_CLASH_STAMINA = 0.25;

    private static final Animation IDLE = load("quieto");
    private static final Animation WALK = load("andar");
    /** Cada tajo del combo tiene su aviso y su golpe: hacia abajo, hacia arriba y estocada. */
    private static final Animation[] RAISE_SWORD = { load("aviso1"), load("aviso2"), load("aviso3") };
    private static final Animation[] SLASHES = { load("tajo1"), load("tajo2"), load("tajo3") };
    private static final Animation RECOVERING = load("recuperar");
    private static final Animation DASH_READY = load("aviso_dash");
    private static final Animation PARRY = load("parry");
    private static final Animation JUMP_READY = load("aviso_salto");
    private static final Animation JUMP_RISE = load("salto_ataque");
    private static final Animation JUMP_SLASH = load("tajo_salto");
    private static final WeaponTrack JUMP_SWORD = track("tajo_salto");
    /** El dash según hacia dónde va: recto, y en diagonal o vertical hacia arriba y hacia abajo. */
    private static final String[] DASH_NAMES = { "dash", "dash_diagonal_arriba", "dash_arriba", "dash_diagonal_abajo", "dash_abajo" };
    private static final Animation[] DASHES = Arrays.stream(DASH_NAMES).map(Swordsman::load).toArray(Animation[]::new);
    private static final WeaponTrack[] DASH_SWORDS = Arrays.stream(DASH_NAMES).map(Swordsman::track).toArray(WeaponTrack[]::new);
    /** Los dos órdenes de los tajos del combo, que se alternan. */
    private static final int[][] COMBO_ORDERS = { { 0, 1, 2 }, { 1, 0, 2 } };
    /** El tajo que es una estocada: el que cierra el combo y el de después del dash. */
    private static final int THRUST = 2;
    private static final Animation WALL_RUN = load("pared_subir");
    /** Dónde va la espada en cada tajo: la katana puede pararla. */
    private static final WeaponTrack[] SLASH_SWORD = { track("tajo1"), track("tajo2"), track("tajo3") };
    /** Píxeles que recorre en una vuelta completa de la animación de andar. */
    private static final double WALK_CYCLE = 80;
    /** Segundos que se ve el gesto de su parry. */
    private static final double PARRY_POSE_TIME = 0.2;
    /** Cuerpo iluminado antes del dash. */
    private static final Color DASH_WARNING_TINT = new Color(90, 235, 255, 210);

    private enum Phase { CHASE, WINDUP, SLASH, RECOVER, DASH_WARNING, DASH, JUMP_WARNING, JUMP }

    private Phase phase = Phase.CHASE;
    private double phaseTime;
    private int comboHits;
    /** Cada tajo (y el dash) solo puede dar una vez, aunque su zona dure varios pasos. */
    private boolean swingResolved;
    /** Segundos hasta poder volver a dashar. */
    private double dashWait = randomDashWait();
    /** Segundos hasta poder volver a hacerle parry al jugador. */
    private double parryCooldown;
    /** Lado hacia el que va el dash en curso: 1 o -1. */
    private int dashDirection;
    /** Dirección exacta del dash (unitaria): parte horizontal, sin signo, y vertical (hacia abajo, positiva). */
    private double dashX = 1;
    private double dashY;
    /** En el dash en curso ya va en diagonal (o en vertical) por el aire. */
    private boolean diving;
    /** Qué dibujo del dash toca (índice en {@link #DASH_NAMES}). */
    private int dashPose;
    /** Segundos hasta poder volver a saltar sobre el jugador. */
    private double jumpWait = ThreadLocalRandom.current().nextDouble(JUMP_WAIT_MIN, JUMP_WAIT_MAX);
    private double jumpVx;
    /** Ya ha rebotado en una pared en este salto. */
    private boolean bounced;
    /** Segundos que lleva cayendo en el salto: entonces corta. */
    private double fallTime;
    /** El tajo en curso es la estocada suelta de después del dash. */
    private boolean dashThrust;
    /** Cuál de los {@link #COMBO_ORDERS} toca. */
    private int comboOrder;

    Swordsman(double x, double feetY, SoundPlayer sounds) {
        super(x, feetY, WIDTH, HEIGHT, Size.MEDIUM, MAX_HEALTH, STAMINA_WEAKNESS, FOLDER, sounds);
    }

    @Override
    protected void think(World world, double dt) {
        phaseTime += dt;
        parryCooldown -= dt;
        dashWait -= dt;
        jumpWait -= dt;
        Player player = world.nearestLivingPlayer(this);
        if (player == null) {
            walkSpeed = 0;
            if (isAttacking()) {
                cancelAttack(); // Que no se quede flotando a medio dash.
            }
            return;
        }

        switch (phase) {
            case CHASE -> {
                double dx = player.centerX() - centerX();
                if (canDash(world, player)) {
                    // También hacia una plataforma: antes que dar el rodeo por la ruta.
                    facing = dx >= 0 ? 1 : -1;
                    walkSpeed = 0;
                    setPhase(Phase.DASH_WARNING);
                    return;
                }
                if (followRoute(world, player, SPEED, dt)) {
                    return; // En otra cara del nivel: sube, salta o escala hacia el jugador.
                }
                facing = dx >= 0 ? 1 : -1;
                if (isInReach(player)) {
                    walkSpeed = 0;
                    comboHits = 0;
                    setPhase(Phase.WINDUP);
                } else if (jumpWait <= 0 && onGround && sameHeight(player)
                        && Math.abs(dx) >= JUMP_MIN_DISTANCE && Math.abs(dx) <= JUMP_MAX_DISTANCE) {
                    walkSpeed = 0;
                    setPhase(Phase.JUMP_WARNING);
                } else {
                    walkSpeed = facing * SPEED;
                }
            }
            case WINDUP -> {
                if (phaseTime >= windupTime()) {
                    swingResolved = false;
                    setPhase(Phase.SLASH);
                }
            }
            case SLASH -> {
                if (phaseTime >= SLASH_TIME) {
                    comboHits++;
                    boolean keepGoing = !dashThrust && comboHits < COMBO_HITS && isInReach(player);
                    if (keepGoing) {
                        setPhase(Phase.WINDUP);
                    } else {
                        finishCombo();
                    }
                }
            }
            case RECOVER -> {
                if (phaseTime >= RECOVER_TIME) {
                    setPhase(Phase.CHASE);
                }
            }
            case DASH_WARNING -> {
                // Sigue al jugador con la mirada hasta lanzarse.
                facing = player.centerX() >= centerX() ? 1 : -1;
                if (phaseTime >= DASH_WARNING_TIME) {
                    dashDirection = facing;
                    aimDash(player);
                    swingResolved = false;
                    setPhase(Phase.DASH);
                    sounds.play(Sound.DASH);
                }
            }
            case DASH -> {
                // Velocidad fija: el empujón de la aceleración normal es demasiado lento para esto.
                // Si en el paso anterior iba en diagonal y ha chocado en vertical (techo o suelo), se acabó.
                boolean blocked = diving && vy == 0;
                if (!diving && dashY > 0 && onGround) {
                    // Hacia abajo desde una plataforma: recto hasta pasar el borde y, ya en el aire, en diagonal.
                    vx = dashDirection * DASH_SPEED;
                } else {
                    vx = dashDirection * dashX * DASH_SPEED;
                    vy = dashY * DASH_SPEED;
                    diving = dashY != 0;
                }
                walkSpeed = vx;
                if (!onGround && dashX > 0 && touchesWall(world, dashDirection)) {
                    endDash();
                    startJump(-dashDirection * WALL_BOUNCE_SPEED); // Rebota en la pared, como el jugador.
                    bounced = true;
                } else if (phaseTime >= DASH_TIME || blocked || touchesWall(world, dashDirection)) {
                    endDash();
                    if (onGround && isInReach(player)) {
                        // Acaba al lado del jugador: se gira hacia él y remata con una estocada.
                        facing = player.centerX() >= centerX() ? 1 : -1;
                        dashThrust = true;
                        setPhase(Phase.WINDUP);
                    }
                }
            }
            case JUMP_WARNING -> {
                facing = player.centerX() >= centerX() ? 1 : -1;
                if (phaseTime >= JUMP_WARNING_TIME) {
                    // Para caer justo delante de donde está ahora el jugador: la espada llega antes que el cuerpo.
                    double airTime = 2 * JUMP_SPEED / World.GRAVITY;
                    double landing = player.centerX() - facing * JUMP_LANDING_GAP;
                    startJump(Math.clamp((landing - centerX()) / airTime, -JUMP_MAX_SPEED, JUMP_MAX_SPEED));
                    bounced = false;
                }
            }
            case JUMP -> {
                if (onGround && phaseTime > 0.1) {
                    vx = 0;
                    walkSpeed = 0;
                    setPhase(Phase.RECOVER);
                    return;
                }
                int side = jumpVx >= 0 ? 1 : -1;
                if (touchesWall(world, side)) {
                    if (bounced) {
                        jumpVx = 0;
                    } else {
                        startJump(-side * WALL_BOUNCE_SPEED);
                        bounced = true;
                    }
                }
                vx = jumpVx;
                walkSpeed = vx;
                fallTime = vy > 0 ? fallTime + dt : 0;
            }
        }
    }

    /** ¿Puede lanzarse ya hacia el jugador? Recargado, en el suelo, a buena distancia en cualquier dirección y sin nada en medio. */
    private boolean canDash(World world, Player player) {
        double distance = distanceTo(player);
        return dashWait <= 0 && onGround && distance >= DASH_MIN_DISTANCE && distance <= DASH_MAX_DISTANCE
                && world.lineOfSight(centerX(), centerY(), player.centerX(), player.centerY());
    }

    /** Fija la dirección del dash hacia el jugador: recta por el suelo si están a la misma altura. */
    private void aimDash(Player player) {
        double dx = player.centerX() - centerX();
        double dy = player.centerY() - centerY();
        dashX = 1;
        dashY = 0;
        diving = false;
        dashPose = 0;
        if (Math.abs(dy) > DASH_LEVEL_TOLERANCE) {
            double length = Math.hypot(dx, dy);
            dashX = Math.abs(dx) / length;
            dashY = dy / length;
            double angle = Math.toDegrees(Math.atan2(Math.abs(dy), Math.abs(dx)));
            dashPose = angle < 22.5 ? 0 : (angle < 67.5 ? 1 : 2) + (dy > 0 ? 2 : 0);
        }
    }

    /** Despega con la velocidad de salto del jugador y esa velocidad horizontal; al caer, corta. */
    private void startJump(double speedX) {
        jumpVx = speedX;
        vx = speedX;
        walkSpeed = speedX;
        vy = -JUMP_SPEED;
        onGround = false;
        fallTime = 0;
        swingResolved = false;
        facing = speedX > 0 ? 1 : speedX < 0 ? -1 : facing;
        jumpWait = ThreadLocalRandom.current().nextDouble(JUMP_WAIT_MIN, JUMP_WAIT_MAX);
        setPhase(Phase.JUMP);
    }

    /** Acaba el combo (o la estocada suelta): el siguiente combo va en el otro orden. */
    private void finishCombo() {
        if (!dashThrust) {
            comboOrder = (comboOrder + 1) % COMBO_ORDERS.length;
        }
        dashThrust = false;
        comboHits = 0;
        setPhase(Phase.RECOVER);
    }

    /** Cuál de los tres tajos toca ahora. */
    private int currentSlash() {
        return dashThrust ? THRUST : COMBO_ORDERS[comboOrder][comboHits];
    }

    /** En el dash va en línea recta, también por el aire. */
    @Override
    protected boolean floats() {
        return phase == Phase.DASH;
    }

    /** ¿Tiene al jugador al alcance de la espada, a una altura parecida? */
    private boolean isInReach(Player player) {
        double gap = Math.abs(player.centerX() - centerX()) - (width + player.width) / 2;
        return gap <= ATTACK_DISTANCE && sameHeight(player);
    }

    private boolean sameHeight(Player player) {
        return Math.abs(player.centerY() - centerY()) < ATTACK_HEIGHT_TOLERANCE;
    }

    private void endDash() {
        vx = 0;
        vy = 0;
        walkSpeed = 0;
        comboHits = 0;
        dashWait = randomDashWait();
        setPhase(Phase.RECOVER);
    }

    private static double randomDashWait() {
        return ThreadLocalRandom.current().nextDouble(DASH_WAIT_MIN, DASH_WAIT_MAX);
    }

    @Override
    protected void cancelAttack() {
        if (phase == Phase.DASH) {
            endDash();
            return;
        }
        walkSpeed = 0;
        finishCombo();
    }

    @Override
    protected boolean isAttacking() {
        return phase != Phase.CHASE && phase != Phase.RECOVER;
    }

    @Override
    Rectangle2D.Double attackHitbox() {
        if (swingResolved) {
            return null;
        }
        if (phase == Phase.DASH) {
            return bounds(); // En el dash el daño es el propio cuerpo.
        }
        if (phase == Phase.JUMP && fallTime > 0) {
            double left = facing > 0 ? x : x - JUMP_SLASH_REACH;
            return new Rectangle2D.Double(left, y + 10, width + JUMP_SLASH_REACH, height - 10 - JUMP_SLASH_FEET_MARGIN);
        }
        if (phase != Phase.SLASH) {
            return null;
        }
        double left = facing > 0 ? x + width : x - SWORD_REACH;
        return new Rectangle2D.Double(left, y + 10, SWORD_REACH, height - 20);
    }

    /** La espada mientras corta (tajo o dash), hasta que el golpe se resuelve. */
    @Override
    Line2D.Double weapon() {
        WeaponTrack sword = currentSword();
        return sword == null || swingResolved ? null : sword.at(swordProgress(), centerX(), y + height, facing);
    }

    @Override
    double weaponRadius() {
        WeaponTrack sword = currentSword();
        return sword == null ? 0 : sword.radius(swordProgress());
    }

    private WeaponTrack currentSword() {
        return switch (phase) {
            case SLASH -> SLASH_SWORD[currentSlash()];
            case DASH -> DASH_SWORDS[dashPose];
            case JUMP -> fallTime > 0 ? JUMP_SWORD : null; // Subiendo la lleva atrás: aún no corta.
            default -> null;
        };
    }

    private double swordProgress() {
        return switch (phase) {
            case DASH -> phaseTime / DASH_TIME;
            case JUMP -> fallTime / JUMP_SLASH_TIME;
            default -> phaseTime / SLASH_TIME;
        };
    }

    @Override
    double attackDamage() {
        return DAMAGE;
    }

    @Override
    void attackResolved() {
        swingResolved = true;
    }

    /** El parry del jugador contra su dash no le afecta: ni aturdido ni estamina. */
    @Override
    void parried() {
        if (phase != Phase.DASH) {
            super.parried();
        }
    }

    /** Parryar su dash tampoco da poder: el parry no le hace nada a él. */
    @Override
    boolean rewardsParry() {
        return phase != Phase.DASH;
    }

    /**
     * Parry al ataque normal del jugador: solo si le mira, no está ocupado
     * (atacando, dashando, aturdido o roto) y el parry está recargado. Escalando,
     * siempre, y además aparta al jugador.
     */
    @Override
    boolean blocksPlayerAttack(Player attacker) {
        if (!isAlert()) {
            return false; // Sin activar no se defiende (sigilo): muere de un golpe.
        }
        if (isClimbing()) {
            // Colgado no se le pilla: para el golpe y aparta al jugador de un empujón.
            attacker.pushedBack(attacker.centerX() >= centerX() ? 1 : -1, CLIMB_PARRY_PUSH);
            flash();
            return true;
        }
        boolean facingPlayer = facing == (attacker.centerX() >= centerX() ? 1 : -1);
        if (parryCooldown > 0 || !facingPlayer || isAttacking() || isStunned() || isBroken()) {
            return false;
        }
        parryCooldown = PARRY_COOLDOWN;
        flash();
        return true;
    }

    /**
     * Si el jugador dasha en su misma dirección mientras él dasha, lo frena en
     * seco y lo aturde; si era esquiva perfecta, además pierde un 25 % de la
     * estamina máxima. En dirección contraria no pasa nada: solo lo esquiva.
     */
    @Override
    void dashedThrough(Player player, boolean perfectDodge) {
        if (phase != Phase.DASH || player.dashSign() != dashDirection) {
            return;
        }
        if (perfectDodge) {
            drainStamina(PERFECT_CLASH_STAMINA);
        }
        stagger(0); // Aturde 0,25 s y corta el dash (cancelAttack).
    }

    private double windupTime() {
        return dashThrust ? THRUST_WINDUP_TIME : comboHits == 0 ? WINDUP_TIME : COMBO_WINDUP_TIME;
    }

    @Override
    protected BufferedImage currentFrame() {
        if (parryCooldown > PARRY_COOLDOWN - PARRY_POSE_TIME && !isAttacking()) {
            return PARRY.during(0); // Acaba de parar un golpe.
        }
        return switch (phase) {
            case CHASE -> walkSpeed == 0 ? IDLE.loop(age, 5) : WALK.travel(x * facing, WALK_CYCLE);
            case WINDUP -> RAISE_SWORD[currentSlash()].during(phaseTime / windupTime());
            case SLASH -> SLASHES[currentSlash()].during(swordProgress());
            case RECOVER -> RECOVERING.during(phaseTime / RECOVER_TIME);
            case DASH_WARNING -> DASH_READY.during(phaseTime / DASH_WARNING_TIME);
            case DASH -> DASHES[dashPose].during(phaseTime / DASH_TIME);
            case JUMP_WARNING -> JUMP_READY.during(phaseTime / JUMP_WARNING_TIME);
            case JUMP -> fallTime > 0 ? JUMP_SLASH.during(swordProgress()) : JUMP_RISE.during(1 + vy / JUMP_SPEED);
        };
    }

    /** Parpadeo naranja antes de un tajo; iluminado fijo antes del dash, para no confundirlos. */
    @Override
    protected Color warningTint() {
        if (phase == Phase.DASH_WARNING) {
            return DASH_WARNING_TINT;
        }
        return (phase == Phase.WINDUP || phase == Phase.JUMP_WARNING) && (int) (phaseTime * 14) % 2 == 0 ? WINDUP_TINT : null;
    }

    @Override
    protected NavGraph.Mobility mobility() {
        return MOBILITY;
    }

    /** El ninja tarda 0,25 s en entrar en combate desde que se da cuenta. */
    @Override
    protected double noticeTime() {
        return 0.25;
    }

    @Override
    protected double climbTime() {
        return CLIMB_TIME;
    }

    @Override
    protected Animation wallRunAnimation() {
        return WALL_RUN;
    }

    /** Escalando también para los golpes: no se le pilla sin guardia (ver {@link #blocksPlayerAttack}). */
    @Override
    protected boolean vulnerableWhileClimbing() {
        return false;
    }

    private static WeaponTrack track(String name) {
        return WeaponTrack.load(FOLDER + "/" + name);
    }

    private static Animation load(String name) {
        return Animation.load(FOLDER + "/" + name);
    }

    private void setPhase(Phase next) {
        phase = next;
        phaseTime = 0;
    }
}
