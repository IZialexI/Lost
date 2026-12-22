package lost.world;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import lost.audio.Sound;
import lost.audio.SoundPlayer;
import lost.sprite.Animation;
import lost.sprite.Sprite;

/**
 * El dron: vigila desde arriba y dispara sin parar a quien ve.
 * <p>
 * <b>Vuela</b>, a 200-230 px por encima del suelo que tiene debajo, y no atraviesa sólidos. Sin activar hace su ronda
 * con un foco de visión hacia abajo (lo tapan los sólidos, como a los demás conos). En combate sigue a Eclipse a unos
 * {@link #KEEP_DISTANCE} px en horizontal y dispara una bala cada {@link #FIRE_INTERVAL} s, con un destello del cañón
 * de {@link #AIM_TIME} s de aviso: el disparo va hacia donde estaba ella al empezar el destello, así que se esquiva.
 * <p>
 * <b>Cae de un solo golpe</b> (sin vida ni estamina): sale lanzado hacia donde iba el golpe, dando vueltas, y explota al
 * tocar suelo, pared o a un enemigo ({@link World#explode}). Lo mismo si le da una bala devuelta por un parry.
 * <p>
 * Extiende {@link Enemy} para entrar en todo lo que ya sabe hacer con los enemigos (rondas, avisos, escondites,
 * ganchos, limpiar un tramo...) y sobrescribe lo que no le sirve: moverse (vuela), recibir golpes (cae) y su vista.
 * {@code Enemy} no sabe que existe: solo ofrece los ganchos generales ({@link #isFlying}, {@link #strikeAway}...).
 */
final class Drone extends Enemy {

    private static final double WIDTH = 48;
    private static final double HEIGHT = 28;
    /** Vida simbólica: cae de un golpe, sin barras. Solo existe para que {@code isAlive()} sea cierto mientras vuela. */
    private static final double MAX_HEALTH = 1;
    private static final double MIN_HOVER = 200;
    private static final double MAX_HOVER = 230;
    /**
     * Si algo lo frena en seco, busca un desvío en vertical (de {@link #DETOUR_STEP} en {@link #DETOUR_STEP} px, arriba o
     * abajo, el más corto que deje pasar) para rodearlo, lo mantiene {@link #DETOUR_HOLD} s y luego vuelve a su altura.
     */
    private static final double DETOUR_STEP = 120;
    private static final double MAX_DETOUR = 840;
    private static final double BLOCKED_TIME = 0.5;
    private static final double DETOUR_HOLD = 2;
    private static final double DETOUR_RETURN_SPEED = 100;
    /** Cuánto mira por delante al buscar un desvío libre. */
    private static final double DETOUR_LOOKAHEAD = 90;

    private static final double PATROL_SPEED = 110;
    private static final double CHASE_SPEED = 170;
    private static final double SEARCH_SPEED = 130;
    /** Lo rápido que acelera hacia los lados y en vertical. */
    private static final double ACCELERATION = 600;
    private static final double MAX_CLIMB_SPEED = 180;
    private static final double VERTICAL_GAIN = 3;

    /** El foco: hacia abajo, con un barrido suave a un lado y a otro. */
    private static final double VISION_RANGE = 380;
    private static final double VISION_HALF_ANGLE = Math.toRadians(35);
    private static final double SWEEP_ANGLE = Math.toRadians(20);
    private static final double SWEEP_SPEED = 1.4;
    private static final Color VISION_LIGHT = new Color(170, 240, 255, 38);
    private static final Color VISION_NOTICING = new Color(255, 90, 60, 70);

    private static final double NOTICE_TIME = 0.4;
    /** Distancia horizontal que intenta mantener con Eclipse, y el margen en el que se queda quieto. */
    private static final double KEEP_DISTANCE = 220;
    private static final double KEEP_MARGIN = 40;
    private static final double MAX_FIRE_RANGE = 800;
    /** Sin línea de tiro tanto tiempo (una plataforma entre los dos), baja y se acerca para encontrarla, y se queda así un rato. */
    private static final double LOST_SIGHT_TIME = 0.5;
    private static final double HUNT_TIME = 2.5;
    /** Al buscarla, se pone a esta altura sobre el pecho de ella. */
    private static final double HUNT_HEIGHT = 30;
    private static final double HUNT_MIN_GAP = 60;
    /** A menos de esto de la altura de búsqueda ya puede avanzar; si lleva este tiempo sin poder bajar, se aparta. */
    private static final double HUNT_LEVEL = 40;
    private static final double STALL_TIME = 0.4;

    private static final double AIM_TIME = 0.25;
    private static final double FIRE_INTERVAL = 0.7;
    private static final double BULLET_SPEED = 1000;
    /** Daño de una bala a un jugador: 1 de vida, frente a los 3 de las del guardia ligero. */
    private static final double BULLET_DAMAGE = 1;
    private static final double RECOIL_TIME = 0.12;

    // La caída: lanzado a esta velocidad en la dirección del golpe (con gravedad); hacia abajo, más rápido.
    private static final double FALL_SPEED = 900;
    private static final double PLUMMET_SPEED = 1300;
    private static final double FALL_GRAVITY = 2200;
    private static final double SPIN_SPEED = 13;
    private static final double SPARK_INTERVAL = 0.04;
    /** Por si algo lo mantiene en el aire sin tocar nada: explota igualmente. */
    private static final double MAX_FALL_TIME = 4;
    static final double BLAST_RADIUS = 140;

    private static final Animation FLYING = Animation.load("dron/volando");
    private static final Animation COMBAT = Animation.load("dron/combate");
    private static final Animation SHOOTING = Animation.load("dron/disparo");
    private static final Animation FALLING = Animation.load("dron/cayendo");

    private static final double BOB_SPEED = 2.4;
    private static final double BOB_AMPLITUDE = 3;
    private static final double BODY_LIGHT_RADIUS = 90;
    private static final double BODY_LIGHT = 0.7;
    private static final Color FLASH_CORE = new Color(255, 235, 220);
    private static final Color FLASH_EDGE = new Color(255, 70, 50);

    /** Las fases de la búsqueda tras perder el rastro: ir al sitio, mirar alrededor y volver a su ronda. */
    private enum Probe { GOING, LOOKING, RETURNING }

    private double hover;
    private boolean hoverSet;
    /** Cada dron se balancea a destiempo. */
    private final double bobPhase = Math.random() * Math.PI * 2;
    /** A qué altura (centro) quiere estar en este paso. */
    private double goalY;
    /** Segundos que faltan para el próximo disparo: el destello empieza al llegar a {@link #AIM_TIME}. */
    private double untilFire = FIRE_INTERVAL;
    /** Lo que lleva de destello (0 a {@link #AIM_TIME}); solo vale mientras {@code aiming}. */
    private double aimTimer;
    private boolean aiming;
    private double aimX;
    private double aimY;
    private double unseenFor;
    private double huntLeft;
    private double stalledFor;
    private double recoil;
    /** Segundos seguidos que lleva intentando avanzar sin conseguirlo, y cuánto se desvía en vertical (negativo, arriba) para rodear lo que lo frena. */
    private double blockedFor;
    private double detour;
    private double detourHold;

    // Buscando y esperando fuera de un escondite.
    private Probe probe = Probe.GOING;
    private double lookX;
    private double lookY;
    private double probeTimer;
    private double travelTimer;
    private double homeX;
    private double homeY;
    private boolean homeSet;
    private double restX = Double.NaN;
    private double restY;
    private boolean backToRest;
    private double hideoutX;
    private double hideoutFeetY;

    // Caída.
    private boolean falling;
    private double fallTime;
    private double sparkTimer;
    private double spin;

    /** @param centerY altura del centro del dron (en el nivel, la {@code y} de {@code enemigo dron <x> <y>}). */
    Drone(double centerX, double centerY, SoundPlayer sounds) {
        super(centerX, centerY + HEIGHT / 2, WIDTH, HEIGHT, Size.SMALL, MAX_HEALTH, 1, null, sounds);
    }

    // ---- Lo que lo distingue de los de a pie ----

    @Override
    boolean isFlying() {
        return true;
    }

    @Override
    double autoPatrolRange() {
        return 300;
    }

    @Override
    boolean canBeTakenDown() {
        return false;
    }

    @Override
    boolean blocksPlayer() {
        return false;
    }

    /** Sale despedido y explota: mientras tanto cuenta como lanzado (no se le agarra, ni se le remata, ni estorba). */
    @Override
    boolean isThrown() {
        return falling && isAlive();
    }

    @Override
    protected double patrolSpeed() {
        return PATROL_SPEED;
    }

    @Override
    protected double noticeTime() {
        return NOTICE_TIME;
    }

    /** No sube bordes ni salta huecos: vuela. Hace falta para ser un {@code Enemy}, pero nadie lo usa. */
    @Override
    protected NavGraph.Mobility mobility() {
        return new NavGraph.Mobility(0, 0, false, WIDTH, HEIGHT);
    }

    @Override
    protected double climbTime() {
        return 0;
    }

    /** Sordo: lo que atrae al resto (pasos, explosiones) a él no le dice nada; solo ve. */
    @Override
    void hear(double x, double feetY, NoiseKind kind) {
    }

    // ---- Vista: un foco hacia abajo que barre ----

    @Override
    protected double visionAxis() {
        double sweep = isAlert() ? 0 : SWEEP_ANGLE * Math.sin(age * SWEEP_SPEED);
        return Math.PI / 2 + sweep;
    }

    @Override
    protected double visionRange() {
        return VISION_RANGE;
    }

    @Override
    protected double visionHalfAngle() {
        return VISION_HALF_ANGLE;
    }

    /** El foco sale de la lente del vientre. */
    @Override
    protected double eyeY() {
        return y + height - 4;
    }

    @Override
    protected Color visionColor(boolean noticing) {
        return noticing ? VISION_NOTICING : VISION_LIGHT;
    }

    // ---- Cada paso ----

    @Override
    void update(World world, double dt) {
        age += dt;
        hitReaction.update(dt);
        tickAwareness(dt);
        recoil -= dt;
        if (falling) {
            fall(world, dt);
            return;
        }
        goalY = hoverGoal(world, centerX(), centerY());
        if (isAlert()) {
            homeSet = false; // De vuelta al combate: la próxima búsqueda apuntará de nuevo adónde volver.
            fight(world, dt);
        } else if (isNoticing()) {
            walkSpeed = 0;
            noticing(world, dt);
        } else if (isSearching()) {
            search(world, dt);
        } else {
            patrol(dt);
        }
        fly(world, dt);
    }

    /**
     * Sigue la altitud que quiere y la velocidad horizontal de {@link #walkSpeed}. Si algo lo frena, lo rodea por
     * arriba o por abajo (si hay hueco): nunca se queda empujando contra ella.
     */
    private void fly(World world, double dt) {
        double beforeX = x;
        double verticalWish = Math.clamp((goalY + detour - centerY()) * VERTICAL_GAIN, -MAX_CLIMB_SPEED, MAX_CLIMB_SPEED);
        vx = approach(vx, walkSpeed, ACCELERATION * dt);
        vy = approach(vy, verticalWish, ACCELERATION * dt);
        move(world, dt);
        detourHold -= dt;
        if (detourHold <= 0) {
            detour = approach(detour, 0, DETOUR_RETURN_SPEED * dt);
        }
        if (Math.abs(walkSpeed) > 1 && Math.abs(x - beforeX) < Math.abs(walkSpeed) * dt * 0.2) {
            blockedFor += dt;
            if (blockedFor >= BLOCKED_TIME) {
                blockedFor = 0;
                if (isAlert() || isSearching()) {
                    detour = findDetour(world, walkSpeed > 0 ? 1 : -1);
                    detourHold = DETOUR_HOLD;
                } else {
                    facing = -facing; // De ronda, si algo le cierra el paso, da la vuelta.
                }
            }
        } else {
            blockedFor = 0;
        }
    }

    /**
     * Cuánto subir (negativo) o bajar para pasar lo que lo frena hacia ese lado: el desvío más corto, arriba o abajo,
     * con el que el cuerpo cabe por todo el camino de {@link #DETOUR_LOOKAHEAD} px. Si no hay ninguno, no se mueve de su altura.
     */
    private double findDetour(World world, int side) {
        double from = side > 0 ? x : x - DETOUR_LOOKAHEAD;
        for (double offset = DETOUR_STEP; offset <= MAX_DETOUR; offset += DETOUR_STEP) {
            for (int sign : new int[] { -1, 1 }) {
                double top = y + sign * offset;
                if (!world.collidesWithSolid(new java.awt.geom.Rectangle2D.Double(from, top, width + DETOUR_LOOKAHEAD, height))
                        && !world.collidesWithSolid(new java.awt.geom.Rectangle2D.Double(x, Math.min(y, top), width, Math.abs(sign * offset) + height))) {
                    return centerY() + sign * offset - goalY; // Respecto a la altura que quiere, que es a la que se suma.
                }
            }
        }
        return detour;
    }

    /** La altura que tiene que tener el centro para estar a su altura de vuelo sobre el suelo que hay bajo {@code x}. */
    private double hoverGoal(World world, double x, double fromY) {
        if (!hoverSet) {
            hoverSet = true;
            hover = Math.clamp(groundBelow(world, centerX(), centerY()) - centerY(), MIN_HOVER, MAX_HOVER);
        }
        return groundBelow(world, x, fromY) - hover;
    }

    /** La y del primer sólido por debajo de ese punto; si no hay ninguno cerca, sigue donde está. */
    private double groundBelow(World world, double x, double fromY) {
        double reach = world.rayLength(x, fromY, 0, 1, MAX_HOVER * 4);
        return reach >= MAX_HOVER * 4 ? fromY + hover : fromY + reach;
    }

    /** Va hacia ese punto (centro del dron) a esa velocidad; {@code false} si ya está. */
    private boolean flyTo(double targetX, double targetY, double speed) {
        goalY = targetY;
        double dx = targetX - centerX();
        if (Math.abs(dx) <= 8) {
            walkSpeed = 0;
            return Math.abs(targetY - centerY()) > 12;
        }
        walkSpeed = Math.signum(dx) * speed;
        facing = dx > 0 ? 1 : -1;
        return true;
    }

    // ---- Combate: seguir y disparar ----

    @Override
    protected void think(World world, double dt) {
        Player target = world.nearestLivingPlayer(this);
        if (target == null) {
            walkSpeed = 0;
            return;
        }
        // Se sitúa encima de donde pisa Eclipse (o de lo que haya bajo él, si es más bajo).
        goalY = Math.min(target.y + target.height - hover, goalY);
        double dx = target.centerX() - centerX();
        facing = dx >= 0 ? 1 : -1;
        double gap = Math.abs(dx) - KEEP_DISTANCE;
        walkSpeed = gap > KEEP_MARGIN ? facing * CHASE_SPEED : gap < -KEEP_MARGIN ? -facing * CHASE_SPEED : 0;
        // Si algo (una plataforma) le tapa la línea de tiro, no se queda mirando: baja y se acerca hasta encontrarla.
        unseenFor = world.lineOfSight(centerX(), centerY(), target.centerX(), target.chestY()) ? 0 : unseenFor + dt;
        if (unseenFor >= LOST_SIGHT_TIME) {
            huntLeft = HUNT_TIME;
        }
        if (huntLeft > 0) {
            huntLeft -= dt;
            goalY = target.chestY() - HUNT_HEIGHT;
            // Primero baja y luego avanza: avanzando a la vez pasaría por encima de la plataforma que la tapa y ya
            // no podría bajar. Si no puede bajar (la tiene debajo), retrocede por donde ha venido hasta que pueda.
            if (Math.abs(centerY() - goalY - detour) <= HUNT_LEVEL) { // Con un desvío en marcha, su altura es la del desvío.
                stalledFor = 0;
                walkSpeed = Math.abs(dx) > HUNT_MIN_GAP ? facing * CHASE_SPEED : 0;
            } else {
                stalledFor = Math.abs(vy) < 5 ? stalledFor + dt : 0;
                walkSpeed = stalledFor > STALL_TIME ? -facing * CHASE_SPEED : 0;
            }
        }

        // Un solo reloj: el destello empieza AIM_TIME antes de cada disparo y el ritmo no se pierde en redondeos.
        untilFire -= dt;
        if (!aiming && untilFire <= AIM_TIME) {
            if (canShoot(world, target)) {
                aiming = true;
                aimX = target.centerX(); // La bala irá a donde está ahora: si se aparta durante el destello, no le da.
                aimY = target.chestY();
            } else {
                untilFire = AIM_TIME; // Sin línea de tiro no hay destello: espera a verla.
            }
        }
        if (aiming) {
            aimTimer = AIM_TIME - untilFire;
            if (untilFire <= 0) {
                fire(world);
            }
        }
    }

    private boolean canShoot(World world, Player target) {
        return distanceTo(target) <= MAX_FIRE_RANGE && world.lineOfSight(muzzleX(), muzzleY(), target.centerX(), target.chestY());
    }

    private void fire(World world) {
        aiming = false;
        untilFire += FIRE_INTERVAL;
        recoil = RECOIL_TIME;
        double dx = aimX - muzzleX();
        double dy = aimY - muzzleY();
        double length = Math.hypot(dx, dy);
        if (length == 0) {
            return;
        }
        world.addBullet(new Bullet(muzzleX(), muzzleY(), dx / length * BULLET_SPEED, dy / length * BULLET_SPEED, this, BULLET_DAMAGE));
    }

    /** El cañón está bajo el morro. */
    private double muzzleX() {
        return centerX() + facing * (width / 2 + 4);
    }

    private double muzzleY() {
        return y + height + 2;
    }

    @Override
    protected void cancelAttack() {
        aiming = false;
        untilFire = Math.max(untilFire, AIM_TIME + 0.2); // Cortado el destello, no dispara al momento.
    }

    @Override
    protected boolean isAttacking() {
        return aiming;
    }

    // ---- Esconderse Eclipse: esperar encima o perder el rastro ----

    /** Ha visto a Eclipse esconderse: espera encima del escondite, sin disparar. */
    @Override
    void stakeOut(Player owner, double hideoutX, double feetY, double distance) {
        super.stakeOut(owner, hideoutX, feetY, distance);
        this.hideoutX = hideoutX;
        this.hideoutFeetY = feetY;
    }

    @Override
    protected void waitOutside(World world, double dt) {
        flyTo(hideoutX, hoverGoal(world, hideoutX, hideoutFeetY - hover) , SEARCH_SPEED);
        goalY = Math.min(goalY, hideoutFeetY - hover);
        facing = hideoutX >= centerX() ? 1 : -1;
    }

    @Override
    void rememberHome(double x, double feetY) {
        super.rememberHome(x, feetY);
        restX = x;
        restY = feetY; // En el nivel, la altura del dron es su «pies».
    }

    @Override
    void loseTrack(double fallbackX, double fallbackFeetY) {
        backToRest = true; // Como los demás: tras perder el rastro vuelve a su sitio, no adonde esté.
        super.loseTrack(fallbackX, fallbackFeetY);
    }

    /** Sale a mirar ese sitio: vuela hasta encima, mira 3 s y vuelve a su ronda. */
    @Override
    void investigate(double x, double feetY) {
        super.investigate(x, feetY);
        if (!homeSet) {
            homeSet = true;
            boolean rest = backToRest && !Double.isNaN(restX);
            homeX = rest ? restX : centerX();
            homeY = rest ? restY : centerY();
        }
        backToRest = false;
        probe = Probe.GOING;
        lookX = x;
        lookY = feetY - hover;
        travelTimer = SEARCH_TRAVEL_LIMIT;
        probeTimer = LOOK_TIME;
    }

    private void search(World world, double dt) {
        switch (probe) {
            case GOING -> {
                travelTimer -= dt;
                if (travelTimer <= 0 || !flyTo(lookX, Math.min(lookY, hoverGoal(world, lookX, lookY)), SEARCH_SPEED)) {
                    probe = Probe.LOOKING;
                    probeTimer = LOOK_TIME;
                    walkSpeed = 0;
                }
            }
            case LOOKING -> {
                walkSpeed = 0;
                double before = probeTimer;
                probeTimer -= dt;
                if (Math.floor(before) != Math.floor(probeTimer)) {
                    facing = -facing;
                }
                if (probeTimer <= 0) {
                    probe = Probe.RETURNING;
                    travelTimer = SEARCH_TRAVEL_LIMIT;
                }
            }
            case RETURNING -> {
                travelTimer -= dt;
                if (travelTimer <= 0 || !flyTo(homeX, homeY, SEARCH_SPEED)) {
                    sleep(); // De vuelta a su ronda.
                    homeSet = false;
                    walkSpeed = 0;
                }
            }
        }
    }

    // ---- Golpes: de uno cae lanzado hacia donde iba ----

    @Override
    boolean strikeAway(double dirX, double dirY) {
        launchAlong(dirX, dirY);
        return true;
    }

    @Override
    void takeBullet(double speedX, double speedY) {
        launchAlong(speedX, speedY);
    }

    @Override
    void takeHit(double damage, double staminaLoss, int direction, double pushMultiplier) {
        launchAlong(direction, 0);
    }

    @Override
    void takeFinisher(double damage, double staminaLoss, int direction, double pushMultiplier) {
        launchAlong(direction, 0);
    }

    @Override
    void kicked(int direction, double staminaLoss, double push) {
        launchAlong(direction, 0);
    }

    @Override
    void shockwave(Shockwave wave, int direction) {
        launchAlong(direction, 0);
    }

    /** La explosión de otro dron lo tira, pero no lo mata en el acto: cae y explota al tocar algo. */
    @Override
    void blast(int direction) {
        launchAlong(direction, 0);
    }

    /** Un enemigo lanzado contra él (o el golpe de otro que cae) lo manda hacia donde iba. */
    @Override
    void hitByThrown(Enemy projectile) {
        launchAlong(Math.signum(projectile.vx), 0);
        projectile.land();
    }

    /** Lanzarlo con el contraataque: sale con esa velocidad. */
    @Override
    void launch(double speedX, double speedY) {
        launchAlong(speedX, speedY);
    }

    // El resto de efectos sobre un enemigo (aturdir, tumbar, empujar, quitar estamina) no le afectan: no tiene.
    @Override
    void knockBack(int direction, double speed) {
    }

    @Override
    void stagger(double staminaLoss) {
    }

    @Override
    void parried() {
    }

    @Override
    void trip(double staminaLoss) {
    }

    @Override
    void drainStamina(double fraction) {
    }

    /**
     * Sale lanzado en esa dirección (cualquier vector no nulo; sin dirección, a plomo). Hacia abajo recto, más rápido.
     * Si ya cae, el golpe solo cambia su rumbo.
     */
    private void launchAlong(double dirX, double dirY) {
        double length = Math.hypot(dirX, dirY);
        double ux = length == 0 ? 0 : dirX / length;
        double uy = length == 0 ? 1 : dirY / length;
        boolean straightDown = uy > 0.9;
        double speed = straightDown ? PLUMMET_SPEED : FALL_SPEED;
        vx = ux * speed;
        vy = uy * speed;
        if (!falling) {
            falling = true;
            fallTime = 0;
            aiming = false;
            sounds.play(Sound.HIT);
            struck(Impact.HEAVY);
        }
        spin = ux >= 0 ? 1 : -1;
    }

    /**
     * Cayendo: chispas y humo por el camino y, en cuanto toca suelo, pared, techo o un enemigo, explota. Si algo lo
     * mantiene en el aire más de {@link #MAX_FALL_TIME} s, explota igualmente: nunca se queda colgado.
     */
    private void fall(World world, double dt) {
        fallTime += dt;
        vy = Math.min(vy + FALL_GRAVITY * dt, PLUMMET_SPEED * 1.2);
        sparkTimer -= dt;
        if (sparkTimer <= 0) {
            sparkTimer = SPARK_INTERVAL;
            world.effects().sparks(centerX(), centerY(), 0, 2);
            world.effects().dust(centerX(), centerY() + 10, 0, 1);
        }
        boolean touched = move(world, dt);
        for (Enemy other : world.enemies()) {
            touched |= other != this && other.isAlive() && other.bounds().intersects(bounds());
        }
        if (touched || fallTime >= MAX_FALL_TIME) {
            perish();
            world.explode(this, centerX(), centerY(), BLAST_RADIUS);
        }
    }

    // ---- Dibujo ----

    @Override
    boolean sees(World world, Entity target) {
        return !falling && super.sees(world, target);
    }

    @Override
    protected BufferedImage currentFrame() {
        if (falling) {
            return FALLING.loop(age, 14);
        }
        if (recoil > 0) {
            return SHOOTING.during(1 - recoil / RECOIL_TIME);
        }
        return (isAlert() ? COMBAT : FLYING).loop(age, 14);
    }

    @Override
    protected double bodyFeetY() {
        double bob = falling ? 0 : Math.sin(age * BOB_SPEED + bobPhase) * BOB_AMPLITUDE;
        return y + height + bob;
    }

    /** Se balancea suavemente en el aire; al caer, da vueltas hacia donde lo han lanzado. */
    @Override
    void render(Graphics2D g) {
        double bob = falling ? 0 : Math.sin(age * BOB_SPEED + bobPhase) * BOB_AMPLITUDE;
        if (falling) {
            g.rotate(spin * fallTime * SPIN_SPEED, centerX(), centerY());
        }
        Sprite.draw(g, currentFrame(), centerX() + hitReaction.offsetX(), y + height + bob + hitReaction.offsetY(),
                facing, hitReaction.tint(null));
    }

    /** El «!» y el destello del cañón: son avisos, se ven aunque la sala esté a oscuras. */
    @Override
    void renderOverlay(Graphics2D g) {
        renderExclaim(g);
        if (aiming) {
            double progress = aimTimer / AIM_TIME;
            int radius = (int) (4 + 12 * progress);
            g.setColor(new Color(FLASH_EDGE.getRed(), FLASH_EDGE.getGreen(), FLASH_EDGE.getBlue(), (int) (90 + 120 * progress)));
            g.fillOval((int) muzzleX() - radius, (int) muzzleY() - radius, radius * 2, radius * 2);
            g.setColor(FLASH_CORE);
            g.fillOval((int) muzzleX() - radius / 3, (int) muzzleY() - radius / 3, radius * 2 / 3, radius * 2 / 3);
        }
    }

    @Override
    void renderVision(Graphics2D g, World world) {
        if (!falling) {
            super.renderVision(g, world);
        }
    }

    /** El cono de visión y una luz propia: cian volando, roja en combate o cayendo; así se ve también a oscuras. */
    @Override
    void collectLights(World world, Lighting lighting) {
        if (!falling) {
            super.collectLights(world, lighting);
        }
        if (isAlive()) {
            lighting.addLight(centerX(), centerY() + 6, BODY_LIGHT_RADIUS, isAlert() || falling ? 0xFF4030 : 0x40E8FF, BODY_LIGHT);
        }
    }
}
