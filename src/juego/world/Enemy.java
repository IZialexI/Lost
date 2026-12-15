package juego.world;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;

/**
 * Lo que comparten todos los enemigos: vida, estamina, aturdimiento y el
 * estado de "lanzado" tras una esquiva perfecta. Cada tipo de enemigo decide
 * en {@link #think} cómo se mueve y ataca.
 * <p>
 * <b>Estamina</b> (como la postura de un souls-like): baja con cada parry o
 * rebote que recibe y se recupera sola si se le deja tranquilo un rato. Si
 * llega a cero, el enemigo queda <em>roto</em>: aturdido mucho más tiempo y
 * recibiendo el doble de daño.
 * <p>
 * Los golpes normales no interrumpen sus ataques: para cortarlos hay que
 * hacerle parry. Así el parry tiene sentido y no basta con aporrear el botón.
 */
abstract class Enemy extends Entity {

    private static final double MAX_STAMINA = 100;
    private static final double PARRY_STAMINA_LOSS = 35;
    private static final double STAMINA_REGEN_PER_SECOND = 25;
    /** Segundos sin perder estamina antes de que empiece a recuperarse. */
    private static final double STAMINA_REGEN_DELAY = 1.5;

    private static final double PARRY_STUN = 0.25;
    private static final double BROKEN_STUN = 1.6;
    private static final int BROKEN_DAMAGE_MULTIPLIER = 2;

    /** Daño al estrellarse tras ser lanzado, y al enemigo contra el que choque. */
    private static final int THROW_IMPACT_DAMAGE = 2;
    private static final double THROW_LANDING_STUN = 0.6;

    private static final double HIT_KNOCKBACK = 200;
    private static final double FRICTION = 1500;
    private static final double HURT_FLASH_TIME = 0.12;

    private static final Color HURT_COLOR = Color.WHITE;
    private static final Color STUN_COLOR = new Color(255, 225, 90);
    private static final Color HEALTH_COLOR = new Color(220, 60, 60);
    private static final Color STAMINA_COLOR = new Color(240, 200, 60);
    private static final Color BROKEN_COLOR = new Color(255, 120, 30);
    private static final Color BAR_BACKGROUND = new Color(0, 0, 0, 150);

    private final int maxHealth;
    private int health;
    private double stamina = MAX_STAMINA;
    private double staminaRegenDelay;
    private double stun;
    private boolean broken;
    private boolean thrown;
    private double hurtFlash;

    protected Enemy(double x, double feetY, double width, double height, int maxHealth) {
        super(x, feetY, width, height);
        this.maxHealth = maxHealth;
        this.health = maxHealth;
    }

    /** IA de cada enemigo: decide velocidad y ataques. Solo se llama si puede actuar. */
    protected abstract void think(World world, double dt);

    /** Corta el ataque en curso (parry, aturdimiento, lanzamiento...). */
    protected abstract void cancelAttack();

    /** ¿Está preparando o lanzando un ataque? Mientras tanto no retrocede al recibir golpes. */
    protected abstract boolean isAttacking();

    /** Dibuja el cuerpo; las barras y efectos comunes los pone {@link #render}. */
    protected abstract void renderBody(Graphics2D g, Color tint);

    /**
     * Zona que hace daño en este paso, o {@code null} si no está golpeando.
     * Solo los enemigos cuerpo a cuerpo la tienen.
     */
    Rectangle2D.Double attackHitbox() {
        return null;
    }

    /** Daño del ataque cuerpo a cuerpo. */
    int attackDamage() {
        return 0;
    }

    /** El golpe ya ha alcanzado (o se lo han parado): no debe volver a contar en este ataque. */
    void attackResolved() {
    }

    final void update(World world, double dt) {
        hurtFlash -= dt;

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
                stamina = MAX_STAMINA;
            }
            vx = approach(vx, 0, FRICTION * dt);
        } else {
            think(world, dt);
        }
        applyGravity(dt);
        move(world, dt);
    }

    /** Recibe un golpe del jugador. {@code direction} es hacia dónde lo empuja (1 o -1). */
    void takeHit(int damage, int direction) {
        health -= broken ? damage * BROKEN_DAMAGE_MULTIPLIER : damage;
        hurtFlash = HURT_FLASH_TIME;
        if (!isAttacking() && !thrown) {
            vx = direction * HIT_KNOCKBACK;
        }
    }

    /** Le han hecho parry: se queda aturdido un instante y pierde estamina. */
    void parried() {
        stagger(PARRY_STAMINA_LOSS);
    }

    /** Corta su ataque, lo aturde y le quita estamina. Lo usan el parry y el rebote. */
    void stagger(double staminaLoss) {
        cancelAttack();
        stun = Math.max(stun, PARRY_STUN);
        stamina -= staminaLoss;
        staminaRegenDelay = STAMINA_REGEN_DELAY;
        if (stamina <= 0) {
            stamina = 0;
            broken = true;
            stun = BROKEN_STUN;
        }
    }

    /** Sale despedido con esa velocidad hasta que choque con algo. */
    void launch(double speedX, double speedY) {
        cancelAttack();
        thrown = true;
        stun = 0;
        vx = speedX;
        vy = speedY;
    }

    /** Un enemigo lanzado ha chocado con este: los dos se llevan el golpe. */
    void hitByThrown(Enemy projectile) {
        takeHit(THROW_IMPACT_DAMAGE, (int) Math.signum(projectile.vx));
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
        Color tint = hurtFlash > 0 ? HURT_COLOR : null;
        renderBody(g, tint);

        if (stun > 0 && !thrown) {
            // Estrellitas girando sobre la cabeza: aturdido.
            g.setColor(broken ? BROKEN_COLOR : STUN_COLOR);
            double angle = System.nanoTime() / 1e8;
            for (int i = 0; i < 3; i++) {
                double a = angle + i * 2 * Math.PI / 3;
                int sx = (int) (centerX() + Math.cos(a) * 18);
                int sy = (int) (y - 14 + Math.sin(a) * 5);
                g.fillOval(sx - 4, sy - 4, 8, 8);
            }
        }
        renderBars(g);
    }

    private void renderBars(Graphics2D g) {
        int barWidth = (int) Math.max(width, 50);
        int left = (int) (centerX() - barWidth / 2.0);
        int top = (int) y - 34;

        g.setColor(BAR_BACKGROUND);
        g.fillRect(left - 1, top - 1, barWidth + 2, 12);
        g.setColor(HEALTH_COLOR);
        g.fillRect(left, top, barWidth * Math.max(health, 0) / maxHealth, 5);
        g.setColor(broken ? BROKEN_COLOR : STAMINA_COLOR);
        g.fillRect(left, top + 6, (int) (barWidth * stamina / MAX_STAMINA), 4);
    }

    private void recoverStamina(double dt) {
        if (broken) {
            return;
        }
        if (staminaRegenDelay > 0) {
            staminaRegenDelay -= dt;
        } else {
            stamina = Math.min(MAX_STAMINA, stamina + STAMINA_REGEN_PER_SECOND * dt);
        }
    }

    /** Fin del vuelo: se estrella, se hace daño y queda aturdido un momento. */
    private void land() {
        thrown = false;
        vx = 0;
        health -= THROW_IMPACT_DAMAGE;
        hurtFlash = HURT_FLASH_TIME;
        stun = THROW_LANDING_STUN;
    }
}
