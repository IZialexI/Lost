package juego.world;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import juego.audio.SoundPlayer;
import juego.sprite.Animation;

/**
 * Enemigo a distancia. Mantiene las distancias con el jugador, apunta y
 * suelta una ráfaga de 3 balas en poco tiempo.
 * <p>
 * Mientras apunta se ve una línea hacia el jugador que lo sigue; justo antes
 * de disparar la línea se fija y se vuelve más gruesa. Ese último instante es
 * la señal para hacer parry, dash o deslizarse por debajo: la ráfaga va en
 * línea ya fijada, así que la primera bala marca el resto.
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

    private enum Phase { REPOSITION, AIM, BURST, COOLDOWN }

    private Phase phase = Phase.REPOSITION;
    private double phaseTime;
    private double aimX;
    private double aimY;
    /** Disparos que quedan por soltar en la ráfaga en curso. */
    private int shotsLeft;
    /** Segundos seguidos sin línea de tiro hasta el jugador. */
    private double unseenTime;

    Gunner(double x, double feetY, SoundPlayer sounds) {
        super(x, feetY, WIDTH, HEIGHT, Size.SMALL, MAX_HEALTH, STAMINA_WEAKNESS, "tirador", sounds);
    }

    @Override
    protected void think(World world, double dt) {
        phaseTime += dt;
        // Apunta al jugador vivo más cercano; si todos caen, se para.
        Player player = world.nearestLivingPlayer(this);
        if (player == null) {
            walkSpeed = 0;
            return;
        }

        switch (phase) {
            case REPOSITION -> {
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

                if (distance < MIN_DISTANCE && phaseTime < MAX_REPOSITION_TIME) {
                    // Se aleja; si ya tiene la pared a la espalda, pasa hacia el
                    // otro lado en vez de quedarse empujando contra ella.
                    walkSpeed = (touchesWall(world, -facing) ? facing : -facing) * SPEED;
                } else if (distance > MAX_DISTANCE && phaseTime < MAX_REPOSITION_TIME) {
                    walkSpeed = facing * SPEED; // Se acerca.
                } else {
                    walkSpeed = 0;
                    if (unseenTime == 0) {
                        setPhase(Phase.AIM); // Solo apunta si lo ve: no gasta la ráfaga contra una pared.
                    }
                }
            }
            case AIM -> {
                if (phaseTime < AIM_TIME - AIM_LOCK_TIME) {
                    aimX = player.centerX();
                    aimY = player.chestY();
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
                        setPhase(Phase.COOLDOWN);
                    }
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
        setPhase(Phase.COOLDOWN);
    }

    @Override
    protected boolean isAttacking() {
        return phase == Phase.AIM || phase == Phase.BURST;
    }

    @Override
    protected BufferedImage currentFrame() {
        return switch (phase) {
            case REPOSITION -> walkSpeed == 0 ? IDLE.loop(age, 5) : WALK.travel(x * facing, WALK_CYCLE);
            case AIM -> AIMING.during(phaseTime / RAISE_GUN_TIME);
            case BURST -> SHOOTING.during(phaseTime / BURST_INTERVAL);
            // El último disparo de la ráfaga ya pasa a descansar: ahí se ve su retroceso.
            case COOLDOWN -> phaseTime < BURST_INTERVAL ? SHOOTING.during(phaseTime / BURST_INTERVAL) : IDLE.loop(age, 5);
        };
    }

    /** Además del cuerpo, la línea que avisa de adónde va a disparar. */
    @Override
    void render(Graphics2D g) {
        super.render(g);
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
    }

    private double muzzleX() {
        return facing > 0 ? x + width + 18 : x - 18;
    }

    private double muzzleY() {
        return y + MUZZLE_HEIGHT;
    }

    private void setPhase(Phase next) {
        phase = next;
        phaseTime = 0;
    }
}
