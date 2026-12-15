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
 *   <li><b>Deslizarse</b>: el cuerpo se hace bajo y pasa por debajo de las balas.</li>
 *   <li><b>Dash</b>: invulnerable mientras dura y atraviesa a los enemigos.</li>
 *   <li><b>Parry</b>: atacar justo cuando llega un golpe o una bala.</li>
 *   <li><b>Esquiva perfecta</b>: que el golpe llegue al principio del dash.
 *       El tiempo se ralentiza y se puede contraatacar (golpear, rebotar o
 *       lanzar al enemigo).</li>
 * </ul>
 */
final class Player extends Entity {

    private static final double WIDTH = 36;
    private static final double HEIGHT = 64;
    private static final double SLIDE_HEIGHT = 28;
    private static final int MAX_HEALTH = 6;

    // Movimiento.
    private static final double RUN_SPEED = 380;
    private static final double GROUND_ACCELERATION = 4000;
    private static final double AIR_ACCELERATION = 2400;
    private static final double JUMP_SPEED = 820;
    /** Al soltar el salto mientras se sube, la velocidad se multiplica por esto: salto corto. */
    private static final double JUMP_CUT = 0.45;
    /** Margen para saltar justo después de salirse de un borde. */
    private static final double COYOTE_TIME = 0.08;
    /** Un salto pulsado justo antes de tocar el suelo se hace al tocarlo. */
    private static final double JUMP_BUFFER_TIME = 0.1;

    // Ataque y parry.
    private static final double ATTACK_TIME = 0.3;
    /** Al principio del ataque, un golpe recibido se convierte en parry. */
    private static final double PARRY_WINDOW = 0.15;
    private static final double HIT_START = 0.06;
    private static final double HIT_END = 0.16;
    private static final double ATTACK_REACH = 58;
    static final int ATTACK_DAMAGE = 1;

    // Dash.
    private static final double DASH_SPEED = 1050;
    private static final double DASH_TIME = 0.16;
    /** Un golpe que llega en este primer tramo del dash es una esquiva perfecta. */
    private static final double PERFECT_DODGE_TIME = 0.1;
    private static final double DASH_COOLDOWN = 0.35;
    /** Parte de la velocidad que se conserva al acabar, para que no frene en seco. */
    private static final double DASH_END_SPEED_KEPT = 0.35;

    // Deslizamiento.
    private static final double SLIDE_SPEED = 650;
    private static final double SLIDE_TIME = 0.42;
    private static final double SLIDE_COOLDOWN = 0.25;

    // Contraataques tras la esquiva perfecta.
    /** Tiempo real (no ralentizado) para elegir contraataque. */
    private static final double COUNTER_WINDOW = 0.6;
    /** Distancia máxima al enemigo para poder contraatacarle. */
    private static final double COUNTER_REACH = 260;
    private static final double BOUNCE_SPEED = 950;
    private static final double BOUNCE_STAMINA_LOSS = 25;
    private static final int BOUNCE_DAMAGE = 1;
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
    private static final Color ATTACK_COLOR = new Color(255, 255, 255, 170);

    private enum State { NORMAL, ATTACK, DASH, SLIDE, DEAD }

    /** Resultado de que un ataque enemigo alcance al jugador. */
    enum HitOutcome { HIT, PARRIED, PERFECT_DODGE, AVOIDED }

    private State state = State.NORMAL;
    /** Segundos que lleva en el estado actual. */
    private double stateTime;
    private int health = MAX_HEALTH;
    private double invulnerability;

    private double coyoteTimer;
    private double jumpBuffer;
    /** Se está manteniendo el botón del salto que lo empezó (para el salto corto). */
    private boolean jumpHeld;

    private double dashCooldown;
    private double slideCooldown;
    /** En el aire solo se puede hacer un dash; se recupera al tocar el suelo o al rebotar. */
    private boolean airDashAvailable = true;
    /** Solo una esquiva perfecta por dash. */
    private boolean perfectDodgeUsed;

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
        coyoteTimer -= dt;
        jumpBuffer -= dt;
        dashCooldown -= dt;
        slideCooldown -= dt;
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
                        state = State.NORMAL;
                    }
                }
                case DASH -> {
                    if (stateTime >= DASH_TIME) {
                        endDash();
                    }
                }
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
        if (state != State.DASH) {
            applyGravity(dt);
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
                return HitOutcome.PERFECT_DODGE;
            }
            return HitOutcome.AVOIDED;
        }
        if (state == State.ATTACK && stateTime <= PARRY_WINDOW) {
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
        state = health > 0 ? State.NORMAL : State.DEAD;
        stateTime = 0;
        vx = (centerX() >= fromX ? 1 : -1) * KNOCKBACK_X;
        vy = -KNOCKBACK_Y;
        return HitOutcome.HIT;
    }

    /** Zona de golpe del ataque en este paso, o {@code null} si no está golpeando. */
    Rectangle2D.Double attackHitbox() {
        if (state != State.ATTACK || stateTime < HIT_START || stateTime > HIT_END) {
            return null;
        }
        double left = facing > 0 ? x + width : x - ATTACK_REACH;
        return new Rectangle2D.Double(left, y + 6, ATTACK_REACH, height - 12);
    }

    /**
     * Apunta que el ataque actual ha dado a este enemigo.
     *
     * @return {@code false} si ya le había dado: no se cuenta dos veces.
     */
    boolean registerHit(Enemy enemy) {
        return hitThisAttack.add(enemy);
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

    int getHealth() {
        return health;
    }

    int getMaxHealth() {
        return MAX_HEALTH;
    }

    void render(Graphics2D g) {
        // Parpadea mientras es invulnerable tras recibir daño.
        if (invulnerability > 0 && state != State.DEAD && (int) (invulnerability * 20) % 2 == 0) {
            return;
        }
        Color color = switch (state) {
            case DASH -> DASH_COLOR;
            case ATTACK -> stateTime <= PARRY_WINDOW ? PARRY_COLOR : BODY;
            case DEAD -> Color.GRAY;
            default -> BODY;
        };
        g.setColor(color);
        g.fillRect((int) x, (int) y, (int) width, (int) height);

        g.setColor(Color.BLACK);
        int eyeX = (int) (facing > 0 ? x + width - 12 : x + 4);
        g.fillRect(eyeX, (int) y + 8, 8, 8);

        Rectangle2D.Double hitbox = attackHitbox();
        if (hitbox != null) {
            g.setColor(ATTACK_COLOR);
            g.fillArc((int) (hitbox.x - (facing > 0 ? hitbox.width : 0)), (int) hitbox.y,
                    (int) hitbox.width * 2, (int) hitbox.height, facing > 0 ? -70 : 110, 140);
        }
    }

    private void run(double moveX, double dt) {
        double acceleration = onGround ? GROUND_ACCELERATION : AIR_ACCELERATION;
        vx = approach(vx, moveX * RUN_SPEED, acceleration * dt);
        // Durante el ataque no se gira: el golpe sale hacia donde empezó.
        if (moveX != 0 && state != State.ATTACK) {
            facing = moveX > 0 ? 1 : -1;
        }
    }

    private void startActions(Input input, double moveX, double moveY) {
        if (jumpBuffer > 0 && coyoteTimer > 0) {
            jump();
        } else if (input.wasPressed(Action.DASH)) {
            startDash(moveX, moveY);
        } else if (input.wasPressed(Action.ATTACK)) {
            startAttack();
        } else if (input.wasPressed(Action.SLIDE) && onGround && slideCooldown <= 0) {
            startSlide();
        }
    }

    private void jump() {
        vy = -JUMP_SPEED;
        onGround = false;
        jumpBuffer = 0;
        coyoteTimer = 0;
        jumpHeld = true;
    }

    private void startAttack() {
        setState(State.ATTACK);
        hitThisAttack.clear();
    }

    /** Dash en la dirección que se marca (8 direcciones o analógica); sin dirección, hacia delante. */
    private void startDash(double moveX, double moveY) {
        if (dashCooldown > 0 || !(onGround || airDashAvailable)) {
            return;
        }
        double length = Math.hypot(moveX, moveY);
        double dirX = length < 0.3 ? facing : moveX / length;
        double dirY = length < 0.3 ? 0 : moveY / length;

        if (!onGround) {
            airDashAvailable = false;
        }
        if (dirX != 0) {
            facing = dirX > 0 ? 1 : -1;
        }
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

    private void startSlide() {
        setHeight(SLIDE_HEIGHT);
        setState(State.SLIDE);
    }

    private void endSlide() {
        setHeight(HEIGHT);
        slideCooldown = SLIDE_COOLDOWN;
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
            startAttack();
        } else if (jumpBuffer > 0) {
            leaveCurrentState();
            target.takeHit(BOUNCE_DAMAGE, 0);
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
            double dirX = length < 0.3 ? facing : moveX / length;
            double dirY = (length < 0.3 ? 0 : Math.min(moveY / length, 0)) - THROW_LIFT;
            double norm = Math.hypot(dirX, dirY);
            target.launch(dirX / norm * THROW_SPEED, dirY / norm * THROW_SPEED);
        } else {
            return false;
        }
        counterWindow = 0;
        counterTarget = null;
        return true;
    }

    /** Sale limpiamente del dash o del deslizamiento antes de un contraataque. */
    private void leaveCurrentState() {
        if (state == State.SLIDE) {
            endSlide();
        }
        setState(State.NORMAL);
    }

    private void setState(State next) {
        state = next;
        stateTime = 0;
    }
}
