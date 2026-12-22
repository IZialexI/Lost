package lost.world;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;

import lost.audio.SoundPlayer;
import lost.sprite.Animation;
import lost.sprite.WeaponTrack;

/**
 * Enemigo a distancia. Mantiene las distancias con el jugador, apunta y
 * suelta una ráfaga de 3 balas en poco tiempo.
 * <p>
 * Mientras apunta se ve una línea hacia el jugador que lo sigue; justo antes
 * de disparar la línea se fija y se vuelve más gruesa. Ese último instante es
 * la señal para hacer parry, dash o deslizarse por debajo: la ráfaga va en
 * línea ya fijada, así que la primera bala marca el resto.
 * <p>
 * Alterna la ráfaga de pie (al pecho: se pasa por debajo deslizándose) con la
 * de rodilla en tierra (a ras de suelo: se salta), y al que se le pega le da
 * un culatazo con la pistola, que se puede parar como cualquier arma.
 */
final class Gunner extends Enemy {

    private static final double WIDTH = 40;
    private static final double HEIGHT = 62;
    private static final double MAX_HEALTH = 4;
    /** Frágil: pierde la estamina más rápido que el resto. */
    private static final double STAMINA_WEAKNESS = 1.5;
    private static final double SPEED = 120;
    /** Sube bordes de hasta 175 px a ritmo normal y salta huecos medianos; no escala paredes. */
    private static final NavGraph.Mobility MOBILITY = new NavGraph.Mobility(175, 180, false, WIDTH, HEIGHT);
    private static final double CLIMB_TIME = 0.5;
    /**
     * Sin ver al jugador (un sólido en medio) tanto tiempo, va a buscarlo por
     * la ruta en vez de quedarse esperando en su sitio.
     */
    private static final double LOST_SIGHT_TIME = 0.5;

    /** Distancia que intenta mantener con el jugador. */
    private static final double MIN_DISTANCE = 280;
    private static final double MAX_DISTANCE = 520;
    /** Si lleva este tiempo sin colocarse bien (acorralado), dispara igualmente. */
    private static final double MAX_REPOSITION_TIME = 1.2;

    private static final double AIM_TIME = 0.8;
    /** Último tramo del apuntado en el que la dirección ya no cambia. */
    private static final double AIM_LOCK_TIME = 0.25;
    private static final double COOLDOWN_TIME = 1.4;
    private static final double BULLET_SPEED = 1150;
    /** La ráfaga son 3 disparos; estos son el hueco entre el primero y los siguientes. */
    private static final int BURST_SHOTS = 3;
    private static final double BURST_INTERVAL = 0.18;
    /** Altura de la boca del arma desde la parte de arriba del cuerpo. */
    private static final double MUZZLE_HEIGHT = 22;

    // Ráfaga con la rodilla en tierra.
    /** Altura de la boca del arma desde los pies, agachado. */
    private static final double LOW_MUZZLE_HEIGHT = 25;
    /** Apunta a esta altura desde los pies del jugador: deslizarse o agacharse no la esquiva, saltar sí. */
    private static final double LOW_AIM_HEIGHT = 20;
    /** Solo se agacha si el jugador está más o menos a su altura: si no, la bala baja daría en el suelo. */
    private static final double LOW_SHOT_MAX_RISE = 40;

    // Culatazo.
    /** Distancia entre los cuerpos a la que da un culatazo en vez de apuntar. */
    private static final double BUTT_DISTANCE = 30;
    private static final double BUTT_HEIGHT_TOLERANCE = 50;
    private static final double BUTT_WINDUP_TIME = 0.45;
    private static final double BUTT_TIME = 0.12;
    private static final double BUTT_REACH = 45;
    /** La mitad que una bala: es para quitarse al jugador de encima, y lo empuja. */
    private static final double BUTT_DAMAGE = 1.5;
    private static final double BUTT_PUSH = 2;
    /** Entre culatazos: mientras tanto se aleja o dispara, y el que lo acorrala tiene su ocasión. */
    private static final double BUTT_WAIT = 3;

    private static final Animation AIMING_LOW = Animation.load("tirador/apuntar_agachado");
    private static final Animation SHOOTING_LOW = Animation.load("tirador/disparar_agachado");
    private static final Animation BUTT_READY = Animation.load("tirador/aviso_culatazo");
    private static final Animation BUTT_STRIKE = Animation.load("tirador/culatazo");
    private static final WeaponTrack BUTT_TRACK = WeaponTrack.load("tirador/culatazo");

    private static final Animation IDLE = Animation.load("tirador/quieto");
    private static final Animation WALK = Animation.load("tirador/andar");
    private static final Animation AIMING = Animation.load("tirador/apuntar");
    private static final Animation SHOOTING = Animation.load("tirador/disparar");
    /** Píxeles que recorre en una vuelta completa de la animación de andar. */
    private static final double WALK_CYCLE = 44;
    /** Segundos que tarda en levantar el arma al empezar a apuntar. */
    private static final double RAISE_GUN_TIME = 0.2;

    private static final Color AIM = new Color(255, 60, 60, 110);
    private static final Color AIM_LOCKED = new Color(255, 60, 60, 220);

    private enum Phase { REPOSITION, AIM, BURST, COOLDOWN, BUTT_WINDUP, BUTT }

    private Phase phase = Phase.REPOSITION;
    private double phaseTime;
    private double aimX;
    private double aimY;
    /** Disparos que quedan por soltar en la ráfaga en curso. */
    private int shotsLeft;
    /** Segundos seguidos sin línea de tiro hasta el jugador. */
    private double unseenTime;
    /** La ráfaga en curso es con la rodilla en tierra. */
    private boolean lowShot;
    /** La próxima ráfaga, si se puede, será agachado: se alternan. */
    private boolean lowNext;
    private double buttWait;
    /** Acaba de soltar una ráfaga entera: al descansar se ve el retroceso del último disparo. */
    private boolean justShot;
    /** El culatazo ya ha dado o se lo han parado. */
    private boolean buttResolved;

    Gunner(double x, double feetY, SoundPlayer sounds) {
        super(x, feetY, WIDTH, HEIGHT, Size.SMALL, MAX_HEALTH, STAMINA_WEAKNESS, "tirador", sounds);
    }

    @Override
    protected void think(World world, double dt) {
        phaseTime += dt;
        buttWait -= dt;
        // Apunta al jugador vivo más cercano; si todos caen, se para.
        Player player = world.nearestLivingPlayer(this);
        if (player == null) {
            walkSpeed = 0;
            return;
        }

        switch (phase) {
            case REPOSITION -> {
                lowShot = false;
                unseenTime = canShoot(world, player) ? 0 : unseenTime + dt;
                if (unseenTime >= LOST_SIGHT_TIME) {
                    // Sin línea de tiro: lo busca por el nivel; si ya no puede acercarse más, espera.
                    if (!followRoute(world, player, SPEED, dt)) {
                        walkSpeed = 0;
                        facing = player.centerX() >= centerX() ? 1 : -1;
                    }
                    phaseTime = 0;
                    return;
                }
                double dx = player.centerX() - centerX();
                facing = dx >= 0 ? 1 : -1;
                double distance = Math.abs(dx);

                if (buttWait <= 0 && distance - (width + player.width) / 2 <= BUTT_DISTANCE
                        && Math.abs(player.y + player.height - y - height) < BUTT_HEIGHT_TOLERANCE) {
                    walkSpeed = 0;
                    buttWait = BUTT_WAIT;
                    setPhase(Phase.BUTT_WINDUP);
                } else if (distance < MIN_DISTANCE && phaseTime < MAX_REPOSITION_TIME) {
                    // Se aleja; si ya tiene la pared a la espalda, pasa hacia el
                    // otro lado en vez de quedarse empujando contra ella.
                    walkSpeed = (touchesWall(world, -facing) ? facing : -facing) * SPEED;
                } else if (distance > MAX_DISTANCE && phaseTime < MAX_REPOSITION_TIME) {
                    walkSpeed = facing * SPEED; // Se acerca.
                } else {
                    walkSpeed = 0;
                    if (unseenTime == 0) {
                        lowShot = lowNext && Math.abs(player.y + player.height - y - height) < LOW_SHOT_MAX_RISE;
                        lowNext = !lowNext;
                        setPhase(Phase.AIM); // Solo apunta si lo ve: no gasta la ráfaga contra una pared.
                    }
                }
            }
            case AIM -> {
                if (phaseTime < AIM_TIME - AIM_LOCK_TIME) {
                    aimX = player.centerX();
                    aimY = lowShot ? player.y + player.height - LOW_AIM_HEIGHT : player.chestY();
                    facing = aimX >= centerX() ? 1 : -1;
                }
                if (phaseTime >= AIM_TIME) {
                    shotsLeft = BURST_SHOTS - 1;
                    setPhase(Phase.BURST);
                    fire(world);
                }
            }
            case BURST -> {
                // La dirección se queda fija: la ráfaga entera va hacia el mismo punto.
                if (phaseTime >= BURST_INTERVAL && shotsLeft > 0) {
                    fire(world);
                    shotsLeft--;
                    phaseTime = 0;
                    if (shotsLeft == 0) {
                        justShot = true;
                        setPhase(Phase.COOLDOWN);
                    }
                }
            }
            case BUTT_WINDUP -> {
                if (phaseTime >= BUTT_WINDUP_TIME) {
                    buttResolved = false;
                    justShot = false;
                    setPhase(Phase.BUTT);
                }
            }
            case BUTT -> {
                if (phaseTime >= BUTT_TIME) {
                    setPhase(Phase.COOLDOWN);
                }
            }
            case COOLDOWN -> {
                if (phaseTime >= COOLDOWN_TIME) {
                    setPhase(Phase.REPOSITION);
                }
            }
        }
    }

    @Override
    protected void cancelAttack() {
        lowShot = false;
        justShot = false;
        setPhase(Phase.COOLDOWN);
    }

    @Override
    protected boolean isAttacking() {
        return phase != Phase.REPOSITION && phase != Phase.COOLDOWN;
    }

    /** El culatazo: lo único suyo que golpea de cerca. */
    @Override
    Rectangle2D.Double attackHitbox() {
        if (phase != Phase.BUTT || buttResolved) {
            return null;
        }
        return new Rectangle2D.Double(facing > 0 ? x + width : x - BUTT_REACH, y + 8, BUTT_REACH, height - 24);
    }

    @Override
    Line2D.Double weapon() {
        if (phase != Phase.BUTT || buttResolved) {
            return null;
        }
        // La pistola es corta y pega muy de cerca: cuenta también el brazo, desde el cuerpo. Si no, al
        // jugador pegado a él le pasaría por encima de la zona de la katana y no se podría parar.
        Line2D.Double gun = BUTT_TRACK.at(phaseTime / BUTT_TIME, centerX(), y + height, facing);
        return new Line2D.Double(facing > 0 ? x + width : x, gun.y1, gun.x2, gun.y2);
    }

    @Override
    double weaponRadius() {
        return BUTT_TRACK.radius(phaseTime / BUTT_TIME);
    }

    @Override
    double attackDamage() {
        return BUTT_DAMAGE;
    }

    @Override
    double attackPush() {
        return BUTT_PUSH;
    }

    @Override
    void attackResolved() {
        buttResolved = true;
    }

    /** El aviso del culatazo parpadea en naranja, como los demás golpes; el disparo avisa con su línea. */
    @Override
    protected Color warningTint() {
        return phase == Phase.BUTT_WINDUP && (int) (phaseTime * 12) % 2 == 0 ? WINDUP_TINT : null;
    }

    @Override
    protected BufferedImage currentFrame() {
        return switch (phase) {
            case REPOSITION -> walkSpeed == 0 ? IDLE.loop(age, 5) : WALK.travel(x * facing, WALK_CYCLE);
            case AIM -> (lowShot ? AIMING_LOW : AIMING).during(phaseTime / RAISE_GUN_TIME);
            case BURST -> (lowShot ? SHOOTING_LOW : SHOOTING).during(phaseTime / BURST_INTERVAL);
            // El último disparo de la ráfaga ya pasa a descansar: ahí se ve su retroceso.
            case COOLDOWN -> justShot && phaseTime < BURST_INTERVAL
                    ? (lowShot ? SHOOTING_LOW : SHOOTING).during(phaseTime / BURST_INTERVAL) : IDLE.loop(age, 5);
            case BUTT_WINDUP -> BUTT_READY.during(phaseTime / BUTT_WINDUP_TIME);
            case BUTT -> BUTT_STRIKE.during(phaseTime / BUTT_TIME);
        };
    }

    /** Además de las barras, la línea que avisa de adónde va a disparar: es un aviso y se tiene que ver a oscuras. */
    @Override
    void renderOverlay(Graphics2D g) {
        super.renderOverlay(g);
        if (phase == Phase.AIM || phase == Phase.BURST) {
            boolean locked = phase == Phase.BURST || phaseTime >= AIM_TIME - AIM_LOCK_TIME;
            g.setColor(locked ? AIM_LOCKED : AIM);
            g.setStroke(new BasicStroke(locked ? 3 : 1));
            g.drawLine((int) muzzleX(), (int) muzzleY(), (int) aimX, (int) aimY);
        }
    }

    /** ¿Hay línea de tiro limpia desde la boca del arma hasta el pecho del jugador? */
    private boolean canShoot(World world, Player player) {
        return world.lineOfSight(centerX(), muzzleY(), player.centerX(), player.chestY());
    }

    @Override
    protected NavGraph.Mobility mobility() {
        return MOBILITY;
    }

    /** El ligero tarda 0,5 s en entrar en combate desde que se da cuenta. */
    @Override
    protected double noticeTime() {
        return 0.5;
    }

    @Override
    protected double climbTime() {
        return CLIMB_TIME;
    }

    private void fire(World world) {
        double dx = aimX - muzzleX();
        double dy = aimY - muzzleY();
        double length = Math.hypot(dx, dy);
        if (length == 0) {
            return;
        }
        world.addBullet(new Bullet(muzzleX(), muzzleY(), dx / length * BULLET_SPEED, dy / length * BULLET_SPEED, this));
        world.effects().casing(muzzleX() - facing * 16, muzzleY() - 2, -facing);
    }

    private double muzzleX() {
        return facing > 0 ? x + width + 18 : x - 18;
    }

    private double muzzleY() {
        return lowShot ? y + height - LOW_MUZZLE_HEIGHT : y + MUZZLE_HEIGHT;
    }

    private void setPhase(Phase next) {
        phase = next;
        phaseTime = 0;
    }
}
