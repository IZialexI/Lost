package juego.world;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;

import juego.audio.Sound;
import juego.audio.SoundPlayer;
import juego.sprite.Animation;
import juego.sprite.Sprite;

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
     * Si sabe que hay jugadores. Sin activar ({@code DORMANT}) se queda en su
     * sitio sin pensar: así los enemigos de Historia no cruzan el nivel
     * entero a por el jugador. Lo despierta quien lleva el modo de juego (al
     * entrar en su sala o acercarse) o recibir un golpe. El sigilo podrá
     * añadir aquí estados intermedios (sospecha, buscando...).
     */
    enum Awareness { DORMANT, ALERT }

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
    /** No anda más allá del borde de lo que pisa (el guardia ligero de una plataforma no se tira). */
    private boolean keepsToLedges;

    /** Segundos que lleva queriendo darse la vuelta (ver {@link #turnToward}). */
    private double turnTimer;

    /** Velocidad a la que quiere andar; la decide {@link #think}. */
    protected double walkSpeed;

    /** @param sprites carpeta con sus animaciones; todos tienen «aturdido», «lanzado» y «derribado». */
    protected Enemy(double x, double feetY, double width, double height, Size size, double maxHealth,
            double staminaWeakness, String sprites, SoundPlayer sounds) {
        super(x, feetY, width, height, sounds);
        this.stunnedAnimation = Animation.load(sprites + "/aturdido");
        this.thrownAnimation = Animation.load(sprites + "/lanzado");
        this.knockedAnimation = Animation.load(sprites + "/derribado");
        this.size = size;
        this.maxHealth = maxHealth;
        this.health = maxHealth;
        this.staminaWeakness = staminaWeakness;
        this.pushScale = PUSH_REFERENCE_AREA / (width * height);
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

    /** Lo deja sin activar: quieto hasta que algo lo despierte (ver {@link Awareness}). */
    void sleep() {
        awareness = Awareness.DORMANT;
    }

    /** Ya sabe que hay jugadores: piensa y ataca con normalidad. */
    void alert() {
        awareness = Awareness.ALERT;
    }

    boolean isAlert() {
        return awareness == Awareness.ALERT;
    }

    /** Desde ahora no se baja de lo que pisa andando (empujado o lanzado, sí). */
    void keepToLedges() {
        keepsToLedges = true;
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

    /**
     * Zona que hace daño en este paso, o {@code null} si no está golpeando.
     * Solo los enemigos cuerpo a cuerpo la tienen.
     */
    Rectangle2D.Double attackHitbox() {
        return null;
    }

    /**
     * El arma mientras es peligrosa (en la parte del golpe que hace daño, no
     * en el aviso ni en reposo), o {@code null}. Si la katana del jugador la
     * toca, es parry. Sigue al dibujo del golpe: ver {@link juego.sprite.WeaponTrack}.
     */
    Line2D.Double weapon() {
        return null;
    }

    /** Medio grosor del arma de {@link #weapon()}, en píxeles de pantalla. */
    double weaponRadius() {
        return 0;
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

    final void update(World world, double dt) {
        age += dt;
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
                stamina = maxStamina;
            }
        }
        if (knockdown > 0) {
            knockdown -= dt;
        }
        if (stun > 0 || knockdown > 0) {
            walkSpeed = 0;
        } else if (awareness == Awareness.DORMANT) {
            walkSpeed = 0; // Sin activar: ni se mueve ni ataca.
        } else {
            think(world, dt);
        }
        if (keepsToLedges && onGround && walkSpeed != 0 && !groundAhead(world, walkSpeed > 0 ? 1 : -1)) {
            walkSpeed = 0;
        }
        vx = approach(vx, walkSpeed, ACCELERATION * dt);
        applyGravity(dt);
        move(world, dt);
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
        if (broken) {
            health -= damage * BROKEN_DAMAGE_MULTIPLIER;
        } else {
            health -= damage * SHIELDED_DAMAGE;
            loseStamina(staminaLoss);
        }
        alert(); // Quien recibe un golpe ya sabe que hay alguien.
        // Todo lo que le quita vida pasa por aquí: también el golpe que lo mata.
        sounds.play(isAlive() ? Sound.HIT : Sound.KILL);
        struck(!isAlive() ? Impact.FATAL : heavy ? Impact.HEAVY : Impact.LIGHT);
        hurtFlash = HURT_FLASH_TIME;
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
        cancelAttack();
        loseStamina(staminaLoss);
        knockdown = KNOCKDOWN_TIME;
        struck(Impact.LIGHT);
    }

    /** Patada al llegar con el gancho: corta su ataque, le quita estamina y lo empuja. */
    void kicked(int direction, double staminaLoss, double push) {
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
        BufferedImage frame = thrown ? thrownAnimation.loop(age, 14)
                : knockdown > 0 ? knockedAnimation.during(1 - knockdown / KNOCKDOWN_TIME)
                : stun > 0 ? stunnedAnimation.loop(age, 6) : currentFrame();
        Sprite.draw(g, frame, centerX(), y + height, facing, hurtFlash > 0 ? HURT_TINT : warningTint());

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
        renderBars(g);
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
    private void land() {
        thrown = false;
        vx = 0;
        absorb(THROW_IMPACT_DAMAGE, THROW_IMPACT_STAMINA_LOSS, true); // Sin empujón: ya se ha parado.
        stun = Math.max(stun, THROW_LANDING_STUN);
    }
}
