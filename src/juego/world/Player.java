package juego.world;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.HashSet;
import java.util.Set;

import juego.input.Action;
import juego.input.Input;

/**
 * El personaje del jugador.
 * <p>
 * Funciona como una <em>máquina de estados</em>: en cada momento está en
 * uno solo ({@link State}) y cada estado decide qué se puede hacer. Así no
 * hay combinaciones raras, como atacar en mitad de un dash.
 * <p>
 * Defensas, de más fácil a más difícil:
 * <ul>
 *   <li><b>Deslizarse</b> (dash hacia abajo en diagonal): el cuerpo se hace
 *       bajo y pasa por debajo de las balas.</li>
 *   <li><b>Dash</b>: invulnerable mientras dura y atraviesa a los enemigos.
 *       Sin dirección se hace en el sitio.</li>
 *   <li><b>Parry</b>: atacar justo cuando llega un golpe o una bala.</li>
 *   <li><b>Esquiva perfecta</b>: que el golpe llegue al principio del dash.
 *       El tiempo se ralentiza y se puede contraatacar (golpear, rebotar o
 *       lanzar al enemigo).</li>
 * </ul>
 * <b>Barra de poder</b>: se llena golpeando y, mucho más, con parrys y
 * esquivas perfectas. Se gasta en ataques fuertes o en curarse; la vida no
 * se recupera de ninguna otra forma.
 */
final class Player extends Entity {

    static final double MAX_HEALTH = 6;
    static final double MAX_POWER = 100;
    /** Barra que gasta cada ataque fuerte. */
    static final double STRONG_COST = 25;

    private static final double WIDTH = 36;
    private static final double HEIGHT = 64;
    private static final double SLIDE_HEIGHT = 28;

    // Movimiento.
    private static final double WALK_SPEED = 250;
    private static final double RUN_SPEED = 420;
    private static final double GROUND_ACCELERATION = 4000;
    private static final double AIR_ACCELERATION = 2400;
    private static final double JUMP_SPEED = 820;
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

    // Direcciones del dash y de los ataques.
    /** Por debajo de esto no se cuenta como dirección marcada: stick casi en reposo. */
    private static final double AIM_THRESHOLD = 0.3;
    /**
     * Seno de 22,5°. Una dirección es diagonal si sus dos componentes pasan
     * de esto; así las 8 direcciones del stick ocupan sectores iguales.
     */
    private static final double DIAGONAL_THRESHOLD = 0.38;

    // Ataque normal y parry.
    private static final double ATTACK_TIME = 0.3;
    /** Al principio del ataque, un golpe recibido se convierte en parry. */
    private static final double PARRY_WINDOW = 0.15;
    private static final double HIT_START = 0.06;
    private static final double HIT_END = 0.16;
    /** Lado de la zona de golpe, que sale pegada al cuerpo hacia donde se ataca. */
    private static final double ATTACK_SIZE = 64;
    private static final double ATTACK_DAMAGE = 1;
    private static final double ATTACK_STAMINA_LOSS = 10;

    // Ataque fuerte: más alcance, desplaza al jugador y se puede cargar.
    private static final double STRONG_DAMAGE = ATTACK_DAMAGE * 2;
    private static final double STRONG_STAMINA_LOSS = ATTACK_STAMINA_LOSS * 2;
    /** Cargando este tiempo, el ataque fuerte hace el doble (el cuádruple que uno normal). */
    private static final double MAX_CHARGE_TIME = 1;
    private static final double STRONG_TIME = 0.35;
    private static final double STRONG_HIT_START = 0.03;
    private static final double STRONG_HIT_END = 0.2;
    private static final double STRONG_SIZE = 110;
    /** Impulso que da el ataque fuerte en su dirección al empezar. */
    private static final double LUNGE_SPEED = 750;
    private static final double LUNGE_TIME = 0.15;

    // Barra de poder.
    private static final double POWER_PER_HIT = 8;
    private static final double POWER_PER_PARRY = 20;
    private static final double POWER_PER_PERFECT_DODGE = 25;
    /** Vida que cura gastar la barra llena; con menos barra, la parte proporcional. */
    private static final double HEAL_AT_FULL_POWER = 3;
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
    private static final double SLIDE_TIME = 0.42;

    // Contraataques tras la esquiva perfecta.
    /** Tiempo real (no ralentizado) para elegir contraataque. */
    private static final double COUNTER_WINDOW = 0.6;
    /** Distancia máxima al enemigo para poder contraatacarle. */
    private static final double COUNTER_REACH = 260;
    private static final double BOUNCE_SPEED = 950;
    private static final double BOUNCE_STAMINA_LOSS = 25;
    private static final double BOUNCE_DAMAGE = 1;
    private static final double THROW_SPEED = 950;
    /** Componente hacia arriba que se añade al lanzar, para que el enemigo vuele en arco. */
    private static final double THROW_LIFT = 0.35;

    // Daño recibido.
    private static final double HURT_INVULNERABILITY = 0.8;
    private static final double KNOCKBACK_X = 320;
    private static final double KNOCKBACK_Y = 380;

    private static final Color BODY = new Color(70, 150, 230);
    private static final Color DASH_COLOR = new Color(150, 220, 255);
    private static final Color PARRY_COLOR = new Color(255, 255, 255);
    private static final Color STRONG_COLOR = new Color(255, 200, 60);
    private static final Color HEAL_COLOR = new Color(90, 230, 120);
    private static final Color ATTACK_COLOR = new Color(255, 255, 255, 170);
    private static final Color STRONG_ATTACK_COLOR = new Color(255, 200, 60, 150);

    private enum State { NORMAL, ATTACK, CHARGE, STRONG_ATTACK, DASH, SLIDE, DEAD }

    /** Resultado de que un ataque enemigo alcance al jugador. */
    enum HitOutcome { HIT, PARRIED, PERFECT_DODGE, AVOIDED }

    private State state = State.NORMAL;
    /** Segundos que lleva en el estado actual. */
    private double stateTime;
    private double health = MAX_HEALTH;
    private double power;
    private double invulnerability;
    private double healFlash;

    private double coyoteTimer;
    private double jumpBuffer;
    /** Se está manteniendo el botón del salto que lo empezó (para el salto corto). */
    private boolean jumpHeld;
    private boolean running;

    private double dashCooldown;
    /** En el aire solo se puede hacer un dash; se recupera al tocar el suelo o al rebotar. */
    private boolean airDashAvailable = true;
    /** Solo una esquiva perfecta por dash. */
    private boolean perfectDodgeUsed;
    /** Dirección del dash en curso (0, 0 si es en el sitio). */
    private double dashDirX;
    private double dashDirY;
    /** El dash hacia abajo ha llegado al suelo; {@link World} la recoge y aplica la onda. */
    private boolean shockwavePending;

    /** Dirección del ataque en curso, normal o fuerte. */
    private double attackDirX;
    private double attackDirY;
    /** Multiplicador por la carga del ataque fuerte en curso: de 1 a 2. */
    private double chargeMultiplier;

    private double counterWindow;
    private Enemy counterTarget;

    /** Enemigos ya golpeados en este ataque: cada ataque les da una sola vez. */
    private final Set<Enemy> hitThisAttack = new HashSet<>();

    Player(double x, double feetY) {
        super(x, feetY, WIDTH, HEIGHT);
    }

    void update(Input input, World world, double dt) {
        stateTime += dt;
        invulnerability -= dt;
        healFlash -= dt;
        coyoteTimer -= dt;
        jumpBuffer -= dt;
        dashCooldown -= dt;
        counterWindow -= dt;

        if (state == State.DEAD) {
            vx = approach(vx, 0, GROUND_ACCELERATION * dt);
            applyGravity(dt);
            move(world, dt);
            return;
        }

        double moveX = input.moveX();
        double moveY = input.moveY();
        if (input.wasPressed(Action.JUMP)) {
            jumpBuffer = JUMP_BUFFER_TIME;
        }
        if (onGround) {
            coyoteTimer = COYOTE_TIME;
            airDashAvailable = true;
        }
        if (moveX == 0) {
            running = false;
        }
        if (input.wasPressed(Action.RUN)) {
            running = true;
        }

        // Si hay contraataque, sustituye a lo que haría ese botón normalmente.
        if (!(isCounterAvailable() && tryCounter(input, moveX, moveY))) {
            switch (state) {
                case NORMAL -> {
                    run(moveX, dt);
                    startActions(input, moveX, moveY);
                }
                case ATTACK -> {
                    run(moveX, dt);
                    if (input.wasPressed(Action.DASH)) {
                        startDash(moveX, moveY); // El dash cancela el ataque.
                    } else if (stateTime >= ATTACK_TIME) {
                        setState(State.NORMAL);
                    }
                }
                case CHARGE -> {
                    // Se planta mientras carga; al soltar, sale el golpe hacia donde se apunte.
                    vx = approach(vx, 0, GROUND_ACCELERATION * dt);
                    if (input.wasPressed(Action.DASH)) {
                        startDash(moveX, moveY); // Cancela la carga sin gastar barra.
                    } else if (!input.isDown(Action.STRONG_ATTACK)) {
                        releaseStrongAttack(moveX, moveY);
                    }
                }
                case STRONG_ATTACK -> {
                    if (isLunging()) {
                        vx = attackDirX * LUNGE_SPEED;
                        vy = attackDirY * LUNGE_SPEED;
                    } else {
                        run(moveX, dt);
                    }
                    if (stateTime >= STRONG_TIME) {
                        setState(State.NORMAL);
                    }
                }
                case DASH -> updateDash();
                case SLIDE -> {
                    // Frena poco a poco: sale disparado y termina a media velocidad.
                    vx = facing * SLIDE_SPEED * (1 - 0.5 * stateTime / SLIDE_TIME);
                    if (jumpBuffer > 0 && onGround) {
                        endSlide();
                        jump(); // Saltar desde el deslizamiento conserva la velocidad.
                    } else if (stateTime >= SLIDE_TIME) {
                        endSlide();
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
        // El dash y el impulso del ataque fuerte van en línea recta: sin gravedad.
        if (state != State.DASH && !isLunging()) {
            boolean canFastFall = state == State.NORMAL || state == State.ATTACK;
            if (canFastFall && !onGround && moveY > FAST_FALL_INPUT) {
                vy = Math.min(vy + World.GRAVITY * FAST_FALL_GRAVITY * dt, FAST_FALL_MAX_SPEED);
            } else {
                applyGravity(dt);
            }
        }
        move(world, dt);
    }

    /**
     * Un ataque enemigo (un porrazo o una bala) alcanza al jugador.
     *
     * @param source enemigo que ataca; si es una esquiva perfecta, será el objetivo del contraataque.
     * @param fromX  de dónde viene el golpe, para empujar al jugador hacia el otro lado.
     */
    HitOutcome receiveAttack(Enemy source, double fromX, int damage) {
        if (state == State.DEAD) {
            return HitOutcome.AVOIDED;
        }
        if (state == State.DASH) {
            if (!perfectDodgeUsed && stateTime <= PERFECT_DODGE_TIME) {
                perfectDodgeUsed = true;
                counterWindow = COUNTER_WINDOW;
                counterTarget = source;
                gainPower(POWER_PER_PERFECT_DODGE);
                return HitOutcome.PERFECT_DODGE;
            }
            return HitOutcome.AVOIDED;
        }
        if (state == State.ATTACK && stateTime <= PARRY_WINDOW) {
            gainPower(POWER_PER_PARRY);
            return HitOutcome.PARRIED;
        }
        if (invulnerability > 0 || counterWindow > 0) {
            return HitOutcome.AVOIDED;
        }

        health -= damage;
        invulnerability = HURT_INVULNERABILITY;
        if (state == State.SLIDE) {
            endSlide();
        }
        setState(health > 0 ? State.NORMAL : State.DEAD);
        vx = (centerX() >= fromX ? 1 : -1) * KNOCKBACK_X;
        vy = -KNOCKBACK_Y;
        return HitOutcome.HIT;
    }

    /** Zona de golpe del ataque en este paso, o {@code null} si no está golpeando. */
    Rectangle2D.Double attackHitbox() {
        return switch (state) {
            case ATTACK -> stateTime >= HIT_START && stateTime <= HIT_END ? hitboxToward(ATTACK_SIZE) : null;
            case STRONG_ATTACK -> stateTime >= STRONG_HIT_START && stateTime <= STRONG_HIT_END
                    ? hitboxToward(STRONG_SIZE) : null;
            default -> null;
        };
    }

    /** Daño del ataque en curso. */
    double attackDamage() {
        return state == State.STRONG_ATTACK ? STRONG_DAMAGE * chargeMultiplier : ATTACK_DAMAGE;
    }

    /** Estamina que quita el ataque en curso. */
    double attackStaminaLoss() {
        return state == State.STRONG_ATTACK ? STRONG_STAMINA_LOSS * chargeMultiplier : ATTACK_STAMINA_LOSS;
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
        if (state == State.ATTACK) {
            gainPower(POWER_PER_HIT);
        }
        return true;
    }

    /** ¿Acaba de caer un dash hacia abajo? Devuelve {@code true} una sola vez por onda. */
    boolean consumeShockwave() {
        boolean pending = shockwavePending;
        shockwavePending = false;
        return pending;
    }

    /** Altura a la que apunta el tirador: el pecho de pie, aunque esté deslizándose. */
    double chestY() {
        return y + height - HEIGHT * 0.7;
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

    double getHealth() {
        return health;
    }

    double getPower() {
        return power;
    }

    void render(Graphics2D g) {
        // Parpadea mientras es invulnerable tras recibir daño.
        if (invulnerability > 0 && state != State.DEAD && (int) (invulnerability * 20) % 2 == 0) {
            return;
        }
        Color color = switch (state) {
            case DASH -> DASH_COLOR;
            case ATTACK -> stateTime <= PARRY_WINDOW ? PARRY_COLOR : BODY;
            case CHARGE -> mix(BODY, STRONG_COLOR, chargeFraction());
            case STRONG_ATTACK -> STRONG_COLOR;
            case DEAD -> Color.GRAY;
            default -> healFlash > 0 ? HEAL_COLOR : BODY;
        };
        g.setColor(color);
        g.fillRect((int) x, (int) y, (int) width, (int) height);
        if (state == State.CHARGE && chargeFraction() >= 1) {
            // Carga completa: borde blanco.
            g.setColor(Color.WHITE);
            g.drawRect((int) x - 2, (int) y - 2, (int) width + 3, (int) height + 3);
        }

        g.setColor(Color.BLACK);
        int eyeX = (int) (facing > 0 ? x + width - 12 : x + 4);
        g.fillRect(eyeX, (int) y + 8, 8, 8);

        Rectangle2D.Double hitbox = attackHitbox();
        if (hitbox != null) {
            g.setColor(state == State.STRONG_ATTACK ? STRONG_ATTACK_COLOR : ATTACK_COLOR);
            g.fillOval((int) hitbox.x, (int) hitbox.y, (int) hitbox.width, (int) hitbox.height);
        }
    }

    private void updateDash() {
        if (onGround && isStraightDown(dashDirX, dashDirY)) {
            // Dash hacia abajo que llega al suelo: onda expansiva.
            shockwavePending = true;
            endDash();
        } else if (onGround && isDownDiagonal(dashDirX, dashDirY)) {
            // En diagonal hacia abajo, al tocar el suelo se convierte en deslizamiento.
            endDash();
            startSlide(dashDirX > 0 ? 1 : -1);
        } else if (stateTime >= DASH_TIME) {
            endDash();
        }
    }

    private void run(double moveX, double dt) {
        double acceleration = onGround ? GROUND_ACCELERATION : AIR_ACCELERATION;
        double speed = running ? RUN_SPEED : WALK_SPEED;
        vx = approach(vx, moveX * speed, acceleration * dt);
        // Atacando no se gira: el golpe sale hacia donde empezó.
        if (moveX != 0 && state == State.NORMAL) {
            facing = moveX > 0 ? 1 : -1;
        }
    }

    private void startActions(Input input, double moveX, double moveY) {
        if (jumpBuffer > 0 && coyoteTimer > 0) {
            jump();
        } else if (input.wasPressed(Action.DASH)) {
            startDash(moveX, moveY);
        } else if (input.wasPressed(Action.ATTACK)) {
            startAttack(moveX, moveY);
        } else if (input.wasPressed(Action.STRONG_ATTACK) && power >= STRONG_COST) {
            setState(State.CHARGE);
        } else if (input.wasPressed(Action.HEAL)) {
            heal();
        }
    }

    private void jump() {
        vy = -JUMP_SPEED;
        onGround = false;
        jumpBuffer = 0;
        coyoteTimer = 0;
        jumpHeld = true;
    }

    private void startAttack(double moveX, double moveY) {
        aimAttack(moveX, moveY);
        hitThisAttack.clear();
        setState(State.ATTACK);
    }

    private void releaseStrongAttack(double moveX, double moveY) {
        chargeMultiplier = 1 + chargeFraction();
        power -= STRONG_COST;
        aimAttack(moveX, moveY);
        hitThisAttack.clear();
        setState(State.STRONG_ATTACK);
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
        // Arriba o abajo rectos no cambian hacia dónde mira.
        if (Math.abs(attackDirX) >= DIAGONAL_THRESHOLD) {
            facing = attackDirX > 0 ? 1 : -1;
        }
    }

    /**
     * Zona de golpe cuadrada, pegada al cuerpo en la dirección del ataque.
     * Su centro se aleja del centro del cuerpo lo que mide el cuerpo hasta su
     * borde en esa dirección, más medio golpe.
     */
    private Rectangle2D.Double hitboxToward(double size) {
        double reach = Math.abs(attackDirX) * width / 2 + Math.abs(attackDirY) * height / 2 + size / 2;
        double centerX = centerX() + attackDirX * reach;
        double centerY = centerY() + attackDirY * reach;
        return new Rectangle2D.Double(centerX - size / 2, centerY - size / 2, size, size);
    }

    /** Gasta toda la barra y cura en proporción a lo que había. */
    private void heal() {
        if (power <= 0 || health >= MAX_HEALTH) {
            return;
        }
        health = Math.min(MAX_HEALTH, health + HEAL_AT_FULL_POWER * power / MAX_POWER);
        power = 0;
        healFlash = HEAL_FLASH_TIME;
    }

    private void gainPower(double amount) {
        power = Math.min(MAX_POWER, power + amount);
    }

    /**
     * Dash en la dirección que se marca (8 direcciones o analógica). Sin
     * dirección se queda en el sitio, solo invulnerable. En el suelo, hacia
     * abajo en diagonal es un deslizamiento, y abajo recto, un dash en el sitio.
     */
    private void startDash(double moveX, double moveY) {
        if (dashCooldown > 0 || !(onGround || airDashAvailable)) {
            return;
        }
        double length = Math.hypot(moveX, moveY);
        double dirX = length < AIM_THRESHOLD ? 0 : moveX / length;
        double dirY = length < AIM_THRESHOLD ? 0 : moveY / length;

        if (onGround && isDownDiagonal(dirX, dirY)) {
            startSlide(dirX > 0 ? 1 : -1);
            return;
        }
        if (onGround && isStraightDown(dirX, dirY)) {
            dirX = 0;
            dirY = 0;
        }

        if (!onGround) {
            airDashAvailable = false;
        }
        if (dirX != 0) {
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
        dashCooldown = DASH_COOLDOWN;
        setState(State.NORMAL);
    }

    private void startSlide(int direction) {
        facing = direction;
        setHeight(SLIDE_HEIGHT);
        setState(State.SLIDE);
    }

    private void endSlide() {
        setHeight(HEIGHT);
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
     *       estrellarse y daña a quien pille por el camino.</li>
     * </ul>
     *
     * @return si se ha hecho alguno.
     */
    private boolean tryCounter(Input input, double moveX, double moveY) {
        Enemy target = counterTarget;
        if (input.wasPressed(Action.ATTACK)) {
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
            x = target.centerX() - width / 2;
            y = target.y - height;
            vx = moveX * RUN_SPEED;
            // No usa jump(): el rebote siempre es completo, aunque se suelte el botón.
            vy = -BOUNCE_SPEED;
            onGround = false;
            jumpBuffer = 0;
            airDashAvailable = true;
            dashCooldown = 0;
        } else if (input.wasPressed(Action.THROW)) {
            leaveCurrentState();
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
        setState(State.NORMAL);
    }

    /** Durante el impulso del principio del ataque fuerte. */
    private boolean isLunging() {
        return state == State.STRONG_ATTACK && stateTime < LUNGE_TIME;
    }

    /** Carga del ataque fuerte: de 0 a 1. */
    private double chargeFraction() {
        return Math.min(stateTime / MAX_CHARGE_TIME, 1);
    }

    private static boolean isDownDiagonal(double dirX, double dirY) {
        return dirY >= DIAGONAL_THRESHOLD && Math.abs(dirX) >= DIAGONAL_THRESHOLD;
    }

    private static boolean isStraightDown(double dirX, double dirY) {
        return dirY >= DIAGONAL_THRESHOLD && Math.abs(dirX) < DIAGONAL_THRESHOLD;
    }

    /** Mezcla dos colores: {@code amount} 0 es {@code from} y 1 es {@code to}. */
    private static Color mix(Color from, Color to, double amount) {
        return new Color(
                (int) (from.getRed() + (to.getRed() - from.getRed()) * amount),
                (int) (from.getGreen() + (to.getGreen() - from.getGreen()) * amount),
                (int) (from.getBlue() + (to.getBlue() - from.getBlue()) * amount));
    }

    private void setState(State next) {
        state = next;
        stateTime = 0;
    }
}
