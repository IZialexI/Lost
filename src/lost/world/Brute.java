package lost.world;

import java.awt.Color;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;

import lost.audio.SoundPlayer;
import lost.sprite.Animation;
import lost.sprite.Sprite;
import lost.sprite.WeaponTrack;

/**
 * Enemigo cuerpo a cuerpo con una porra. Va a por el jugador y, cuando lo
 * tiene cerca, levanta la porra y golpea: si el jugador sigue cerca, encadena
 * un segundo porrazo, más fuerte, que lo manda lejos; luego se queda expuesto
 * un rato.
 * <p>
 * Ese momento de levantar la porra es el <em>aviso</em>: el jugador tiene
 * tiempo de verlo venir y elegir entre parry, dash o apartarse. El parry
 * corta el combo entero.
 * <p>
 * Alterna tres ataques, cada uno con su aviso ({@link Attack}): el combo de
 * porrazos, la estocada eléctrica (más larga, a la altura del pecho: se
 * esquiva agachándose) y el barrido (a ras de suelo: se esquiva saltando).
 */
final class Brute extends Enemy {

    private static final double WIDTH = 56;
    private static final double HEIGHT = 80;
    /** Mucha vida (antes 12): cuesta tumbarlo aunque se le rompa la guardia. */
    private static final double MAX_HEALTH = 16;
    /**
     * Grande pero con poca estamina (antes 0,65): se le rompe la guardia antes
     * que al ninja, y roto es cuando de verdad se le quita la vida.
     */
    private static final double STAMINA_WEAKNESS = 0.9;
    private static final double SPEED = 120;
    /** Se da la vuelta despacio (no lentísimo): pasarle por detrás es una ventaja. */
    private static final double TURN_TIME = 0.3;
    /**
     * Sube bordes de hasta 175 px (salta y se agarra con los brazos por encima
     * de la cabeza), algo despacio; salta huecos cortos y no escala paredes.
     */
    private static final NavGraph.Mobility MOBILITY = new NavGraph.Mobility(175, 120, false, WIDTH, HEIGHT);
    private static final double CLIMB_TIME = 0.75;

    /** Distancia (entre los bordes de los cuerpos) a la que empieza a atacar. */
    private static final double ATTACK_DISTANCE = 60;
    /** No ataca si el jugador está mucho más arriba o abajo, por ejemplo en una plataforma. */
    private static final double ATTACK_HEIGHT_TOLERANCE = 90;

    private static final double WINDUP_TIME = 0.55;
    /**
     * El aviso del segundo porrazo es más largo: es lento pero fuerte. Con el
     * golpe anterior pasa de los 0,8 s de invulnerabilidad del jugador, así
     * que haber recibido el primero no protege del segundo.
     */
    private static final double COMBO_WINDUP_TIME = 0.7;
    private static final double SWING_TIME = 0.12;
    /** Poco agresivo: tras cada combo se queda un buen rato expuesto (antes 0,55). */
    private static final double RECOVER_TIME = 0.8;
    /** Porrazos del combo: tras el último viene la recuperación larga. */
    private static final int COMBO_HITS = 2;
    /** La porra eléctrica es corta (15 px de arte, antes 24): el alcance del golpe baja con ella. */
    private static final double CLUB_REACH = 64;
    /** Mucho daño (antes 2 y 3): medio jugador por porrazo. */
    private static final double DAMAGE = 3;
    private static final double LAST_HIT_DAMAGE = 3;
    /** El último porrazo empuja al jugador tantas veces el empujón normal. */
    private static final double LAST_HIT_PUSH = 2.5;

    private static final Animation IDLE = Animation.load("bruto/quieto");
    private static final Animation WALK = Animation.load("bruto/andar");
    private static final Animation RAISE_CLUB = Animation.load("bruto/aviso");
    private static final Animation CLUB_SWING = Animation.load("bruto/porrazo");
    private static final Animation RECOVERING = Animation.load("bruto/recuperar");
    /** Dónde va la porra en cada fotograma del porrazo: la katana puede pararla. */
    private static final WeaponTrack CLUB_TRACK = WeaponTrack.load("bruto/porrazo");
    /** Píxeles que recorre en una vuelta completa de la animación de andar. */
    private static final double WALK_CYCLE = 72;

    private enum Phase { CHASE, WINDUP, SWING, RECOVER }

    /**
     * Un ataque: cuándo lo empieza, lo que avisa y lo que dura, su zona de
     * golpe (alcance hacia delante y franja del cuerpo, desde arriba) y su
     * dibujo con el recorrido de la porra.
     */
    private enum Attack {
        CLUB(ATTACK_DISTANCE, WINDUP_TIME, SWING_TIME, CLUB_REACH, 10, HEIGHT - 10, RAISE_CLUB, CLUB_SWING, CLUB_TRACK),
        THRUST(70, 0.6, 0.15, 80, 18, 45, Animation.load("bruto/aviso_estocada"),
                Animation.load("bruto/estocada"), WeaponTrack.load("bruto/estocada")),
        SWEEP(ATTACK_DISTANCE, 0.6, 0.15, CLUB_REACH, 50, HEIGHT, Animation.load("bruto/aviso_barrido"),
                Animation.load("bruto/barrido"), WeaponTrack.load("bruto/barrido"));

        final double distance;
        final double windup;
        final double swing;
        final double reach;
        final double top;
        final double bottom;
        final Animation warning;
        final Animation strike;
        final WeaponTrack track;

        Attack(double distance, double windup, double swing, double reach, double top, double bottom,
                Animation warning, Animation strike, WeaponTrack track) {
            this.distance = distance;
            this.windup = windup;
            this.swing = swing;
            this.reach = reach;
            this.top = top;
            this.bottom = bottom;
            this.warning = warning;
            this.strike = strike;
            this.track = track;
        }
    }

    /** Aviso de la estocada eléctrica: la porra chispea en azul en vez de en naranja. */
    private static final Color ELECTRIC_TINT = new Color(120, 190, 255, 200);

    /**
     * Luz de la punta de la porra (radio en px y fuerza): tenue en la mano, crece en el aviso y es un
     * fogonazo en el golpe. Ámbar como su dibujo; azul en la estocada, como su aviso.
     */
    private static final double CLUB_LIGHT_RADIUS = 90;
    private static final double CLUB_LIGHT_STRIKE_RADIUS = 190;
    private static final double CLUB_LIGHT = 0.45;
    private static final int CLUB_LIGHT_RGB = 0xFFD650;
    private static final int CLUB_LIGHT_THRUST_RGB = 0x78BEFF;

    private Phase phase = Phase.CHASE;
    private double phaseTime;
    /** El ataque en curso (o el que toca): van rotando. */
    private Attack attack = Attack.CLUB;
    /** Cada porrazo solo puede dar una vez, aunque la zona de golpe dure varios pasos. */
    private boolean swingResolved;
    /** Porrazos ya dados en el combo en curso. */
    private int comboHits;
    /**
     * Algún porrazo del combo ha dado al jugador: entonces no sigue. Antes los
     * dos podían dar (5 de 6 de vida, y en coop mataba de una vez); ahora cada
     * combo quita como mucho un porrazo, y el segundo castiga al que esquiva o
     * se aparta el primero y vuelve a meterse.
     */
    private boolean comboLanded;

    Brute(double x, double feetY, SoundPlayer sounds) {
        super(x, feetY, WIDTH, HEIGHT, Size.LARGE, MAX_HEALTH, STAMINA_WEAKNESS, "bruto", sounds);
    }

    /** No cabe por la rejilla de un conducto. */
    @Override
    boolean fitsInDuct() {
        return false;
    }

    @Override
    protected void think(World world, double dt) {
        phaseTime += dt;
        // Va a por el jugador vivo más cercano; si todos caen, se para.
        Player player = world.nearestLivingPlayer(this);
        if (player == null) {
            walkSpeed = 0;
            return;
        }

        switch (phase) {
            case CHASE -> {
                if (followRoute(world, player, SPEED, dt)) {
                    return; // Está en otra cara del nivel: va por la ruta hacia el jugador.
                }
                double dx = player.centerX() - centerX();
                int side = dx >= 0 ? 1 : -1;
                turnToward(side, dt);
                double gap = Math.abs(dx) - (width + player.width) / 2;
                boolean sameHeight = Math.abs(player.centerY() - centerY()) < ATTACK_HEIGHT_TOLERANCE;

                if (facing != side) {
                    walkSpeed = 0; // Dándose la vuelta: ni anda ni ataca hacia atrás.
                } else if (gap <= attack.distance && sameHeight) {
                    walkSpeed = 0;
                    comboHits = 0;
                    comboLanded = false;
                    setPhase(Phase.WINDUP);
                } else {
                    walkSpeed = facing * SPEED;
                }
            }
            case WINDUP -> {
                if (phaseTime >= windupTime()) {
                    swingResolved = false;
                    setPhase(Phase.SWING);
                }
            }
            case SWING -> {
                if (phaseTime >= attack.swing) {
                    comboHits++;
                    // Si aún tiene al jugador al lado, sigue el combo; si no, a recuperarse.
                    double dx = player.centerX() - centerX();
                    double gap = Math.abs(dx) - (width + player.width) / 2;
                    boolean sameHeight = Math.abs(player.centerY() - centerY()) < ATTACK_HEIGHT_TOLERANCE;
                    boolean keepGoing = attack == Attack.CLUB && comboHits < COMBO_HITS && !comboLanded && gap <= ATTACK_DISTANCE && sameHeight;
                    if (keepGoing) {
                        setPhase(Phase.WINDUP);
                    } else {
                        finishAttack();
                    }
                }
            }
            case RECOVER -> {
                if (phaseTime >= RECOVER_TIME) {
                    setPhase(Phase.CHASE);
                }
            }
        }
    }

    @Override
    protected void cancelAttack() {
        // Un parry (o un aturdimiento) corta el combo entero.
        if (isAttacking()) {
            finishAttack();
        } else {
            setPhase(Phase.RECOVER);
        }
    }

    /** Acabado (o cortado) un ataque, se queda expuesto y el próximo será el siguiente de la rueda. */
    private void finishAttack() {
        comboHits = 0;
        attack = Attack.values()[(attack.ordinal() + 1) % Attack.values().length];
        setPhase(Phase.RECOVER);
    }

    @Override
    protected boolean isAttacking() {
        return phase == Phase.WINDUP || phase == Phase.SWING;
    }

    @Override
    Rectangle2D.Double attackHitbox() {
        if (phase != Phase.SWING || swingResolved) {
            return null;
        }
        double left = facing > 0 ? x + width : x - attack.reach;
        return new Rectangle2D.Double(left, y + attack.top, attack.reach, attack.bottom - attack.top);
    }

    @Override
    Line2D.Double weapon() {
        return phase == Phase.SWING && !swingResolved ? attack.track.at(swingProgress(), centerX(), y + height, facing) : null;
    }

    @Override
    double weaponRadius() {
        return attack.track.radius(swingProgress());
    }

    private double swingProgress() {
        return phaseTime / attack.swing;
    }

    @Override
    double attackDamage() {
        return isLastHit() ? LAST_HIT_DAMAGE : DAMAGE;
    }

    @Override
    double attackPush() {
        return isLastHit() ? LAST_HIT_PUSH : 1;
    }

    /** ¿El porrazo en curso es el que cierra el combo? */
    private boolean isLastHit() {
        return attack == Attack.CLUB && comboHits == COMBO_HITS - 1;
    }

    @Override
    void attackResolved() {
        swingResolved = true;
    }

    @Override
    void attackLanded() {
        swingResolved = true;
        comboLanded = true;
    }

    @Override
    protected NavGraph.Mobility mobility() {
        return MOBILITY;
    }

    /** El pesado tarda 1,0 s en entrar en combate desde que se da cuenta. */
    @Override
    protected double noticeTime() {
        return 1.0;
    }

    @Override
    protected double climbTime() {
        return CLIMB_TIME;
    }

    @Override
    protected double turnTime() {
        return TURN_TIME;
    }

    /** El segundo porrazo se prepara con más calma que el primero. */
    private double windupTime() {
        return comboHits == 0 ? attack.windup : COMBO_WINDUP_TIME;
    }

    @Override
    protected BufferedImage currentFrame() {
        return switch (phase) {
            case CHASE -> walkSpeed == 0 ? IDLE.loop(age, 5) : WALK.travel(x * facing, WALK_CYCLE);
            case WINDUP -> attack.warning.during(phaseTime / windupTime());
            case SWING -> attack.strike.during(swingProgress());
            case RECOVER -> RECOVERING.during(phaseTime / RECOVER_TIME);
        };
    }

    @Override
    void collectLights(World world, Lighting lighting) {
        super.collectLights(world, lighting);
        Point2D.Double tip = isAlive() ? Sprite.electricTip(visibleFrame()) : null;
        if (tip == null) {
            return;
        }
        // Aturdido o lanzado, el ataque ya está cortado (cancelAttack): la fase no es de golpe.
        double charge = phase == Phase.SWING ? 1 : phase == Phase.WINDUP ? 0.6 * Math.min(1, phaseTime / windupTime()) : 0;
        // Los arcos chisporrotean: la luz tiembla un poco, sin llegar a apagarse.
        double crackle = 0.88 + 0.12 * Math.sin(age * 37) * Math.sin(age * 23);
        lighting.addLight(centerX() + drawFacing() * tip.x, y + height + tip.y,
                CLUB_LIGHT_RADIUS + (CLUB_LIGHT_STRIKE_RADIUS - CLUB_LIGHT_RADIUS) * charge,
                charge > 0 && attack == Attack.THRUST ? CLUB_LIGHT_THRUST_RGB : CLUB_LIGHT_RGB,
                (CLUB_LIGHT + (1 - CLUB_LIGHT) * charge) * crackle);
    }

    /** Durante el aviso parpadea para que se vea venir. */
    @Override
    protected Color warningTint() {
        return phase == Phase.WINDUP && (int) (phaseTime * 12) % 2 == 0
                ? attack == Attack.THRUST ? ELECTRIC_TINT : WINDUP_TINT : null;
    }

    private void setPhase(Phase next) {
        phase = next;
        phaseTime = 0;
    }
}
