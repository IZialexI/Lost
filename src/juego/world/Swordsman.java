package juego.world;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.util.concurrent.ThreadLocalRandom;

import juego.audio.Sound;
import juego.audio.SoundPlayer;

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

    private static final double WIDTH = 44;
    private static final double HEIGHT = 70;
    private static final double MAX_HEALTH = 7;
    private static final double STAMINA_WEAKNESS = 1.0;
    private static final double SPEED = 200;

    /** Distancia (entre los bordes de los cuerpos) a la que empieza a atacar. */
    private static final double ATTACK_DISTANCE = 90;
    private static final double ATTACK_HEIGHT_TOLERANCE = 90;

    private static final double WINDUP_TIME = 0.35;
    /** Entre tajos del combo el aviso es mucho más corto: el combo aprieta. */
    private static final double COMBO_WINDUP_TIME = 0.16;
    private static final double SLASH_TIME = 0.08;
    private static final double RECOVER_TIME = 0.4;
    private static final int COMBO_HITS = 3;
    private static final double SWORD_REACH = 120;
    private static final int DAMAGE = 1;

    // Dash.
    /** Espera entre dashes, al azar entre estos dos valores. */
    private static final double DASH_WAIT_MIN = 3;
    private static final double DASH_WAIT_MAX = 4;
    /** Solo lo hace si el jugador está entre estas dos distancias (horizontales). */
    private static final double DASH_MIN_DISTANCE = 200;
    private static final double DASH_MAX_DISTANCE = 600;
    private static final double DASH_WARNING_TIME = 0.4;
    private static final double DASH_SPEED = 1100;
    private static final double DASH_TIME = 0.3;

    // Parry al jugador.
    private static final double PARRY_COOLDOWN = 1.5;

    /** Fracción de su estamina máxima que pierde si el dash del jugador es una esquiva perfecta contra el suyo. */
    private static final double PERFECT_CLASH_STAMINA = 0.25;

    private static final Color BODY = new Color(80, 125, 175);
    private static final Color WINDUP = new Color(255, 150, 40);
    private static final Color DASH_WARNING = new Color(150, 245, 255);
    private static final Color SWORD = new Color(215, 220, 230);

    private enum Phase { CHASE, WINDUP, SLASH, RECOVER, DASH_WARNING, DASH }

    private Phase phase = Phase.CHASE;
    private double phaseTime;
    private int comboHits;
    /** Cada tajo (y el dash) solo puede dar una vez, aunque su zona dure varios pasos. */
    private boolean swingResolved;
    /** Segundos hasta poder volver a dashar. */
    private double dashWait = randomDashWait();
    /** Segundos hasta poder volver a hacerle parry al jugador. */
    private double parryCooldown;
    /** Dirección del dash en curso: 1 o -1. */
    private int dashDirection;

    Swordsman(double x, double feetY, SoundPlayer sounds) {
        super(x, feetY, WIDTH, HEIGHT, Size.MEDIUM, MAX_HEALTH, STAMINA_WEAKNESS, sounds);
    }

    @Override
    protected void think(World world, double dt) {
        phaseTime += dt;
        parryCooldown -= dt;
        dashWait -= dt;
        Player player = world.nearestLivingPlayer(this);
        if (player == null) {
            walkSpeed = 0;
            return;
        }

        switch (phase) {
            case CHASE -> {
                double dx = player.centerX() - centerX();
                facing = dx >= 0 ? 1 : -1;
                if (isInReach(player)) {
                    walkSpeed = 0;
                    comboHits = 0;
                    setPhase(Phase.WINDUP);
                } else if (dashWait <= 0 && sameHeight(player)
                        && Math.abs(dx) >= DASH_MIN_DISTANCE && Math.abs(dx) <= DASH_MAX_DISTANCE) {
                    walkSpeed = 0;
                    setPhase(Phase.DASH_WARNING);
                } else {
                    walkSpeed = facing * SPEED;
                }
            }
            case WINDUP -> {
                double windup = comboHits == 0 ? WINDUP_TIME : COMBO_WINDUP_TIME;
                if (phaseTime >= windup) {
                    swingResolved = false;
                    setPhase(Phase.SLASH);
                }
            }
            case SLASH -> {
                if (phaseTime >= SLASH_TIME) {
                    comboHits++;
                    boolean keepGoing = comboHits < COMBO_HITS && isInReach(player);
                    setPhase(keepGoing ? Phase.WINDUP : Phase.RECOVER);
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
                    swingResolved = false;
                    setPhase(Phase.DASH);
                    sounds.play(Sound.DASH);
                }
            }
            case DASH -> {
                // Velocidad fija: el empujón de la aceleración normal es demasiado lento para esto.
                vx = dashDirection * DASH_SPEED;
                walkSpeed = vx;
                if (phaseTime >= DASH_TIME || touchesWall(world, dashDirection)) {
                    endDash();
                }
            }
        }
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
        walkSpeed = 0;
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
        comboHits = 0;
        setPhase(Phase.RECOVER);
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
        if (phase != Phase.SLASH) {
            return null;
        }
        double left = facing > 0 ? x + width : x - SWORD_REACH;
        return new Rectangle2D.Double(left, y + 10, SWORD_REACH, height - 20);
    }

    @Override
    int attackDamage() {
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
     * (atacando, dashando, aturdido o roto) y el parry está recargado.
     */
    @Override
    boolean blocksPlayerAttack(Player attacker) {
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

    @Override
    protected void renderBody(Graphics2D g, Color tint) {
        boolean blink = phase == Phase.WINDUP && (int) (phaseTime * 14) % 2 == 0;
        // Iluminado fijo antes del dash, para no confundirlo con el parpadeo naranja del tajo.
        boolean glow = phase == Phase.DASH_WARNING;
        g.setColor(tint != null ? tint : glow ? DASH_WARNING : blink ? WINDUP : BODY);
        g.fillRect((int) x, (int) y, (int) width, (int) height);
        if (glow) {
            g.setColor(Color.WHITE);
            g.drawRect((int) x - 3, (int) y - 3, (int) width + 6, (int) height + 6);
        }

        g.setColor(Color.BLACK);
        int eyeX = (int) (facing > 0 ? x + width - 14 : x + 6);
        g.fillRect(eyeX, (int) y + 12, 8, 8);

        // Espada: arriba al preparar, extendida al tajar, baja el resto del tiempo.
        int handX = (int) (facing > 0 ? x + width - 4 : x + 4);
        int handY = (int) (y + height * 0.45);
        int tipX;
        int tipY;
        switch (phase) {
            case WINDUP -> {
                tipX = handX + facing * 16;
                tipY = handY - (int) (SWORD_REACH * 0.75);
            }
            case SLASH, DASH -> {
                tipX = handX + facing * (int) SWORD_REACH;
                tipY = handY;
            }
            default -> {
                tipX = handX + facing * 30;
                tipY = handY + (int) (SWORD_REACH * 0.55);
            }
        }
        g.setColor(SWORD);
        g.setStroke(new BasicStroke(5, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine(handX, handY, tipX, tipY);
    }

    private void setPhase(Phase next) {
        phase = next;
        phaseTime = 0;
    }
}
